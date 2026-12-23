package com.example.ethfinance

import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.lifecycleScope
import com.example.ethfinance.core.designsystem.EthFinanceTheme
import com.example.ethfinance.core.util.AppLockHelper
import com.example.ethfinance.core.util.NotificationHelper
import com.example.ethfinance.data.local.prefs.SettingsDataStore
import com.example.ethfinance.domain.goal.GoalAlertChecker
import com.example.ethfinance.presentation.lock.AppLockScreen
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
    private var isAppUnlocked by mutableStateOf(false)
    private var lockErrorMessage by mutableStateOf<String?>(null)
    private var isAppLockEnabledCache: Boolean = false

    private val deviceCredentialLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        AppLockHelper.onDeviceCredentialResult(result.resultCode)
    }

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
            val appLockEnabled by settingsDataStore.appLockEnabledFlow.collectAsState(initial = null)
            val pendingRoute by pendingNavigationRoute.collectAsState()
            val isDark = when (themeMode) {
                "DARK" -> true
                "LIGHT" -> false
                else -> isSystemInDarkTheme()
            }

            LaunchedEffect(appLockEnabled) {
                when (appLockEnabled) {
                    null -> Unit
                    false -> {
                        isAppLockEnabledCache = false
                        isAppUnlocked = true
                        lockErrorMessage = null
                    }
                    true -> {
                        if (!isAppLockEnabledCache) {
                            // If user just enabled App Lock inside Settings, keep current session unlocked
                            isAppLockEnabledCache = true
                        }
                    }
                }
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
                    when {
                        appLockEnabled == null -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.background)
                            )
                        }
                        appLockEnabled == true && !isAppUnlocked -> {
                            AppLockScreen(
                                errorMessage = lockErrorMessage,
                                onUnlockClick = { triggerUnlockPrompt() }
                            )
                        }
                        else -> {
                            AppNavigation(
                                pendingNavigationRoute = pendingRoute,
                                onPendingNavigationConsumed = { pendingNavigationRoute.value = null }
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        if (isAppLockEnabledCache && !isChangingConfigurations && !AppLockHelper.isPromptInProgress) {
            isAppUnlocked = false
            lockErrorMessage = null
        }
    }

    private fun triggerUnlockPrompt() {
        lockErrorMessage = null
        if (!AppLockHelper.canAuthenticate(this)) {
            lockErrorMessage = "No screen lock or biometric is set on this device. Set a PIN or fingerprint in phone Settings, or disable Screen Lock if you removed it."
            return
        }
        AppLockHelper.authenticate(
            activity = this,
            title = "Unlock ${getString(R.string.app_name)}",
            subtitle = "Use your fingerprint, face, or phone PIN",
            launchDeviceCredentialFallback = { intent ->
                deviceCredentialLauncher.launch(intent)
            },
            onSuccess = {
                lockErrorMessage = null
                isAppUnlocked = true
            },
            onError = { message ->
                lockErrorMessage = message
            }
        )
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
