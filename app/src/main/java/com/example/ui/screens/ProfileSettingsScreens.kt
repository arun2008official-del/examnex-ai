package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.PrototypeMockData
import com.example.data.repository.AuthProviderKind
import com.example.model.AppLanguage
import com.example.model.NotificationPreferences
import com.example.ui.components.*
import com.example.ui.theme.ExamnexTheme
import com.example.viewmodel.ExamnexUiState

@Composable
fun ProfileScreen(
    uiState: ExamnexUiState,
    onSaveProfile: (String, String, String, Int, Int, String) -> Unit,
    onChangeLanguage: (AppLanguage) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ExamnexTheme.colors
    var name by rememberSaveable(uiState.profile.name) { mutableStateOf(uiState.profile.name) }
    var email by rememberSaveable(uiState.profile.email) { mutableStateOf(uiState.profile.email) }
    var targetExamId by rememberSaveable(uiState.profile.targetExamId) { mutableStateOf(uiState.profile.targetExamId) }
    var dailyQuestions by rememberSaveable(uiState.profile.dailyQuestionGoal) { mutableIntStateOf(uiState.profile.dailyQuestionGoal) }
    var dailyMinutes by rememberSaveable(uiState.profile.dailyMinutesGoal) { mutableIntStateOf(uiState.profile.dailyMinutesGoal) }
    var bio by rememberSaveable(uiState.profile.studyBio) { mutableStateOf(uiState.profile.studyBio) }

    val completionPercent = listOf(
        name.isNotBlank(),
        email.isNotBlank(),
        targetExamId.isNotBlank(),
        bio.isNotBlank(),
        dailyQuestions > 0,
    ).count { it } * 20

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(colors.creamBackground),
    ) {
        val isWide = maxWidth >= 760.dp

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(
                start = if (isWide) 28.dp else 16.dp,
                end = if (isWide) 28.dp else 16.dp,
                top = 16.dp,
                bottom = 112.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Column(modifier = Modifier.fillMaxWidth().widthIn(max = 880.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    ExamnexScreenHeader(
                        title = "Student Profile",
                        subtitle = "Manage your target exam, study goals & language preference",
                        onBack = onBack,
                    )

                    ExamnexEditorialCard(backgroundColor = colors.softSage) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            StudentAvatar(size = 64.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(name.ifBlank { "Student" }, style = MaterialTheme.typography.titleLarge, color = colors.primaryText)
                                Text(email, style = MaterialTheme.typography.bodySmall, color = colors.secondaryText)
                                Spacer(Modifier.height(6.dp))
                                Text("Profile Completion: $completionPercent%", style = MaterialTheme.typography.labelMedium, color = colors.deepOlive)
                                Spacer(Modifier.height(4.dp))
                                ExamnexProgressBar(
                                    progress = completionPercent / 100f,
                                    trackColor = colors.surfaceCard,
                                )
                            }
                        }
                    }

                    ExamnexEditorialCard {
                        Text("Student Information", style = MaterialTheme.typography.titleLarge, color = colors.primaryText)
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            label = { Text("Full Name") },
                            modifier = Modifier.fillMaxWidth().testTag("profile_name_input"),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = email,
                            onValueChange = { email = it },
                            label = { Text("Email") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = bio,
                            onValueChange = { bio = it },
                            label = { Text("Preparation Focus Note") },
                            modifier = Modifier.fillMaxWidth(),
                            maxLines = 3,
                            shape = RoundedCornerShape(14.dp),
                        )

                        Spacer(Modifier.height(16.dp))
                        Text("Target Competitive Exam", style = MaterialTheme.typography.titleMedium, color = colors.primaryText)
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            PrototypeMockData.examCategories.forEach { exam ->
                                FilterChip(
                                    selected = targetExamId == exam.id,
                                    onClick = { targetExamId = exam.id },
                                    label = { Text(exam.name) },
                                    shape = RoundedCornerShape(100.dp),
                                )
                            }
                        }

                        Spacer(Modifier.height(16.dp))
                        Text("Daily Study Goal: $dailyQuestions Qs · $dailyMinutes mins", style = MaterialTheme.typography.titleMedium, color = colors.primaryText)
                        Slider(
                            value = dailyQuestions.toFloat(),
                            onValueChange = { dailyQuestions = it.toInt() },
                            valueRange = 10f..60f,
                            steps = 4,
                            colors = SliderDefaults.colors(
                                thumbColor = colors.deepOlive,
                                activeTrackColor = colors.deepOlive,
                            ),
                        )
                        Slider(
                            value = dailyMinutes.toFloat(),
                            onValueChange = { dailyMinutes = it.toInt() },
                            valueRange = 30f..180f,
                            steps = 4,
                            colors = SliderDefaults.colors(
                                thumbColor = colors.sageAccent,
                                activeTrackColor = colors.sageAccent,
                            ),
                        )

                        Spacer(Modifier.height(12.dp))
                        Text("Preferred Coaching Language", style = MaterialTheme.typography.titleMedium, color = colors.primaryText)
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            AppLanguage.entries.forEach { lang ->
                                val selected = uiState.language == lang
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { onChangeLanguage(lang) },
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (selected) colors.deepOlive else colors.surfaceMuted,
                                    border = BorderStroke(1.dp, if (selected) colors.deepOlive else colors.border),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = "${lang.label} (${lang.nativeLabel})",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (selected) colors.onDeepOlive else colors.primaryText,
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(18.dp))
                        ExamnexPrimaryButton(
                            text = "Save Profile Changes",
                            onClick = { onSaveProfile(name, email, targetExamId, dailyQuestions, dailyMinutes, bio) },
                            modifier = Modifier.fillMaxWidth(),
                            icon = Icons.Outlined.Save,
                            testTag = "save_profile_button",
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    uiState: ExamnexUiState,
    onChangeLanguage: (AppLanguage) -> Unit,
    onToggleDarkTheme: (Boolean) -> Unit,
    onUpdateNotifications: ((NotificationPreferences) -> NotificationPreferences) -> Unit,
    onVerifyEmailToken: (String) -> Unit = {},
    onResendVerification: () -> Unit = {},
    onOpenLanding: () -> Unit,
    onLogout: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ExamnexTheme.colors
    var showHelpDialog by remember { mutableStateOf(false) }
    var showLogoutDialog by remember { mutableStateOf(false) }
    var verificationToken by remember { mutableStateOf("") }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(colors.creamBackground),
    ) {
        val isWide = maxWidth >= 760.dp

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(
                start = if (isWide) 28.dp else 16.dp,
                end = if (isWide) 28.dp else 16.dp,
                top = 16.dp,
                bottom = 112.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Column(modifier = Modifier.fillMaxWidth().widthIn(max = 880.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    ExamnexScreenHeader(
                        title = "Settings",
                        subtitle = "Language, theme, notifications & account",
                        onBack = onBack,
                    )

                    // Language
                    ExamnexEditorialCard {
                        Text("Language", style = MaterialTheme.typography.titleLarge, color = colors.primaryText)
                        Text("Applies across AI Teacher and bilingual previews", style = MaterialTheme.typography.bodySmall, color = colors.secondaryText)
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            AppLanguage.entries.forEach { lang ->
                                val selected = uiState.language == lang
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { onChangeLanguage(lang) }
                                        .testTag("settings_lang_${lang.code}"),
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (selected) colors.deepOlive else colors.surfaceMuted,
                                    border = BorderStroke(1.dp, if (selected) colors.deepOlive else colors.border),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = "${lang.label} · ${lang.nativeLabel}",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (selected) colors.onDeepOlive else colors.primaryText,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Theme Settings
                    ExamnexEditorialCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Deep Olive Dark Theme", style = MaterialTheme.typography.titleLarge, color = colors.primaryText)
                                Text(
                                    text = if (uiState.isDarkTheme) "Active: Deep Olive Night mode" else "Active: Warm Cream Editorial mode",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.secondaryText,
                                )
                            }
                            Switch(
                                checked = uiState.isDarkTheme,
                                onCheckedChange = onToggleDarkTheme,
                                modifier = Modifier.testTag("settings_theme_switch"),
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = colors.onDeepOlive,
                                    checkedTrackColor = colors.deepOlive,
                                ),
                            )
                        }
                    }

                    // Notification Settings
                    ExamnexEditorialCard {
                        Text("Notification Preferences", style = MaterialTheme.typography.titleLarge, color = colors.primaryText)
                        Spacer(Modifier.height(10.dp))
                        SettingSwitchRow(
                            title = "Daily Mission Reminder",
                            subtitle = "Gentle morning nudge for your 20-question sprint",
                            checked = uiState.notifications.dailyMissionReminder,
                            onCheckedChange = { v -> onUpdateNotifications { it.copy(dailyMissionReminder = v) } },
                        )
                        HorizontalDivider(color = colors.border, modifier = Modifier.padding(vertical = 6.dp))
                        SettingSwitchRow(
                            title = "Smart Revision Due Alerts",
                            subtitle = "Notify when overdue recall cards accumulate",
                            checked = uiState.notifications.revisionDueAlert,
                            onCheckedChange = { v -> onUpdateNotifications { it.copy(revisionDueAlert = v) } },
                        )
                        HorizontalDivider(color = colors.border, modifier = Modifier.padding(vertical = 6.dp))
                        SettingSwitchRow(
                            title = "Weekly & Monthly Test Schedule",
                            subtitle = "Alerts before Sunday assessments open",
                            checked = uiState.notifications.weeklyTestAlert,
                            onCheckedChange = { v -> onUpdateNotifications { it.copy(weeklyTestAlert = v) } },
                        )
                    }

                    // App Info, Help & Logout
                    ExamnexEditorialCard {
                        Text("App Information & Account", style = MaterialTheme.typography.titleLarge, color = colors.primaryText)
                        Spacer(Modifier.height(10.dp))
                        Text("EXAMNEX AI", style = MaterialTheme.typography.titleSmall, color = colors.primaryText)
                        Text(
                            if (uiState.isRealAuthenticatedUser) {
                                "Signed in as ${uiState.profile.email.ifBlank { uiState.profile.name }}. Progress, tests, mistakes, and flashcards sync automatically."
                            } else {
                                "Offline Sample Preview mode is active. Sign in with Google or email to sync your real progress."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.secondaryText,
                        )
                        if (uiState.isRealAuthenticatedUser &&
                            uiState.authenticatedAccount?.provider == AuthProviderKind.BACKEND_REST &&
                            !uiState.isEmailVerified
                        ) {
                            Spacer(Modifier.height(12.dp))
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = colors.warningSoft,
                                border = BorderStroke(1.dp, colors.warning.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = "Email verification pending",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.primaryText,
                                    )
                                    Text(
                                        text = "Paste the verification token sent to your email or request a fresh one.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.secondaryText,
                                    )
                                    OutlinedTextField(
                                        value = verificationToken,
                                        onValueChange = { verificationToken = it },
                                        label = { Text("Verification Token") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth().testTag("settings_verify_token_input"),
                                        shape = RoundedCornerShape(12.dp),
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        ExamnexPrimaryButton(
                                            text = "Verify Email",
                                            enabled = verificationToken.isNotBlank() && !uiState.isAuthLoading,
                                            onClick = { onVerifyEmailToken(verificationToken) },
                                            modifier = Modifier.weight(1f),
                                            testTag = "settings_verify_email_button",
                                        )
                                        ExamnexSecondaryButton(
                                            text = "Resend",
                                            enabled = !uiState.isAuthLoading,
                                            onClick = onResendVerification,
                                            modifier = Modifier.weight(0.75f),
                                        )
                                    }
                                    uiState.authNotice?.let { notice ->
                                        Text(notice, style = MaterialTheme.typography.bodySmall, color = colors.deepOlive)
                                    }
                                    uiState.authError?.let { err ->
                                        Text(err, style = MaterialTheme.typography.bodySmall, color = colors.error)
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            ExamnexSecondaryButton(
                                text = "Help & Guide",
                                onClick = { showHelpDialog = true },
                                modifier = Modifier.weight(1f),
                                icon = Icons.Outlined.HelpOutline,
                            )
                            ExamnexSecondaryButton(
                                text = "Landing Page",
                                onClick = onOpenLanding,
                                modifier = Modifier.weight(1f),
                                icon = Icons.Outlined.Web,
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = { showLogoutDialog = true },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("logout_button"),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, colors.error.copy(alpha = 0.5f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = colors.errorSoft,
                                contentColor = colors.error,
                            ),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Log Out (Return to Login)", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }

    if (showHelpDialog) {
        AlertDialog(
            onDismissRequest = { showHelpDialog = false },
            containerColor = colors.surfaceCard,
            title = { Text("EXAMNEX AI · Study Guide", color = colors.primaryText, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "• Use the Bottom Navigation Bar (Home, Teacher, Daily, PYQs, More) to switch between primary workspaces.\n• Tap 'More' to open My Exams, Weekly Tests, Monthly Mocks, Mistake Book, Smart Revision, Analytics, Achievements, Profile, and Settings.\n• Incorrect answers in evaluated tests are saved to Mistake Book automatically.",
                    color = colors.secondaryText,
                )
            },
            confirmButton = {
                ExamnexPrimaryButton(text = "Got It", onClick = { showHelpDialog = false })
            },
        )
    }

    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            containerColor = colors.surfaceCard,
            title = { Text("Sign Out of EXAMNEX AI?", color = colors.primaryText, fontWeight = FontWeight.Bold) },
            text = {
                Text("This signs out of your current session and returns you to the Login screen.", color = colors.secondaryText)
            },
            confirmButton = {
                ExamnexPrimaryButton(
                    text = "Log Out",
                    onClick = {
                        showLogoutDialog = false
                        onLogout()
                    },
                )
            },
            dismissButton = {
                TextButton(onClick = { showLogoutDialog = false }) {
                    Text("Cancel", color = colors.deepOlive)
                }
            },
        )
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = ExamnexTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = colors.primaryText)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.secondaryText)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.onDeepOlive,
                checkedTrackColor = colors.deepOlive,
            ),
        )
    }
}
