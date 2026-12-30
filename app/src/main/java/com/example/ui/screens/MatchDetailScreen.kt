package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.domain.AiMatchReport
import com.example.domain.MarketPrediction
import com.example.domain.MatchDetailedAnalysis
import com.example.domain.MatchItem
import com.example.domain.MatchStatus
import com.example.domain.ValueBetResult
import com.example.ui.components.EmptyStateView
import com.example.ui.components.FormPillRow
import com.example.ui.components.GlassCard
import com.example.ui.components.LivePulsePill
import com.example.ui.components.MetricPill
import com.example.ui.components.ProbabilityRing
import com.example.ui.components.RiskBadge
import com.example.ui.components.StatComparisonBar
import com.example.ui.components.TeamBadge
import com.example.ui.components.UnavailableNoticeCard
import com.example.ui.theme.AmberRisk
import com.example.ui.theme.CrimsonLoss
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricGreen
import com.example.ui.theme.ElectricGreenContainer
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.viewmodel.MatchDetailState

@Composable
fun MatchDetailScreen(
    match: MatchItem,
    detailState: MatchDetailState,
    onBack: () -> Unit,
    onRunAi: (Boolean) -> Unit,
    onSavePrediction: (MatchItem, MarketPrediction, Double?) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onBack() }

    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Overview", "Last 10 & H2H", "AI 15 Markets", "Live & EV")

    Column(modifier = modifier.fillMaxSize()) {
        // Top Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("match_detail_back"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = match.leagueName,
                    style = MaterialTheme.typography.titleSmall,
                    color = ElectricGreen,
                )
                Text(
                    text = "${match.dateIso}${match.timeUtc?.let { " • $it UTC" }.orEmpty()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (match.status == MatchStatus.LIVE) {
                LivePulsePill(match.statusDetail.ifBlank { "LIVE" })
                Spacer(modifier = Modifier.width(8.dp))
            }
        }

        // Match Scoreboard Hero
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            borderColor = if (match.status == MatchStatus.LIVE) ElectricGreen else MaterialTheme.colorScheme.outline,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.weight(1f),
                ) {
                    TeamBadge(match.homeBadgeUrl, match.homeTeam, size = 44.dp)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = match.homeTeam,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 12.dp)) {
                    if (match.homeScore != null && match.awayScore != null) {
                        Text(
                            text = "${match.homeScore} : ${match.awayScore}",
                            style = MaterialTheme.typography.headlineLarge,
                            color = if (match.status == MatchStatus.LIVE) ElectricGreen else MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = match.statusDetail.ifBlank { "FT" },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Text(
                            text = "VS",
                            style = MaterialTheme.typography.headlineMedium,
                            color = CyberCyan,
                        )
                        Text(
                            text = match.timeUtc ?: "TBD",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.weight(1f),
                ) {
                    TeamBadge(match.awayBadgeUrl, match.awayTeam, size = 44.dp)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = match.awayTeam,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                    )
                }
            }
            if (!match.venue.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = match.venue,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        ScrollableTabRow(
            selectedTabIndex = selectedTab,
            edgePadding = 16.dp,
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = ElectricGreen,
        ) {
            tabs.forEachIndexed { index, title ->
                Tab(
                    selected = selectedTab == index,
                    onClick = { selectedTab = index },
                    text = {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    },
                    modifier = Modifier.testTag("match_tab_$index"),
                )
            }
        }

        when (detailState) {
            is MatchDetailState.Idle, is MatchDetailState.LoadingStats -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = ElectricGreen)
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Loading last-10 match data & standings...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            is MatchDetailState.Error -> {
                EmptyStateView(title = "Could Not Load Stats", subtitle = detailState.message)
            }
            is MatchDetailState.Ready -> {
                when (selectedTab) {
                    0 -> OverviewTab(detailState, onRunAi)
                    1 -> LastTenAndH2HTab(detailState.analysis)
                    2 -> AiMarketsTab(match, detailState, onRunAi, onSavePrediction)
                    3 -> LiveAndValueTab(detailState.analysis, detailState.aiReport)
                }
            }
        }
    }
}

@Composable
private fun OverviewTab(
    state: MatchDetailState.Ready,
    onRunAi: (Boolean) -> Unit,
) {
    val a = state.analysis
    val ai = state.aiReport
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // AI Trigger Card
        item {
            GlassCard(borderColor = if (ai != null) CyberCyan else ElectricGreen) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = CyberCyan, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Gemini AI Match Intelligence",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = ai?.let { "Model: ${it.modelUsed} • ${it.markets.size} markets" }
                                    ?: "Uses ONLY retrieved free-API data",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (ai != null) {
                        IconButton(onClick = { onRunAi(true) }, enabled = !state.isGeneratingAi) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Regenerate AI analysis", tint = CyberCyan)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                if (state.aiError != null) {
                    Text(
                        text = state.aiError,
                        style = MaterialTheme.typography.bodySmall,
                        color = CrimsonLoss,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
                Button(
                    onClick = { onRunAi(ai != null) },
                    enabled = !state.isGeneratingAi,
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricGreen, contentColor = ObsidianCanvas),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("run_gemini_analysis_button"),
                ) {
                    if (state.isGeneratingAi) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = ObsidianCanvas, strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Analyzing Match Data...")
                    } else {
                        Text(
                            text = if (ai == null) "Generate 15-Market AI Analysis" else "Refresh AI Analysis",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        )
                    }
                }
            }
        }

        // Key Comparison Bars
        item {
            GlassCard {
                Text(
                    text = "Last 10 Matches Snapshot",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(10.dp))
                val h = a.homeStats
                val aw = a.awayStats
                StatComparisonBar(
                    label = "Win %",
                    homeValue = "${h.winPct.toInt()}%",
                    awayValue = "${aw.winPct.toInt()}%",
                    homeFraction = frac(h.winPct, aw.winPct),
                )
                Spacer(modifier = Modifier.height(10.dp))
                StatComparisonBar(
                    label = "Avg Goals Scored",
                    homeValue = "%.2f".format(h.avgGoalsScored),
                    awayValue = "%.2f".format(aw.avgGoalsScored),
                    homeFraction = frac(h.avgGoalsScored, aw.avgGoalsScored),
                )
                Spacer(modifier = Modifier.height(10.dp))
                StatComparisonBar(
                    label = "Avg Conceded",
                    homeValue = "%.2f".format(h.avgGoalsConceded),
                    awayValue = "%.2f".format(aw.avgGoalsConceded),
                    homeFraction = frac(h.avgGoalsConceded, aw.avgGoalsConceded),
                )
                Spacer(modifier = Modifier.height(10.dp))
                StatComparisonBar(
                    label = "Clean Sheets",
                    homeValue = "${h.cleanSheets}/${h.matchesAnalyzed}",
                    awayValue = "${aw.cleanSheets}/${aw.matchesAnalyzed}",
                    homeFraction = frac(h.cleanSheets.toDouble(), aw.cleanSheets.toDouble()),
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text("Home Form", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(4.dp))
                        FormPillRow(h.formString)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Away Form", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(4.dp))
                        FormPillRow(aw.formString)
                    }
                }
            }
        }

        // AI Tactical Breakdown when generated
        if (ai != null) {
            item {
                GlassCard {
                    Text("Match Overview", style = MaterialTheme.typography.titleMedium, color = ElectricGreen)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(ai.matchOverview, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Tactical Analysis", style = MaterialTheme.typography.titleMedium, color = CyberCyan)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(ai.tacticalAnalysis, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Expected Match Scenario", style = MaterialTheme.typography.titleSmall, color = AmberRisk)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(ai.expectedMatchScenario, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Risk Assessment", style = MaterialTheme.typography.titleSmall, color = CrimsonLoss)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(ai.riskAssessment, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        // Transparent Data Provenance & Missing Metrics
        item {
            UnavailableNoticeCard(
                title = "Unavailable on Free API Feed (${a.dataSources.joinToString(", ")})",
                items = a.unavailableMetrics,
            )
        }
    }
}

@Composable
private fun LastTenAndH2HTab(a: MatchDetailedAnalysis) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { TeamFormCard(a.homeStats, ElectricGreen) }
        item { TeamFormCard(a.awayStats, CyberCyan) }

        item {
            GlassCard {
                Text("Head-to-Head History", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Spacer(modifier = Modifier.height(8.dp))
                if (a.headToHead.isEmpty()) {
                    Text(
                        text = "No recent head-to-head fixtures found in retrieved last-10 histories.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    a.headToHead.forEach { r ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(r.date, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = "${if (r.isHome) "H" else "A"}  ${r.goalsFor} - ${r.goalsAgainst}",
                                style = MaterialTheme.typography.labelLarge,
                                color = when (r.resultChar) {
                                    "W" -> ElectricGreen
                                    "D" -> AmberRisk
                                    else -> CrimsonLoss
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TeamFormCard(stats: com.example.domain.TeamLastTenStats, accent: androidx.compose.ui.graphics.Color) {
    GlassCard(borderColor = accent) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(stats.teamName, style = MaterialTheme.typography.titleMedium, color = accent)
                Text(
                    text = "${stats.matchesAnalyzed} matches analyzed" +
                        (stats.leaguePosition?.let { " • Pos #$it (${stats.leaguePoints ?: 0} pts)" }.orEmpty()),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            FormPillRow(stats.formString)
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            MiniStat("W / D / L", "${stats.wins}/${stats.draws}/${stats.losses}")
            MiniStat("Scored / Conc", "${stats.goalsScored}/${stats.goalsConceded}")
            MiniStat("Clean Sheets", stats.cleanSheets.toString())
            MiniStat("Failed Score", stats.failedToScore.toString())
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            MiniStat("BTTS", "${stats.bttsCount}/${stats.matchesAnalyzed}")
            MiniStat("Over 2.5", "${stats.over25Count}/${stats.matchesAnalyzed}")
            MiniStat("Home Avg GF", "%.2f".format(stats.homeGoalsFor))
            MiniStat("Away Avg GF", "%.2f".format(stats.awayGoalsFor))
        }
        if (stats.recentMatches.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            stats.recentMatches.take(5).forEach { r ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "${if (r.isHome) "vs" else "@"} ${r.opponent}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "${r.goalsFor}-${r.goalsAgainst} (${r.resultChar})",
                        style = MaterialTheme.typography.labelSmall,
                        color = when (r.resultChar) {
                            "W" -> ElectricGreen
                            "D" -> AmberRisk
                            else -> CrimsonLoss
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun AiMarketsTab(
    match: MatchItem,
    state: MatchDetailState.Ready,
    onRunAi: (Boolean) -> Unit,
    onSavePrediction: (MatchItem, MarketPrediction, Double?) -> Unit,
) {
    val report = state.aiReport
    if (report == null) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            EmptyStateView(
                title = "No AI Report Generated Yet",
                subtitle = "Run Gemini AI analysis to compute all 15 betting markets with probabilities, confidence, and fair odds.",
            )
            Button(
                onClick = { onRunAi(false) },
                enabled = !state.isGeneratingAi,
                colors = ButtonDefaults.buttonColors(containerColor = ElectricGreen, contentColor = ObsidianCanvas),
                shape = RoundedCornerShape(14.dp),
            ) {
                if (state.isGeneratingAi) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = ObsidianCanvas, strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Generating 15 Markets...")
                } else {
                    Text("Analyze with Gemini AI")
                }
            }
            if (state.aiError != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(state.aiError, style = MaterialTheme.typography.bodySmall, color = CrimsonLoss, textAlign = TextAlign.Center)
            }
        }
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            UnavailableNoticeCard(
                title = "AI Data Limitations",
                items = listOf(
                    report.dataLimitationsNote.ifBlank { "Free feeds omit xG, corners, cards, injuries & live odds." },
                    "No prediction is guaranteed. Review fair odds before placing any wager.",
                ),
            )
        }
        items(report.markets) { market ->
            GlassCard(
                borderColor = if (market.insufficientData) MaterialTheme.colorScheme.outline else ElectricGreen.copy(alpha = 0.5f),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ProbabilityRing(
                        probabilityPct = market.probabilityPct,
                        size = 50.dp,
                        accentColor = if (market.insufficientData) AmberRisk else ElectricGreen,
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = market.market,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = market.pick,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            RiskBadge(market.riskLevel)
                            MetricPill("FAIR ${"%.2f".format(market.fairOdds)}", CyberCyan)
                            if (market.insufficientData) {
                                MetricPill("LOW DATA", AmberRisk)
                            }
                        }
                    }
                    IconButton(
                        onClick = { onSavePrediction(match, market, null) },
                        modifier = Modifier.testTag("save_pred_${market.market.take(8)}"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.BookmarkAdd,
                            contentDescription = "Log prediction",
                            tint = ElectricGreen,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = market.justification,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Confidence: ${market.confidenceScore.toInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = CyberCyan,
                )
            }
        }
    }
}

@Composable
private fun LiveAndValueTab(
    analysis: MatchDetailedAnalysis,
    report: AiMatchReport?,
) {
    var oddsInput by remember { mutableStateOf("2.00") }
    var probInput by remember(report) {
        val defaultProb = report?.markets?.firstOrNull { !it.insufficientData }?.probabilityPct ?: 55.0
        mutableStateOf("%.1f".format(defaultProb))
    }

    val odds = oddsInput.toDoubleOrNull()
    val prob = probInput.toDoubleOrNull()
    val valueResult = if (odds != null && odds >= 1.01 && prob != null && prob in 1.0..99.0) {
        ValueBetResult.calculate(prob, odds)
    } else null

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Smart Value & EV Detector
        item {
            GlassCard(borderColor = CyberCyan) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Calculate, contentDescription = null, tint = CyberCyan, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Smart Value & EV Detector", style = MaterialTheme.typography.titleMedium, color = CyberCyan)
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Formula: EV = (Probability × Decimal Odds) − 1. Enter bookmaker odds manually when free feeds lack live prices.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = probInput,
                        onValueChange = { probInput = it },
                        label = { Text("AI Prob %") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("ev_prob_input"),
                    )
                    OutlinedTextField(
                        value = oddsInput,
                        onValueChange = { oddsInput = it },
                        label = { Text("Book Odds") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("ev_odds_input"),
                    )
                }
                if (valueResult != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    val evColor = if (valueResult.isPositiveValue) ElectricGreen else CrimsonLoss
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = evColor.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, evColor.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(valueResult.valueRating, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = evColor)
                                Text("EV ${"%+.2f".format(valueResult.expectedValue * 100)}%", style = MaterialTheme.typography.labelLarge, color = evColor)
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                MiniStat("Implied %", "%.1f%%".format(valueResult.impliedProbabilityPct))
                                MiniStat("Fair Odds", "%.2f".format(valueResult.fairOdds))
                                MiniStat("Edge", "%+.1f%%".format(valueResult.probabilityEdgePct))
                            }
                        }
                    }
                }
            }
        }

        // Live Event Statistics (Real API only)
        item {
            GlassCard {
                Text("Match Event Statistics", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Spacer(modifier = Modifier.height(8.dp))
                if (analysis.liveStats.isEmpty()) {
                    Text(
                        text = "No live match telemetry (possession, shots, corners, cards) returned by the free API for this fixture yet. We never display simulated live stats.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    analysis.liveStats.forEach { row ->
                        StatComparisonBar(
                            label = row.label,
                            homeValue = row.homeValue,
                            awayValue = row.awayValue,
                            homeFraction = row.homeFraction,
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                }
            }
        }
    }
}

private fun frac(h: Double, a: Double): Float {
    val total = h + a
    return if (total > 0) (h / total).toFloat().coerceIn(0.05f, 0.95f) else 0.5f
}
