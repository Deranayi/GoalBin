package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.DailyPoint
import com.example.domain.MarketStats
import com.example.domain.RiskLevel
import com.example.domain.RiskStats
import com.example.ui.theme.AmberRisk
import com.example.ui.theme.CrimsonLoss
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricGreen

@Composable
fun AccuracyTrendChart(
    points: List<DailyPoint>,
    modifier: Modifier = Modifier,
) {
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    if (points.isEmpty()) {
        EmptyChartHint("Settle predictions to plot accuracy trend", modifier)
        return
    }
    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
                .padding(horizontal = 4.dp, vertical = 8.dp),
        ) {
            val w = size.width
            val h = size.height
            listOf(0f, 0.25f, 0.5f, 0.75f, 1f).forEach { frac ->
                val y = h * frac
                drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1f)
            }
            if (points.size == 1) {
                val y = h * (1f - (points.first().accuracyPct.toFloat() / 100f).coerceIn(0f, 1f))
                drawCircle(ElectricGreen, radius = 8f, center = Offset(w / 2f, y))
            } else {
                val stepX = w / (points.size - 1).coerceAtLeast(1)
                val linePath = Path()
                val fillPath = Path()
                points.forEachIndexed { idx, pt ->
                    val x = idx * stepX
                    val y = h * (1f - (pt.accuracyPct.toFloat() / 100f).coerceIn(0f, 1f))
                    if (idx == 0) {
                        linePath.moveTo(x, y)
                        fillPath.moveTo(x, h)
                        fillPath.lineTo(x, y)
                    } else {
                        linePath.lineTo(x, y)
                        fillPath.lineTo(x, y)
                    }
                    if (idx == points.lastIndex) {
                        fillPath.lineTo(x, h)
                        fillPath.close()
                    }
                }
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        listOf(ElectricGreen.copy(alpha = 0.28f), Color.Transparent)
                    ),
                )
                drawPath(
                    path = linePath,
                    color = ElectricGreen,
                    style = Stroke(width = 4f, cap = StrokeCap.Round),
                )
                points.forEachIndexed { idx, pt ->
                    val x = idx * stepX
                    val y = h * (1f - (pt.accuracyPct.toFloat() / 100f).coerceIn(0f, 1f))
                    drawCircle(CyberCyan, radius = 6f, center = Offset(x, y))
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            points.forEach { pt ->
                Text(
                    text = pt.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun MarketAccuracyBarChart(
    items: List<MarketStats>,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) {
        EmptyChartHint("No market performance data recorded yet", modifier)
        return
    }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items.take(6).forEach { m ->
            val pct = (m.accuracyPct / 100.0).toFloat().coerceIn(0f, 1f)
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = m.market,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "${m.won}/${m.won + m.lost} (${m.accuracyPct.toInt()}%)",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricGreen,
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(pct.coerceAtLeast(0.03f))
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(
                                Brush.horizontalGradient(listOf(ElectricGreen, CyberCyan))
                            ),
                    )
                }
            }
        }
    }
}

@Composable
fun RiskDonutChart(
    risks: List<RiskStats>,
    modifier: Modifier = Modifier,
) {
    val total = risks.sumOf { it.total }.coerceAtLeast(0)
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(110.dp)) {
            val track = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
            Canvas(modifier = Modifier.size(110.dp)) {
                val stroke = Stroke(width = 16f, cap = StrokeCap.Butt)
                if (total == 0) {
                    drawArc(track, 0f, 360f, false, style = stroke)
                } else {
                    var start = -90f
                    risks.forEach { r ->
                        val sweep = (r.total.toFloat() / total) * 360f
                        if (sweep > 0f) {
                            val col = when (r.risk) {
                                RiskLevel.LOW -> ElectricGreen
                                RiskLevel.MEDIUM -> AmberRisk
                                RiskLevel.HIGH -> CrimsonLoss
                            }
                            drawArc(col, start, sweep - 2f, false, style = stroke)
                            start += sweep
                        }
                    }
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = total.toString(),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "TOTAL",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
            risks.forEach { r ->
                val col = when (r.risk) {
                    RiskLevel.LOW -> ElectricGreen
                    RiskLevel.MEDIUM -> AmberRisk
                    RiskLevel.HIGH -> CrimsonLoss
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(col),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${r.risk.label} (${r.total})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Text(
                        text = "${r.accuracyPct.toInt()}%",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = col,
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyChartHint(message: String, modifier: Modifier = Modifier) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth()
            .height(92.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface),
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
