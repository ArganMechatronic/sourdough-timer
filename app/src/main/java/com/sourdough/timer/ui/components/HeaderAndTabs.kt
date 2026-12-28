package com.sourdough.timer.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sourdough.timer.R
import com.sourdough.timer.data.AppLanguage
import com.sourdough.timer.data.ThemeMode
import com.sourdough.timer.i18n.AppStrings
import com.sourdough.timer.ui.ServerHealthUiState
import com.sourdough.timer.ui.theme.SourdoughTheme
import java.util.Locale

@Composable
fun AppHeader(
    strings: AppStrings,
    lang: AppLanguage,
    themeMode: ThemeMode,
    christmasMode: Boolean,
    muted: Boolean,
    alarmRingtoneTitle: String?,
    feedReminderEnabled: Boolean,
    feedReminderHour: Int,
    feedReminderMinute: Int,
    serverBaseUrl: String,
    serverHealthState: ServerHealthUiState,
    onLanguageSelected: (AppLanguage) -> Unit,
    onThemeModeSelected: (ThemeMode) -> Unit,
    onToggleChristmasMode: (Boolean) -> Unit,
    onToggleMute: () -> Unit,
    onPickRingtone: () -> Unit,
    onUpdateFeedReminder: (Boolean, Int, Int) -> Unit,
    onCheckServerHealth: (String?) -> Unit,
    onSaveServerUrl: (String) -> Unit,
    onSyncAllBakes: () -> Unit,
    onRestoreActiveBakes: (String?) -> Unit = {},
    onOpenStats: () -> Unit,
    onOpenSocial: () -> Unit = {},
    accountSummary: String? = null,
    modifier: Modifier = Modifier
) {
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showFeedTimeDialog by remember { mutableStateOf(false) }
    var showServerDialog by remember { mutableStateOf(false) }
    val colors = SourdoughTheme.colors

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp)
        ) {
            Row(
                modifier = Modifier.align(Alignment.CenterStart),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onOpenStats,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BarChart,
                        contentDescription = strings.extras.statsTitle,
                        tint = colors.textMuted,
                        modifier = Modifier.size(22.dp)
                    )
                }
                IconButton(
                    onClick = onOpenSocial,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Groups,
                        contentDescription = strings.v4.socialTabDesc,
                        tint = colors.textMuted,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Image(
                painter = painterResource(
                    id = if (christmasMode) R.drawable.ic_brand_emblem_christmas else R.drawable.ic_brand_emblem
                ),
                contentDescription = strings.appTitle,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(if (christmasMode) 42.dp else 38.dp)
            )

            IconButton(
                onClick = { showSettingsDialog = true },
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .size(40.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = strings.settingsTitle,
                    tint = colors.textMuted,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        HorizontalDivider(thickness = 1.dp, color = colors.border.copy(alpha = 0.45f))
    }

    if (showSettingsDialog) {
        SettingsDialog(
            strings = strings,
            lang = lang,
            themeMode = themeMode,
            christmasMode = christmasMode,
            muted = muted,
            alarmRingtoneTitle = alarmRingtoneTitle,
            feedReminderEnabled = feedReminderEnabled,
            feedReminderHour = feedReminderHour,
            feedReminderMinute = feedReminderMinute,
            serverBaseUrl = serverBaseUrl,
            accountSummary = accountSummary,
            onLanguageSelected = onLanguageSelected,
            onThemeModeSelected = onThemeModeSelected,
            onToggleChristmasMode = onToggleChristmasMode,
            onToggleMute = onToggleMute,
            onPickRingtone = onPickRingtone,
            onToggleFeedReminder = { enabled ->
                onUpdateFeedReminder(enabled, feedReminderHour, feedReminderMinute)
            },
            onOpenFeedTimePicker = { showFeedTimeDialog = true },
            onOpenServerSettings = { showServerDialog = true },
            onOpenSocial = {
                showSettingsDialog = false
                onOpenSocial()
            },
            onDismiss = { showSettingsDialog = false }
        )
    }

    if (showFeedTimeDialog) {
        FeedReminderDialog(
            strings = strings,
            initialEnabled = feedReminderEnabled,
            initialHour = feedReminderHour,
            initialMinute = feedReminderMinute,
            onDismiss = { showFeedTimeDialog = false },
            onSave = { enabled, hour, minute ->
                showFeedTimeDialog = false
                onUpdateFeedReminder(enabled, hour, minute)
            }
        )
    }

    if (showServerDialog) {
        ServerSettingsDialog(
            strings = strings,
            initialUrl = serverBaseUrl,
            healthState = serverHealthState,
            onTestConnection = onCheckServerHealth,
            onSyncAllBakes = onSyncAllBakes,
            onRestoreActiveBakes = { url ->
                showServerDialog = false
                onSaveServerUrl(url)
                onRestoreActiveBakes(url)
            },
            onSave = { newUrl ->
                showServerDialog = false
                onSaveServerUrl(newUrl)
            },
            onDismiss = { showServerDialog = false }
        )
    }
}

@Composable
private fun SettingsDialog(
    strings: AppStrings,
    lang: AppLanguage,
    themeMode: ThemeMode,
    christmasMode: Boolean,
    muted: Boolean,
    alarmRingtoneTitle: String?,
    feedReminderEnabled: Boolean,
    feedReminderHour: Int,
    feedReminderMinute: Int,
    serverBaseUrl: String,
    accountSummary: String?,
    onLanguageSelected: (AppLanguage) -> Unit,
    onThemeModeSelected: (ThemeMode) -> Unit,
    onToggleChristmasMode: (Boolean) -> Unit,
    onToggleMute: () -> Unit,
    onPickRingtone: () -> Unit,
    onToggleFeedReminder: (Boolean) -> Unit,
    onOpenFeedTimePicker: () -> Unit,
    onOpenServerSettings: () -> Unit,
    onOpenSocial: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = SourdoughTheme.colors
    val dividerColor = colors.border.copy(alpha = 0.45f)
    val reminderTimeFormatted = "%02d:%02d".format(
        Locale.US,
        feedReminderHour.coerceIn(0, 23),
        feedReminderMinute.coerceIn(0, 59)
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        shape = RoundedCornerShape(18.dp),
        title = {
            Text(
                text = strings.settingsTitle,
                style = MaterialTheme.typography.titleLarge,
                color = colors.text
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Language
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = strings.settingsLanguageLabel,
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.text
                    )
                    LanguageSwitch(
                        selected = lang,
                        onSelect = onLanguageSelected
                    )
                }

                HorizontalDivider(thickness = 1.dp, color = dividerColor)

                // Appearance / Theme
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = strings.settingsThemeLabel,
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.text
                    )
                    ThemeModeSelector(
                        selected = themeMode,
                        strings = strings,
                        onSelect = onThemeModeSelected
                    )
                }

                // Christmas Mode
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AcUnit,
                            contentDescription = null,
                            tint = if (christmasMode) Color(0xFFC83232) else colors.textMuted,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                text = strings.settingsChristmasModeLabel,
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.text
                            )
                            Text(
                                text = strings.settingsChristmasModeSub,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textMuted
                            )
                        }
                    }
                    Switch(
                        checked = christmasMode,
                        onCheckedChange = onToggleChristmasMode,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = colors.onAccent,
                            checkedTrackColor = colors.accent
                        )
                    )
                }

                HorizontalDivider(thickness = 1.dp, color = dividerColor)

                // Alarm Sound
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (muted) {
                                Icons.AutoMirrored.Rounded.VolumeOff
                            } else {
                                Icons.AutoMirrored.Rounded.VolumeUp
                            },
                            contentDescription = null,
                            tint = if (muted) colors.alert else colors.accent,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                text = strings.settingsSoundLabel,
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.text
                            )
                            Text(
                                text = if (muted) strings.soundOff else strings.soundOn,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textMuted
                            )
                        }
                    }
                    Switch(
                        checked = !muted,
                        onCheckedChange = { onToggleMute() },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = colors.onAccent,
                            checkedTrackColor = colors.accent
                        )
                    )
                }

                // Alarm Ringtone Picker Row (tonal flat row, zero outline)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.surfaceWarm)
                        .clickable(onClick = onPickRingtone)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.settingsRingtoneLabel,
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.text
                        )
                        Text(
                            text = alarmRingtoneTitle?.takeIf { it.isNotBlank() }
                                ?: strings.defaultRingtoneLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = colors.textMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }

                HorizontalDivider(thickness = 1.dp, color = dividerColor)

                // Daily Starter Feed Reminder
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (feedReminderEnabled) {
                                    Icons.Rounded.Alarm
                                } else {
                                    Icons.Rounded.NotificationsOff
                                },
                                contentDescription = null,
                                tint = if (feedReminderEnabled) colors.accent else colors.textMuted,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(
                                    text = strings.settingsFeedReminderLabel,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.text
                                )
                                Text(
                                    text = strings.feedReminderChipLabel(
                                        feedReminderEnabled,
                                        reminderTimeFormatted
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textMuted
                                )
                            }
                        }
                        Switch(
                            checked = feedReminderEnabled,
                            onCheckedChange = onToggleFeedReminder,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = colors.onAccent,
                                checkedTrackColor = colors.accent
                            )
                        )
                    }

                    if (feedReminderEnabled) {
                        Button(
                            onClick = onOpenFeedTimePicker,
                            shape = RoundedCornerShape(10.dp),
                            elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.accentSoft,
                                contentColor = colors.accent
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Alarm,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = strings.settingsFeedTimeAction(reminderTimeFormatted),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                HorizontalDivider(thickness = 1.dp, color = dividerColor)

                // Account / Leaderboard / Family
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.surfaceWarm)
                        .clickable(onClick = onOpenSocial)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Groups,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.v4.socialTitle,
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.text
                        )
                        Text(
                            text = accountSummary ?: strings.v4.accountGuestNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = colors.textMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }

                HorizontalDivider(thickness = 1.dp, color = dividerColor)

                // Local SQLite Server (tonal flat row, zero outline)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.surfaceWarm)
                        .clickable(onClick = onOpenServerSettings)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Dns,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.settingsServerLabel,
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.text
                        )
                        Text(
                            text = serverBaseUrl,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = colors.textMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = strings.closeBtn,
                    color = colors.accent,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    )
}

@Composable
private fun ThemeModeSelector(
    selected: ThemeMode,
    strings: AppStrings,
    onSelect: (ThemeMode) -> Unit
) {
    val colors = SourdoughTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceWarm)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        ThemeOptionPill(
            label = strings.themeSystem,
            icon = Icons.Rounded.BrightnessAuto,
            active = selected == ThemeMode.SYSTEM,
            onClick = { onSelect(ThemeMode.SYSTEM) },
            modifier = Modifier.weight(1f)
        )
        ThemeOptionPill(
            label = strings.themeLight,
            icon = Icons.Rounded.LightMode,
            active = selected == ThemeMode.LIGHT,
            onClick = { onSelect(ThemeMode.LIGHT) },
            modifier = Modifier.weight(1f)
        )
        ThemeOptionPill(
            label = strings.themeDark,
            icon = Icons.Rounded.DarkMode,
            active = selected == ThemeMode.DARK,
            onClick = { onSelect(ThemeMode.DARK) },
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun ThemeOptionPill(
    label: String,
    icon: ImageVector,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SourdoughTheme.colors
    Surface(
        shape = RoundedCornerShape(9.dp),
        color = if (active) colors.surface else Color.Transparent,
        shadowElevation = 0.dp,
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (active) colors.accent else colors.textMuted,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                color = if (active) colors.text else colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FeedReminderDialog(
    strings: AppStrings,
    initialEnabled: Boolean,
    initialHour: Int,
    initialMinute: Int,
    onDismiss: () -> Unit,
    onSave: (Boolean, Int, Int) -> Unit
) {
    val colors = SourdoughTheme.colors
    var enabled by remember(initialEnabled) { mutableStateOf(initialEnabled) }
    val timePickerState = rememberTimePickerState(
        initialHour = initialHour.coerceIn(0, 23),
        initialMinute = initialMinute.coerceIn(0, 59),
        is24Hour = true
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        shape = RoundedCornerShape(16.dp),
        title = {
            Text(
                text = strings.feedReminderDialogTitle,
                style = MaterialTheme.typography.titleLarge,
                color = colors.text
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = strings.feedReminderDialogDesc,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surfaceWarm)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = strings.feedReminderEnableLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.text,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = enabled,
                        onCheckedChange = { enabled = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = colors.onAccent,
                            checkedTrackColor = colors.accent
                        )
                    )
                }

                if (enabled) {
                    Text(
                        text = strings.feedReminderTimeLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.textMuted
                    )
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        TimePicker(
                            state = timePickerState,
                            colors = TimePickerDefaults.colors(
                                clockDialColor = colors.surfaceWarm,
                                selectorColor = colors.accent,
                                containerColor = colors.surface,
                                clockDialSelectedContentColor = colors.onAccent,
                                clockDialUnselectedContentColor = colors.text,
                                timeSelectorSelectedContainerColor = colors.accentSoft,
                                timeSelectorUnselectedContainerColor = colors.surfaceWarm,
                                timeSelectorSelectedContentColor = colors.accent,
                                timeSelectorUnselectedContentColor = colors.text
                            )
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(enabled, timePickerState.hour, timePickerState.minute) },
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.onAccent
                )
            ) {
                Text(strings.saveBtn, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancelBtn, color = colors.textMuted)
            }
        }
    )
}

@Composable
private fun ServerSettingsDialog(
    strings: AppStrings,
    initialUrl: String,
    healthState: ServerHealthUiState,
    onTestConnection: (String?) -> Unit,
    onSyncAllBakes: () -> Unit,
    onRestoreActiveBakes: (String) -> Unit,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = SourdoughTheme.colors
    var urlText by remember(initialUrl) { mutableStateOf(initialUrl) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        shape = RoundedCornerShape(16.dp),
        title = {
            Text(
                text = strings.serverDialogTitle,
                style = MaterialTheme.typography.titleLarge,
                color = colors.text
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TextField(
                    value = urlText,
                    onValueChange = { urlText = it },
                    singleLine = true,
                    label = { Text(strings.serverUrlLabel) },
                    placeholder = { Text(strings.serverUrlHint, fontSize = 12.sp) },
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = colors.surfaceWarm,
                        unfocusedContainerColor = colors.surfaceWarm,
                        focusedIndicatorColor = colors.accent,
                        unfocusedIndicatorColor = colors.border.copy(alpha = 0.6f),
                        focusedTextColor = colors.text,
                        unfocusedTextColor = colors.text
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = strings.serverUrlHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted
                )

                when (healthState) {
                    ServerHealthUiState.Idle -> Unit
                    ServerHealthUiState.Checking -> {
                        Text(
                            text = strings.serverStatusChecking,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted
                        )
                    }
                    is ServerHealthUiState.Connected -> {
                        Text(
                            text = strings.serverStatusConnected(healthState.schemaVersion),
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                            color = colors.success
                        )
                    }
                    is ServerHealthUiState.Offline -> {
                        Text(
                            text = strings.serverStatusOffline(healthState.message),
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.alert
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { onTestConnection(urlText) },
                        shape = RoundedCornerShape(10.dp),
                        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accentSoft,
                            contentColor = colors.accent
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = strings.serverTestConnectionBtn,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Button(
                        onClick = {
                            onSave(urlText)
                            onSyncAllBakes()
                        },
                        shape = RoundedCornerShape(10.dp),
                        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.surfaceWarm,
                            contentColor = colors.text
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = strings.serverSyncAllBtn,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Button(
                    onClick = { onRestoreActiveBakes(urlText) },
                    shape = RoundedCornerShape(10.dp),
                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.surfaceWarm,
                        contentColor = colors.text
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = strings.extras.serverRestoreActiveBtn,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(urlText) },
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.onAccent
                )
            ) {
                Text(strings.saveBtn, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancelBtn, color = colors.textMuted)
            }
        }
    )
}

@Composable
private fun LanguageSwitch(
    selected: AppLanguage,
    onSelect: (AppLanguage) -> Unit
) {
    val colors = SourdoughTheme.colors
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(colors.surfaceWarm)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        LanguagePill(
            label = "FR",
            active = selected == AppLanguage.FR,
            onClick = { onSelect(AppLanguage.FR) }
        )
        LanguagePill(
            label = "EN",
            active = selected == AppLanguage.EN,
            onClick = { onSelect(AppLanguage.EN) }
        )
    }
}

@Composable
private fun LanguagePill(
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    val colors = SourdoughTheme.colors
    Surface(
        shape = RoundedCornerShape(7.dp),
        color = if (active) colors.surface else Color.Transparent,
        shadowElevation = 0.dp,
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = if (active) colors.text else colors.textMuted
            )
        }
    }
}
