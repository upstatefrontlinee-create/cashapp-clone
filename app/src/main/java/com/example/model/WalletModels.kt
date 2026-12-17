package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.NumberFormat
import java.util.Locale

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class P2pKind {
    SEND, REQUEST;
    companion object {
        fun fromRaw(raw: String): P2pKind = entries.firstOrNull { it.name == raw } ?: SEND
    }
}

enum class RecipientType(val label: String) {
    USERNAME("Username / \$cashtag"),
    EMAIL("Email"),
    PHONE("Phone");
    companion object {
        fun fromRaw(raw: String): RecipientType = entries.firstOrNull { it.name == raw } ?: USERNAME
    }
}

enum class P2pStatus {
    PENDING_CLAIM, PENDING_PAYMENT, COMPLETED, DECLINED, EXTERNAL_MOCK;
    companion object {
        fun fromRaw(raw: String): P2pStatus = entries.firstOrNull { it.name == raw } ?: EXTERNAL_MOCK
    }
}

enum class TxType(val label: String) {
    EXPENSE("Expense"),
    INCOME("Income"),
    BUCKET_TRANSFER("Bucket"),
    ROUND_UP("Round-Up"),
    P2P_SENT("P2P Sent"),
    P2P_RECEIVED("P2P Received");
    companion object {
        fun fromRaw(raw: String): TxType = entries.firstOrNull { it.name == raw } ?: EXPENSE
    }
}

enum class CardFinishTheme(val displayName: String) {
    OBSIDIAN("Obsidian Matte"),
    NEON_MINT("Neon Mint"),
    CARBON_HOLO("Carbon Holo"),
    EMERALD_METAL("Emerald Metal");
    companion object {
        fun fromRaw(raw: String): CardFinishTheme = entries.firstOrNull { it.name == raw } ?: OBSIDIAN
    }
}

enum class IouDirection {
    OWED_TO_ME, I_OWE;
    companion object {
        fun fromRaw(raw: String): IouDirection = entries.firstOrNull { it.name == raw } ?: OWED_TO_ME
    }
}

enum class IouStatus {
    OPEN, SETTLED;
    companion object {
        fun fromRaw(raw: String): IouStatus = entries.firstOrNull { it.name == raw } ?: OPEN
    }
}

@Keep
@IgnoreExtraProperties
data class UserWalletProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val cashtag: String = "cashappk_user",
    val displayName: String = "CashAppk User",
    val balanceCents: Long = 100_000L,
    val roundUpIncrementCents: Long = 100L,
    val targetBucketId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CashtagHandle(
    @DocumentId val id: String = "",
    val uid: String = "",
    val cashtag: String = "",
    val displayName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class P2pTransfer(
    @DocumentId val id: String = "",
    val kind: String = P2pKind.SEND.name,
    val senderUid: String = "",
    val senderTag: String = "",
    val senderName: String = "",
    val recipientUid: String? = null,
    val recipientIdentifier: String = "",
    val recipientType: String = RecipientType.USERNAME.name,
    val amountCents: Long = 0L,
    val note: String = "",
    val status: String = P2pStatus.EXTERNAL_MOCK.name,
    val participantUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedKind(): P2pKind = P2pKind.fromRaw(kind)
    fun parsedRecipientType(): RecipientType = RecipientType.fromRaw(recipientType)
    fun parsedStatus(): P2pStatus = P2pStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class SavedContact(
    @DocumentId val id: String = "",
    val label: String = "",
    val identifier: String = "",
    val identifierType: String = RecipientType.USERNAME.name,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun parsedType(): RecipientType = RecipientType.fromRaw(identifierType)
}

@Keep
@IgnoreExtraProperties
data class WalletTransaction(
    @DocumentId val id: String = "",
    val type: String = TxType.EXPENSE.name,
    val amountCents: Long = 0L,
    val roundUpCents: Long = 0L,
    val category: String = "General",
    val note: String = "",
    val bucketId: String? = null,
    val counterparty: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun parsedType(): TxType = TxType.fromRaw(type)
}

@Keep
@IgnoreExtraProperties
data class SavingsBucket(
    @DocumentId val id: String = "",
    val name: String = "",
    val iconKey: String = "savings",
    val colorHex: String = "#00E676",
    val currentCents: Long = 0L,
    val goalCents: Long = 10_000L,
    val roundUpEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class VirtualCardConfig(
    @DocumentId val id: String = "",
    val finishTheme: String = CardFinishTheme.NEON_MINT.name,
    val cardHolderTag: String = "\$cashappk_user",
    val signatureData: String = "",
    val frozen: Boolean = false,
    val monthlyLimitCents: Long = 200_000L,
    val showCardNumber: Boolean = false,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedTheme(): CardFinishTheme = CardFinishTheme.fromRaw(finishTheme)
}

@Keep
@IgnoreExtraProperties
data class PeerIou(
    @DocumentId val id: String = "",
    val peerName: String = "",
    val peerIdentifier: String = "",
    val direction: String = IouDirection.OWED_TO_ME.name,
    val amountCents: Long = 0L,
    val splitTotalCents: Long = 0L,
    val note: String = "",
    val status: String = IouStatus.OPEN.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedDirection(): IouDirection = IouDirection.fromRaw(direction)
    fun parsedStatus(): IouStatus = IouStatus.fromRaw(status)
}

fun formatCents(cents: Long): String {
    val formatter = NumberFormat.getCurrencyInstance(Locale.US)
    return formatter.format(cents / 100.0)
}

fun computeRoundUpCents(amountCents: Long, incrementCents: Long): Long {
    if (amountCents <= 0L || incrementCents <= 0L) return 0L
    val remainder = amountCents % incrementCents
    return if (remainder == 0L) 0L else incrementCents - remainder
}

fun normalizeCashtag(raw: String): String {
    return raw.trim()
        .removePrefix("$")
        .lowercase(Locale.US)
        .replace(Regex("[^a-z0-9_]"), "")
        .take(30)
}

fun classifyRecipientIdentifier(raw: String): RecipientType {
    val trimmed = raw.trim()
    return when {
        trimmed.contains("@") && trimmed.contains(".") -> RecipientType.EMAIL
        trimmed.count { it.isDigit() } >= 7 &&
            trimmed.all { it.isDigit() || it in setOf('+', '-', '(', ')', ' ', '.') } -> RecipientType.PHONE
        else -> RecipientType.USERNAME
    }
}
