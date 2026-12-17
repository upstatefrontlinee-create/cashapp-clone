package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.WalletRepository
import com.example.model.CashtagHandle
import com.example.model.P2pKind
import com.example.model.P2pStatus
import com.example.model.P2pTransfer
import com.example.model.PeerIou
import com.example.model.RecipientType
import com.example.model.SavedContact
import com.example.model.SavingsBucket
import com.example.model.UiState
import com.example.model.UserWalletProfile
import com.example.model.VirtualCardConfig
import com.example.model.WalletTransaction
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class WalletViewModel(
    private val repository: WalletRepository,
    val currentUserId: String
) : ViewModel() {

    private companion object {
        const val TAG = "WalletVM"
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }

    private fun <T> Flow<T>.toUiStateFlow(label: String): StateFlow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing $label", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Failed to load $label"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val profileState: StateFlow<UiState<UserWalletProfile?>> =
        repository.observeProfile().toUiStateFlow("wallet profile")

    val transactionsState: StateFlow<UiState<List<WalletTransaction>>> =
        repository.observeTransactions().toUiStateFlow("transactions")

    val bucketsState: StateFlow<UiState<List<SavingsBucket>>> =
        repository.observeBuckets().toUiStateFlow("savings buckets")

    val cardState: StateFlow<UiState<VirtualCardConfig?>> =
        repository.observeCardConfig().toUiStateFlow("virtual card")

    val iousState: StateFlow<UiState<List<PeerIou>>> =
        repository.observeIous().toUiStateFlow("peer IOUs")

    val contactsState: StateFlow<UiState<List<SavedContact>>> =
        repository.observeSavedContacts().toUiStateFlow("saved contacts")

    val p2pTransfersState: StateFlow<UiState<List<P2pTransfer>>> =
        repository.observeP2pTransfers().toUiStateFlow("P2P transfers")

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _lookedUpHandle = MutableStateFlow<CashtagHandle?>(null)
    val lookedUpHandle: StateFlow<CashtagHandle?> = _lookedUpHandle.asStateFlow()

    fun ensureInitialized(displayName: String?) {
        viewModelScope.launch {
            repository.ensureWalletInitialized(displayName)
                .onFailure { err ->
                    _actionMessage.value = err.localizedMessage ?: "Could not initialize wallet."
                }
        }
    }

    fun clearMessage() {
        _actionMessage.value = null
    }

    fun lookupRecipientHandle(rawTag: String) {
        viewModelScope.launch {
            val result = repository.lookupCashtag(rawTag)
            _lookedUpHandle.value = result.getOrNull()
        }
    }

    fun updateCashtag(newTag: String, onComplete: (Boolean) -> Unit = {}) {
        val profile = (profileState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.updateCashtag(newTag, profile)
            _isBusy.value = false
            result.onSuccess {
                _actionMessage.value = "Updated cashtag!"
                onComplete(true)
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Could not update cashtag."
                onComplete(false)
            }
        }
    }

    fun sendOrRequestP2p(
        kind: P2pKind,
        amountCents: Long,
        rawRecipient: String,
        explicitType: RecipientType?,
        note: String,
        applyRoundUp: Boolean,
        saveContact: Boolean,
        onSuccess: () -> Unit = {}
    ) {
        val profile = (profileState.value as? UiState.Success)?.data
        if (profile == null) {
            _actionMessage.value = "Wallet is still loading."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.sendOrRequestP2p(
                kind = kind,
                amountCents = amountCents,
                rawRecipient = rawRecipient,
                explicitType = explicitType,
                noteRaw = note,
                applyRoundUp = applyRoundUp,
                saveContact = saveContact,
                profile = profile
            )
            _isBusy.value = false
            result.onSuccess { status ->
                _actionMessage.value = when {
                    kind == P2pKind.SEND && status == P2pStatus.PENDING_CLAIM ->
                        "Mock transfer sent! Waiting for recipient to claim."
                    kind == P2pKind.SEND ->
                        "Mock transfer recorded!"
                    else ->
                        "Mock payment request sent!"
                }
                onSuccess()
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Transfer failed."
            }
        }
    }

    fun claimIncomingP2pSend(transfer: P2pTransfer) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.claimIncomingP2pSend(transfer)
            _isBusy.value = false
            result.onSuccess {
                _actionMessage.value = "Claimed mock balance to your wallet!"
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Failed to claim transfer."
            }
        }
    }

    fun payIncomingP2pRequest(transfer: P2pTransfer) {
        val profile = (profileState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.payIncomingP2pRequest(transfer, profile)
            _isBusy.value = false
            result.onSuccess {
                _actionMessage.value = "Request paid from virtual balance!"
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Failed to pay request."
            }
        }
    }

    fun declineOrCancelP2pTransfer(transfer: P2pTransfer) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.declineOrCancelP2pTransfer(transfer)
            _isBusy.value = false
            result.onSuccess {
                _actionMessage.value = "Transfer closed."
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Failed to update transfer."
            }
        }
    }

    fun markExternalRequestSettled(transfer: P2pTransfer) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.markExternalRequestSettled(transfer)
            _isBusy.value = false
            result.onSuccess {
                _actionMessage.value = "Marked request settled & credited balance!"
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Failed to settle request."
            }
        }
    }

    fun recordBudgetEntry(
        isExpense: Boolean,
        amountCents: Long,
        category: String,
        note: String,
        applyRoundUp: Boolean,
        onSuccess: () -> Unit = {}
    ) {
        val profile = (profileState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.recordBudgetEntry(
                isExpense = isExpense,
                amountCents = amountCents,
                category = category,
                note = note,
                applyRoundUp = applyRoundUp,
                profile = profile
            )
            _isBusy.value = false
            result.onSuccess {
                _actionMessage.value = if (isExpense) "Expense logged!" else "Income added!"
                onSuccess()
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Could not save entry."
            }
        }
    }

    fun topUpVirtualBalance(amountCents: Long) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.topUpVirtualBalance(amountCents)
            _isBusy.value = false
            result.onSuccess {
                _actionMessage.value = "Virtual balance topped up!"
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Top-up failed."
            }
        }
    }

    fun updateRoundUpSettings(incrementCents: Long, targetBucketId: String?) {
        viewModelScope.launch {
            repository.updateRoundUpSettings(incrementCents, targetBucketId)
                .onSuccess { _actionMessage.value = "Round-up rule updated!" }
                .onFailure { _actionMessage.value = it.localizedMessage ?: "Update failed." }
        }
    }

    fun createBucket(name: String, iconKey: String, colorHex: String, goalCents: Long, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.createBucket(name, iconKey, colorHex, goalCents)
            _isBusy.value = false
            result.onSuccess {
                _actionMessage.value = "Bucket '$name' created!"
                onSuccess()
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Could not create bucket."
            }
        }
    }

    fun transferToBucket(bucket: SavingsBucket, amountCents: Long, depositToBucket: Boolean, onSuccess: () -> Unit = {}) {
        val profile = (profileState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.transferBetweenWalletAndBucket(bucket, amountCents, depositToBucket, profile)
            _isBusy.value = false
            result.onSuccess {
                _actionMessage.value = if (depositToBucket) "Saved to ${bucket.name}!" else "Moved to main balance!"
                onSuccess()
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Transfer failed."
            }
        }
    }

    fun deleteBucket(bucketId: String) {
        viewModelScope.launch {
            repository.deleteBucket(bucketId)
                .onSuccess { _actionMessage.value = "Bucket removed." }
                .onFailure { _actionMessage.value = it.localizedMessage ?: "Delete failed." }
        }
    }

    fun saveCardConfig(config: VirtualCardConfig) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.saveCardConfig(config)
            _isBusy.value = false
            result.onSuccess {
                _actionMessage.value = "Virtual card updated!"
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Could not save card."
            }
        }
    }

    fun createSplitBill(
        shares: List<Pair<String, Long>>,
        splitTotalCents: Long,
        note: String,
        sendAsP2pRequests: Boolean,
        onSuccess: () -> Unit = {}
    ) {
        val profile = (profileState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.createSplitBillEntries(shares, splitTotalCents, note, sendAsP2pRequests, profile)
            _isBusy.value = false
            result.onSuccess {
                _actionMessage.value = if (sendAsP2pRequests) {
                    "Split logged & P2P requests sent!"
                } else {
                    "Split bill IOUs logged!"
                }
                onSuccess()
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Split failed."
            }
        }
    }

    fun settleIou(iou: PeerIou) {
        viewModelScope.launch {
            repository.settleIou(iou)
                .onSuccess { _actionMessage.value = "IOU settled!" }
                .onFailure { _actionMessage.value = it.localizedMessage ?: "Could not settle IOU." }
        }
    }
}
