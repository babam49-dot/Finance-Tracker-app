package com.example.ethfinance

import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.lifecycleScope
import com.example.ethfinance.core.designsystem.EthFinanceTheme
import com.example.ethfinance.core.util.NotificationHelper
import com.example.ethfinance.data.local.prefs.SettingsDataStore
import com.example.ethfinance.domain.goal.GoalAlertChecker
import com.example.ethfinance.presentation.navigation.AppNavigation
import com.example.ethfinance.presentation.navigation.Screen
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    @Inject
    lateinit var settingsDataStore: SettingsDataStore

    @Inject
    lateinit var goalAlertChecker: GoalAlertChecker

    private val pendingNavigationRoute = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleNavigationIntent(intent)
        lifecycleScope.launch(Dispatchers.IO) {
            goalAlertChecker.checkAllGoals()
        }

        setContent {
            val language by settingsDataStore.languageFlow.collectAsState(initial = "en")
            val themeMode by settingsDataStore.themeFlow.collectAsState(initial = "SYSTEM")
            val pendingRoute by pendingNavigationRoute.collectAsState()
            val isDark = when (themeMode) {
                "DARK" -> true
                "LIGHT" -> false
                else -> isSystemInDarkTheme()
            }

            // Smooth in-place locale update: No Activity recreate, zero white flicker!
            val context = LocalContext.current
            val baseConfig = LocalConfiguration.current
            val localizedConfiguration = remember(language, baseConfig) {
                val locale = Locale(language)
                Locale.setDefault(locale)
                val config = Configuration(baseConfig).apply {
                    setLocale(locale)
                }
                context.resources.updateConfiguration(config, context.resources.displayMetrics)
                config
            }

            CompositionLocalProvider(
                LocalConfiguration provides localizedConfiguration
            ) {
                EthFinanceTheme(darkTheme = isDark) {
                    AppNavigation(
                        pendingNavigationRoute = pendingRoute,
                        onPendingNavigationConsumed = { pendingNavigationRoute.value = null }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNavigationIntent(intent)
    }

    private fun handleNavigationIntent(intent: Intent?) {
        val target = intent?.getStringExtra(NotificationHelper.EXTRA_NAVIGATE_TO)
        when (target) {
            NotificationHelper.DEST_REPORTS -> {
                pendingNavigationRoute.value = Screen.Reports.route
                intent.removeExtra(NotificationHelper.EXTRA_NAVIGATE_TO)
            }
            NotificationHelper.DEST_GOALS -> {
                pendingNavigationRoute.value = Screen.ManageGoals.route
                intent.removeExtra(NotificationHelper.EXTRA_NAVIGATE_TO)
            }
            NotificationHelper.DEST_TRANSACTIONS -> {
                pendingNavigationRoute.value = Screen.Transactions.route
                intent.removeExtra(NotificationHelper.EXTRA_NAVIGATE_TO)
            }
        }
    }
}
