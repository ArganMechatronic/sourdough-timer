package com.sourdough.timer.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.BakeryDining
import androidx.compose.material.icons.rounded.NotificationsActive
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sourdough.timer.data.AppLanguage
import com.sourdough.timer.data.AppTab
import com.sourdough.timer.i18n.AppStrings
import com.sourdough.timer.ui.theme.SourdoughColors
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppHeader(
    strings: AppStrings,
    lang: AppLanguage,
    muted: Boolean,
    feedReminderEnabled: Boolean,
    feedReminderHour: Int,
    feedReminderMinute: Int,
    onLanguageSelected: (AppLanguage) -> Unit,
    onTestSound: () -> Unit,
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

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(SourdoughColors.AccentSoft)
                    .border(1.dp, SourdoughColors.Border, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.BakeryDining,
                    contentDescription = null,
                    tint = SourdoughColors.Accent,
                    modifier = Modifier.size(26.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = strings.appTitle,
                    style = MaterialTheme.typography.headlineSmall,
                    color = SourdoughColors.Text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = strings.appSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = SourdoughColors.TextMuted,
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
                    if (feedReminderEnabled) SourdoughColors.AccentBorder else SourdoughColors.Border
                ),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = if (feedReminderEnabled) SourdoughColors.AccentSoft else SourdoughColors.Surface,
                    contentColor = if (feedReminderEnabled) SourdoughColors.Accent else SourdoughColors.TextMuted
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
                onClick = onTestSound,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, SourdoughColors.Border),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = SourdoughColors.Surface,
                    contentColor = SourdoughColors.Text
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier.height(38.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.NotificationsActive,
                    contentDescription = null,
                    tint = SourdoughColors.Accent,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = strings.testSound,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            OutlinedButton(
                onClick = onToggleMute,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(
                    1.dp,
                    if (muted) SourdoughColors.AlertMutedBorder else SourdoughColors.Border
                ),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = if (muted) SourdoughColors.AlertSoft else SourdoughColors.Surface,
                    contentColor = if (muted) SourdoughColors.Alert else SourdoughColors.Text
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
    var enabled by remember(initialEnabled) { mutableStateOf(initialEnabled) }
    val timePickerState = rememberTimePickerState(
        initialHour = initialHour.coerceIn(0, 23),
        initialMinute = initialMinute.coerceIn(0, 59),
        is24Hour = true
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SourdoughColors.Surface,
        shape = RoundedCornerShape(16.dp),
        title = {
            Text(
                text = strings.feedReminderDialogTitle,
                style = MaterialTheme.typography.titleLarge,
                color = SourdoughColors.Text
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
                    color = SourdoughColors.TextMuted
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SourdoughColors.SurfaceWarm)
                        .border(1.dp, SourdoughColors.Border, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = strings.feedReminderEnableLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = SourdoughColors.Text,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = enabled,
                        onCheckedChange = { enabled = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = SourdoughColors.Accent
                        )
                    )
                }

                if (enabled) {
                    Text(
                        text = strings.feedReminderTimeLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = SourdoughColors.TextMuted
                    )
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        TimePicker(
                            state = timePickerState,
                            colors = TimePickerDefaults.colors(
                                clockDialColor = SourdoughColors.SurfaceWarm,
                                selectorColor = SourdoughColors.Accent,
                                containerColor = SourdoughColors.Surface,
                                clockDialSelectedContentColor = Color.White,
                                clockDialUnselectedContentColor = SourdoughColors.Text,
                                timeSelectorSelectedContainerColor = SourdoughColors.AccentSoft,
                                timeSelectorUnselectedContainerColor = SourdoughColors.SurfaceWarm,
                                timeSelectorSelectedContentColor = SourdoughColors.Accent,
                                timeSelectorUnselectedContentColor = SourdoughColors.Text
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
                    containerColor = SourdoughColors.Accent,
                    contentColor = Color.White
                )
            ) {
                Text(strings.saveBtn, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancelBtn, color = SourdoughColors.TextMuted)
            }
        }
    )
}

@Composable
private fun LanguageSwitch(
    selected: AppLanguage,
    onSelect: (AppLanguage) -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(SourdoughColors.SurfaceWarm)
            .border(1.dp, SourdoughColors.Border, RoundedCornerShape(10.dp))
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
    Surface(
        shape = RoundedCornerShape(7.dp),
        color = if (active) SourdoughColors.Surface else Color.Transparent,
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
                color = if (active) SourdoughColors.Text else SourdoughColors.TextMuted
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
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SourdoughColors.SurfaceWarm)
            .border(1.dp, SourdoughColors.Border, RoundedCornerShape(14.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        TabItem(
            label = strings.tabTimer,
            icon = Icons.Rounded.Timer,
            selected = activeTab == AppTab.TIMER,
            onClick = { onTabSelected(AppTab.TIMER) },
            modifier = Modifier.weight(1f)
        )
        TabItem(
            label = strings.tabRecipe,
            icon = Icons.AutoMirrored.Rounded.MenuBook,
            selected = activeTab == AppTab.RECIPE,
            onClick = { onTabSelected(AppTab.RECIPE) },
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
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) SourdoughColors.Surface else Color.Transparent,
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
                tint = if (selected) SourdoughColors.Accent else SourdoughColors.TextMuted,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = if (selected) SourdoughColors.Text else SourdoughColors.TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
