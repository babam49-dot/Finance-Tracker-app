package com.example.ethfinance.presentation.lock

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ethfinance.R
import com.example.ethfinance.core.util.PinHasher
import kotlinx.coroutines.delay

@Composable
fun AppLockScreen(
    hasAppPin: Boolean,
    biometricEnabled: Boolean,
    canUseBiometricOrDeviceLock: Boolean,
    lockoutUntilMs: Long,
    errorMessage: String?,
    pinErrorTrigger: Int,
    onBiometricUnlockClick: () -> Unit,
    onPinSubmitted: (String) -> Unit,
    onForgotPinClick: () -> Unit
) {
    var enteredPin by remember { mutableStateOf("") }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var lastErrorTrigger by remember { mutableIntStateOf(0) }

    val remainingLockoutSeconds = ((lockoutUntilMs - nowMs).coerceAtLeast(0L) + 999L) / 1000L
    val isLockedOut = remainingLockoutSeconds > 0L

    LaunchedEffect(lockoutUntilMs) {
        if (lockoutUntilMs > System.currentTimeMillis()) {
            while (System.currentTimeMillis() < lockoutUntilMs) {
                nowMs = System.currentTimeMillis()
                delay(250L)
            }
            nowMs = System.currentTimeMillis()
        }
    }

    LaunchedEffect(pinErrorTrigger) {
        if (pinErrorTrigger > lastErrorTrigger) {
            lastErrorTrigger = pinErrorTrigger
            enteredPin = ""
        }
    }

    LaunchedEffect(biometricEnabled, canUseBiometricOrDeviceLock, hasAppPin) {
        if (canUseBiometricOrDeviceLock && (biometricEnabled || !hasAppPin) && !isLockedOut) {
            onBiometricUnlockClick()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 24.dp, vertical = 32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxWidth()
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(76.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = when {
                    hasAppPin && biometricEnabled && canUseBiometricOrDeviceLock ->
                        "Enter your 4-digit PIN or use fingerprint / face"
                    hasAppPin ->
                        "Enter your 4-digit PIN to unlock"
                    else ->
                        "Unlock with your fingerprint, face, or phone PIN to view your finances."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            if (hasAppPin) {
                Spacer(modifier = Modifier.height(28.dp))

                PinDotsRow(
                    enteredCount = enteredPin.length,
                    isError = !errorMessage.isNullOrBlank() || isLockedOut,
                    errorTrigger = pinErrorTrigger
                )

                Spacer(modifier = Modifier.height(14.dp))

                val statusText = when {
                    isLockedOut -> "Too many wrong tries. Try again in ${remainingLockoutSeconds}s"
                    !errorMessage.isNullOrBlank() -> errorMessage
                    else -> " "
                }
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isLockedOut || !errorMessage.isNullOrBlank()) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(24.dp))

                PinKeypad(
                    enabled = !isLockedOut,
                    showBiometricButton = biometricEnabled && canUseBiometricOrDeviceLock,
                    onBiometricClick = onBiometricUnlockClick,
                    onDigitClick = { digit ->
                        if (!isLockedOut && enteredPin.length < PinHasher.PIN_LENGTH) {
                            val updated = enteredPin + digit
                            enteredPin = updated
                            if (updated.length == PinHasher.PIN_LENGTH) {
                                onPinSubmitted(updated)
                            }
                        }
                    },
                    onBackspaceClick = {
                        if (enteredPin.isNotEmpty()) {
                            enteredPin = enteredPin.dropLast(1)
                        }
                    }
                )

                if (canUseBiometricOrDeviceLock) {
                    Spacer(modifier = Modifier.height(18.dp))
                    TextButton(onClick = onForgotPinClick) {
                        Text(
                            text = "Forgot PIN? Use Phone Lock",
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            } else {
                if (!errorMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(modifier = Modifier.height(28.dp))

                Button(
                    onClick = onBiometricUnlockClick,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Fingerprint,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Unlock App",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
