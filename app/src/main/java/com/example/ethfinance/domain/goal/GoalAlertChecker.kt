package com.example.ethfinance.domain.goal

import com.example.ethfinance.core.util.DateUtils
import com.example.ethfinance.core.util.MoneyFormatter
import com.example.ethfinance.core.util.NotificationHelper
import com.example.ethfinance.data.local.db.dao.GoalDao
import com.example.ethfinance.data.local.db.entity.GoalEntity
import com.example.ethfinance.data.local.prefs.SettingsDataStore
import com.example.ethfinance.domain.model.Goal
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Calendar
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

enum class GoalAlertType {
    HALFWAY_50,
    COMPLETED_100,
    DEADLINE_7_DAYS
}

data class GoalProgressMetrics(
    val percentUsed: Double,
    val progressFraction: Float,
    val daysLeft: Int,
    val isOverdue: Boolean,
    val remainingMinor: Long,
    val monthlyNeededMinor: Long
)

data class GoalAlertCandidate(
    val goalId: Long,
    val notificationId: Int,
    val type: GoalAlertType,
    val storageKey: String,
    val keysToRecord: Set<String>,
    val title: String,
    val message: String
)

object GoalAlertEvaluator {

    private const val NOTIFICATION_GOAL_BASE_ID = 7000
    private const val DAY_MILLIS = 86_400_000L

    fun calculateProgress(goal: Goal, nowMillis: Long = System.currentTimeMillis()): GoalProgressMetrics {
        val target = goal.targetAmountMinor.coerceAtLeast(1L)
        val saved = goal.savedAmountMinor.coerceAtLeast(0L)
        val percentUsed = (saved.toDouble() / target.toDouble()) * 100.0
        val fraction = (saved.toFloat() / target.toFloat()).coerceIn(0f, 1f)
        val remainingMinor = (target - saved).coerceAtLeast(0L)

        val todayStart = startOfAddisDay(nowMillis)
        val deadlineStart = startOfAddisDay(goal.deadlineMillis)
        val dayDiff = ((deadlineStart - todayStart) / DAY_MILLIS).toInt()
        val isOverdue = deadlineStart < todayStart
        val daysLeft = dayDiff.coerceAtLeast(0)

        val monthlyNeededMinor = if (goal.isCompleted || remainingMinor <= 0L) {
            0L
        } else {
            val monthsRemaining = max(1.0, daysLeft / 30.0)
            ceil(remainingMinor.toDouble() / monthsRemaining).toLong()
        }

        return GoalProgressMetrics(
            percentUsed = percentUsed,
            progressFraction = fraction,
            daysLeft = daysLeft,
            isOverdue = isOverdue,
            remainingMinor = remainingMinor,
            monthlyNeededMinor = monthlyNeededMinor
        )
    }

    fun evaluate(
        goal: Goal,
        alreadySentKeys: Set<String>,
        nowMillis: Long = System.currentTimeMillis()
    ): List<GoalAlertCandidate> {
        val metrics = calculateProgress(goal, nowMillis)
        val key50 = "${goal.id}:50"
        val key100 = "${goal.id}:100"
        val keyDeadline = "${goal.id}:DEADLINE_7D"

        val candidates = mutableListOf<GoalAlertCandidate>()
        val targetStr = MoneyFormatter.formatSantim(goal.targetAmountMinor)
        val savedOnly = MoneyFormatter.formatAmountOnly(goal.savedAmountMinor)

        if (goal.isCompleted || goal.savedAmountMinor >= goal.targetAmountMinor) {
            if (key100 !in alreadySentKeys) {
                candidates.add(
                    GoalAlertCandidate(
                        goalId = goal.id,
                        notificationId = NOTIFICATION_GOAL_BASE_ID + (goal.id.toInt() * 3) + 1,
                        type = GoalAlertType.COMPLETED_100,
                        storageKey = key100,
                        keysToRecord = setOf(key100, key50),
                        title = "Goal Completed: ${goal.name}!",
                        message = "Congratulations! You reached 100% of your ${goal.name} goal ($targetStr)."
                    )
                )
            }
        } else {
            if (metrics.percentUsed >= 50.0 && key50 !in alreadySentKeys) {
                val pctInt = metrics.percentUsed.roundToInt().coerceAtLeast(50)
                candidates.add(
                    GoalAlertCandidate(
                        goalId = goal.id,
                        notificationId = NOTIFICATION_GOAL_BASE_ID + (goal.id.toInt() * 3),
                        type = GoalAlertType.HALFWAY_50,
                        storageKey = key50,
                        keysToRecord = setOf(key50),
                        title = "Savings Milestone: ${goal.name}",
                        message = "You've reached $pctInt% of your ${goal.name} goal ($savedOnly / $targetStr)."
                    )
                )
            }

            if (!metrics.isOverdue && metrics.daysLeft <= 7 && keyDeadline !in alreadySentKeys) {
                val daysText = when (metrics.daysLeft) {
                    0 -> "due today"
                    1 -> "only 1 day left"
                    else -> "only ${metrics.daysLeft} days left"
                }
                val neededStr = MoneyFormatter.formatSantim(metrics.remainingMinor)
                candidates.add(
                    GoalAlertCandidate(
                        goalId = goal.id,
                        notificationId = NOTIFICATION_GOAL_BASE_ID + (goal.id.toInt() * 3) + 2,
                        type = GoalAlertType.DEADLINE_7_DAYS,
                        storageKey = keyDeadline,
                        keysToRecord = setOf(keyDeadline),
                        title = "Goal Deadline Soon: ${goal.name}",
                        message = "${goal.name} has $daysText. Save $neededStr more to reach your goal."
                    )
                )
            }
        }

        return candidates
    }

    private fun startOfAddisDay(epochMillis: Long): Long {
        return Calendar.getInstance(DateUtils.ADDIS_TIME_ZONE).apply {
            timeInMillis = epochMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
}

@Singleton
class GoalAlertChecker @Inject constructor(
    private val goalDao: GoalDao,
    private val settingsDataStore: SettingsDataStore,
    private val notificationHelper: NotificationHelper
) {
    private val checkMutex = Mutex()

    suspend fun checkGoal(goal: Goal) {
        checkGoalsInternal(listOf(goal))
    }

    suspend fun checkAllGoals() {
        val goals = goalDao.getAllGoals().map { it.toGoal() }
        checkGoalsInternal(goals)
    }

    private suspend fun checkGoalsInternal(goals: List<Goal>) {
        if (goals.isEmpty()) return
        checkMutex.withLock {
            val alreadySent = settingsDataStore.sentGoalAlertsFlow.first()
            val now = System.currentTimeMillis()
            val newlySentKeys = mutableSetOf<String>()

            for (goal in goals) {
                val alerts = GoalAlertEvaluator.evaluate(goal, alreadySent + newlySentKeys, now)
                for (alert in alerts) {
                    val posted = notificationHelper.notifyGoalAlert(
                        notificationId = alert.notificationId,
                        title = alert.title,
                        message = alert.message
                    )
                    if (posted) {
                        newlySentKeys.addAll(alert.keysToRecord)
                    }
                }
            }

            if (newlySentKeys.isNotEmpty()) {
                settingsDataStore.recordSentGoalAlerts(newlySentKeys)
            }
        }
    }

    private fun GoalEntity.toGoal() = Goal(
        id = id,
        name = name,
        targetAmountMinor = targetAmountMinor,
        savedAmountMinor = savedAmountMinor,
        deadlineMillis = deadlineMillis,
        createdAt = createdAt,
        isCompleted = isCompleted
    )
}
