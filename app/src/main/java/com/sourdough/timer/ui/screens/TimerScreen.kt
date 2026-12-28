package com.sourdough.timer.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.sourdough.timer.data.BakeAlarmTarget
import com.sourdough.timer.data.BakeSession
import com.sourdough.timer.data.BakeStage
import com.sourdough.timer.data.BakeSyncStatus
import com.sourdough.timer.data.FINAL_BULK_STEP_ID
import com.sourdough.timer.data.FamilyBakeActionRequest
import com.sourdough.timer.data.FermentationStep
import com.sourdough.timer.data.FlourAdjustTarget
import com.sourdough.timer.data.FlourMixPreset
import com.sourdough.timer.data.OvenPhase
import com.sourdough.timer.data.ScaledTimings
import com.sourdough.timer.data.ScalingCalculator
import com.sourdough.timer.data.SeedType
import com.sourdough.timer.data.SourdoughState
import com.sourdough.timer.data.TimeFormatting
import com.sourdough.timer.data.TimerStatus
import com.sourdough.timer.i18n.AppStrings
import com.sourdough.timer.ui.FamilyBakesUiState
import com.sourdough.timer.ui.PhotoStorageHelper
import com.sourdough.timer.ui.components.CrumbStageMascot
import com.sourdough.timer.ui.theme.SourdoughTheme
import java.util.Locale

@Composable
fun TimerScreen(
    state: SourdoughState,
    nowMs: Long,
    strings: AppStrings,
    onSelectBake: (String) -> Unit,
    onAddBake: () -> Unit,
    onRequestRemoveBake: (BakeSession) -> Unit,
    onFlourGramsSelected: (Int) -> Unit,
    onAdjustFlourGrams: (Int) -> Unit,
    onLoafCountSelected: (Int) -> Unit,
    onSelectFlourMixPreset: (FlourMixPreset) -> Unit = {},
    onAdjustFlourPct: (FlourAdjustTarget, Int) -> Unit = { _, _ -> },
    onAdjustSeedPct: (SeedType, Int) -> Unit = { _, _ -> },
    onAdjustHydrationPct: (Double) -> Unit = {},
    onAdjustAmbientTemp: (Double) -> Unit = {},
    isDetectingTemp: Boolean = false,
    onDetectAmbientTemp: () -> Unit = {},
    onToggleIngredient: (String) -> Unit,
    onProceedToBulk: () -> Unit,
    onStartPause: () -> Unit,
    onResetAutolyse: () -> Unit,
    onResetClick: () -> Unit,
    onToggleStep: (Int) -> Unit,
    onProceedToFirstShaping: () -> Unit,
    onProceedToSecondShaping: () -> Unit,
    onPutInFridge: () -> Unit,
    onBakeOneLoaf: () -> Unit = {},
    onStartBaking: () -> Unit,
    onAdjustOvenPhaseMinutes: (OvenPhase, Int) -> Unit = { _, _ -> },
    onProceedToCooling: () -> Unit,
    onFinishBake: () -> Unit,
    onUnmuteSound: () -> Unit,
    onUpdateBakeName: (String) -> Unit,
    onPrepareCameraCapture: ((Uri) -> Unit) -> Unit = {},
    onAttachPhotoFromUri: (Uri) -> Unit = {},
    onClearPhoto: () -> Unit = {},
    onSyncActiveBake: () -> Unit,
    familyBakesState: FamilyBakesUiState = FamilyBakesUiState.Idle,
    familyActionBusy: Boolean = false,
    onPerformFamilyAction: (String, FamilyBakeActionRequest) -> Unit = { _, _ -> },
    onToggleShareWithFamily: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = SourdoughTheme.colors
    val dividerColor = colors.border.copy(alpha = 0.45f)
    val activeBake = state.activeBake
    var viewedStage by remember(activeBake.id) { mutableStateOf(activeBake.bakeStage) }
    LaunchedEffect(activeBake.id, activeBake.bakeStage) {
        viewedStage = activeBake.bakeStage
    }

    val dynamicMinuteBucket = nowMs / 30_000L
    val timings = remember(
        state.flourGrams,
        state.loafCount,
        state.ambientTempC,
        state.flourMix,
        activeBake.tempSamples,
        activeBake.forecastPoints,
        activeBake.ovenClosedDeltaMin,
        activeBake.ovenOpenDeltaMin,
        activeBake.ovenUpsideDownDeltaMin,
        dynamicMinuteBucket
    ) {
        state.currentTimings(nowMs)
    }
    val ingredients = remember(state.flourGrams, state.loafCount, state.flourMix) {
        state.currentIngredients()
    }
    val bulkSteps = remember(
        state.flourGrams,
        state.loafCount,
        state.ambientTempC,
        state.flourMix,
        activeBake.tempSamples,
        activeBake.forecastPoints,
        activeBake.checkedIds,
        activeBake.triggeredIds,
        dynamicMinuteBucket
    ) {
        state.scaledBulkSteps(nowMs)
    }
    val stageDurationMs = state.currentStageDurationMs(nowMs)
    val elapsedMs = state.currentStageElapsedMs(nowMs).let {
        if (stageDurationMs > 0L) it.coerceIn(0L, stageDurationMs) else it
    }
    val remainingTotalMs = (stageDurationMs - elapsedMs).coerceAtLeast(0L)
    val baseStartTs = state.effectiveStartTimestamp(nowMs)
    val progressFraction = if (stageDurationMs > 0L) {
        (elapsedMs.toFloat() / stageDurationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val nextStep = state.nextPendingScaledStep(nowMs)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        BakeSwitcherBar(
            bakes = state.safeBakes,
            activeBakeId = activeBake.id,
            lang = state.lang,
            nowMs = nowMs,
            strings = strings,
            onSelectBake = onSelectBake,
            onAddBake = onAddBake,
            onRemoveBake = onRequestRemoveBake
        )

        BakeStageStepper(
            activeStage = state.bakeStage,
            viewedStage = viewedStage,
            strings = strings,
            onSelectStage = { viewedStage = it }
        )

        HorizontalDivider(thickness = 1.dp, color = dividerColor)

        if (viewedStage != state.bakeStage) {
            ActiveStageReturnBar(
                activeStageLabel = stageShortLabel(state.bakeStage, strings),
                strings = strings,
                onReturn = { viewedStage = state.bakeStage }
            )
            HorizontalDivider(thickness = 1.dp, color = dividerColor)
        }

        if (viewedStage == BakeStage.PREPARATION) {
            RecipeScreen(
                state = state,
                nowMs = nowMs,
                strings = strings,
                onFlourGramsSelected = onFlourGramsSelected,
                onAdjustFlourGrams = onAdjustFlourGrams,
                onLoafCountSelected = onLoafCountSelected,
                onSelectFlourMixPreset = onSelectFlourMixPreset,
                onAdjustFlourPct = onAdjustFlourPct,
                onAdjustSeedPct = onAdjustSeedPct,
                onAdjustHydrationPct = onAdjustHydrationPct,
                onAdjustAmbientTemp = onAdjustAmbientTemp,
                isDetectingTemp = isDetectingTemp,
                onDetectAmbientTemp = onDetectAmbientTemp,
                onToggleIngredient = onToggleIngredient,
                onStartPauseAutolyse = onStartPause,
                onResetAutolyse = onResetAutolyse,
                onProceedToBulk = onProceedToBulk
            )
        } else if (viewedStage != state.bakeStage) {
            StagePreviewCard(
                stage = viewedStage,
                isPastStage = viewedStage.ordinal < state.bakeStage.ordinal,
                state = state,
                timings = timings,
                loafCount = ingredients.loafCount,
                singleLoafGrams = ingredients.singleLoafDoughWeightGrams,
                totalDoughGrams = ingredients.totalDoughWeightGrams,
                bulkSteps = bulkSteps,
                strings = strings,
                onReturnToActive = { viewedStage = state.bakeStage }
            )
        } else {
            when (state.bakeStage) {
                BakeStage.PREPARATION -> Unit

                BakeStage.BULK_FERMENTATION -> {
                    val bulkDurationLabel = ScalingCalculator.formatDurationCompact(timings.bulkMinutes)
                    HeroTimerCard(
                        state = state,
                        strings = strings,
                        bulkDurationMs = timings.bulkDurationMs,
                        bulkDurationLabel = bulkDurationLabel,
                        elapsedMs = elapsedMs,
                        remainingTotalMs = remainingTotalMs,
                        baseStartTs = baseStartTs,
                        progressFraction = progressFraction,
                        nextStep = nextStep,
                        isDetectingTemp = isDetectingTemp,
                        onAdjustAmbientTemp = onAdjustAmbientTemp,
                        onDetectAmbientTemp = onDetectAmbientTemp,
                        onStartPause = onStartPause,
                        onResetClick = onResetClick,
                        onProceedToFirstShaping = onProceedToFirstShaping
                    )

                    HorizontalDivider(thickness = 1.dp, color = dividerColor)

                    ScheduleCard(
                        state = state,
                        steps = bulkSteps,
                        strings = strings,
                        elapsedMs = elapsedMs,
                        baseStartTs = baseStartTs,
                        nextStep = nextStep,
                        onToggleStep = onToggleStep
                    )
                }

                BakeStage.FIRST_SHAPING -> {
                    FirstShapingCard(
                        state = state,
                        strings = strings,
                        durationMinutes = timings.firstShapingMinutes,
                        durationMs = timings.firstShapingDurationMs,
                        loafCount = ingredients.loafCount,
                        singleLoafGrams = ingredients.singleLoafDoughWeightGrams,
                        totalDoughGrams = ingredients.totalDoughWeightGrams,
                        elapsedMs = elapsedMs,
                        remainingMs = remainingTotalMs,
                        baseStartTs = baseStartTs,
                        progressFraction = progressFraction,
                        onStartPause = onStartPause,
                        onResetClick = onResetClick,
                        onProceedToSecondShaping = onProceedToSecondShaping
                    )
                }

                BakeStage.COLD_PROOF -> {
                    ColdProofChronometerCard(
                        strings = strings,
                        inFridge = state.fridgeStartTimestamp != null && state.status == TimerStatus.RUNNING,
                        fridgeStartTimestamp = state.fridgeStartTimestamp,
                        fridgeElapsedMs = state.fridgeElapsedMs(nowMs),
                        loafCount = ingredients.loafCount,
                        singleLoafGrams = ingredients.singleLoafDoughWeightGrams,
                        totalPrepMs = state.totalBakePrepMs(nowMs),
                        onPutInFridge = onPutInFridge,
                        onBakeOneLoaf = onBakeOneLoaf,
                        onStartBaking = onStartBaking,
                        onResetClick = onResetClick
                    )
                }

                BakeStage.BAKING -> {
                    OvenBakingCard(
                        state = state,
                        nowMs = nowMs,
                        strings = strings,
                        timings = timings,
                        loafCount = ingredients.loafCount,
                        singleLoafGrams = ingredients.singleLoafDoughWeightGrams,
                        elapsedMs = elapsedMs,
                        baseStartTs = baseStartTs,
                        progressFraction = progressFraction,
                        onStartPause = onStartPause,
                        onAdjustOvenPhaseMinutes = onAdjustOvenPhaseMinutes,
                        onProceedToCooling = onProceedToCooling,
                        onUnmuteSound = onUnmuteSound,
                        onResetClick = onResetClick
                    )
                }

                BakeStage.COMPLETED -> {
                    CompletedBakeCard(
                        bake = activeBake,
                        state = state,
                        strings = strings,
                        coolingDurationMinutes = timings.coolingMinutes,
                        coolingDurationMs = timings.coolingDurationMs,
                        elapsedMs = elapsedMs,
                        remainingMs = remainingTotalMs,
                        baseStartTs = baseStartTs,
                        progressFraction = progressFraction,
                        loafCount = ingredients.loafCount,
                        singleLoafGrams = ingredients.singleLoafDoughWeightGrams,
                        totalDoughGrams = ingredients.totalDoughWeightGrams,
                        totalPrepMs = state.totalBakePrepMs(nowMs),
                        onStartPauseCooling = onStartPause,
                        onFinishCooling = onFinishBake,
                        onUpdateBakeName = onUpdateBakeName,
                        onPrepareCameraCapture = onPrepareCameraCapture,
                        onAttachPhotoFromUri = onAttachPhotoFromUri,
                        onClearPhoto = onClearPhoto,
                        onSyncActiveBake = onSyncActiveBake,
                        onStartNewBake = onResetClick
                    )
                }
            }
        }

        if (state.isSignedIn && state.familyState != null) {
            HorizontalDivider(thickness = 1.dp, color = dividerColor)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = strings.v4.familyShareBakeLabel,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.textMuted
                )
                Switch(
                    checked = activeBake.shareWithFamily,
                    onCheckedChange = onToggleShareWithFamily,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = colors.onAccent,
                        checkedTrackColor = colors.accent
                    )
                )
            }
            if (familyBakesState is FamilyBakesUiState.Loaded || familyBakesState is FamilyBakesUiState.Loading) {
                FamilyActiveBakesSection(
                    familyBakesState = familyBakesState,
                    familyActionBusy = familyActionBusy,
                    nowMs = nowMs,
                    lang = state.lang,
                    strings = strings,
                    onPerformFamilyAction = onPerformFamilyAction,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }

        // Animated Crumb bread mascot + subtle brand slogan at the bottom
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            CrumbStageMascot(
                stage = viewedStage,
                status = when {
                    viewedStage == state.bakeStage -> state.status
                    viewedStage == BakeStage.COLD_PROOF -> TimerStatus.RUNNING
                    else -> TimerStatus.IDLE
                },
                christmasMode = state.christmasMode
            )
            if (strings.appSubtitle.isNotBlank()) {
                Text(
                    text = strings.appSubtitle,
                    style = MaterialTheme.typography.bodySmall.copy(
                        letterSpacing = 0.6.sp
                    ),
                    color = SourdoughTheme.colors.textMuted.copy(alpha = 0.72f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 2.dp, bottom = 4.dp)
                )
            }
        }
    }
}

private fun stageShortLabel(stage: BakeStage, strings: AppStrings): String = when (stage) {
    BakeStage.PREPARATION -> strings.stagePrepShort
    BakeStage.BULK_FERMENTATION -> strings.stageBulkShort
    BakeStage.FIRST_SHAPING -> strings.stageShape1Short
    BakeStage.COLD_PROOF -> strings.stageFridgeShort
    BakeStage.BAKING -> strings.stageBakeShort
    BakeStage.COMPLETED -> strings.stageDoneShort
}

@Composable
private fun BakeSwitcherBar(
    bakes: List<BakeSession>,
    activeBakeId: String,
    lang: com.sourdough.timer.data.AppLanguage,
    nowMs: Long,
    strings: AppStrings,
    onSelectBake: (String) -> Unit,
    onAddBake: () -> Unit,
    onRemoveBake: (BakeSession) -> Unit
) {
    val colors = SourdoughTheme.colors
    val scrollState = rememberScrollState()
    val showRemove = bakes.size > 1

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        bakes.forEachIndexed { idx, bake ->
            val isSelected = bake.id == activeBakeId
            val isOvertime = bake.bakeStage == BakeStage.BAKING && bake.status == TimerStatus.FINISHED
            val hasAlert = bake.activeAlertId != null || isOvertime

            val dotColor = when {
                hasAlert -> colors.alert
                bake.bakeStage == BakeStage.COMPLETED -> colors.success
                bake.bakeStage == BakeStage.COLD_PROOF -> colors.infoText
                bake.status == TimerStatus.RUNNING -> colors.accent
                else -> colors.textMuted
            }
            val bgColor = when {
                hasAlert -> colors.alertSoft
                isSelected -> colors.accentSoft
                else -> colors.surfaceWarm
            }

            val liveSnippet = bakeChipLiveStatus(bake, nowMs, strings)

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = bgColor,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onSelectBake(bake.id) }
            ) {
                Row(
                    modifier = Modifier.padding(
                        start = 10.dp,
                        end = if (showRemove && isSelected) 6.dp else 10.dp,
                        top = 7.dp,
                        bottom = 7.dp
                    ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                    Column {
                        Text(
                            text = bake.displayName(lang, fallbackIndex = idx + 1),
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold
                            ),
                            color = colors.text,
                            maxLines = 1
                        )
                        val batchMeta = if (bake.loafCount > 1) {
                            "${bake.flourGrams}g • ${bake.loafCount}× • $liveSnippet"
                        } else {
                            "${bake.flourGrams}g • $liveSnippet"
                        }
                        Text(
                            text = batchMeta,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = if (hasAlert) colors.alert else colors.textMuted,
                            maxLines = 1
                        )
                    }
                    if (showRemove && isSelected) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .clickable { onRemoveBake(bake) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = strings.removeBakeConfirm,
                                tint = colors.textMuted,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }
        }

        if (bakes.size < BakeSession.MAX_CONCURRENT_BAKES) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.surfaceWarm,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onAddBake)
            ) {
                Row(
                    modifier = Modifier.padding(
                        horizontal = if (bakes.size == 1) 12.dp else 10.dp,
                        vertical = 12.dp
                    ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = strings.addBakeBtn,
                        tint = colors.accent,
                        modifier = Modifier.size(18.dp)
                    )
                    if (bakes.size == 1) {
                        Text(
                            text = strings.addBakeBtn,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.text
                        )
                    }
                }
            }
        }
    }
}

private fun bakeChipLiveStatus(
    bake: BakeSession,
    nowMs: Long,
    strings: AppStrings
): String {
    val label = stageShortLabel(bake.bakeStage, strings)
    return when (bake.bakeStage) {
        BakeStage.COLD_PROOF -> {
            if (bake.fridgeStartTimestamp == null || bake.status == TimerStatus.IDLE) {
                strings.secondShapingTitle
            } else {
                val totalMin = (bake.fridgeElapsedMs(nowMs) / 60_000L).coerceAtLeast(0L)
                val h = totalMin / 60
                val m = totalMin % 60
                "$label ${h}h%02d".format(java.util.Locale.US, m)
            }
        }
        BakeStage.BAKING -> when (bake.status) {
            TimerStatus.RUNNING -> {
                val timings = bake.currentTimings(nowMs)
                val elapsed = bake.currentStageElapsedMs(nowMs)
                val phase = bake.currentOvenPhase(nowMs)
                val rem = (timings.ovenPhaseEndOffsetMs(phase) - elapsed).coerceAtLeast(0L)
                "$label ${TimeFormatting.formatMMSS(rem)}"
            }
            TimerStatus.FINISHED -> "+${TimeFormatting.formatMMSS(bake.ovenOvertimeMs(nowMs))}"
            else -> label
        }
        BakeStage.BULK_FERMENTATION, BakeStage.FIRST_SHAPING, BakeStage.COMPLETED -> {
            if (bake.status == TimerStatus.RUNNING) {
                val dur = bake.currentStageDurationMs(nowMs)
                val rem = (dur - bake.currentStageElapsedMs(nowMs)).coerceAtLeast(0L)
                val chipPrefix = if (bake.bakeStage == BakeStage.COMPLETED) {
                    strings.stageCoolShort
                } else {
                    label
                }
                "$chipPrefix ${TimeFormatting.formatMMSS(rem)}"
            } else {
                label
            }
        }
        BakeStage.PREPARATION -> {
            if (bake.status == TimerStatus.RUNNING) {
                val dur = bake.currentStageDurationMs(nowMs)
                val rem = (dur - bake.currentStageElapsedMs(nowMs)).coerceAtLeast(0L)
                "${strings.autolyseTitle} ${TimeFormatting.formatMMSS(rem)}"
            } else {
                label
            }
        }
    }
}

@Composable
private fun ActiveStageReturnBar(
    activeStageLabel: String,
    strings: AppStrings,
    onReturn: () -> Unit
) {
    val colors = SourdoughTheme.colors
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.accentSoft,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onReturn)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(colors.accent)
                )
                Text(
                    text = strings.timelineViewingBanner(activeStageLabel),
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.text
                )
            }
            Text(
                text = strings.timelineReturnActiveBtn,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = colors.accent
            )
        }
    }
}

@Composable
private fun StageInfoIconButton(
    contentDescription: String,
    onClick: () -> Unit
) {
    val colors = SourdoughTheme.colors
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(34.dp)
    ) {
        Icon(
            imageVector = Icons.Outlined.Info,
            contentDescription = contentDescription,
            tint = colors.textMuted,
            modifier = Modifier.size(19.dp)
        )
    }
}

@Composable
private fun StageInfoDialog(
    title: String,
    closeLabel: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = SourdoughTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        shape = RoundedCornerShape(16.dp),
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = colors.text
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                content = content
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = closeLabel,
                    color = colors.accent,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    )
}

@Composable
private fun StagePreviewCard(
    stage: BakeStage,
    isPastStage: Boolean,
    state: SourdoughState,
    timings: ScaledTimings,
    loafCount: Int,
    singleLoafGrams: Int,
    totalDoughGrams: Int,
    bulkSteps: List<FermentationStep>,
    strings: AppStrings,
    onReturnToActive: () -> Unit
) {
    val colors = SourdoughTheme.colors
    val dividerColor = colors.border.copy(alpha = 0.45f)
    val tagBg = if (isPastStage) colors.successSoft else colors.surfaceWarm
    val tagFg = if (isPastStage) colors.success else colors.textMuted
    val tagText = if (isPastStage) strings.previewCompletedTag else strings.previewStageTag
    var showInfoDialog by remember(stage) { mutableStateOf(false) }

    val stageTitle = when (stage) {
        BakeStage.PREPARATION -> strings.ingredientsTitle
        BakeStage.BULK_FERMENTATION -> strings.stageBulkShort
        BakeStage.FIRST_SHAPING -> strings.firstShapingTitle
        BakeStage.COLD_PROOF -> strings.coldProofTitle
        BakeStage.BAKING -> strings.bakingTitle
        BakeStage.COMPLETED -> strings.completedTitle
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stageTitle,
                style = MaterialTheme.typography.titleMedium,
                color = colors.text,
                modifier = Modifier.weight(1f)
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Surface(shape = CircleShape, color = tagBg) {
                    Text(
                        text = tagText.uppercase(),
                        color = tagFg,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                StageInfoIconButton(
                    contentDescription = strings.stageInfoDesc,
                    onClick = { showInfoDialog = true }
                )
            }
        }

        when (stage) {
            BakeStage.BULK_FERMENTATION -> {
                val bulkDuration = ScalingCalculator.formatDurationCompact(timings.bulkMinutes)
                Text(
                    text = strings.expectedFinishGenericBulkSub(bulkDuration),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.accent
                )
                Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                    bulkSteps.forEachIndexed { idx, step ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = step.name(state.lang),
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.text
                            )
                            Text(
                                text = step.offsetLabel,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = colors.accent
                            )
                        }
                        if (idx < bulkSteps.lastIndex) {
                            HorizontalDivider(thickness = 1.dp, color = dividerColor)
                        }
                    }
                }
            }

            BakeStage.FIRST_SHAPING -> {
                Text(
                    text = strings.v4.shapingPerLoafReadout(loafCount, singleLoafGrams, totalDoughGrams),
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = colors.accent
                )
                Text(
                    text = strings.firstShapingWaitLabel(timings.firstShapingMinutes),
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    color = colors.textMuted
                )
            }

            BakeStage.COLD_PROOF -> {
                Text(
                    text = strings.expectedFinishFridgeWindowValue,
                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                    color = colors.accent
                )
                Text(
                    text = strings.v4.coldProofShapePerLoaf(loafCount, singleLoafGrams),
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = colors.textMuted
                )
            }

            BakeStage.BAKING -> {
                val phases = listOf(
                    Triple(strings.ovenPhaseClosedLabel, timings.closedOvenMinutes, timings.closedOvenTempC),
                    Triple(strings.ovenPhaseOpenLabel, timings.openOvenMinutes, timings.openOvenTempC),
                    Triple(strings.ovenPhaseUpsideDownLabel, timings.upsideDownMinutes, timings.upsideDownTempC)
                )
                Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                    phases.forEachIndexed { idx, (label, mins, temp) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.text
                            )
                            Text(
                                text = "${mins} min • ${temp}°C",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = colors.accent
                            )
                        }
                        if (idx < phases.lastIndex) {
                            HorizontalDivider(thickness = 1.dp, color = dividerColor)
                        }
                    }
                }
            }

            BakeStage.COMPLETED -> {
                Text(
                    text = strings.expectedFinishCoolingSub(timings.coolingMinutes),
                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                    color = colors.accent
                )
            }

            BakeStage.PREPARATION -> Unit
        }

        Button(
            onClick = onReturnToActive,
            shape = RoundedCornerShape(10.dp),
            elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.accentSoft,
                contentColor = colors.accent
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = strings.timelineReturnActiveBtn,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }

    if (showInfoDialog) {
        StageInfoDialog(
            title = stageTitle,
            closeLabel = strings.closeBtn,
            onDismiss = { showInfoDialog = false }
        ) {
            when (stage) {
                BakeStage.BULK_FERMENTATION -> {
                    val bulkStep = ScalingCalculator.scaledRecipeSteps(
                        state.flourGrams,
                        state.loafCount,
                        state.lang,
                        state.flourMix
                    ).firstOrNull { it.num == 4 }
                    Text(
                        text = strings.bulkFoldTip,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.text
                    )
                    if (bulkStep != null) {
                        Text(
                            text = bulkStep.body(state.lang),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted
                        )
                    }
                }
                BakeStage.FIRST_SHAPING -> {
                    Text(
                        text = strings.firstShapingDesc(timings.firstShapingMinutes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.text
                    )
                }
                BakeStage.COLD_PROOF -> {
                    Text(
                        text = strings.secondShapingDesc,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.text
                    )
                    Text(
                        text = "• ${strings.secondShapingStep1(loafCount, singleLoafGrams)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted
                    )
                    Text(
                        text = "• ${strings.secondShapingStep2}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted
                    )
                    HorizontalDivider(color = colors.border)
                    Text(
                        text = strings.coldProofWindowLabel,
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.accent
                    )
                    Text(
                        text = strings.coldProofDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted
                    )
                }
                BakeStage.BAKING -> {
                    Text(
                        text = strings.ovenPhaseClosedDesc(timings.closedOvenMinutes, timings.closedOvenTempC),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.text
                    )
                    Text(
                        text = strings.ovenPhaseOpenDesc(timings.openOvenMinutes, timings.openOvenTempC),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.text
                    )
                    Text(
                        text = strings.ovenPhaseUpsideDownDesc(timings.upsideDownMinutes, timings.upsideDownTempC),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.text
                    )
                    Text(
                        text = strings.ovenAutoChainNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted
                    )
                    if (loafCount > 1) {
                        Text(
                            text = strings.bakingMultiLoafNote(loafCount, singleLoafGrams),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.infoText
                        )
                    }
                }
                BakeStage.COMPLETED -> {
                    Text(
                        text = strings.coolingDesc(timings.coolingMinutes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.text
                    )
                    Text(
                        text = strings.coolingAirGapTip,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted
                    )
                }
                BakeStage.PREPARATION -> Unit
            }
        }
    }
}

@Composable
private fun BakeStageStepper(
    activeStage: BakeStage,
    viewedStage: BakeStage,
    strings: AppStrings,
    onSelectStage: (BakeStage) -> Unit
) {
    val colors = SourdoughTheme.colors
    val stages = listOf(
        BakeStage.PREPARATION to strings.stagePrepShort,
        BakeStage.BULK_FERMENTATION to strings.stageBulkShort,
        BakeStage.FIRST_SHAPING to strings.stageShape1Short,
        BakeStage.COLD_PROOF to strings.stageFridgeShort,
        BakeStage.BAKING to strings.stageBakeShort,
        BakeStage.COMPLETED to strings.stageDoneShort
    )
    val activeIndex = stages.indexOfFirst { it.first == activeStage }.coerceAtLeast(0)
    val viewedIndex = stages.indexOfFirst { it.first == viewedStage }.coerceAtLeast(0)
    val scrollState = rememberScrollState()

    LaunchedEffect(viewedIndex) {
        val targetPx = (viewedIndex - 1).coerceAtLeast(0) * 140
        scrollState.animateScrollTo(targetPx)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState)
            .padding(horizontal = 2.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        stages.forEachIndexed { idx, (stage, label) ->
            val isDone = idx < activeIndex || activeStage == BakeStage.COMPLETED
            val isActive = idx == activeIndex && activeStage != BakeStage.COMPLETED
            val isViewed = stage == viewedStage

            val dotBg = when {
                isDone -> colors.success
                isActive -> colors.accent
                else -> colors.surfaceWarm
            }
            val leftTrackColor = if (idx <= activeIndex) colors.successBorder else colors.border
            val rightTrackColor = if (idx < activeIndex) colors.successBorder else colors.border

            val labelColor = when {
                isViewed -> colors.text
                isActive -> colors.accent
                isDone -> colors.success
                else -> colors.textMuted
            }

            Column(
                modifier = Modifier
                    .width(66.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onSelectStage(stage) }
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(2.dp)
                            .background(if (idx == 0) Color.Transparent else leftTrackColor)
                    )
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(if (isViewed && !isDone && !isActive) colors.accentSoft else Color.Transparent),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(dotBg),
                            contentAlignment = Alignment.Center
                        ) {
                            when {
                                isDone -> Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = colors.onSuccess,
                                    modifier = Modifier.size(14.dp)
                                )
                                isActive -> Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(colors.onAccent)
                                )
                                else -> Text(
                                    text = (idx + 1).toString(),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isViewed) colors.accent else colors.textMuted
                                )
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(2.dp)
                            .background(if (idx == stages.lastIndex) Color.Transparent else rightTrackColor)
                    )
                }

                Text(
                    text = label,
                    color = labelColor,
                    fontSize = 11.sp,
                    fontWeight = if (isViewed || isActive) FontWeight.Bold else FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 2.dp)
                )

                Box(
                    modifier = Modifier
                        .width(16.dp)
                        .height(2.dp)
                        .clip(CircleShape)
                        .background(if (isViewed) colors.accent else Color.Transparent)
                )
            }
        }
    }
}

@Composable
private fun HeroTimerCard(
    state: SourdoughState,
    strings: AppStrings,
    bulkDurationMs: Long,
    bulkDurationLabel: String,
    elapsedMs: Long,
    remainingTotalMs: Long,
    baseStartTs: Long,
    progressFraction: Float,
    nextStep: FermentationStep?,
    isDetectingTemp: Boolean,
    onAdjustAmbientTemp: (Double) -> Unit,
    onDetectAmbientTemp: () -> Unit,
    onStartPause: () -> Unit,
    onResetClick: () -> Unit,
    onProceedToFirstShaping: () -> Unit
) {
    val colors = SourdoughTheme.colors
    val activeBake = state.activeBake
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
    val tempDisplay = if (state.ambientTempC % 1.0 == 0.0) {
        "${state.ambientTempC.toInt()}°C"
    } else {
        String.format(Locale.US, "%.1f°C", state.ambientTempC)
    }
    val canAdjustTemp = state.status != TimerStatus.FINISHED
    var showInfoDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = strings.stageBulkShort,
                style = MaterialTheme.typography.titleMedium,
                color = colors.text,
                modifier = Modifier.align(Alignment.Center)
            )
            Box(modifier = Modifier.align(Alignment.CenterEnd)) {
                StageInfoIconButton(
                    contentDescription = strings.stageInfoDesc,
                    onClick = { showInfoDialog = true }
                )
            }
        }

        Surface(shape = CircleShape, color = pillBg) {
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
                        text = strings.remainingGenericLabel(bulkDurationLabel),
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

        HorizontalDivider(thickness = 1.dp, color = colors.border.copy(alpha = 0.45f))

        // Live dynamic bulk temperature controls & forecast indicator
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Thermostat,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Column {
                        Text(
                            text = strings.v4.dynamicBulkLiveTempLabel,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.text
                        )
                        Text(
                            text = if (activeBake.tempSamples.size > 1 || activeBake.forecastPoints.isNotEmpty()) {
                                strings.v4.dynamicBulkRecalculated(bulkDurationLabel)
                            } else {
                                strings.extras.ambientTempBulkEst(bulkDurationLabel)
                            },
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = colors.accent
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = onDetectAmbientTemp,
                        enabled = canAdjustTemp && !isDetectingTemp,
                        modifier = Modifier.size(32.dp)
                    ) {
                        if (isDetectingTemp) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = colors.accent,
                                modifier = Modifier.size(15.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.MyLocation,
                                contentDescription = strings.extras.ambientTempDetectDesc,
                                tint = colors.accent,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }

                    Button(
                        onClick = { onAdjustAmbientTemp(-1.0) },
                        enabled = canAdjustTemp && state.ambientTempC > ScalingCalculator.MIN_AMBIENT_TEMP_C,
                        shape = RoundedCornerShape(10.dp),
                        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.surfaceWarm,
                            contentColor = colors.text
                        ),
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Remove,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                    }

                    Text(
                        text = tempDisplay,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = colors.text
                    )

                    Button(
                        onClick = { onAdjustAmbientTemp(1.0) },
                        enabled = canAdjustTemp && state.ambientTempC < ScalingCalculator.MAX_AMBIENT_TEMP_C,
                        shape = RoundedCornerShape(10.dp),
                        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.surfaceWarm,
                            contentColor = colors.text
                        ),
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            if (activeBake.forecastPoints.isNotEmpty()) {
                Surface(
                    shape = CircleShape,
                    color = colors.infoSoft
                ) {
                    Text(
                        text = strings.v4.dynamicBulkForecastLabel(activeBake.forecastPoints.size),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.infoText,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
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

            Button(
                onClick = onResetClick,
                shape = RoundedCornerShape(12.dp),
                elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                colors = ButtonDefaults.buttonColors(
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

        if (state.status == TimerStatus.FINISHED || FINAL_BULK_STEP_ID in state.checkedIds) {
            Button(
                onClick = onProceedToFirstShaping,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.success,
                    contentColor = colors.onSuccess
                ),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Text(
                    text = strings.proceedFirstShapingBtn,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            }
        } else if (state.status != TimerStatus.IDLE) {
            Button(
                onClick = onProceedToFirstShaping,
                shape = RoundedCornerShape(12.dp),
                elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accentSoft,
                    contentColor = colors.accent
                ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = strings.proceedFirstShapingBtn,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }

    if (showInfoDialog) {
        val startClock = TimeFormatting.formatClock(baseStartTs)
        val endClock = TimeFormatting.formatClock(baseStartTs + bulkDurationMs)
        val bulkRecipeStep = ScalingCalculator.scaledRecipeSteps(
            state.flourGrams,
            state.loafCount,
            state.lang
        ).firstOrNull { it.num == 4 }

        StageInfoDialog(
            title = strings.scheduleTitle,
            closeLabel = strings.closeBtn,
            onDismiss = { showInfoDialog = false }
        ) {
            Text(
                text = strings.bulkFoldTip,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.text
            )
            if (bulkRecipeStep != null) {
                Text(
                    text = bulkRecipeStep.body(state.lang),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted
                )
            }
            HorizontalDivider(color = colors.border)
            Text(
                text = "${strings.expectedFinishLabel}: $endClock",
                style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                color = colors.accent
            )
            Text(
                text = strings.expectedFinishGenericBulkSub(bulkDurationLabel),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textMuted
            )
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
    steps: List<FermentationStep>,
    strings: AppStrings,
    elapsedMs: Long,
    baseStartTs: Long,
    nextStep: FermentationStep?,
    onToggleStep: (Int) -> Unit
) {
    val colors = SourdoughTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = strings.scheduleTitle,
                style = MaterialTheme.typography.titleMedium,
                color = colors.text
            )
            Text(
                text = strings.validatedCount(state.checkedIds.size, steps.size),
                style = MaterialTheme.typography.bodySmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                ),
                color = colors.textMuted
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            steps.forEachIndexed { idx, step ->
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

                if (idx < steps.lastIndex && !isChecked && !isDue && !isCurrent) {
                    HorizontalDivider(
                        color = colors.border.copy(alpha = 0.45f),
                        modifier = Modifier.padding(start = 48.dp, end = 8.dp)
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
        else -> Color.Transparent
    }

    val subtitle = when {
        isChecked -> "${step.offsetLabel} • ${strings.stepValidated}"
        isDue -> "${step.offsetLabel} • ${strings.stepReached}"
        isCurrent -> "${step.offsetLabel} • ${strings.stepIn(TimeFormatting.formatMMSS(step.offsetMs - elapsedMs))}"
        else -> "${step.offsetLabel} • ${step.minutes} min"
    }

    val (badgeBg, badgeFg, badgeText) = when {
        isChecked -> Triple(colors.success, colors.onSuccess, strings.badgeDone)
        isDue -> Triple(colors.alert, colors.onAlert, strings.badgeDue)
        isCurrent -> Triple(colors.accent, colors.onAccent, strings.badgeCurrent)
        else -> Triple(colors.surfaceWarm, colors.textMuted, strings.badgeUpcoming)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor)
            .clickable(onClick = onToggle)
            .padding(horizontal = 8.dp, vertical = 10.dp),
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
            Surface(shape = CircleShape, color = badgeBg) {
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

@Composable
private fun FirstShapingCard(
    state: SourdoughState,
    strings: AppStrings,
    durationMinutes: Int,
    durationMs: Long,
    loafCount: Int,
    singleLoafGrams: Int,
    totalDoughGrams: Int,
    elapsedMs: Long,
    remainingMs: Long,
    baseStartTs: Long,
    progressFraction: Float,
    onStartPause: () -> Unit,
    onResetClick: () -> Unit,
    onProceedToSecondShaping: () -> Unit
) {
    val colors = SourdoughTheme.colors
    val (pillBg, pillFg, statusText) = when (state.status) {
        TimerStatus.IDLE -> Triple(colors.surfaceWarm, colors.textMuted, strings.statusIdle)
        TimerStatus.RUNNING -> Triple(colors.accentSoft, colors.accent, strings.statusShapingRunning)
        TimerStatus.PAUSED -> Triple(colors.surfaceWarm, colors.textMuted, strings.statusPaused)
        TimerStatus.FINISHED -> Triple(colors.successSoft, colors.success, strings.statusShapingFinished)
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
    var showInfoDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = strings.firstShapingTitle,
                style = MaterialTheme.typography.titleLarge,
                color = colors.text,
                modifier = Modifier.align(Alignment.Center)
            )
            Box(modifier = Modifier.align(Alignment.CenterEnd)) {
                StageInfoIconButton(
                    contentDescription = strings.stageInfoDesc,
                    onClick = { showInfoDialog = true }
                )
            }
        }

        Surface(shape = CircleShape, color = pillBg) {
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

        Surface(
            shape = RoundedCornerShape(10.dp),
            color = colors.accentSoft
        ) {
            Text(
                text = strings.v4.shapingPerLoafReadout(loafCount, singleLoafGrams, totalDoughGrams),
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                ),
                color = colors.accent,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
            )
        }

        Text(
            text = if (state.status == TimerStatus.FINISHED) {
                "00:00"
            } else {
                TimeFormatting.formatMMSS(remainingMs)
            },
            style = MaterialTheme.typography.displayLarge,
            color = colors.text,
            modifier = Modifier.padding(vertical = 4.dp)
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(12.dp)
                .clip(CircleShape)
                .background(colors.surfaceWarm)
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
            Text(
                text = "${strings.elapsedLabel} ${TimeFormatting.formatMMSS(elapsedMs)}",
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = colors.textMuted
            )
            Text(
                text = strings.firstShapingWaitLabel(durationMinutes),
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = colors.textMuted
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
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
                Icon(primaryBtnIcon, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(text = primaryBtnLabel, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }

            Button(
                onClick = onResetClick,
                shape = RoundedCornerShape(12.dp),
                elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.surfaceWarm,
                    contentColor = colors.text
                ),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                modifier = Modifier.height(52.dp)
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(text = strings.btnReset, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        if (state.status == TimerStatus.FINISHED ||
            BakeAlarmTarget.TARGET_ID_FIRST_SHAPING in state.checkedIds
        ) {
            Button(
                onClick = onProceedToSecondShaping,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.success,
                    contentColor = colors.onSuccess
                ),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Text(
                    text = strings.proceedSecondShapingBtn,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            }
        } else {
            Button(
                onClick = onProceedToSecondShaping,
                shape = RoundedCornerShape(12.dp),
                elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accentSoft,
                    contentColor = colors.accent
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = strings.proceedSecondShapingBtn,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }

    if (showInfoDialog) {
        val finishClock = TimeFormatting.formatClock(baseStartTs + durationMs)
        StageInfoDialog(
            title = strings.firstShapingTitle,
            closeLabel = strings.closeBtn,
            onDismiss = { showInfoDialog = false }
        ) {
            Text(
                text = if (state.status == TimerStatus.FINISHED) {
                    strings.firstShapingDoneSub
                } else {
                    strings.firstShapingDesc(durationMinutes)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = colors.text
            )
            HorizontalDivider(color = colors.border)
            Text(
                text = "${strings.expectedFinishRestLabel}: $finishClock",
                style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                color = colors.accent
            )
            Text(
                text = strings.expectedFinishRestSub(durationMinutes),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textMuted
            )
        }
    }
}

@Composable
private fun ColdProofChronometerCard(
    strings: AppStrings,
    inFridge: Boolean,
    fridgeStartTimestamp: Long?,
    fridgeElapsedMs: Long,
    loafCount: Int,
    singleLoafGrams: Int,
    totalPrepMs: Long,
    onPutInFridge: () -> Unit,
    onBakeOneLoaf: () -> Unit,
    onStartBaking: () -> Unit,
    onResetClick: () -> Unit
) {
    val colors = SourdoughTheme.colors
    val eightHoursMs = 8 * 3_600_000L
    val twentyFourHoursMs = 24 * 3_600_000L
    val progress = if (inFridge) {
        (fridgeElapsedMs.toFloat() / twentyFourHoursMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    var showInfoDialog by remember { mutableStateOf(false) }

    val (pillBg, pillFg, statusText) = when {
        !inFridge ->
            Triple(colors.surfaceWarm, colors.textMuted, strings.secondShapingTitle)
        fridgeElapsedMs < eightHoursMs ->
            Triple(colors.infoSoft, colors.info, strings.coldProofStatusUnder)
        fridgeElapsedMs <= twentyFourHoursMs ->
            Triple(colors.successSoft, colors.success, strings.coldProofStatusOptimal)
        else ->
            Triple(colors.alertSoft, colors.alert, strings.coldProofStatusOver)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = strings.coldProofTitle,
                style = MaterialTheme.typography.titleLarge,
                color = colors.text,
                modifier = Modifier.align(Alignment.Center)
            )
            Box(modifier = Modifier.align(Alignment.CenterEnd)) {
                StageInfoIconButton(
                    contentDescription = strings.stageInfoDesc,
                    onClick = { showInfoDialog = true }
                )
            }
        }

        if (inFridge) {
            Surface(shape = CircleShape, color = pillBg) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AcUnit,
                        contentDescription = null,
                        tint = pillFg,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = statusText,
                        color = pillFg,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }

            Text(
                text = strings.coldProofElapsedLabel.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = colors.textMuted
            )
            Text(
                text = TimeFormatting.formatHMS(fridgeElapsedMs),
                style = MaterialTheme.typography.displayLarge,
                color = colors.text
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(12.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceWarm)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(progress)
                        .clip(CircleShape)
                        .background(pillFg)
                )
            }

            if (loafCount > 1) {
                Text(
                    text = strings.extras.fridgeLoavesBadge(loafCount),
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = colors.accent
                )

                Button(
                    onClick = onBakeOneLoaf,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocalFireDepartment,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = strings.extras.bakeOneLoafBtn(loafCount - 1),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                TextButton(
                    onClick = onStartBaking,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = strings.extras.bakeAllLoavesBtn(loafCount),
                        color = colors.textMuted,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            } else {
                Button(
                    onClick = onStartBaking,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocalFireDepartment,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = strings.startBakingBtn,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        } else {
            // Waiting in Banneton before putting in the fridge — show per-loaf shaping weight
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = colors.accentSoft
            ) {
                Text(
                    text = strings.v4.coldProofShapePerLoaf(loafCount, singleLoafGrams),
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = colors.accent,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                )
            }

            Button(
                onClick = onPutInFridge,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.onAccent
                ),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AcUnit,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = strings.putInFridgeBtn,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        HorizontalDivider(thickness = 1.dp, color = colors.border.copy(alpha = 0.45f))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = strings.totalPrepMeta(TimeFormatting.formatHMS(totalPrepMs)),
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = colors.textMuted
            )
            TextButton(onClick = onResetClick) {
                Text(strings.btnReset, color = colors.textMuted)
            }
        }
    }

    if (showInfoDialog) {
        StageInfoDialog(
            title = strings.coldProofTitle,
            closeLabel = strings.closeBtn,
            onDismiss = { showInfoDialog = false }
        ) {
            Text(
                text = strings.secondShapingDesc,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.text
            )
            Text(
                text = "• ${strings.secondShapingStep1(loafCount, singleLoafGrams)}",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textMuted
            )
            Text(
                text = "• ${strings.secondShapingStep2}",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textMuted
            )
            HorizontalDivider(color = colors.border)
            Text(
                text = strings.coldProofWindowLabel,
                style = MaterialTheme.typography.titleSmall,
                color = colors.accent
            )
            if (fridgeStartTimestamp != null) {
                Text(
                    text = strings.coldProofStartedAt(TimeFormatting.formatClock(fridgeStartTimestamp)),
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = colors.text
                )
            }
            Text(
                text = strings.coldProofDesc,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textMuted
            )
        }
    }
}

@Composable
private fun OvenBakingCard(
    state: SourdoughState,
    nowMs: Long,
    strings: AppStrings,
    timings: ScaledTimings,
    loafCount: Int,
    singleLoafGrams: Int,
    elapsedMs: Long,
    baseStartTs: Long,
    progressFraction: Float,
    onStartPause: () -> Unit,
    onAdjustOvenPhaseMinutes: (OvenPhase, Int) -> Unit,
    onProceedToCooling: () -> Unit,
    onUnmuteSound: () -> Unit,
    onResetClick: () -> Unit
) {
    val colors = SourdoughTheme.colors
    var selectedIdlePhase by remember { mutableStateOf(OvenPhase.CLOSED) }
    val activePhase = state.currentOvenPhase(nowMs)
    val phase = if (state.status == TimerStatus.IDLE) selectedIdlePhase else activePhase
    val phaseMin = timings.ovenDurationMinutes(phase)
    val phaseTemp = timings.ovenTempC(phase)
    val phaseStartOffsetMs = timings.ovenPhaseStartOffsetMs(phase)
    val phaseEndOffsetMs = timings.ovenPhaseEndOffsetMs(phase)
    val phaseRemainingMs = if (state.status == TimerStatus.IDLE) {
        timings.ovenDurationMs(phase)
    } else {
        (phaseEndOffsetMs - elapsedMs).coerceAtLeast(0L)
    }
    val totalRemainingBakeMs = (timings.totalBakingDurationMs - elapsedMs).coerceAtLeast(0L)
    val overtimeMs = state.ovenOvertimeMs(nowMs)
    val isFinished = state.status == TimerStatus.FINISHED
    val canDecreasePhaseMin = if (state.status == TimerStatus.IDLE) {
        phaseMin > ScalingCalculator.MIN_OVEN_PHASE_MINUTES
    } else {
        val elapsedInPhase = (elapsedMs - phaseStartOffsetMs).coerceAtLeast(0L)
        val minAllowed = ((elapsedInPhase / 60_000L).toInt() + 1)
            .coerceAtLeast(ScalingCalculator.MIN_OVEN_PHASE_MINUTES)
        phaseMin > minAllowed
    }
    val canIncreasePhaseMin = phaseMin < ScalingCalculator.MAX_OVEN_PHASE_MINUTES
    var showPauseConfirmDialog by remember { mutableStateOf(false) }
    var showInfoDialog by remember { mutableStateOf(false) }
    var showScoringDialog by remember { mutableStateOf(false) }

    val phaseTitle = when (phase) {
        OvenPhase.CLOSED -> strings.ovenPhaseClosedLabel
        OvenPhase.OPEN -> strings.ovenPhaseOpenLabel
        OvenPhase.UPSIDE_DOWN -> strings.ovenPhaseUpsideDownLabel
    }

    val (pillBg, pillFg, statusText) = when (state.status) {
        TimerStatus.IDLE -> Triple(colors.surfaceWarm, colors.textMuted, strings.statusIdle)
        TimerStatus.RUNNING -> Triple(colors.accentSoft, colors.accent, strings.statusBakingRunning)
        TimerStatus.PAUSED -> Triple(colors.alertSoft, colors.alert, strings.statusOvenPaused)
        TimerStatus.FINISHED -> Triple(colors.alertSoft, colors.alert, strings.ovenOvertimeBannerTitle)
    }

    val (primaryBtnColor, primaryBtnTextColor) = when (state.status) {
        TimerStatus.PAUSED -> colors.success to colors.onSuccess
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

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = strings.bakingTitle,
                style = MaterialTheme.typography.titleMedium,
                color = colors.text,
                modifier = Modifier.align(Alignment.Center)
            )
            Box(modifier = Modifier.align(Alignment.CenterEnd)) {
                StageInfoIconButton(
                    contentDescription = strings.stageInfoDesc,
                    onClick = { showInfoDialog = true }
                )
            }
        }

        // Safety warning if sound is muted during oven stage
        if (state.muted) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.alertSoft,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.VolumeOff,
                        contentDescription = null,
                        tint = colors.alert,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = strings.ovenMutedWarning,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.text,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = onUnmuteSound,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = strings.unmuteBtn,
                            color = colors.alert,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val phases = listOf(
                Triple(OvenPhase.CLOSED, strings.ovenPhaseClosedChip, "${timings.closedOvenMinutes}m"),
                Triple(OvenPhase.OPEN, strings.ovenPhaseOpenChip, "${timings.openOvenMinutes}m"),
                Triple(OvenPhase.UPSIDE_DOWN, strings.ovenPhaseUpsideDownChip, "${timings.upsideDownMinutes}m")
            )
            val currentIdx = phases.indexOfFirst { it.first == activePhase }
            phases.forEachIndexed { idx, (p, label, minTxt) ->
                val isDone = (state.status != TimerStatus.IDLE && idx < currentIdx) || isFinished
                val isCurrent = p == phase && !isFinished
                val bg = when {
                    isDone -> colors.successSoft
                    isCurrent -> colors.accentSoft
                    else -> colors.surfaceWarm
                }
                val fg = when {
                    isDone -> colors.success
                    isCurrent -> colors.accent
                    else -> colors.textMuted
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = bg,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .then(
                            if (state.status == TimerStatus.IDLE) {
                                Modifier.clickable { selectedIdlePhase = p }
                            } else {
                                Modifier
                            }
                        )
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = label,
                            color = fg,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "$minTxt • ${timings.ovenTempC(p)}°C",
                            color = fg,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        Surface(shape = CircleShape, color = pillBg) {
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
                    text = if (isFinished) {
                        statusText.uppercase()
                    } else {
                        "$phaseTitle • ${phaseTemp}°C • ${statusText.uppercase()}"
                    },
                    color = pillFg,
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }

        Text(
            text = if (isFinished) {
                "+${TimeFormatting.formatMMSS(overtimeMs)}"
            } else {
                TimeFormatting.formatMMSS(phaseRemainingMs)
            },
            style = MaterialTheme.typography.displayLarge,
            color = if (isFinished) colors.alert else colors.text
        )

        if (!isFinished) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { onAdjustOvenPhaseMinutes(phase, -1) },
                    enabled = canDecreasePhaseMin,
                    shape = RoundedCornerShape(10.dp),
                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.surfaceWarm,
                        contentColor = colors.text
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Text(
                        text = "-1 min",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Button(
                    onClick = { onAdjustOvenPhaseMinutes(phase, 1) },
                    enabled = canIncreasePhaseMin,
                    shape = RoundedCornerShape(10.dp),
                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.surfaceWarm,
                        contentColor = colors.text
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Text(
                        text = "+1 min",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        if (isFinished) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.alertSoft,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Warning,
                        contentDescription = null,
                        tint = colors.alert,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = strings.ovenOvertimeBannerSub(BakeAlarmTarget.OVEN_OVERTIME_MINUTES),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.text
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(12.dp)
                .clip(CircleShape)
                .background(colors.surfaceWarm)
        ) {
            val fillModifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(if (isFinished) 1f else progressFraction)
                .clip(CircleShape)
            if (isFinished) {
                Box(modifier = fillModifier.background(colors.alert))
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
            Text(
                text = "${strings.elapsedLabel} ${TimeFormatting.formatMMSS(elapsedMs)}",
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = colors.textMuted
            )
            Text(
                text = "${strings.remainingGenericLabel("${timings.totalBakingMinutes}m")} ${TimeFormatting.formatMMSS(totalRemainingBakeMs)}",
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = colors.textMuted
            )
        }

        if (isFinished) {
            Button(
                onClick = onProceedToCooling,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.success,
                    contentColor = colors.onSuccess
                ),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = strings.moveToCoolingBtn,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        } else if (state.status == TimerStatus.RUNNING) {
            // During active baking, avoid a large pause button to prevent accidental taps.
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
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
                    Icon(primaryBtnIcon, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = primaryBtnLabel, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = onResetClick,
                    shape = RoundedCornerShape(12.dp),
                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.surfaceWarm,
                        contentColor = colors.text
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    modifier = Modifier.height(52.dp)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = strings.btnReset, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            if (state.status == TimerStatus.IDLE) {
                TextButton(
                    onClick = { showScoringDialog = true },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCut,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = strings.scoringGuideBtn,
                        color = colors.accent,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        if (state.status == TimerStatus.RUNNING) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = { showPauseConfirmDialog = true }) {
                    Icon(
                        imageVector = Icons.Rounded.Pause,
                        contentDescription = null,
                        tint = colors.textMuted,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = strings.btnPause,
                        color = colors.textMuted,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                TextButton(onClick = onResetClick) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        tint = colors.textMuted,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = strings.btnReset,
                        color = colors.textMuted,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }

    if (showInfoDialog) {
        val finishClock = TimeFormatting.formatClock(baseStartTs + timings.totalBakingDurationMs)
        StageInfoDialog(
            title = strings.bakingTitle,
            closeLabel = strings.closeBtn,
            onDismiss = { showInfoDialog = false }
        ) {
            Text(
                text = strings.ovenPhaseClosedDesc(timings.closedOvenMinutes, timings.closedOvenTempC),
                style = MaterialTheme.typography.bodySmall,
                color = colors.text
            )
            Text(
                text = strings.ovenPhaseOpenDesc(timings.openOvenMinutes, timings.openOvenTempC),
                style = MaterialTheme.typography.bodySmall,
                color = colors.text
            )
            Text(
                text = strings.ovenPhaseUpsideDownDesc(timings.upsideDownMinutes, timings.upsideDownTempC),
                style = MaterialTheme.typography.bodySmall,
                color = colors.text
            )
            Text(
                text = strings.ovenAutoChainNote,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textMuted
            )
            if (loafCount > 1) {
                Text(
                    text = strings.bakingMultiLoafNote(loafCount, singleLoafGrams),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.infoText
                )
            }
            HorizontalDivider(color = colors.border)
            Text(
                text = "${strings.expectedFinishOvenLabel}: $finishClock",
                style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                color = colors.accent
            )
            Text(
                text = strings.expectedFinishOvenSub(TimeFormatting.formatMMSS(totalRemainingBakeMs)),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textMuted
            )
            TextButton(
                onClick = {
                    showInfoDialog = false
                    showScoringDialog = true
                },
                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ContentCut,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = strings.scoringGuideTitle,
                    color = colors.accent,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }

    if (showScoringDialog) {
        ScoringGuideDialog(
            strings = strings,
            onDismiss = { showScoringDialog = false }
        )
    }

    if (showPauseConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showPauseConfirmDialog = false },
            containerColor = colors.surface,
            shape = RoundedCornerShape(16.dp),
            title = {
                Text(
                    text = strings.ovenPauseConfirmTitle,
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.text
                )
            },
            text = {
                Text(
                    text = strings.ovenPauseConfirmDesc,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textMuted
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showPauseConfirmDialog = false
                        onStartPause()
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.alert,
                        contentColor = colors.onAlert
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text(strings.btnPause, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPauseConfirmDialog = false }) {
                    Text(
                        text = strings.ovenKeepRunningBtn,
                        color = colors.accent,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        )
    }
}

private enum class ScoringPattern {
    SINGLE_EAR,
    CROSS,
    SQUARE,
    WHEAT_STALK,
    S_CURVE
}

@Composable
private fun ScoringGuideDialog(
    strings: AppStrings,
    onDismiss: () -> Unit
) {
    val colors = SourdoughTheme.colors
    val patterns = listOf(
        Triple(ScoringPattern.SINGLE_EAR, strings.scoringEarTitle, strings.scoringEarTip),
        Triple(ScoringPattern.CROSS, strings.scoringCrossTitle, strings.scoringCrossTip),
        Triple(ScoringPattern.SQUARE, strings.scoringSquareTitle, strings.scoringSquareTip),
        Triple(ScoringPattern.WHEAT_STALK, strings.scoringWheatTitle, strings.scoringWheatTip),
        Triple(ScoringPattern.S_CURVE, strings.scoringSpiralTitle, strings.scoringSpiralTip)
    )

    StageInfoDialog(
        title = strings.scoringGuideTitle,
        closeLabel = strings.closeBtn,
        onDismiss = onDismiss
    ) {
        patterns.forEachIndexed { idx, (pattern, title, tip) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ScoringPatternDiagram(
                    pattern = pattern,
                    modifier = Modifier.size(54.dp)
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = colors.text
                    )
                    Text(
                        text = tip,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted
                    )
                }
            }
            if (idx < patterns.lastIndex) {
                HorizontalDivider(thickness = 1.dp, color = colors.border.copy(alpha = 0.45f))
            }
        }
    }
}

@Composable
private fun ScoringPatternDiagram(
    pattern: ScoringPattern,
    modifier: Modifier = Modifier
) {
    val colors = SourdoughTheme.colors
    val loafColor = colors.accent.copy(alpha = 0.24f)
    val rimColor = colors.accent
    val cutColor = colors.text
    val accentCutColor = colors.accentLight

    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val r = size.minDimension * 0.44f

        drawCircle(color = loafColor, radius = r, center = Offset(cx, cy))
        drawCircle(
            color = rimColor,
            radius = r,
            center = Offset(cx, cy),
            style = Stroke(width = 2.dp.toPx())
        )

        val deepStroke = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
        val lightStroke = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)

        when (pattern) {
            ScoringPattern.SINGLE_EAR -> {
                val p = Path().apply {
                    moveTo(cx - r * 0.48f, cy + r * 0.46f)
                    cubicTo(
                        cx - r * 0.40f, cy - r * 0.12f,
                        cx + r * 0.02f, cy - r * 0.46f,
                        cx + r * 0.50f, cy - r * 0.42f
                    )
                }
                drawPath(p, color = cutColor, style = deepStroke)
            }

            ScoringPattern.CROSS -> {
                drawLine(
                    color = cutColor,
                    start = Offset(cx, cy - r * 0.62f),
                    end = Offset(cx, cy + r * 0.62f),
                    strokeWidth = deepStroke.width,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = cutColor,
                    start = Offset(cx - r * 0.62f, cy),
                    end = Offset(cx + r * 0.62f, cy),
                    strokeWidth = deepStroke.width,
                    cap = StrokeCap.Round
                )
            }

            ScoringPattern.SQUARE -> {
                val d = r * 0.44f
                val ext = r * 0.14f
                drawLine(cutColor, Offset(cx - d - ext, cy - d), Offset(cx + d + ext, cy - d), deepStroke.width, StrokeCap.Round)
                drawLine(cutColor, Offset(cx - d - ext, cy + d), Offset(cx + d + ext, cy + d), deepStroke.width, StrokeCap.Round)
                drawLine(cutColor, Offset(cx - d, cy - d - ext), Offset(cx - d, cy + d + ext), deepStroke.width, StrokeCap.Round)
                drawLine(cutColor, Offset(cx + d, cy - d - ext), Offset(cx + d, cy + d + ext), deepStroke.width, StrokeCap.Round)
            }

            ScoringPattern.WHEAT_STALK -> {
                val mainCut = Path().apply {
                    moveTo(cx - r * 0.46f, cy + r * 0.48f)
                    cubicTo(
                        cx - r * 0.48f, cy - r * 0.05f,
                        cx - r * 0.15f, cy - r * 0.44f,
                        cx + r * 0.25f, cy - r * 0.50f
                    )
                }
                drawPath(mainCut, color = cutColor, style = deepStroke)
                val stem = Path().apply {
                    moveTo(cx + r * 0.05f, cy + r * 0.54f)
                    quadraticTo(cx + r * 0.22f, cy + r * 0.05f, cx + r * 0.44f, cy - r * 0.34f)
                }
                drawPath(stem, color = accentCutColor, style = lightStroke)
                val nicks = listOf(
                    Offset(cx + r * 0.12f, cy + r * 0.28f) to Offset(cx + r * 0.34f, cy + r * 0.22f),
                    Offset(cx + r * 0.20f, cy + r * 0.06f) to Offset(cx + r * 0.42f, cy + r * 0.00f),
                    Offset(cx + r * 0.28f, cy - r * 0.14f) to Offset(cx + r * 0.50f, cy - r * 0.18f)
                )
                for ((start, end) in nicks) {
                    drawLine(accentCutColor, start, end, lightStroke.width, StrokeCap.Round)
                }
            }

            ScoringPattern.S_CURVE -> {
                val p = Path().apply {
                    moveTo(cx - r * 0.50f, cy + r * 0.46f)
                    cubicTo(
                        cx - r * 0.52f, cy - r * 0.12f,
                        cx + r * 0.52f, cy + r * 0.12f,
                        cx + r * 0.50f, cy - r * 0.46f
                    )
                }
                drawPath(p, color = cutColor, style = deepStroke)
            }
        }
    }
}

@Composable
private fun CompletedBakeCard(
    bake: BakeSession,
    state: SourdoughState,
    strings: AppStrings,
    coolingDurationMinutes: Int,
    coolingDurationMs: Long,
    elapsedMs: Long,
    remainingMs: Long,
    baseStartTs: Long,
    progressFraction: Float,
    loafCount: Int,
    singleLoafGrams: Int,
    totalDoughGrams: Int,
    totalPrepMs: Long,
    onStartPauseCooling: () -> Unit,
    onFinishCooling: () -> Unit,
    onUpdateBakeName: (String) -> Unit,
    onPrepareCameraCapture: ((Uri) -> Unit) -> Unit,
    onAttachPhotoFromUri: (Uri) -> Unit,
    onClearPhoto: () -> Unit,
    onSyncActiveBake: () -> Unit,
    onStartNewBake: () -> Unit
) {
    val colors = SourdoughTheme.colors
    val focusManager = LocalFocusManager.current
    var nameInput by remember(bake.id, bake.serverUuid) { mutableStateOf(bake.name) }
    var wasFocused by remember(bake.id, bake.serverUuid) { mutableStateOf(false) }
    var showInfoDialog by remember { mutableStateOf(false) }
    var showPhotoPreviewDialog by remember { mutableStateOf(false) }
    var pendingCameraUriString by rememberSaveable(bake.id, bake.serverUuid) { mutableStateOf<String?>(null) }
    var previewBitmap by remember(bake.localPhotoPath) { mutableStateOf<Bitmap?>(null) }
    val isCoolingActive = state.status == TimerStatus.RUNNING || state.status == TimerStatus.PAUSED
    val isCoolingDone = !isCoolingActive

    val pickPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onAttachPhotoFromUri(uri)
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val rawUri = pendingCameraUriString
        pendingCameraUriString = null
        if (success && !rawUri.isNullOrBlank()) {
            onAttachPhotoFromUri(Uri.parse(rawUri))
        }
    }

    LaunchedEffect(bake.localPhotoPath) {
        previewBitmap = PhotoStorageHelper.decodePreviewBitmap(bake.localPhotoPath, maxEdgePx = 512)
    }

    LaunchedEffect(bake.id, bake.serverUuid, bake.name) {
        if (!wasFocused) {
            nameInput = bake.name
        }
    }

    val (coolPillBg, coolPillFg, coolStatusText) = when (state.status) {
        TimerStatus.RUNNING -> Triple(colors.accentSoft, colors.accent, strings.statusCoolingRunning)
        TimerStatus.PAUSED -> Triple(colors.surfaceWarm, colors.textMuted, strings.statusPaused)
        else -> Triple(colors.successSoft, colors.success, strings.statusCoolingFinished)
    }

    val (syncPillBg, syncPillFg, syncIcon, syncLabel) = when (bake.syncStatus) {
        BakeSyncStatus.SYNCED -> listOf(
            colors.successSoft,
            colors.success,
            Icons.Rounded.CloudDone,
            strings.syncStatusSynced
        )
        BakeSyncStatus.SYNCING -> listOf(
            colors.accentSoft,
            colors.accent,
            Icons.Rounded.CloudSync,
            strings.syncStatusSyncing
        )
        BakeSyncStatus.FAILED -> listOf(
            colors.alertSoft,
            colors.alert,
            Icons.Rounded.CloudOff,
            strings.syncStatusFailed
        )
        BakeSyncStatus.IDLE -> listOf(
            colors.surfaceWarm,
            colors.textMuted,
            Icons.Rounded.Sync,
            strings.syncStatusIdle
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            if (isCoolingDone) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(colors.successSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = colors.success,
                        modifier = Modifier.size(26.dp)
                    )
                }
            } else {
                Text(
                    text = strings.coolingTitle,
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.text,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
            Box(modifier = Modifier.align(Alignment.CenterEnd)) {
                StageInfoIconButton(
                    contentDescription = strings.stageInfoDesc,
                    onClick = { showInfoDialog = true }
                )
            }
        }

        if (isCoolingDone) {
            Text(
                text = strings.completedTitle,
                style = MaterialTheme.typography.titleLarge,
                color = colors.success
            )
        }

        // Merged wire-rack cooling status & countdown
        Surface(shape = CircleShape, color = coolPillBg) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(coolPillFg)
                )
                Text(
                    text = coolStatusText.uppercase(),
                    color = coolPillFg,
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }

        if (isCoolingActive) {
            Text(
                text = TimeFormatting.formatMMSS(remainingMs),
                style = MaterialTheme.typography.displayLarge,
                color = colors.text,
                modifier = Modifier.padding(vertical = 2.dp)
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceWarm)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(progressFraction)
                        .clip(CircleShape)
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(colors.accentLight, colors.accent)
                            )
                        )
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onStartPauseCooling,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (state.status == TimerStatus.PAUSED) colors.success else colors.accent,
                        contentColor = if (state.status == TimerStatus.PAUSED) colors.onSuccess else colors.onAccent
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Icon(
                        imageVector = if (state.status == TimerStatus.RUNNING) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (state.status == TimerStatus.RUNNING) strings.btnPause else strings.btnResume,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Button(
                    onClick = onFinishCooling,
                    shape = RoundedCornerShape(12.dp),
                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.successSoft,
                        contentColor = colors.success
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = strings.stageDoneShort,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            HorizontalDivider(thickness = 1.dp, color = colors.border.copy(alpha = 0.45f))
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = strings.completedTotalPrepLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted
                )
                Text(
                    text = TimeFormatting.formatHMS(totalPrepMs),
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = colors.text
                )
            }
            HorizontalDivider(thickness = 1.dp, color = colors.border.copy(alpha = 0.45f))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = strings.completedBatchLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted
                )
                Text(
                    text = strings.loafSingleWeightReadout(loafCount, singleLoafGrams, totalDoughGrams),
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = colors.text
                )
            }
        }

        TextField(
            value = nameInput,
            onValueChange = { nameInput = it },
            singleLine = true,
            label = { Text(strings.bakeNameLabel) },
            placeholder = { Text(strings.bakeNameHint, fontSize = 12.sp) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(
                onDone = {
                    onUpdateBakeName(nameInput)
                    focusManager.clearFocus()
                }
            ),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = colors.surfaceWarm,
                unfocusedContainerColor = colors.surfaceWarm,
                focusedIndicatorColor = colors.accent,
                unfocusedIndicatorColor = colors.border.copy(alpha = 0.6f),
                focusedTextColor = colors.text,
                unfocusedTextColor = colors.text
            ),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { focusState ->
                    if (wasFocused && !focusState.isFocused && nameInput != bake.name) {
                        onUpdateBakeName(nameInput)
                    }
                    wasFocused = focusState.isFocused
                }
        )

        HorizontalDivider(thickness = 1.dp, color = colors.border.copy(alpha = 0.45f))

        // Loaf Photo attachment row (flat, zero nested card boxes)
        if (bake.localPhotoPath.isNullOrBlank()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = strings.extras.loafPhotoLabel,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.text
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            onPrepareCameraCapture { uri ->
                                pendingCameraUriString = uri.toString()
                                takePictureLauncher.launch(uri)
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.surfaceWarm,
                            contentColor = colors.text
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PhotoCamera,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = strings.extras.photoCameraBtn,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Button(
                        onClick = {
                            pickPhotoLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        shape = RoundedCornerShape(10.dp),
                        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.surfaceWarm,
                            contentColor = colors.text
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PhotoLibrary,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = strings.extras.photoGalleryBtn,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.surfaceWarm)
                        .clickable { showPhotoPreviewDialog = true },
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = previewBitmap
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = strings.extras.photoPreviewTitle,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.PhotoCamera,
                            contentDescription = null,
                            tint = colors.textMuted,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = strings.extras.loafPhotoLabel,
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.text
                    )
                    Text(
                        text = if (bake.photoSynced) {
                            strings.extras.photoSyncedStatus
                        } else {
                            strings.extras.photoReadyStatus
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = if (bake.photoSynced) colors.success else colors.textMuted
                    )
                }

                IconButton(
                    onClick = {
                        onPrepareCameraCapture { uri ->
                            pendingCameraUriString = uri.toString()
                            takePictureLauncher.launch(uri)
                        }
                    },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PhotoCamera,
                        contentDescription = strings.extras.photoCameraBtn,
                        tint = colors.textMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }

                IconButton(
                    onClick = {
                        pickPhotoLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PhotoLibrary,
                        contentDescription = strings.extras.photoReplaceBtn,
                        tint = colors.textMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }

                IconButton(
                    onClick = onClearPhoto,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = strings.extras.photoRemoveBtn,
                        tint = colors.alert,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Surface(
                shape = CircleShape,
                color = syncPillBg as Color
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = syncIcon as androidx.compose.ui.graphics.vector.ImageVector,
                        contentDescription = null,
                        tint = syncPillFg as Color,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = syncLabel as String,
                        color = syncPillFg,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Button(
                onClick = {
                    if (nameInput != bake.name) {
                        onUpdateBakeName(nameInput)
                    }
                    focusManager.clearFocus()
                    onSyncActiveBake()
                },
                enabled = bake.syncStatus != BakeSyncStatus.SYNCING,
                shape = RoundedCornerShape(10.dp),
                elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accentSoft,
                    contentColor = colors.accent
                ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Sync,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = strings.syncNowBtn,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Button(
            onClick = {
                nameInput = ""
                onStartNewBake()
            },
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.accent,
                contentColor = colors.onAccent
            ),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
        ) {
            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = strings.startNewBakeBtn,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }

    if (showInfoDialog) {
        val readyClock = TimeFormatting.formatClock(baseStartTs + coolingDurationMs)
        StageInfoDialog(
            title = if (isCoolingActive) strings.coolingTitle else strings.completedTitle,
            closeLabel = strings.closeBtn,
            onDismiss = { showInfoDialog = false }
        ) {
            Text(
                text = if (isCoolingDone) strings.coolingDoneSub else strings.coolingDesc(coolingDurationMinutes),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.text
            )
            Text(
                text = strings.coolingAirGapTip,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textMuted
            )
            if (isCoolingActive) {
                HorizontalDivider(color = colors.border)
                Text(
                    text = "${strings.expectedFinishCoolingLabel}: $readyClock",
                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                    color = colors.accent
                )
            }
            if (!bake.lastSyncError.isNullOrBlank()) {
                HorizontalDivider(color = colors.border)
                Text(
                    text = bake.lastSyncError,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.alert
                )
            }
        }
    }

    if (showPhotoPreviewDialog && !bake.localPhotoPath.isNullOrBlank()) {
        Dialog(onDismissRequest = { showPhotoPreviewDialog = false }) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = strings.extras.photoPreviewTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.text
                        )
                        IconButton(
                            onClick = { showPhotoPreviewDialog = false },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = strings.closeBtn,
                                tint = colors.textMuted,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    val fullBmp = previewBitmap
                    if (fullBmp != null) {
                        Image(
                            bitmap = fullBmp.asImageBitmap(),
                            contentDescription = strings.extras.photoPreviewTitle,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(300.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.surfaceWarm)
                        )
                    } else {
                        Text(
                            text = strings.extras.photoDecodeError,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.alert
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                showPhotoPreviewDialog = false
                                pickPhotoLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            shape = RoundedCornerShape(10.dp),
                            elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.surfaceWarm,
                                contentColor = colors.text
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(strings.extras.photoReplaceBtn, fontWeight = FontWeight.SemiBold)
                        }
                        Button(
                            onClick = {
                                showPhotoPreviewDialog = false
                                onClearPhoto()
                            },
                            shape = RoundedCornerShape(10.dp),
                            elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.alertSoft,
                                contentColor = colors.alert
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(strings.extras.photoRemoveBtn, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}
