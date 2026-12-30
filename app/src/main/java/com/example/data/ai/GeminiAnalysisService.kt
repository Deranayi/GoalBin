package com.example.data.ai

import android.util.Log
import com.example.domain.AiMatchReport
import com.example.domain.AutoSlipProposal
import com.example.domain.MarketPrediction
import com.example.domain.MatchDetailedAnalysis
import com.example.domain.RiskLevel
import com.example.domain.STANDARD_15_MARKETS
import com.example.domain.SlipCategory
import com.example.domain.SlipProposalLeg
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "GeminiAnalysisService"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable", "overloaded", "high demand", "resource exhausted",
    "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
)

class GeminiAnalysisService {

    private val matchReportSchema = Schema.obj(
        properties = mapOf(
            "matchOverview" to Schema.string(description = "Concise match intelligence summary grounded only in provided stats"),
            "tacticalAnalysis" to Schema.string(description = "Tactical matchup analysis"),
            "homeStrengths" to Schema.array(items = Schema.string()),
            "homeWeaknesses" to Schema.array(items = Schema.string()),
            "awayStrengths" to Schema.array(items = Schema.string()),
            "awayWeaknesses" to Schema.array(items = Schema.string()),
            "attackingDefensiveComparison" to Schema.string(),
            "statisticalTrends" to Schema.array(items = Schema.string()),
            "expectedMatchScenario" to Schema.string(),
            "firstHalfSummary" to Schema.string(),
            "secondHalfSummary" to Schema.string(),
            "riskAssessment" to Schema.string(),
            "dataLimitationsNote" to Schema.string(description = "Explicitly list missing stats like xG, corners, cards, injuries, odds"),
            "markets" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "market" to Schema.string(),
                        "pick" to Schema.string(),
                        "probabilityPct" to Schema.double(description = "0 to 100"),
                        "confidenceScore" to Schema.double(description = "0 to 100"),
                        "riskLevel" to Schema.enumeration(values = listOf("LOW", "MEDIUM", "HIGH")),
                        "fairOdds" to Schema.double(description = "Decimal fair odds >= 1.01"),
                        "justification" to Schema.string(),
                        "insufficientData" to Schema.boolean(),
                    )
                )
            )
        )
    )

    private val systemPrompt = content {
        text(
            "You are PitchIQ, an elite quantitative football data analyst. " +
                "Analyze ONLY the actual retrieved statistical JSON supplied by the user. " +
                "NEVER fabricate live scores, bookmaker odds, injuries, lineups, xG, xA, referee card stats, or corners that are marked unavailable. " +
                "Whenever a market depends on missing stats (such as corners, cards, shots, or first-half splits when unavailable), set insufficientData=true, lower confidenceScore below 45, and state clearly in justification that the free API feed did not provide that metric. " +
                "Never describe any prediction as guaranteed. Output raw valid JSON strictly conforming to the schema."
        )
    }

    private fun reportConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = matchReportSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryReportModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = reportConfig(ThinkingLevel.LOW),
            systemInstruction = systemPrompt,
        )
    }

    private val fallbackReportModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = reportConfig(ThinkingLevel.MINIMAL),
            systemInstruction = systemPrompt,
        )
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun runReportWithFallback(
        prompt: String,
    ): Pair<String, String> {
        try {
            val text = withTimeout(PRIMARY_TIMEOUT_MS) {
                collectStream(primaryReportModel, prompt)
            }
            return text to PRIMARY_MODEL
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; falling back to $FALLBACK_MODEL", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back to $FALLBACK_MODEL", e)
        }
        val text = withTimeout(FALLBACK_TIMEOUT_MS) {
            collectStream(fallbackReportModel, prompt)
        }
        return text to FALLBACK_MODEL
    }

    private suspend fun collectStream(model: GenerativeModel, prompt: String): String {
        val sb = StringBuilder()
        model.generateContentStream(prompt).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) {
                sb.append(delta)
            }
        }
        return sb.toString()
    }

    suspend fun analyzeMatch(analysis: MatchDetailedAnalysis): AiMatchReport {
        val payloadJson = buildMatchInputJson(analysis)
        val prompt = """
            Analyze this football fixture using ONLY the retrieved JSON stats below and generate predictions for ALL 15 markets:
            ${STANDARD_15_MARKETS.joinToString(", ")}

            Input Data JSON:
            $payloadJson
        """.trimIndent()

        val (rawJson, modelUsed) = runReportWithFallback(prompt)
        if (rawJson.isBlank()) {
            throw IllegalStateException("Gemini returned an empty response.")
        }
        return parseReportJson(analysis.match.id, rawJson, modelUsed)
    }

    fun generateAutoSlipsFromReports(
        reports: List<Pair<MatchDetailedAnalysis, AiMatchReport>>,
    ): List<AutoSlipProposal> {
        val eligible = reports.distinctBy { it.first.match.id }
        if (eligible.isEmpty()) return emptyList()

        val safeLegs = mutableListOf<SlipProposalLeg>()
        val mediumLegs = mutableListOf<SlipProposalLeg>()
        val highLegs = mutableListOf<SlipProposalLeg>()

        for ((analysis, report) in eligible) {
            val match = analysis.match
            val validMarkets = report.markets.filter { !it.insufficientData && it.probabilityPct > 0 }

            // Safe: highest probability (>= 60%), low risk
            validMarkets
                .filter { it.probabilityPct >= 60.0 && it.riskLevel == RiskLevel.LOW }
                .maxByOrNull { it.probabilityPct }
                ?.let { m ->
                    safeLegs.add(
                        SlipProposalLeg(
                            matchId = match.id,
                            homeTeam = match.homeTeam,
                            awayTeam = match.awayTeam,
                            league = match.leagueName,
                            market = m.market,
                            pick = m.pick,
                            probabilityPct = m.probabilityPct,
                            fairOdds = m.fairOdds,
                            reason = m.justification,
                        )
                    )
                }

            // Medium: balanced 45-68%
            validMarkets
                .filter { it.probabilityPct in 45.0..68.0 && it.riskLevel != RiskLevel.HIGH }
                .maxByOrNull { it.confidenceScore }
                ?.let { m ->
                    mediumLegs.add(
                        SlipProposalLeg(
                            matchId = match.id,
                            homeTeam = match.homeTeam,
                            awayTeam = match.awayTeam,
                            league = match.leagueName,
                            market = m.market,
                            pick = m.pick,
                            probabilityPct = m.probabilityPct,
                            fairOdds = m.fairOdds,
                            reason = m.justification,
                        )
                    )
                }

            // High Risk: higher upside (<= 48% probability or HIGH risk)
            validMarkets
                .filter { it.probabilityPct in 15.0..48.0 || it.riskLevel == RiskLevel.HIGH }
                .maxByOrNull { it.fairOdds }
                ?.let { m ->
                    highLegs.add(
                        SlipProposalLeg(
                            matchId = match.id,
                            homeTeam = match.homeTeam,
                            awayTeam = match.awayTeam,
                            league = match.leagueName,
                            market = m.market,
                            pick = m.pick,
                            probabilityPct = m.probabilityPct,
                            fairOdds = m.fairOdds,
                            reason = m.justification,
                        )
                    )
                }
        }

        val proposals = mutableListOf<AutoSlipProposal>()

        val safeTop = safeLegs.sortedByDescending { it.probabilityPct }.take(3)
        if (safeTop.isNotEmpty()) {
            proposals.add(
                buildProposal(
                    SlipCategory.SAFE,
                    "Safe Slip (${safeTop.size} Pick${if (safeTop.size == 1) "" else "s"})",
                    safeTop,
                    "Prioritizes high-probability, low-variance markets supported by retrieved form. No outcome is guaranteed."
                )
            )
        }

        val medTop = mediumLegs.sortedByDescending { it.probabilityPct }.take(3)
        if (medTop.isNotEmpty()) {
            proposals.add(
                buildProposal(
                    SlipCategory.MEDIUM,
                    "Medium Risk (${medTop.size} Pick${if (medTop.size == 1) "" else "s"})",
                    medTop,
                    "Balances risk and fair-odds return across statistically backed markets. Review bookmaker odds for EV."
                )
            )
        }

        val highTop = highLegs.sortedByDescending { it.fairOdds }.take(3)
        if (highTop.isNotEmpty()) {
            proposals.add(
                buildProposal(
                    SlipCategory.HIGH_RISK,
                    "High Risk (${highTop.size} Pick${if (highTop.size == 1) "" else "s"})",
                    highTop,
                    "Aggressive upside picks with elevated variance. Use strict bankroll discipline; outcomes are never guaranteed."
                )
            )
        }

        return proposals
    }

    private fun buildProposal(
        category: SlipCategory,
        title: String,
        legs: List<SlipProposalLeg>,
        note: String,
    ): AutoSlipProposal {
        val combinedOdds = legs.fold(1.0) { acc, leg -> acc * leg.fairOdds.coerceAtLeast(1.01) }
        val combinedProb = legs.fold(1.0) { acc, leg -> acc * (leg.probabilityPct / 100.0) } * 100.0
        return AutoSlipProposal(
            category = category,
            title = title,
            selections = legs,
            combinedOdds = combinedOdds,
            estimatedProbabilityPct = combinedProb,
            riskNote = note,
        )
    }

    private fun buildMatchInputJson(a: MatchDetailedAnalysis): String {
        val m = a.match
        val h = a.homeStats
        val aw = a.awayStats

        fun statsObj(s: com.example.domain.TeamLastTenStats) = JSONObject().apply {
            put("team", s.teamName)
            put("matchesAnalyzed", s.matchesAnalyzed)
            put("wins", s.wins)
            put("draws", s.draws)
            put("losses", s.losses)
            put("goalsScored", s.goalsScored)
            put("goalsConceded", s.goalsConceded)
            put("avgGoalsScored", "%.2f".format(s.avgGoalsScored))
            put("avgGoalsConceded", "%.2f".format(s.avgGoalsConceded))
            put("cleanSheets", s.cleanSheets)
            put("failedToScore", s.failedToScore)
            put("bttsCount", s.bttsCount)
            put("over25Count", s.over25Count)
            put("homeWinRate", if (s.homeMatches > 0) "%.1f%%".format(s.homeWins * 100.0 / s.homeMatches) else "unavailable")
            put("awayWinRate", if (s.awayMatches > 0) "%.1f%%".format(s.awayWins * 100.0 / s.awayMatches) else "unavailable")
            put("form", s.formString.ifBlank { "unavailable" })
            put("leaguePosition", s.leaguePosition ?: "unavailable")
            put("leaguePoints", s.leaguePoints ?: "unavailable")
            put("xG", s.avgXg ?: "unavailable")
            put("xA", s.avgXa ?: "unavailable")
            put("avgShots", s.avgShots ?: "unavailable")
            put("avgShotsOnTarget", s.avgShotsOnTarget ?: "unavailable")
            put("avgCornersFor", s.avgCornersFor ?: "unavailable")
            put("avgYellowCards", s.avgYellowCards ?: "unavailable")
            put("tackles", s.avgTackles ?: "unavailable")
            put("interceptions", s.avgInterceptions ?: "unavailable")
        }

        val h2hArr = JSONArray()
        a.headToHead.take(6).forEach { r ->
            h2hArr.put("${r.date}: ${if (r.isHome) m.homeTeam else r.opponent} ${r.goalsFor}-${r.goalsAgainst} ${if (r.isHome) r.opponent else m.homeTeam}")
        }

        val liveStatsArr = JSONArray()
        a.liveStats.forEach { st ->
            liveStatsArr.put(JSONObject().apply {
                put("stat", st.label)
                put("home", st.homeValue)
                put("away", st.awayValue)
            })
        }

        return JSONObject().apply {
            put("match", JSONObject().apply {
                put("league", m.leagueName)
                put("homeTeam", m.homeTeam)
                put("awayTeam", m.awayTeam)
                put("date", m.dateIso)
                put("timeUtc", m.timeUtc ?: "unavailable")
                put("venue", m.venue ?: "unavailable")
                put("status", m.status.label)
                put("score", if (m.homeScore != null && m.awayScore != null) "${m.homeScore}-${m.awayScore}" else "unplayed")
            })
            put("homeLast10", statsObj(h))
            put("awayLast10", statsObj(aw))
            put("headToHead", h2hArr)
            put("matchBoxscoreStats", liveStatsArr)
            put("dataSources", JSONArray(a.dataSources))
            put("unavailableMetrics", JSONArray(a.unavailableMetrics))
            put("bookmakerOdds", "unavailable (user may supply manually)")
        }.toString()
    }

    private fun parseReportJson(matchId: String, raw: String, modelUsed: String): AiMatchReport {
        val obj = JSONObject(raw)
        fun strList(key: String): List<String> {
            val arr = obj.optJSONArray(key) ?: return emptyList()
            return (0 until arr.length()).mapNotNull { arr.optString(it).takeIf(String::isNotBlank) }
        }

        val marketsJson = obj.optJSONArray("markets") ?: JSONArray()
        val markets = (0 until marketsJson.length()).mapNotNull { idx ->
            val m = marketsJson.optJSONObject(idx) ?: return@mapNotNull null
            val prob = m.optDouble("probabilityPct", 50.0).coerceIn(1.0, 99.0)
            val fair = m.optDouble("fairOdds", 100.0 / prob).coerceIn(1.01, 250.0)
            MarketPrediction(
                market = m.optString("market", "Market ${idx + 1}"),
                pick = m.optString("pick", "N/A"),
                probabilityPct = prob,
                confidenceScore = m.optDouble("confidenceScore", 40.0).coerceIn(0.0, 100.0),
                riskLevel = RiskLevel.fromRaw(m.optString("riskLevel")),
                fairOdds = fair,
                justification = m.optString("justification", "No detailed justification returned."),
                insufficientData = m.optBoolean("insufficientData", false),
            )
        }

        return AiMatchReport(
            matchId = matchId,
            matchOverview = obj.optString("matchOverview", ""),
            tacticalAnalysis = obj.optString("tacticalAnalysis", ""),
            homeStrengths = strList("homeStrengths"),
            homeWeaknesses = strList("homeWeaknesses"),
            awayStrengths = strList("awayStrengths"),
            awayWeaknesses = strList("awayWeaknesses"),
            attackingDefensiveComparison = obj.optString("attackingDefensiveComparison", ""),
            statisticalTrends = strList("statisticalTrends"),
            expectedMatchScenario = obj.optString("expectedMatchScenario", ""),
            firstHalfSummary = obj.optString("firstHalfSummary", ""),
            secondHalfSummary = obj.optString("secondHalfSummary", ""),
            riskAssessment = obj.optString("riskAssessment", ""),
            dataLimitationsNote = obj.optString("dataLimitationsNote", ""),
            markets = markets,
            generatedAtMillis = System.currentTimeMillis(),
            modelUsed = modelUsed,
        )
    }

    // Serialization helpers for Room caching
    fun reportToJson(report: AiMatchReport): String = JSONObject().apply {
        put("matchId", report.matchId)
        put("matchOverview", report.matchOverview)
        put("tacticalAnalysis", report.tacticalAnalysis)
        put("homeStrengths", JSONArray(report.homeStrengths))
        put("homeWeaknesses", JSONArray(report.homeWeaknesses))
        put("awayStrengths", JSONArray(report.awayStrengths))
        put("awayWeaknesses", JSONArray(report.awayWeaknesses))
        put("attackingDefensiveComparison", report.attackingDefensiveComparison)
        put("statisticalTrends", JSONArray(report.statisticalTrends))
        put("expectedMatchScenario", report.expectedMatchScenario)
        put("firstHalfSummary", report.firstHalfSummary)
        put("secondHalfSummary", report.secondHalfSummary)
        put("riskAssessment", report.riskAssessment)
        put("dataLimitationsNote", report.dataLimitationsNote)
        put("generatedAtMillis", report.generatedAtMillis)
        put("modelUsed", report.modelUsed)
        val arr = JSONArray()
        report.markets.forEach { m ->
            arr.put(JSONObject().apply {
                put("market", m.market)
                put("pick", m.pick)
                put("probabilityPct", m.probabilityPct)
                put("confidenceScore", m.confidenceScore)
                put("riskLevel", m.riskLevel.name)
                put("fairOdds", m.fairOdds)
                put("justification", m.justification)
                put("insufficientData", m.insufficientData)
            })
        }
        put("markets", arr)
    }.toString()

    fun reportFromJson(raw: String): AiMatchReport? = runCatching {
        val obj = JSONObject(raw)
        val parsed = parseReportJson(
            matchId = obj.optString("matchId"),
            raw = raw,
            modelUsed = obj.optString("modelUsed", PRIMARY_MODEL),
        )
        parsed.copy(generatedAtMillis = obj.optLong("generatedAtMillis", System.currentTimeMillis()))
    }.getOrNull()
}
