package com.example.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.CashtagHandle
import com.example.model.P2pKind
import com.example.model.RecipientType
import com.example.model.SavedContact
import com.example.model.SavingsBucket
import com.example.model.UserWalletProfile
import com.example.model.classifyRecipientIdentifier
import com.example.model.computeRoundUpCents
import com.example.model.formatCents
import com.example.model.normalizeCashtag
import com.example.ui.theme.MintContainer
import com.example.ui.theme.MintInk
import com.example.ui.theme.MintSoft
import com.example.ui.theme.MossOutline
import com.example.ui.theme.NeonMint
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay

private enum class PadMode { P2P, BUDGET }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoneyPadScreen(
    profile: UserWalletProfile?,
    buckets: List<SavingsBucket>,
    contacts: List<SavedContact>,
    lookedUpHandle: CashtagHandle?,
    isBusy: Boolean,
    onLookupCashtag: (String) -> Unit,
    onUpdateCashtag: (String, (Boolean) -> Unit) -> Unit,
    onSendOrRequestP2p: (
        kind: P2pKind,
        amountCents: Long,
        rawRecipient: String,
        explicitType: RecipientType?,
        note: String,
        applyRoundUp: Boolean,
        saveContact: Boolean,
        onSuccess: () -> Unit
    ) -> Unit,
    onRecordBudget: (
        isExpense: Boolean,
        amountCents: Long,
        category: String,
        note: String,
        applyRoundUp: Boolean,
        onSuccess: () -> Unit
    ) -> Unit,
    onSignOut: () -> Unit
) {
    var padInput by remember { mutableStateOf("0") }
    var padMode by remember { mutableStateOf(PadMode.P2P) }
    var pulseKey by remember { mutableStateOf(0) }
    var activeP2pKind by remember { mutableStateOf<P2pKind?>(null) }
    var activeBudgetIsExpense by remember { mutableStateOf<Boolean?>(null) }
    var showCashtagDialog by remember { mutableStateOf(false) }

    val pulseScale by animateFloatAsState(
        targetValue = if (pulseKey > 0) 1.04f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "padScale"
    )
    LaunchedEffect(pulseKey) {
        if (pulseKey > 0) {
            delay(110)
            pulseKey = 0
        }
    }

    val amountCents = remember(padInput) { parsePadInputToCents(padInput) }
    val targetBucket = remember(profile, buckets) {
        buckets.firstOrNull { it.id == profile?.targetBucketId } ?: buckets.firstOrNull()
    }
    val roundUpPreview = remember(amountCents, profile, targetBucket) {
        if (amountCents > 0L && profile != null && targetBucket != null) {
            computeRoundUpCents(amountCents, profile.roundUpIncrementCents)
        } else 0L
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar: $cashtag + virtual balance + sign-out
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = ObsidianSurface,
                    shape = CircleShape,
                    modifier = Modifier
                        .border(1.dp, MossOutline, CircleShape)
                        .clip(CircleShape)
                        .clickable { showCashtagDialog = true }
                        .testTag("edit_cashtag_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "$${profile?.cashtag ?: "loading"}",
                            style = MaterialTheme.typography.labelLarge,
                            color = NeonMint
                        )
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = "Edit cashtag",
                            tint = TextSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        color = MintContainer,
                        shape = CircleShape
                    ) {
                        Text(
                            text = formatCents(profile?.balanceCents ?: 0L),
                            style = MaterialTheme.typography.labelLarge,
                            color = MintSoft,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                    IconButton(
                        onClick = onSignOut,
                        modifier = Modifier.testTag("sign_out_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Logout,
                            contentDescription = "Sign out",
                            tint = TextSecondary
                        )
                    }
                }
            }

            // Mode toggle + virtual disclaimer pill
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = padMode == PadMode.P2P,
                        onClick = { padMode = PadMode.P2P },
                        label = { Text("Mock P2P") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = NeonMint,
                            selectedLabelColor = MintInk
                        ),
                        modifier = Modifier.testTag("mode_p2p_chip")
                    )
                    FilterChip(
                        selected = padMode == PadMode.BUDGET,
                        onClick = { padMode = PadMode.BUDGET },
                        label = { Text("Budget Log") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = NeonMint,
                            selectedLabelColor = MintInk
                        ),
                        modifier = Modifier.testTag("mode_budget_chip")
                    )
                }

                // Giant Cash App style $0 Display
                Text(
                    text = formatPadDisplay(padInput),
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (padInput.length > 7) 44.sp else 58.sp,
                    color = if (amountCents > 0L) NeonMint else TextPrimary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.scale(pulseScale)
                )

                if (roundUpPreview > 0L && targetBucket != null) {
                    Text(
                        text = "Round-up option: +${formatCents(roundUpPreview)} → ${targetBucket.name}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MintSoft
                    )
                } else {
                    Text(
                        text = "Virtual balance • No real money",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
            }

            // Quick amount preset pills
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
            ) {
                listOf("10", "25", "50", "100").forEach { preset ->
                    Surface(
                        color = ObsidianSurface,
                        shape = CircleShape,
                        modifier = Modifier
                            .border(1.dp, MossOutline, CircleShape)
                            .clip(CircleShape)
                            .clickable {
                                padInput = preset
                                pulseKey++
                            }
                    ) {
                        Text(
                            text = "$$preset",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                    }
                }
            }

            // Signature 4x3 Numeric Keypad
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val rows = listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9"),
                    listOf(".", "0", "DEL")
                )
                rows.forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        row.forEach { key ->
                            PadKeyButton(
                                label = key,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    padInput = applyPadKey(padInput, key)
                                    pulseKey++
                                }
                            )
                        }
                    }
                }
            }

            // Bottom Dual Action Pills (Request / Pay or Expense / Income)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (padMode == PadMode.P2P) {
                    OutlinedButton(
                        onClick = { activeP2pKind = P2pKind.REQUEST },
                        enabled = amountCents > 0L && !isBusy,
                        shape = CircleShape,
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp)
                            .testTag("p2p_request_button")
                    ) {
                        Text(
                            text = "Request",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (amountCents > 0L) TextPrimary else TextSecondary
                        )
                    }

                    Button(
                        onClick = { activeP2pKind = P2pKind.SEND },
                        enabled = amountCents > 0L && !isBusy,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NeonMint,
                            contentColor = MintInk
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp)
                            .testTag("p2p_pay_button")
                    ) {
                        Text(
                            text = "Pay",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    OutlinedButton(
                        onClick = { activeBudgetIsExpense = true },
                        enabled = amountCents > 0L && !isBusy,
                        shape = CircleShape,
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp)
                            .testTag("log_expense_button")
                    ) {
                        Text(
                            text = "Log Expense",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (amountCents > 0L) TextPrimary else TextSecondary
                        )
                    }

                    Button(
                        onClick = { activeBudgetIsExpense = false },
                        enabled = amountCents > 0L && !isBusy,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NeonMint,
                            contentColor = MintInk
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp)
                            .testTag("add_income_button")
                    ) {
                        Text(
                            text = "Add Income",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }

    // P2P Send / Request Modal Bottom Sheet
    val kindToSheet = activeP2pKind
    if (kindToSheet != null) {
        P2pTransferSheet(
            kind = kindToSheet,
            amountCents = amountCents,
            roundUpPreviewCents = roundUpPreview,
            targetBucketName = targetBucket?.name,
            contacts = contacts,
            lookedUpHandle = lookedUpHandle,
            isBusy = isBusy,
            onLookupCashtag = onLookupCashtag,
            onDismiss = { activeP2pKind = null },
            onSubmit = { recipient, type, note, applyRoundUp, saveContact ->
                onSendOrRequestP2p(
                    kindToSheet,
                    amountCents,
                    recipient,
                    type,
                    note,
                    applyRoundUp,
                    saveContact
                ) {
                    activeP2pKind = null
                    padInput = "0"
                }
            }
        )
    }

    // Budget Expense / Income Modal Bottom Sheet
    val budgetExpenseFlag = activeBudgetIsExpense
    if (budgetExpenseFlag != null) {
        BudgetEntrySheet(
            isExpense = budgetExpenseFlag,
            amountCents = amountCents,
            roundUpPreviewCents = roundUpPreview,
            targetBucketName = targetBucket?.name,
            isBusy = isBusy,
            onDismiss = { activeBudgetIsExpense = null },
            onSubmit = { category, note, applyRoundUp ->
                onRecordBudget(budgetExpenseFlag, amountCents, category, note, applyRoundUp) {
                    activeBudgetIsExpense = null
                    padInput = "0"
                }
            }
        )
    }

    // Edit $cashtag Dialog
    if (showCashtagDialog && profile != null) {
        var tagInput by remember(profile.cashtag) { mutableStateOf(profile.cashtag) }
        AlertDialog(
            onDismissRequest = { showCashtagDialog = false },
            containerColor = ObsidianSurface,
            title = { Text("Edit your \$cashtag") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Friends can send or request mock balances using your \$cashtag.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    OutlinedTextField(
                        value = tagInput,
                        onValueChange = { tagInput = normalizeCashtag(it) },
                        label = { Text("Username / Cashtag") },
                        prefix = { Text("$", color = NeonMint) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateCashtag(tagInput) { ok ->
                            if (ok) showCashtagDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NeonMint, contentColor = MintInk)
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showCashtagDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun PadKeyButton(
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(58.dp)
            .clip(RoundedCornerShapeCompat)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (label == "DEL") {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Backspace,
                contentDescription = "Backspace",
                tint = TextPrimary,
                modifier = Modifier.size(24.dp)
            )
        } else {
            Text(
                text = label,
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 26.sp,
                color = TextPrimary
            )
        }
    }
}

private val RoundedCornerShapeCompat = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun P2pTransferSheet(
    kind: P2pKind,
    amountCents: Long,
    roundUpPreviewCents: Long,
    targetBucketName: String?,
    contacts: List<SavedContact>,
    lookedUpHandle: CashtagHandle?,
    isBusy: Boolean,
    onLookupCashtag: (String) -> Unit,
    onDismiss: () -> Unit,
    onSubmit: (String, RecipientType, String, Boolean, Boolean) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var recipient by remember { mutableStateOf("") }
    var explicitType by remember { mutableStateOf<RecipientType?>(null) }
    var note by remember { mutableStateOf("") }
    var applyRoundUp by remember { mutableStateOf(roundUpPreviewCents > 0L) }
    var saveContact by remember { mutableStateOf(false) }

    val activeType = explicitType ?: classifyRecipientIdentifier(recipient)

    LaunchedEffect(recipient, activeType) {
        if (activeType == RecipientType.USERNAME && normalizeCashtag(recipient).length >= 3) {
            onLookupCashtag(recipient)
        }
    }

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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = if (kind == P2pKind.SEND) {
                    "Pay ${formatCents(amountCents)} (Mock)"
                } else {
                    "Request ${formatCents(amountCents)} (Mock)"
                },
                style = MaterialTheme.typography.headlineMedium,
                color = NeonMint
            )

            // Saved quick contacts
            if (contacts.isNotEmpty()) {
                Text(
                    text = "Quick Contacts",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextSecondary
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    contacts.forEach { contact ->
                        FilterChip(
                            selected = recipient == contact.identifier,
                            onClick = {
                                recipient = contact.identifier
                                explicitType = contact.parsedType()
                            },
                            label = { Text(contact.label) }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = recipient,
                onValueChange = {
                    recipient = it
                    explicitType = null
                },
                label = { Text("To: \$cashtag, email, or phone") },
                placeholder = { Text("\$alex, alex@mail.com, or +15550199") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("p2p_recipient_input")
            )

            // Identifier Type Chips
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RecipientType.entries.forEach { type ->
                    FilterChip(
                        selected = activeType == type,
                        onClick = { explicitType = type },
                        label = { Text(type.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MintContainer,
                            selectedLabelColor = MintSoft
                        )
                    )
                }
            }

            // Live lookup indicator for registered $cashtag handles
            if (activeType == RecipientType.USERNAME && normalizeCashtag(recipient).length >= 3) {
                val match = lookedUpHandle?.takeIf {
                    it.cashtag.equals(normalizeCashtag(recipient), ignoreCase = true)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = if (match != null) NeonMint else TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (match != null) {
                            "Verified CashAppk user: ${match.displayName} ($${match.cashtag})"
                        } else {
                            "Unregistered handle — will log as a mock external transfer"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (match != null) MintSoft else TextSecondary
                    )
                }
            }

            OutlinedTextField(
                value = note,
                onValueChange = { if (it.length <= 140) note = it },
                label = { Text("Payment note (For)") },
                placeholder = { Text("Dinner, concert tickets, rent...") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("p2p_note_input")
            )

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("🍕 Dinner", "🎟️ Tickets", "☕ Coffee", "🏠 Rent", "🚗 Ride").forEach { tag ->
                    Surface(
                        color = ObsidianElevated,
                        shape = CircleShape,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { note = tag }
                    ) {
                        Text(
                            text = tag,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            if (kind == P2pKind.SEND && roundUpPreviewCents > 0L && targetBucketName != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Round up +${formatCents(roundUpPreviewCents)}", style = MaterialTheme.typography.labelLarge)
                        Text("Auto-save spare change to $targetBucketName", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    }
                    Switch(
                        checked = applyRoundUp,
                        onCheckedChange = { applyRoundUp = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = MintInk, checkedTrackColor = NeonMint)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.PersonAdd, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp))
                    Text("Save to Quick Contacts", style = MaterialTheme.typography.bodyLarge)
                }
                Switch(
                    checked = saveContact,
                    onCheckedChange = { saveContact = it },
                    colors = SwitchDefaults.colors(checkedThumbColor = MintInk, checkedTrackColor = NeonMint)
                )
            }

            Button(
                onClick = { onSubmit(recipient, activeType, note, applyRoundUp, saveContact) },
                enabled = recipient.isNotBlank() && !isBusy,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = NeonMint, contentColor = MintInk),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .testTag("p2p_confirm_button")
            ) {
                Text(
                    text = if (kind == P2pKind.SEND) "Send Mock ${formatCents(amountCents)}" else "Request ${formatCents(amountCents)}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BudgetEntrySheet(
    isExpense: Boolean,
    amountCents: Long,
    roundUpPreviewCents: Long,
    targetBucketName: String?,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (String, String, Boolean) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val categories = if (isExpense) {
        listOf("Food", "Shopping", "Transport", "Bills", "Fun", "Other")
    } else {
        listOf("Paycheck", "Freelance", "Gift", "Refund", "Bonus")
    }
    var selectedCategory by remember { mutableStateOf(categories.first()) }
    var note by remember { mutableStateOf("") }
    var applyRoundUp by remember { mutableStateOf(isExpense && roundUpPreviewCents > 0L) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ObsidianSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = if (isExpense) "Log Expense ${formatCents(amountCents)}" else "Add Income ${formatCents(amountCents)}",
                style = MaterialTheme.typography.headlineMedium,
                color = NeonMint
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                categories.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        label = { Text(cat) }
                    )
                }
            }
            OutlinedTextField(
                value = note,
                onValueChange = { if (it.length <= 140) note = it },
                label = { Text("Note (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (isExpense && roundUpPreviewCents > 0L && targetBucketName != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Round up +${formatCents(roundUpPreviewCents)}", style = MaterialTheme.typography.labelLarge)
                        Text("Save spare change to $targetBucketName", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    }
                    Switch(
                        checked = applyRoundUp,
                        onCheckedChange = { applyRoundUp = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = MintInk, checkedTrackColor = NeonMint)
                    )
                }
            }
            Button(
                onClick = { onSubmit(selectedCategory, note, applyRoundUp) },
                enabled = !isBusy,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = NeonMint, contentColor = MintInk),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .testTag("budget_confirm_button")
            ) {
                Text(
                    text = if (isExpense) "Save Expense" else "Save Income",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

private fun applyPadKey(current: String, key: String): String {
    if (key == "DEL") {
        val next = current.dropLast(1)
        return if (next.isEmpty() || next == "0.") "0" else next
    }
    if (key == ".") {
        return if (current.contains(".")) current else "$current."
    }
    if (current.contains(".")) {
        val decimals = current.substringAfter(".")
        if (decimals.length >= 2) return current
    }
    if (current.length >= 9) return current
    return if (current == "0") key else current + key
}

private fun parsePadInputToCents(input: String): Long {
    val value = input.toDoubleOrNull() ?: return 0L
    return kotlin.math.round(value * 100.0).toLong().coerceAtLeast(0L)
}

private fun formatPadDisplay(input: String): String {
    if (input.contains(".")) return "$$input"
    val num = input.toLongOrNull() ?: 0L
    val formatted = java.text.NumberFormat.getIntegerInstance(java.util.Locale.US).format(num)
    return "$$formatted"
}
