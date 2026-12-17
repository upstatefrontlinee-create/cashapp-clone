package com.example.ui

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Savings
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.model.SavingsBucket
import com.example.model.UserWalletProfile
import com.example.model.formatCents
import com.example.ui.theme.CyanHolo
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

@Composable
fun WalletBucketsScreen(
    profile: UserWalletProfile?,
    buckets: List<SavingsBucket>,
    isBusy: Boolean,
    onTopUpBalance: (Long) -> Unit,
    onUpdateRoundUpSettings: (Long, String?) -> Unit,
    onCreateBucket: (String, String, String, Long, () -> Unit) -> Unit,
    onTransferBucket: (SavingsBucket, Long, Boolean, () -> Unit) -> Unit,
    onDeleteBucket: (String) -> Unit,
    onCreateSplitBill: (List<Pair<String, Long>>, Long, String, Boolean, () -> Unit) -> Unit
) {
    var showTopUpDialog by remember { mutableStateOf(false) }
    var showNewBucketDialog by remember { mutableStateOf(false) }
    var transferTargetBucket by remember { mutableStateOf<SavingsBucket?>(null) }
    var showSplitSheet by remember { mutableStateOf(false) }

    val totalSaved = remember(buckets) { buckets.sumOf { it.currentCents } }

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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Money", style = MaterialTheme.typography.headlineLarge)
                    Surface(
                        color = ObsidianSurface,
                        shape = CircleShape,
                        modifier = Modifier.border(1.dp, MossOutline, CircleShape)
                    ) {
                        Text(
                            text = "$${profile?.cashtag ?: "..."}",
                            style = MaterialTheme.typography.labelLarge,
                            color = NeonMint,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            item {
                // Cash App-inspired Money Balance Card
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.extraLarge)
                        .background(
                            Brush.linearGradient(
                                colors = listOf(ObsidianSurface, ObsidianElevated)
                            )
                        )
                        .border(1.dp, MossOutline, MaterialTheme.shapes.extraLarge)
                        .padding(22.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "CashAppk balance",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextSecondary
                            )
                            Surface(color = MintContainer, shape = CircleShape) {
                                Text(
                                    text = "VIRTUAL • NO LIMITS",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MintSoft,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Text(
                            text = formatCents(profile?.balanceCents ?: 0L),
                            style = MaterialTheme.typography.displayLarge,
                            color = TextPrimary
                        )

                        Text(
                            text = "Account •••• 4829   Routing •••• 010",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { showTopUpDialog = true },
                                enabled = !isBusy,
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ObsidianElevated,
                                    contentColor = TextPrimary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .border(1.dp, MossOutline, CircleShape)
                                    .testTag("top_up_button")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp), tint = NeonMint)
                                Spacer(modifier = Modifier.size(6.dp))
                                Text("Add Cash", fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = { showSplitSheet = true },
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = NeonMint,
                                    contentColor = MintInk
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("open_split_calculator_button")
                            ) {
                                Icon(Icons.Filled.CallSplit, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(6.dp))
                                Text("Split Bill", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Cash App-style 2-column summary tiles
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        color = ObsidianSurface,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier
                            .weight(1f)
                            .border(1.dp, MossOutline, MaterialTheme.shapes.large)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("Savings", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                            Text(formatCents(totalSaved), style = MaterialTheme.typography.headlineMedium, color = NeonMint)
                            Text("${buckets.size} active buckets", style = MaterialTheme.typography.labelSmall, color = MintSoft)
                        }
                    }
                    Surface(
                        color = ObsidianSurface,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier
                            .weight(1f)
                            .border(1.dp, MossOutline, MaterialTheme.shapes.large)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("Round-Ups", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                            Text(
                                text = formatCents(profile?.roundUpIncrementCents ?: 100L),
                                style = MaterialTheme.typography.headlineMedium,
                                color = TextPrimary
                            )
                            Text("Auto spare change", style = MaterialTheme.typography.labelSmall, color = MintSoft)
                        }
                    }
                }
            }

            // Round-Up Rule Card
            item {
                Surface(
                    color = ObsidianSurface,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MossOutline, MaterialTheme.shapes.large)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Spare-Change Round-Up Rule", style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(100L to "$1", 500L to "$5", 1000L to "$10").forEach { (cents, label) ->
                                FilterChip(
                                    selected = profile?.roundUpIncrementCents == cents,
                                    onClick = { onUpdateRoundUpSettings(cents, profile?.targetBucketId) },
                                    label = { Text("Nearest $label") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = NeonMint,
                                        selectedLabelColor = MintInk
                                    )
                                )
                            }
                        }
                        if (buckets.isNotEmpty()) {
                            Text("Target Bucket", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                buckets.forEach { b ->
                                    FilterChip(
                                        selected = profile?.targetBucketId == b.id,
                                        onClick = {
                                            onUpdateRoundUpSettings(profile?.roundUpIncrementCents ?: 100L, b.id)
                                        },
                                        label = { Text(b.name) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Savings Buckets Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Savings Buckets (${buckets.size})", style = MaterialTheme.typography.titleLarge)
                    Button(
                        onClick = { showNewBucketDialog = true },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = ObsidianElevated, contentColor = NeonMint),
                        modifier = Modifier.testTag("create_bucket_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("New Bucket")
                    }
                }
            }

            if (buckets.isEmpty()) {
                item {
                    Surface(
                        color = ObsidianSurface,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MossOutline, MaterialTheme.shapes.large)
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.Savings, contentDescription = null, tint = NeonMint, modifier = Modifier.size(36.dp))
                            Text("No savings buckets yet", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Create unlimited virtual vaults for trips, gear, or emergency cash.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                    }
                }
            } else {
                items(buckets, key = { it.id }) { bucket ->
                    BucketCard(
                        bucket = bucket,
                        onMoveFunds = { transferTargetBucket = bucket },
                        onDelete = { onDeleteBucket(bucket.id) }
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(18.dp)) }
        }
    }

    if (showTopUpDialog) {
        AlertDialog(
            onDismissRequest = { showTopUpDialog = false },
            containerColor = ObsidianSurface,
            title = { Text("Reload Virtual Balance") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Add virtual play funds to test budgets, transfers, and savings buckets freely.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(10_000L to "$100", 50_000L to "$500", 100_000L to "$1,000").forEach { (cents, label) ->
                            Button(
                                onClick = {
                                    onTopUpBalance(cents)
                                    showTopUpDialog = false
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = NeonMint, contentColor = MintInk),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(label, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTopUpDialog = false }) { Text("Close") }
            }
        )
    }

    if (showNewBucketDialog) {
        var name by remember { mutableStateOf("") }
        var goalDollars by remember { mutableStateOf("500") }
        var selectedColor by remember { mutableStateOf("#00E676") }
        val colors = listOf("#00E676", "#26E8D8", "#FFD54F", "#69F0AE")
        AlertDialog(
            onDismissRequest = { showNewBucketDialog = false },
            containerColor = ObsidianSurface,
            title = { Text("Create Savings Bucket") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { if (it.length <= 50) name = it },
                        label = { Text("Bucket name") },
                        placeholder = { Text("Tokyo Trip, New Laptop...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = goalDollars,
                        onValueChange = { goalDollars = it.filter { ch -> ch.isDigit() }.take(7) },
                        label = { Text("Target goal ($)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        colors.forEach { hex ->
                            val c = parseColorHex(hex)
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(c)
                                    .border(
                                        width = if (selectedColor == hex) 3.dp else 1.dp,
                                        color = if (selectedColor == hex) TextPrimary else MossOutline,
                                        shape = CircleShape
                                    )
                                    .clickable { selectedColor = hex }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val goalCents = (goalDollars.toLongOrNull() ?: 500L).coerceAtLeast(1L) * 100L
                        onCreateBucket(name, "savings", selectedColor, goalCents) {
                            showNewBucketDialog = false
                        }
                    },
                    enabled = name.isNotBlank() && !isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = NeonMint, contentColor = MintInk)
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewBucketDialog = false }) { Text("Cancel") }
            }
        )
    }

    val moveBucket = transferTargetBucket
    if (moveBucket != null) {
        var dollars by remember { mutableStateOf("50") }
        var deposit by remember { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { transferTargetBucket = null },
            containerColor = ObsidianSurface,
            title = { Text("Move Funds • ${moveBucket.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = deposit,
                            onClick = { deposit = true },
                            label = { Text("Deposit") }
                        )
                        FilterChip(
                            selected = !deposit,
                            onClick = { deposit = false },
                            label = { Text("Withdraw") }
                        )
                    }
                    OutlinedTextField(
                        value = dollars,
                        onValueChange = { dollars = it.filter { ch -> ch.isDigit() || ch == '.' }.take(8) },
                        label = { Text("Amount ($)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cents = ((dollars.toDoubleOrNull() ?: 0.0) * 100.0).toLong()
                        if (cents > 0L) {
                            onTransferBucket(moveBucket, cents, deposit) {
                                transferTargetBucket = null
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NeonMint, contentColor = MintInk)
                ) { Text("Move") }
            },
            dismissButton = {
                TextButton(onClick = { transferTargetBucket = null }) { Text("Cancel") }
            }
        )
    }

    if (showSplitSheet) {
        SplitBillCalculatorSheet(
            isBusy = isBusy,
            onDismiss = { showSplitSheet = false },
            onSubmit = { shares, totalCents, note, sendP2p ->
                onCreateSplitBill(shares, totalCents, note, sendP2p) {
                    showSplitSheet = false
                }
            }
        )
    }
}

@Composable
private fun BucketCard(
    bucket: SavingsBucket,
    onMoveFunds: () -> Unit,
    onDelete: () -> Unit
) {
    val accent = parseColorHex(bucket.colorHex)
    val progress = (bucket.currentCents.toFloat() / bucket.goalCents.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)

    Surface(
        color = ObsidianSurface,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MossOutline, MaterialTheme.shapes.large)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(modifier = Modifier.size(56.dp), contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawArc(
                        color = ObsidianElevated,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = accent,
                        startAngle = -90f,
                        sweepAngle = 360f * progress,
                        useCenter = false,
                        style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
                Text(
                    text = "${(progress * 100).toInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = accent
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(bucket.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "${formatCents(bucket.currentCents)} of ${formatCents(bucket.goalCents)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }

            OutlinedButton(onClick = onMoveFunds, shape = CircleShape) {
                Text("Move", color = NeonMint)
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete bucket", tint = TextSecondary)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SplitBillCalculatorSheet(
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (List<Pair<String, Long>>, Long, String, Boolean) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var billText by remember { mutableStateOf("80.00") }
    var tipPercent by remember { mutableStateOf(15) }
    var note by remember { mutableStateOf("Dinner split") }
    var sendAsP2pRequests by remember { mutableStateOf(true) }
    var peerInput by remember { mutableStateOf("") }
    val peers = remember { mutableStateListOf<String>() }

    val subtotalCents = ((billText.toDoubleOrNull() ?: 0.0) * 100.0).toLong().coerceAtLeast(0L)
    val totalWithTipCents = subtotalCents + (subtotalCents * tipPercent / 100L)
    val peopleCount = peers.size + 1 // including current user
    val perPersonCents = if (peopleCount > 0) totalWithTipCents / peopleCount else 0L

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
            Text("Instant Split-Bill Calculator", style = MaterialTheme.typography.headlineMedium, color = NeonMint)

            OutlinedTextField(
                value = billText,
                onValueChange = { billText = it.filter { ch -> ch.isDigit() || ch == '.' }.take(9) },
                label = { Text("Bill Subtotal ($)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0, 15, 18, 20).forEach { pct ->
                    FilterChip(
                        selected = tipPercent == pct,
                        onClick = { tipPercent = pct },
                        label = { Text("$pct% Tip") }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = peerInput,
                    onValueChange = { peerInput = it },
                    label = { Text("Peer \$cashtag, email, or phone") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        val trimmed = peerInput.trim()
                        if (trimmed.isNotEmpty()) {
                            peers.add(trimmed)
                            peerInput = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NeonMint, contentColor = MintInk),
                    modifier = Modifier.height(52.dp)
                ) { Text("Add") }
            }

            if (peers.isNotEmpty()) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    peers.forEachIndexed { idx, p ->
                        FilterChip(
                            selected = true,
                            onClick = { peers.removeAt(idx) },
                            label = { Text("$p ×") }
                        )
                    }
                }
            }

            Surface(
                color = ObsidianElevated,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "Total with $tipPercent% tip: ${formatCents(totalWithTipCents)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    Text(
                        text = "Split across $peopleCount people: ${formatCents(perPersonCents)} each",
                        style = MaterialTheme.typography.titleMedium,
                        color = NeonMint
                    )
                }
            }

            OutlinedTextField(
                value = note,
                onValueChange = { if (it.length <= 140) note = it },
                label = { Text("Note") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Also send as Mock P2P Requests", style = MaterialTheme.typography.bodyLarge)
                Switch(
                    checked = sendAsP2pRequests,
                    onCheckedChange = { sendAsP2pRequests = it },
                    colors = SwitchDefaults.colors(checkedThumbColor = MintInk, checkedTrackColor = NeonMint)
                )
            }

            Button(
                onClick = {
                    val shares = peers.map { it to perPersonCents }
                    onSubmit(shares, totalWithTipCents, note, sendAsP2pRequests)
                },
                enabled = peers.isNotEmpty() && perPersonCents > 0L && !isBusy,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = NeonMint, contentColor = MintInk),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("split_confirm_button")
            ) {
                Text("Log ${peers.size} Split Shares", fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

private fun parseColorHex(hex: String): Color = when (hex.uppercase()) {
    "#26E8D8" -> CyanHolo
    "#FFD54F" -> Color(0xFFFFD54F)
    "#69F0AE" -> MintSoft
    else -> NeonMint
}
