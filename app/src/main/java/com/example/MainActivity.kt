package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.SportsSoccer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.firestore.FirestoreRepository
import com.example.data.local.GuestLocalRepository
import com.example.data.local.PitchIqDatabase
import com.example.data.local.SettingsDataStore
import com.example.data.repository.FootballRepository
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.onGoogleSignInClicked
import com.example.ui.auth.performSignOut
import com.example.ui.screens.BetSlipsScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MatchDetailScreen
import com.example.ui.screens.MatchesScreen
import com.example.ui.screens.PredictionsScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.ElectricGreen
import com.example.ui.theme.PitchIqTheme
import com.example.ui.viewmodel.PitchIqViewModel
import com.example.ui.viewmodel.StreamUiState
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

private data class NavTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String,
)

private val NAV_TABS = listOf(
    NavTab("Home", Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
    NavTab("Matches", Icons.Filled.SportsSoccer, Icons.Outlined.SportsSoccer, "nav_matches"),
    NavTab("AI Picks", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_ai"),
    NavTab("Slips", Icons.Filled.ReceiptLong, Icons.Outlined.ReceiptLong, "nav_slips"),
    NavTab("Reports", Icons.Filled.Analytics, Icons.Outlined.Analytics, "nav_reports"),
)

internal fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent BEFORE any UI or ViewModels
        configureAppCheck(this, intent)

        // STEP 2: Enable Edge-to-Edge display
        enableEdgeToEdge()

        setContent {
            AppContent()
        }
    }
}

@Composable
private fun AppContent(auth: FirebaseAuth = Firebase.auth) {
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    var isGuestMode by remember { mutableStateOf(false) }
    val user = currentUser

    if (user != null) {
        LaunchedEffect(user.uid) { isGuestMode = false }
        key(user.uid) {
            PitchIqMainShell(
                sessionKey = user.uid,
                userEmail = user.email,
                isGuest = false,
                onExitGuest = {},
            )
        }
    } else if (isGuestMode) {
        key("guest_session") {
            PitchIqMainShell(
                sessionKey = "guest_session",
                userEmail = null,
                isGuest = true,
                onExitGuest = { isGuestMode = false },
            )
        }
    } else {
        PitchIqTheme(darkTheme = true) {
            AuthScreen(
                onAuthSuccess = { isGuestMode = false },
                onContinueAsGuest = { isGuestMode = true },
            )
        }
    }
}

@Composable
private fun PitchIqMainShell(
    sessionKey: String,
    userEmail: String?,
    isGuest: Boolean,
    onExitGuest: () -> Unit,
) {
    val vm: PitchIqViewModel = viewModel(
        key = sessionKey,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val roomDb = PitchIqDatabase.getInstance(app)
                val firestoreRepo = if (!isGuest) {
                    val databaseId = app.getString(R.string.firestore_database_id)
                    FirestoreRepository(FirebaseFirestore.getInstance(databaseId))
                } else {
                    null
                }
                val guestRepo = if (isGuest) {
                    GuestLocalRepository(roomDb.guestDataDao())
                } else {
                    null
                }
                PitchIqViewModel(
                    currentUserId = sessionKey,
                    isGuest = isGuest,
                    footballRepo = FootballRepository(roomDb.matchCacheDao()),
                    firestoreRepo = firestoreRepo,
                    guestRepo = guestRepo,
                    settingsStore = SettingsDataStore(app),
                )
            }
        }
    )

    val preferences by vm.preferences.collectAsStateWithLifecycle()
    val allMatches by vm.allMatches.collectAsStateWithLifecycle()
    val filteredMatches by vm.filteredMatches.collectAsStateWithLifecycle()
    val reports by vm.cachedReports.collectAsStateWithLifecycle()
    val autoSlips by vm.autoSlips.collectAsStateWithLifecycle()
    val analytics by vm.analyticsSummary.collectAsStateWithLifecycle()
    val betSlipsState by vm.betSlipsState.collectAsStateWithLifecycle()
    val predictionsState by vm.predictionsState.collectAsStateWithLifecycle()
    val selectedMatch by vm.selectedMatch.collectAsStateWithLifecycle()
    val matchDetailState by vm.matchDetailState.collectAsStateWithLifecycle()
    val selectedLeagueId by vm.selectedLeagueId.collectAsStateWithLifecycle()
    val selectedDateFilter by vm.selectedDateFilter.collectAsStateWithLifecycle()
    val selectedStatusFilter by vm.selectedStatusFilter.collectAsStateWithLifecycle()
    val searchQuery by vm.searchQuery.collectAsStateWithLifecycle()
    val reportFilter by vm.reportFilter.collectAsStateWithLifecycle()
    val isRefreshing by vm.isRefreshing.collectAsStateWithLifecycle()
    val lastSyncLabel by vm.lastSyncLabel.collectAsStateWithLifecycle()
    val networkError by vm.networkError.collectAsStateWithLifecycle()
    val isBatchAnalyzing by vm.isBatchAnalyzing.collectAsStateWithLifecycle()
    val batchAnalysisStatus by vm.batchAnalysisStatus.collectAsStateWithLifecycle()

    var currentTab by remember { mutableIntStateOf(0) }
    var showSettings by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    LaunchedEffect(vm) {
        vm.toastMessages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    PitchIqTheme(darkTheme = preferences.isDarkMode) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            if (showSettings) {
                Scaffold(
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                ) { innerPadding ->
                    SettingsScreen(
                        userEmail = userEmail,
                        isGuest = isGuest,
                        preferences = preferences,
                        onBack = { showSettings = false },
                        onToggleDarkMode = vm::toggleDarkMode,
                        onSelectLanguage = vm::setLanguage,
                        onToggleNotifications = vm::setNotificationsEnabled,
                        onToggleNotifyPredictions = vm::setNotifyNewPredictions,
                        onToggleNotifyKickoff = vm::setNotifyKickoff,
                        onToggleNotifySettled = vm::setNotifySettledSlips,
                        onSelectRefreshMinutes = vm::setAutoRefreshMinutes,
                        onSelectCurrency = vm::setCurrencySymbol,
                        onSelectDefaultStake = vm::setDefaultStake,
                        onClearCache = vm::clearLocalCache,
                        onSignInWithGoogle = {
                            onGoogleSignInClicked(
                                context = context,
                                credentialManager = credentialManager,
                                onAuthSuccess = { showSettings = false },
                                onAuthError = { msg -> vm.showToast(msg) },
                                scope = scope,
                            )
                        },
                        onSignOut = {
                            if (isGuest) {
                                showSettings = false
                                onExitGuest()
                            } else {
                                performSignOut(credentialManager, scope)
                            }
                        },
                        modifier = Modifier.padding(innerPadding),
                    )
                }
            } else if (selectedMatch != null) {
                val activeMatch = selectedMatch ?: return@BoxWithConstraints
                Scaffold(
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                ) { innerPadding ->
                    MatchDetailScreen(
                        match = activeMatch,
                        detailState = matchDetailState,
                        onBack = vm::closeMatchDetail,
                        onRunAi = vm::generateAiAnalysis,
                        onSavePrediction = vm::saveMarketPrediction,
                        modifier = Modifier.padding(innerPadding),
                    )
                }
            } else {
                Scaffold(
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        if (!useRail) {
                            NavigationBar(
                                windowInsets = WindowInsets.navigationBars,
                                containerColor = MaterialTheme.colorScheme.surface,
                            ) {
                                NAV_TABS.forEachIndexed { idx, tab ->
                                    val selected = currentTab == idx
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { currentTab = idx },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tab.label,
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = tab.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 1,
                                            )
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = ElectricGreen,
                                            selectedTextColor = ElectricGreen,
                                            indicatorColor = ElectricGreen.copy(alpha = 0.14f),
                                        ),
                                        modifier = Modifier.testTag(tab.tag),
                                    )
                                }
                            }
                        }
                    },
                ) { innerPadding ->
                    Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                        if (useRail) {
                            NavigationRail(
                                containerColor = MaterialTheme.colorScheme.surface,
                            ) {
                                NAV_TABS.forEachIndexed { idx, tab ->
                                    val selected = currentTab == idx
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { currentTab = idx },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tab.label,
                                            )
                                        },
                                        label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                                        colors = NavigationRailItemDefaults.colors(
                                            selectedIconColor = ElectricGreen,
                                            selectedTextColor = ElectricGreen,
                                            indicatorColor = ElectricGreen.copy(alpha = 0.14f),
                                        ),
                                        modifier = Modifier.testTag(tab.tag),
                                    )
                                }
                            }
                        }

                        val savedPreds = (predictionsState as? StreamUiState.Success)?.data.orEmpty()
                        when (currentTab) {
                            0 -> HomeScreen(
                                matches = filteredMatches,
                                reports = reports,
                                analytics = analytics,
                                savedPredictions = savedPreds,
                                autoSlips = autoSlips,
                                selectedLeagueId = selectedLeagueId,
                                selectedDateFilter = selectedDateFilter,
                                isRefreshing = isRefreshing,
                                lastSyncLabel = lastSyncLabel,
                                networkError = networkError,
                                onSelectLeague = vm::setLeagueFilter,
                                onSelectDateFilter = vm::setDateFilter,
                                onRefresh = vm::refreshFixtures,
                                onMatchClick = vm::openMatchDetail,
                                onOpenSlipsTab = { currentTab = 3 },
                                onOpenPredictionsTab = { currentTab = 2 },
                                onOpenSettings = { showSettings = true },
                            )
                            1 -> MatchesScreen(
                                matches = filteredMatches,
                                reports = reports,
                                searchQuery = searchQuery,
                                selectedLeagueId = selectedLeagueId,
                                selectedStatus = selectedStatusFilter,
                                isRefreshing = isRefreshing,
                                onSearchChange = vm::setSearchQuery,
                                onSelectLeague = vm::setLeagueFilter,
                                onSelectStatus = vm::setStatusFilter,
                                onRefresh = vm::refreshFixtures,
                                onMatchClick = vm::openMatchDetail,
                            )
                            2 -> PredictionsScreen(
                                matches = allMatches,
                                reports = reports,
                                autoSlips = autoSlips,
                                defaultStake = preferences.defaultStake,
                                currencySymbol = preferences.currencySymbol,
                                isBatchAnalyzing = isBatchAnalyzing,
                                batchAnalysisStatus = batchAnalysisStatus,
                                onBatchAnalyzeTop = { vm.analyzeTopFixtures(3) },
                                onMatchClick = vm::openMatchDetail,
                                onSaveAutoSlip = vm::saveAutoSlip,
                            )
                            3 -> BetSlipsScreen(
                                slipsState = betSlipsState,
                                currencySymbol = preferences.currencySymbol,
                                defaultStake = preferences.defaultStake,
                                onCreateSlip = vm::createManualSlip,
                                onSettleSlip = vm::settleSlip,
                                onDeleteSlip = vm::deleteSlip,
                            )
                            4 -> ReportsScreen(
                                analytics = analytics,
                                predictions = savedPreds,
                                filter = reportFilter,
                                currencySymbol = preferences.currencySymbol,
                                onUpdateFilter = vm::updateReportFilter,
                                onSettlePrediction = vm::settlePrediction,
                            )
                        }
                    }
                }
            }
        }
    }
}
