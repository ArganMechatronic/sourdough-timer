package com.sourdough.timer.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sourdough.timer.data.ScalingCalculator
import com.sourdough.timer.data.SourdoughState
import com.sourdough.timer.i18n.AppStrings
import com.sourdough.timer.ui.theme.SourdoughTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecipeScreen(
    state: SourdoughState,
    strings: AppStrings,
    onFlourGramsSelected: (Int) -> Unit,
    onAdjustFlourGrams: (Int) -> Unit,
    onLoafCountSelected: (Int) -> Unit,
    onToggleIngredient: (String) -> Unit,
    onJumpToTimer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SourdoughTheme.colors
    val scalingLocked = state.isScalingLocked()
    val ingredients = remember(state.flourGrams, state.loafCount, state.lang) {
        ScalingCalculator.scaledIngredientsList(state.flourGrams, state.loafCount, state.lang)
    }
    val calculatedIng = remember(state.flourGrams, state.loafCount) {
        ScalingCalculator.ingredients(state.flourGrams, state.loafCount)
    }
    val recipeSteps = remember(state.flourGrams, state.loafCount, state.lang) {
        ScalingCalculator.scaledRecipeSteps(state.flourGrams, state.loafCount, state.lang)
    }

    var flourInputText by remember { mutableStateOf(state.flourGrams.toString()) }
    var wasFocused by remember { mutableStateOf(false) }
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
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Ingredients & Scaling Card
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
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = strings.ingredientsTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.text
                    )
                    Text(
                        text = strings.ingredientsHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted
                    )
                }

                // Quick-select flour presets (500g, 600g, 1000g, 1500g)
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
                                enabled = !scalingLocked,
                                onClick = {
                                    focusManager.clearFocus()
                                    onFlourGramsSelected(preset)
                                }
                            )
                        }
                    }

                    // Buffered custom flour input + -50g / +50g steppers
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
                            enabled = !scalingLocked && state.flourGrams > ScalingCalculator.MIN_FLOUR_GRAMS,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, colors.border),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = colors.surfaceWarm,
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
                            enabled = !scalingLocked,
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
                                unfocusedTextColor = colors.text,
                                disabledBorderColor = colors.border,
                                disabledTextColor = colors.textMuted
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
                            enabled = !scalingLocked && state.flourGrams < ScalingCalculator.MAX_FLOUR_GRAMS,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, colors.border),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = colors.surfaceWarm,
                                contentColor = colors.text
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("+50g", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Loaf count stepper & single-loaf dough weight readout
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.surfaceWarm,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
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
                                    enabled = !scalingLocked && state.loafCount > ScalingCalculator.MIN_LOAF_COUNT,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, colors.border),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = colors.surface,
                                        contentColor = colors.text
                                    ),
                                    contentPadding = PaddingValues(0.dp),
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Remove,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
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
                                    enabled = !scalingLocked && state.loafCount < ScalingCalculator.MAX_LOAF_COUNT,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, colors.border),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = colors.surface,
                                        contentColor = colors.text
                                    ),
                                    contentPadding = PaddingValues(0.dp),
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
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
                }

                if (scalingLocked) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = colors.accentSoft,
                        border = BorderStroke(1.dp, colors.accentBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = strings.scalingLockedNote,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.text
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ingredients.forEach { ingredient ->
                        val isChecked = ingredient.id in state.checkedIngredients
                        val bg = if (isChecked) colors.successSoft else colors.background
                        val border = if (isChecked) colors.successBorder else colors.border

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = bg,
                            border = BorderStroke(1.dp, border),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onToggleIngredient(ingredient.id) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(top = 8.dp, bottom = 4.dp, end = 4.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = ingredient.title,
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            textDecoration = if (isChecked) TextDecoration.LineThrough else TextDecoration.None
                                        ),
                                        color = if (isChecked) colors.textMuted else colors.text
                                    )
                                    Text(
                                        text = ingredient.detail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textMuted
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Preparation Steps Card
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
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = strings.prepTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.text
                    )
                    Text(
                        text = strings.prepHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    recipeSteps.forEach { step ->
                        val bg = if (step.highlight) colors.accentSoft else colors.background
                        val border = if (step.highlight) colors.accentBorder else colors.border

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = bg,
                            border = BorderStroke(1.dp, border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(colors.accent),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = step.num.toString(),
                                        color = colors.onAccent,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = step.title(state.lang),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.text
                                    )
                                    Text(
                                        text = step.body(state.lang),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.textMuted
                                    )

                                    if (step.highlight) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Button(
                                            onClick = onJumpToTimer,
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = colors.accent,
                                                contentColor = colors.onAccent
                                            ),
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                            modifier = Modifier.height(38.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Timer,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = strings.goToTimer,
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
            }
        }

        // Primary CTA to proceed from Recipe & Ingredients into the Bake Timer
        Button(
            onClick = onJumpToTimer,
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
            Icon(
                imageVector = Icons.Rounded.Timer,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = strings.goToTimer,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun ScaleChip(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val colors = SourdoughTheme.colors
    if (selected) {
        Button(
            onClick = onClick,
            enabled = enabled,
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.accent,
                contentColor = colors.onAccent
            ),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            modifier = Modifier.height(38.dp)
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
            enabled = enabled,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, colors.border),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = colors.surfaceWarm,
                contentColor = colors.text
            ),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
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
