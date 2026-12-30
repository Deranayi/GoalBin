package com.example.domain

enum class MatchStatus(val label: String) {
    LIVE("Live"),
    UPCOMING("Upcoming"),
    COMPLETED("Completed"),
    POSTPONED("Postponed"),
}

enum class RiskLevel(val label: String) {
    LOW("Low"),
    MEDIUM("Medium"),
    HIGH("High");

    companion object {
        fun fromRaw(raw: String?): RiskLevel =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: MEDIUM
    }
}

enum class SlipCategory(val label: String, val maxSelections: Int) {
    SAFE("Safe Slip", 3),
    MEDIUM("Medium Risk", 3),
    HIGH_RISK("High Risk", 3),
    MANUAL("Manual Slip", 10);

    companion object {
        fun fromRaw(raw: String?): SlipCategory =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: MANUAL
    }
}

enum class OutcomeStatus(val label: String) {
    PENDING("Pending"),
    WON("Won"),
    LOST("Lost"),
    VOID("Void");

    companion object {
        fun fromRaw(raw: String?): OutcomeStatus =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: PENDING
    }
}

data class LeagueInfo(
    val id: String,
    val name: String,
    val country: String,
    val tsdbId: String,
    val espnSlug: String? = null,
    val openLigaShortcut: String? = null,
    val openLigaSeason: String? = null,
)

object SupportedLeagues {
    val ALL = listOf(
        LeagueInfo("ALL", "All Leagues", "Global", ""),
        LeagueInfo("EPL", "Premier League", "England", "4328", espnSlug = "eng.1"),
        LeagueInfo("LALIGA", "La Liga", "Spain", "4335", espnSlug = "esp.1"),
        LeagueInfo("SERIEA", "Serie A", "Italy", "4332", espnSlug = "ita.1"),
        LeagueInfo("BUNDESLIGA", "Bundesliga", "Germany", "4331", espnSlug = "ger.1", openLigaShortcut = "bl1", openLigaSeason = "2025"),
        LeagueInfo("LIGUE1", "Ligue 1", "France", "4334", espnSlug = "fra.1"),
        LeagueInfo("UCL", "Champions League", "Europe", "4480", espnSlug = "uefa.champions", openLigaShortcut = "cl", openLigaSeason = "2025"),
        LeagueInfo("UEL", "Europa League", "Europe", "4481", espnSlug = "uefa.europa"),
        LeagueInfo("UECL", "Conference League", "Europe", "5071", espnSlug = "uefa.europa.conf"),
    )

    val FETCHABLE = ALL.filter { it.espnSlug != null || it.tsdbId.isNotBlank() }

    fun findById(id: String): LeagueInfo? = ALL.firstOrNull { it.id == id }
    fun findByName(name: String): LeagueInfo? =
        ALL.firstOrNull { it.name.equals(name, ignoreCase = true) }
}

data class MatchItem(
    val id: String,
    val provider: String,
    val leagueId: String,
    val leagueName: String,
    val homeTeamId: String,
    val homeTeam: String,
    val awayTeamId: String,
    val awayTeam: String,
    val homeBadgeUrl: String? = null,
    val awayBadgeUrl: String? = null,
    val homeScore: Int? = null,
    val awayScore: Int? = null,
    val homeHalfScore: Int? = null,
    val awayHalfScore: Int? = null,
    val dateIso: String,
    val timeUtc: String?,
    val status: MatchStatus,
    val statusDetail: String = "",
    val venue: String? = null,
    val round: String? = null,
)

data class RecentMatchSummary(
    val date: String,
    val opponent: String,
    val isHome: Boolean,
    val goalsFor: Int,
    val goalsAgainst: Int,
    val resultChar: String, // W, D, L
)

data class TeamLastTenStats(
    val teamName: String,
    val matchesAnalyzed: Int,
    val wins: Int,
    val draws: Int,
    val losses: Int,
    val goalsScored: Int,
    val goalsConceded: Int,
    val avgGoalsScored: Double,
    val avgGoalsConceded: Double,
    val cleanSheets: Int,
    val failedToScore: Int,
    val bttsCount: Int,
    val over25Count: Int,
    val homeMatches: Int,
    val homeWins: Int,
    val homeGoalsFor: Double,
    val homeGoalsAgainst: Double,
    val awayMatches: Int,
    val awayWins: Int,
    val awayGoalsFor: Double,
    val awayGoalsAgainst: Double,
    val formString: String, // e.g., "WWDLW"
    val recentMatches: List<RecentMatchSummary>,
    // Optional granular stats (null = genuinely unavailable from free API)
    val firstHalfGoalsAvg: Double? = null,
    val secondHalfGoalsAvg: Double? = null,
    val avgShots: Double? = null,
    val avgShotsOnTarget: Double? = null,
    val avgShotsOffTarget: Double? = null,
    val avgShotsInsideBox: Double? = null,
    val bigChances: Double? = null,
    val avgXg: Double? = null,
    val avgXa: Double? = null,
    val avgTackles: Double? = null,
    val avgInterceptions: Double? = null,
    val avgClearances: Double? = null,
    val avgBlocks: Double? = null,
    val avgSaves: Double? = null,
    val avgFouls: Double? = null,
    val avgCornersFor: Double? = null,
    val avgCornersAgainst: Double? = null,
    val avgYellowCards: Double? = null,
    val avgRedCards: Double? = null,
    val leaguePosition: Int? = null,
    val leaguePoints: Int? = null,
) {
    val winPct: Double get() = if (matchesAnalyzed > 0) wins * 100.0 / matchesAnalyzed else 0.0
    val drawPct: Double get() = if (matchesAnalyzed > 0) draws * 100.0 / matchesAnalyzed else 0.0
    val lossPct: Double get() = if (matchesAnalyzed > 0) losses * 100.0 / matchesAnalyzed else 0.0
}

data class MatchLiveStatRow(
    val label: String,
    val homeValue: String,
    val awayValue: String,
    val homeFraction: Float,
    val available: Boolean = true,
)

data class StandingEntry(
    val rank: Int,
    val teamName: String,
    val played: Int,
    val win: Int,
    val draw: Int,
    val loss: Int,
    val goalsFor: Int,
    val goalsAgainst: Int,
    val points: Int,
)

data class MatchDetailedAnalysis(
    val match: MatchItem,
    val homeStats: TeamLastTenStats,
    val awayStats: TeamLastTenStats,
    val headToHead: List<RecentMatchSummary>,
    val liveStats: List<MatchLiveStatRow>,
    val dataSources: List<String>,
    val unavailableMetrics: List<String>,
    val fetchedAtMillis: Long,
)

data class MarketPrediction(
    val market: String,
    val pick: String,
    val probabilityPct: Double,
    val confidenceScore: Double,
    val riskLevel: RiskLevel,
    val fairOdds: Double,
    val bookmakerOdds: Double? = null,
    val expectedValue: Double? = null,
    val justification: String,
    val insufficientData: Boolean = false,
)

data class AiMatchReport(
    val matchId: String,
    val matchOverview: String,
    val tacticalAnalysis: String,
    val homeStrengths: List<String>,
    val homeWeaknesses: List<String>,
    val awayStrengths: List<String>,
    val awayWeaknesses: List<String>,
    val attackingDefensiveComparison: String,
    val statisticalTrends: List<String>,
    val expectedMatchScenario: String,
    val firstHalfSummary: String,
    val secondHalfSummary: String,
    val riskAssessment: String,
    val dataLimitationsNote: String,
    val markets: List<MarketPrediction>,
    val generatedAtMillis: Long,
    val modelUsed: String,
)

data class AutoSlipProposal(
    val category: SlipCategory,
    val title: String,
    val selections: List<SlipProposalLeg>,
    val combinedOdds: Double,
    val estimatedProbabilityPct: Double,
    val riskNote: String,
)

data class SlipProposalLeg(
    val matchId: String,
    val homeTeam: String,
    val awayTeam: String,
    val league: String,
    val market: String,
    val pick: String,
    val probabilityPct: Double,
    val fairOdds: Double,
    val reason: String,
)

data class ValueBetResult(
    val decimalOdds: Double,
    val impliedProbabilityPct: Double,
    val aiProbabilityPct: Double,
    val fairOdds: Double,
    val expectedValue: Double,
    val probabilityEdgePct: Double,
    val valueRating: String,
    val isPositiveValue: Boolean,
) {
    companion object {
        fun calculate(aiProbabilityPct: Double, decimalOdds: Double): ValueBetResult {
            val p = (aiProbabilityPct / 100.0).coerceIn(0.01, 0.99)
            val safeOdds = decimalOdds.coerceAtLeast(1.01)
            val implied = (1.0 / safeOdds) * 100.0
            val fair = 1.0 / p
            val ev = (p * safeOdds) - 1.0
            val edge = aiProbabilityPct - implied
            val rating = when {
                ev >= 0.15 -> "Strong Value"
                ev >= 0.06 -> "Good Value"
                ev >= 0.01 -> "Slight Edge"
                ev >= -0.05 -> "Fair Price"
                else -> "Negative EV"
            }
            return ValueBetResult(
                decimalOdds = safeOdds,
                impliedProbabilityPct = implied,
                aiProbabilityPct = aiProbabilityPct,
                fairOdds = fair,
                expectedValue = ev,
                probabilityEdgePct = edge,
                valueRating = rating,
                isPositiveValue = ev > 0.01,
            )
        }
    }
}

data class MarketStats(
    val market: String,
    val total: Int,
    val won: Int,
    val lost: Int,
    val accuracyPct: Double,
)

data class RiskStats(
    val risk: RiskLevel,
    val total: Int,
    val won: Int,
    val accuracyPct: Double,
)

data class DailyPoint(
    val label: String,
    val accuracyPct: Double,
    val profitLoss: Double,
)

data class AnalyticsSummary(
    val totalPredictions: Int,
    val wonPredictions: Int,
    val lostPredictions: Int,
    val pendingPredictions: Int,
    val overallAccuracyPct: Double,
    val brierScore: Double?,
    val totalStaked: Double,
    val totalProfitLoss: Double,
    val roiPct: Double,
    val averageOdds: Double,
    val bestMarket: String?,
    val byMarket: List<MarketStats>,
    val byRisk: List<RiskStats>,
    val dailyTrend: List<DailyPoint>,
)

val STANDARD_15_MARKETS = listOf(
    "Match Winner (1X2)",
    "Double Chance",
    "Over / Under Goals",
    "Both Teams To Score",
    "Team Total Goals",
    "Asian Handicap",
    "First-Half Goals",
    "Total Corners",
    "Team Corners",
    "Total Yellow Cards",
    "Team Cards",
    "Total Shots",
    "Shots on Target",
    "Clean Sheet",
    "Exact Score",
)
