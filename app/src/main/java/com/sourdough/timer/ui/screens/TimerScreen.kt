package com.sourdough.timer.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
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
import com.sourdough.timer.ui.theme.SourdoughTheme

@Composable
fun TimerScreen(
    state: SourdoughState,
    nowMs: Long,
    strings: AppStrings,
    onStartPause: () -> Unit,
    onResetClick: () -> Unit,
    onToggleStep: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val elapsedMs = state.elapsedMs(nowMs).coerceIn(0L, TOTAL_MS)
    val remainingTotalMs = (TOTAL_MS - elapsedMs).coerceAtLeast(0L)
    val baseStartTs = state.effectiveStartTimestamp(nowMs)
    val progressFraction = (elapsedMs.toFloat() / TOTAL_MS.toFloat()).coerceIn(0f, 1f)
    val nextStep = state.nextPendingStep(nowMs)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Hero Timer Card (with highlighted Expected Finish callout)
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

        // 2. 8-Step Fermentation Schedule Card
        ScheduleCard(
            state = state,
            strings = strings,
            elapsedMs = elapsedMs,
            baseStartTs = baseStartTs,
            nextStep = nextStep,
            onToggleStep = onToggleStep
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
    val colors = SourdoughTheme.colors
    val (pillBg, pillFg, statusText) = when (state.status) {
        TimerStatus.IDLE -> Triple(colors.surfaceWarm, colors.textMuted, strings.statusIdle)
        TimerStatus.RUNNING -> Triple(colors.accentSoft, colors.accent, strings.statusRunning)
        TimerStatus.PAUSED -> Triple(colors.surfaceWarm, colors.textMuted, strings.statusPaused)
        TimerStatus.FINISHED -> Triple(colors.successSoft, colors.success, strings.statusFinished)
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

    val (primaryBtnColor, primaryBtnTextColor) = when (state.status) {
        TimerStatus.PAUSED, TimerStatus.FINISHED -> colors.success to colors.onSuccess
        else -> colors.accent to colors.onAccent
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
        color = colors.surface,
        border = BorderStroke(1.dp, colors.border),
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
                    color = colors.text
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = nextStepSub,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textMuted
                )
            }

            Text(
                text = countdownText,
                style = MaterialTheme.typography.displayLarge,
                color = colors.text,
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
                        .background(colors.surfaceWarm)
                        .border(1.dp, colors.border, CircleShape)
                ) {
                    val fillModifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(progressFraction)
                        .clip(CircleShape)
                    if (state.status == TimerStatus.FINISHED) {
                        Box(modifier = fillModifier.background(colors.success))
                    } else {
                        Box(
                            modifier = fillModifier.background(
                                Brush.horizontalGradient(
                                    colors = listOf(colors.accentLight, colors.accent)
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
                            color = colors.textMuted
                        )
                        Text(
                            text = TimeFormatting.formatHMS(elapsedMs),
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = colors.text
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = strings.remainingLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted
                        )
                        Text(
                            text = TimeFormatting.formatHMS(remainingTotalMs),
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = colors.text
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
                        contentColor = primaryBtnTextColor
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
                    border = BorderStroke(1.dp, colors.border),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = colors.surfaceWarm,
                        contentColor = colors.text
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
                color = colors.border,
                modifier = Modifier.padding(top = 6.dp)
            )

            // Highlighted Expected Finish Callout
            val startClock = TimeFormatting.formatClock(baseStartTs)
            val endClock = TimeFormatting.formatClock(baseStartTs + TOTAL_MS)
            val calloutBg = if (state.status == TimerStatus.FINISHED) colors.successSoft else colors.accentSoft
            val calloutBorder = if (state.status == TimerStatus.FINISHED) colors.successBorder else colors.accentBorder
            val calloutAccent = if (state.status == TimerStatus.FINISHED) colors.success else colors.accent
            val calloutOnAccent = if (state.status == TimerStatus.FINISHED) colors.onSuccess else colors.onAccent

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = calloutBg,
                border = BorderStroke(1.5.dp, calloutBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(calloutAccent),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Flag,
                            contentDescription = null,
                            tint = calloutOnAccent,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.expectedFinishLabel,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = colors.text
                        )
                        Text(
                            text = strings.expectedFinishSub,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted
                        )
                    }

                    Text(
                        text = endClock,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold,
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontFeatureSettings = "tnum"
                        ),
                        color = calloutAccent
                    )
                }
            }

            Text(
                text = if (state.status == TimerStatus.IDLE) {
                    strings.startEst(startClock)
                } else {
                    strings.startReal(startClock)
                },
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = colors.textMuted
            )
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
    val colors = SourdoughTheme.colors
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.border),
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
                    color = colors.text
                )
                Text(
                    text = strings.validatedCount(state.checkedIds.size, FERMENTATION_STEPS.size),
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = colors.textMuted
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
    val colors = SourdoughTheme.colors
    val bgColor = when {
        isChecked -> colors.successSoft
        isDue -> colors.alertSoft
        isCurrent -> colors.accentSoft
        else -> colors.background
    }
    val borderColor = when {
        isChecked -> colors.successBorder
        isDue -> colors.alertBorder
        isCurrent -> colors.accentBorder
        else -> colors.border
    }

    val subtitle = when {
        isChecked -> "${step.offsetLabel} • ${strings.stepValidated}"
        isDue -> "${step.offsetLabel} • ${strings.stepReached}"
        isCurrent -> "${step.offsetLabel} • ${strings.stepIn(TimeFormatting.formatMMSS(step.offsetMs - elapsedMs))}"
        else -> "${step.offsetLabel} (${step.minutes} min)"
    }

    val (badgeBg, badgeFg, badgeText) = when {
        isChecked -> Triple(colors.success, colors.onSuccess, strings.badgeDone)
        isDue -> Triple(colors.alert, colors.onAlert, strings.badgeDue)
        isCurrent -> Triple(colors.accent, colors.onAccent, strings.badgeCurrent)
        else -> Triple(colors.surfaceWarm, colors.textMuted, strings.badgeUpcoming)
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
                    checkedColor = colors.success,
                    uncheckedColor = colors.textMuted,
                    checkmarkColor = colors.onSuccess
                )
            )

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = step.name(state.lang),
                    style = MaterialTheme.typography.titleSmall.copy(
                        textDecoration = if (isChecked) TextDecoration.LineThrough else TextDecoration.None
                    ),
                    color = if (isChecked) colors.textMuted else colors.text
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = colors.textMuted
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
                    color = colors.text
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
