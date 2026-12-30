package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "cached_matches")
data class CachedMatchEntity(
    @PrimaryKey val id: String,
    val provider: String,
    val leagueId: String,
    val leagueName: String,
    val homeTeamId: String,
    val homeTeam: String,
    val awayTeamId: String,
    val awayTeam: String,
    val homeBadgeUrl: String?,
    val awayBadgeUrl: String?,
    val homeScore: Int?,
    val awayScore: Int?,
    val homeHalfScore: Int?,
    val awayHalfScore: Int?,
    val dateIso: String,
    val timeUtc: String?,
    val status: String,
    val statusDetail: String,
    val venue: String?,
    val round: String?,
    val cachedAtMillis: Long,
)

@Entity(tableName = "cached_team_form")
data class CachedTeamFormEntity(
    @PrimaryKey val teamKey: String,
    val statsJson: String,
    val cachedAtMillis: Long,
)

@Entity(tableName = "cached_ai_analysis")
data class CachedAiAnalysisEntity(
    @PrimaryKey val matchId: String,
    val reportJson: String,
    val modelUsed: String,
    val generatedAtMillis: Long,
)

@Entity(tableName = "cached_standings")
data class CachedStandingEntity(
    @PrimaryKey val leagueId: String,
    val standingsJson: String,
    val cachedAtMillis: Long,
)

@Dao
interface MatchCacheDao {
    @Query("SELECT * FROM cached_matches ORDER BY dateIso ASC, timeUtc ASC")
    fun observeAllMatches(): Flow<List<CachedMatchEntity>>

    @Query("SELECT * FROM cached_matches WHERE id = :matchId LIMIT 1")
    suspend fun getMatchById(matchId: String): CachedMatchEntity?

    @Query("SELECT * FROM cached_matches WHERE leagueId = :leagueId ORDER BY dateIso ASC")
    suspend fun getMatchesByLeague(leagueId: String): List<CachedMatchEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMatches(matches: List<CachedMatchEntity>)

    @Query("DELETE FROM cached_matches")
    suspend fun clearMatches()

    @Query("SELECT * FROM cached_team_form WHERE teamKey = :teamKey LIMIT 1")
    suspend fun getTeamForm(teamKey: String): CachedTeamFormEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTeamForm(entity: CachedTeamFormEntity)

    @Query("DELETE FROM cached_team_form")
    suspend fun clearTeamForms()

    @Query("SELECT * FROM cached_ai_analysis WHERE matchId = :matchId LIMIT 1")
    suspend fun getAiAnalysis(matchId: String): CachedAiAnalysisEntity?

    @Query("SELECT * FROM cached_ai_analysis ORDER BY generatedAtMillis DESC")
    fun observeAllAiAnalyses(): Flow<List<CachedAiAnalysisEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAiAnalysis(entity: CachedAiAnalysisEntity)

    @Query("DELETE FROM cached_ai_analysis")
    suspend fun clearAiAnalyses()

    @Query("SELECT * FROM cached_standings WHERE leagueId = :leagueId LIMIT 1")
    suspend fun getStandings(leagueId: String): CachedStandingEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStandings(entity: CachedStandingEntity)

    @Query("DELETE FROM cached_standings")
    suspend fun clearStandings()
}

@Entity(tableName = "local_bet_slips")
data class LocalBetSlipEntity(
    @PrimaryKey val id: String,
    val title: String,
    val category: String,
    val stake: Double,
    val combinedOdds: Double,
    val estimatedProbability: Double,
    val potentialReturn: Double,
    val actualProfitLoss: Double?,
    val status: String,
    val notes: String?,
    val selectionsJson: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
)

@Entity(tableName = "local_predictions")
data class LocalPredictionEntity(
    @PrimaryKey val id: String,
    val matchId: String,
    val homeTeam: String,
    val awayTeam: String,
    val league: String,
    val kickoffDate: String,
    val market: String,
    val pick: String,
    val probability: Double,
    val confidence: Double,
    val riskLevel: String,
    val fairOdds: Double,
    val bookmakerOdds: Double?,
    val expectedValue: Double?,
    val justification: String,
    val actualResult: String?,
    val outcome: String,
    val brierScore: Double?,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
)

@Dao
interface GuestDataDao {
    @Query("SELECT * FROM local_bet_slips ORDER BY createdAtMillis DESC")
    fun observeBetSlips(): Flow<List<LocalBetSlipEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBetSlip(entity: LocalBetSlipEntity)

    @Query("DELETE FROM local_bet_slips WHERE id = :id")
    suspend fun deleteBetSlip(id: String)

    @Query("SELECT * FROM local_predictions ORDER BY createdAtMillis DESC")
    fun observePredictions(): Flow<List<LocalPredictionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPrediction(entity: LocalPredictionEntity)

    @Query("DELETE FROM local_predictions WHERE id = :id")
    suspend fun deletePrediction(id: String)
}

@Database(
    entities = [
        CachedMatchEntity::class,
        CachedTeamFormEntity::class,
        CachedAiAnalysisEntity::class,
        CachedStandingEntity::class,
        LocalBetSlipEntity::class,
        LocalPredictionEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class PitchIqDatabase : RoomDatabase() {
    abstract fun matchCacheDao(): MatchCacheDao
    abstract fun guestDataDao(): GuestDataDao

    companion object {
        @Volatile
        private var INSTANCE: PitchIqDatabase? = null

        fun getInstance(context: Context): PitchIqDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    PitchIqDatabase::class.java,
                    "pitchiq_cache.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
