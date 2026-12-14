package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.audio.SoundManager
import com.example.data.CountryCatalog
import com.example.data.LoginHistoryRecord
import com.example.data.UserProfile
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AccountProfileDialog(
    profile: UserProfile,
    loginHistory: List<LoginHistoryRecord> = emptyList(),
    onDismiss: () -> Unit,
    onOpenLoginDialog: () -> Unit,
    onOpenSecurityDialog: () -> Unit,
    onUpdateProfile: (username: String, countryCode: String, avatarEmoji: String) -> Unit = { _, _, _ -> },
    onLogout: () -> Unit,
    onDeleteAccount: () -> Unit
) {
    var editedName by remember(profile.username) { mutableStateOf(profile.username) }
    var selectedCountry by remember(profile.countryCode) {
        mutableStateOf(profile.countryCode.ifBlank { CountryCatalog.defaultCountryCode() })
    }
    var selectedAvatar by remember(profile.avatarEmoji) {
        mutableStateOf(profile.avatarEmoji.ifBlank { "🍬" })
    }
    var showCountryPicker by remember { mutableStateOf(false) }
    var savedFeedback by remember { mutableStateOf(false) }
    var showLogoutConfirm by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val hasChanges = editedName.trim() != profile.username.trim() ||
        selectedCountry != profile.countryCode ||
        selectedAvatar != profile.avatarEmoji

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(26.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1B0F2E)),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .padding(vertical = 12.dp)
                .testTag("account_profile_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = if (profile.isLoggedIn) "PLAYER PROFILE" else "GUEST PROFILE",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFFFFD54F)
                        )
                        Text(
                            text = if (profile.isLoggedIn) {
                                profile.email ?: "Google Cloud Synced"
                            } else {
                                "Edit name, country & avatar"
                            },
                            fontSize = 11.sp,
                            color = Color(0xFFCE93D8),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.14f),
                        modifier = Modifier
                            .size(48.dp)
                            .clickable(onClick = onDismiss)
                            .testTag("profile_close_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("✕", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Avatar Selector Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CountryCatalog.AVATAR_OPTIONS.forEach { emoji ->
                        val isChosen = selectedAvatar == emoji
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isChosen) Color(0xFF7C4DFF) else Color(0xFF281545)
                                )
                                .border(
                                    width = if (isChosen) 2.dp else 1.dp,
                                    color = if (isChosen) Color(0xFFFFD54F) else Color.White.copy(alpha = 0.16f),
                                    shape = CircleShape
                                )
                                .clickable {
                                    SoundManager.playButtonClick()
                                    selectedAvatar = emoji
                                    savedFeedback = false
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(emoji, fontSize = 22.sp)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Display Name Input
                OutlinedTextField(
                    value = editedName,
                    onValueChange = { value ->
                        if (value.length <= 24) {
                            editedName = value
                            savedFeedback = false
                        }
                    },
                    label = { Text("Player Name", color = Color(0xFFCE93D8), fontSize = 12.sp) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = Color(0xFFFFD54F),
                        unfocusedBorderColor = Color.White.copy(alpha = 0.28f),
                        focusedContainerColor = Color(0xFF251342),
                        unfocusedContainerColor = Color(0xFF251342),
                        cursorColor = Color(0xFFFFD54F)
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_name_input")
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Country Picker Field
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF251342),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            SoundManager.playButtonClick()
                            showCountryPicker = true
                        }
                        .testTag("profile_country_picker_button")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Country", fontSize = 11.sp, color = Color(0xFFCE93D8))
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = CountryCatalog.labelForCode(selectedCountry),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                        Text("Change ▾", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFFD54F))
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Save Profile Button
                Button(
                    onClick = {
                        SoundManager.playButtonClick()
                        val clean = editedName.trim().ifBlank { "Player" }
                        editedName = clean
                        onUpdateProfile(clean, selectedCountry, selectedAvatar)
                        savedFeedback = true
                    },
                    enabled = hasChanges || !savedFeedback,
                    shape = RoundedCornerShape(22.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (savedFeedback && !hasChanges) Color(0xFF2E7D32) else Color(0xFF00E676)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("profile_save_button")
                ) {
                    Text(
                        text = if (savedFeedback && !hasChanges) "✓ Profile Saved" else "Save Profile",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (savedFeedback && !hasChanges) Color.White else Color(0xFF102A15)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Compact Progress Summary
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF22133C),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ProfileStatBadge(label = "Level", value = "${profile.highestUnlockedLevel}")
                        ProfileStatBadge(label = "Coins", value = "🟡 ${profile.coins}")
                        ProfileStatBadge(label = "Gems", value = "💎 ${profile.diamonds}")
                        ProfileStatBadge(
                            label = "Sync",
                            value = if (profile.isLoggedIn) "☁️ On" else "📱 Local"
                        )
                    }
                }

                // Recent Sign-In & Sync History (preserved across logins & cloud restore)
                if (loginHistory.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    val timeFmt = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF22133C),
                        border = BorderStroke(1.dp, Color(0xFFFFD54F).copy(alpha = 0.28f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_login_history_section")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "RECENT LOGIN & SYNC HISTORY",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Black,
                                color = Color(0xFFFFD54F)
                            )
                            loginHistory.take(5).forEach { entry ->
                                val badgeLabel = when (entry.eventType) {
                                    "LOGIN" -> "SIGN IN"
                                    "SESSION_RESTORE" -> "RESTORED"
                                    "LOGOUT" -> "LOG OUT"
                                    "ACCOUNT_SWITCH" -> "SWITCH"
                                    else -> "SYNC"
                                }
                                val badgeColor = when (entry.eventType) {
                                    "LOGOUT" -> Color(0xFFEF5350)
                                    "SESSION_RESTORE" -> Color(0xFF26C6DA)
                                    else -> Color(0xFF00E676)
                                }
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
                                            shape = RoundedCornerShape(6.dp),
                                            color = badgeColor.copy(alpha = 0.22f)
                                        ) {
                                            Text(
                                                text = badgeLabel,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Black,
                                                color = badgeColor,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Column {
                                            Text(
                                                text = "Lvl ${entry.restoredLevel} • ${entry.restoredCoins} 🟡",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${entry.displayName} • ${if (entry.syncStatus == "CLOUD_SYNCED") "☁️ Cloud" else "📱 Saved"}",
                                                fontSize = 9.5.sp,
                                                color = Color(0xFFCE93D8),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Text(
                                        text = runCatching { timeFmt.format(Date(entry.timestamp)) }.getOrDefault(""),
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFFB39DDB)
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Account Actions
                if (!profile.isLoggedIn) {
                    Button(
                        onClick = {
                            SoundManager.playButtonClick()
                            onOpenLoginDialog()
                        },
                        shape = RoundedCornerShape(22.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C4DFF)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("profile_google_sign_in_button")
                    ) {
                        Text(
                            text = "Sign In with Google & Sync ☁️",
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            fontSize = 14.sp
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                SoundManager.playButtonClick()
                                onOpenLoginDialog()
                            },
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Text("Switch", fontSize = 13.sp, color = Color.White)
                        }

                        Button(
                            onClick = {
                                SoundManager.playButtonClick()
                                showLogoutConfirm = true
                            },
                            shape = RoundedCornerShape(20.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD32F2F)),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Text("Log Out", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                TextButton(
                    onClick = {
                        SoundManager.playButtonClick()
                        showDeleteConfirm = true
                    }
                ) {
                    Text("Reset / Delete Account Data", fontSize = 11.sp, color = Color(0xFFFF8A80))
                }
            }
        }
    }

    if (showCountryPicker) {
        CountryPickerDialog(
            selectedCode = selectedCountry,
            onDismiss = { showCountryPicker = false },
            onSelect = { code ->
                selectedCountry = code
                savedFeedback = false
                showCountryPicker = false
            }
        )
    }

    if (showLogoutConfirm) {
        AlertDialog(
            onDismissRequest = { showLogoutConfirm = false },
            title = { Text("Confirm Logout") },
            text = { Text("Your cloud progress stays saved in Google. You can sign back in anytime.") },
            confirmButton = {
                Button(
                    onClick = {
                        showLogoutConfirm = false
                        onLogout()
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD32F2F))
                ) {
                    Text("Log Out")
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Account Data") },
            text = { Text("This resets your levels, coins, and profile data. This cannot be undone.") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteAccount()
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB71C1C))
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun ProfileStatBadge(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            fontSize = 13.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Color.White
        )
        Text(
            text = label,
            fontSize = 10.sp,
            color = Color(0xFFB39DDB)
        )
    }
}

@Composable
private fun CountryPickerDialog(
    selectedCode: String,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) CountryCatalog.COUNTRIES
        else CountryCatalog.COUNTRIES.filter {
            it.name.lowercase().contains(q) || it.code.lowercase().contains(q)
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1F1135)),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .heightIn(max = 520.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Select Country",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFFFFD54F)
                    )
                    TextButton(onClick = onDismiss) {
                        Text("Close", color = Color.White)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search country...", color = Color.White.copy(alpha = 0.5f), fontSize = 13.sp) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = Color(0xFFFFD54F),
                        unfocusedBorderColor = Color.White.copy(alpha = 0.25f)
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(10.dp))

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filtered, key = { it.code }) { option ->
                        val isSelected = option.code.equals(selectedCode, ignoreCase = true)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) Color(0xFF45207A) else Color(0xFF281645),
                            border = if (isSelected) BorderStroke(1.5.dp, Color(0xFFFFD54F)) else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    SoundManager.playButtonClick()
                                    onSelect(option.code)
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 11.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(option.flag, fontSize = 20.sp)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = option.name,
                                        color = Color.White,
                                        fontSize = 14.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                    )
                                }
                                Text(
                                    text = option.code,
                                    color = if (isSelected) Color(0xFFFFD54F) else Color(0xFFB39DDB),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
