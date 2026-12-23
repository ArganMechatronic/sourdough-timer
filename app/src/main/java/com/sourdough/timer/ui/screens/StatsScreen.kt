package com.sourdough.timer.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.sourdough.timer.data.AppLanguage
import com.sourdough.timer.data.BakeStatsResponse
import com.sourdough.timer.data.BakeSyncResult
import com.sourdough.timer.data.FlourMixPreset
import com.sourdough.timer.data.RecentBakeStat
import com.sourdough.timer.i18n.AppStrings
import com.sourdough.timer.ui.StatsUiState
import com.sourdough.timer.ui.theme.SourdoughTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

private data class MixSegment(
    val label: String,
    val grams: Double,
    val color: Color
)

@Composable
fun StatsScreen(
    statsState: StatsUiState,
    serverBaseUrl: String,
    lang: AppLanguage,
    strings: AppStrings,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onFetchPhotoBytes: suspend (String) -> BakeSyncResult<ByteArray>,
    modifier: Modifier = Modifier
) {
    val colors = SourdoughTheme.colors
    var selectedPhotoBake by remember { mutableStateOf<RecentBakeStat?>(null) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Minimalist top bar with borderless back & refresh icons
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(40.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = strings.extras.statsBackDesc,
                    tint = colors.textMuted,
                    modifier = Modifier.size(22.dp)
                )
            }

            Text(
                text = strings.extras.statsTitle,
                style = MaterialTheme.typography.titleLarge,
                color = colors.text,
                modifier = Modifier.align(Alignment.Center)
            )

            IconButton(
                onClick = onRefresh,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .size(40.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = strings.extras.statsRefreshDesc,
                    tint = colors.textMuted,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        when (statsState) {
            StatsUiState.Idle, StatsUiState.Loading -> {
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
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(
                            color = colors.accent,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(28.dp)
                        )
                        Text(
                            text = strings.extras.statsLoading,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textMuted
                        )
                    }
                }
            }

            is StatsUiState.Error -> {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.background,
                    border = BorderStroke(1.25.dp, colors.alertBorder),
                    shadowElevation = 0.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudOff,
                            contentDescription = null,
                            tint = colors.alert,
                            modifier = Modifier.size(30.dp)
                        )
                        Text(
                            text = strings.extras.statsOfflineTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.alert
                        )
                        Text(
                            text = serverBaseUrl,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.text
                        )
                        Text(
                            text = statsState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted,
                            textAlign = TextAlign.Center
                        )
                        OutlinedButton(
                            onClick = onRefresh,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, colors.accentBorder),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = colors.accentSoft,
                                contentColor = colors.accent
                            ),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = strings.extras.statsRetryBtn,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            is StatsUiState.Loaded -> {
                val stats = statsState.stats
                if (stats.totalBakes == 0) {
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
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.BarChart,
                                contentDescription = null,
                                tint = colors.textMuted,
                                modifier = Modifier.size(32.dp)
                            )
                            Text(
                                text = strings.extras.statsEmptyTitle,
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.text
                            )
                            Text(
                                text = strings.extras.statsEmptyDesc,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textMuted,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    KpiSummaryCard(stats = stats, strings = strings)
                    FlourWeightBarChartCard(stats = stats, strings = strings)
                    FlourMixBreakdownCard(stats = stats, strings = strings)
                    RecentBakesCard(
                        stats = stats,
                        lang = lang,
                        strings = strings,
                        onViewPhoto = { selectedPhotoBake = it }
                    )
                }
            }
        }
    }

    val photoBake = selectedPhotoBake
    if (photoBake != null) {
        RemotePhotoViewerDialog(
            bake = photoBake,
            strings = strings,
            onFetchPhotoBytes = onFetchPhotoBytes,
            onDismiss = { selectedPhotoBake = null }
        )
    }
}

@Composable
private fun KpiSummaryCard(
    stats: BakeStatsResponse,
    strings: AppStrings
) {
    val colors = SourdoughTheme.colors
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
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                KpiCell(
                    label = strings.extras.statsKpiTotalBakes,
                    value = "${stats.completedBakes} / ${stats.totalBakes}",
                    sub = "${stats.totalLoaves} ${strings.extras.statsLoavesLabel}",
                    modifier = Modifier.weight(1f)
                )
                KpiCell(
                    label = strings.extras.statsKpiTotalFlour,
                    value = formatFlourWeight(stats.totalFlourGrams),
                    sub = formatFlourWeight(stats.totalDoughWeightGrams),
                    modifier = Modifier.weight(1f)
                )
            }
            HorizontalDivider(color = colors.border.copy(alpha = 0.5f))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                KpiCell(
                    label = strings.extras.statsKpiAvgHydration,
                    value = "${formatOneDecimal(stats.avgHydrationPct)}%",
                    sub = null,
                    modifier = Modifier.weight(1f)
                )
                KpiCell(
                    label = strings.extras.statsKpiAvgPrep,
                    value = formatPrepMinutes(stats.avgPrepTimeMinutes),
                    sub = null,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun KpiCell(
    label: String,
    value: String,
    sub: String?,
    modifier: Modifier = Modifier
) {
    val colors = SourdoughTheme.colors
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall.copy(
                fontWeight = FontWeight.ExtraBold,
                fontFeatureSettings = "tnum"
            ),
            color = colors.text,
            maxLines = 1
        )
        if (!sub.isNullOrBlank()) {
            Text(
                text = sub,
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = colors.accent,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun FlourWeightBarChartCard(
    stats: BakeStatsResponse,
    strings: AppStrings
) {
    val colors = SourdoughTheme.colors
    val series = remember(stats.recentSeries) {
        stats.recentSeries.take(12).reversed()
    }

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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.extras.statsChartFlourTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.text
                    )
                    Text(
                        text = strings.extras.statsChartFlourSub,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted
                    )
                }
                if (series.isNotEmpty()) {
                    Text(
                        text = "${strings.extras.statsAvgLabel} ${stats.avgFlourGrams.roundToInt()}g",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = colors.accent
                    )
                }
            }

            val barColor = colors.accent
            val avgLineColor = colors.accentLight
            val gridColor = colors.border.copy(alpha = 0.55f)
            val avgFlour = stats.avgFlourGrams.toFloat()

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp)
            ) {
                val chartTop = 8.dp.toPx()
                val chartBottom = size.height - 6.dp.toPx()
                val chartHeight = (chartBottom - chartTop).coerceAtLeast(1f)

                // Horizontal gridlines
                listOf(0f, 0.25f, 0.5f, 0.75f, 1f).forEach { frac ->
                    val y = chartBottom - chartHeight * frac
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = if (frac == 0f) 1.25.dp.toPx() else 0.75.dp.toPx()
                    )
                }

                if (series.isEmpty()) return@Canvas

                val maxFlour = series.maxOf { it.flourGrams }.coerceAtLeast(1).toFloat()
                val slotWidth = size.width / series.size.coerceAtLeast(1)
                val barWidth = (slotWidth * 0.56f)
                    .coerceAtMost(48.dp.toPx())
                    .coerceAtLeast(6.dp.toPx())

                // Average dashed reference line
                if (avgFlour > 0f) {
                    val avgRatio = (avgFlour / maxFlour).coerceIn(0f, 1f)
                    val avgY = chartBottom - chartHeight * avgRatio
                    drawLine(
                        color = avgLineColor,
                        start = Offset(0f, avgY),
                        end = Offset(size.width, avgY),
                        strokeWidth = 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                    )
                }

                series.forEachIndexed { idx, item ->
                    val valueRatio = (item.flourGrams.coerceAtLeast(0) / maxFlour).coerceIn(0f, 1f)
                    val barHeight = (chartHeight * valueRatio).coerceAtLeast(if (item.flourGrams > 0) 4.dp.toPx() else 0f)
                    val x = idx * slotWidth + (slotWidth - barWidth) / 2f
                    val y = chartBottom - barHeight
                    if (barHeight > 0f) {
                        drawRoundRect(
                            color = barColor,
                            topLeft = Offset(x, y),
                            size = Size(barWidth, barHeight),
                            cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                        )
                    }
                }
            }

            if (series.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = series.first().cookedDate.take(10),
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = colors.textMuted
                    )
                    if (series.size > 1) {
                        Text(
                            text = series.last().cookedDate.take(10),
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = colors.textMuted
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FlourMixBreakdownCard(
    stats: BakeStatsResponse,
    strings: AppStrings
) {
    val colors = SourdoughTheme.colors
    val totals = stats.flourMixTotals
    val segments = remember(totals, strings, colors) {
        buildList {
            add(MixSegment(strings.extras.flourWhiteLabel, totals.whiteWheatGrams.coerceAtLeast(0.0), colors.accent))
            add(MixSegment(strings.extras.flourWholemealLabel, totals.wholemealGrams.coerceAtLeast(0.0), colors.accentLight))
            add(MixSegment(strings.extras.flourRyeLabel, totals.ryeGrams.coerceAtLeast(0.0), colors.info))
            if (totals.speltGrams > 0.0) {
                add(MixSegment(strings.extras.flourSpeltLabel, totals.speltGrams, colors.success))
            }
            if (totals.seedGrams > 0.0) {
                add(MixSegment(strings.extras.seedsLabel, totals.seedGrams, colors.alert))
            }
        }
    }
    val totalMixGrams = segments.sumOf { it.grams }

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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column {
                Text(
                    text = strings.extras.statsChartMixTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.text
                )
                Text(
                    text = strings.extras.statsChartMixSub,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted
                )
            }

            val emptyTrackColor = colors.surfaceWarm
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(16.dp)
                    .clip(CircleShape)
            ) {
                if (totalMixGrams <= 0.0) {
                    drawRect(color = emptyTrackColor, size = size)
                    return@Canvas
                }
                var cursorX = 0f
                val activeSegments = segments.filter { it.grams > 0.0 }
                activeSegments.forEachIndexed { idx, seg ->
                    val segWidth = if (idx == activeSegments.lastIndex) {
                        (size.width - cursorX).coerceAtLeast(0f)
                    } else {
                        ((seg.grams / totalMixGrams) * size.width).toFloat()
                    }
                    if (segWidth > 0f) {
                        drawRect(
                            color = seg.color,
                            topLeft = Offset(cursorX, 0f),
                            size = Size(segWidth, size.height)
                        )
                        cursorX += segWidth
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                segments.forEach { seg ->
                    val pct = if (totalMixGrams > 0.0) {
                        ((seg.grams / totalMixGrams) * 100.0).roundToInt()
                    } else {
                        0
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(seg.color)
                        )
                        Text(
                            text = seg.label,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = colors.text,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${seg.grams.roundToInt()}g • ${pct}%",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = colors.textMuted
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentBakesCard(
    stats: BakeStatsResponse,
    lang: AppLanguage,
    strings: AppStrings,
    onViewPhoto: (RecentBakeStat) -> Unit
) {
    val colors = SourdoughTheme.colors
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
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = strings.extras.statsRecentBakesTitle,
                style = MaterialTheme.typography.titleMedium,
                color = colors.text
            )

            stats.recentSeries.forEachIndexed { idx, bake ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = bake.breadCooked,
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val presetName = statsPresetLabel(bake.presetId, strings)
                        val dateText = bake.cookedDate.take(10)
                        Text(
                            text = "$presetName • ${bake.flourGrams}g • ${formatOneDecimal(bake.hydrationPct)}% • $dateText",
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = colors.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (bake.hasPhoto) {
                        IconButton(
                            onClick = { onViewPhoto(bake) },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PhotoCamera,
                                contentDescription = strings.extras.statsViewPhotoDesc,
                                tint = colors.accent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
                if (idx < stats.recentSeries.lastIndex) {
                    HorizontalDivider(color = colors.border.copy(alpha = 0.4f))
                }
            }
        }
    }
}

@Composable
private fun RemotePhotoViewerDialog(
    bake: RecentBakeStat,
    strings: AppStrings,
    onFetchPhotoBytes: suspend (String) -> BakeSyncResult<ByteArray>,
    onDismiss: () -> Unit
) {
    val colors = SourdoughTheme.colors
    var loading by remember(bake.bakeUuid) { mutableStateOf(true) }
    var bitmap by remember(bake.bakeUuid) { mutableStateOf<Bitmap?>(null) }
    var errorMessage by remember(bake.bakeUuid) { mutableStateOf<String?>(null) }

    LaunchedEffect(bake.bakeUuid, bake.primaryPhotoUrl) {
        loading = true
        bitmap = null
        errorMessage = null
        val path = bake.primaryPhotoUrl?.takeIf { it.isNotBlank() }
            ?: "/api/v1/bakes/${bake.bakeUuid}/photo"
        when (val res = onFetchPhotoBytes(path)) {
            is BakeSyncResult.Success -> {
                val decoded = withContext(Dispatchers.IO) {
                    runCatching {
                        BitmapFactory.decodeByteArray(res.data, 0, res.data.size)
                    }.getOrNull()
                }
                if (decoded != null) {
                    bitmap = decoded
                } else {
                    errorMessage = strings.extras.photoDecodeError
                }
            }
            is BakeSyncResult.Failure -> {
                errorMessage = res.message.ifBlank { strings.extras.photoLoadError }
            }
        }
        loading = false
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = colors.surface,
            border = BorderStroke(1.25.dp, colors.border),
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
                        text = bake.breadCooked,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onDismiss,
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

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surfaceWarm),
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = bitmap
                    when {
                        loading -> {
                            CircularProgressIndicator(
                                color = colors.accent,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        bmp != null -> {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = bake.breadCooked,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        else -> {
                            Text(
                                text = errorMessage ?: strings.extras.photoLoadError,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.alert,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun statsPresetLabel(presetId: String, strings: AppStrings): String = when (presetId) {
    FlourMixPreset.CLASSIC_COUNTRY.id -> strings.extras.presetClassic
    FlourMixPreset.TARTINE_COUNTRY.id -> strings.extras.presetTartine
    FlourMixPreset.WHOLEMEAL_HEARTH.id -> strings.extras.presetWholemeal
    FlourMixPreset.RYE_WHEAT.id -> strings.extras.presetRye
    FlourMixPreset.SEEDED_MULTIGRAIN.id -> strings.extras.presetSeeded
    else -> strings.extras.presetCustom
}

private fun formatFlourWeight(grams: Int): String {
    return if (grams >= 1000) {
        String.format(Locale.US, "%.1f kg", grams / 1000.0)
    } else {
        "${grams}g"
    }
}

private fun formatOneDecimal(value: Double): String {
    val safe = if (value.isFinite()) value else 0.0
    val rounded = (safe * 10.0).roundToInt() / 10.0
    return if (rounded % 1.0 == 0.0) {
        rounded.toInt().toString()
    } else {
        String.format(Locale.US, "%.1f", rounded)
    }
}

private fun formatPrepMinutes(minutes: Double): String {
    val safeMin = if (minutes.isFinite()) minutes.roundToInt().coerceAtLeast(0) else 0
    val h = safeMin / 60
    val m = safeMin % 60
    return if (h > 0) "${h}h ${m}m" else "${m}m"
}
