package com.sourdough.timer.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sourdough.timer.data.AppLanguage
import com.sourdough.timer.data.BakeAlarmTarget
import com.sourdough.timer.data.ScaledTimings
import com.sourdough.timer.i18n.AppStrings
import com.sourdough.timer.ui.theme.SourdoughTheme

@Composable
fun ActiveAlertBanner(
    activeTarget: BakeAlarmTarget?,
    baseStartTs: Long,
    timings: ScaledTimings,
    lang: AppLanguage,
    strings: AppStrings,
    onAcknowledge: () -> Unit,
    onSilence: () -> Unit,
    bakeName: String? = null,
    modifier: Modifier = Modifier
) {
    val colors = SourdoughTheme.colors
    val infiniteTransition = rememberInfiniteTransition(label = "alertPulse")
    val pulseElevation by infiniteTransition.animateFloat(
        initialValue = 4f,
        targetValue = 12f,
        animationSpec = infiniteRepeatable(
            animation = tween(800),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseElevation"
    )

    AnimatedVisibility(
        visible = activeTarget != null,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
        modifier = modifier
    ) {
        if (activeTarget != null) {
            val rawTitle = activeTarget.alertTitle(lang, strings)
            val title = if (!bakeName.isNullOrBlank()) "$bakeName • $rawTitle" else rawTitle
            val targetOffsetMs = when (activeTarget) {
                is BakeAlarmTarget.BulkStepTarget -> activeTarget.step.offsetMs
                is BakeAlarmTarget.AutolyseTarget -> activeTarget.durationMinutes * 60_000L
                is BakeAlarmTarget.FirstShapingTarget -> activeTarget.durationMinutes * 60_000L
                is BakeAlarmTarget.OvenPhaseTarget -> timings.ovenPhaseEndOffsetMs(activeTarget.phase)
                is BakeAlarmTarget.OvenOvertimeTarget ->
                    timings.totalBakingDurationMs + activeTarget.overtimeMinutes * 60_000L
                is BakeAlarmTarget.CoolingTarget -> activeTarget.durationMinutes * 60_000L
            }
            val subtitle = activeTarget.alertSubtitle(baseStartTs + targetOffsetMs, lang, strings)

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.alert,
                shadowElevation = pulseElevation.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = colors.onAlert,
                            modifier = Modifier.size(26.dp)
                        )
                        Column {
                            Text(
                                text = title,
                                color = colors.onAlert,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = subtitle,
                                color = colors.onAlert.copy(alpha = 0.92f),
                                fontSize = 14.sp
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onAcknowledge,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.White,
                                contentColor = colors.alert
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = strings.ackBtn,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                        }

                        Button(
                            onClick = onSilence,
                            shape = RoundedCornerShape(12.dp),
                            elevation = ButtonDefaults.buttonElevation(
                                defaultElevation = 0.dp,
                                pressedElevation = 0.dp
                            ),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.onAlert.copy(alpha = 0.2f),
                                contentColor = colors.onAlert
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                            modifier = Modifier.height(46.dp)
                        ) {
                            Text(
                                text = strings.silenceBtn,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }
        }
    }
}
