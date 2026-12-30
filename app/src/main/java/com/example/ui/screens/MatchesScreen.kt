package com.example.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.AiMatchReport
import com.example.domain.MatchItem
import com.example.domain.MatchStatus
import com.example.domain.SupportedLeagues
import com.example.ui.components.EmptyStateView
import com.example.ui.components.MatchCard
import com.example.ui.components.ShimmerMatchSkeleton
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricGreen

@Composable
fun MatchesScreen(
    matches: List<MatchItem>,
    reports: Map<String, AiMatchReport>,
    searchQuery: String,
    selectedLeagueId: String,
    selectedStatus: MatchStatus?,
    isRefreshing: Boolean,
    onSearchChange: (String) -> Unit,
    onSelectLeague: (String) -> Unit,
    onSelectStatus: (MatchStatus?) -> Unit,
    onRefresh: () -> Unit,
    onMatchClick: (MatchItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = "Matches",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "${matches.size} fixtures across free feeds",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(
                onClick = onRefresh,
                modifier = Modifier.testTag("matches_refresh_button"),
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
                        contentDescription = "Refresh fixtures",
                        tint = ElectricGreen,
                    )
                }
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text("Search team or league...") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotBlank()) {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(Icons.Filled.Close, contentDescription = "Clear search")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = ElectricGreen,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .testTag("matches_search_input"),
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                FilterChip(
                    selected = selectedStatus == null,
                    onClick = { onSelectStatus(null) },
                    label = { Text("All", style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ElectricGreen.copy(alpha = 0.2f),
                        selectedLabelColor = ElectricGreen,
                    ),
                )
            }
            items(listOf(MatchStatus.LIVE, MatchStatus.UPCOMING, MatchStatus.COMPLETED)) { st ->
                FilterChip(
                    selected = selectedStatus == st,
                    onClick = { onSelectStatus(if (selectedStatus == st) null else st) },
                    label = { Text(st.label, style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ElectricGreen.copy(alpha = 0.2f),
                        selectedLabelColor = ElectricGreen,
                    ),
                )
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp),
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
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (isRefreshing && matches.isEmpty()) {
                items(6) { ShimmerMatchSkeleton() }
            } else if (matches.isEmpty()) {
                item {
                    EmptyStateView(
                        title = "No Matches Found",
                        subtitle = "Try clearing filters or refreshing data from TheSportsDB & OpenLigaDB.",
                    )
                }
            } else {
                items(matches, key = { it.id }) { match ->
                    MatchCard(
                        match = match,
                        hasAiReport = reports.containsKey(match.id),
                        onClick = { onMatchClick(match) },
                    )
                }
            }
        }
    }
}
