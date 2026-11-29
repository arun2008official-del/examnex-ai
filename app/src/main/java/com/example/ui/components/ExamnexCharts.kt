package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.TopicFrequencyTrend
import com.example.ui.theme.ExamnexTheme

@Composable
fun WeeklyActivityBarChart(
    data: List<Pair<String, Int>>,
    modifier: Modifier = Modifier,
) {
    val colors = ExamnexTheme.colors
    val maxValue = (data.maxOfOrNull { it.second } ?: 100).coerceAtLeast(1)

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            data.forEachIndexed { idx, (day, mins) ->
                val ratio = (mins.toFloat() / maxValue.toFloat()).coerceIn(0.12f, 1f)
                val isPeak = mins == maxValue
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    Text(
                        text = "${mins}m",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isPeak) colors.deepOlive else colors.secondaryText,
                        fontWeight = if (isPeak) FontWeight.Bold else FontWeight.Normal,
                    )
                    Spacer(Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.68f)
                            .height((92 * ratio).dp)
                            .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 4.dp, bottomEnd = 4.dp))
                            .background(if (isPeak) colors.deepOlive else if (idx % 2 == 0) colors.sageAccent else colors.softSage),
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = day,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.secondaryText,
                    )
                }
            }
        }
    }
}

@Composable
fun ScoreTrendLineChart(
    points: List<Pair<String, Float>>,
    modifier: Modifier = Modifier,
) {
    val colors = ExamnexTheme.colors
    if (points.isEmpty()) return

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(130.dp),
        ) {
            val w = size.width
            val h = size.height
            val padX = 18.dp.toPx()
            val padY = 18.dp.toPx()
            val usableW = (w - padX * 2).coerceAtLeast(1f)
            val usableH = (h - padY * 2).coerceAtLeast(1f)

            val minVal = 45f
            val maxVal = 100f

            // Subtle horizontal reference grid lines
            for (step in 0..2) {
                val y = padY + (usableH / 2f) * step
                drawLine(
                    color = colors.border,
                    start = Offset(padX, y),
                    end = Offset(w - padX, y),
                    strokeWidth = 1.dp.toPx(),
                )
            }

            val coords = points.mapIndexed { idx, (_, value) ->
                val x = if (points.size == 1) w / 2f else padX + (usableW / (points.size - 1)) * idx
                val norm = ((value - minVal) / (maxVal - minVal)).coerceIn(0f, 1f)
                val y = padY + usableH * (1f - norm)
                Offset(x, y)
            }

            val fillPath = Path().apply {
                moveTo(coords.first().x, h - padY)
                coords.forEach { lineTo(it.x, it.y) }
                lineTo(coords.last().x, h - padY)
                close()
            }
            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(colors.softSage.copy(alpha = 0.7f), colors.softSage.copy(alpha = 0.05f)),
                ),
            )

            val linePath = Path().apply {
                coords.forEachIndexed { idx, offset ->
                    if (idx == 0) moveTo(offset.x, offset.y) else lineTo(offset.x, offset.y)
                }
            }
            drawPath(
                path = linePath,
                color = colors.deepOlive,
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
            )

            coords.forEachIndexed { idx, pt ->
                drawCircle(
                    color = colors.surfaceCard,
                    radius = 6.dp.toPx(),
                    center = pt,
                )
                drawCircle(
                    color = if (idx == coords.lastIndex) colors.deepOlive else colors.sageAccent,
                    radius = 4.dp.toPx(),
                    center = pt,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            points.forEach { (label, score) ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "${score.toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.primaryText,
                    )
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.secondaryText,
                    )
                }
            }
        }
    }
}

@Composable
fun TopicFrequencyList(
    trends: List<TopicFrequencyTrend>,
    modifier: Modifier = Modifier,
) {
    val colors = ExamnexTheme.colors
    val maxAppearances = (trends.maxOfOrNull { it.appearances } ?: 1).coerceAtLeast(1)
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        trends.forEach { trend ->
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = trend.topic,
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.primaryText,
                        )
                        Text(
                            text = trend.subject,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.secondaryText,
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "${trend.appearances} PYQs",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.primaryText,
                        )
                        ExamnexBadge(
                            text = trend.trendDelta,
                            containerColor = colors.successSoft,
                            contentColor = colors.success,
                        )
                    }
                }
                ExamnexProgressBar(
                    progress = trend.appearances.toFloat() / maxAppearances.toFloat(),
                    indicatorColor = colors.sageAccent,
                    height = 7.dp,
                )
            }
        }
    }
}
