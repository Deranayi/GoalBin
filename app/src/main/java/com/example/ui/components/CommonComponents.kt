package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.domain.MatchItem
import com.example.domain.MatchStatus
import com.example.domain.OutcomeStatus
import com.example.domain.RiskLevel
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberRisk
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonLoss
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricGreen
import com.example.ui.theme.ElectricGreenContainer

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    borderColor: Color = MaterialTheme.colorScheme.outline,
    content: @Composable ColumnScope.() -> Unit,
) {
    val cardModifier = if (onClick != null) {
        modifier.clickable(onClick = onClick)
    } else {
        modifier
    }
    Surface(
        modifier = cardModifier,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, borderColor.copy(alpha = 0.7f)),
        tonalElevation = 2.dp,
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            content = content,
        )
    }
}

@Composable
fun MetricPill(
    label: String,
    color: Color,
    containerColor: Color = color.copy(alpha = 0.14f),
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = containerColor,
        border = BorderStroke(0.5.dp, color.copy(alpha = 0.4f)),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = color,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@Composable
fun RiskBadge(riskLevel: RiskLevel, modifier: Modifier = Modifier) {
    val (color, bg) = when (riskLevel) {
        RiskLevel.LOW -> ElectricGreen to ElectricGreenContainer
        RiskLevel.MEDIUM -> AmberRisk to AmberContainer
        RiskLevel.HIGH -> CrimsonLoss to CrimsonContainer
    }
    MetricPill(label = "${riskLevel.label.uppercase()} RISK", color = color, containerColor = bg, modifier = modifier)
}

@Composable
fun OutcomeBadge(outcome: OutcomeStatus, modifier: Modifier = Modifier) {
    val (color, bg) = when (outcome) {
        OutcomeStatus.WON -> ElectricGreen to ElectricGreenContainer
        OutcomeStatus.LOST -> CrimsonLoss to CrimsonContainer
        OutcomeStatus.VOID -> MaterialTheme.colorScheme.onSurfaceVariant to MaterialTheme.colorScheme.surface
        OutcomeStatus.PENDING -> CyberCyan to CyberCyan.copy(alpha = 0.14f)
    }
    MetricPill(label = outcome.label.uppercase(), color = color, containerColor = bg, modifier = modifier)
}

@Composable
fun ProbabilityRing(
    probabilityPct: Double,
    size: Dp = 54.dp,
    strokeWidth: Dp = 5.dp,
    accentColor: Color = ElectricGreen,
    label: String? = null,
) {
    val pct = probabilityPct.coerceIn(0.0, 100.0).toFloat()
    val trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(size)) {
        Canvas(modifier = Modifier.size(size)) {
            val stroke = Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Round)
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                style = stroke,
            )
            drawArc(
                color = accentColor,
                startAngle = -90f,
                sweepAngle = (pct / 100f) * 360f,
                useCenter = false,
                style = stroke,
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "${pct.toInt()}%",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (label != null) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun FormPillRow(formString: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (formString.isBlank()) {
            Text(
                text = "N/A",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            formString.take(5).forEach { ch ->
                val color = when (ch.uppercaseChar()) {
                    'W' -> ElectricGreen
                    'D' -> AmberRisk
                    'L' -> CrimsonLoss
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(20.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(color.copy(alpha = 0.2f)),
                ) {
                    Text(
                        text = ch.uppercaseChar().toString(),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = color,
                    )
                }
            }
        }
    }
}

@Composable
fun StatComparisonBar(
    label: String,
    homeValue: String,
    awayValue: String,
    homeFraction: Float,
    modifier: Modifier = Modifier,
) {
    val safeFraction = homeFraction.coerceIn(0.05f, 0.95f)
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = homeValue,
                style = MaterialTheme.typography.labelLarge,
                color = ElectricGreen,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = awayValue,
                style = MaterialTheme.typography.labelLarge,
                color = CyberCyan,
            )
        }
        Spacer(modifier = Modifier.height(5.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Box(
                modifier = Modifier
                    .weight(safeFraction)
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(ElectricGreen)
            )
            Box(
                modifier = Modifier
                    .weight(1f - safeFraction)
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(CyberCyan)
            )
        }
    }
}

@Composable
fun TeamBadge(
    badgeUrl: String?,
    teamName: String,
    size: Dp = 32.dp,
) {
    if (!badgeUrl.isNullOrBlank()) {
        AsyncImage(
            model = badgeUrl,
            contentDescription = "$teamName badge",
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(size),
        )
    } else {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface),
        ) {
            Text(
                text = teamName.take(2).uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun MatchCard(
    match: MatchItem,
    hasAiReport: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isLive = match.status == MatchStatus.LIVE
    val border = if (isLive) ElectricGreen else MaterialTheme.colorScheme.outline

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("match_card_${match.id}"),
        onClick = onClick,
        borderColor = border,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${match.leagueName}${match.round?.let { " • $it" }.orEmpty()}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (hasAiReport) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = "AI Analysis cached",
                        tint = CyberCyan,
                        modifier = Modifier.size(14.dp),
                    )
                }
                when (match.status) {
                    MatchStatus.LIVE -> LivePulsePill(match.statusDetail.ifBlank { "LIVE" })
                    MatchStatus.COMPLETED -> MetricPill("FT", MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.surface)
                    MatchStatus.POSTPONED -> MetricPill("PST", AmberRisk, AmberContainer)
                    MatchStatus.UPCOMING -> MetricPill(
                        label = match.timeUtc ?: match.dateIso.takeLast(5),
                        color = CyberCyan,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TeamBadge(match.homeBadgeUrl, match.homeTeam, size = 26.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = match.homeTeam,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TeamBadge(match.awayBadgeUrl, match.awayTeam, size = 26.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = match.awayTeam,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            if (match.homeScore != null && match.awayScore != null) {
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = match.homeScore.toString(),
                        style = MaterialTheme.typography.titleLarge.copy(
                            color = if (isLive) ElectricGreen else MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                    Text(
                        text = match.awayScore.toString(),
                        style = MaterialTheme.typography.titleLarge.copy(
                            color = if (isLive) ElectricGreen else MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                }
            } else {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = match.dateIso,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    MetricPill(
                        label = "ANALYZE",
                        color = ElectricGreen,
                        containerColor = ElectricGreenContainer,
                    )
                }
            }
        }
    }
}

@Composable
fun LivePulsePill(label: String) {
    val transition = rememberInfiniteTransition(label = "live_pulse")
    val alpha by transition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "pulse_alpha",
    )
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = CrimsonContainer,
        border = BorderStroke(0.5.dp, CrimsonLoss.copy(alpha = 0.6f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(CrimsonLoss.copy(alpha = alpha)),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = CrimsonLoss,
            )
        }
    }
}

@Composable
fun ShimmerMatchSkeleton(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val alpha by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.55f,
        animationSpec = infiniteRepeatable(tween(800), RepeatMode.Reverse),
        label = "shimmer_alpha",
    )
    Surface(
        modifier = modifier.fillMaxWidth().height(98.dp),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = alpha),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
    ) {}
}

@Composable
fun UnavailableNoticeCard(
    title: String,
    items: List<String>,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Info,
                    contentDescription = null,
                    tint = AmberRisk,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = AmberRisk,
                )
            }
            items.forEach { item ->
                Text(
                    text = "• $item",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun EmptyStateView(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 36.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        listOf(ElectricGreen.copy(alpha = 0.16f), CyberCyan.copy(alpha = 0.16f))
                    )
                ),
        ) {
            Icon(
                imageVector = Icons.Filled.SportsSoccer,
                contentDescription = null,
                tint = ElectricGreen,
                modifier = Modifier.size(30.dp),
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
