package com.sourdough.timer.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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

@Composable
fun AppHeader(
    strings: AppStrings,
    lang: AppLanguage,
    themeMode: ThemeMode,
    muted: Boolean,
    onLanguageSelected: (AppLanguage) -> Unit,
    onCycleThemeMode: () -> Unit,
    onToggleMute: () -> Unit,
    modifier: Modifier = Modifier
) {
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

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LanguageSwitch(
                selected = lang,
                onSelect = onLanguageSelected
            )

            Spacer(modifier = Modifier.weight(1f))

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
