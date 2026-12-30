package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.firestore.SavedPredictionDoc
import com.example.domain.AiMatchReport
import com.example.domain.AnalyticsSummary
import com.example.domain.AutoSlipProposal
import com.example.domain.MatchItem
import com.example.domain.MatchStatus
import com.example.domain.OutcomeStatus
import com.example.domain.SlipCategory
import com.example.domain.SupportedLeagues
import com.example.ui.components.EmptyStateView
import com.example.ui.components.GlassCard
import com.example.ui.components.MatchCard
import com.example.ui.components.MetricPill
import com.example.ui.components.OutcomeBadge
import com.example.ui.components.ProbabilityRing
import com.example.ui.components.ShimmerMatchSkeleton
import com.example.ui.theme.AmberRisk
import com.example.ui.theme.CrimsonLoss
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricGreen
import com.example.ui.theme.ObsidianCanvas
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    matches: List<MatchItem>,
    reports: Map<String, AiMatchReport>,
    analytics: AnalyticsSummary,
    savedPredictions: List<SavedPredictionDoc>,
    autoSlips: List<AutoSlipProposal>,
    selectedLeagueId: String,
    selectedDateFilter: String,
    isRefreshing: Boolean,
    lastSyncLabel: String,
    networkError: String?,
    onSelectLeague: (String) -> Unit,
    onSelectDateFilter: (String) -> Unit,
    onRefresh: () -> Unit,
    onMatchClick: (MatchItem) -> Unit,
    onOpenSlipsTab: () -> Unit,
    onOpenPredictionsTab: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val todayIso = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    val liveMatches = matches.filter { it.status == MatchStatus.LIVE }
    val todayMatches = matches.filter { it.dateIso == todayIso && it.status != MatchStatus.LIVE }
    val upcomingMatches = matches.filter { it.status == MatchStatus.UPCOMING }.take(8)
    val completedMatches = matches.filter { it.status == MatchStatus.COMPLETED }.take(5)
    val recentSettled = savedPredictions.filter { it.outcome in setOf("WON", "LOST") }.take(4)

    val heroPainter = if (LocalInspectionMode.current) painterResource(R.drawable.img_hero_stadium) else null

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Hero Banner Header
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .clip(RoundedCornerShape(24.dp)),
            ) {
                AsyncImage(
                    model = R.drawable.img_hero_stadium,
                    contentDescription = "PitchIQ stadium dashboard banner",
                    placeholder = heroPainter,
                    error = heroPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    ObsidianCanvas.copy(alpha = 0.94f),
                                    ObsidianCanvas.copy(alpha = 0.72f),
                                    Color.Transparent,
                                )
                            )
                        ),
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(
                                text = "PITCHIQ",
                                style = MaterialTheme.typography.headlineLarge,
                                color = Color.White,
                            )
                            Text(
                                text = lastSyncLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricGreen,
                            )
                        }
                        Row {
                            IconButton(
                                onClick = onRefresh,
                                modifier = Modifier.testTag("home_refresh_button"),
                            ) {
                                if (isRefreshing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        color = ElectricGreen,
                                        strokeWidth = 2.dp,
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Filled.Refresh,
                                        contentDescription = "Refresh matches",
                                        tint = Color.White,
                                    )
                                }
                            }
                            IconButton(
                                onClick = onOpenSettings,
                                modifier = Modifier.testTag("home_settings_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Settings,
                                    contentDescription = "Open settings",
                                    tint = Color.White,
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ProbabilityRing(
                            probabilityPct = analytics.overallAccuracyPct,
                            size = 56.dp,
                            accentColor = ElectricGreen,
                            label = "ACC",
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "${liveMatches.size} Live • ${matches.size} Tracked • ${reports.size} AI",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                            )
                            Text(
                                text = "ROI ${"%+.1f".format(analytics.roiPct)}% • ${analytics.wonPredictions}W-${analytics.lostPredictions}L",
                                style = MaterialTheme.typography.bodySmall,
                                color = CyberCyan,
                            )
                        }
                    }
                }
            }
        }

        // Network notice banner if needed
        if (networkError != null) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                ) {
                    Text(
                        text = networkError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
        }

        // Quick Slip Category Shortcuts (Safe / Medium / High Risk)
        item {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                Text(
                    text = "AI Slip Shortcuts",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    QuickSlipCard(
                        title = "Safe Slip",
                        subtitle = "${autoSlips.firstOrNull { it.category == SlipCategory.SAFE }?.selections?.size ?: 0} / 3 picks",
                        accent = ElectricGreen,
                        icon = Icons.Filled.Shield,
                        onClick = onOpenPredictionsTab,
                        modifier = Modifier.weight(1f).testTag("quick_safe_slip"),
                    )
                    QuickSlipCard(
                        title = "Medium",
                        subtitle = "${autoSlips.firstOrNull { it.category == SlipCategory.MEDIUM }?.selections?.size ?: 0} / 3 picks",
                        accent = AmberRisk,
                        icon = Icons.Filled.TrendingUp,
                        onClick = onOpenPredictionsTab,
                        modifier = Modifier.weight(1f).testTag("quick_medium_slip"),
                    )
                    QuickSlipCard(
                        title = "High Risk",
                        subtitle = "${autoSlips.firstOrNull { it.category == SlipCategory.HIGH_RISK }?.selections?.size ?: 0} / 3 picks",
                        accent = CrimsonLoss,
                        icon = Icons.Filled.Whatshot,
                        onClick = onOpenPredictionsTab,
                        modifier = Modifier.weight(1f).testTag("quick_risky_slip"),
                    )
                }
            }
        }

        // Date & League Filters
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val dateTabs = listOf("ALL" to "All", "TODAY" to "Today", "UPCOMING" to "Upcoming", "PAST" to "Results")
                    items(dateTabs) { (key, label) ->
                        FilterChip(
                            selected = selectedDateFilter == key,
                            onClick = { onSelectDateFilter(key) },
                            label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ElectricGreen.copy(alpha = 0.2f),
                                selectedLabelColor = ElectricGreen,
                            ),
                            modifier = Modifier.testTag("home_date_chip_$key"),
                        )
                    }
                }
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(SupportedLeagues.ALL, key = { it.id }) { league ->
                        FilterChip(
                            selected = selectedLeagueId == league.id,
                            onClick = { onSelectLeague(league.id) },
                            label = { Text(league.name, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyberCyan.copy(alpha = 0.2f),
                                selectedLabelColor = CyberCyan,
                            ),
                            modifier = Modifier.testTag("home_league_chip_${league.id}"),
                        )
                    }
                }
            }
        }

        // Top AI Insight Banner
        item {
            val bestReport = reports.values.firstOrNull()
            val bestPick = bestReport?.markets?.filter { !it.insufficientData }?.maxByOrNull { it.probabilityPct }
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                borderColor = CyberCyan,
                onClick = onOpenPredictionsTab,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = CyberCyan,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (bestPick != null) "Top AI Insight" else "Gemini Match Intelligence",
                        style = MaterialTheme.typography.titleSmall,
                        color = CyberCyan,
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                if (bestPick != null) {
                    Text(
                        text = "${bestPick.market}: ${bestPick.pick} (${bestPick.probabilityPct.toInt()}%)",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = bestPick.justification,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    Text(
                        text = "Tap any fixture below and run Gemini AI Analysis to unlock 15-market probability projections grounded in last-10 match data.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Live Matches Section
        if (liveMatches.isNotEmpty()) {
            item {
                SectionHeader("Live Matches", "${liveMatches.size} active", ElectricGreen)
            }
            items(liveMatches, key = { "live_${it.id}" }) { m ->
                MatchCard(
                    match = m,
                    hasAiReport = reports.containsKey(m.id),
                    onClick = { onMatchClick(m) },
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }

        // Today / Upcoming Fixtures
        if (isRefreshing && matches.isEmpty()) {
            items(4) {
                ShimmerMatchSkeleton(modifier = Modifier.padding(horizontal = 16.dp))
            }
        } else if (matches.isEmpty()) {
            item {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                ) {
                    EmptyStateView(
                        title = "No Fixtures Loaded",
                        subtitle = "Tap Refresh to fetch live, upcoming & completed matches from ESPN, OpenLigaDB and TheSportsDB.",
                    )
                    androidx.compose.material3.Button(
                        onClick = onRefresh,
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                            containerColor = ElectricGreen,
                            contentColor = ObsidianCanvas,
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("home_empty_retry_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Retry Loading Matches",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        )
                    }
                }
            }
        } else {
            val primaryFeed = if (todayMatches.isNotEmpty()) todayMatches else upcomingMatches
            if (primaryFeed.isNotEmpty()) {
                item {
                    SectionHeader(
                        title = if (todayMatches.isNotEmpty()) "Today's Matches" else "Upcoming Fixtures",
                        trailing = "${primaryFeed.size} shown",
                        accent = CyberCyan,
                    )
                }
                items(primaryFeed.take(8), key = { "up_${it.id}" }) { m ->
                    MatchCard(
                        match = m,
                        hasAiReport = reports.containsKey(m.id),
                        onClick = { onMatchClick(m) },
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
            }
        }

        // Recent Settled Predictions
        if (recentSettled.isNotEmpty()) {
            item {
                SectionHeader("Recent Prediction Results", "View Slips", ElectricGreen, onAction = onOpenSlipsTab)
            }
            items(recentSettled, key = { "set_${it.id}" }) { pred ->
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${pred.homeTeam} vs ${pred.awayTeam}",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${pred.market} • ${pred.pick}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        OutcomeBadge(OutcomeStatus.fromRaw(pred.outcome))
                    }
                }
            }
        }

        // Completed Results
        if (completedMatches.isNotEmpty()) {
            item {
                SectionHeader("Recent Completed Matches", "FT", MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(completedMatches, key = { "ft_${it.id}" }) { m ->
                MatchCard(
                    match = m,
                    hasAiReport = reports.containsKey(m.id),
                    onClick = { onMatchClick(m) },
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }
    }
}

@Composable
private fun QuickSlipCard(
    title: String,
    subtitle: String,
    accent: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = accent.copy(alpha = 0.1f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = accent,
            )
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    trailing: String,
    accent: Color,
    onAction: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = trailing,
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            modifier = if (onAction != null) Modifier.clickable(onClick = onAction).padding(4.dp) else Modifier,
        )
    }
}
