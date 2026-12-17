package com.example.data

import android.util.Log
import com.example.model.IouStatus
import com.example.model.P2pStatus
import com.example.model.P2pTransfer
import com.example.model.PeerIou
import com.example.model.SavingsBucket
import com.example.model.TxType
import com.example.model.UserWalletProfile
import com.example.model.WalletTransaction
import com.example.model.formatCents
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout

private const val TAG = "AiStrategistRepo"
private const val PRIMARY_TIMEOUT_MS = 40_000L
private const val FALLBACK_TIMEOUT_MS = 20_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class AiStrategistRepository {

    private val systemPrompt = content {
        text(
            "You are the CashAppk AI Financial Strategist. You advise users on their virtual wallet, " +
                "mock peer-to-peer transfers, savings buckets, round-up settings, and split-bill IOUs. " +
                "Keep answers practical, structured with clear short headings and concise bullet points " +
                "using plain text (no raw markdown tables or excessive symbols), and use exact dollar amounts from their data."
        )
    }

    // Per user feature requirement: gemini-4-carbon with ThinkingLevel.HIGH and NO maxOutputTokens set.
    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-carbon",
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.HIGH
                }
            },
            systemInstruction = systemPrompt
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            },
            systemInstruction = systemPrompt
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary gemini-4-carbon timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary gemini-4-carbon hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    fun streamFinancialStrategy(
        question: String,
        profile: UserWalletProfile?,
        buckets: List<SavingsBucket>,
        transactions: List<WalletTransaction>,
        transfers: List<P2pTransfer>,
        ious: List<PeerIou>
    ): Flow<String> = flow {
        val contextSummary = buildWalletSnapshotPrompt(
            question = question,
            profile = profile,
            buckets = buckets,
            transactions = transactions,
            transfers = transfers,
            ious = ious
        )

        val accumulated = StringBuilder()
        var emittedAny = false

        runWithFallback { model ->
            accumulated.clear()
            model.generateContentStream(contextSummary).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    emittedAny = true
                    emit(accumulated.toString())
                }
            }
        }

        if (!emittedAny && accumulated.isBlank()) {
            throw IllegalStateException("AI Strategist returned an empty response.")
        }
    }

    private fun buildWalletSnapshotPrompt(
        question: String,
        profile: UserWalletProfile?,
        buckets: List<SavingsBucket>,
        transactions: List<WalletTransaction>,
        transfers: List<P2pTransfer>,
        ious: List<PeerIou>
    ): String {
        val balance = formatCents(profile?.balanceCents ?: 0L)
        val roundUpRule = formatCents(profile?.roundUpIncrementCents ?: 100L)
        val totalBucketSaved = buckets.sumOf { it.currentCents }
        val totalBucketGoal = buckets.sumOf { it.goalCents }
        val expenseSum = transactions.filter { it.parsedType() == TxType.EXPENSE }.sumOf { it.amountCents }
        val p2pSentSum = transactions.filter { it.parsedType() == TxType.P2P_SENT }.sumOf { it.amountCents }
        val pendingCount = transfers.count {
            it.parsedStatus() == P2pStatus.PENDING_CLAIM || it.parsedStatus() == P2pStatus.PENDING_PAYMENT
        }
        val openIous = ious.filter { it.parsedStatus() == IouStatus.OPEN }
        val openIouSum = openIous.sumOf { it.amountCents }

        val bucketLines = if (buckets.isEmpty()) "None" else buckets.joinToString("; ") {
            "${it.name}: ${formatCents(it.currentCents)} / ${formatCents(it.goalCents)}"
        }
        val recentCategories = transactions.take(12).groupBy { it.category }
            .mapValues { (_, list) -> list.sumOf { it.amountCents } }
            .entries.joinToString(", ") { "${it.key}: ${formatCents(it.value)}" }

        return """
            User Wallet Snapshot:
            - Cashtag: $${profile?.cashtag ?: "unknown"}
            - Virtual Balance: $balance
            - Round-Up Increment: $roundUpRule
            - Savings Buckets Total: ${formatCents(totalBucketSaved)} of ${formatCents(totalBucketGoal)} ($bucketLines)
            - Logged Expenses: ${formatCents(expenseSum)}
            - Mock P2P Sent: ${formatCents(p2pSentSum)}
            - Pending P2P Transfers/Requests: $pendingCount
            - Open Peer IOUs: ${openIous.size} totaling ${formatCents(openIouSum)}
            - Recent Categories: ${recentCategories.ifBlank { "None yet" }}

            User Request:
            $question
        """.trimIndent()
    }
}
