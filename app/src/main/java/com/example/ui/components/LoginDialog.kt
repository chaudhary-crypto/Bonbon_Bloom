package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.audio.SoundManager
import com.example.auth.AuthErrorInfo
import com.example.auth.GoogleAuthManager
import kotlinx.coroutines.launch

@Composable
fun LoginDialog(
    currentEmail: String?,
    onDismiss: () -> Unit,
    onLoginWithGoogle: (email: String, displayName: String, photoUrl: String?, authUid: String?) -> Unit,
    onContinueAsGuest: () -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current

    var isLoading by remember { mutableStateOf(false) }
    var loadingMessage by remember { mutableStateOf("Connecting with Google...") }
    var errorInfo by remember { mutableStateOf<AuthErrorInfo?>(null) }
    var showTechnicalDetails by remember { mutableStateOf(false) }
    var sha1Copied by remember { mutableStateOf(false) }
    val installedSha1 = remember(context) { GoogleAuthManager.getAppSigningSha1(context) }

    // If a browser OAuth session completes while the dialog is open (via Activity onResume recovery),
    // automatically dismiss so the user lands smoothly on their signed-in profile.
    LaunchedEffect(currentEmail) {
        if (!currentEmail.isNullOrBlank() && isLoading) {
            isLoading = false
            onDismiss()
        }
    }

    fun triggerGoogleSignIn() {
        SoundManager.playButtonClick()
        errorInfo = null
        showTechnicalDetails = false
        sha1Copied = false
        isLoading = true
        loadingMessage = "Connecting with Google..."
        val startedAt = System.currentTimeMillis()

        coroutineScope.launch {
            val targetAct = GoogleAuthManager.findActivity(context)
            if (targetAct == null) {
                isLoading = false
                errorInfo = AuthErrorInfo(
                    userMessage = "Unable to open Google Sign-In because the active window is unavailable.",
                    technicalCode = "NO_ACTIVITY",
                    technicalDetail = "Activity reference was null.",
                    isUserCancellation = false,
                    suggestBrowserFallback = false,
                    likelySha1Mismatch = false
                )
                return@launch
            }

            val result = GoogleAuthManager.signInWithGoogle(targetAct)
            val elapsedMs = System.currentTimeMillis() - startedAt
            isLoading = false
            if (result.isSuccess) {
                val firebaseUser = result.getOrNull()
                val googleEmail = firebaseUser?.email
                if (firebaseUser == null || googleEmail.isNullOrBlank()) {
                    errorInfo = AuthErrorInfo(
                        userMessage = "Google account did not return an email address. Please choose another Google account.",
                        technicalCode = "MISSING_EMAIL",
                        technicalDetail = "FirebaseUser email was null or blank.",
                        isUserCancellation = false,
                        suggestBrowserFallback = true,
                        likelySha1Mismatch = false
                    )
                    return@launch
                }
                val displayName = firebaseUser.displayName?.takeIf { it.isNotBlank() }
                    ?: googleEmail.substringBefore("@")
                onLoginWithGoogle(
                    googleEmail,
                    displayName,
                    firebaseUser.photoUrl?.toString(),
                    firebaseUser.uid
                )
                SoundManager.playLevelWin()
                onDismiss()
            } else {
                val parsed = GoogleAuthManager.formatAuthErrorInfo(
                    error = result.exceptionOrNull(),
                    fromBrowserFlow = false,
                    elapsedMs = elapsedMs
                )
                errorInfo = parsed
                if (parsed.likelySha1Mismatch) {
                    showTechnicalDetails = false
                }
            }
        }
    }

    fun triggerGoogleWebSignIn() {
        SoundManager.playButtonClick()
        errorInfo = null
        showTechnicalDetails = false
        sha1Copied = false
        isLoading = true
        loadingMessage = "Opening Google Browser Sign-In..."
        val startedAt = System.currentTimeMillis()

        coroutineScope.launch {
            val targetAct = GoogleAuthManager.findActivity(context)
            if (targetAct == null) {
                isLoading = false
                errorInfo = AuthErrorInfo(
                    userMessage = "Unable to open Google Browser Sign-In because the active window is unavailable.",
                    technicalCode = "NO_ACTIVITY",
                    technicalDetail = "Activity reference was null.",
                    isUserCancellation = false,
                    suggestBrowserFallback = false,
                    likelySha1Mismatch = false
                )
                return@launch
            }

            val result = GoogleAuthManager.signInWithGoogleWebFallback(targetAct)
            val elapsedMs = System.currentTimeMillis() - startedAt
            isLoading = false
            if (result.isSuccess) {
                val firebaseUser = result.getOrNull()
                val googleEmail = firebaseUser?.email
                if (firebaseUser == null || googleEmail.isNullOrBlank()) {
                    errorInfo = AuthErrorInfo(
                        userMessage = "Google account did not return an email address. Please choose another Google account.",
                        technicalCode = "MISSING_EMAIL",
                        technicalDetail = "FirebaseUser email was null or blank.",
                        isUserCancellation = false,
                        suggestBrowserFallback = false,
                        likelySha1Mismatch = false
                    )
                    return@launch
                }
                val displayName = firebaseUser.displayName?.takeIf { it.isNotBlank() }
                    ?: googleEmail.substringBefore("@")
                onLoginWithGoogle(
                    googleEmail,
                    displayName,
                    firebaseUser.photoUrl?.toString(),
                    firebaseUser.uid
                )
                SoundManager.playLevelWin()
                onDismiss()
            } else {
                errorInfo = GoogleAuthManager.formatAuthErrorInfo(
                    error = result.exceptionOrNull(),
                    fromBrowserFlow = true,
                    elapsedMs = elapsedMs
                )
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 18.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1035)),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp)
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color(0xFF7C4DFF).copy(alpha = 0.35f),
                                modifier = Modifier.size(42.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text("🍬", fontSize = 22.sp)
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Player Account",
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White
                                )
                                Text(
                                    text = if (currentEmail.isNullOrBlank()) {
                                        "Cloud backup & cross-device sync"
                                    } else {
                                        "Signed in: $currentEmail"
                                    },
                                    fontSize = 11.sp,
                                    color = Color(0xFFB388FF)
                                )
                            }
                        }
                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.15f),
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clickable(onClick = onDismiss)
                                    .testTag("login_close_button")
                            ) {
                                Text("✕", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    if (isLoading) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(170.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator(color = Color(0xFFFFD54F), modifier = Modifier.size(44.dp))
                                Spacer(modifier = Modifier.height(14.dp))
                                Text(
                                    text = loadingMessage,
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Color(0xFF2C164D),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Sign in with Google to enable encrypted Firestore cloud saves, restore purchases across devices, and protect your VIP subscription.",
                                    fontSize = 12.sp,
                                    color = Color(0xFFE1BEE7),
                                    lineHeight = 16.sp,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }

                            errorInfo?.let { info ->
                                val bgColor = if (info.isUserCancellation) Color(0xFF3E2D16) else Color(0xFF4A1822)
                                val fgColor = if (info.isUserCancellation) Color(0xFFFFE082) else Color(0xFFFF8A80)
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = bgColor,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("login_error_banner")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = info.userMessage,
                                            color = fgColor,
                                            fontSize = 12.sp,
                                            lineHeight = 16.sp
                                        )

                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    showTechnicalDetails = !showTechnicalDetails
                                                }
                                                .padding(vertical = 2.dp)
                                                .testTag("login_technical_details_toggle"),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Code: ${info.technicalCode}",
                                                color = Color.White.copy(alpha = 0.72f),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = if (showTechnicalDetails) "Hide Details ▲" else "Technical Details ▼",
                                                color = Color(0xFFFFD54F),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }

                                        AnimatedVisibility(visible = showTechnicalDetails) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .background(
                                                        Color.Black.copy(alpha = 0.28f),
                                                        RoundedCornerShape(10.dp)
                                                    )
                                                    .padding(10.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = info.technicalDetail.take(180),
                                                    color = Color.White.copy(alpha = 0.85f),
                                                    fontSize = 10.5.sp,
                                                    lineHeight = 14.sp
                                                )
                                                installedSha1?.let { sha1 ->
                                                    HorizontalDivider(color = Color.White.copy(alpha = 0.14f))
                                                    Text(
                                                        text = "Installed Build SHA-1:",
                                                        color = Color(0xFFFFD54F),
                                                        fontSize = 10.5.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                    Text(
                                                        text = sha1,
                                                        color = Color.White,
                                                        fontSize = 10.sp,
                                                        fontFamily = FontFamily.Monospace,
                                                        lineHeight = 13.sp
                                                    )
                                                    OutlinedButton(
                                                        onClick = {
                                                            clipboardManager.setText(AnnotatedString(sha1))
                                                            sha1Copied = true
                                                        },
                                                        shape = RoundedCornerShape(14.dp),
                                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                                        colors = ButtonDefaults.outlinedButtonColors(
                                                            contentColor = Color(0xFFFFD54F)
                                                        ),
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .heightIn(min = 40.dp)
                                                            .testTag("copy_signing_sha1_button")
                                                    ) {
                                                        Text(
                                                            text = if (sha1Copied) "✓ SHA-1 Copied to Clipboard" else "📋 Copy Signing SHA-1",
                                                            fontSize = 11.5.sp,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = Color.White,
                                shadowElevation = 4.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("google_sign_in_button")
                                    .clickable { triggerGoogleSignIn() }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Text("🔵", fontSize = 18.sp)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = if (errorInfo != null) "Retry Google Sign-In" else "Continue with Google",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF1F1F1F)
                                    )
                                }
                            }

                            OutlinedButton(
                                onClick = { triggerGoogleWebSignIn() },
                                shape = RoundedCornerShape(22.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFFD54F)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("google_browser_sign_in_button")
                            ) {
                                Text(
                                    text = "🌐 Sign in via Google Browser",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                HorizontalDivider(modifier = Modifier.weight(1f), color = Color.White.copy(alpha = 0.2f))
                                Text(
                                    text = "  OR  ",
                                    color = Color.White.copy(alpha = 0.6f),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                HorizontalDivider(modifier = Modifier.weight(1f), color = Color.White.copy(alpha = 0.2f))
                            }

                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = Color(0xFF7C4DFF),
                                shadowElevation = 6.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("guest_play_button")
                                    .clickable {
                                        SoundManager.playButtonClick()
                                        onContinueAsGuest()
                                        onDismiss()
                                    }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.horizontalGradient(
                                                listOf(Color(0xFF8E24AA), Color(0xFFE91E63))
                                            )
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        Text("⚡", fontSize = 20.sp)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "Play as Guest (Local Only)",
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Black,
                                            color = Color.White
                                        )
                                    }
                                }
                            }

                            Text(
                                text = "Guest progress stays on this device only. Cloud backup & cross-device VIP sync require Google Sign-In.",
                                fontSize = 11.sp,
                                color = Color(0xFFB388FF),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("🛡️", fontSize = 12.sp)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Credential Manager Secured • Fair Play Protected",
                            fontSize = 10.sp,
                            color = Color.Gray
                        )
                    }
                }
            }
        }
    }
}
