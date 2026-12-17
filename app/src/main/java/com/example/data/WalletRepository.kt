package com.example.data

import android.content.Context
import com.example.R
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.example.model.CardFinishTheme
import com.example.model.CashtagHandle
import com.example.model.IouDirection
import com.example.model.IouStatus
import com.example.model.P2pKind
import com.example.model.P2pStatus
import com.example.model.P2pTransfer
import com.example.model.PeerIou
import com.example.model.RecipientType
import com.example.model.SavedContact
import com.example.model.SavingsBucket
import com.example.model.TxType
import com.example.model.UserWalletProfile
import com.example.model.VirtualCardConfig
import com.example.model.WalletTransaction
import com.example.model.classifyRecipientIdentifier
import com.example.model.computeRoundUpCents
import com.example.model.normalizeCashtag
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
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
import java.util.Locale

class WalletRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        }
        return uid
    }

    private fun <T> Flow<T>.guardFirestoreStream(
        uid: String,
        operationType: OperationType,
        path: String
    ): Flow<T> = catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
        throw error
    }

    fun observeProfile(): Flow<UserWalletProfile?> = flow {
        val uid = requireUserId()
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(
                        UserWalletProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .guardFirestoreStream(uid, OperationType.GET, path)
        )
    }

    fun observeTransactions(): Flow<List<WalletTransaction>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/transactions"
        emitAll(
            db.collection("users").document(uid).collection("transactions")
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        WalletTransaction::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .guardFirestoreStream(uid, OperationType.LIST, path)
        )
    }

    fun observeBuckets(): Flow<List<SavingsBucket>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/buckets"
        emitAll(
            db.collection("users").document(uid).collection("buckets")
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        SavingsBucket::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.createdAt ?: Timestamp(0, 0) }
                }
                .guardFirestoreStream(uid, OperationType.LIST, path)
        )
    }

    fun observeCardConfig(): Flow<VirtualCardConfig?> = flow {
        val uid = requireUserId()
        val path = "users/$uid/cards/primary"
        emitAll(
            db.collection("users").document(uid).collection("cards").document("primary")
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(
                        VirtualCardConfig::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .guardFirestoreStream(uid, OperationType.GET, path)
        )
    }

    fun observeIous(): Flow<List<PeerIou>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/ious"
        emitAll(
            db.collection("users").document(uid).collection("ious")
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        PeerIou::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .guardFirestoreStream(uid, OperationType.LIST, path)
        )
    }

    fun observeSavedContacts(): Flow<List<SavedContact>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/contacts"
        emitAll(
            db.collection("users").document(uid).collection("contacts")
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        SavedContact::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.label.lowercase(Locale.US) }
                }
                .guardFirestoreStream(uid, OperationType.LIST, path)
        )
    }

    fun observeP2pTransfers(): Flow<List<P2pTransfer>> = flow {
        val uid = requireUserId()
        val path = "p2p_transfers"
        emitAll(
            db.collection("p2p_transfers")
                .whereArrayContains("participantUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        P2pTransfer::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .guardFirestoreStream(uid, OperationType.LIST, path)
        )
    }

    suspend fun ensureWalletInitialized(displayNameRaw: String?): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val userRef = db.collection("users").document(uid)
            path = userRef.path
            val existing = userRef.get().await()
            if (existing.exists()) {
                return Result.success(Unit)
            }

            val cleanName = displayNameRaw?.trim()?.takeIf { it.isNotEmpty() }?.take(60)
                ?: "CashAppk User"
            val baseTag = normalizeCashtag(cleanName).ifBlank { "cashappk" }.take(20)
            val suffix = uid.take(4).lowercase(Locale.US).replace(Regex("[^a-z0-9]"), "x")
            var candidateTag = "${baseTag}_$suffix".take(30)
            if (candidateTag.length < 3) candidateTag = "user_$suffix"

            // Ensure handle availability
            val handleDoc = db.collection("handles").document(candidateTag).get().await()
            if (handleDoc.exists() && handleDoc.getString("uid") != uid) {
                candidateTag = "cash_${uid.take(8).lowercase(Locale.US)}".replace(Regex("[^a-z0-9_]"), "0")
            }

            val bucketRef = userRef.collection("buckets").document()
            val cardRef = userRef.collection("cards").document("primary")
            val handleRef = db.collection("handles").document(candidateTag)
            val welcomeTxRef = userRef.collection("transactions").document()

            val batch = db.batch()
            batch.set(
                userRef,
                mapOf(
                    "userId" to uid,
                    "cashtag" to candidateTag,
                    "displayName" to cleanName,
                    "balanceCents" to 100_000L, // $1,000.00 starter virtual balance
                    "roundUpIncrementCents" to 100L,
                    "targetBucketId" to bucketRef.id,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                handleRef,
                mapOf(
                    "uid" to uid,
                    "cashtag" to candidateTag,
                    "displayName" to cleanName,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                bucketRef,
                mapOf(
                    "name" to "Emergency Vault",
                    "iconKey" to "shield",
                    "colorHex" to "#00E676",
                    "currentCents" to 15_000L,
                    "goalCents" to 100_000L,
                    "roundUpEnabled" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                cardRef,
                mapOf(
                    "finishTheme" to CardFinishTheme.NEON_MINT.name,
                    "cardHolderTag" to "$$candidateTag",
                    "signatureData" to "",
                    "frozen" to false,
                    "monthlyLimitCents" to 200_000L,
                    "showCardNumber" to false,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                welcomeTxRef,
                mapOf(
                    "type" to TxType.INCOME.name,
                    "amountCents" to 100_000L,
                    "roundUpCents" to 0L,
                    "category" to "Virtual Starter",
                    "note" to "Welcome virtual balance unlocked",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun lookupCashtag(rawTag: String): Result<CashtagHandle?> {
        val cleanTag = normalizeCashtag(rawTag)
        if (cleanTag.length < 3) return Result.success(null)
        val path = "handles/$cleanTag"
        return try {
            requireUserId()
            val doc = db.collection("handles").document(cleanTag).get().await()
            if (!doc.exists()) {
                Result.success(null)
            } else {
                Result.success(
                    doc.toObject(
                        CashtagHandle::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun updateCashtag(newTagRaw: String, currentProfile: UserWalletProfile): Result<Unit> {
        val newTag = normalizeCashtag(newTagRaw)
        if (newTag.length !in 3..30) {
            return Result.failure(IllegalArgumentException("Cashtag must be 3 to 30 letters, numbers, or underscores."))
        }
        if (newTag == currentProfile.cashtag) return Result.success(Unit)
        var path = "handles/$newTag"
        return try {
            val uid = requireUserId()
            val newHandleRef = db.collection("handles").document(newTag)
            val existingHandle = newHandleRef.get().await()
            if (existingHandle.exists() && existingHandle.getString("uid") != uid) {
                return Result.failure(IllegalArgumentException("$$newTag is already claimed by another user."))
            }

            val userRef = db.collection("users").document(uid)
            val cardRef = userRef.collection("cards").document("primary")
            val oldHandleRef = db.collection("handles").document(currentProfile.cashtag)

            val batch = db.batch()
            if (!existingHandle.exists()) {
                batch.set(
                    newHandleRef,
                    mapOf(
                        "uid" to uid,
                        "cashtag" to newTag,
                        "displayName" to currentProfile.displayName,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.update(
                userRef,
                mapOf(
                    "cashtag" to newTag,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                cardRef,
                mapOf(
                    "cardHolderTag" to "$$newTag",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (currentProfile.cashtag.isNotBlank() && currentProfile.cashtag != newTag) {
                val oldDoc = oldHandleRef.get().await()
                if (oldDoc.exists() && oldDoc.getString("uid") == uid) {
                    batch.delete(oldHandleRef)
                }
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun sendOrRequestP2p(
        kind: P2pKind,
        amountCents: Long,
        rawRecipient: String,
        explicitType: RecipientType?,
        noteRaw: String,
        applyRoundUp: Boolean,
        saveContact: Boolean,
        profile: UserWalletProfile
    ): Result<P2pStatus> {
        var path = "p2p_transfers"
        return try {
            val uid = requireUserId()
            require(amountCents in 1L..100_000_000L) { "Amount must be between $0.01 and $1,000,000." }
            val trimmedRecipient = rawRecipient.trim()
            require(trimmedRecipient.isNotEmpty() && trimmedRecipient.length <= 100) {
                "Enter a valid username, email address, or phone number."
            }
            val cleanNote = noteRaw.trim().take(140)
            val resolvedType = explicitType ?: classifyRecipientIdentifier(trimmedRecipient)

            val displayRecipient = when (resolvedType) {
                RecipientType.USERNAME -> {
                    val tag = normalizeCashtag(trimmedRecipient)
                    require(tag.isNotEmpty()) { "Enter a valid username or \$cashtag." }
                    "$$tag"
                }
                RecipientType.EMAIL -> {
                    require(trimmedRecipient.contains("@") && trimmedRecipient.contains(".")) {
                        "Enter a valid email address."
                    }
                    trimmedRecipient
                }
                RecipientType.PHONE -> {
                    require(trimmedRecipient.count { it.isDigit() } >= 7) {
                        "Enter a valid phone number."
                    }
                    trimmedRecipient
                }
            }

            // Look up registered CashAppk user when sending/requesting via username/$cashtag
            var resolvedRecipientUid: String? = null
            if (resolvedType == RecipientType.USERNAME) {
                val cleanTag = normalizeCashtag(trimmedRecipient)
                if (cleanTag == profile.cashtag) {
                    return Result.failure(IllegalArgumentException("You cannot send or request funds from yourself."))
                }
                if (cleanTag.length >= 3) {
                    val handleSnap = db.collection("handles").document(cleanTag).get().await()
                    val foundUid = handleSnap.getString("uid")
                    if (!foundUid.isNullOrBlank()) {
                        if (foundUid == uid) {
                            return Result.failure(IllegalArgumentException("You cannot send or request funds from yourself."))
                        }
                        resolvedRecipientUid = foundUid
                    }
                }
            }

            val bucketId = profile.targetBucketId?.takeIf { it.isNotBlank() }
            val roundUpCents = if (kind == P2pKind.SEND && applyRoundUp && bucketId != null) {
                computeRoundUpCents(amountCents, profile.roundUpIncrementCents)
            } else 0L

            if (kind == P2pKind.SEND) {
                val totalNeeded = amountCents + roundUpCents
                if (profile.balanceCents < totalNeeded) {
                    return Result.failure(
                        IllegalStateException("Insufficient virtual balance. Tap Top Up in Wallet to reload mock funds.")
                    )
                }
            }

            val initialStatus = when (kind) {
                P2pKind.SEND -> if (resolvedRecipientUid != null) P2pStatus.PENDING_CLAIM else P2pStatus.EXTERNAL_MOCK
                P2pKind.REQUEST -> P2pStatus.PENDING_PAYMENT
            }

            val participants = if (resolvedRecipientUid != null) {
                listOf(uid, resolvedRecipientUid)
            } else {
                listOf(uid)
            }

            val transferRef = db.collection("p2p_transfers").document()
            path = transferRef.path
            val userRef = db.collection("users").document(uid)

            val transferPayload = mapOf(
                "kind" to kind.name,
                "senderUid" to uid,
                "senderTag" to profile.cashtag,
                "senderName" to profile.displayName,
                "recipientUid" to resolvedRecipientUid,
                "recipientIdentifier" to displayRecipient,
                "recipientType" to resolvedType.name,
                "amountCents" to amountCents,
                "note" to cleanNote,
                "status" to initialStatus.name,
                "participantUids" to participants,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            val batch = db.batch()
            batch.set(transferRef, transferPayload)

            if (kind == P2pKind.SEND) {
                val totalDeduct = amountCents + roundUpCents
                batch.update(
                    userRef,
                    mapOf(
                        "balanceCents" to FieldValue.increment(-totalDeduct),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                val txRef = userRef.collection("transactions").document()
                batch.set(
                    txRef,
                    mapOf(
                        "type" to TxType.P2P_SENT.name,
                        "amountCents" to amountCents,
                        "roundUpCents" to roundUpCents,
                        "category" to "P2P Transfer",
                        "note" to cleanNote.ifBlank { "Mock transfer to $displayRecipient" },
                        "counterparty" to displayRecipient,
                        "bucketId" to if (roundUpCents > 0L) bucketId else null,
                        "createdAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null } as Map<String, Any>
                )
                if (roundUpCents > 0L && bucketId != null) {
                    val bucketRef = userRef.collection("buckets").document(bucketId)
                    batch.update(
                        bucketRef,
                        mapOf(
                            "currentCents" to FieldValue.increment(roundUpCents),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }

            if (saveContact) {
                val contactRef = userRef.collection("contacts").document()
                batch.set(
                    contactRef,
                    mapOf(
                        "label" to displayRecipient.take(60),
                        "identifier" to displayRecipient,
                        "identifierType" to resolvedType.name,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            batch.commit().await()
            Result.success(initialStatus)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun claimIncomingP2pSend(transfer: P2pTransfer): Result<Unit> {
        val path = "p2p_transfers/${transfer.id}"
        return try {
            val uid = requireUserId()
            require(transfer.id.isNotBlank())
            check(transfer.parsedKind() == P2pKind.SEND && transfer.parsedStatus() == P2pStatus.PENDING_CLAIM)
            check(transfer.recipientUid == uid)

            val transferRef = db.collection("p2p_transfers").document(transfer.id)
            val userRef = db.collection("users").document(uid)
            val txRef = userRef.collection("transactions").document()

            val batch = db.batch()
            batch.update(
                transferRef,
                mapOf(
                    "status" to P2pStatus.COMPLETED.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                userRef,
                mapOf(
                    "balanceCents" to FieldValue.increment(transfer.amountCents),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                txRef,
                mapOf(
                    "type" to TxType.P2P_RECEIVED.name,
                    "amountCents" to transfer.amountCents,
                    "roundUpCents" to 0L,
                    "category" to "P2P Received",
                    "note" to transfer.note.ifBlank { "From $${transfer.senderTag}" },
                    "counterparty" to "$${transfer.senderTag}",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun payIncomingP2pRequest(
        transfer: P2pTransfer,
        profile: UserWalletProfile
    ): Result<Unit> {
        val path = "p2p_transfers/${transfer.id}"
        return try {
            val uid = requireUserId()
            require(transfer.id.isNotBlank())
            check(transfer.parsedKind() == P2pKind.REQUEST && transfer.parsedStatus() == P2pStatus.PENDING_PAYMENT)
            check(transfer.recipientUid == uid)
            if (profile.balanceCents < transfer.amountCents) {
                return Result.failure(IllegalStateException("Insufficient virtual balance. Top up your wallet first."))
            }

            val transferRef = db.collection("p2p_transfers").document(transfer.id)
            val userRef = db.collection("users").document(uid)
            val txRef = userRef.collection("transactions").document()

            val batch = db.batch()
            batch.update(
                transferRef,
                mapOf(
                    "status" to P2pStatus.COMPLETED.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                userRef,
                mapOf(
                    "balanceCents" to FieldValue.increment(-transfer.amountCents),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                txRef,
                mapOf(
                    "type" to TxType.P2P_SENT.name,
                    "amountCents" to transfer.amountCents,
                    "roundUpCents" to 0L,
                    "category" to "P2P Request Paid",
                    "note" to transfer.note.ifBlank { "Paid $${transfer.senderTag}" },
                    "counterparty" to "$${transfer.senderTag}",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun declineOrCancelP2pTransfer(transfer: P2pTransfer): Result<Unit> {
        val path = "p2p_transfers/${transfer.id}"
        return try {
            val uid = requireUserId()
            require(transfer.id.isNotBlank())
            check(transfer.senderUid == uid || transfer.recipientUid == uid)
            db.collection("p2p_transfers").document(transfer.id).update(
                mapOf(
                    "status" to P2pStatus.DECLINED.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markExternalRequestSettled(transfer: P2pTransfer): Result<Unit> {
        val path = "p2p_transfers/${transfer.id}"
        return try {
            val uid = requireUserId()
            require(transfer.id.isNotBlank())
            check(transfer.senderUid == uid && transfer.recipientUid == null)
            val transferRef = db.collection("p2p_transfers").document(transfer.id)
            val userRef = db.collection("users").document(uid)
            val txRef = userRef.collection("transactions").document()

            val batch = db.batch()
            batch.update(
                transferRef,
                mapOf(
                    "status" to P2pStatus.COMPLETED.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                userRef,
                mapOf(
                    "balanceCents" to FieldValue.increment(transfer.amountCents),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                txRef,
                mapOf(
                    "type" to TxType.P2P_RECEIVED.name,
                    "amountCents" to transfer.amountCents,
                    "roundUpCents" to 0L,
                    "category" to "P2P Request Settled",
                    "note" to transfer.note.ifBlank { "Settled by ${transfer.recipientIdentifier}" },
                    "counterparty" to transfer.recipientIdentifier,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun recordBudgetEntry(
        isExpense: Boolean,
        amountCents: Long,
        category: String,
        note: String,
        applyRoundUp: Boolean,
        profile: UserWalletProfile
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/transactions"
        return try {
            val uid = requireUserId()
            require(amountCents in 1L..100_000_000L) { "Amount must be positive." }
            val cleanCategory = category.trim().ifBlank { if (isExpense) "Spending" else "Income" }.take(40)
            val cleanNote = note.trim().take(140)
            val bucketId = profile.targetBucketId?.takeIf { it.isNotBlank() }
            val roundUpCents = if (isExpense && applyRoundUp && bucketId != null) {
                computeRoundUpCents(amountCents, profile.roundUpIncrementCents)
            } else 0L

            if (isExpense && profile.balanceCents < amountCents + roundUpCents) {
                return Result.failure(IllegalStateException("Insufficient virtual balance. Tap Top Up in Wallet to reload."))
            }

            val userRef = db.collection("users").document(uid)
            val txRef = userRef.collection("transactions").document()
            path = txRef.path

            val batch = db.batch()
            val delta = if (isExpense) -(amountCents + roundUpCents) else amountCents
            batch.update(
                userRef,
                mapOf(
                    "balanceCents" to FieldValue.increment(delta),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                txRef,
                mapOf(
                    "type" to (if (isExpense) TxType.EXPENSE.name else TxType.INCOME.name),
                    "amountCents" to amountCents,
                    "roundUpCents" to roundUpCents,
                    "category" to cleanCategory,
                    "note" to cleanNote,
                    "bucketId" to if (roundUpCents > 0L) bucketId else null,
                    "createdAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
            )
            if (roundUpCents > 0L && bucketId != null) {
                batch.update(
                    userRef.collection("buckets").document(bucketId),
                    mapOf(
                        "currentCents" to FieldValue.increment(roundUpCents),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun topUpVirtualBalance(amountCents: Long): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            require(amountCents in 100L..100_000_000L)
            val userRef = db.collection("users").document(uid)
            path = userRef.path
            val txRef = userRef.collection("transactions").document()

            val batch = db.batch()
            batch.update(
                userRef,
                mapOf(
                    "balanceCents" to FieldValue.increment(amountCents),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                txRef,
                mapOf(
                    "type" to TxType.INCOME.name,
                    "amountCents" to amountCents,
                    "roundUpCents" to 0L,
                    "category" to "Virtual Reload",
                    "note" to "Added virtual play balance",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateRoundUpSettings(incrementCents: Long, targetBucketId: String?): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            require(incrementCents in setOf(100L, 500L, 1000L))
            val userRef = db.collection("users").document(uid)
            path = userRef.path
            userRef.update(
                mapOf(
                    "roundUpIncrementCents" to incrementCents,
                    "targetBucketId" to (targetBucketId ?: ""),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun createBucket(name: String, iconKey: String, colorHex: String, goalCents: Long): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/buckets"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(50)
            require(cleanName.isNotEmpty()) { "Bucket name cannot be empty." }
            require(goalCents > 0L) { "Goal must be greater than $0." }
            val userRef = db.collection("users").document(uid)
            val bucketRef = userRef.collection("buckets").document()
            path = bucketRef.path
            bucketRef.set(
                mapOf(
                    "name" to cleanName,
                    "iconKey" to iconKey.take(30),
                    "colorHex" to colorHex.take(12),
                    "currentCents" to 0L,
                    "goalCents" to goalCents,
                    "roundUpEnabled" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun transferBetweenWalletAndBucket(
        bucket: SavingsBucket,
        amountCents: Long,
        depositToBucket: Boolean,
        profile: UserWalletProfile
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/buckets/${bucket.id}"
        return try {
            val uid = requireUserId()
            require(amountCents > 0L && bucket.id.isNotBlank())
            if (depositToBucket && profile.balanceCents < amountCents) {
                return Result.failure(IllegalStateException("Insufficient virtual wallet balance."))
            }
            if (!depositToBucket && bucket.currentCents < amountCents) {
                return Result.failure(IllegalStateException("Insufficient balance in ${bucket.name}."))
            }

            val userRef = db.collection("users").document(uid)
            val bucketRef = userRef.collection("buckets").document(bucket.id)
            path = bucketRef.path
            val txRef = userRef.collection("transactions").document()

            val batch = db.batch()
            batch.update(
                userRef,
                mapOf(
                    "balanceCents" to FieldValue.increment(if (depositToBucket) -amountCents else amountCents),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                bucketRef,
                mapOf(
                    "currentCents" to FieldValue.increment(if (depositToBucket) amountCents else -amountCents),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                txRef,
                mapOf(
                    "type" to TxType.BUCKET_TRANSFER.name,
                    "amountCents" to amountCents,
                    "roundUpCents" to 0L,
                    "category" to bucket.name.take(40),
                    "note" to if (depositToBucket) "Moved to ${bucket.name}" else "Withdrew from ${bucket.name}",
                    "bucketId" to bucket.id,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteBucket(bucketId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/buckets/$bucketId"
        return try {
            val uid = requireUserId()
            require(bucketId.isNotBlank())
            val bucketRef = db.collection("users").document(uid).collection("buckets").document(bucketId)
            path = bucketRef.path
            bucketRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun saveCardConfig(config: VirtualCardConfig): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/cards/primary"
        return try {
            val uid = requireUserId()
            val cardRef = db.collection("users").document(uid).collection("cards").document("primary")
            path = cardRef.path
            cardRef.set(
                mapOf(
                    "finishTheme" to config.finishTheme,
                    "cardHolderTag" to config.cardHolderTag.take(32).ifBlank { "\$cashappk" },
                    "signatureData" to config.signatureData.take(15000),
                    "frozen" to config.frozen,
                    "monthlyLimitCents" to config.monthlyLimitCents.coerceIn(0L, 10_000_000_000L),
                    "showCardNumber" to config.showCardNumber,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun createSplitBillEntries(
        shares: List<Pair<String, Long>>,
        splitTotalCents: Long,
        note: String,
        sendAsP2pRequests: Boolean,
        profile: UserWalletProfile
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/ious"
        return try {
            val uid = requireUserId()
            val cleanNote = note.trim().take(140)
            val userRef = db.collection("users").document(uid)
            val batch = db.batch()

            for ((peerRaw, amountCents) in shares) {
                val peer = peerRaw.trim().take(60)
                if (peer.isEmpty() || amountCents <= 0L) continue
                val iouRef = userRef.collection("ious").document()
                batch.set(
                    iouRef,
                    mapOf(
                        "peerName" to peer,
                        "peerIdentifier" to peer,
                        "direction" to IouDirection.OWED_TO_ME.name,
                        "amountCents" to amountCents,
                        "splitTotalCents" to splitTotalCents,
                        "note" to cleanNote.ifBlank { "Split bill" },
                        "status" to IouStatus.OPEN.name,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()

            if (sendAsP2pRequests) {
                for ((peerRaw, amountCents) in shares) {
                    if (peerRaw.isNotBlank() && amountCents > 0L) {
                        sendOrRequestP2p(
                            kind = P2pKind.REQUEST,
                            amountCents = amountCents,
                            rawRecipient = peerRaw,
                            explicitType = null,
                            noteRaw = cleanNote.ifBlank { "Split bill share" },
                            applyRoundUp = false,
                            saveContact = false,
                            profile = profile
                        )
                    }
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun settleIou(iou: PeerIou): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/ious/${iou.id}"
        return try {
            val uid = requireUserId()
            require(iou.id.isNotBlank() && iou.parsedStatus() == IouStatus.OPEN)
            val iouRef = db.collection("users").document(uid).collection("ious").document(iou.id)
            path = iouRef.path
            iouRef.update(
                mapOf(
                    "status" to IouStatus.SETTLED.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }
}
