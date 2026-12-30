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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.firestore.SavedPredictionDoc
import com.example.domain.AnalyticsSummary
import com.example.domain.OutcomeStatus
import com.example.ui.components.AccuracyTrendChart
import com.example.ui.components.GlassCard
import com.example.ui.components.MarketAccuracyBarChart
import com.example.ui.components.OutcomeBadge
import com.example.ui.components.RiskDonutChart
import com.example.ui.theme.AmberRisk
import com.example.ui.theme.CrimsonLoss
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricGreen
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.viewmodel.ReportFilter

@Composable
fun ReportsScreen(
    analytics: AnalyticsSummary,
    predictions: List<SavedPredictionDoc>,
    filter: ReportFilter,
    currencySymbol: String,
    onUpdateFilter: (ReportFilter) -> Unit,
    onSettlePrediction: (SavedPredictionDoc, OutcomeStatus, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var pendingSettle by remember { mutableStateOf<Pair<SavedPredictionDoc, OutcomeStatus>?>(null) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column {
                Text(
                    text = "Reports & Analytics",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "Historical calibration, Brier score, accuracy & ROI",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Date Range & Risk Filters
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf(7 to "7D", 30 to "30D", 90 to "90D", 365 to "1Y")) { (days, label) ->
                        FilterChip(
                            selected = filter.dateRangeDays == days,
                            onClick = { onUpdateFilter(filter.copy(dateRangeDays = days)) },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ElectricGreen.copy(alpha = 0.2f),
                                selectedLabelColor = ElectricGreen,
                            ),
                            modifier = Modifier.testTag("report_range_$days"),
                        )
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf("All Risks", "LOW", "MEDIUM", "HIGH")) { risk ->
                        FilterChip(
                            selected = filter.risk == risk,
                            onClick = { onUpdateFilter(filter.copy(risk = risk)) },
                            label = { Text(risk, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyberCyan.copy(alpha = 0.2f),
                                selectedLabelColor = CyberCyan,
                            ),
                        )
                    }
                }
            }
        }

        // KPI Grid
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KpiCard("ACCURACY", "${"%.1f".format(analytics.overallAccuracyPct)}%", "${analytics.wonPredictions}W / ${analytics.lostPredictions}L", ElectricGreen, Modifier.weight(1f))
                KpiCard("ROI", "${"%+.1f".format(analytics.roiPct)}%", "P&L $currencySymbol${"%+.2f".format(analytics.totalProfitLoss)}", if (analytics.roiPct >= 0) ElectricGreen else CrimsonLoss, Modifier.weight(1f))
            }
        }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KpiCard(
                    "BRIER SCORE",
                    analytics.brierScore?.let { "%.3f".format(it) } ?: "N/A",
                    "Lower = better calibration",
                    CyberCyan,
                    Modifier.weight(1f),
                )
                KpiCard(
                    "AVG ODDS",
                    if (analytics.averageOdds > 0) "%.2f".format(analytics.averageOdds) else "N/A",
                    "${analytics.pendingPredictions} pending picks",
                    AmberRisk,
                    Modifier.weight(1f),
                )
            }
        }

        if (analytics.bestMarket != null) {
            item {
                GlassCard(borderColor = ElectricGreen.copy(alpha = 0.5f)) {
                    Text("BEST-PERFORMING MARKET", style = MaterialTheme.typography.labelSmall, color = ElectricGreen)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(analytics.bestMarket, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }

        // Accuracy Trend Line Chart
        item {
            GlassCard {
                Text("Accuracy Trend", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Spacer(modifier = Modifier.height(8.dp))
                AccuracyTrendChart(analytics.dailyTrend)
            }
        }

        // Risk Distribution Donut Chart
        item {
            GlassCard {
                Text("Performance by Risk Tier", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Spacer(modifier = Modifier.height(10.dp))
                RiskDonutChart(analytics.byRisk)
            }
        }

        // Accuracy by Market Bar Chart
        item {
            GlassCard {
                Text("Accuracy by Market", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Spacer(modifier = Modifier.height(10.dp))
                MarketAccuracyBarChart(analytics.byMarket)
            }
        }

        // Prediction Verification Log (Settle pending predictions once FT)
        item {
            Text(
                text = "Prediction Log (${predictions.size})",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = "Settled predictions become immutable to protect calibration integrity.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        items(predictions.take(15), key = { it.id }) { pred ->
            val outcome = OutcomeStatus.fromRaw(pred.outcome)
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${pred.homeTeam} vs ${pred.awayTeam}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                        Text("${pred.market} • ${pred.pick} (${pred.probability.toInt()}%)", style = MaterialTheme.typography.bodySmall, color = CyberCyan)
                        pred.brierScore?.let {
                            Text("Brier: ${"%.3f".format(it)}${pred.actualResult?.let { r -> " • $r" }.orEmpty()}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    OutcomeBadge(outcome)
                }
                if (outcome == OutcomeStatus.PENDING) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { pendingSettle = pred to OutcomeStatus.WON },
                            border = BorderStroke(1.dp, ElectricGreen),
                            modifier = Modifier.weight(1f),
                        ) { Text("Won", color = ElectricGreen, style = MaterialTheme.typography.labelSmall) }
                        OutlinedButton(
                            onClick = { pendingSettle = pred to OutcomeStatus.LOST },
                            border = BorderStroke(1.dp, CrimsonLoss),
                            modifier = Modifier.weight(1f),
                        ) { Text("Lost", color = CrimsonLoss, style = MaterialTheme.typography.labelSmall) }
                        OutlinedButton(
                            onClick = { pendingSettle = pred to OutcomeStatus.VOID },
                            modifier = Modifier.weight(1f),
                        ) { Text("Void", style = MaterialTheme.typography.labelSmall) }
                    }
                }
            }
        }
    }

    pendingSettle?.let { (pred, status) ->
        var actualText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { pendingSettle = null },
            title = { Text("Record ${status.label} Result") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Once saved, this prediction cannot be altered. Brier score will be calculated automatically.")
                    OutlinedTextField(
                        value = actualText,
                        onValueChange = { actualText = it },
                        label = { Text("Actual Score / Event (e.g. 2-1 FT)") },
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSettlePrediction(pred, status, actualText.ifBlank { status.label })
                        pendingSettle = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (status == OutcomeStatus.LOST) CrimsonLoss else ElectricGreen,
                        contentColor = ObsidianCanvas,
                    ),
                ) { Text("Lock Result") }
            },
            dismissButton = {
                TextButton(onClick = { pendingSettle = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun KpiCard(
    label: String,
    value: String,
    subtitle: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    GlassCard(modifier = modifier, borderColor = accent.copy(alpha = 0.45f)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.height(4.dp))
        Text(value, style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold), color = accent)
        Spacer(modifier = Modifier.height(2.dp))
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
