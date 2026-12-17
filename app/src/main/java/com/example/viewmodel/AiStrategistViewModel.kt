package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiStrategistRepository
import com.example.model.P2pTransfer
import com.example.model.PeerIou
import com.example.model.SavingsBucket
import com.example.model.UserWalletProfile
import com.example.model.WalletTransaction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface AiUiState {
    data object Idle : AiUiState
    data object Loading : AiUiState
    data class Streaming(val text: String) : AiUiState
    data class Success(val text: String) : AiUiState
    data class Error(val message: String) : AiUiState
}

class AiStrategistViewModel(
    private val repository: AiStrategistRepository = AiStrategistRepository()
) : ViewModel() {

    private companion object {
        const val TAG = "AiStrategistVM"
    }

    private val _uiState = MutableStateFlow<AiUiState>(AiUiState.Idle)
    val uiState: StateFlow<AiUiState> = _uiState.asStateFlow()

    private var activeJob: Job? = null

    fun askStrategist(
        question: String,
        profile: UserWalletProfile?,
        buckets: List<SavingsBucket>,
        transactions: List<WalletTransaction>,
        transfers: List<P2pTransfer>,
        ious: List<PeerIou>
    ) {
        val cleanQuestion = question.trim()
        if (cleanQuestion.isEmpty()) return

        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            _uiState.value = AiUiState.Loading
            var finalText = ""
            try {
                repository.streamFinancialStrategy(
                    question = cleanQuestion,
                    profile = profile,
                    buckets = buckets,
                    transactions = transactions,
                    transfers = transfers,
                    ious = ious
                ).collect { partial ->
                    finalText = partial
                    _uiState.value = AiUiState.Streaming(partial)
                }
                if (finalText.isNotBlank()) {
                    _uiState.value = AiUiState.Success(finalText)
                } else {
                    _uiState.value = AiUiState.Error("AI Strategist returned an empty response.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI strategy generation timed out", e)
                _uiState.value = AiUiState.Error("High-Thinking analysis timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI strategy generation failed", e)
                _uiState.value = AiUiState.Error(
                    e.localizedMessage ?: "AI Strategist encountered an error."
                )
            }
        }
    }

    fun reset() {
        activeJob?.cancel()
        _uiState.value = AiUiState.Idle
    }
}
