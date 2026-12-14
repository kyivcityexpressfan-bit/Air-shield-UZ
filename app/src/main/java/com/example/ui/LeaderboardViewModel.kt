package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.DispatcherProfileEntity
import com.example.data.MonitoringRepository
import com.example.data.ShiftRunEntity
import com.example.data.UiState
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
) : ViewModel() {

    val topRunsState: StateFlow<UiState<List<ShiftRunEntity>>> =
        repository.observeTopRuns()
            .map<List<ShiftRunEntity>, UiState<List<ShiftRunEntity>>> { UiState.Success(it) }
            .catch { error ->
                if (error is CancellationException) throw error
                emit(UiState.Error(error.message ?: "Не вдалося завантажити рекорди"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading,
            )

    val recentRunsState: StateFlow<UiState<List<ShiftRunEntity>>> =
        repository.observeRecentRuns()
            .map<List<ShiftRunEntity>, UiState<List<ShiftRunEntity>>> { UiState.Success(it) }
            .catch { error ->
                if (error is CancellationException) throw error
                emit(UiState.Error(error.message ?: "Не вдалося завантажити історію змін"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading,
            )

    val profileState: StateFlow<DispatcherProfileEntity?> =
        repository.observeProfile()
            .catch { error ->
                if (error is CancellationException) throw error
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
                onSuccess = { "Позивний збережено" },
                onFailure = { err -> err.localizedMessage ?: "Помилка збереження позивного" },
            )
        }
    }

    fun clearStatus() {
        _callsignStatus.value = null
    }
}
