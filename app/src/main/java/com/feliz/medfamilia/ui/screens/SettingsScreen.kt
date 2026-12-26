package com.feliz.medfamilia.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.feliz.medfamilia.BuildConfig
import com.feliz.medfamilia.R
import com.feliz.medfamilia.util.AppLocaleManager
import com.feliz.medfamilia.data.model.PresenceVisibilityMode
import com.feliz.medfamilia.data.model.User
import com.feliz.medfamilia.data.repository.FirebaseRepository
import com.feliz.medfamilia.ui.components.ActionButtonLabel
import com.feliz.medfamilia.ui.components.LanguageFlagBadge
import com.feliz.medfamilia.ui.components.LanguageSelectorDialog
import com.feliz.medfamilia.ui.components.ThemeModeSelector
import com.feliz.medfamilia.ui.components.UserAvatar
import com.feliz.medfamilia.ui.components.chat.PresencePrivacyConfigSection
import com.feliz.medfamilia.ui.components.designsystem.MedCard
import com.feliz.medfamilia.ui.components.designsystem.MedInfoRow
import com.feliz.medfamilia.ui.components.designsystem.MedNavRow
import com.feliz.medfamilia.ui.components.designsystem.MedScaffold
import com.feliz.medfamilia.ui.components.designsystem.MedSectionCard
import com.feliz.medfamilia.ui.components.designsystem.MedSwitchRow
import com.feliz.medfamilia.ui.components.help.HelpTopic
import com.feliz.medfamilia.ui.theme.MedIcons
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.util.NotificationHelper
import com.feliz.medfamilia.util.PresenceManager
import com.feliz.medfamilia.util.SettingsManager
import com.feliz.medfamilia.util.SoundManager
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenDrawer: () -> Unit = {},
    onThemeChanged: (Boolean) -> Unit = {},
    onOpenAboutInnovatech: () -> Unit = {},
    onOpenAboutMedFamily: () -> Unit = {},
    onOpenUserGuide: () -> Unit = {},
    onOpenMedFamilyFaq: () -> Unit = {},
    onOpenInnovatechFaq: () -> Unit = {},
    onOpenLegalCenter: () -> Unit = {},
    onOpenLegalDocument: (String) -> Unit = {},
    onOpenCredits: () -> Unit = {},
    onOpenLicenses: () -> Unit = {},
    onOpenChangePassword: () -> Unit = {},
    onOpenChangeUsername: () -> Unit = {},
    onOpenChangeEmail: () -> Unit = {},
    onOpenForgotPassword: () -> Unit = {},
    onOpenAvatarPicker: () -> Unit = {},
    onOpenProfile: () -> Unit = {},
    onOpenAuditLog: () -> Unit = {},
    onOpenFeedback: (String) -> Unit = {},
    onOpenSupport: () -> Unit = {},
    onLogout: () -> Unit = {}
) {
    val context = LocalContext.current
    val darkTheme = MedTheme.isDark
    val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
    val scope = rememberCoroutineScope()
    val repository = remember { FirebaseRepository() }
    val auth = remember { FirebaseAuth.getInstance() }
    val authUser = auth.currentUser
    val isGoogleProvider = authUser?.providerData?.any { it.providerId == "google.com" } == true
    val isPasswordProvider = authUser?.providerData?.any { it.providerId == "password" } == true
    val isEmailVerified = authUser?.isEmailVerified == true

    var currentUser by remember { mutableStateOf<User?>(null) }
    var userEmail by remember { mutableStateOf(authUser?.email ?: "") }
    var userName by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    val lifecycleOwner = LocalLifecycleOwner.current

    val themeMode by SettingsManager.themeModeFlow.collectAsState()
    var timeFormatMode by remember { mutableStateOf(SettingsManager.getTimeFormatMode()) }
    val selectedLanguage by SettingsManager.languageFlow.collectAsState()
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showTimeFormatDialog by remember { mutableStateOf(false) }

    var notificaciones by remember { mutableStateOf(SettingsManager.areNotificationsEnabled()) }
    var popupMode by remember { mutableStateOf(SettingsManager.getPopupMode()) }
    var showPopupDialog by remember { mutableStateOf(false) }
    var reminderFrequency by remember { mutableStateOf(SettingsManager.getReminderFrequency()) }
    var showFrequencyDialog by remember { mutableStateOf(false) }

    var notifMedReminders by remember { mutableStateOf(SettingsManager.isNotifMedRemindersEnabled()) }
    var notifUpcomingDoses by remember { mutableStateOf(SettingsManager.isNotifUpcomingDosesEnabled()) }
    var notifMinutesBefore by remember { mutableIntStateOf(SettingsManager.getNotifMinutesBefore()) }
    var showLeadTimeDialog by remember { mutableStateOf(false) }
    var notifPendingDoses by remember { mutableStateOf(SettingsManager.isNotifPendingDosesEnabled()) }
    var notifMissedDoses by remember { mutableStateOf(SettingsManager.isNotifMissedDosesEnabled()) }
    var notifTreatmentReminders by remember { mutableStateOf(SettingsManager.isNotifTreatmentRemindersEnabled()) }
    var notifStockAlerts by remember { mutableStateOf(SettingsManager.isNotifStockAlertsEnabled()) }
    var notifFamily by remember { mutableStateOf(SettingsManager.isNotifFamilyEnabled()) }
    var notifInfo by remember { mutableStateOf(SettingsManager.isNotifInfoEnabled()) }
    var vibrationEnabled by remember { mutableStateOf(SettingsManager.isVibrationEnabled()) }
    var quietHoursEnabled by remember { mutableStateOf(SettingsManager.isQuietHoursEnabled()) }
    var quietHoursStart by remember { mutableStateOf(SettingsManager.getQuietHoursStart()) }
    var quietHoursEnd by remember { mutableStateOf(SettingsManager.getQuietHoursEnd()) }
    var showQuietStartPicker by remember { mutableStateOf(false) }
    var showQuietEndPicker by remember { mutableStateOf(false) }
    var weekendNotifEnabled by remember { mutableStateOf(SettingsManager.isWeekendNotifEnabled()) }
    fun checkExactAlarmsAllowed(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(android.content.Context.ALARM_SERVICE) as android.app.AlarmManager)
                .canScheduleExactAlarms()
        } else true
    fun checkBatteryUnrestricted(): Boolean {
        val pm = context.getSystemService(android.content.Context.POWER_SERVICE) as android.os.PowerManager
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }
    var exactAlarmsAllowed by remember { mutableStateOf(checkExactAlarmsAllowed()) }
    var batteryUnrestricted by remember { mutableStateOf(checkBatteryUnrestricted()) }
    var presenceVisibility by remember { mutableStateOf(PresenceManager.currentVisibility()) }
    var presenceAwayMinutes by remember { mutableIntStateOf(PresenceManager.currentAwayMinutes()) }
    var showPresencePrivacyDialog by remember { mutableStateOf(false) }

    var showLogoutDialog by remember { mutableStateOf(false) }
    var showSecurityInfo by remember { mutableStateOf(false) }

    suspend fun refreshCurrentUserProfile() {
        val uid = repository.getCurrentUserId()
        if (uid != null) {
            val user = repository.getUser(uid)
            currentUser = user
            userName = user?.nombre ?: (authUser?.displayName ?: "")
            username = user?.username ?: ""
            userEmail = authUser?.email ?: user?.email ?: ""
        }
    }

    LaunchedEffect(Unit) {
        refreshCurrentUserProfile()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                exactAlarmsAllowed = checkExactAlarmsAllowed()
                batteryUnrestricted = checkBatteryUnrestricted()
                scope.launch { refreshCurrentUserProfile() }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun openAppNotificationSettings() {
        val intent = Intent().apply {
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O -> {
                    action = Settings.ACTION_APP_NOTIFICATION_SETTINGS
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                }
                else -> {
                    action = Settings.ACTION_APPLICATION_DETAILS_SETTINGS
                    data = Uri.parse("package:${context.packageName}")
                }
            }
        }
        context.startActivity(intent)
    }

    fun openExactAlarmSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.parse("package:${context.packageName}")
            }
            runCatching { context.startActivity(intent) }.onFailure {
                runCatching {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.parse("package:${context.packageName}")
                        }
                    )
                }
            }
        } else {
            openAppNotificationSettings()
        }
    }

    fun openBatteryOptimizationSettings() {
        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        runCatching { context.startActivity(intent) }.onFailure {
            runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
                .onFailure {
                    runCatching {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.parse("package:${context.packageName}")
                            }
                        )
                    }
                }
        }
    }

    if (showTimeFormatDialog) {
        val sysPreview = if (android.text.format.DateFormat.is24HourFormat(context)) {
            stringResource(R.string.settings_time_preview_24h)
        } else {
            stringResource(R.string.settings_time_preview_12h)
        }
        com.feliz.medfamilia.ui.components.SettingsChoiceBottomSheet(
            title = stringResource(R.string.settings_time_format_title),
            subtitle = stringResource(R.string.settings_time_picker_note),
            options = listOf(
                com.feliz.medfamilia.ui.components.SettingsChoiceOption(
                    value = "12h",
                    title = stringResource(R.string.settings_time_12h),
                    description = stringResource(R.string.settings_time_12h_desc),
                    preview = stringResource(R.string.settings_time_preview_fmt, stringResource(R.string.settings_time_preview_12h))
                ),
                com.feliz.medfamilia.ui.components.SettingsChoiceOption(
                    value = "24h",
                    title = stringResource(R.string.settings_time_24h),
                    description = stringResource(R.string.settings_time_24h_desc),
                    preview = stringResource(R.string.settings_time_preview_fmt, stringResource(R.string.settings_time_preview_24h))
                ),
                com.feliz.medfamilia.ui.components.SettingsChoiceOption(
                    value = "system",
                    title = stringResource(R.string.settings_time_system),
                    description = stringResource(R.string.settings_time_system_desc),
                    preview = stringResource(R.string.settings_time_preview_fmt, sysPreview)
                )
            ),
            selectedValue = timeFormatMode,
            onSelect = { mode ->
                timeFormatMode = mode
                SettingsManager.setTimeFormatMode(mode)
                showTimeFormatDialog = false
            },
            onDismiss = { showTimeFormatDialog = false }
        )
    }

    if (showPopupDialog) {
        com.feliz.medfamilia.ui.components.SettingsChoiceBottomSheet(
            title = stringResource(R.string.settings_notif_method),
            subtitle = stringResource(R.string.settings_popup_note),
            options = listOf(
                com.feliz.medfamilia.ui.components.SettingsChoiceOption(
                    value = "both",
                    title = stringResource(R.string.settings_popup_both),
                    description = stringResource(R.string.settings_popup_both_desc),
                    example = stringResource(R.string.settings_popup_both_ex)
                ),
                com.feliz.medfamilia.ui.components.SettingsChoiceOption(
                    value = "panel",
                    title = stringResource(R.string.settings_popup_panel),
                    description = stringResource(R.string.settings_popup_panel_desc),
                    example = stringResource(R.string.settings_popup_panel_ex)
                ),
                com.feliz.medfamilia.ui.components.SettingsChoiceOption(
                    value = "popup",
                    title = stringResource(R.string.settings_popup_popup),
                    description = stringResource(R.string.settings_popup_popup_desc),
                    example = stringResource(R.string.settings_popup_popup_ex)
                ),
                com.feliz.medfamilia.ui.components.SettingsChoiceOption(
                    value = "none",
                    title = stringResource(R.string.settings_popup_none),
                    description = stringResource(R.string.settings_popup_none_desc),
                    example = stringResource(R.string.settings_popup_none_ex)
                )
            ),
            selectedValue = popupMode,
            onSelect = { mode ->
                popupMode = mode
                SettingsManager.setPopupMode(mode)
                NotificationHelper.recreateChannelsForPopupMode(context)
                showPopupDialog = false
            },
            onDismiss = { showPopupDialog = false }
        )
    }

    if (showLanguageDialog) {
        val comingSoonToast = stringResource(R.string.settings_language_coming_soon_toast)
        LanguageSelectorDialog(
            languages = AppLocaleManager.ALL_LANGUAGE_OPTIONS,
            selectedLanguage = selectedLanguage,
            onSelectLanguage = { code ->
                showLanguageDialog = false
                AppLocaleManager.selectLanguage(context, code)
            },
            onComingSoonClick = {
                Toast.makeText(context, comingSoonToast, Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showLanguageDialog = false }
        )
    }

    if (showLeadTimeDialog) {
        val baseDose = java.time.LocalTime.of(8, 0)
        val leadOptions = listOf(0, 5, 10, 15, 30, 60, 120)
        com.feliz.medfamilia.ui.components.SettingsChoiceBottomSheet(
            title = stringResource(R.string.settings_notif_lead_time),
            subtitle = stringResource(R.string.settings_notif_lead_time_note),
            options = leadOptions.map { mins ->
                val triggerText = com.feliz.medfamilia.util.MedicationFormSpec.formatHhMm(baseDose.minusMinutes(mins.toLong()))
                com.feliz.medfamilia.ui.components.SettingsChoiceOption(
                    value = mins,
                    title = leadTimeLabel(context, mins),
                    description = if (mins == 0) {
                        stringResource(R.string.settings_lead_off_desc)
                    } else {
                        stringResource(R.string.settings_lead_min_desc)
                    },
                    example = if (mins == 0) {
                        stringResource(R.string.settings_lead_off_ex)
                    } else {
                        stringResource(R.string.settings_lead_ex_fmt, triggerText)
                    }
                )
            },
            selectedValue = notifMinutesBefore,
            onSelect = { mins ->
                notifMinutesBefore = mins
                SettingsManager.setNotifMinutesBefore(mins)
                com.feliz.medfamilia.util.ReminderRescheduleWorker.enqueueNow(context)
                showLeadTimeDialog = false
            },
            onDismiss = { showLeadTimeDialog = false }
        )
    }

    if (showQuietStartPicker) {
        com.feliz.medfamilia.ui.components.MedTimePickerDialog(
            initialTime = quietHoursStart,
            title = stringResource(R.string.settings_quiet_hours_start),
            onConfirm = { hhMm ->
                quietHoursStart = hhMm
                SettingsManager.setQuietHoursStart(hhMm)
                showQuietStartPicker = false
            },
            onDismiss = { showQuietStartPicker = false }
        )
    }

    if (showQuietEndPicker) {
        com.feliz.medfamilia.ui.components.MedTimePickerDialog(
            initialTime = quietHoursEnd,
            title = stringResource(R.string.settings_quiet_hours_end),
            onConfirm = { hhMm ->
                quietHoursEnd = hhMm
                SettingsManager.setQuietHoursEnd(hhMm)
                showQuietEndPicker = false
            },
            onDismiss = { showQuietEndPicker = false }
        )
    }

    if (showFrequencyDialog) {
        com.feliz.medfamilia.ui.components.SettingsChoiceBottomSheet(
            title = stringResource(R.string.settings_reminder_frequency),
            subtitle = stringResource(R.string.settings_reminder_frequency_note),
            options = listOf(
                com.feliz.medfamilia.ui.components.SettingsChoiceOption("daily", stringResource(R.string.settings_freq_daily), stringResource(R.string.settings_freq_daily_desc)),
                com.feliz.medfamilia.ui.components.SettingsChoiceOption("3_days", stringResource(R.string.settings_freq_3_days), stringResource(R.string.settings_freq_3_days_desc)),
                com.feliz.medfamilia.ui.components.SettingsChoiceOption("5_days", stringResource(R.string.settings_freq_5_days), stringResource(R.string.settings_freq_5_days_desc)),
                com.feliz.medfamilia.ui.components.SettingsChoiceOption("weekly", stringResource(R.string.settings_freq_weekly), stringResource(R.string.settings_freq_weekly_desc)),
                com.feliz.medfamilia.ui.components.SettingsChoiceOption("2_weeks", stringResource(R.string.settings_freq_2_weeks), stringResource(R.string.settings_freq_2_weeks_desc)),
                com.feliz.medfamilia.ui.components.SettingsChoiceOption("off", stringResource(R.string.settings_freq_off), stringResource(R.string.settings_freq_off_desc))
            ),
            selectedValue = reminderFrequency,
            onSelect = { freq ->
                reminderFrequency = freq
                SettingsManager.setReminderFrequency(freq)
                com.feliz.medfamilia.util.PeriodicReminderWorker.syncSchedule(context)
                showFrequencyDialog = false
            },
            onDismiss = { showFrequencyDialog = false }
        )
    }

    if (showPresencePrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPresencePrivacyDialog = false },
            shape = RoundedCornerShape(20.dp),
            title = { Text(stringResource(R.string.settings_presence_privacy_title), fontWeight = FontWeight.Bold) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    PresencePrivacyConfigSection(
                        selectedVisibility = presenceVisibility,
                        awayMinutes = presenceAwayMinutes,
                        onSelectVisibility = { mode ->
                            presenceVisibility = mode
                            scope.launch { PresenceManager.saveUserPresencePrivacy(mode, presenceAwayMinutes) }
                        },
                        onSelectAwayMinutes = { mins ->
                            presenceAwayMinutes = mins
                            scope.launch { PresenceManager.saveUserPresencePrivacy(presenceVisibility, mins) }
                        }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showPresencePrivacyDialog = false }) { ActionButtonLabel(stringResource(R.string.action_done), Icons.Default.Check) }
            }
        )
    }

    if (showLogoutDialog) {
        AlertDialog(onDismissRequest = { showLogoutDialog = false }, shape = RoundedCornerShape(20.dp),
            title = { Text(stringResource(R.string.logout_title), fontWeight = FontWeight.SemiBold) },
            text = { Text(stringResource(R.string.logout_device_confirm_message)) },
            confirmButton = { TextButton(onClick = { showLogoutDialog = false; onLogout() }) { ActionButtonLabel(stringResource(R.string.action_logout), Icons.AutoMirrored.Filled.Logout, color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { showLogoutDialog = false }) { ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close) } })
    }

    if (showSecurityInfo) {
        val lastSignIn = authUser?.metadata?.lastSignInTimestamp?.let { SimpleDateFormat("dd/MM/yyyy HH:mm", AppLocaleManager.activeLocale()).format(Date(it)) } ?: stringResource(R.string.common_unavailable)
        AlertDialog(onDismissRequest = { showSecurityInfo = false }, shape = RoundedCornerShape(20.dp),
            title = { Text(stringResource(R.string.settings_account_security_title), fontWeight = FontWeight.SemiBold) },
            text = { Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                MedInfoRow(MedIcons.Email, stringResource(R.string.settings_security_email), userEmail.ifBlank { stringResource(R.string.common_unavailable) })
                MedInfoRow(MedIcons.Verified, stringResource(R.string.settings_security_email_verified), if (isEmailVerified) stringResource(R.string.common_yes) else stringResource(R.string.common_pending))
                MedInfoRow(MedIcons.Login, stringResource(R.string.settings_security_provider), when { isGoogleProvider && isPasswordProvider -> stringResource(R.string.settings_provider_google_password); isGoogleProvider -> stringResource(R.string.settings_provider_google); else -> stringResource(R.string.settings_provider_email_password) })
                MedInfoRow(MedIcons.CheckCircle, stringResource(R.string.settings_security_status), stringResource(R.string.common_active))
                MedInfoRow(MedIcons.Schedule, stringResource(R.string.settings_security_last_access), lastSignIn, showDivider = false)
                if (isGoogleProvider && !isPasswordProvider) {
                    Text(stringResource(R.string.settings_google_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                }
            } },
            confirmButton = { TextButton(onClick = { showSecurityInfo = false }) { ActionButtonLabel(stringResource(R.string.action_close), Icons.Default.Close) } })
    }

    MedScaffold(
        title = stringResource(R.string.settings_title),
        subtitle = stringResource(R.string.settings_subtitle),
        onOpenDrawer = { SoundManager.playClick(context); onOpenDrawer() },
        helpTopic = HelpTopic.SETTINGS_PRIVACY
    ) { padding ->
            Column(modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {

                // Cuenta header
                MedCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onOpenProfile
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        UserAvatar(
                            user = currentUser,
                            size = 56.dp,
                            fallbackUid = authUser?.uid.orEmpty(),
                            fallbackName = userName
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(userName.ifBlank { stringResource(R.string.common_user) }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            if (username.isNotBlank()) Text("@$username", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                            Text(userEmail.ifBlank { stringResource(R.string.common_no_email) }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                MedSectionCard(title = stringResource(R.string.settings_section_account), subtitle = stringResource(R.string.settings_section_account_sub), leadingIcon = MedIcons.Person) {
                    MedNavRow(
                        icon = MedIcons.Person,
                        title = stringResource(R.string.settings_my_profile),
                        subtitle = if (isPasswordProvider) {
                            stringResource(R.string.settings_my_profile_sub_password)
                        } else {
                            stringResource(R.string.settings_my_profile_sub_social)
                        }
                    ) { onOpenProfile() }
                    MedNavRow(
                        icon = MedIcons.Logout,
                        title = stringResource(R.string.action_logout),
                        subtitle = stringResource(R.string.settings_logout_sub),
                        tint = MedTheme.colors.danger,
                        showDivider = false
                    ) { showLogoutDialog = true }
                }

                MedSectionCard(title = stringResource(R.string.settings_section_appearance), subtitle = stringResource(R.string.settings_section_appearance_sub), leadingIcon = MedIcons.Palette) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stringResource(R.string.settings_theme_picker_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.settings_theme_picker_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        ThemeModeSelector(
                            selectedMode = themeMode,
                            onSelectMode = { mode ->
                                SettingsManager.setThemeMode(mode)
                                val resolvedDark = when (mode) {
                                    "dark" -> true
                                    "light" -> false
                                    else -> systemDark
                                }
                                onThemeChanged(resolvedDark)
                            }
                        )
                    }
                    HorizontalDivider(color = MedTheme.colors.subtleDivider)
                    com.feliz.medfamilia.ui.components.SettingsChoiceRow(
                        icon = MedIcons.Schedule,
                        title = stringResource(R.string.settings_time_format_title),
                        currentValue = when (timeFormatMode) {
                            "24h" -> stringResource(R.string.settings_time_24h)
                            "system" -> stringResource(R.string.settings_time_system)
                            else -> stringResource(R.string.settings_time_12h)
                        },
                        onClick = { showTimeFormatDialog = true }
                    )
                    MedNavRow(
                        icon = MedIcons.Language,
                        title = stringResource(R.string.settings_language_title),
                        subtitle = AppLocaleManager.optionLabel(selectedLanguage),
                        showDivider = false,
                        trailing = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                LanguageFlagBadge(
                                    languageCode = selectedLanguage,
                                    width = 24.dp,
                                    height = 17.dp,
                                    cornerRadius = 4.dp
                                )
                                Icon(
                                    imageVector = MedIcons.ChevronRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    ) { showLanguageDialog = true }
                }

                MedSectionCard(title = stringResource(R.string.settings_section_notifications), subtitle = stringResource(R.string.settings_section_notifications_sub), leadingIcon = MedIcons.Notifications) {
                    MedSwitchRow(icon = MedIcons.Notifications, title = stringResource(R.string.settings_notif_enable), subtitle = stringResource(R.string.settings_notif_enable_sub), checked = notificaciones, onCheckedChange = { notificaciones = it; SettingsManager.setNotificationsEnabled(it); com.feliz.medfamilia.util.ReminderRescheduleWorker.enqueueNow(context) })
                    com.feliz.medfamilia.ui.components.SettingsChoiceRow(
                        icon = MedIcons.NotificationsActive,
                        title = stringResource(R.string.settings_notif_method),
                        currentValue = popupModeLabel(context, popupMode),
                        onClick = { showPopupDialog = true }
                    )
                    com.feliz.medfamilia.ui.components.SettingsChoiceRow(
                        icon = MedIcons.Schedule,
                        title = stringResource(R.string.settings_reminder_frequency),
                        currentValue = frequencyLabel(context, reminderFrequency),
                        onClick = { showFrequencyDialog = true }
                    )
                    Text(stringResource(R.string.settings_configure_individually), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
                    MedSwitchRow(icon = MedIcons.Medication, title = stringResource(R.string.settings_notif_meds), subtitle = stringResource(R.string.settings_notif_meds_sub), checked = notifMedReminders, enabled = notificaciones, onCheckedChange = { notifMedReminders = it; SettingsManager.setNotifMedRemindersEnabled(it); com.feliz.medfamilia.util.ReminderRescheduleWorker.enqueueNow(context) })
                    MedSwitchRow(icon = MedIcons.Alarm, title = stringResource(R.string.settings_notif_upcoming), subtitle = stringResource(R.string.settings_notif_upcoming_sub), checked = notifUpcomingDoses, enabled = notificaciones, onCheckedChange = { notifUpcomingDoses = it; SettingsManager.setNotifUpcomingDosesEnabled(it); com.feliz.medfamilia.util.ReminderRescheduleWorker.enqueueNow(context) })
                    if (notificaciones && notifUpcomingDoses) {
                        com.feliz.medfamilia.ui.components.SettingsChoiceRow(
                            icon = MedIcons.Schedule,
                            title = stringResource(R.string.settings_notif_lead_time),
                            currentValue = leadTimeLabel(context, notifMinutesBefore),
                            onClick = { showLeadTimeDialog = true }
                        )
                    }
                    MedSwitchRow(icon = Icons.Default.PendingActions, title = stringResource(R.string.settings_notif_pending), subtitle = stringResource(R.string.settings_notif_pending_sub), checked = notifPendingDoses, enabled = notificaciones, onCheckedChange = { notifPendingDoses = it; SettingsManager.setNotifPendingDosesEnabled(it); com.feliz.medfamilia.util.ReminderRescheduleWorker.enqueueNow(context) })
                    MedSwitchRow(icon = MedIcons.Warning, title = stringResource(R.string.settings_notif_missed), subtitle = stringResource(R.string.settings_notif_missed_sub), checked = notifMissedDoses, enabled = notificaciones, onCheckedChange = { notifMissedDoses = it; SettingsManager.setNotifMissedDosesEnabled(it) })
                    MedSwitchRow(icon = MedIcons.CalendarMonth, title = stringResource(R.string.settings_notif_treatments), subtitle = stringResource(R.string.settings_notif_treatments_sub), checked = notifTreatmentReminders, enabled = notificaciones, onCheckedChange = { notifTreatmentReminders = it; SettingsManager.setNotifTreatmentRemindersEnabled(it); com.feliz.medfamilia.util.ReminderRescheduleWorker.enqueueNow(context) })
                    MedSwitchRow(icon = MedIcons.Stock, title = stringResource(R.string.settings_notif_stock), subtitle = stringResource(R.string.settings_notif_stock_sub), checked = notifStockAlerts, enabled = notificaciones, onCheckedChange = { notifStockAlerts = it; SettingsManager.setNotifStockAlertsEnabled(it) })
                    MedSwitchRow(icon = MedIcons.Family, title = stringResource(R.string.settings_notif_family), subtitle = stringResource(R.string.settings_notif_family_sub), checked = notifFamily, enabled = notificaciones, onCheckedChange = { notifFamily = it; SettingsManager.setNotifFamilyEnabled(it) })
                    MedSwitchRow(icon = MedIcons.Info, title = stringResource(R.string.settings_notif_info), subtitle = stringResource(R.string.settings_notif_info_sub), checked = notifInfo, enabled = notificaciones, onCheckedChange = { notifInfo = it; SettingsManager.setNotifInfoEnabled(it); com.feliz.medfamilia.util.PeriodicReminderWorker.syncSchedule(context) })
                    MedSwitchRow(icon = MedIcons.Vibration, title = stringResource(R.string.settings_vibration), subtitle = stringResource(R.string.settings_vibration_sub), checked = vibrationEnabled, onCheckedChange = { vibrationEnabled = it; SettingsManager.setVibrationEnabled(it); NotificationHelper.ensureChannelsCreated(context) })
                    MedSwitchRow(
                        icon = Icons.Default.DoNotDisturb,
                        title = stringResource(R.string.settings_quiet_hours),
                        subtitle = if (quietHoursEnabled) {
                            stringResource(R.string.settings_quiet_hours_sub, quietHoursStart, quietHoursEnd)
                        } else {
                            stringResource(R.string.settings_quiet_hours_off_sub)
                        },
                        checked = quietHoursEnabled,
                        enabled = notificaciones,
                        onCheckedChange = { quietHoursEnabled = it; SettingsManager.setQuietHoursEnabled(it) }
                    )
                    if (notificaciones && quietHoursEnabled) {
                        MedNavRow(icon = MedIcons.Schedule, title = stringResource(R.string.settings_quiet_hours_start), subtitle = quietHoursStart) { showQuietStartPicker = true }
                        MedNavRow(icon = MedIcons.Schedule, title = stringResource(R.string.settings_quiet_hours_end), subtitle = quietHoursEnd) { showQuietEndPicker = true }
                    }
                    MedSwitchRow(icon = MedIcons.DateRange, title = stringResource(R.string.settings_weekend_notif), subtitle = stringResource(R.string.settings_weekend_notif_sub), checked = weekendNotifEnabled, onCheckedChange = { weekendNotifEnabled = it; SettingsManager.setWeekendNotifEnabled(it) })
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        MedNavRow(
                            icon = MedIcons.Alarm,
                            title = stringResource(R.string.settings_exact_alarm_title),
                            subtitle = if (exactAlarmsAllowed) {
                                stringResource(R.string.settings_exact_alarm_allowed)
                            } else {
                                stringResource(R.string.settings_exact_alarm_denied)
                            }
                        ) { openExactAlarmSettings() }
                    }
                    MedNavRow(
                        icon = MedIcons.AppPermissions,
                        title = stringResource(R.string.settings_battery_opt_title),
                        subtitle = if (batteryUnrestricted) {
                            stringResource(R.string.settings_battery_opt_unrestricted)
                        } else {
                            stringResource(R.string.settings_battery_opt_restricted)
                        },
                        showDivider = false
                    ) { openBatteryOptimizationSettings() }
                }

                MedSectionCard(
                    title = stringResource(R.string.settings_section_privacy),
                    subtitle = stringResource(R.string.settings_section_privacy_sub),
                    leadingIcon = MedIcons.Security,
                    helpTopic = HelpTopic.SETTINGS_PRIVACY
                ) {
                    MedNavRow(
                        icon = MedIcons.Visibility,
                        title = stringResource(R.string.settings_presence_row_title),
                        subtitle = stringResource(
                            R.string.settings_presence_row_sub,
                            when (presenceVisibility) {
                                PresenceVisibilityMode.ALL_FAMILIES -> stringResource(R.string.presence_vis_all_label)
                                PresenceVisibilityMode.CHAT_ONLY -> stringResource(R.string.presence_vis_chat_label)
                                PresenceVisibilityMode.HIDDEN -> stringResource(R.string.presence_vis_hidden_label)
                            },
                            presenceAwayMinutes
                        )
                    ) { showPresencePrivacyDialog = true }
                    MedNavRow(
                        icon = MedIcons.Security,
                        title = stringResource(R.string.settings_account_security_title),
                        subtitle = if (isEmailVerified) stringResource(R.string.settings_account_security_sub_verified) else stringResource(R.string.settings_account_security_sub_pending)
                    ) { showSecurityInfo = true }
                    MedNavRow(icon = MedIcons.History, title = stringResource(R.string.settings_audit_log), subtitle = stringResource(R.string.settings_audit_log_sub)) { onOpenAuditLog() }
                    MedNavRow(icon = MedIcons.AppPermissions, title = stringResource(R.string.settings_system_permissions), subtitle = stringResource(R.string.settings_system_permissions_sub), showDivider = false) { openAppNotificationSettings() }
                }

                MedSectionCard(title = stringResource(R.string.settings_section_help), subtitle = stringResource(R.string.settings_section_help_sub), leadingIcon = MedIcons.Help) {
                    MedNavRow(icon = Icons.Default.BugReport, title = stringResource(R.string.settings_feedback_error), subtitle = stringResource(R.string.settings_feedback_error_sub)) { onOpenFeedback("ERROR") }
                    MedNavRow(icon = Icons.Default.Lightbulb, title = stringResource(R.string.settings_feedback_suggestion), subtitle = stringResource(R.string.settings_feedback_suggestion_sub)) { onOpenFeedback("SUGGESTION") }
                    MedNavRow(icon = Icons.Default.RateReview, title = stringResource(R.string.settings_feedback_opinion), subtitle = stringResource(R.string.settings_feedback_opinion_sub)) { onOpenFeedback("OPINION") }
                    MedNavRow(icon = Icons.Default.Favorite, title = stringResource(R.string.settings_support_app), subtitle = stringResource(R.string.settings_support_app_sub)) { onOpenSupport() }
                    MedNavRow(icon = MedIcons.Guide, title = stringResource(R.string.settings_user_guide), subtitle = stringResource(R.string.settings_user_guide_sub)) { onOpenUserGuide() }
                    MedNavRow(icon = MedIcons.Help, title = stringResource(R.string.settings_faq_medfamily), subtitle = stringResource(R.string.settings_faq_medfamily_sub)) { onOpenMedFamilyFaq() }
                    MedNavRow(icon = Icons.Default.SupportAgent, title = stringResource(R.string.settings_faq_innovatech), subtitle = stringResource(R.string.settings_faq_innovatech_sub)) { onOpenInnovatechFaq() }
                    MedNavRow(icon = MedIcons.Info, title = stringResource(R.string.settings_about_medfamily), subtitle = stringResource(R.string.settings_about_medfamily_sub)) { onOpenAboutMedFamily() }
                    MedNavRow(icon = MedIcons.Business, title = stringResource(R.string.settings_about_innovatech), subtitle = stringResource(R.string.settings_about_innovatech_sub)) { onOpenAboutInnovatech() }
                    MedNavRow(icon = MedIcons.Groups, title = stringResource(R.string.settings_credits), subtitle = stringResource(R.string.settings_credits_sub)) { onOpenCredits() }
                    MedNavRow(icon = MedIcons.Document, title = stringResource(R.string.settings_licenses), subtitle = stringResource(R.string.settings_licenses_sub), showDivider = false) { onOpenLicenses() }
                }

                MedSectionCard(title = stringResource(R.string.settings_section_legal), subtitle = stringResource(R.string.settings_section_legal_sub), leadingIcon = MedIcons.Legal) {
                    MedNavRow(icon = MedIcons.Legal, title = stringResource(R.string.settings_legal_open), subtitle = stringResource(R.string.settings_legal_open_sub)) { onOpenLegalCenter() }
                    MedNavRow(icon = MedIcons.Document, title = stringResource(R.string.settings_legal_terms), subtitle = stringResource(R.string.settings_legal_terms_sub)) { onOpenLegalDocument("terminos") }
                    MedNavRow(icon = MedIcons.PrivacyTip, title = stringResource(R.string.settings_legal_privacy), subtitle = stringResource(R.string.settings_legal_privacy_sub)) { onOpenLegalDocument("privacidad") }
                    MedNavRow(icon = MedIcons.Shield, title = stringResource(R.string.settings_legal_security), subtitle = stringResource(R.string.settings_legal_security_sub), showDivider = false) { onOpenLegalDocument("seguridad") }
                }

                MedSectionCard(title = stringResource(R.string.settings_section_app_info), subtitle = stringResource(R.string.settings_section_app_info_sub), leadingIcon = MedIcons.Info) {
                    MedInfoRow(MedIcons.MedicalServices, stringResource(R.string.settings_info_name), stringResource(R.string.app_name))
                    MedInfoRow(MedIcons.Business, stringResource(R.string.settings_info_developer), "Innovatech")
                    MedInfoRow(MedIcons.Tag, stringResource(R.string.settings_info_version), BuildConfig.VERSION_NAME)
                    MedInfoRow(Icons.Default.Numbers, stringResource(R.string.settings_info_build), BuildConfig.VERSION_CODE.toString(), showDivider = false)
                }

                Text(stringResource(R.string.settings_medical_disclaimer), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp))
            }
    }
}

private fun popupModeLabel(context: android.content.Context, mode: String) = when (mode) {
    "both" -> context.getString(R.string.settings_popup_both)
    "panel" -> context.getString(R.string.settings_popup_panel)
    "popup" -> context.getString(R.string.settings_popup_popup)
    "none" -> context.getString(R.string.settings_popup_none)
    else -> mode
}

private fun leadTimeLabel(context: android.content.Context, minutes: Int): String = when (minutes) {
    0 -> context.getString(R.string.settings_lead_time_off)
    60 -> context.getString(R.string.settings_lead_time_1h)
    120 -> context.getString(R.string.settings_lead_time_2h)
    else -> context.getString(R.string.settings_lead_time_min_fmt, minutes)
}

private fun frequencyLabel(context: android.content.Context, freq: String) = when (freq) {
    "daily" -> context.getString(R.string.settings_freq_daily)
    "3_days" -> context.getString(R.string.settings_freq_3_days)
    "5_days" -> context.getString(R.string.settings_freq_5_days)
    "weekly" -> context.getString(R.string.settings_freq_weekly)
    "2_weeks" -> context.getString(R.string.settings_freq_2_weeks)
    "off" -> context.getString(R.string.settings_freq_off)
    else -> freq
}
