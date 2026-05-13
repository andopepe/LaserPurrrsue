//package com.laserpurrrsue.app.ui.forgot
//
//import androidx.compose.foundation.layout.Arrangement
//import androidx.compose.foundation.layout.Box
//import androidx.compose.foundation.layout.Column
//import androidx.compose.foundation.layout.fillMaxSize
//import androidx.compose.foundation.layout.fillMaxWidth
//import androidx.compose.foundation.layout.padding
//import androidx.compose.foundation.layout.size
//import androidx.compose.foundation.layout.widthIn
//import androidx.compose.foundation.layout.Row
//import androidx.compose.foundation.text.KeyboardOptions
//import androidx.compose.foundation.rememberScrollState
//import androidx.compose.foundation.verticalScroll
//import androidx.compose.material.icons.Icons
//import androidx.compose.material.icons.filled.ArrowBack
//import androidx.compose.material3.Button
//import androidx.compose.material3.Card
//import androidx.compose.material3.CardDefaults
//import androidx.compose.material3.Icon
//import androidx.compose.material3.IconButton
//import androidx.compose.material3.OutlinedTextField
//import androidx.compose.material3.Scaffold
//import androidx.compose.material3.Text
//import androidx.compose.material3.TextButton
//import androidx.compose.material3.MaterialTheme
//import androidx.compose.material3.CircularProgressIndicator
//import androidx.compose.runtime.Composable
//import androidx.compose.runtime.mutableStateOf
//import androidx.compose.runtime.remember
//import androidx.compose.runtime.getValue
//import androidx.compose.runtime.setValue
//import androidx.compose.ui.Alignment
//import androidx.compose.ui.Modifier
//import androidx.compose.ui.text.input.KeyboardType
//import androidx.compose.ui.text.style.TextAlign
//import androidx.compose.ui.unit.dp
//
//@Composable
//fun ForgotPasswordScreen(
//    onBack: () -> Unit
//) {
//    var email by remember { mutableStateOf("") }
//    var code by remember { mutableStateOf("") }
//    var step by remember { mutableStateOf(1) } // 1=email, 2=code
//    var error by remember { mutableStateOf<String?>(null) }
//    var isSending by remember { mutableStateOf(false) }
//
//    fun validateEmail(): String? {
//        val trimmed = email.trim()
//        if (trimmed.isEmpty()) return "Email is required."
//        if (!trimmed.contains("@") || !trimmed.contains(".")) return "Enter a valid email address."
//        return null
//    }
//
//    Scaffold { pad ->
//        Box(
//            modifier = Modifier
//                .fillMaxSize()
//                .padding(pad)
//        ) {
//            Column(
//                modifier = Modifier
//                    .fillMaxSize()
//                    .padding(horizontal = 20.dp)
//                    .verticalScroll(rememberScrollState())
//                    .align(Alignment.Center),
//                verticalArrangement = Arrangement.spacedBy(16.dp),
//                horizontalAlignment = Alignment.CenterHorizontally
//            ) {
//                RowHeader(
//                    title = "Forgot Password",
//                    onBack = onBack
//                )
//
//                Text(
//                    text = if (step == 1) "Enter your account email." else "Enter the verification code.",
//                    style = MaterialTheme.typography.bodyLarge,
//                    color = MaterialTheme.colorScheme.onSurfaceVariant,
//                    textAlign = TextAlign.Center
//                )
//
//                Card(
//                    modifier = Modifier.fillMaxWidth(),
//                    colors = CardDefaults.cardColors(
//                        containerColor = MaterialTheme.colorScheme.surfaceContainer
//                    )
//                ) {
//                    Column(
//                        modifier = Modifier.padding(16.dp),
//                        verticalArrangement = Arrangement.spacedBy(12.dp)
//                    ) {
//                        if (step == 1) {
//                            OutlinedTextField(
//                                value = email,
//                                onValueChange = {
//                                    email = it
//                                    error = null
//                                },
//                                label = { Text("Email") },
//                                singleLine = true,
//                                keyboardOptions = KeyboardOptions(
//                                    keyboardType = KeyboardType.Email
//                                ),
//                                modifier = Modifier.fillMaxWidth()
//                            )
//
//                            if (error != null) {
//                                Text(
//                                    text = error!!,
//                                    color = MaterialTheme.colorScheme.error,
//                                    style = MaterialTheme.typography.bodySmall
//                                )
//                            }
//
//                            Button(
//                                onClick = {
//                                    val e = validateEmail()
//                                    error = e
//                                    if (e != null) return@Button
//                                    isSending = true
//                                    // Placeholder: no backend yet. Mimic "sent".
//                                    step = 2
//                                    isSending = false
//                                },
//                                enabled = !isSending,
//                                modifier = Modifier.fillMaxWidth()
//                            ) {
//                                if (isSending) {
//                                    CircularProgressIndicator(
//                                        modifier = Modifier.size(18.dp),
//                                        strokeWidth = 2.dp
//                                    )
//                                } else {
//                                    Text("Send Verification Code")
//                                }
//                            }
//                        } else {
//                            OutlinedTextField(
//                                value = code,
//                                onValueChange = {
//                                    code = it
//                                    error = null
//                                },
//                                label = { Text("Verification code") },
//                                singleLine = true,
//                                keyboardOptions = KeyboardOptions(
//                                    keyboardType = KeyboardType.Number
//                                ),
//                                modifier = Modifier.fillMaxWidth()
//                            )
//
//                            if (error != null) {
//                                Text(
//                                    text = error!!,
//                                    color = MaterialTheme.colorScheme.error,
//                                    style = MaterialTheme.typography.bodySmall
//                                )
//                            } else {
//                                Text(
//                                    text = "We sent a code to ${email.trim()}.",
//                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
//                                    style = MaterialTheme.typography.bodySmall
//                                )
//                            }
//
//                            Button(
//                                onClick = {
//                                    if (code.isBlank()) {
//                                        error = "Enter the verification code."
//                                        return@Button
//                                    }
//                                    // Placeholder: verification success.
//                                    onBack()
//                                },
//                                enabled = code.isNotBlank(),
//                                modifier = Modifier.fillMaxWidth()
//                            ) {
//                                Text("Verify")
//                            }
//
//                            TextButton(onClick = { step = 1 }) {
//                                Text("Resend / Change email")
//                            }
//                        }
//                    }
//                }
//            }
//        }
//    }
//}
//
//@Composable
//private fun RowHeader(
//    title: String,
//    onBack: () -> Unit
//) {
//    Column(
//        modifier = Modifier.widthIn(max = 360.dp),
//        verticalArrangement = Arrangement.spacedBy(8.dp)
//    ) {
//        Row(
//            verticalAlignment = Alignment.CenterVertically
//        ) {
//            IconButton(onClick = onBack) {
//                Icon(imageVector = Icons.Filled.ArrowBack, contentDescription = "Back")
//            }
//            Text(
//                text = title,
//                style = MaterialTheme.typography.headlineSmall
//            )
//        }
//    }
//}
//
// For future implementation: need to properly send verification code to user's email
