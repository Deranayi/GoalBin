package com.example.data.local

import com.example.data.firestore.BetSlipDoc
import com.example.data.firestore.SavedPredictionDoc
import com.example.data.firestore.SelectionItemDoc
import com.google.firebase.Timestamp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.Date
import java.util.UUID
import kotlin.math.pow

/**
 * Device-local repository for Guest Mode backed by Room.
 * Never touches Firebase Auth or Firestore, keeping cloud collections strictly Google-Sign-In gated.
 */
class GuestLocalRepository(
    private val dao: GuestDataDao,
) {
    fun observeBetSlips(): Flow<List<BetSlipDoc>> =
        dao.observeBetSlips().map { rows -> rows.map { it.toDoc() } }

    fun observePredictions(): Flow<List<SavedPredictionDoc>> =
        dao.observePredictions().map { rows -> rows.map { it.toDoc() } }

    suspend fun createBetSlip(
        title: String,
        category: String,
        stake: Double,
        selections: List<SelectionItemDoc>,
        estimatedProbability: Double,
        notes: String? = null,
    ): Result<Unit> = runCatching {
        val bounded = selections.take(10)
        val combinedOdds = bounded
            .fold(1.0) { acc, item -> acc * item.odds.coerceAtLeast(1.01) }
            .coerceIn(1.0, 100000.0)
        val safeStake = stake.coerceIn(0.0, 1_000_000.0)
        val potentialReturn = (safeStake * combinedOdds).coerceIn(0.0, 100_000_000.0)
        val now = System.currentTimeMillis()
        dao.upsertBetSlip(
            LocalBetSlipEntity(
                id = "guest_slip_${UUID.randomUUID().toString().take(8)}",
                title = title.trim().ifBlank { "Bet Slip" }.take(100),
                category = category.takeIf { it in setOf("SAFE", "MEDIUM", "HIGH_RISK", "MANUAL") } ?: "MANUAL",
                stake = safeStake,
                combinedOdds = combinedOdds,
                estimatedProbability = estimatedProbability.coerceIn(0.0, 100.0),
                potentialReturn = potentialReturn,
                actualProfitLoss = null,
                status = "PENDING",
                notes = notes?.trim()?.take(500),
                selectionsJson = selectionsToJson(bounded),
                createdAtMillis = now,
                updatedAtMillis = now,
            )
        )
    }

    suspend fun settleBetSlip(
        slip: BetSlipDoc,
        newStatus: String,
    ): Result<Unit> = runCatching {
        require(slip.status == "PENDING") { "Settled slips cannot be modified" }
        val validStatus = newStatus.takeIf { it in setOf("WON", "LOST", "VOID") }
            ?: throw IllegalArgumentException("Invalid status: $newStatus")
        val pnl = when (validStatus) {
            "WON" -> slip.potentialReturn - slip.stake
            "LOST" -> -slip.stake
            else -> 0.0
        }
        val now = System.currentTimeMillis()
        val updatedSelections = slip.selections.take(10).map { it.copy(status = validStatus) }
        dao.upsertBetSlip(
            LocalBetSlipEntity(
                id = slip.id,
                title = slip.title,
                category = slip.category,
                stake = slip.stake,
                combinedOdds = slip.combinedOdds,
                estimatedProbability = slip.estimatedProbability,
                potentialReturn = slip.potentialReturn,
                actualProfitLoss = pnl,
                status = validStatus,
                notes = slip.notes,
                selectionsJson = selectionsToJson(updatedSelections),
                createdAtMillis = slip.createdAt?.toDate()?.time ?: now,
                updatedAtMillis = now,
            )
        )
    }

    suspend fun deleteBetSlip(slipId: String): Result<Unit> = runCatching {
        dao.deleteBetSlip(slipId)
    }

    suspend fun savePrediction(
        matchId: String,
        homeTeam: String,
        awayTeam: String,
        league: String,
        kickoffDate: String,
        market: String,
        pick: String,
        probabilityPct: Double,
        confidenceScore: Double,
        riskLevel: String,
        fairOdds: Double,
        bookmakerOdds: Double?,
        expectedValue: Double?,
        justification: String,
    ): Result<Unit> = runCatching {
        val safeId = "${matchId}_${market}_${pick}"
            .replace(Regex("[^a-zA-Z0-9_-]"), "_")
            .take(120)
        val now = System.currentTimeMillis()
        dao.upsertPrediction(
            LocalPredictionEntity(
                id = safeId,
                matchId = matchId.take(80),
                homeTeam = homeTeam.take(100),
                awayTeam = awayTeam.take(100),
                league = league.take(100),
                kickoffDate = kickoffDate.take(40),
                market = market.take(60),
                pick = pick.take(100),
                probability = probabilityPct.coerceIn(0.0, 100.0),
                confidence = confidenceScore.coerceIn(0.0, 100.0),
                riskLevel = riskLevel.takeIf { it in setOf("LOW", "MEDIUM", "HIGH") } ?: "MEDIUM",
                fairOdds = fairOdds.coerceIn(1.0, 1000.0),
                bookmakerOdds = bookmakerOdds?.coerceIn(1.0, 1000.0),
                expectedValue = expectedValue?.coerceIn(-1.0, 100.0),
                justification = justification.take(600),
                actualResult = null,
                outcome = "PENDING",
                brierScore = null,
                createdAtMillis = now,
                updatedAtMillis = now,
            )
        )
    }

    suspend fun settlePrediction(
        pred: SavedPredictionDoc,
        outcome: String,
        actualResult: String,
    ): Result<Unit> = runCatching {
        require(pred.outcome == "PENDING") { "Historical settled prediction is immutable" }
        val validOutcome = outcome.takeIf { it in setOf("WON", "LOST", "VOID") }
            ?: throw IllegalArgumentException("Invalid outcome")
        val p = (pred.probability / 100.0).coerceIn(0.0, 1.0)
        val y = if (validOutcome == "WON") 1.0 else 0.0
        val brier = if (validOutcome == "VOID") null else (p - y).pow(2).coerceIn(0.0, 1.0)
        val now = System.currentTimeMillis()
        dao.upsertPrediction(
            LocalPredictionEntity(
                id = pred.id,
                matchId = pred.matchId,
                homeTeam = pred.homeTeam,
                awayTeam = pred.awayTeam,
                league = pred.league,
                kickoffDate = pred.kickoffDate,
                market = pred.market,
                pick = pred.pick,
                probability = pred.probability,
                confidence = pred.confidence,
                riskLevel = pred.riskLevel,
                fairOdds = pred.fairOdds,
                bookmakerOdds = pred.bookmakerOdds,
                expectedValue = pred.expectedValue,
                justification = pred.justification,
                actualResult = actualResult.take(120),
                outcome = validOutcome,
                brierScore = brier,
                createdAtMillis = pred.createdAt?.toDate()?.time ?: now,
                updatedAtMillis = now,
            )
        )
    }

    suspend fun updatePredictionOdds(
        pred: SavedPredictionDoc,
        bookmakerOdds: Double,
    ): Result<Unit> = runCatching {
        require(pred.outcome == "PENDING") { "Cannot edit odds after settlement" }
        val safeOdds = bookmakerOdds.coerceIn(1.01, 1000.0)
        val ev = ((pred.probability / 100.0) * safeOdds - 1.0).coerceIn(-1.0, 100.0)
        val now = System.currentTimeMillis()
        dao.upsertPrediction(
            LocalPredictionEntity(
                id = pred.id,
                matchId = pred.matchId,
                homeTeam = pred.homeTeam,
                awayTeam = pred.awayTeam,
                league = pred.league,
                kickoffDate = pred.kickoffDate,
                market = pred.market,
                pick = pred.pick,
                probability = pred.probability,
                confidence = pred.confidence,
                riskLevel = pred.riskLevel,
                fairOdds = pred.fairOdds,
                bookmakerOdds = safeOdds,
                expectedValue = ev,
                justification = pred.justification,
                actualResult = pred.actualResult,
                outcome = pred.outcome,
                brierScore = pred.brierScore,
                createdAtMillis = pred.createdAt?.toDate()?.time ?: now,
                updatedAtMillis = now,
            )
        )
    }

    private fun selectionsToJson(items: List<SelectionItemDoc>): String =
        JSONArray().apply {
            items.forEach { s ->
                put(
                    JSONObject().apply {
                        put("matchId", s.matchId)
                        put("homeTeam", s.homeTeam)
                        put("awayTeam", s.awayTeam)
                        put("market", s.market)
                        put("pick", s.pick)
                        put("odds", s.odds)
                        put("probability", s.probability)
                        put("status", s.status)
                    }
                )
            }
        }.toString()

    private fun selectionsFromJson(raw: String): List<SelectionItemDoc> = runCatching {
        val arr = JSONArray(raw)
        (0 until arr.length()).mapNotNull { idx ->
            val o = arr.optJSONObject(idx) ?: return@mapNotNull null
            SelectionItemDoc(
                matchId = o.optString("matchId"),
                homeTeam = o.optString("homeTeam"),
                awayTeam = o.optString("awayTeam"),
                market = o.optString("market"),
                pick = o.optString("pick"),
                odds = o.optDouble("odds", 1.0),
                probability = o.optDouble("probability", 0.0),
                status = o.optString("status", "PENDING"),
            )
        }
    }.getOrDefault(emptyList())

    private fun LocalBetSlipEntity.toDoc() = BetSlipDoc(
        id = id,
        userId = "guest",
        title = title,
        category = category,
        stake = stake,
        combinedOdds = combinedOdds,
        estimatedProbability = estimatedProbability,
        potentialReturn = potentialReturn,
        actualProfitLoss = actualProfitLoss,
        status = status,
        notes = notes,
        selections = selectionsFromJson(selectionsJson),
        createdAt = Timestamp(Date(createdAtMillis)),
        updatedAt = Timestamp(Date(updatedAtMillis)),
    )

    private fun LocalPredictionEntity.toDoc() = SavedPredictionDoc(
        id = id,
        userId = "guest",
        matchId = matchId,
        homeTeam = homeTeam,
        awayTeam = awayTeam,
        league = league,
        kickoffDate = kickoffDate,
        market = market,
        pick = pick,
        probability = probability,
        confidence = confidence,
        riskLevel = riskLevel,
        fairOdds = fairOdds,
        bookmakerOdds = bookmakerOdds,
        expectedValue = expectedValue,
        justification = justification,
        actualResult = actualResult,
        outcome = outcome,
        brierScore = brierScore,
        createdAt = Timestamp(Date(createdAtMillis)),
        updatedAt = Timestamp(Date(updatedAtMillis)),
    )
}
