package com.example.data.firestore

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.math.pow

class FirestoreRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    // --- Bet Slips ---
    fun observeBetSlips(userId: String): Flow<List<BetSlipDoc>> = flow {
        val path = "users/$userId/bet_slips"
        emitAll(
            db.collection("users").document(userId).collection("bet_slips")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        BetSlipDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val toLog = fsError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createBetSlip(
        title: String,
        category: String,
        stake: Double,
        selections: List<SelectionItemDoc>,
        estimatedProbability: Double,
        notes: String? = null,
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/bet_slips"
        return try {
            val uid = requireUserId()
            val boundedSelections = selections.take(10)
            val combinedOdds = boundedSelections
                .fold(1.0) { acc, item -> acc * item.odds.coerceAtLeast(1.01) }
                .coerceIn(1.0, 100000.0)
            val safeStake = stake.coerceIn(0.0, 1_000_000.0)
            val potentialReturn = (safeStake * combinedOdds).coerceIn(0.0, 100_000_000.0)
            val docRef = db.collection("users").document(uid).collection("bet_slips").document()
            docPath = docRef.path

            val payload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "title" to title.trim().ifBlank { "Bet Slip" }.take(100),
                "category" to category.takeIf { it in setOf("SAFE", "MEDIUM", "HIGH_RISK", "MANUAL") }.orEmpty().ifBlank { "MANUAL" },
                "stake" to safeStake,
                "combinedOdds" to combinedOdds,
                "estimatedProbability" to estimatedProbability.coerceIn(0.0, 100.0),
                "potentialReturn" to potentialReturn,
                "status" to "PENDING",
                "selections" to boundedSelections.map { it.toMap() },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (!notes.isNullOrBlank()) {
                payload["notes"] = notes.trim().take(500)
            }
            docRef.set(payload.filterValues { it != null }).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun settleBetSlip(
        slip: BetSlipDoc,
        newStatus: String,
        updatedSelections: List<SelectionItemDoc> = slip.selections,
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/bet_slips/${slip.id}"
        return try {
            val uid = requireUserId()
            require(slip.id.isNotBlank()) { "Slip ID required" }
            require(slip.status == "PENDING") { "Settled slips cannot be modified" }
            val validStatus = newStatus.takeIf { it in setOf("WON", "LOST", "VOID") }
                ?: throw IllegalArgumentException("Invalid status: $newStatus")
            val pnl = when (validStatus) {
                "WON" -> slip.potentialReturn - slip.stake
                "LOST" -> -slip.stake
                else -> 0.0
            }
            val docRef = db.collection("users").document(uid).collection("bet_slips").document(slip.id)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "status" to validStatus,
                    "actualProfitLoss" to pnl,
                    "selections" to updatedSelections.take(10).map { it.copy(status = validStatus).toMap() },
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteBetSlip(slipId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/bet_slips/$slipId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("bet_slips").document(slipId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- Saved Predictions (Immutable Historical Record) ---
    fun observePredictions(userId: String): Flow<List<SavedPredictionDoc>> = flow {
        val path = "users/$userId/predictions"
        emitAll(
            db.collection("users").document(userId).collection("predictions")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SavedPredictionDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val toLog = fsError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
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
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/predictions"
        return try {
            val uid = requireUserId()
            val safeId = "${matchId}_${market}_${pick}"
                .replace(Regex("[^a-zA-Z0-9_-]"), "_")
                .take(120)
            val docRef = db.collection("users").document(uid).collection("predictions").document(safeId)
            docPath = docRef.path

            val payload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "matchId" to matchId.take(80),
                "homeTeam" to homeTeam.take(100),
                "awayTeam" to awayTeam.take(100),
                "league" to league.take(100),
                "kickoffDate" to kickoffDate.take(40),
                "market" to market.take(60),
                "pick" to pick.take(100),
                "probability" to probabilityPct.coerceIn(0.0, 100.0),
                "confidence" to confidenceScore.coerceIn(0.0, 100.0),
                "riskLevel" to riskLevel.takeIf { it in setOf("LOW", "MEDIUM", "HIGH") }.orEmpty().ifBlank { "MEDIUM" },
                "fairOdds" to fairOdds.coerceIn(1.0, 1000.0),
                "justification" to justification.take(600),
                "outcome" to "PENDING",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (bookmakerOdds != null) {
                payload["bookmakerOdds"] = bookmakerOdds.coerceIn(1.0, 1000.0)
            }
            if (expectedValue != null) {
                payload["expectedValue"] = expectedValue.coerceIn(-1.0, 100.0)
            }
            docRef.set(payload.filterValues { it != null }).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun settlePrediction(
        prediction: SavedPredictionDoc,
        outcome: String,
        actualResult: String,
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/predictions/${prediction.id}"
        return try {
            val uid = requireUserId()
            require(prediction.outcome == "PENDING") { "Historical settled prediction is immutable" }
            val validOutcome = outcome.takeIf { it in setOf("WON", "LOST", "VOID") }
                ?: throw IllegalArgumentException("Invalid outcome")
            val p = (prediction.probability / 100.0).coerceIn(0.0, 1.0)
            val y = if (validOutcome == "WON") 1.0 else 0.0
            val brier = if (validOutcome == "VOID") null else (p - y).pow(2).coerceIn(0.0, 1.0)

            val docRef = db.collection("users").document(uid).collection("predictions").document(prediction.id)
            docPath = docRef.path
            val updates = mutableMapOf<String, Any?>(
                "outcome" to validOutcome,
                "actualResult" to actualResult.take(120),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (brier != null) updates["brierScore"] = brier
            docRef.update(updates.filterValues { it != null }).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updatePredictionOdds(
        prediction: SavedPredictionDoc,
        bookmakerOdds: Double,
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/predictions/${prediction.id}"
        return try {
            val uid = requireUserId()
            require(prediction.outcome == "PENDING") { "Cannot edit odds after settlement" }
            val safeOdds = bookmakerOdds.coerceIn(1.01, 1000.0)
            val ev = ((prediction.probability / 100.0) * safeOdds - 1.0).coerceIn(-1.0, 100.0)
            val docRef = db.collection("users").document(uid).collection("predictions").document(prediction.id)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "bookmakerOdds" to safeOdds,
                    "expectedValue" to ev,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deletePrediction(predictionId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/predictions/$predictionId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("predictions").document(predictionId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
