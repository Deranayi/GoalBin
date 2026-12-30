package com.example.data.repository

import android.util.Log
import com.example.data.ai.GeminiAnalysisService
import com.example.data.local.CachedAiAnalysisEntity
import com.example.data.local.CachedMatchEntity
import com.example.data.local.MatchCacheDao
import com.example.data.remote.EspnSoccerProvider
import com.example.data.remote.FootballDataProvider
import com.example.data.remote.OpenLigaDbProvider
import com.example.data.remote.TheSportsDbProvider
import com.example.domain.AiMatchReport
import com.example.domain.LeagueInfo
import com.example.domain.MatchDetailedAnalysis
import com.example.domain.MatchItem
import com.example.domain.MatchLiveStatRow
import com.example.domain.MatchStatus
import com.example.domain.RecentMatchSummary
import com.example.domain.StandingEntry
import com.example.domain.SupportedLeagues
import com.example.domain.TeamLastTenStats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

private const val REPO_TAG = "FootballRepository"

class FootballRepository(
    private val cacheDao: MatchCacheDao,
    private val espnProvider: FootballDataProvider = EspnSoccerProvider(),
    private val openLigaProvider: FootballDataProvider = OpenLigaDbProvider(),
    private val tsdbProvider: FootballDataProvider = TheSportsDbProvider(),
    private val aiService: GeminiAnalysisService = GeminiAnalysisService(),
) {
    fun observeCachedMatches(): Flow<List<MatchItem>> =
        cacheDao.observeAllMatches().map { list -> list.map { it.toDomain() } }

    fun observeCachedReports(): Flow<Map<String, AiMatchReport>> =
        cacheDao.observeAllAiAnalyses().map { rows ->
            rows.mapNotNull { row ->
                aiService.reportFromJson(row.reportJson)?.let { row.matchId to it }
            }.toMap()
        }

    suspend fun refreshAllLeagues(selectedLeagues: List<LeagueInfo> = SupportedLeagues.FETCHABLE): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                val errors = java.util.Collections.synchronizedList(mutableListOf<String>())
                val allMatches = coroutineScope {
                    selectedLeagues.map { league ->
                        async {
                            val espn = runCatching {
                                espnProvider.fetchLeagueMatches(league)
                            }.onFailure { e ->
                                val msg = "${league.id}/ESPN: ${e.message ?: e.javaClass.simpleName}"
                                Log.w(REPO_TAG, msg)
                                errors.add(msg)
                            }.getOrDefault(emptyList())

                            if (espn.isNotEmpty()) {
                                return@async espn
                            }

                            // Fallback 1: OpenLigaDB (for supported shortcuts)
                            val ol = if (league.openLigaShortcut != null) {
                                runCatching {
                                    openLigaProvider.fetchLeagueMatches(league)
                                }.onFailure { e ->
                                    val msg = "${league.id}/OpenLigaDB: ${e.message ?: e.javaClass.simpleName}"
                                    Log.w(REPO_TAG, msg)
                                    errors.add(msg)
                                }.getOrDefault(emptyList())
                            } else {
                                emptyList()
                            }

                            if (ol.isNotEmpty()) {
                                return@async ol
                            }

                            // Fallback 2: TheSportsDB
                            runCatching {
                                tsdbProvider.fetchLeagueMatches(league)
                            }.onFailure { e ->
                                val msg = "${league.id}/TSDB: ${e.message ?: e.javaClass.simpleName}"
                                Log.w(REPO_TAG, msg)
                                errors.add(msg)
                            }.getOrDefault(emptyList())
                        }
                    }.awaitAll().flatten()
                }
                val unique = allMatches.distinctBy { it.id }
                if (unique.isNotEmpty()) {
                    val now = System.currentTimeMillis()
                    cacheDao.upsertMatches(unique.map { it.toEntity(now) })
                } else if (errors.isNotEmpty()) {
                    val sample = errors.take(2).joinToString(" | ")
                    throw java.io.IOException("Unable to load fixtures ($sample)")
                }
                unique.size
            }
        }

    suspend fun getMatchAnalysis(match: MatchItem): MatchDetailedAnalysis = withContext(Dispatchers.IO) {
        val league = SupportedLeagues.findById(match.leagueId)
            ?: SupportedLeagues.findByName(match.leagueName)
            ?: SupportedLeagues.FETCHABLE.first()

        // Route team form, standings, and event stats to the provider that owns the fixture (with fallbacks)
        val (homeRecentRaw, awayRecentRaw, standings, eventStats) = coroutineScope {
            val h = async {
                when {
                    match.homeTeamId.startsWith("espn_team_") -> espnProvider.fetchTeamRecentMatches(match.homeTeamId, league)
                    match.homeTeamId.startsWith("ol_") -> emptyList()
                    else -> tsdbProvider.fetchTeamRecentMatches(match.homeTeamId, league)
                }
            }
            val a = async {
                when {
                    match.awayTeamId.startsWith("espn_team_") -> espnProvider.fetchTeamRecentMatches(match.awayTeamId, league)
                    match.awayTeamId.startsWith("ol_") -> emptyList()
                    else -> tsdbProvider.fetchTeamRecentMatches(match.awayTeamId, league)
                }
            }
            val st = async {
                espnProvider.fetchLeagueStandings(league).ifEmpty {
                    tsdbProvider.fetchLeagueStandings(league)
                }
            }
            val ev = async {
                when {
                    match.id.startsWith("espn_") -> espnProvider.fetchEventStats(match.id, league)
                    match.id.startsWith("ol_") -> emptyList()
                    else -> tsdbProvider.fetchEventStats(match.id, league)
                }
            }
            AnalysisFetchBundle(h.await(), a.await(), st.await(), ev.await())
        }

        // Also supplement from cached completed league matches if provider returns fewer than 10
        val cachedLeagueCompleted = cacheDao.getMatchesByLeague(match.leagueId)
            .map { it.toDomain() }
            .filter { it.status == MatchStatus.COMPLETED && it.homeScore != null && it.awayScore != null }

        val homeMatches = (homeRecentRaw + cachedLeagueCompleted.filter {
            it.homeTeam.equals(match.homeTeam, true) || it.awayTeam.equals(match.homeTeam, true)
        }).distinctBy { it.id }
            .filter { it.status == MatchStatus.COMPLETED && it.homeScore != null && it.awayScore != null }
            .sortedByDescending { it.dateIso }
            .take(10)

        val awayMatches = (awayRecentRaw + cachedLeagueCompleted.filter {
            it.homeTeam.equals(match.awayTeam, true) || it.awayTeam.equals(match.awayTeam, true)
        }).distinctBy { it.id }
            .filter { it.status == MatchStatus.COMPLETED && it.homeScore != null && it.awayScore != null }
            .sortedByDescending { it.dateIso }
            .take(10)

        val homeStanding = standings.firstOrNull {
            it.teamName.contains(match.homeTeam, true) || match.homeTeam.contains(it.teamName, true)
        }
        val awayStanding = standings.firstOrNull {
            it.teamName.contains(match.awayTeam, true) || match.awayTeam.contains(it.teamName, true)
        }

        val homeStats = computeLastTenStats(match.homeTeam, homeMatches, homeStanding)
        val awayStats = computeLastTenStats(match.awayTeam, awayMatches, awayStanding)

        val h2h = (homeRecentRaw + awayRecentRaw + cachedLeagueCompleted)
            .distinctBy { it.id }
            .filter {
                it.status == MatchStatus.COMPLETED && it.homeScore != null && it.awayScore != null &&
                    ((it.homeTeam.equals(match.homeTeam, true) && it.awayTeam.equals(match.awayTeam, true)) ||
                        (it.homeTeam.equals(match.awayTeam, true) && it.awayTeam.equals(match.homeTeam, true)))
            }
            .sortedByDescending { it.dateIso }
            .take(6)
            .map { m ->
                val isHome = m.homeTeam.equals(match.homeTeam, true)
                val gf = if (isHome) m.homeScore!! else m.awayScore!!
                val ga = if (isHome) m.awayScore!! else m.homeScore!!
                RecentMatchSummary(
                    date = m.dateIso,
                    opponent = match.awayTeam,
                    isHome = isHome,
                    goalsFor = gf,
                    goalsAgainst = ga,
                    resultChar = when {
                        gf > ga -> "W"
                        gf == ga -> "D"
                        else -> "L"
                    },
                )
            }

        val sources = buildList {
            add(match.provider)
            if (homeRecentRaw.isNotEmpty() || awayRecentRaw.isNotEmpty()) add("${match.provider} Team Schedule")
            if (standings.isNotEmpty()) add("ESPN Standings")
            if (eventStats.isNotEmpty()) add("${match.provider} Match Boxscore")
        }.distinct()

        val unavailable = buildList {
            add("Expected Goals (xG) & Expected Assists (xA)")
            add("Shots inside box & Big Chances")
            add("Tackles, Interceptions, Clearances & Blocks")
            if (eventStats.none { it.label.contains("Corner", true) }) {
                add("Average Corners (1H / 2H splits)")
            }
            if (eventStats.none { it.label.contains("Card", true) }) {
                add("Yellow/Red Cards & Referee Stats")
            }
            add("Injuries, Suspensions & Probable Lineups")
            add("Live Bookmaker Odds (enter manually in Value Detector)")
            add("Weather Conditions")
        }

        MatchDetailedAnalysis(
            match = match,
            homeStats = homeStats,
            awayStats = awayStats,
            headToHead = h2h,
            liveStats = eventStats,
            dataSources = sources,
            unavailableMetrics = unavailable,
            fetchedAtMillis = System.currentTimeMillis(),
        )
    }

    suspend fun getOrGenerateAiReport(
        analysis: MatchDetailedAnalysis,
        forceRefresh: Boolean = false,
    ): AiMatchReport = withContext(Dispatchers.IO) {
        if (!forceRefresh) {
            val cached = cacheDao.getAiAnalysis(analysis.match.id)
            if (cached != null) {
                val parsed = aiService.reportFromJson(cached.reportJson)
                if (parsed != null) return@withContext parsed
            }
        }
        val report = aiService.analyzeMatch(analysis)
        val json = aiService.reportToJson(report)
        cacheDao.upsertAiAnalysis(
            CachedAiAnalysisEntity(
                matchId = analysis.match.id,
                reportJson = json,
                modelUsed = report.modelUsed,
                generatedAtMillis = report.generatedAtMillis,
            )
        )
        report
    }

    suspend fun getCachedAiReport(matchId: String): AiMatchReport? = withContext(Dispatchers.IO) {
        cacheDao.getAiAnalysis(matchId)?.let { aiService.reportFromJson(it.reportJson) }
    }

    suspend fun clearAllCache() = withContext(Dispatchers.IO) {
        cacheDao.clearMatches()
        cacheDao.clearTeamForms()
        cacheDao.clearAiAnalyses()
        cacheDao.clearStandings()
    }

    private fun computeLastTenStats(
        teamName: String,
        matches: List<MatchItem>,
        standing: StandingEntry?,
    ): TeamLastTenStats {
        var wins = 0
        var draws = 0
        var losses = 0
        var gfTotal = 0
        var gaTotal = 0
        var cleanSheets = 0
        var failedToScore = 0
        var btts = 0
        var over25 = 0
        var homeCount = 0
        var homeWins = 0
        var homeGf = 0
        var homeGa = 0
        var awayCount = 0
        var awayWins = 0
        var awayGf = 0
        var awayGa = 0
        val summaries = mutableListOf<RecentMatchSummary>()

        for (m in matches) {
            val isHome = m.homeTeam.equals(teamName, true)
            val gf = (if (isHome) m.homeScore else m.awayScore) ?: continue
            val ga = (if (isHome) m.awayScore else m.homeScore) ?: continue
            gfTotal += gf
            gaTotal += ga
            if (ga == 0) cleanSheets++
            if (gf == 0) failedToScore++
            if (gf > 0 && ga > 0) btts++
            if (gf + ga >= 3) over25++
            val res = when {
                gf > ga -> { wins++; "W" }
                gf == ga -> { draws++; "D" }
                else -> { losses++; "L" }
            }
            if (isHome) {
                homeCount++
                if (res == "W") homeWins++
                homeGf += gf
                homeGa += ga
            } else {
                awayCount++
                if (res == "W") awayWins++
                awayGf += gf
                awayGa += ga
            }
            summaries.add(
                RecentMatchSummary(
                    date = m.dateIso,
                    opponent = if (isHome) m.awayTeam else m.homeTeam,
                    isHome = isHome,
                    goalsFor = gf,
                    goalsAgainst = ga,
                    resultChar = res,
                )
            )
        }
        val n = summaries.size
        return TeamLastTenStats(
            teamName = teamName,
            matchesAnalyzed = n,
            wins = wins,
            draws = draws,
            losses = losses,
            goalsScored = gfTotal,
            goalsConceded = gaTotal,
            avgGoalsScored = if (n > 0) gfTotal.toDouble() / n else 0.0,
            avgGoalsConceded = if (n > 0) gaTotal.toDouble() / n else 0.0,
            cleanSheets = cleanSheets,
            failedToScore = failedToScore,
            bttsCount = btts,
            over25Count = over25,
            homeMatches = homeCount,
            homeWins = homeWins,
            homeGoalsFor = if (homeCount > 0) homeGf.toDouble() / homeCount else 0.0,
            homeGoalsAgainst = if (homeCount > 0) homeGa.toDouble() / homeCount else 0.0,
            awayMatches = awayCount,
            awayWins = awayWins,
            awayGoalsFor = if (awayCount > 0) awayGf.toDouble() / awayCount else 0.0,
            awayGoalsAgainst = if (awayCount > 0) awayGa.toDouble() / awayCount else 0.0,
            formString = summaries.take(5).joinToString("") { it.resultChar },
            recentMatches = summaries,
            leaguePosition = standing?.rank,
            leaguePoints = standing?.points,
        )
    }

    private data class AnalysisFetchBundle(
        val homeRecent: List<MatchItem>,
        val awayRecent: List<MatchItem>,
        val standings: List<StandingEntry>,
        val eventStats: List<MatchLiveStatRow>,
    )

    private fun CachedMatchEntity.toDomain() = MatchItem(
        id = id,
        provider = provider,
        leagueId = leagueId,
        leagueName = leagueName,
        homeTeamId = homeTeamId,
        homeTeam = homeTeam,
        awayTeamId = awayTeamId,
        awayTeam = awayTeam,
        homeBadgeUrl = homeBadgeUrl,
        awayBadgeUrl = awayBadgeUrl,
        homeScore = homeScore,
        awayScore = awayScore,
        homeHalfScore = homeHalfScore,
        awayHalfScore = awayHalfScore,
        dateIso = dateIso,
        timeUtc = timeUtc,
        status = MatchStatus.entries.firstOrNull { it.name == status } ?: MatchStatus.UPCOMING,
        statusDetail = statusDetail,
        venue = venue,
        round = round,
    )

    private fun MatchItem.toEntity(now: Long) = CachedMatchEntity(
        id = id,
        provider = provider,
        leagueId = leagueId,
        leagueName = leagueName,
        homeTeamId = homeTeamId,
        homeTeam = homeTeam,
        awayTeamId = awayTeamId,
        awayTeam = awayTeam,
        homeBadgeUrl = homeBadgeUrl,
        awayBadgeUrl = awayBadgeUrl,
        homeScore = homeScore,
        awayScore = awayScore,
        homeHalfScore = homeHalfScore,
        awayHalfScore = awayHalfScore,
        dateIso = dateIso,
        timeUtc = timeUtc,
        status = status.name,
        statusDetail = statusDetail,
        venue = venue,
        round = round,
        cachedAtMillis = now,
    )
}
