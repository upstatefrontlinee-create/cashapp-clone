package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.IouDirection
import com.example.model.IouStatus
import com.example.model.P2pKind
import com.example.model.P2pStatus
import com.example.model.P2pTransfer
import com.example.model.PeerIou
import com.example.model.SavingsBucket
import com.example.model.TxType
import com.example.model.UserWalletProfile
import com.example.model.WalletTransaction
import com.example.model.formatCents
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberPending
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.CoralOutflow
import com.example.ui.theme.MintContainer
import com.example.ui.theme.MintInk
import com.example.ui.theme.MintSoft
import com.example.ui.theme.MossOutline
import com.example.ui.theme.NeonMint
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.AiUiState

private enum class ActivityFilter(val label: String) {
    ALL("All"),
    P2P("P2P & Requests"),
    IOUS("IOUs"),
    BUDGET("Wallet Log")
}

@Composable
fun ActivityAndAiScreen(
    currentUid: String,
    profile: UserWalletProfile?,
    transfers: List<P2pTransfer>,
    transactions: List<WalletTransaction>,
    ious: List<PeerIou>,
    buckets: List<SavingsBucket>,
    aiUiState: AiUiState,
    isBusy: Boolean,
    onClaimP2p: (P2pTransfer) -> Unit,
    onPayRequest: (P2pTransfer) -> Unit,
    onDeclineOrCancel: (P2pTransfer) -> Unit,
    onMarkExternalSettled: (P2pTransfer) -> Unit,
    onSettleIou: (PeerIou) -> Unit,
    onAskAi: (String) -> Unit,
    onResetAi: () -> Unit
) {
    var filter by remember { mutableStateOf(ActivityFilter.ALL) }
    var showAiSheet by remember { mutableStateOf(false) }

    val pendingTransfers = remember(transfers) {
        transfers.filter {
            it.parsedStatus() == P2pStatus.PENDING_CLAIM || it.parsedStatus() == P2pStatus.PENDING_PAYMENT
        }
    }
    val openIous = remember(ious) { ious.filter { it.parsedStatus() == IouStatus.OPEN } }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Activity", style = MaterialTheme.typography.headlineLarge)
                    if (pendingTransfers.isNotEmpty()) {
                        Surface(color = AmberContainer, shape = CircleShape) {
                            Text(
                                text = "${pendingTransfers.size} Pending",
                                style = MaterialTheme.typography.labelMedium,
                                color = AmberPending,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            // High-Thinking AI Strategist Banner
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.large)
                        .background(
                            Brush.horizontalGradient(
                                listOf(MintContainer, ObsidianElevated)
                            )
                        )
                        .border(1.dp, NeonMint.copy(alpha = 0.5f), MaterialTheme.shapes.large)
                        .clickable { showAiSheet = true }
                        .padding(16.dp)
                        .testTag("open_ai_strategist_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .background(NeonMint, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = MintInk)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.ai_strategist_title), style = MaterialTheme.typography.titleMedium, color = NeonMint)
                            Text(stringResource(R.string.ai_strategist_subtitle), style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                        }
                    }
                }
            }

            // Filter Pills
            item {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ActivityFilter.entries.forEach { f ->
                        FilterChip(
                            selected = filter == f,
                            onClick = { filter = f },
                            label = { Text(f.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = NeonMint,
                                selectedLabelColor = MintInk
                            )
                        )
                    }
                }
            }

            // P2P Transfers & Requests
            if (filter == ActivityFilter.ALL || filter == ActivityFilter.P2P) {
                if (transfers.isNotEmpty()) {
                    item {
                        Text("Mock P2P Transfers & Requests", style = MaterialTheme.typography.titleMedium, color = TextSecondary)
                    }
                    items(transfers, key = { "p2p_${it.id}" }) { tx ->
                        P2pTransferCard(
                            transfer = tx,
                            currentUid = currentUid,
                            isBusy = isBusy,
                            onClaim = { onClaimP2p(tx) },
                            onPay = { onPayRequest(tx) },
                            onDeclineOrCancel = { onDeclineOrCancel(tx) },
                            onMarkExternalSettled = { onMarkExternalSettled(tx) }
                        )
                    }
                }
            }

            // Peer IOUs
            if (filter == ActivityFilter.ALL || filter == ActivityFilter.IOUS) {
                if (ious.isNotEmpty()) {
                    item {
                        Text("Peer Split IOUs (${openIous.size} open)", style = MaterialTheme.typography.titleMedium, color = TextSecondary)
                    }
                    items(ious, key = { "iou_${it.id}" }) { iou ->
                        IouCard(iou = iou, onSettle = { onSettleIou(iou) })
                    }
                }
            }

            // Personal Wallet Transactions
            if (filter == ActivityFilter.ALL || filter == ActivityFilter.BUDGET) {
                if (transactions.isNotEmpty()) {
                    item {
                        Text("Ledger History", style = MaterialTheme.typography.titleMedium, color = TextSecondary)
                    }
                    items(transactions, key = { "tx_${it.id}" }) { item ->
                        WalletTransactionRow(tx = item)
                    }
                }
            }

            if (transfers.isEmpty() && transactions.isEmpty() && ious.isEmpty()) {
                item {
                    Surface(
                        color = ObsidianSurface,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MossOutline, MaterialTheme.shapes.large)
                    ) {
                        Column(
                            modifier = Modifier.padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.ReceiptLong, contentDescription = null, tint = NeonMint, modifier = Modifier.size(36.dp))
                            Text("No activity yet", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Send or request mock cash on the Pay tab, or log an expense to see your timeline.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(18.dp)) }
        }
    }

    if (showAiSheet) {
        AiStrategistSheet(
            aiUiState = aiUiState,
            onDismiss = { showAiSheet = false },
            onAsk = onAskAi,
            onReset = onResetAi
        )
    }
}

@Composable
private fun P2pTransferCard(
    transfer: P2pTransfer,
    currentUid: String,
    isBusy: Boolean,
    onClaim: () -> Unit,
    onPay: () -> Unit,
    onDeclineOrCancel: () -> Unit,
    onMarkExternalSettled: () -> Unit
) {
    val isSender = transfer.senderUid == currentUid
    val kind = transfer.parsedKind()
    val status = transfer.parsedStatus()
    val peerLabel = if (isSender) transfer.recipientIdentifier else "$${transfer.senderTag}"
    val initials = peerLabel.removePrefix("$").take(2).uppercase()

    val isPositiveInflow = (!isSender && kind == P2pKind.SEND) || (isSender && kind == P2pKind.REQUEST && status == P2pStatus.COMPLETED)

    Surface(
        color = ObsidianSurface,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MossOutline, MaterialTheme.shapes.large)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(ObsidianElevated, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(initials, style = MaterialTheme.typography.titleMedium, color = NeonMint)
                }

                Column(modifier = Modifier.weight(1f)) {
                    val actionDesc = when {
                        isSender && kind == P2pKind.SEND -> "Paid $peerLabel"
                        !isSender && kind == P2pKind.SEND -> "Received from $peerLabel"
                        isSender && kind == P2pKind.REQUEST -> "Requested from $peerLabel"
                        else -> "$peerLabel requested"
                    }
                    Text(actionDesc, style = MaterialTheme.typography.titleMedium)
                    if (transfer.note.isNotBlank()) {
                        Text(
                            text = "\"${transfer.note}\"",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                    Text(
                        text = "${transfer.parsedRecipientType().label} • ${statusLabel(status)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor(status)
                    )
                }

                Text(
                    text = (if (isPositiveInflow) "+" else "") + formatCents(transfer.amountCents),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isPositiveInflow) NeonMint else TextPrimary
                )
            }

            // Actionable buttons for pending P2P states
            if (!isSender && kind == P2pKind.SEND && status == P2pStatus.PENDING_CLAIM) {
                Button(
                    onClick = onClaim,
                    enabled = !isBusy,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = NeonMint, contentColor = MintInk),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("claim_p2p_button")
                ) {
                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("Claim ${formatCents(transfer.amountCents)}", fontWeight = FontWeight.Bold)
                }
            } else if (!isSender && kind == P2pKind.REQUEST && status == P2pStatus.PENDING_PAYMENT) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = onDeclineOrCancel,
                        enabled = !isBusy,
                        shape = CircleShape,
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("Decline")
                    }
                    Button(
                        onClick = onPay,
                        enabled = !isBusy,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = NeonMint, contentColor = MintInk),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text("Pay ${formatCents(transfer.amountCents)}", fontWeight = FontWeight.Bold)
                    }
                }
            } else if (isSender && kind == P2pKind.REQUEST && status == P2pStatus.PENDING_PAYMENT) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = onDeclineOrCancel,
                        enabled = !isBusy,
                        shape = CircleShape,
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) { Text("Cancel") }
                    if (transfer.recipientUid == null) {
                        Button(
                            onClick = onMarkExternalSettled,
                            enabled = !isBusy,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(containerColor = NeonMint, contentColor = MintInk),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) { Text("Mark Paid", fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }
    }
}

@Composable
private fun IouCard(iou: PeerIou, onSettle: () -> Unit) {
    val open = iou.parsedStatus() == IouStatus.OPEN
    val owedToMe = iou.parsedDirection() == IouDirection.OWED_TO_ME
    Surface(
        color = ObsidianSurface,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MossOutline, MaterialTheme.shapes.large)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (owedToMe) "${iou.peerName} owes you" else "You owe ${iou.peerName}",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(iou.note, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                Text(
                    text = if (open) "OPEN SPLIT IOU" else "SETTLED",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (open) AmberPending else MintSoft
                )
            }
            Text(
                text = formatCents(iou.amountCents),
                style = MaterialTheme.typography.titleMedium,
                color = if (owedToMe) NeonMint else CoralOutflow
            )
            if (open) {
                OutlinedButton(onClick = onSettle, shape = CircleShape) {
                    Text("Settle", color = NeonMint)
                }
            }
        }
    }
}

@Composable
private fun WalletTransactionRow(tx: WalletTransaction) {
    val type = tx.parsedType()
    val positive = type == TxType.INCOME || type == TxType.P2P_RECEIVED
    Surface(
        color = ObsidianSurface,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MossOutline, MaterialTheme.shapes.medium)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(tx.category, style = MaterialTheme.typography.titleMedium)
                val subtitle = listOfNotNull(
                    tx.counterparty?.takeIf { it.isNotBlank() },
                    tx.note.takeIf { it.isNotBlank() },
                    if (tx.roundUpCents > 0L) "+${formatCents(tx.roundUpCents)} round-up" else null
                ).joinToString(" • ")
                if (subtitle.isNotBlank()) {
                    Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                }
            }
            Text(
                text = (if (positive) "+" else "-") + formatCents(tx.amountCents),
                style = MaterialTheme.typography.titleMedium,
                color = if (positive) NeonMint else TextPrimary
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AiStrategistSheet(
    aiUiState: AiUiState,
    onDismiss: () -> Unit,
    onAsk: (String) -> Unit,
    onReset: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var prompt by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ObsidianSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("AI Financial Strategist", style = MaterialTheme.typography.headlineMedium, color = NeonMint)
                    Text("High-Thinking budget & goal planning", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                }
                if (aiUiState !is AiUiState.Idle) {
                    OutlinedButton(onClick = onReset, shape = CircleShape) { Text("Clear") }
                }
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "Run a deep audit of my spending, round-up settings, and savings goals.",
                    "What is the fastest way to reach all my savings buckets without hurting cashflow?",
                    "Analyze my P2P transfers and open IOUs and suggest a weekly settlement plan."
                ).forEachIndexed { idx, q ->
                    val label = when (idx) {
                        0 -> "Deep Budget Audit"
                        1 -> "Optimize Buckets"
                        else -> "P2P & IOU Plan"
                    }
                    FilterChip(
                        selected = false,
                        onClick = {
                            prompt = q
                            onAsk(q)
                        },
                        label = { Text(label) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    label = { Text("Ask a complex finance question") },
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = { onAsk(prompt) },
                    enabled = prompt.isNotBlank() && aiUiState !is AiUiState.Loading,
                    modifier = Modifier.testTag("ai_send_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send question to AI", tint = NeonMint)
                }
            }

            when (aiUiState) {
                AiUiState.Idle -> {
                    Surface(color = ObsidianElevated, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Tap a quick prompt or ask anything about your virtual balance, round-up rules, or peer IOUs.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
                AiUiState.Loading -> {
                    Surface(color = ObsidianElevated, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), color = NeonMint, strokeWidth = 2.5.dp)
                            Text("Thinking deeply about your wallet strategy...", style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
                is AiUiState.Streaming -> {
                    Surface(color = ObsidianElevated, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = aiUiState.text,
                            style = MaterialTheme.typography.bodyLarge,
                            color = TextPrimary,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
                is AiUiState.Success -> {
                    Surface(color = ObsidianElevated, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = aiUiState.text,
                            style = MaterialTheme.typography.bodyLarge,
                            color = TextPrimary,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
                is AiUiState.Error -> {
                    Surface(color = CoralContainer, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = aiUiState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = CoralOutflow,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

private fun statusLabel(status: P2pStatus): String = when (status) {
    P2pStatus.PENDING_CLAIM -> "Waiting to claim"
    P2pStatus.PENDING_PAYMENT -> "Pending payment"
    P2pStatus.COMPLETED -> "Completed"
    P2pStatus.DECLINED -> "Declined / Cancelled"
    P2pStatus.EXTERNAL_MOCK -> "Mock transfer sent"
}

private fun statusColor(status: P2pStatus) = when (status) {
    P2pStatus.PENDING_CLAIM, P2pStatus.PENDING_PAYMENT -> AmberPending
    P2pStatus.COMPLETED, P2pStatus.EXTERNAL_MOCK -> MintSoft
    P2pStatus.DECLINED -> CoralOutflow
}
