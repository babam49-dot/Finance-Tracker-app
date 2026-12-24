package com.example.ethfinance

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.example.ethfinance.core.common.DispatcherProvider
import com.example.ethfinance.core.util.NotificationHelper
import com.example.ethfinance.data.demo.DemoSeeder
import com.example.ethfinance.data.local.prefs.SettingsDataStore
import com.example.ethfinance.data.sms.TelebirrReceiptSyncScheduler
import com.example.ethfinance.domain.alerts.WeeklySummaryScheduler
import com.example.ethfinance.domain.bill.BillReminderScheduler
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class App : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var demoSeeder: DemoSeeder

    @Inject
    lateinit var notificationHelper: NotificationHelper

    @Inject
    lateinit var settingsDataStore: SettingsDataStore

    @Inject
    lateinit var telebirrReceiptSyncScheduler: TelebirrReceiptSyncScheduler

    @Inject
    lateinit var weeklySummaryScheduler: WeeklySummaryScheduler

    @Inject
    lateinit var billReminderScheduler: BillReminderScheduler

    @Inject
    lateinit var dispatcherProvider: DispatcherProvider

    private val applicationScope = CoroutineScope(SupervisorJob())

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        notificationHelper.createNotificationChannels()

        applicationScope.launch(dispatcherProvider.io) {
            demoSeeder.seedIfNeeded()
            if (settingsDataStore.modeFlow.first() == "LIVE" &&
                settingsDataStore.telebirrOnlineCommentsFlow.first()
            ) {
                telebirrReceiptSyncScheduler.enqueue()
            }
            if (settingsDataStore.weeklySummaryEnabledFlow.first()) {
                weeklySummaryScheduler.scheduleNextSundayEvening()
            }
            billReminderScheduler.scheduleDailyCheck()
        }
    }
}
