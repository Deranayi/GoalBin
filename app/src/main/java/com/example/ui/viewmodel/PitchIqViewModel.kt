package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.GeminiAnalysisService
import com.example.data.firestore.BetSlipDoc
import com.example.data.firestore.FirestoreRepository
import com.example.data.firestore.SavedPredictionDoc
import com.example.data.firestore.SelectionItemDoc
import com.example.data.local.GuestLocalRepository
import com.example.data.local.SettingsDataStore
import com.example.data.local.UserPreferences
import com.example.data.repository.FootballRepository
import com.example.domain.AiMatchReport
import com.example.domain.AnalyticsSummary
import com.example.domain.AutoSlipProposal
import com.example.domain.DailyPoint
import com.example.domain.MarketPrediction
import com.example.domain.MarketStats
import com.example.domain.MatchDetailedAnalysis
import com.example.domain.MatchItem
import com.example.domain.MatchStatus
import com.example.domain.OutcomeStatus
import com.example.domain.RiskLevel
import com.example.domain.RiskStats
import com.example.domain.SlipCategory
import com.example.domain.SupportedLeagues
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val TAG = "PitchIqViewModel"
private const val STOP_TIMEOUT_MS = 5000L

sealed interface StreamUiState<out T> {
    data object Loading : StreamUiState<Nothing>
    data class Success<T>(val data: T) : StreamUiState<T>
    data class Error(val message: String) : StreamUiState<Nothing>
}

sealed interface MatchDetailState {
    data object Idle : MatchDetailState
    data object LoadingStats : MatchDetailState
    data class Ready(
        val analysis: MatchDetailedAnalysis,
        val aiReport: AiMatchReport? = null,
        val isGeneratingAi: Boolean = false,
        val aiError: String? = null,
    ) : MatchDetailState
    data class Error(val message: String) : MatchDetailState
}

data class ReportFilter(
    val league: String = "All Leagues",
    val market: String = "All Markets",
    val risk: String = "All Risks",
    val dateRangeDays: Int = 90,
)

class PitchIqViewModel(
    private val currentUserId: String,
    private val isGuest: Boolean,
    private val footballRepo: FootballRepository,
    private val firestoreRepo: FirestoreRepository?,
    private val guestRepo: GuestLocalRepository?,
    private val settingsStore: SettingsDataStore,
    private val aiService: GeminiAnalysisService = GeminiAnalysisService(),
) : ViewModel() {

    private val _toastMessages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val toastMessages: SharedFlow<String> = _toastMessages.asSharedFlow()

    // --- Filters ---
    private val _selectedLeagueId = MutableStateFlow("ALL")
    val selectedLeagueId: StateFlow<String> = _selectedLeagueId.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedStatusFilter = MutableStateFlow<MatchStatus?>(null)
    val selectedStatusFilter: StateFlow<MatchStatus?> = _selectedStatusFilter.asStateFlow()

    private val _selectedDateFilter = MutableStateFlow("ALL") // ALL, TODAY, UPCOMING, PAST
    val selectedDateFilter: StateFlow<String> = _selectedDateFilter.asStateFlow()

    private val _reportFilter = MutableStateFlow(ReportFilter())
    val reportFilter: StateFlow<ReportFilter> = _reportFilter.asStateFlow()

    // --- Sync & Refresh State ---
    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _lastSyncLabel = MutableStateFlow("Not synced yet")
    val lastSyncLabel: StateFlow<String> = _lastSyncLabel.asStateFlow()

    private val _networkError = MutableStateFlow<String?>(null)
    val networkError: StateFlow<String?> = _networkError.asStateFlow()

    private val _isBatchAnalyzing = MutableStateFlow(false)
    val isBatchAnalyzing: StateFlow<Boolean> = _isBatchAnalyzing.asStateFlow()

    private val _batchAnalysisStatus = MutableStateFlow<String?>(null)
    val batchAnalysisStatus: StateFlow<String?> = _batchAnalysisStatus.asStateFlow()

    // --- DataStore Preferences ---
    val preferences: StateFlow<UserPreferences> = settingsStore.preferencesFlow
        .catch { e ->
            if (e is CancellationException) throw e
            Log.w(TAG, "Error observing preferences", e)
            emit(UserPreferences())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UserPreferences())

    // --- Room Cached Matches & AI Reports ---
    val allMatches: StateFlow<List<MatchItem>> = footballRepo.observeCachedMatches()
        .catch { e ->
            if (e is CancellationException) throw e
            Log.e(TAG, "Error observing cached matches", e)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val cachedReports: StateFlow<Map<String, AiMatchReport>> = footballRepo.observeCachedReports()
        .catch { e ->
            if (e is CancellationException) throw e
            Log.e(TAG, "Error observing cached AI reports", e)
            emit(emptyMap())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyMap())

    val filteredMatches: StateFlow<List<MatchItem>> = combine(
        allMatches,
        selectedLeagueId,
        searchQuery,
        selectedStatusFilter,
        selectedDateFilter,
    ) { matches, leagueId, query, status, dateFilter ->
        val todayIso = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        matches.filter { m ->
            val leagueOk = leagueId == "ALL" || m.leagueId == leagueId
            val queryOk = query.isBlank() ||
                m.homeTeam.contains(query, true) ||
                m.awayTeam.contains(query, true) ||
                m.leagueName.contains(query, true)
            val statusOk = status == null || m.status == status
            val dateOk = when (dateFilter) {
                "TODAY" -> m.dateIso == todayIso
                "UPCOMING" -> m.dateIso >= todayIso && m.status != MatchStatus.COMPLETED
                "PAST" -> m.status == MatchStatus.COMPLETED || m.dateIso < todayIso
                else -> true
            }
            leagueOk && queryOk && statusOk && dateOk
        }.sortedWith(
            compareBy<MatchItem> {
                when (it.status) {
                    MatchStatus.LIVE -> 0
                    MatchStatus.UPCOMING -> 1
                    MatchStatus.COMPLETED -> 2
                    MatchStatus.POSTPONED -> 3
                }
            }.thenBy { it.dateIso }.thenBy { it.timeUtc.orEmpty() }
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    // --- Bet Slips (Room in Guest Mode, Firestore when Google Signed In) ---
    val betSlipsState: StateFlow<StreamUiState<List<BetSlipDoc>>> =
        (if (isGuest) guestRepo?.observeBetSlips() else firestoreRepo?.observeBetSlips(currentUserId))
            ?.map<List<BetSlipDoc>, StreamUiState<List<BetSlipDoc>>> { StreamUiState.Success(it) }
            ?.catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                val root = fsError ?: error
                Log.w(TAG, "Error observing bet slips", root)
                emit(StreamUiState.Error(root.message ?: "Failed to load bet slips"))
            }
            ?.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), StreamUiState.Loading)
            ?: MutableStateFlow(StreamUiState.Success(emptyList()))

    // --- Saved Predictions (Room in Guest Mode, Firestore when Google Signed In) ---
    val predictionsState: StateFlow<StreamUiState<List<SavedPredictionDoc>>> =
        (if (isGuest) guestRepo?.observePredictions() else firestoreRepo?.observePredictions(currentUserId))
            ?.map<List<SavedPredictionDoc>, StreamUiState<List<SavedPredictionDoc>>> { StreamUiState.Success(it) }
            ?.catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                val root = fsError ?: error
                Log.w(TAG, "Error observing predictions", root)
                emit(StreamUiState.Error(root.message ?: "Failed to load predictions"))
            }
            ?.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), StreamUiState.Loading)
            ?: MutableStateFlow(StreamUiState.Success(emptyList()))

    // --- Active Match Detail & AI Analysis ---
    private val _selectedMatch = MutableStateFlow<MatchItem?>(null)
    val selectedMatch: StateFlow<MatchItem?> = _selectedMatch.asStateFlow()

    private val _matchDetailState = MutableStateFlow<MatchDetailState>(MatchDetailState.Idle)
    val matchDetailState: StateFlow<MatchDetailState> = _matchDetailState.asStateFlow()

    // --- Auto Bet Slip Proposals derived from analyzed Gemini reports ---
    val autoSlips: StateFlow<List<AutoSlipProposal>> = combine(
        allMatches,
        cachedReports,
    ) { matches, reports ->
        val pairs = reports.mapNotNull { (matchId, report) ->
            val match = matches.firstOrNull { it.id == matchId } ?: return@mapNotNull null
            // Minimal shell carrying the match metadata required by the proposal builder
            val analysis = MatchDetailedAnalysis(
                match = match,
                homeStats = com.example.domain.TeamLastTenStats(
                    teamName = match.homeTeam, matchesAnalyzed = 0, wins = 0, draws = 0, losses = 0,
                    goalsScored = 0, goalsConceded = 0, avgGoalsScored = 0.0, avgGoalsConceded = 0.0,
                    cleanSheets = 0, failedToScore = 0, bttsCount = 0, over25Count = 0,
                    homeMatches = 0, homeWins = 0, homeGoalsFor = 0.0, homeGoalsAgainst = 0.0,
                    awayMatches = 0, awayWins = 0, awayGoalsFor = 0.0, awayGoalsAgainst = 0.0,
                    formString = "", recentMatches = emptyList(),
                ),
                awayStats = com.example.domain.TeamLastTenStats(
                    teamName = match.awayTeam, matchesAnalyzed = 0, wins = 0, draws = 0, losses = 0,
                    goalsScored = 0, goalsConceded = 0, avgGoalsScored = 0.0, avgGoalsConceded = 0.0,
                    cleanSheets = 0, failedToScore = 0, bttsCount = 0, over25Count = 0,
                    homeMatches = 0, homeWins = 0, homeGoalsFor = 0.0, homeGoalsAgainst = 0.0,
                    awayMatches = 0, awayWins = 0, awayGoalsFor = 0.0, awayGoalsAgainst = 0.0,
                    formString = "", recentMatches = emptyList(),
                ),
                headToHead = emptyList(),
                liveStats = emptyList(),
                dataSources = listOf(match.provider),
                unavailableMetrics = emptyList(),
                fetchedAtMillis = report.generatedAtMillis,
            )
            analysis to report
        }
        aiService.generateAutoSlipsFromReports(pairs)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    // --- Computed Reports & Analytics Summary ---
    val analyticsSummary: StateFlow<AnalyticsSummary> = combine(
        predictionsState,
        betSlipsState,
        reportFilter,
    ) { predsState, slipsState, filter ->
        val preds = (predsState as? StreamUiState.Success)?.data.orEmpty()
        val slips = (slipsState as? StreamUiState.Success)?.data.orEmpty()
        computeAnalytics(preds, slips, filter)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        AnalyticsSummary(0, 0, 0, 0, 0.0, null, 0.0, 0.0, 0.0, 0.0, null, emptyList(), emptyList(), emptyList())
    )

    init {
        refreshFixtures()
    }

    fun setLeagueFilter(leagueId: String) {
        _selectedLeagueId.value = leagueId
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setStatusFilter(status: MatchStatus?) {
        _selectedStatusFilter.value = status
    }

    fun setDateFilter(dateFilter: String) {
        _selectedDateFilter.value = dateFilter
    }

    fun updateReportFilter(filter: ReportFilter) {
        _reportFilter.value = filter
    }

    fun refreshFixtures() {
        if (_isRefreshing.value) return
        viewModelScope.launch {
            _isRefreshing.value = true
            _networkError.value = null
            val res = footballRepo.refreshAllLeagues(SupportedLeagues.FETCHABLE)
            res.onSuccess { count ->
                val timeStr = SimpleDateFormat("HH:mm", Locale.US).format(Date())
                _lastSyncLabel.value = if (count > 0) "Synced $count matches at $timeStr" else "No new matches returned"
                if (count == 0) {
                    _networkError.value = "Providers returned 0 fixtures right now. Check connection and tap Retry."
                }
            }.onFailure { e ->
                Log.e(TAG, "Fixture refresh failed", e)
                val timeStr = SimpleDateFormat("HH:mm", Locale.US).format(Date())
                _lastSyncLabel.value = "Sync failed at $timeStr"
                _networkError.value = e.localizedMessage ?: "Unable to reach football data providers."
            }
            _isRefreshing.value = false
        }
    }

    fun analyzeTopFixtures(count: Int = 3) {
        if (_isBatchAnalyzing.value) return
        val pool = allMatches.value
        if (pool.isEmpty()) {
            _toastMessages.tryEmit("Load fixtures first before running AI analysis.")
            return
        }
        val alreadyAnalyzed = cachedReports.value.keys
        val upcomingOrLive = pool
            .filter { (it.status == MatchStatus.LIVE || it.status == MatchStatus.UPCOMING) && it.id !in alreadyAnalyzed }
            .sortedWith(compareBy<MatchItem> { if (it.status == MatchStatus.LIVE) 0 else 1 }.thenBy { it.dateIso }.thenBy { it.timeUtc.orEmpty() })
        val targets = (upcomingOrLive + pool.filter { it.id !in alreadyAnalyzed })
            .distinctBy { it.id }
            .take(count)

        if (targets.isEmpty()) {
            _toastMessages.tryEmit("All visible fixtures already have AI reports.")
            return
        }

        viewModelScope.launch {
            _isBatchAnalyzing.value = true
            var succeeded = 0
            var lastError: String? = null
            targets.forEachIndexed { idx, match ->
                _batchAnalysisStatus.value = "Analyzing ${idx + 1}/${targets.size}: ${match.homeTeam} vs ${match.awayTeam}..."
                try {
                    val analysis = footballRepo.getMatchAnalysis(match)
                    footballRepo.getOrGenerateAiReport(analysis, forceRefresh = false)
                    succeeded++
                } catch (e: CancellationException) {
                    _isBatchAnalyzing.value = false
                    _batchAnalysisStatus.value = null
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Batch AI failed for ${match.id}", e)
                    lastError = e.localizedMessage ?: "Gemini analysis error"
                }
            }
            _isBatchAnalyzing.value = false
            _batchAnalysisStatus.value = null
            if (succeeded > 0) {
                _toastMessages.tryEmit("Analyzed $succeeded match${if (succeeded == 1) "" else "es"} — Auto Slips updated!")
            } else {
                _toastMessages.tryEmit(lastError ?: "Could not generate AI reports. Try again.")
            }
        }
    }

    fun openMatchDetail(match: MatchItem) {
        _selectedMatch.value = match
        _matchDetailState.value = MatchDetailState.LoadingStats
        viewModelScope.launch {
            try {
                val analysis = footballRepo.getMatchAnalysis(match)
                val cachedAi = footballRepo.getCachedAiReport(match.id)
                _matchDetailState.value = MatchDetailState.Ready(
                    analysis = analysis,
                    aiReport = cachedAi,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed loading match analysis", e)
                _matchDetailState.value = MatchDetailState.Error(
                    e.localizedMessage ?: "Failed to load match statistics."
                )
            }
        }
    }

    fun closeMatchDetail() {
        _selectedMatch.value = null
        _matchDetailState.value = MatchDetailState.Idle
    }

    fun generateAiAnalysis(forceRefresh: Boolean = false) {
        val current = _matchDetailState.value as? MatchDetailState.Ready ?: return
        if (current.isGeneratingAi) return
        _matchDetailState.value = current.copy(isGeneratingAi = true, aiError = null)
        viewModelScope.launch {
            try {
                val report = footballRepo.getOrGenerateAiReport(current.analysis, forceRefresh)
                _matchDetailState.value = current.copy(
                    aiReport = report,
                    isGeneratingAi = false,
                    aiError = null,
                )
                _toastMessages.tryEmit("Gemini AI analysis ready (${report.markets.size} markets)")
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI analysis timed out", e)
                _matchDetailState.value = current.copy(
                    isGeneratingAi = false,
                    aiError = "AI analysis timed out. Please try again."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI analysis failed", e)
                _matchDetailState.value = current.copy(
                    isGeneratingAi = false,
                    aiError = e.localizedMessage ?: "Gemini analysis failed. Check connection and try again."
                )
            }
        }
    }

    fun showToast(message: String) {
        _toastMessages.tryEmit(message)
    }

    fun saveMarketPrediction(match: MatchItem, market: MarketPrediction, customOdds: Double? = null) {
        val odds = customOdds?.takeIf { it >= 1.01 }
        val ev = odds?.let { ((market.probabilityPct / 100.0) * it) - 1.0 }
        viewModelScope.launch {
            val res = if (isGuest) {
                guestRepo?.savePrediction(
                    matchId = match.id,
                    homeTeam = match.homeTeam,
                    awayTeam = match.awayTeam,
                    league = match.leagueName,
                    kickoffDate = match.dateIso,
                    market = market.market,
                    pick = market.pick,
                    probabilityPct = market.probabilityPct,
                    confidenceScore = market.confidenceScore,
                    riskLevel = market.riskLevel.name,
                    fairOdds = market.fairOdds,
                    bookmakerOdds = odds,
                    expectedValue = ev,
                    justification = market.justification,
                ) ?: Result.failure(IllegalStateException("Local storage unavailable"))
            } else {
                firestoreRepo?.savePrediction(
                    matchId = match.id,
                    homeTeam = match.homeTeam,
                    awayTeam = match.awayTeam,
                    league = match.leagueName,
                    kickoffDate = match.dateIso,
                    market = market.market,
                    pick = market.pick,
                    probabilityPct = market.probabilityPct,
                    confidenceScore = market.confidenceScore,
                    riskLevel = market.riskLevel.name,
                    fairOdds = market.fairOdds,
                    bookmakerOdds = odds,
                    expectedValue = ev,
                    justification = market.justification,
                ) ?: Result.failure(IllegalStateException("Cloud storage unavailable"))
            }
            res.onSuccess {
                _toastMessages.tryEmit("Saved prediction: ${market.pick}")
            }.onFailure { e ->
                _toastMessages.tryEmit("Failed to save: ${e.localizedMessage ?: "error"}")
            }
        }
    }

    fun saveAutoSlip(proposal: AutoSlipProposal, stake: Double) {
        viewModelScope.launch {
            val legs = proposal.selections.take(3).map {
                SelectionItemDoc(
                    matchId = it.matchId,
                    homeTeam = it.homeTeam,
                    awayTeam = it.awayTeam,
                    market = it.market,
                    pick = it.pick,
                    odds = it.fairOdds,
                    probability = it.probabilityPct,
                    status = "PENDING",
                )
            }
            val res = if (isGuest) {
                guestRepo?.createBetSlip(
                    title = proposal.title,
                    category = proposal.category.name,
                    stake = stake,
                    selections = legs,
                    estimatedProbability = proposal.estimatedProbabilityPct,
                    notes = proposal.riskNote,
                ) ?: Result.failure(IllegalStateException("Local storage unavailable"))
            } else {
                firestoreRepo?.createBetSlip(
                    title = proposal.title,
                    category = proposal.category.name,
                    stake = stake,
                    selections = legs,
                    estimatedProbability = proposal.estimatedProbabilityPct,
                    notes = proposal.riskNote,
                ) ?: Result.failure(IllegalStateException("Cloud storage unavailable"))
            }
            res.onSuccess {
                _toastMessages.tryEmit("Saved ${proposal.category.label} to Bet Slips")
            }.onFailure { e ->
                _toastMessages.tryEmit("Failed to save slip: ${e.localizedMessage ?: "error"}")
            }
        }
    }

    fun createManualSlip(
        title: String,
        stake: Double,
        category: SlipCategory,
        selections: List<SelectionItemDoc>,
        notes: String?,
    ) {
        viewModelScope.launch {
            val estProb = if (selections.isNotEmpty()) {
                selections.fold(1.0) { acc, s -> acc * (s.probability.coerceIn(1.0, 99.0) / 100.0) } * 100.0
            } else {
                0.0
            }
            val res = if (isGuest) {
                guestRepo?.createBetSlip(
                    title = title,
                    category = category.name,
                    stake = stake,
                    selections = selections,
                    estimatedProbability = estProb,
                    notes = notes,
                ) ?: Result.failure(IllegalStateException("Local storage unavailable"))
            } else {
                firestoreRepo?.createBetSlip(
                    title = title,
                    category = category.name,
                    stake = stake,
                    selections = selections,
                    estimatedProbability = estProb,
                    notes = notes,
                ) ?: Result.failure(IllegalStateException("Cloud storage unavailable"))
            }
            res.onSuccess {
                _toastMessages.tryEmit("Bet slip saved")
            }.onFailure { e ->
                _toastMessages.tryEmit("Could not save slip: ${e.localizedMessage ?: "error"}")
            }
        }
    }

    fun settleSlip(slip: BetSlipDoc, status: OutcomeStatus) {
        if (status == OutcomeStatus.PENDING) return
        viewModelScope.launch {
            val res = if (isGuest) {
                guestRepo?.settleBetSlip(slip, status.name)
                    ?: Result.failure(IllegalStateException("Local storage unavailable"))
            } else {
                firestoreRepo?.settleBetSlip(slip, status.name)
                    ?: Result.failure(IllegalStateException("Cloud storage unavailable"))
            }
            res.onSuccess {
                _toastMessages.tryEmit("Slip marked ${status.label}")
            }.onFailure { e ->
                _toastMessages.tryEmit("Failed to settle slip: ${e.localizedMessage ?: "error"}")
            }
        }
    }

    fun deleteSlip(slipId: String) {
        viewModelScope.launch {
            val res = if (isGuest) {
                guestRepo?.deleteBetSlip(slipId)
                    ?: Result.failure(IllegalStateException("Local storage unavailable"))
            } else {
                firestoreRepo?.deleteBetSlip(slipId)
                    ?: Result.failure(IllegalStateException("Cloud storage unavailable"))
            }
            res.onSuccess {
                _toastMessages.tryEmit("Slip removed")
            }
        }
    }

    fun settlePrediction(pred: SavedPredictionDoc, outcome: OutcomeStatus, actualResult: String) {
        if (outcome == OutcomeStatus.PENDING) return
        viewModelScope.launch {
            val res = if (isGuest) {
                guestRepo?.settlePrediction(pred, outcome.name, actualResult)
                    ?: Result.failure(IllegalStateException("Local storage unavailable"))
            } else {
                firestoreRepo?.settlePrediction(pred, outcome.name, actualResult)
                    ?: Result.failure(IllegalStateException("Cloud storage unavailable"))
            }
            res.onSuccess {
                _toastMessages.tryEmit("Prediction settled (${outcome.label})")
            }.onFailure { e ->
                _toastMessages.tryEmit("Could not settle: ${e.localizedMessage ?: "error"}")
            }
        }
    }

    fun updatePredictionOdds(pred: SavedPredictionDoc, odds: Double) {
        viewModelScope.launch {
            val res = if (isGuest) {
                guestRepo?.updatePredictionOdds(pred, odds)
                    ?: Result.failure(IllegalStateException("Local storage unavailable"))
            } else {
                firestoreRepo?.updatePredictionOdds(pred, odds)
                    ?: Result.failure(IllegalStateException("Cloud storage unavailable"))
            }
            res.onSuccess {
                _toastMessages.tryEmit("Updated odds & EV")
            }
        }
    }

    // --- Settings Actions ---
    fun toggleDarkMode(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setDarkMode(enabled) }
    }

    fun setLanguage(lang: String) {
        viewModelScope.launch { settingsStore.setLanguage(lang) }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setNotificationsEnabled(enabled) }
    }

    fun setNotifyNewPredictions(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setNotifyNewPredictions(enabled) }
    }

    fun setNotifyKickoff(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setNotifyKickoff(enabled) }
    }

    fun setNotifySettledSlips(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setNotifySettledSlips(enabled) }
    }

    fun setAutoRefreshMinutes(minutes: Int) {
        viewModelScope.launch { settingsStore.setAutoRefreshMinutes(minutes) }
    }

    fun setDefaultStake(stake: Double) {
        viewModelScope.launch { settingsStore.setDefaultStake(stake) }
    }

    fun setCurrencySymbol(symbol: String) {
        viewModelScope.launch { settingsStore.setCurrencySymbol(symbol) }
    }

    fun clearLocalCache() {
        viewModelScope.launch {
            footballRepo.clearAllCache()
            _lastSyncLabel.value = "Cache cleared"
            _toastMessages.tryEmit("Local cache cleared")
        }
    }

    private fun computeAnalytics(
        allPreds: List<SavedPredictionDoc>,
        allSlips: List<BetSlipDoc>,
        filter: ReportFilter,
    ): AnalyticsSummary {
        val cutoffMillis = System.currentTimeMillis() - filter.dateRangeDays * 86_400_000L
        val preds = allPreds.filter { p ->
            val leagueOk = filter.league == "All Leagues" || p.league.equals(filter.league, true)
            val marketOk = filter.market == "All Markets" || p.market.equals(filter.market, true)
            val riskOk = filter.risk == "All Risks" || p.riskLevel.equals(filter.risk, true)
            val dateOk = (p.createdAt?.toDate()?.time ?: System.currentTimeMillis()) >= cutoffMillis
            leagueOk && marketOk && riskOk && dateOk
        }
        val slips = allSlips.filter { s ->
            (s.createdAt?.toDate()?.time ?: System.currentTimeMillis()) >= cutoffMillis
        }

        val won = preds.count { it.outcome == "WON" }
        val lost = preds.count { it.outcome == "LOST" }
        val pending = preds.count { it.outcome == "PENDING" }
        val settled = won + lost
        val accuracy = if (settled > 0) won * 100.0 / settled else 0.0
        val briers = preds.mapNotNull { it.brierScore }
        val avgBrier = if (briers.isNotEmpty()) briers.average() else null

        val settledSlips = slips.filter { it.status in setOf("WON", "LOST", "VOID") }
        val totalStaked = settledSlips.sumOf { it.stake }
        val totalPnl = settledSlips.sumOf { it.actualProfitLoss ?: 0.0 }
        val roi = if (totalStaked > 0.0) (totalPnl / totalStaked) * 100.0 else 0.0
        val avgOdds = if (slips.isNotEmpty()) slips.map { it.combinedOdds }.average() else 0.0

        val byMarket = preds.groupBy { it.market }.map { (market, list) ->
            val w = list.count { it.outcome == "WON" }
            val l = list.count { it.outcome == "LOST" }
            val s = w + l
            MarketStats(market, list.size, w, l, if (s > 0) w * 100.0 / s else 0.0)
        }.sortedByDescending { it.accuracyPct }

        val byRisk = RiskLevel.entries.map { r ->
            val list = preds.filter { it.riskLevel.equals(r.name, true) }
            val w = list.count { it.outcome == "WON" }
            val s = list.count { it.outcome == "WON" || it.outcome == "LOST" }
            RiskStats(r, list.size, w, if (s > 0) w * 100.0 / s else 0.0)
        }

        val dayFmt = SimpleDateFormat("MM/dd", Locale.US)
        val slipByDay = settledSlips.groupBy { s ->
            dayFmt.format(s.createdAt?.toDate() ?: Date())
        }
        val predByDay = preds.filter { it.outcome == "WON" || it.outcome == "LOST" }.groupBy { p ->
            dayFmt.format(p.createdAt?.toDate() ?: Date())
        }
        val allDays = (slipByDay.keys + predByDay.keys).distinct().sorted().takeLast(7)
        val trend = allDays.map { day ->
            val dp = predByDay[day].orEmpty()
            val w = dp.count { it.outcome == "WON" }
            val acc = if (dp.isNotEmpty()) w * 100.0 / dp.size else 0.0
            val pnl = slipByDay[day].orEmpty().sumOf { it.actualProfitLoss ?: 0.0 }
            DailyPoint(day, acc, pnl)
        }

        return AnalyticsSummary(
            totalPredictions = preds.size,
            wonPredictions = won,
            lostPredictions = lost,
            pendingPredictions = pending,
            overallAccuracyPct = accuracy,
            brierScore = avgBrier,
            totalStaked = totalStaked,
            totalProfitLoss = totalPnl,
            roiPct = roi,
            averageOdds = avgOdds,
            bestMarket = byMarket.firstOrNull { it.won + it.lost > 0 }?.market,
            byMarket = byMarket,
            byRisk = byRisk,
            dailyTrend = trend,
        )
    }
}
