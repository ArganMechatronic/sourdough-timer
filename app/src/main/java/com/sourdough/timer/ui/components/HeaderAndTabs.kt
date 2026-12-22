package com.sourdough.timer.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sourdough.timer.R
import com.sourdough.timer.data.AppLanguage
import com.sourdough.timer.data.AppTab
import com.sourdough.timer.data.ThemeMode
import com.sourdough.timer.i18n.AppStrings
import com.sourdough.timer.ui.theme.SourdoughTheme
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppHeader(
    strings: AppStrings,
    lang: AppLanguage,
    themeMode: ThemeMode,
    muted: Boolean,
    feedReminderEnabled: Boolean,
    feedReminderHour: Int,
    feedReminderMinute: Int,
    onLanguageSelected: (AppLanguage) -> Unit,
    onCycleThemeMode: () -> Unit,
    onToggleMute: () -> Unit,
    onUpdateFeedReminder: (Boolean, Int, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var showFeedReminderDialog by remember { mutableStateOf(false) }
    val reminderTimeFormatted = "%02d:%02d".format(
        Locale.US,
        feedReminderHour.coerceIn(0, 23),
        feedReminderMinute.coerceIn(0, 59)
    )
    val colors = SourdoughTheme.colors
    val themeIcon = when (themeMode) {
        ThemeMode.SYSTEM -> Icons.Rounded.BrightnessAuto
        ThemeMode.LIGHT -> Icons.Rounded.LightMode
        ThemeMode.DARK -> Icons.Rounded.DarkMode
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.accentSoft)
                    .border(1.dp, colors.accentBorder, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_brand_emblem),
                    contentDescription = strings.appTitle,
                    modifier = Modifier.size(34.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = strings.appTitle,
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = strings.appSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LanguageSwitch(
                selected = lang,
                onSelect = onLanguageSelected
            )

            OutlinedButton(
                onClick = { showFeedReminderDialog = true },
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(
                    1.dp,
                    if (feedReminderEnabled) colors.accentBorder else colors.border
                ),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = if (feedReminderEnabled) colors.accentSoft else colors.surface,
                    contentColor = if (feedReminderEnabled) colors.accent else colors.textMuted
                ),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                modifier = Modifier.height(38.dp)
            ) {
                Icon(
                    imageVector = if (feedReminderEnabled) {
                        Icons.Rounded.Alarm
                    } else {
                        Icons.Rounded.NotificationsOff
                    },
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = strings.feedReminderChipLabel(feedReminderEnabled, reminderTimeFormatted),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }

            OutlinedButton(
                onClick = onCycleThemeMode,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, colors.border),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = colors.surface,
                    contentColor = colors.text
                ),
                contentPadding = PaddingValues(horizontal = 11.dp, vertical = 8.dp),
                modifier = Modifier.height(38.dp)
            ) {
                Icon(
                    imageVector = themeIcon,
                    contentDescription = strings.themeToggleDesc,
                    tint = colors.accent,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = strings.themeLabel(themeMode),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            OutlinedButton(
                onClick = onToggleMute,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(
                    1.dp,
                    if (muted) colors.alertMutedBorder else colors.border
                ),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = if (muted) colors.alertSoft else colors.surface,
                    contentColor = if (muted) colors.alert else colors.text
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier.height(38.dp)
            ) {
                Icon(
                    imageVector = if (muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = if (muted) strings.soundOff else strings.soundOn,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }

    if (showFeedReminderDialog) {
        FeedReminderDialog(
            strings = strings,
            initialEnabled = feedReminderEnabled,
            initialHour = feedReminderHour,
            initialMinute = feedReminderMinute,
            onDismiss = { showFeedReminderDialog = false },
            onSave = { enabled, hour, minute ->
                showFeedReminderDialog = false
                onUpdateFeedReminder(enabled, hour, minute)
            }
        )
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
                        .border(1.dp, colors.border, RoundedCornerShape(12.dp))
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
private fun LanguageSwitch(
    selected: AppLanguage,
    onSelect: (AppLanguage) -> Unit
) {
    val colors = SourdoughTheme.colors
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(colors.surfaceWarm)
            .border(1.dp, colors.border, RoundedCornerShape(10.dp))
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
        shadowElevation = if (active) 1.dp else 0.dp,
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

@Composable
fun SegmentedTabs(
    strings: AppStrings,
    activeTab: AppTab,
    onTabSelected: (AppTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SourdoughTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surfaceWarm)
            .border(1.dp, colors.border, RoundedCornerShape(14.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        TabItem(
            label = strings.tabRecipe,
            icon = Icons.AutoMirrored.Rounded.MenuBook,
            selected = activeTab == AppTab.RECIPE,
            onClick = { onTabSelected(AppTab.RECIPE) },
            modifier = Modifier.weight(1f)
        )
        TabItem(
            label = strings.tabTimer,
            icon = Icons.Rounded.Timer,
            selected = activeTab == AppTab.TIMER,
            onClick = { onTabSelected(AppTab.TIMER) },
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun TabItem(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SourdoughTheme.colors
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) colors.surface else Color.Transparent,
        shadowElevation = if (selected) 2.dp else 0.dp,
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) colors.accent else colors.textMuted,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = if (selected) colors.text else colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
