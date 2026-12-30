package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.firestore.BetSlipDoc
import com.example.data.firestore.SelectionItemDoc
import com.example.domain.OutcomeStatus
import com.example.domain.SlipCategory
import com.example.ui.components.EmptyStateView
import com.example.ui.components.GlassCard
import com.example.ui.components.MetricPill
import com.example.ui.components.OutcomeBadge
import com.example.ui.theme.AmberRisk
import com.example.ui.theme.CrimsonLoss
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricGreen
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.viewmodel.StreamUiState

@Composable
fun BetSlipsScreen(
    slipsState: StreamUiState<List<BetSlipDoc>>,
    currencySymbol: String,
    defaultStake: Double,
    onCreateSlip: (String, Double, SlipCategory, List<SelectionItemDoc>, String?) -> Unit,
    onSettleSlip: (BetSlipDoc, OutcomeStatus) -> Unit,
    onDeleteSlip: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var slipToSettle by remember { mutableStateOf<Pair<BetSlipDoc, OutcomeStatus>?>(null) }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(
                    text = "Bet Slips",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "Cloud-synced wager tracker • Settle Won / Lost / Void",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            when (slipsState) {
                is StreamUiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = ElectricGreen)
                    }
                }
                is StreamUiState.Error -> {
                    EmptyStateView(title = "Sync Error", subtitle = slipsState.message)
                }
                is StreamUiState.Success -> {
                    val slips = slipsState.data
                    val totalStaked = slips.filter { it.status != "PENDING" }.sumOf { it.stake }
                    val totalPnl = slips.filter { it.status != "PENDING" }.sumOf { it.actualProfitLoss ?: 0.0 }

                    // Summary bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        GlassCard(modifier = Modifier.weight(1f)) {
                            Text("TOTAL SLIPS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${slips.size}", style = MaterialTheme.typography.headlineMedium, color = CyberCyan)
                        }
                        GlassCard(modifier = Modifier.weight(1f)) {
                            Text("NET P&L", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = "$currencySymbol${"%+.2f".format(totalPnl)}",
                                style = MaterialTheme.typography.headlineMedium,
                                color = if (totalPnl >= 0) ElectricGreen else CrimsonLoss,
                            )
                        }
                    }
                    Text(
                        text = "Settled Staked: $currencySymbol${"%.2f".format(totalStaked)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
                    )

                    LazyColumn(
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 92.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (slips.isEmpty()) {
                            item {
                                EmptyStateView(
                                    title = "No Saved Bet Slips",
                                    subtitle = "Tap + to log a manual slip or save an AI-generated slip from AI Predictions.",
                                )
                            }
                        } else {
                            items(slips, key = { it.id }) { slip ->
                                SlipHistoryCard(
                                    slip = slip,
                                    currencySymbol = currencySymbol,
                                    onSettleClick = { status -> slipToSettle = slip to status },
                                    onDeleteClick = { onDeleteSlip(slip.id) },
                                )
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showCreateDialog = true },
            containerColor = ElectricGreen,
            contentColor = ObsidianCanvas,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("add_manual_slip_fab"),
        ) {
            Icon(Icons.Filled.Add, contentDescription = "Add manual bet slip")
        }
    }

    if (showCreateDialog) {
        CreateManualSlipDialog(
            defaultStake = defaultStake,
            currencySymbol = currencySymbol,
            onDismiss = { showCreateDialog = false },
            onSave = { title, stake, category, selections, notes ->
                onCreateSlip(title, stake, category, selections, notes)
                showCreateDialog = false
            },
        )
    }

    slipToSettle?.let { (slip, status) ->
        AlertDialog(
            onDismissRequest = { slipToSettle = null },
            title = { Text("Settle Slip as ${status.label}?") },
            text = {
                Text("Once settled, '${slip.title}' is locked in your performance history to preserve accurate ROI tracking.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSettleSlip(slip, status)
                        slipToSettle = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = when (status) {
                            OutcomeStatus.WON -> ElectricGreen
                            OutcomeStatus.LOST -> CrimsonLoss
                            else -> CyberCyan
                        },
                        contentColor = ObsidianCanvas,
                    ),
                ) {
                    Text("Confirm ${status.label}")
                }
            },
            dismissButton = {
                TextButton(onClick = { slipToSettle = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun SlipHistoryCard(
    slip: BetSlipDoc,
    currencySymbol: String,
    onSettleClick: (OutcomeStatus) -> Unit,
    onDeleteClick: () -> Unit,
) {
    val outcome = OutcomeStatus.fromRaw(slip.status)
    val catColor = when (SlipCategory.fromRaw(slip.category)) {
        SlipCategory.SAFE -> ElectricGreen
        SlipCategory.MEDIUM -> AmberRisk
        SlipCategory.HIGH_RISK -> CrimsonLoss
        SlipCategory.MANUAL -> CyberCyan
    }

    GlassCard(borderColor = catColor.copy(alpha = 0.55f)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = slip.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MetricPill(slip.category.replace("_", " "), catColor)
                    OutcomeBadge(outcome)
                }
            }
            IconButton(onClick = onDeleteClick) {
                Icon(Icons.Filled.Delete, contentDescription = "Delete slip", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        slip.selections.forEach { sel ->
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${sel.homeTeam} vs ${sel.awayTeam}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                        Text("${sel.market}: ${sel.pick}", style = MaterialTheme.typography.bodySmall, color = CyberCyan)
                    }
                    Text("@${"%.2f".format(sel.odds)}", style = MaterialTheme.typography.labelLarge, color = ElectricGreen)
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text("STAKE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("$currencySymbol${"%.2f".format(slip.stake)}", style = MaterialTheme.typography.labelLarge)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("ODDS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("${"%.2f".format(slip.combinedOdds)}", style = MaterialTheme.typography.labelLarge, color = CyberCyan)
            }
            Column(horizontalAlignment = Alignment.End) {
                val label = if (outcome == OutcomeStatus.PENDING) "POTENTIAL" else "PROFIT/LOSS"
                val value = if (outcome == OutcomeStatus.PENDING) slip.potentialReturn else (slip.actualProfitLoss ?: 0.0)
                val valColor = if (outcome == OutcomeStatus.LOST) CrimsonLoss else ElectricGreen
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("$currencySymbol${"%.2f".format(value)}", style = MaterialTheme.typography.labelLarge, color = valColor)
            }
        }

        if (outcome == OutcomeStatus.PENDING) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { onSettleClick(OutcomeStatus.WON) },
                    border = BorderStroke(1.dp, ElectricGreen),
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Won", color = ElectricGreen, style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(
                    onClick = { onSettleClick(OutcomeStatus.LOST) },
                    border = BorderStroke(1.dp, CrimsonLoss),
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Lost", color = CrimsonLoss, style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(
                    onClick = { onSettleClick(OutcomeStatus.VOID) },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Void", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun CreateManualSlipDialog(
    defaultStake: Double,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onSave: (String, Double, SlipCategory, List<SelectionItemDoc>, String?) -> Unit,
) {
    var title by remember { mutableStateOf("Weekend Single") }
    var stakeText by remember { mutableStateOf("%.0f".format(defaultStake)) }
    var homeTeam by remember { mutableStateOf("") }
    var awayTeam by remember { mutableStateOf("") }
    var market by remember { mutableStateOf("Match Winner (1X2)") }
    var pick by remember { mutableStateOf("") }
    var oddsText by remember { mutableStateOf("1.90") }
    var probText by remember { mutableStateOf("55") }
    var notes by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(SlipCategory.MANUAL) }

    val canSave = homeTeam.isNotBlank() && awayTeam.isNotBlank() && pick.isNotBlank() &&
        (oddsText.toDoubleOrNull() ?: 0.0) >= 1.01 &&
        (stakeText.toDoubleOrNull() ?: 0.0) > 0.0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Manual Bet Slip") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Slip Title") }, singleLine = true)
                OutlinedTextField(value = homeTeam, onValueChange = { homeTeam = it }, label = { Text("Home Team") }, singleLine = true)
                OutlinedTextField(value = awayTeam, onValueChange = { awayTeam = it }, label = { Text("Away Team") }, singleLine = true)
                OutlinedTextField(value = market, onValueChange = { market = it }, label = { Text("Market") }, singleLine = true)
                OutlinedTextField(value = pick, onValueChange = { pick = it }, label = { Text("Selection / Pick") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = oddsText,
                        onValueChange = { oddsText = it },
                        label = { Text("Odds") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = stakeText,
                        onValueChange = { stakeText = it },
                        label = { Text("Stake ($currencySymbol)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                OutlinedTextField(
                    value = probText,
                    onValueChange = { probText = it },
                    label = { Text("Est. Prob %") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                )
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes (optional)") })
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(SlipCategory.SAFE, SlipCategory.MEDIUM, SlipCategory.HIGH_RISK, SlipCategory.MANUAL).forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.label.substringBefore(" "), style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val sel = SelectionItemDoc(
                        matchId = "manual_${System.currentTimeMillis()}",
                        homeTeam = homeTeam.trim(),
                        awayTeam = awayTeam.trim(),
                        market = market.trim(),
                        pick = pick.trim(),
                        odds = (oddsText.toDoubleOrNull() ?: 1.90).coerceAtLeast(1.01),
                        probability = (probText.toDoubleOrNull() ?: 55.0).coerceIn(1.0, 99.0),
                        status = "PENDING",
                    )
                    onSave(
                        title.trim().ifBlank { "Manual Slip" },
                        (stakeText.toDoubleOrNull() ?: defaultStake).coerceAtLeast(0.01),
                        category,
                        listOf(sel),
                        notes.takeIf { it.isNotBlank() },
                    )
                },
                enabled = canSave,
                colors = ButtonDefaults.buttonColors(containerColor = ElectricGreen, contentColor = ObsidianCanvas),
            ) {
                Text("Save Slip")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
