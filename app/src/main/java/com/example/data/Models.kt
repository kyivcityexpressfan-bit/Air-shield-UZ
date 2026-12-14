package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Entity(tableName = "dispatcher_profile")
data class DispatcherProfileEntity(
    @PrimaryKey val id: Int = 1,
    val callsign: String = "Диспетчер-УЗ",
    val bestScore: Long = 0L,
    val highestLevel: Long = 1L,
    val trainsSaved: Long = 0L,
    val passengersSaved: Long = 0L,
    val threatsNeutralized: Long = 0L,
    val totalCoinsEarned: Long = 0L,
    val updatedAtMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "shift_runs")
data class ShiftRunEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val callsign: String,
    val difficultyTitle: String,
    val score: Long,
    val levelReached: Long,
    val trainsSaved: Long,
    val passengersSaved: Long,
    val threatsNeutralized: Long,
    val hitsTaken: Long,
    val coinsEarned: Long,
    val durationSeconds: Long,
    val createdAtMs: Long = System.currentTimeMillis(),
)
