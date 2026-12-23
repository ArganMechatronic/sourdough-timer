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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Timer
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sourdough.timer.data.BakeAlarmTarget
import com.sourdough.timer.data.BakeStage
import com.sourdough.timer.data.FlourAdjustTarget
import com.sourdough.timer.data.FlourMixConfig
import com.sourdough.timer.data.FlourMixPreset
import com.sourdough.timer.data.ScalingCalculator
import com.sourdough.timer.data.SeedType
import com.sourdough.timer.data.SourdoughState
import com.sourdough.timer.data.TimeFormatting
import com.sourdough.timer.data.TimerStatus
import com.sourdough.timer.i18n.AppStrings
import com.sourdough.timer.ui.theme.SourdoughTheme
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecipeScreen(
    state: SourdoughState,
    nowMs: Long,
    strings: AppStrings,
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
    onStartPauseAutolyse: () -> Unit,
    onResetAutolyse: () -> Unit,
    onProceedToBulk: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SourdoughTheme.colors
    val scalingLocked = state.isScalingLocked()
    val flourMix = state.flourMix
    val timings = remember(state.flourGrams, state.loafCount, state.ambientTempC, flourMix) {
        state.currentTimings()
    }
    val ingredients = remember(state.flourGrams, state.loafCount, flourMix, state.lang) {
        ScalingCalculator.scaledIngredientsList(state.flourGrams, state.loafCount, state.lang, flourMix)
    }
    val calculatedIng = remember(state.flourGrams, state.loafCount, flourMix) {
        ScalingCalculator.ingredients(state.flourGrams, state.loafCount, flourMix)
    }
    // Only pre-bulk mixing steps (1..3); steps 4..8 are live stages on the timeline
    val mixingSteps = remember(state.flourGrams, state.loafCount, flourMix, state.ambientTempC, state.lang) {
        ScalingCalculator.scaledRecipeSteps(
            state.flourGrams,
            state.loafCount,
            state.lang,
            flourMix,
            state.ambientTempC
        ).filter { it.num <= 3 }
    }

    var flourInputText by remember { mutableStateOf(state.flourGrams.toString()) }
    var wasFocused by remember { mutableStateOf(false) }
    var seedsExpanded by remember { mutableStateOf(false) }
    var showPrepInfoDialog by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current

    LaunchedEffect(state.flourGrams) {
        flourInputText = state.flourGrams.toString()
    }

    fun commitFlourInput() {
        val parsed = flourInputText.trim().toIntOrNull()
        if (parsed != null) {
            val clamped = ScalingCalculator.clampFlourGrams(parsed)
            flourInputText = clamped.toString()
            onFlourGramsSelected(clamped)
        } else {
            flourInputText = state.flourGrams.toString()
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Ingredients & Scaling Card (flat minimalist outline matching background)
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = colors.background,
            border = BorderStroke(1.25.dp, colors.border),
            shadowElevation = 0.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.ingredientsTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.text
                        )
                        if (scalingLocked) {
                            Text(
                                text = strings.prepBatchSummary(
                                    calculatedIng.flourGrams,
                                    calculatedIng.loafCount,
                                    calculatedIng.totalDoughWeightGrams
                                ),
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = colors.accent
                            )
                            val mixSeedNote = if (calculatedIng.totalSeedGrams > 0) {
                                " • ${calculatedIng.totalSeedGrams}g ${strings.extras.seedsLabel.lowercase()}"
                            } else {
                                ""
                            }
                            Text(
                                text = "${presetLabelForId(flourMix.presetId, strings)} • ${flourMix.whiteWheatPct}/${flourMix.wholemealPct}/${flourMix.ryePct}% • ${formatHydrationPct(flourMix.hydrationPct)}%$mixSeedNote",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFeatureSettings = "tnum"
                                ),
                                color = colors.textMuted
                            )
                        }
                    }

                    IconButton(
                        onClick = { showPrepInfoDialog = true },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = strings.stageInfoDesc,
                            tint = colors.textMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Only show scaling controls when editable (before bake timer starts)
                if (!scalingLocked) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = strings.flourAmountLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.text
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ScalingCalculator.FLOUR_PRESETS.forEach { preset ->
                                ScaleChip(
                                    label = "${preset}g",
                                    selected = state.flourGrams == preset,
                                    onClick = {
                                        focusManager.clearFocus()
                                        onFlourGramsSelected(preset)
                                    }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    focusManager.clearFocus()
                                    onAdjustFlourGrams(-ScalingCalculator.FLOUR_STEP_GRAMS)
                                },
                                enabled = state.flourGrams > ScalingCalculator.MIN_FLOUR_GRAMS,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, colors.border),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = colors.background,
                                    contentColor = colors.text
                                ),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text("-50g", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }

                            OutlinedTextField(
                                value = flourInputText,
                                onValueChange = { raw ->
                                    if (raw.length <= 5 && raw.all { it.isDigit() }) {
                                        flourInputText = raw
                                    }
                                },
                                singleLine = true,
                                placeholder = { Text(strings.flourInputHint, fontSize = 12.sp) },
                                suffix = { Text("g", color = colors.textMuted) },
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Number,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(
                                    onDone = {
                                        commitFlourInput()
                                        focusManager.clearFocus()
                                    }
                                ),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = colors.accent,
                                    unfocusedBorderColor = colors.border,
                                    focusedTextColor = colors.text,
                                    unfocusedTextColor = colors.text
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .onFocusChanged { focusState ->
                                        if (wasFocused && !focusState.isFocused) {
                                            commitFlourInput()
                                        }
                                        wasFocused = focusState.isFocused
                                    }
                            )

                            OutlinedButton(
                                onClick = {
                                    focusManager.clearFocus()
                                    onAdjustFlourGrams(ScalingCalculator.FLOUR_STEP_GRAMS)
                                },
                                enabled = state.flourGrams < ScalingCalculator.MAX_FLOUR_GRAMS,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, colors.border),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = colors.background,
                                    contentColor = colors.text
                                ),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text("+50g", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    HorizontalDivider(color = colors.border.copy(alpha = 0.6f))

                    // Inline loaf count stepper & dough weight readout (no nested box)
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = strings.loafCountLabel,
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.text
                            )

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { onLoafCountSelected(state.loafCount - 1) },
                                    enabled = state.loafCount > ScalingCalculator.MIN_LOAF_COUNT,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, colors.border),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = colors.background,
                                        contentColor = colors.text
                                    ),
                                    contentPadding = PaddingValues(0.dp),
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Remove,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }

                                Text(
                                    text = state.loafCount.toString(),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = colors.text
                                )

                                OutlinedButton(
                                    onClick = { onLoafCountSelected(state.loafCount + 1) },
                                    enabled = state.loafCount < ScalingCalculator.MAX_LOAF_COUNT,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, colors.border),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = colors.background,
                                        contentColor = colors.text
                                    ),
                                    contentPadding = PaddingValues(0.dp),
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }

                        Text(
                            text = strings.loafSingleWeightReadout(
                                calculatedIng.loafCount,
                                calculatedIng.singleLoafDoughWeightGrams,
                                calculatedIng.totalDoughWeightGrams
                            ),
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = colors.accent
                        )
                    }

                    HorizontalDivider(color = colors.border.copy(alpha = 0.6f))

                    // Flour & seed blend presets + custom baker's % steppers (flat, zero nested cards)
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = strings.extras.flourMixLabel,
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.text
                            )
                            if (flourMix.isCustom) {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(colors.accentSoft)
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = strings.extras.presetCustom,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.accent
                                    )
                                }
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FlourMixPreset.entries.forEach { preset ->
                                ScaleChip(
                                    label = presetLabelForId(preset.id, strings),
                                    selected = flourMix.presetId == preset.id,
                                    onClick = {
                                        focusManager.clearFocus()
                                        onSelectFlourMixPreset(preset)
                                    }
                                )
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            MixPercentStepperRow(
                                label = strings.extras.flourWhiteLabel,
                                valueText = "${flourMix.whiteWheatPct}% • ${calculatedIng.whiteWheatGrams}g",
                                minusLabel = "-5%",
                                plusLabel = "+5%",
                                minusEnabled = flourMix.whiteWheatPct > 0,
                                plusEnabled = flourMix.whiteWheatPct < 100,
                                onMinus = { onAdjustFlourPct(FlourAdjustTarget.WHITE_WHEAT, -5) },
                                onPlus = { onAdjustFlourPct(FlourAdjustTarget.WHITE_WHEAT, 5) }
                            )
                            MixPercentStepperRow(
                                label = strings.extras.flourWholemealLabel,
                                valueText = "${flourMix.wholemealPct}% • ${calculatedIng.wholemealGrams}g",
                                minusLabel = "-5%",
                                plusLabel = "+5%",
                                minusEnabled = flourMix.wholemealPct > 0,
                                plusEnabled = flourMix.wholemealPct < 100,
                                onMinus = { onAdjustFlourPct(FlourAdjustTarget.WHOLEMEAL, -5) },
                                onPlus = { onAdjustFlourPct(FlourAdjustTarget.WHOLEMEAL, 5) }
                            )
                            MixPercentStepperRow(
                                label = strings.extras.flourRyeLabel,
                                valueText = "${flourMix.ryePct}% • ${calculatedIng.ryeGrams}g",
                                minusLabel = "-5%",
                                plusLabel = "+5%",
                                minusEnabled = flourMix.ryePct > 0,
                                plusEnabled = flourMix.ryePct < 100,
                                onMinus = { onAdjustFlourPct(FlourAdjustTarget.RYE, -5) },
                                onPlus = { onAdjustFlourPct(FlourAdjustTarget.RYE, 5) }
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { seedsExpanded = !seedsExpanded }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = strings.extras.seedsLabel,
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.text
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = if (calculatedIng.totalSeedGrams > 0) {
                                        "${flourMix.totalSeedPct}% • ${calculatedIng.totalSeedGrams}g"
                                    } else {
                                        "0%"
                                    },
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = if (calculatedIng.totalSeedGrams > 0) colors.accent else colors.textMuted
                                )
                                Icon(
                                    imageVector = if (seedsExpanded) {
                                        Icons.Rounded.ExpandLess
                                    } else {
                                        Icons.Rounded.ExpandMore
                                    },
                                    contentDescription = null,
                                    tint = colors.textMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        if (seedsExpanded) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                SeedType.entries.forEach { seedType ->
                                    val pct = flourMix.seedPct(seedType.sku)
                                    val grams = (calculatedIng.flourGrams * pct / 100.0).roundToInt()
                                    MixPercentStepperRow(
                                        label = seedType.label(state.lang),
                                        valueText = "${pct}% • ${grams}g",
                                        minusLabel = "-1%",
                                        plusLabel = "+1%",
                                        minusEnabled = pct > 0,
                                        plusEnabled = pct < FlourMixConfig.MAX_SINGLE_SEED_PCT &&
                                            flourMix.totalSeedPct < FlourMixConfig.MAX_TOTAL_SEED_PCT,
                                        onMinus = { onAdjustSeedPct(seedType, -1) },
                                        onPlus = { onAdjustSeedPct(seedType, 1) }
                                    )
                                }
                            }
                        }

                        MixPercentStepperRow(
                            label = strings.extras.hydrationLabel,
                            valueText = "${formatHydrationPct(flourMix.hydrationPct)}% • ${calculatedIng.waterNominalGrams}g",
                            minusLabel = "-1%",
                            plusLabel = "+1%",
                            minusEnabled = flourMix.hydrationPct > FlourMixConfig.MIN_HYDRATION_PCT,
                            plusEnabled = flourMix.hydrationPct < FlourMixConfig.MAX_HYDRATION_PCT,
                            onMinus = { onAdjustHydrationPct(-1.0) },
                            onPlus = { onAdjustHydrationPct(1.0) }
                        )
                        // Kitchen / ambient temperature stepper + auto-detect (drives Q10 bulk time)
                        HorizontalDivider(color = colors.border.copy(alpha = 0.45f))

                        val tempDisplay = if (state.ambientTempC % 1.0 == 0.0) {
                            "${state.ambientTempC.toInt()}°C"
                        } else {
                            String.format(Locale.US, "%.1f°C", state.ambientTempC)
                        }
                        val bulkCompact = ScalingCalculator.formatDurationCompact(timings.bulkMinutes)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                                        text = strings.extras.ambientTempLabel,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.text
                                    )
                                    Text(
                                        text = strings.extras.ambientTempBulkEst(bulkCompact),
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontWeight = FontWeight.SemiBold,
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
                                    enabled = !isDetectingTemp,
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    if (isDetectingTemp) {
                                        CircularProgressIndicator(
                                            strokeWidth = 2.dp,
                                            color = colors.accent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.MyLocation,
                                            contentDescription = strings.extras.ambientTempDetectDesc,
                                            tint = colors.accent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                OutlinedButton(
                                    onClick = { onAdjustAmbientTemp(-1.0) },
                                    enabled = state.ambientTempC > ScalingCalculator.MIN_AMBIENT_TEMP_C,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, colors.border),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = colors.background,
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

                                OutlinedButton(
                                    onClick = { onAdjustAmbientTemp(1.0) },
                                    enabled = state.ambientTempC < ScalingCalculator.MAX_AMBIENT_TEMP_C,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, colors.border),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = colors.background,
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
                    }
                }

                HorizontalDivider(color = colors.border.copy(alpha = 0.6f))

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    ingredients.forEachIndexed { idx, ingredient ->
                        val isChecked = ingredient.id in state.checkedIngredients
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isChecked) colors.successSoft else Color.Transparent)
                                .clickable { onToggleIngredient(ingredient.id) }
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Checkbox(
                                checked = isChecked,
                                onCheckedChange = { onToggleIngredient(ingredient.id) },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = colors.success,
                                    uncheckedColor = colors.textMuted,
                                    checkmarkColor = colors.onSuccess
                                )
                            )
                            Text(
                                text = ingredient.title,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    textDecoration = if (isChecked) TextDecoration.LineThrough else TextDecoration.None
                                ),
                                color = if (isChecked) colors.textMuted else colors.text,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 4.dp)
                            )
                        }
                        if (idx < ingredients.lastIndex && !isChecked) {
                            HorizontalDivider(
                                color = colors.border.copy(alpha = 0.35f),
                                modifier = Modifier.padding(start = 48.dp)
                            )
                        }
                    }
                }

                // Facultative 20-minute Autolyse countdown timer (before adding starter)
                if (state.bakeStage == BakeStage.PREPARATION) {
                    val autolyseDurationMs = BakeAlarmTarget.AUTOLYSE_DURATION_MS
                    val autolyseElapsedMs = state.currentStageElapsedMs(nowMs)
                        .coerceIn(0L, autolyseDurationMs)
                    val autolyseRemainingMs = (autolyseDurationMs - autolyseElapsedMs)
                        .coerceAtLeast(0L)
                    val autolyseProgress = (autolyseElapsedMs.toFloat() / autolyseDurationMs.toFloat())
                        .coerceIn(0f, 1f)

                    HorizontalDivider(color = colors.border.copy(alpha = 0.6f))

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (state.status == TimerStatus.FINISHED) {
                                        Icons.Rounded.Check
                                    } else {
                                        Icons.Rounded.Timer
                                    },
                                    contentDescription = null,
                                    tint = when (state.status) {
                                        TimerStatus.FINISHED -> colors.success
                                        TimerStatus.RUNNING -> colors.accent
                                        else -> colors.textMuted
                                    },
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = strings.autolyseTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.text
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = if (state.status == TimerStatus.FINISHED) {
                                        colors.successSoft
                                    } else {
                                        colors.surfaceWarm
                                    }
                                ) {
                                    Text(
                                        text = if (state.status == TimerStatus.FINISHED) {
                                            strings.autolyseDoneLabel.uppercase()
                                        } else {
                                            strings.autolyseOptionalTag.uppercase()
                                        },
                                        color = if (state.status == TimerStatus.FINISHED) {
                                            colors.success
                                        } else {
                                            colors.textMuted
                                        },
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }

                            when (state.status) {
                                TimerStatus.IDLE -> {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = TimeFormatting.formatMMSS(autolyseDurationMs),
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontWeight = FontWeight.Bold,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            color = colors.textMuted
                                        )
                                        OutlinedButton(
                                            onClick = onStartPauseAutolyse,
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, colors.accentBorder),
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                containerColor = colors.background,
                                                contentColor = colors.accent
                                            ),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                            modifier = Modifier.height(34.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.PlayArrow,
                                                contentDescription = null,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = strings.btnStart,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                                TimerStatus.RUNNING, TimerStatus.PAUSED -> {
                                    Text(
                                        text = TimeFormatting.formatMMSS(autolyseRemainingMs),
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontWeight = FontWeight.ExtraBold,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = if (state.status == TimerStatus.RUNNING) {
                                            colors.accent
                                        } else {
                                            colors.textMuted
                                        }
                                    )
                                }
                                TimerStatus.FINISHED -> {
                                    IconButton(
                                        onClick = onResetAutolyse,
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = strings.btnReset,
                                            tint = colors.textMuted,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }

                        if (state.status == TimerStatus.RUNNING || state.status == TimerStatus.PAUSED) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(CircleShape)
                                    .background(colors.surfaceWarm)
                                    .border(1.dp, colors.border, CircleShape)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(autolyseProgress)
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
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = onStartPauseAutolyse,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (state.status == TimerStatus.PAUSED) {
                                            colors.successBorder
                                        } else {
                                            colors.accentBorder
                                        }
                                    ),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = colors.background,
                                        contentColor = if (state.status == TimerStatus.PAUSED) {
                                            colors.success
                                        } else {
                                            colors.accent
                                        }
                                    ),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(38.dp)
                                ) {
                                    Icon(
                                        imageVector = if (state.status == TimerStatus.RUNNING) {
                                            Icons.Rounded.Pause
                                        } else {
                                            Icons.Rounded.PlayArrow
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (state.status == TimerStatus.RUNNING) {
                                            strings.btnPause
                                        } else {
                                            strings.btnResume
                                        },
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                OutlinedButton(
                                    onClick = onResetAutolyse,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, colors.border),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = colors.background,
                                        contentColor = colors.textMuted
                                    ),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.height(38.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = strings.btnReset,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Primary CTA when Prep is the active stage
        if (state.bakeStage == BakeStage.PREPARATION) {
            Button(
                onClick = onProceedToBulk,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.onAccent
                ),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Text(
                    text = strings.proceedToBulkBtn,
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
        }
    }

    if (showPrepInfoDialog) {
        AlertDialog(
            onDismissRequest = { showPrepInfoDialog = false },
            containerColor = colors.surface,
            shape = RoundedCornerShape(16.dp),
            title = {
                Text(
                    text = strings.prepTipsTitle,
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.text
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = strings.prepFlourTip(
                            calculatedIng.whiteWheatGrams,
                            calculatedIng.wholemealGrams,
                            calculatedIng.ryeGrams
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.text
                    )
                    Text(
                        text = strings.extras.seedSoakerTip,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted
                    )
                    Text(
                        text = strings.prepStarterTip(
                            calculatedIng.morningMatureStarterMinGrams,
                            calculatedIng.morningMatureStarterMaxGrams,
                            calculatedIng.morningWaterGrams,
                            calculatedIng.morningFlourGrams
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted
                    )
                    Text(
                        text = strings.extras.ambientTempTip,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted
                    )
                    HorizontalDivider(color = colors.border)
                    Text(
                        text = strings.prepMixingTitle,
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.text
                    )
                    mixingSteps.forEach { step ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(colors.accentSoft),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = step.num.toString(),
                                    color = colors.accent,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = step.title(state.lang),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.text
                                )
                                Text(
                                    text = step.body(state.lang),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textMuted
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPrepInfoDialog = false }) {
                    Text(
                        text = strings.closeBtn,
                        color = colors.accent,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        )
    }
}

@Composable
private fun ScaleChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = SourdoughTheme.colors
    if (selected) {
        Button(
            onClick = onClick,
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.accent,
                contentColor = colors.onAccent
            ),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            modifier = Modifier.height(36.dp)
        ) {
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
        }
    } else {
        OutlinedButton(
            onClick = onClick,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, colors.border),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = colors.background,
                contentColor = colors.text
            ),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            modifier = Modifier.height(36.dp)
        ) {
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun MixPercentStepperRow(
    label: String,
    valueText: String,
    minusLabel: String,
    plusLabel: String,
    minusEnabled: Boolean,
    plusEnabled: Boolean,
    onMinus: () -> Unit,
    onPlus: () -> Unit
) {
    val colors = SourdoughTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = colors.text,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = valueText,
            style = MaterialTheme.typography.bodySmall.copy(
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum"
            ),
            color = colors.textMuted
        )
        OutlinedButton(
            onClick = onMinus,
            enabled = minusEnabled,
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, colors.border),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = colors.background,
                contentColor = colors.text
            ),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
            modifier = Modifier.height(30.dp)
        ) {
            Text(text = minusLabel, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        OutlinedButton(
            onClick = onPlus,
            enabled = plusEnabled,
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, colors.border),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = colors.background,
                contentColor = colors.text
            ),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
            modifier = Modifier.height(30.dp)
        ) {
            Text(text = plusLabel, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }
}

private fun presetLabelForId(presetId: String, strings: AppStrings): String = when (presetId) {
    FlourMixPreset.CLASSIC_COUNTRY.id -> strings.extras.presetClassic
    FlourMixPreset.TARTINE_COUNTRY.id -> strings.extras.presetTartine
    FlourMixPreset.WHOLEMEAL_HEARTH.id -> strings.extras.presetWholemeal
    FlourMixPreset.RYE_WHEAT.id -> strings.extras.presetRye
    FlourMixPreset.SEEDED_MULTIGRAIN.id -> strings.extras.presetSeeded
    else -> strings.extras.presetCustom
}

private fun formatHydrationPct(hydrationPct: Double): String {
    val rounded = (hydrationPct * 10.0).roundToInt() / 10.0
    return if (rounded % 1.0 == 0.0) {
        rounded.toInt().toString()
    } else {
        String.format(Locale.US, "%.1f", rounded)
    }
}
