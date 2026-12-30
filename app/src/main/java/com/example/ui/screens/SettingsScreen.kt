package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.UserPreferences
import com.example.ui.components.GlassCard
import com.example.ui.theme.CrimsonLoss
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricGreen
import com.example.ui.theme.ObsidianCanvas

@Composable
fun SettingsScreen(
    userEmail: String?,
    isGuest: Boolean,
    preferences: UserPreferences,
    onBack: () -> Unit,
    onToggleDarkMode: (Boolean) -> Unit,
    onSelectLanguage: (String) -> Unit,
    onToggleNotifications: (Boolean) -> Unit,
    onToggleNotifyPredictions: (Boolean) -> Unit,
    onToggleNotifyKickoff: (Boolean) -> Unit,
    onToggleNotifySettled: (Boolean) -> Unit,
    onSelectRefreshMinutes: (Int) -> Unit,
    onSelectCurrency: (String) -> Unit,
    onSelectDefaultStake: (Double) -> Unit,
    onClearCache: () -> Unit,
    onSignInWithGoogle: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onBack() }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Text("Settings", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
        }

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                GlassCard(borderColor = ElectricGreen.copy(alpha = 0.5f)) {
                    Text("Appearance & Units", style = MaterialTheme.typography.titleMedium, color = ElectricGreen)
                    Spacer(modifier = Modifier.height(8.dp))
                    ToggleRow("Dark Obsidian Theme", preferences.isDarkMode, onToggleDarkMode)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Currency", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(listOf("$", "€", "£", "¥")) { sym ->
                            FilterChip(
                                selected = preferences.currencySymbol == sym,
                                onClick = { onSelectCurrency(sym) },
                                label = { Text(sym) },
                            )
                        }
                    }
                    Text("Default Stake", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(listOf(10.0, 25.0, 50.0, 100.0)) { st ->
                            FilterChip(
                                selected = preferences.defaultStake == st,
                                onClick = { onSelectDefaultStake(st) },
                                label = { Text("${preferences.currencySymbol}${st.toInt()}") },
                            )
                        }
                    }
                }
            }

            item {
                GlassCard {
                    Text("Language", style = MaterialTheme.typography.titleMedium, color = CyberCyan)
                    Spacer(modifier = Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(listOf("English", "Español", "Français", "Deutsch", "Italiano", "Português")) { lang ->
                            FilterChip(
                                selected = preferences.language == lang,
                                onClick = { onSelectLanguage(lang) },
                                label = { Text(lang, style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                    }
                }
            }

            item {
                GlassCard {
                    Text("Notifications", style = MaterialTheme.typography.titleMedium, color = CyberCyan)
                    Spacer(modifier = Modifier.height(6.dp))
                    ToggleRow("Enable Notifications", preferences.notificationsEnabled, onToggleNotifications)
                    ToggleRow("New AI Predictions", preferences.notifyNewPredictions, onToggleNotifyPredictions)
                    ToggleRow("Match Kickoff Alerts", preferences.notifyKickoff, onToggleNotifyKickoff)
                    ToggleRow("Settled Bet Slips", preferences.notifySettledSlips, onToggleNotifySettled)
                }
            }

            item {
                GlassCard {
                    Text("Data Sync & Providers", style = MaterialTheme.typography.titleMedium, color = ElectricGreen)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Active Free Providers: TheSportsDB (public v3) & OpenLigaDB (keyless). AI Engine: Firebase AI Logic (Gemini, keyless via App Check).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Auto Refresh Interval", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(listOf(5, 15, 30, 60)) { mins ->
                            FilterChip(
                                selected = preferences.autoRefreshMinutes == mins,
                                onClick = { onSelectRefreshMinutes(mins) },
                                label = { Text("${mins}m") },
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onClearCache,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("clear_cache_button"),
                    ) {
                        Icon(Icons.Filled.DeleteSweep, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Clear Cached Matches & AI Reports")
                    }
                }
            }

            item {
                GlassCard {
                    Text("Account & Privacy", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(modifier = Modifier.height(4.dp))
                    if (isGuest) {
                        Text(
                            text = "Using Guest Mode (Local Device Storage)",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = CyberCyan,
                        )
                        Text(
                            text = "Your bet slips and saved predictions are stored only on this device. Sign in with Google to enable private cloud backup and sync.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = onSignInWithGoogle,
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricGreen, contentColor = ObsidianCanvas),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().testTag("settings_google_sign_in_button"),
                        ) {
                            Text("Sign in with Google", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = onSignOut,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().testTag("exit_guest_button"),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Exit Guest Mode")
                        }
                    } else {
                        Text(
                            text = "Signed in as: ${userEmail ?: "Google Account"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "Your bet slips and prediction history are privately scoped to your Firebase UID. No external API keys are hardcoded in this APK.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = onSignOut,
                            colors = ButtonDefaults.buttonColors(containerColor = CrimsonLoss, contentColor = ObsidianCanvas),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().testTag("sign_out_button"),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Sign Out", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = ObsidianCanvas,
                checkedTrackColor = ElectricGreen,
            ),
        )
    }
}
