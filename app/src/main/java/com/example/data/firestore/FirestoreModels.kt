package com.example.data.firestore

import android.util.Log
import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

fun handleFirestoreError(
    exception: Throwable,
    operationType: OperationType,
    path: String?,
): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val auth = FirebaseAuth.getInstance()
    val currentUser = auth.currentUser

    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}

@Keep
@IgnoreExtraProperties
data class SelectionItemDoc(
    val matchId: String = "",
    val homeTeam: String = "",
    val awayTeam: String = "",
    val market: String = "",
    val pick: String = "",
    val odds: Double = 1.0,
    val probability: Double = 0.0,
    val status: String = "PENDING",
) {
    fun toMap(): Map<String, Any> = mapOf(
        "matchId" to matchId,
        "homeTeam" to homeTeam,
        "awayTeam" to awayTeam,
        "market" to market,
        "pick" to pick,
        "odds" to odds,
        "probability" to probability,
        "status" to status,
    )
}

@Keep
@IgnoreExtraProperties
data class BetSlipDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val category: String = "MANUAL",
    val stake: Double = 0.0,
    val combinedOdds: Double = 1.0,
    val estimatedProbability: Double = 0.0,
    val potentialReturn: Double = 0.0,
    val actualProfitLoss: Double? = null,
    val status: String = "PENDING",
    val notes: String? = null,
    val selections: List<SelectionItemDoc> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class SavedPredictionDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val matchId: String = "",
    val homeTeam: String = "",
    val awayTeam: String = "",
    val league: String = "",
    val kickoffDate: String = "",
    val market: String = "",
    val pick: String = "",
    val probability: Double = 0.0,
    val confidence: Double = 0.0,
    val riskLevel: String = "MEDIUM",
    val fairOdds: Double = 1.0,
    val bookmakerOdds: Double? = null,
    val expectedValue: Double? = null,
    val justification: String = "",
    val actualResult: String? = null,
    val outcome: String = "PENDING",
    val brierScore: Double? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class UserSettingsDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val preferredCurrency: String = "$",
    val defaultStake: Double = 25.0,
    val preferredLeague: String = "All Leagues",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)
