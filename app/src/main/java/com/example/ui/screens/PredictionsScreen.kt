package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.domain.AiMatchReport
import com.example.domain.AutoSlipProposal
import com.example.domain.MatchItem
import com.example.domain.SlipCategory
import com.example.ui.components.EmptyStateView
import com.example.ui.components.GlassCard
import com.example.ui.components.MetricPill
import com.example.ui.components.ProbabilityRing
import com.example.ui.components.RiskBadge
import com.example.ui.theme.AmberRisk
import com.example.ui.theme.CrimsonLoss
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricGreen
import com.example.ui.theme.ObsidianCanvas

@Composable
fun PredictionsScreen(
    matches: List<MatchItem>,
    reports: Map<String, AiMatchReport>,
    autoSlips: List<AutoSlipProposal>,
    defaultStake: Double,
    currencySymbol: String,
    isBatchAnalyzing: Boolean = false,
    batchAnalysisStatus: String? = null,
    onBatchAnalyzeTop: () -> Unit = {},
    onMatchClick: (MatchItem) -> Unit,
    onSaveAutoSlip: (AutoSlipProposal, Double) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val emblemPainter = if (LocalInspectionMode.current) painterResource(R.drawable.img_ai_pitch_emblem) else null

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AsyncImage(
                model = R.drawable.img_ai_pitch_emblem,
                contentDescription = "AI intelligence emblem",
                placeholder = emblemPainter,
                error = emblemPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(40.dp).clip(CircleShape),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = "AI Predictions",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "${reports.size} matches analyzed by Gemini • Max 3 picks/slip",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = ElectricGreen,
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Auto Slips", style = MaterialTheme.typography.labelLarge) },
                modifier = Modifier.testTag("ai_tab_slips"),
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("All Projections", style = MaterialTheme.typography.labelLarge) },
                modifier = Modifier.testTag("ai_tab_projections"),
            )
        }

        if (selectedTab == 0) {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (matches.isNotEmpty()) {
                    item {
                        Button(
                            onClick = onBatchAnalyzeTop,
                            enabled = !isBatchAnalyzing,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (autoSlips.isEmpty()) ElectricGreen else CyberCyan,
                                contentColor = ObsidianCanvas,
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().testTag("batch_analyze_top_button"),
                        ) {
                            if (isBatchAnalyzing) {
                                androidx.compose.material3.CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = ObsidianCanvas,
                                    strokeWidth = 2.dp,
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = batchAnalysisStatus ?: "Running Gemini AI Analysis...",
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            } else {
                                Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (autoSlips.isEmpty()) "Analyze Top 3 Fixtures with Gemini AI" else "Analyze 3 More Fixtures",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                )
                            }
                        }
                    }
                }
                if (autoSlips.isEmpty()) {
                    item {
                        EmptyStateView(
                            title = "No Auto Slips Yet",
                            subtitle = if (matches.isEmpty()) {
                                "Refresh fixtures on the Home tab first, then tap Analyze Top 3 Fixtures to generate Safe, Medium & High Risk slips."
                            } else {
                                "Tap 'Analyze Top 3 Fixtures with Gemini AI' above or open any match below to generate Safe, Medium & High Risk slips (max 3 picks each)."
                            },
                        )
                    }
                    items(matches.take(5), key = { "prompt_${it.id}" }) { m ->
                        GlassCard(onClick = { onMatchClick(m) }) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${m.homeTeam} vs ${m.awayTeam}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                    Text("${m.leagueName} • ${m.dateIso}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                MetricPill("ANALYZE", ElectricGreen)
                            }
                        }
                    }
                } else {
                    items(autoSlips, key = { it.category.name }) { slip ->
                        AutoSlipCard(
                            slip = slip,
                            defaultStake = defaultStake,
                            currencySymbol = currencySymbol,
                            onSave = { onSaveAutoSlip(slip, defaultStake) },
                        )
                    }
                }
            }
        } else {
            val analyzedPairs = reports.entries.mapNotNull { (matchId, report) ->
                val match = matches.firstOrNull { it.id == matchId } ?: return@mapNotNull null
                match to report
            }
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (analyzedPairs.isEmpty()) {
                    item {
                        EmptyStateView(
                            title = "No Cached AI Reports",
                            subtitle = "Open any match and tap 'Generate 15-Market AI Analysis' to populate projections here.",
                        )
                    }
                } else {
                    items(analyzedPairs, key = { it.first.id }) { (match, report) ->
                        val topPick = report.markets.filter { !it.insufficientData }.maxByOrNull { it.probabilityPct }
                            ?: report.markets.firstOrNull()
                        GlassCard(
                            onClick = { onMatchClick(match) },
                            borderColor = CyberCyan.copy(alpha = 0.6f),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (topPick != null) {
                                    ProbabilityRing(topPick.probabilityPct, size = 48.dp, accentColor = ElectricGreen)
                                    Spacer(modifier = Modifier.width(12.dp))
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${match.homeTeam} vs ${match.awayTeam}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (topPick != null) {
                                        Text(
                                            text = "${topPick.market}: ${topPick.pick}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = ElectricGreen,
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            RiskBadge(topPick.riskLevel)
                                            MetricPill("FAIR ${"%.2f".format(topPick.fairOdds)}", CyberCyan)
                                        }
                                    }
                                }
                                Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = CyberCyan, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AutoSlipCard(
    slip: AutoSlipProposal,
    defaultStake: Double,
    currencySymbol: String,
    onSave: () -> Unit,
) {
    val (accent, icon) = when (slip.category) {
        SlipCategory.SAFE -> ElectricGreen to Icons.Filled.Shield
        SlipCategory.MEDIUM -> AmberRisk to Icons.Filled.TrendingUp
        SlipCategory.HIGH_RISK -> CrimsonLoss to Icons.Filled.Whatshot
        SlipCategory.MANUAL -> CyberCyan to Icons.Filled.AutoAwesome
    }

    GlassCard(borderColor = accent) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(slip.title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = accent)
                    Text("Est. Hit Prob: ${"%.1f".format(slip.estimatedProbabilityPct)}%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            MetricPill("ODDS ${"%.2f".format(slip.combinedOdds)}", accent)
        }

        Spacer(modifier = Modifier.height(10.dp))

        slip.selections.forEach { leg ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            text = "${leg.homeTeam} vs ${leg.awayTeam}",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "${"%.2f".format(leg.fairOdds)}",
                            style = MaterialTheme.typography.labelLarge,
                            color = accent,
                        )
                    }
                    Text(
                        text = "${leg.market} • ${leg.pick} (${leg.probabilityPct.toInt()}%)",
                        style = MaterialTheme.typography.bodySmall,
                        color = CyberCyan,
                    )
                    Text(
                        text = leg.reason,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(slip.riskNote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.height(10.dp))
        Button(
            onClick = onSave,
            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = ObsidianCanvas),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().testTag("save_auto_slip_${slip.category.name}"),
        ) {
            Icon(Icons.Filled.AddCircle, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Save Slip ($currencySymbol${"%.0f".format(defaultStake)} Stake)",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            )
        }
    }
}
