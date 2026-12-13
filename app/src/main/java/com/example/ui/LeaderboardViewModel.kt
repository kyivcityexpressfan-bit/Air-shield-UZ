package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.LeaderboardEntry
import com.example.data.MonitoringRepository
import com.example.data.ShiftRunRecord
import com.example.data.UiState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class LeaderboardViewModel(
    private val repository: MonitoringRepository,
    private val currentUserId: String,
) : ViewModel() {

    val leaderboardState: StateFlow<UiState<List<LeaderboardEntry>>> =
        repository.observeLeaderboard()
            .map<List<LeaderboardEntry>, UiState<List<LeaderboardEntry>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing leaderboard", rootError)
                emit(UiState.Error(rootError.message ?: "Не вдалося завантажити таблицю лідерів"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading,
            )

    val myRunsState: StateFlow<UiState<List<ShiftRunRecord>>> =
        repository.observeMyShiftRuns(currentUserId)
            .map<List<ShiftRunRecord>, UiState<List<ShiftRunRecord>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing personal runs", rootError)
                emit(UiState.Error(rootError.message ?: "Не вдалося завантажити історію змін"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading,
            )

    val myBestEntry: StateFlow<LeaderboardEntry?> =
        repository.observeMyLeaderboardEntry(currentUserId)
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                Log.w(TAG, "Error observing my leaderboard entry", firestoreError ?: error)
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = null,
            )

    private val _callsignStatus = MutableStateFlow<String?>(null)
    val callsignStatus: StateFlow<String?> = _callsignStatus.asStateFlow()

    fun updateCallsign(newCallsign: String) {
        viewModelScope.launch {
            val result = repository.updateCallsign(newCallsign)
            _callsignStatus.value = result.fold(
                onSuccess = { "Позивний оновлено" },
                onFailure = { err -> err.localizedMessage ?: "Помилка оновлення позивного" },
            )
        }
    }

    fun clearStatus() {
        _callsignStatus.value = null
    }

    private companion object {
        const val TAG = "LeaderboardVM"
    }
}
