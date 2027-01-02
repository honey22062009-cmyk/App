package com.example.ui.screens.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.components.StrictBlockerLogo

@Composable
fun LocalProfileGateScreen(
    existingName: String,
    hasPin: Boolean,
    biometricPending: Boolean = false,
    biometricMessage: String? = null,
    onCreateProfile: (String, String) -> Unit,
    onUnlock: (String) -> Boolean,
    onAuthenticated: () -> Unit,
    onLockoutRemainingSeconds: () -> Long = { 0L }
) {
    var name by remember(existingName) { mutableStateOf(existingName) }
    var pin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 440.dp)
                .verticalScroll(rememberScrollState()),
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 30.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                StrictBlockerLogo(size = 78.dp)

                Text(
                    text = when {
                        !hasPin && existingName.isBlank() -> "Create your profile"
                        !hasPin -> "Secure your profile"
                        else -> "Welcome back"
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                if (hasPin) {
                    if (existingName.isNotBlank()) {
                        Text(
                            text = existingName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (biometricPending) {
                        CircularProgressIndicator(
                            modifier = Modifier.padding(top = 8.dp),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Verify it's you",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Use your device fingerprint or face. PIN entry will appear automatically if biometrics are unavailable or cancelled.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            text = biometricMessage ?: "Enter your six-digit app PIN to continue.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = pin,
                            onValueChange = {
                                pin = it.filter(Char::isDigit).take(6)
                                error = null
                            },
                            label = { Text("App PIN") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            isError = error != null
                        )
                        Button(
                            onClick = {
                                if (onUnlock(pin)) {
                                    onAuthenticated()
                                } else {
                                    val waitSeconds = onLockoutRemainingSeconds()
                                    error = if (waitSeconds > 0L) {
                                        "Too many attempts. Try again in $waitSeconds seconds."
                                    } else {
                                        "That PIN is not correct. Try again."
                                    }
                                    pin = ""
                                }
                            },
                            enabled = pin.length == 6,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Unlock")
                        }
                        error?.let {
                            Text(
                                text = it,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                } else {
                    Text(
                        text = "Your profile stays on this device.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it.take(40); error = null },
                        label = { Text("Your name") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { pin = it.filter(Char::isDigit).take(6); error = null },
                        label = { Text("Create a 6-digit PIN") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)
                    )
                    OutlinedTextField(
                        value = confirmPin,
                        onValueChange = { confirmPin = it.filter(Char::isDigit).take(6); error = null },
                        label = { Text("Confirm PIN") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        isError = error != null && confirmPin != pin
                    )
                    Button(
                        onClick = {
                            when {
                                name.trim().length < 2 -> error = "Enter a name with at least 2 characters."
                                pin.length != 6 -> error = "Your PIN must contain 6 digits."
                                pin != confirmPin -> error = "The PINs do not match."
                                else -> onCreateProfile(name.trim(), pin)
                            }
                        },
                        enabled = name.trim().length >= 2 && pin.length == 6 && confirmPin.length == 6,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Create profile")
                    }
                    error?.let {
                        Text(
                            text = it,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
            }
        }
    }
}
