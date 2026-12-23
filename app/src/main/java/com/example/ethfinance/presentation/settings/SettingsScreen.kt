package com.example.ethfinance.presentation.settings

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.ethfinance.R
import com.example.ethfinance.core.designsystem.LocalExtendedColors
import com.example.ethfinance.core.util.AppLockHelper
import com.example.ethfinance.core.util.MoneyFormatter
import com.example.ethfinance.core.util.findFragmentActivity
import com.example.ethfinance.presentation.lock.PinDialogMode
import com.example.ethfinance.presentation.lock.PinSetupDialog
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onNavigateToManageBudgets: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsState()
    val extendedColors = LocalExtendedColors.current
    val context = LocalContext.current

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.onEvent(SettingsUiEvent.ConfirmSwitchMode)
    }

    var hasNotifPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }
    var showNotifRationaleDialog by remember { mutableStateOf(false) }
    var pendingNotifEnableAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var showThresholdDialog by remember { mutableStateOf(false) }
    var thresholdInput by remember { mutableStateOf("") }
    var thresholdError by remember { mutableStateOf<String?>(null) }
    var showNoDeviceSecurityDialog by remember { mutableStateOf(false) }
    var appLockMessage by remember { mutableStateOf<String?>(null) }
    var activePinDialogMode by remember { mutableStateOf<PinDialogMode?>(null) }
    var pendingPinSuccessAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var pendingPinConfirmedEnableAppLock by remember { mutableStateOf(false) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted
        if (granted) {
            pendingNotifEnableAction?.invoke() ?: viewModel.onEvent(SettingsUiEvent.SetBudgetAlertsEnabled(true))
        }
        pendingNotifEnableAction = null
    }

    val deviceCredentialLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        AppLockHelper.onDeviceCredentialResult(result.resultCode)
    }

    fun requestOrRunNotificationToggle(onAllowed: () -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPermission) {
            pendingNotifEnableAction = onAllowed
            showNotifRationaleDialog = true
        } else {
            onAllowed()
        }
    }

    if (showNotifRationaleDialog) {
        AlertDialog(
            onDismissRequest = {
                showNotifRationaleDialog = false
                pendingNotifEnableAction = null
            },
            title = { Text("Enable Alert Notifications?") },
            text = {
                Text(
                    "Allow notifications so Ethiopian Finance Tracker can alert you about budget limits, large expenses, weekly spending summaries, and unusual category spending. Everything runs locally on your phone."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showNotifRationaleDialog = false
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            pendingNotifEnableAction?.invoke() ?: viewModel.onEvent(SettingsUiEvent.SetBudgetAlertsEnabled(true))
                            pendingNotifEnableAction = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Text("Allow Notifications")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showNotifRationaleDialog = false
                        pendingNotifEnableAction = null
                    }
                ) {
                    Text("Not Now")
                }
            }
        )
    }

    if (activePinDialogMode != null) {
        val currentMode = activePinDialogMode!!
        val canUseBioForVerify = state.appLockBiometricEnabled && AppLockHelper.canAuthenticate(context)
        PinSetupDialog(
            mode = currentMode,
            canVerifyWithBiometric = canUseBioForVerify,
            onBiometricVerifyClick = {
                val activity = context.findFragmentActivity() ?: return@PinSetupDialog
                AppLockHelper.authenticate(
                    activity = activity,
                    title = "Verify Identity",
                    subtitle = "Use your fingerprint, face, or phone PIN",
                    launchDeviceCredentialFallback = { intent ->
                        deviceCredentialLauncher.launch(intent)
                    },
                    onSuccess = {
                        if (currentMode == PinDialogMode.VERIFY_ONLY) {
                            activePinDialogMode = null
                            pendingPinSuccessAction?.invoke()
                            pendingPinSuccessAction = null
                        } else if (currentMode == PinDialogMode.VERIFY_THEN_SET) {
                            // Switch directly to SET_NEW after biometric verification succeeds
                            activePinDialogMode = PinDialogMode.SET_NEW
                        }
                    },
                    onError = { err ->
                        if (!err.isNullOrBlank()) {
                            appLockMessage = err
                        }
                    }
                )
            },
            onVerifyCurrentPin = { pin -> viewModel.verifyAppPin(pin) },
            onPinConfirmed = { newPin ->
                viewModel.onEvent(
                    SettingsUiEvent.SetAppPin(
                        pin = newPin,
                        enableAppLock = pendingPinConfirmedEnableAppLock
                    )
                )
                pendingPinConfirmedEnableAppLock = false
                activePinDialogMode = null
                appLockMessage = null
            },
            onVerifiedOnly = {
                activePinDialogMode = null
                pendingPinSuccessAction?.invoke()
                pendingPinSuccessAction = null
                appLockMessage = null
            },
            onDismiss = {
                activePinDialogMode = null
                pendingPinSuccessAction = null
                pendingPinConfirmedEnableAppLock = false
            }
        )
    }

    if (showNoDeviceSecurityDialog) {
        AlertDialog(
            onDismissRequest = { showNoDeviceSecurityDialog = false },
            title = { Text("Set Phone Lock First") },
            text = {
                Text(
                    "To protect your balances with App Lock, please set up a fingerprint, face unlock, or screen lock PIN in your phone settings first."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showNoDeviceSecurityDialog = false
                        AppLockHelper.openDeviceSecuritySettings(context)
                    }
                ) {
                    Text("Open Security Settings")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNoDeviceSecurityDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showThresholdDialog) {
        AlertDialog(
            onDismissRequest = { showThresholdDialog = false },
            title = { Text("Large Transaction Threshold") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Notify when a single expense is at or above this ETB amount:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = thresholdInput,
                        onValueChange = {
                            thresholdInput = it
                            thresholdError = null
                        },
                        label = { Text("Threshold (ETB)") },
                        placeholder = { Text("2000") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (thresholdError != null) {
                        Text(
                            text = thresholdError ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = extendedColors.expenseRed
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val parsed = MoneyFormatter.parseToSantim(thresholdInput)
                        if (parsed == null || parsed <= 0L) {
                            thresholdError = "Enter a valid amount greater than 0 ETB."
                        } else {
                            viewModel.onEvent(SettingsUiEvent.SetLargeTxThresholdMinor(parsed))
                            showThresholdDialog = false
                        }
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showThresholdDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (state.showModeDialog) {
        val targetMode = if (state.mode == "DEMO") "Live SMS Mode" else "Demo Mode"
        AlertDialog(
            onDismissRequest = { viewModel.onEvent(SettingsUiEvent.DismissModeDialog) },
            title = { Text("Switch to $targetMode?") },
            text = {
                Text(
                    if (state.mode == "DEMO") {
                        "Switching to Live Mode will request SMS permissions to read and import your bank messages (CBE & Telebirr) directly from your phone inbox. Your data stays 100% on this phone."
                    } else {
                        "Switching to Demo Mode will display realistic sample data. Your real imported transactions will remain safely stored."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (state.mode == "DEMO") {
                            val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED
                            if (hasPerm) {
                                viewModel.onEvent(SettingsUiEvent.ConfirmSwitchMode)
                            } else {
                                permissionLauncher.launch(
                                    arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS)
                                )
                            }
                        } else {
                            viewModel.onEvent(SettingsUiEvent.ConfirmSwitchMode)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Text("Confirm")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.onEvent(SettingsUiEvent.DismissModeDialog) }) {
                    Text("Cancel")
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.settings_title),
                        style = MaterialTheme.typography.displayLarge.copy(fontSize = 28.sp),
                        fontWeight = FontWeight.Bold
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Tracking Mode Section
            item {
                SettingsCard(title = stringResource(R.string.section_mode)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = if (state.mode == "DEMO") stringResource(R.string.mode_demo) else stringResource(R.string.mode_live),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = if (state.mode == "DEMO") "Using sample data (no permissions)" else "Active real-time SMS tracking",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Button(
                            onClick = { viewModel.onEvent(SettingsUiEvent.RequestToggleMode) },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                        ) {
                            Text("Switch Mode")
                        }
                    }
                }
            }

            // App Lock (4-digit PIN + Biometric + Hide in Recent Apps) - placed near top for quick access
            item {
                val canUseDeviceAuth = AppLockHelper.canAuthenticate(context)
                SettingsCard(title = "App Lock") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Enable App Lock",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = when {
                                    state.appLockEnabled && state.hasAppPin && state.appLockBiometricEnabled && canUseDeviceAuth ->
                                        "Protected with 4-digit PIN + biometrics"
                                    state.appLockEnabled && state.hasAppPin ->
                                        "Protected with 4-digit PIN"
                                    state.appLockEnabled ->
                                        "Protected with phone fingerprint, face, or PIN"
                                    else ->
                                        "Lock your balances when opening or leaving the app"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = state.appLockEnabled,
                            onCheckedChange = { wantEnabled ->
                                appLockMessage = null
                                val activity = context.findFragmentActivity()
                                if (wantEnabled) {
                                    when {
                                        state.hasAppPin -> {
                                            pendingPinSuccessAction = {
                                                viewModel.onEvent(SettingsUiEvent.SetAppLockEnabled(true))
                                            }
                                            activePinDialogMode = PinDialogMode.VERIFY_ONLY
                                        }
                                        canUseDeviceAuth && activity != null -> {
                                            AppLockHelper.authenticate(
                                                activity = activity,
                                                title = "Enable App Lock",
                                                subtitle = "Verify your fingerprint or phone PIN",
                                                launchDeviceCredentialFallback = { intent ->
                                                    deviceCredentialLauncher.launch(intent)
                                                },
                                                onSuccess = {
                                                    viewModel.onEvent(SettingsUiEvent.SetAppLockEnabled(true))
                                                },
                                                onError = { err ->
                                                    if (!err.isNullOrBlank()) {
                                                        appLockMessage = err
                                                    }
                                                }
                                            )
                                        }
                                        else -> {
                                            pendingPinConfirmedEnableAppLock = true
                                            activePinDialogMode = PinDialogMode.SET_NEW
                                        }
                                    }
                                } else {
                                    when {
                                        state.hasAppPin -> {
                                            pendingPinSuccessAction = {
                                                viewModel.onEvent(SettingsUiEvent.SetAppLockEnabled(false))
                                            }
                                            activePinDialogMode = PinDialogMode.VERIFY_ONLY
                                        }
                                        canUseDeviceAuth && activity != null -> {
                                            AppLockHelper.authenticate(
                                                activity = activity,
                                                title = "Disable App Lock",
                                                subtitle = "Verify your identity to turn off App Lock",
                                                launchDeviceCredentialFallback = { intent ->
                                                    deviceCredentialLauncher.launch(intent)
                                                },
                                                onSuccess = {
                                                    viewModel.onEvent(SettingsUiEvent.SetAppLockEnabled(false))
                                                },
                                                onError = { err ->
                                                    if (!err.isNullOrBlank()) {
                                                        appLockMessage = err
                                                    }
                                                }
                                            )
                                        }
                                        else -> {
                                            viewModel.onEvent(SettingsUiEvent.SetAppLockEnabled(false))
                                        }
                                    }
                                }
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = extendedColors.divider)
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "App PIN (4 digits)",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = if (state.hasAppPin) "PIN is set" else "Not set yet",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (state.hasAppPin) {
                                TextButton(
                                    onClick = {
                                        appLockMessage = null
                                        pendingPinSuccessAction = {
                                            viewModel.onEvent(SettingsUiEvent.ClearAppPin)
                                            if (!canUseDeviceAuth) {
                                                viewModel.onEvent(SettingsUiEvent.SetAppLockEnabled(false))
                                            }
                                        }
                                        activePinDialogMode = PinDialogMode.VERIFY_ONLY
                                    }
                                ) {
                                    Text("Remove", color = extendedColors.expenseRed)
                                }
                                OutlinedButton(
                                    onClick = {
                                        appLockMessage = null
                                        pendingPinConfirmedEnableAppLock = false
                                        activePinDialogMode = PinDialogMode.VERIFY_THEN_SET
                                    },
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("Change")
                                }
                            } else {
                                Button(
                                    onClick = {
                                        appLockMessage = null
                                        pendingPinConfirmedEnableAppLock = false
                                        activePinDialogMode = PinDialogMode.SET_NEW
                                    },
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("Set PIN")
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = extendedColors.divider)
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Fingerprint / Face Unlock",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = if (canUseDeviceAuth) {
                                    "Use biometrics or phone lock to unlock faster"
                                } else {
                                    "Set a screen lock or fingerprint in phone settings to use"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = state.appLockBiometricEnabled && canUseDeviceAuth,
                            onCheckedChange = { wantEnabled ->
                                appLockMessage = null
                                if (wantEnabled && !canUseDeviceAuth) {
                                    showNoDeviceSecurityDialog = true
                                } else {
                                    viewModel.onEvent(SettingsUiEvent.SetAppLockBiometricEnabled(wantEnabled))
                                }
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = extendedColors.divider)
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Hide in Recent Apps",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Block app switcher preview and screenshots while App Lock is on",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = state.appLockHideRecents,
                            onCheckedChange = { viewModel.onEvent(SettingsUiEvent.SetAppLockHideRecents(it)) }
                        )
                    }

                    if (!appLockMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = appLockMessage ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = extendedColors.expenseRed
                        )
                    }
                }
            }

            // 2. Appearance Section (Theme Switcher: Light / Dark / System)
            item {
                SettingsCard(title = stringResource(R.string.section_appearance)) {
                    Text(
                        text = "Theme Mode",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            "LIGHT" to "Bright / Light",
                            "DARK" to "Dark",
                            "SYSTEM" to "System Default"
                        ).forEach { (mode, label) ->
                            FilterChip(
                                selected = state.theme == mode,
                                onClick = { viewModel.onEvent(SettingsUiEvent.SetTheme(mode)) },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }

            // 3. Language Section (6 Ethiopian Languages)
            item {
                SettingsCard(title = stringResource(R.string.section_language)) {
                    val languages = listOf(
                        "en" to "English",
                        "am" to "አማርኛ (Amharic)",
                        "om" to "Afaan Oromoo",
                        "ti" to "ትግርኛ (Tigrinya)",
                        "so" to "Soomaali (Somali)",
                        "aa" to "Qafaraf (Afar)"
                    )

                    languages.forEach { (code, name) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = state.language == code,
                                onClick = { viewModel.onEvent(SettingsUiEvent.SetLanguage(code)) }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (state.language == code) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
            }

            // 4. Calendar & Numbers Section
            item {
                SettingsCard(title = stringResource(R.string.section_calendar)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Ethiopian Calendar (Ge'ez)",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Display dates as Meskerem..Pagume",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = state.useEthiopianCalendar,
                            onCheckedChange = { viewModel.onEvent(SettingsUiEvent.SetEthiopianCalendar(it)) }
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = extendedColors.divider)
                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = "Currency Symbol",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("ETB", "Birr", "ብር").forEach { symbol ->
                            FilterChip(
                                selected = state.currencyDisplay == symbol,
                                onClick = { viewModel.onEvent(SettingsUiEvent.SetCurrencyDisplay(symbol)) },
                                label = { Text(symbol) }
                            )
                        }
                    }
                }
            }

            // 5. Typography Section
            item {
                SettingsCard(title = stringResource(R.string.section_typography)) {
                    Text(
                        text = "Font Scale: ${(state.fontScale * 100).toInt()}%",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Slider(
                        value = state.fontScale,
                        onValueChange = { viewModel.onEvent(SettingsUiEvent.SetFontScale(it)) },
                        valueRange = 0.9f..1.3f,
                        steps = 2
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = extendedColors.divider)
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Bold Numbers",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Switch(
                            checked = state.boldNumbers,
                            onCheckedChange = { viewModel.onEvent(SettingsUiEvent.SetBoldNumbers(it)) }
                        )
                    }
                }
            }

            // 6. Data & Privacy Section
            item {
                SettingsCard(title = stringResource(R.string.section_security)) {
                    Text(
                        text = "On-Device Storage & Online Receipts",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Your SMS messages and balances stay stored only on this phone. When enabled below, the app connects only to Telebirr & CBE receipt pages when on Wi-Fi or mobile data to read payment comments and auto-categorize them.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = extendedColors.divider)
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Fetch Bank & Telebirr Comments",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Auto-read CBE & Telebirr comments & categorize when online",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = state.telebirrOnlineCommentsEnabled,
                            onCheckedChange = { viewModel.onEvent(SettingsUiEvent.SetTelebirrOnlineComments(it)) }
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    OutlinedButton(
                        onClick = { viewModel.onEvent(SettingsUiEvent.DeleteAllData) },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = extendedColors.expenseRed),
                        border = BorderStroke(1.dp, extendedColors.expenseRed),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Delete All My Data")
                    }
                }
            }

            // 7. Monthly Budgets
            item {
                SettingsCard(title = "Monthly Budgets") {
                    Text(
                        text = "Set overall or per-category monthly spending limits in ETB.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = onNavigateToManageBudgets,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Manage Budgets")
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = extendedColors.divider)
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Budget Alerts",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Warn at your alert % and notify if a monthly limit is exceeded",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = state.budgetAlertsEnabled && hasNotifPermission,
                            onCheckedChange = { wantEnabled ->
                                if (wantEnabled) {
                                    requestOrRunNotificationToggle {
                                        viewModel.onEvent(SettingsUiEvent.SetBudgetAlertsEnabled(true))
                                    }
                                } else {
                                    viewModel.onEvent(SettingsUiEvent.SetBudgetAlertsEnabled(false))
                                }
                            }
                        )
                    }

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPermission) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Notifications permission is needed for budget alerts.",
                                style = MaterialTheme.typography.labelSmall,
                                color = extendedColors.reviewOrange,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            TextButton(
                                onClick = {
                                    pendingNotifEnableAction = {
                                        viewModel.onEvent(SettingsUiEvent.SetBudgetAlertsEnabled(true))
                                    }
                                    showNotifRationaleDialog = true
                                }
                            ) {
                                Text("Enable")
                            }
                        }
                    }
                }
            }

            // 8. Notifications (Optional Extra Alerts)
            item {
                SettingsCard(title = "Notifications") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Large Transaction Alert",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Notify when a single expense is at or above ${MoneyFormatter.formatSantim(state.largeTxThresholdMinor)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = state.largeTxAlertEnabled && hasNotifPermission,
                            onCheckedChange = { wantEnabled ->
                                if (wantEnabled) {
                                    requestOrRunNotificationToggle {
                                        viewModel.onEvent(SettingsUiEvent.SetLargeTxAlertEnabled(true))
                                    }
                                } else {
                                    viewModel.onEvent(SettingsUiEvent.SetLargeTxAlertEnabled(false))
                                }
                            }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = {
                                val major = state.largeTxThresholdMinor
                                thresholdInput = if (major % 100L == 0L) {
                                    (major / 100L).toString()
                                } else {
                                    String.format(Locale.US, "%.2f", major / 100.0)
                                }
                                thresholdError = null
                                showThresholdDialog = true
                            }
                        ) {
                            Text("Set Threshold (${MoneyFormatter.formatSantim(state.largeTxThresholdMinor)})")
                        }
                    }

                    HorizontalDivider(color = extendedColors.divider)
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Weekly Summary",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Every Sunday evening with total spent and % change vs last week",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = state.weeklySummaryEnabled && hasNotifPermission,
                            onCheckedChange = { wantEnabled ->
                                if (wantEnabled) {
                                    requestOrRunNotificationToggle {
                                        viewModel.onEvent(SettingsUiEvent.SetWeeklySummaryEnabled(true))
                                    }
                                } else {
                                    viewModel.onEvent(SettingsUiEvent.SetWeeklySummaryEnabled(false))
                                }
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = extendedColors.divider)
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Unusual Spending",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Alert once/month if a category exceeds 1.5x its 3-month average",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = state.unusualSpendingEnabled && hasNotifPermission,
                            onCheckedChange = { wantEnabled ->
                                if (wantEnabled) {
                                    requestOrRunNotificationToggle {
                                        viewModel.onEvent(SettingsUiEvent.SetUnusualSpendingEnabled(true))
                                    }
                                } else {
                                    viewModel.onEvent(SettingsUiEvent.SetUnusualSpendingEnabled(false))
                                }
                            }
                        )
                    }
                }
            }

            // 9. Learned Category Rules
            item {
                SettingsCard(title = "Learned Category Rules (${state.learnedRules.size})") {
                    if (state.learnedRules.isEmpty()) {
                        Text(
                            text = "No saved merchant or keyword rules yet. Fix a category in Review to teach the app automatically.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            state.learnedRules.forEach { rule ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${rule.pattern} → ${rule.categoryName}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Applied ${rule.timesApplied} time${if (rule.timesApplied == 1) "" else "s"}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(
                                        onClick = { viewModel.onEvent(SettingsUiEvent.DeleteLearnedRule(rule.id)) }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DeleteOutline,
                                            contentDescription = "Delete Rule",
                                            tint = extendedColors.expenseRed
                                        )
                                    }
                                }
                                HorizontalDivider(color = extendedColors.divider)
                            }
                        }
                    }
                }
            }

            // 10. About
            item {
                SettingsCard(title = stringResource(R.string.section_about)) {
                    Text(
                        text = "Ethiopian Finance Tracker v1.0.12",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Native Android app built with Kotlin & Jetpack Compose",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }
}

@Composable
fun SettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
    val extendedColors = LocalExtendedColors.current

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, extendedColors.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.labelLarge,
                color = extendedColors.textLabel
            )
            Spacer(modifier = Modifier.height(14.dp))
            content()
        }
    }
}
