package com.example.data

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow

class MonitoringRepository(
    private val dao: MonitoringDao,
) {
    constructor(context: Context) : this(AppDatabase.getInstance(context).monitoringDao())

    fun observeProfile(): Flow<DispatcherProfileEntity?> = dao.observeProfile()

    fun observeTopRuns(): Flow<List<ShiftRunEntity>> = dao.observeTopRuns()

    fun observeRecentRuns(): Flow<List<ShiftRunEntity>> = dao.observeRecentRuns()

    suspend fun getActiveCallsign(): String {
        return dao.getProfileOnce()?.callsign?.takeIf { it.isNotBlank() } ?: "Диспетчер-УЗ"
    }

    suspend fun submitShiftResult(
        difficultyTitle: String,
        score: Int,
        levelReached: Int,
        trainsSaved: Int,
        passengersSaved: Int,
        threatsNeutralized: Int,
        hitsTaken: Int,
        coinsEarned: Int,
        durationSeconds: Int,
    ): Result<Unit> {
        return try {
            val now = System.currentTimeMillis()
            val existing = dao.getProfileOnce() ?: DispatcherProfileEntity()
            val activeCallsign = sanitizeCallsign(existing.callsign)

            val safeScore = score.coerceIn(0, 10_000_000).toLong()
            val safeLevel = levelReached.coerceIn(1, 999).toLong()
            val safeSaved = trainsSaved.coerceIn(0, 100_000).toLong()
            val safePassengers = passengersSaved.coerceIn(0, 5_000_000).toLong()
            val safeNeutralized = threatsNeutralized.coerceIn(0, 100_000).toLong()
            val safeHits = hitsTaken.coerceIn(0, 1000).toLong()
            val safeCoins = coinsEarned.coerceIn(0, 1_000_000).toLong()
            val safeDuration = durationSeconds.coerceIn(0, 86_400).toLong()

            dao.insertShiftRun(
                ShiftRunEntity(
                    callsign = activeCallsign,
                    difficultyTitle = difficultyTitle,
                    score = safeScore,
                    levelReached = safeLevel,
                    trainsSaved = safeSaved,
                    passengersSaved = safePassengers,
                    threatsNeutralized = safeNeutralized,
                    hitsTaken = safeHits,
                    coinsEarned = safeCoins,
                    durationSeconds = safeDuration,
                    createdAtMs = now,
                )
            )

            dao.upsertProfile(
                existing.copy(
                    id = 1,
                    callsign = activeCallsign,
                    bestScore = maxOf(existing.bestScore, safeScore),
                    highestLevel = maxOf(existing.highestLevel, safeLevel),
                    trainsSaved = existing.trainsSaved + safeSaved,
                    passengersSaved = existing.passengersSaved + safePassengers,
                    threatsNeutralized = existing.threatsNeutralized + safeNeutralized,
                    totalCoinsEarned = existing.totalCoinsEarned + safeCoins,
                    updatedAtMs = now,
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateCallsign(newCallsign: String): Result<Unit> {
        return try {
            val sanitized = sanitizeCallsign(newCallsign)
            val existing = dao.getProfileOnce() ?: DispatcherProfileEntity()
            dao.upsertProfile(
                existing.copy(
                    id = 1,
                    callsign = sanitized,
                    updatedAtMs = System.currentTimeMillis(),
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    companion object {
        fun sanitizeCallsign(raw: String): String {
            val trimmed = raw.trim().replace(Regex("\\s+"), " ")
            return when {
                trimmed.length < 2 -> "Диспетчер-УЗ"
                trimmed.length > 30 -> trimmed.take(30)
                else -> trimmed
            }
        }
    }
}
