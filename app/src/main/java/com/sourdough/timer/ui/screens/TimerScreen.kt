package com.sourdough.timer.ui.screens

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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.AlarmOn
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sourdough.timer.data.FERMENTATION_STEPS
import com.sourdough.timer.data.FermentationStep
import com.sourdough.timer.data.SourdoughState
import com.sourdough.timer.data.TOTAL_MS
import com.sourdough.timer.data.TimeFormatting
import com.sourdough.timer.data.TimerStatus
import com.sourdough.timer.i18n.AppStrings
import com.sourdough.timer.ui.theme.SourdoughColors
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TimerScreen(
    state: SourdoughState,
    nowMs: Long,
    strings: AppStrings,
    canPostNotifications: Boolean,
    canScheduleExactAlarms: Boolean,
    onStartPause: () -> Unit,
    onResetClick: () -> Unit,
    onShiftEarlier: (Int) -> Unit,
    onApplyCustomStart: (Int, Int) -> Unit,
    onToggleStep: (Int) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onRequestExactAlarmPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    val elapsedMs = state.elapsedMs(nowMs).coerceIn(0L, TOTAL_MS)
    val remainingTotalMs = (TOTAL_MS - elapsedMs).coerceAtLeast(0L)
    val baseStartTs = state.effectiveStartTimestamp(nowMs)
    val progressFraction = (elapsedMs.toFloat() / TOTAL_MS.toFloat()).coerceIn(0f, 1f)
    val nextStep = state.nextPendingStep(nowMs)

    var showTimePicker by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Hero Timer Card
        HeroTimerCard(
            state = state,
            strings = strings,
            elapsedMs = elapsedMs,
            remainingTotalMs = remainingTotalMs,
            baseStartTs = baseStartTs,
            progressFraction = progressFraction,
            nextStep = nextStep,
            onStartPause = onStartPause,
            onResetClick = onResetClick
        )

        // 2. Native Lock-Screen Alarm Status / Permissions Card
        NativeAlarmStatusCard(
            strings = strings,
            canPostNotifications = canPostNotifications,
            canScheduleExactAlarms = canScheduleExactAlarms,
            onRequestNotificationPermission = onRequestNotificationPermission,
            onRequestExactAlarmPermission = onRequestExactAlarmPermission
        )

        // 3. "Already started?" Quick-Shift & Exact Start Time Card
        AdjustStartCard(
            strings = strings,
            enabled = state.status != TimerStatus.FINISHED,
            currentStartClock = TimeFormatting.formatClock(baseStartTs),
            onShiftEarlier = onShiftEarlier,
            onOpenTimePicker = { showTimePicker = true }
        )

        // 4. 8-Step Fermentation Schedule Card
        ScheduleCard(
            state = state,
            strings = strings,
            elapsedMs = elapsedMs,
            baseStartTs = baseStartTs,
            nextStep = nextStep,
            onToggleStep = onToggleStep
        )
    }

    if (showTimePicker) {
        val cal = remember(baseStartTs) {
            Calendar.getInstance().apply { timeInMillis = baseStartTs }
        }
        val timePickerState = rememberTimePickerState(
            initialHour = cal.get(Calendar.HOUR_OF_DAY),
            initialMinute = cal.get(Calendar.MINUTE),
            is24Hour = true
        )

        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            containerColor = SourdoughColors.Surface,
            title = {
                Text(
                    text = strings.timePickerTitle,
                    style = MaterialTheme.typography.titleLarge,
                    color = SourdoughColors.Text
                )
            },
            text = {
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
            },
            confirmButton = {
                Button(
                    onClick = {
                        showTimePicker = false
                        onApplyCustomStart(timePickerState.hour, timePickerState.minute)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SourdoughColors.Accent,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(strings.applyBtn, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text(strings.cancelBtn, color = SourdoughColors.TextMuted)
                }
            }
        )
    }
}

@Composable
private fun HeroTimerCard(
    state: SourdoughState,
    strings: AppStrings,
    elapsedMs: Long,
    remainingTotalMs: Long,
    baseStartTs: Long,
    progressFraction: Float,
    nextStep: FermentationStep?,
    onStartPause: () -> Unit,
    onResetClick: () -> Unit
) {
    val (pillBg, pillFg, statusText) = when (state.status) {
        TimerStatus.IDLE -> Triple(SourdoughColors.SurfaceWarm, SourdoughColors.TextMuted, strings.statusIdle)
        TimerStatus.RUNNING -> Triple(SourdoughColors.AccentSoft, SourdoughColors.Accent, strings.statusRunning)
        TimerStatus.PAUSED -> Triple(SourdoughColors.SurfaceWarm, SourdoughColors.TextMuted, strings.statusPaused)
        TimerStatus.FINISHED -> Triple(SourdoughColors.SuccessSoft, SourdoughColors.Success, strings.statusFinished)
    }

    val countdownText = if (state.status == TimerStatus.FINISHED || nextStep == null) {
        "00:00"
    } else {
        TimeFormatting.formatMMSS((nextStep.offsetMs - elapsedMs).coerceAtLeast(0L))
    }

    val nextStepLabel = if (state.status == TimerStatus.FINISHED || nextStep == null) {
        strings.allDoneTitle
    } else {
        strings.nextStepPrefix + nextStep.name(state.lang)
    }

    val nextStepSub = if (state.status == TimerStatus.FINISHED || nextStep == null) {
        strings.allDoneSub
    } else {
        strings.scheduledAt(
            TimeFormatting.formatClock(baseStartTs + nextStep.offsetMs),
            nextStep.offsetLabel
        )
    }

    val primaryBtnColor = when (state.status) {
        TimerStatus.PAUSED, TimerStatus.FINISHED -> SourdoughColors.Success
        else -> SourdoughColors.Accent
    }
    val primaryBtnLabel = when (state.status) {
        TimerStatus.IDLE -> strings.btnStart
        TimerStatus.RUNNING -> strings.btnPause
        TimerStatus.PAUSED -> strings.btnResume
        TimerStatus.FINISHED -> strings.btnRestart
    }
    val primaryBtnIcon = when (state.status) {
        TimerStatus.RUNNING -> Icons.Rounded.Pause
        TimerStatus.FINISHED -> Icons.Rounded.Check
        else -> Icons.Rounded.PlayArrow
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = SourdoughColors.Surface,
        border = BorderStroke(1.dp, SourdoughColors.Border),
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Status Pill
            Surface(
                shape = CircleShape,
                color = pillBg
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(pillFg)
                    )
                    Text(
                        text = statusText.uppercase(),
                        color = pillFg,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = nextStepLabel,
                    style = MaterialTheme.typography.titleLarge,
                    color = SourdoughColors.Text
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = nextStepSub,
                    style = MaterialTheme.typography.bodyMedium,
                    color = SourdoughColors.TextMuted
                )
            }

            Text(
                text = countdownText,
                style = MaterialTheme.typography.displayLarge,
                color = SourdoughColors.Text,
                modifier = Modifier.padding(vertical = 4.dp)
            )

            // 5h Progress bar
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(12.dp)
                        .clip(CircleShape)
                        .background(SourdoughColors.SurfaceWarm)
                        .border(1.dp, SourdoughColors.Border, CircleShape)
                ) {
                    val fillModifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(progressFraction)
                        .clip(CircleShape)
                    if (state.status == TimerStatus.FINISHED) {
                        Box(modifier = fillModifier.background(SourdoughColors.Success))
                    } else {
                        Box(
                            modifier = fillModifier.background(
                                Brush.horizontalGradient(
                                    colors = listOf(SourdoughColors.AccentLight, SourdoughColors.Accent)
                                )
                            )
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = strings.elapsedLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = SourdoughColors.TextMuted
                        )
                        Text(
                            text = TimeFormatting.formatHMS(elapsedMs),
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = SourdoughColors.Text
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = strings.remainingLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = SourdoughColors.TextMuted
                        )
                        Text(
                            text = TimeFormatting.formatHMS(remainingTotalMs),
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = SourdoughColors.Text
                        )
                    }
                }
            }

            // Primary Controls Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onStartPause,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = primaryBtnColor,
                        contentColor = Color.White
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                ) {
                    Icon(
                        imageVector = primaryBtnIcon,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = primaryBtnLabel,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedButton(
                    onClick = onResetClick,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, SourdoughColors.Border),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = SourdoughColors.SurfaceWarm,
                        contentColor = SourdoughColors.Text
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    modifier = Modifier.height(52.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = strings.btnReset,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            HorizontalDivider(
                color = SourdoughColors.Border,
                modifier = Modifier.padding(top = 6.dp)
            )

            // Meta Strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val startClock = TimeFormatting.formatClock(baseStartTs)
                val endClock = TimeFormatting.formatClock(baseStartTs + TOTAL_MS)
                Text(
                    text = if (state.status == TimerStatus.IDLE) {
                        strings.startEst(startClock)
                    } else {
                        strings.startReal(startClock)
                    },
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = SourdoughColors.TextMuted
                )
                Text(
                    text = strings.endEst(endClock),
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = SourdoughColors.TextMuted
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NativeAlarmStatusCard(
    strings: AppStrings,
    canPostNotifications: Boolean,
    canScheduleExactAlarms: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onRequestExactAlarmPermission: () -> Unit
) {
    val allReady = canPostNotifications && canScheduleExactAlarms

    if (allReady) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = SourdoughColors.SuccessSoft,
            border = BorderStroke(1.dp, SourdoughColors.SuccessBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AlarmOn,
                    contentDescription = null,
                    tint = SourdoughColors.Success,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.nativeAlarmsReadyTitle,
                        style = MaterialTheme.typography.titleSmall,
                        color = SourdoughColors.Success
                    )
                    Text(
                        text = strings.nativeAlarmsReadyDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = SourdoughColors.Text
                    )
                }
            }
        }
    } else {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = SourdoughColors.InfoSoft,
            border = BorderStroke(1.dp, SourdoughColors.InfoBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.NotificationsOff,
                        contentDescription = null,
                        tint = SourdoughColors.Info,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = strings.nativeAlarmsActionTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = SourdoughColors.Info
                    )
                }

                Text(
                    text = strings.nativeAlarmsActionDesc,
                    style = MaterialTheme.typography.bodySmall,
                    color = SourdoughColors.InfoText
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!canPostNotifications) {
                        Button(
                            onClick = onRequestNotificationPermission,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SourdoughColors.Info,
                                contentColor = Color.White
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = strings.grantNotificationsBtn,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (!canScheduleExactAlarms) {
                        OutlinedButton(
                            onClick = onRequestExactAlarmPermission,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, SourdoughColors.Info),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = SourdoughColors.Surface,
                                contentColor = SourdoughColors.Info
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = strings.grantExactAlarmsBtn,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdjustStartCard(
    strings: AppStrings,
    enabled: Boolean,
    currentStartClock: String,
    onShiftEarlier: (Int) -> Unit,
    onOpenTimePicker: () -> Unit
) {
    val shifts = listOf(
        5 to "-5 min",
        10 to "-10 min",
        15 to "-15 min",
        30 to "-30 min",
        60 to "-1h"
    )

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = SourdoughColors.Surface,
        border = BorderStroke(1.dp, SourdoughColors.Border),
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = strings.adjustTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = SourdoughColors.Text
                )
                Text(
                    text = strings.adjustHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = SourdoughColors.TextMuted
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                shifts.forEach { (minutes, label) ->
                    OutlinedButton(
                        onClick = { onShiftEarlier(minutes) },
                        enabled = enabled,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, SourdoughColors.Border),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = SourdoughColors.SurfaceWarm,
                            contentColor = SourdoughColors.Text
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.height(38.dp)
                    ) {
                        Text(
                            text = label,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = strings.customStartLabel,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = SourdoughColors.TextMuted
                )

                OutlinedButton(
                    onClick = onOpenTimePicker,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, SourdoughColors.Border),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = SourdoughColors.Background,
                        contentColor = SourdoughColors.Text
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier.height(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AccessTime,
                        contentDescription = null,
                        tint = SourdoughColors.Accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "$currentStartClock • ${strings.pickTimeBtn}",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum")
                    )
                }
            }
        }
    }
}

@Composable
private fun ScheduleCard(
    state: SourdoughState,
    strings: AppStrings,
    elapsedMs: Long,
    baseStartTs: Long,
    nextStep: FermentationStep?,
    onToggleStep: (Int) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = SourdoughColors.Surface,
        border = BorderStroke(1.dp, SourdoughColors.Border),
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = strings.scheduleTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = SourdoughColors.Text
                )
                Text(
                    text = strings.validatedCount(state.checkedIds.size, FERMENTATION_STEPS.size),
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = SourdoughColors.TextMuted
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FERMENTATION_STEPS.forEach { step ->
                    val isChecked = step.id in state.checkedIds
                    val isReached = state.status != TimerStatus.IDLE && elapsedMs >= step.offsetMs
                    val isCurrent = state.status != TimerStatus.IDLE && nextStep?.id == step.id
                    val isDue = isReached && !isChecked

                    MilestoneRow(
                        step = step,
                        state = state,
                        strings = strings,
                        elapsedMs = elapsedMs,
                        baseStartTs = baseStartTs,
                        isChecked = isChecked,
                        isDue = isDue,
                        isCurrent = isCurrent,
                        onToggle = { onToggleStep(step.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun MilestoneRow(
    step: FermentationStep,
    state: SourdoughState,
    strings: AppStrings,
    elapsedMs: Long,
    baseStartTs: Long,
    isChecked: Boolean,
    isDue: Boolean,
    isCurrent: Boolean,
    onToggle: () -> Unit
) {
    val bgColor = when {
        isChecked -> SourdoughColors.SuccessSoft
        isDue -> SourdoughColors.AlertSoft
        isCurrent -> SourdoughColors.AccentSoft
        else -> SourdoughColors.Background
    }
    val borderColor = when {
        isChecked -> SourdoughColors.SuccessBorder
        isDue -> SourdoughColors.AlertBorder
        isCurrent -> SourdoughColors.AccentBorder
        else -> SourdoughColors.Border
    }

    val subtitle = when {
        isChecked -> "${step.offsetLabel} • ${strings.stepValidated}"
        isDue -> "${step.offsetLabel} • ${strings.stepReached}"
        isCurrent -> "${step.offsetLabel} • ${strings.stepIn(TimeFormatting.formatMMSS(step.offsetMs - elapsedMs))}"
        else -> "${step.offsetLabel} (${step.minutes} min)"
    }

    val (badgeBg, badgeFg, badgeText) = when {
        isChecked -> Triple(SourdoughColors.Success, Color.White, strings.badgeDone)
        isDue -> Triple(SourdoughColors.Alert, Color.White, strings.badgeDue)
        isCurrent -> Triple(SourdoughColors.Accent, Color.White, strings.badgeCurrent)
        else -> Triple(SourdoughColors.SurfaceWarm, SourdoughColors.TextMuted, strings.badgeUpcoming)
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onToggle)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Checkbox(
                checked = isChecked,
                onCheckedChange = { onToggle() },
                colors = CheckboxDefaults.colors(
                    checkedColor = SourdoughColors.Success,
                    uncheckedColor = SourdoughColors.TextMuted,
                    checkmarkColor = Color.White
                )
            )

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = step.name(state.lang),
                    style = MaterialTheme.typography.titleSmall.copy(
                        textDecoration = if (isChecked) TextDecoration.LineThrough else TextDecoration.None
                    ),
                    color = if (isChecked) SourdoughColors.TextMuted else SourdoughColors.Text
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = SourdoughColors.TextMuted
                )
            }

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = TimeFormatting.formatClock(baseStartTs + step.offsetMs),
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = SourdoughColors.Text
                )
                Surface(
                    shape = CircleShape,
                    color = badgeBg
                ) {
                    Text(
                        text = badgeText.uppercase(),
                        color = badgeFg,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.3.sp,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }
    }
}
