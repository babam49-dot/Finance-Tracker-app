package com.example.ethfinance.presentation.lock

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ethfinance.core.util.PinHasher
import kotlinx.coroutines.launch

enum class PinDialogMode {
    SET_NEW,
    VERIFY_THEN_SET,
    VERIFY_ONLY
}

private enum class PinDialogStep {
    VERIFY_CURRENT,
    ENTER_NEW,
    CONFIRM_NEW
}

/**
 * Full-screen modal dialog reusing the modernized 4-digit keypad for setting,
 * changing, and verifying the app PIN inside Settings.
 */
@Composable
fun PinSetupDialog(
    mode: PinDialogMode,
    canVerifyWithBiometric: Boolean = false,
    onBiometricVerifyClick: (() -> Unit)? = null,
    onVerifyCurrentPin: suspend (String) -> Boolean,
    onPinConfirmed: (String) -> Unit,
    onVerifiedOnly: () -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var step by remember(mode) {
        mutableStateOf(
            when (mode) {
                PinDialogMode.SET_NEW -> PinDialogStep.ENTER_NEW
                PinDialogMode.VERIFY_THEN_SET,
                PinDialogMode.VERIFY_ONLY -> PinDialogStep.VERIFY_CURRENT
            }
        )
    }
    var enteredPin by remember { mutableStateOf("") }
    var firstNewPin by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var errorTrigger by remember { mutableIntStateOf(0) }
    var isVerifying by remember { mutableStateOf(false) }

    val title = when (step) {
        PinDialogStep.VERIFY_CURRENT -> when (mode) {
            PinDialogMode.VERIFY_THEN_SET -> "Enter Current PIN"
            PinDialogMode.VERIFY_ONLY -> "Verify Your PIN"
            PinDialogMode.SET_NEW -> "Set 4-Digit PIN"
        }
        PinDialogStep.ENTER_NEW -> if (mode == PinDialogMode.VERIFY_THEN_SET) {
            "Enter New PIN"
        } else {
            "Set 4-Digit PIN"
        }
        PinDialogStep.CONFIRM_NEW -> "Confirm Your PIN"
    }

    val subtitle = when (step) {
        PinDialogStep.VERIFY_CURRENT -> "Confirm your current 4-digit PIN to continue"
        PinDialogStep.ENTER_NEW -> "Choose a 4-digit PIN you will remember"
        PinDialogStep.CONFIRM_NEW -> "Re-enter the same 4-digit PIN"
    }

    fun handleCompletePin(pin: String) {
        when (step) {
            PinDialogStep.VERIFY_CURRENT -> {
                if (isVerifying) return
                isVerifying = true
                scope.launch {
                    val ok = onVerifyCurrentPin(pin)
                    isVerifying = false
                    if (ok) {
                        errorMessage = null
                        enteredPin = ""
                        if (mode == PinDialogMode.VERIFY_ONLY) {
                            onVerifiedOnly()
                        } else {
                            step = PinDialogStep.ENTER_NEW
                        }
                    } else {
                        errorMessage = "Incorrect PIN. Try again."
                        errorTrigger += 1
                        enteredPin = ""
                    }
                }
            }
            PinDialogStep.ENTER_NEW -> {
                firstNewPin = pin
                enteredPin = ""
                errorMessage = null
                step = PinDialogStep.CONFIRM_NEW
            }
            PinDialogStep.CONFIRM_NEW -> {
                if (pin == firstNewPin) {
                    errorMessage = null
                    enteredPin = ""
                    onPinConfirmed(pin)
                } else {
                    errorMessage = "PINs did not match. Try again."
                    errorTrigger += 1
                    enteredPin = ""
                    firstNewPin = ""
                    step = PinDialogStep.ENTER_NEW
                }
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(horizontal = 24.dp, vertical = 20.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.End
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Close",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(72.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(28.dp))

                PinDotsRow(
                    enteredCount = enteredPin.length,
                    isError = !errorMessage.isNullOrBlank(),
                    errorTrigger = errorTrigger
                )

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = errorMessage ?: " ",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(24.dp))

                val showBio = step == PinDialogStep.VERIFY_CURRENT &&
                    canVerifyWithBiometric &&
                    onBiometricVerifyClick != null

                PinKeypad(
                    enabled = !isVerifying,
                    showBiometricButton = showBio,
                    onBiometricClick = { onBiometricVerifyClick?.invoke() },
                    onDigitClick = { digit ->
                        if (enteredPin.length < PinHasher.PIN_LENGTH) {
                            errorMessage = null
                            val updated = enteredPin + digit
                            enteredPin = updated
                            if (updated.length == PinHasher.PIN_LENGTH) {
                                handleCompletePin(updated)
                            }
                        }
                    },
                    onBackspaceClick = {
                        if (enteredPin.isNotEmpty()) {
                            enteredPin = enteredPin.dropLast(1)
                        }
                    }
                )
            }
        }
    }
}
