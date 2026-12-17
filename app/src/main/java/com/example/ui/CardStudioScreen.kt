package com.example.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Contactless
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.CardFinishTheme
import com.example.model.UserWalletProfile
import com.example.model.VirtualCardConfig
import com.example.model.formatCents
import com.example.ui.theme.CyanHolo
import com.example.ui.theme.MintBright
import com.example.ui.theme.MintInk
import com.example.ui.theme.MintSoft
import com.example.ui.theme.MossOutline
import com.example.ui.theme.NeonMint
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale
import kotlin.math.roundToLong

@Composable
fun CardStudioScreen(
    profile: UserWalletProfile?,
    cardConfig: VirtualCardConfig?,
    isBusy: Boolean,
    onSaveCard: (VirtualCardConfig) -> Unit
) {
    val baseConfig = cardConfig ?: VirtualCardConfig(
        cardHolderTag = "$${profile?.cashtag ?: "cashappk"}"
    )

    var selectedTheme by remember(baseConfig.finishTheme) {
        mutableStateOf(baseConfig.parsedTheme())
    }
    var frozen by remember(baseConfig.frozen) { mutableStateOf(baseConfig.frozen) }
    var showNumber by remember(baseConfig.showCardNumber) { mutableStateOf(baseConfig.showCardNumber) }
    var monthlyLimitDollars by remember(baseConfig.monthlyLimitCents) {
        mutableFloatStateOf((baseConfig.monthlyLimitCents / 100f).coerceIn(100f, 10000f))
    }
    val strokes = remember { mutableStateListOf<List<Offset>>() }
    LaunchedEffect(baseConfig.signatureData) {
        strokes.clear()
        strokes.addAll(decodeSignatureStrokes(baseConfig.signatureData))
    }

    var flipped by remember { mutableStateOf(false) }
    val rotation by animateFloatAsState(
        targetValue = if (flipped) 180f else 0f,
        animationSpec = tween(420),
        label = "cardFlip"
    )

    val holderTag = "$${profile?.cashtag ?: baseConfig.cardHolderTag.removePrefix("$")}"

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Cash Card Studio", style = MaterialTheme.typography.headlineLarge)
                    Text(
                        "All finishes & custom doodles unlocked",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MintSoft
                    )
                }
                Surface(color = ObsidianSurface, shape = CircleShape, modifier = Modifier.border(1.dp, MossOutline, CircleShape)) {
                    Text(
                        text = if (frozen) "LOCKED" else "ACTIVE",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (frozen) Color(0xFFFFD54F) else NeonMint,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            // Flippable Interactive Cash App Card Preview
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.586f)
                    .graphicsLayer {
                        rotationY = rotation
                        cameraDistance = 12f * density
                    }
                    .clip(RoundedCornerShape(24.dp))
                    .clickable { flipped = !flipped }
            ) {
                if (rotation <= 90f) {
                    VirtualCardFront(
                        theme = selectedTheme,
                        cashtag = holderTag,
                        strokes = strokes,
                        frozen = frozen
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { rotationY = 180f }
                    ) {
                        VirtualCardBack(
                            theme = selectedTheme,
                            cashtag = holderTag,
                            showNumber = showNumber,
                            monthlyLimitCents = (monthlyLimitDollars.roundToLong()) * 100L
                        )
                    }
                }
            }

            // Card quick action bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { flipped = !flipped },
                    shape = CircleShape,
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Icon(Icons.Filled.Autorenew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("Flip")
                }
                OutlinedButton(
                    onClick = {
                        showNumber = !showNumber
                        if (!flipped) flipped = true
                    },
                    shape = CircleShape,
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Icon(
                        if (showNumber) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.size(6.dp))
                    Text(if (showNumber) "Hide" else "Details")
                }
            }

            // Finish Theme Selector (all unlocked)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Card Finish", style = MaterialTheme.typography.titleMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CardFinishTheme.entries.forEach { theme ->
                        val selected = selectedTheme == theme
                        Surface(
                            color = if (selected) ObsidianElevated else ObsidianSurface,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .border(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) NeonMint else MossOutline,
                                    shape = MaterialTheme.shapes.medium
                                )
                                .clip(MaterialTheme.shapes.medium)
                                .clickable { selectedTheme = theme }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .background(cardBrush(theme))
                                )
                                Text(theme.displayName, style = MaterialTheme.typography.labelLarge)
                                if (selected) {
                                    Icon(Icons.Filled.Check, contentDescription = null, tint = NeonMint, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }

            // Freehand Signature & Doodle Pad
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Signature & Card Doodle", style = MaterialTheme.typography.titleMedium)
                            Text("Draw directly below to customize your card", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                        }
                        OutlinedButton(
                            onClick = { strokes.clear() },
                            shape = CircleShape
                        ) {
                            Icon(Icons.Filled.Clear, contentDescription = "Clear signature", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("Clear")
                        }
                    }

                    var activeStroke by remember { mutableStateOf<List<Offset>>(emptyList()) }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .clip(MaterialTheme.shapes.medium)
                            .background(ObsidianBg)
                            .border(1.dp, MossOutline, MaterialTheme.shapes.medium)
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = { start ->
                                        val norm = Offset(
                                            (start.x / size.width).coerceIn(0f, 1f),
                                            (start.y / size.height).coerceIn(0f, 1f)
                                        )
                                        activeStroke = listOf(norm)
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        val norm = Offset(
                                            (change.position.x / size.width).coerceIn(0f, 1f),
                                            (change.position.y / size.height).coerceIn(0f, 1f)
                                        )
                                        activeStroke = activeStroke + norm
                                    },
                                    onDragEnd = {
                                        if (activeStroke.size >= 2) {
                                            strokes.add(activeStroke)
                                        }
                                        activeStroke = emptyList()
                                    }
                                )
                            }
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val strokeColor = NeonMint
                            (strokes + listOfNotNull(activeStroke.takeIf { it.size >= 2 })).forEach { pts ->
                                if (pts.size >= 2) {
                                    val path = Path().apply {
                                        moveTo(pts.first().x * size.width, pts.first().y * size.height)
                                        pts.drop(1).forEach { p ->
                                            lineTo(p.x * size.width, p.y * size.height)
                                        }
                                    }
                                    drawPath(
                                        path = path,
                                        color = strokeColor,
                                        style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                                    )
                                }
                            }
                        }
                        if (strokes.isEmpty() && activeStroke.isEmpty()) {
                            Text(
                                text = "Sign or doodle here",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                                modifier = Modifier.align(Alignment.Center)
                            )
                        }
                    }
                }
            }

            // Simulated Lock Card & Monthly Spend Cap
            Surface(
                color = ObsidianSurface,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MossOutline, MaterialTheme.shapes.large)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Filled.AcUnit, contentDescription = null, tint = if (frozen) Color(0xFFFFD54F) else TextSecondary)
                            Column {
                                Text("Lock Virtual Card", style = MaterialTheme.typography.titleMedium)
                                Text("Simulated freeze toggle", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                            }
                        }
                        Switch(
                            checked = frozen,
                            onCheckedChange = { frozen = it },
                            colors = SwitchDefaults.colors(checkedThumbColor = MintInk, checkedTrackColor = NeonMint)
                        )
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Monthly Virtual Spend Cap", style = MaterialTheme.typography.labelLarge)
                            Text(
                                text = formatCents((monthlyLimitDollars.roundToLong()) * 100L),
                                style = MaterialTheme.typography.labelLarge,
                                color = NeonMint
                            )
                        }
                        Slider(
                            value = monthlyLimitDollars,
                            onValueChange = { monthlyLimitDollars = it },
                            valueRange = 100f..10000f,
                            colors = SliderDefaults.colors(
                                thumbColor = NeonMint,
                                activeTrackColor = NeonMint
                            )
                        )
                    }
                }
            }

            Button(
                onClick = {
                    val encoded = encodeSignatureStrokes(strokes)
                    onSaveCard(
                        VirtualCardConfig(
                            finishTheme = selectedTheme.name,
                            cardHolderTag = holderTag,
                            signatureData = encoded,
                            frozen = frozen,
                            monthlyLimitCents = (monthlyLimitDollars.roundToLong()) * 100L,
                            showCardNumber = showNumber
                        )
                    )
                },
                enabled = !isBusy,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = NeonMint, contentColor = MintInk),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("save_card_button")
            ) {
                Text("Save Card Design", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

@Composable
private fun VirtualCardFront(
    theme: CardFinishTheme,
    cashtag: String,
    strokes: List<List<Offset>>,
    frozen: Boolean
) {
    val onCardText = if (theme == CardFinishTheme.NEON_MINT) MintInk else TextPrimary
    val strokeInk = if (theme == CardFinishTheme.NEON_MINT) MintInk else NeonMint

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(cardBrush(theme))
            .border(1.dp, MossOutline, RoundedCornerShape(24.dp))
            .padding(20.dp)
    ) {
        // Signature layer
        Canvas(modifier = Modifier.fillMaxSize()) {
            // EMV Chip
            drawRoundRect(
                color = onCardText.copy(alpha = 0.28f),
                topLeft = Offset(0f, size.height * 0.22f),
                size = Size(44.dp.toPx(), 32.dp.toPx()),
                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
            )
            // Custom Signature strokes
            strokes.forEach { pts ->
                if (pts.size >= 2) {
                    val path = Path().apply {
                        moveTo(pts.first().x * size.width, pts.first().y * size.height)
                        pts.drop(1).forEach { p ->
                            lineTo(p.x * size.width, p.y * size.height)
                        }
                    }
                    drawPath(
                        path = path,
                        color = strokeInk.copy(alpha = 0.92f),
                        style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }
        }

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "CashAppk",
                    style = MaterialTheme.typography.titleLarge,
                    color = onCardText
                )
                Icon(
                    imageVector = Icons.Filled.Contactless,
                    contentDescription = "Contactless virtual card",
                    tint = onCardText.copy(alpha = 0.85f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Text(
                    text = cashtag,
                    style = MaterialTheme.typography.titleMedium,
                    color = onCardText,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (frozen) "FROZEN" else "VIRTUAL",
                    style = MaterialTheme.typography.labelMedium,
                    color = onCardText.copy(alpha = 0.8f)
                )
            }
        }
    }
}

@Composable
private fun VirtualCardBack(
    theme: CardFinishTheme,
    cashtag: String,
    showNumber: Boolean,
    monthlyLimitCents: Long
) {
    val onCardText = if (theme == CardFinishTheme.NEON_MINT) MintInk else TextPrimary
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(cardBrush(theme))
            .border(1.dp, MossOutline, RoundedCornerShape(24.dp))
            .padding(20.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Simulated Virtual Card • $cashtag",
                style = MaterialTheme.typography.labelMedium,
                color = onCardText.copy(alpha = 0.8f)
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = if (showNumber) "4000  8210  9934  4829" else "••••  ••••  ••••  4829",
                    style = MaterialTheme.typography.headlineMedium,
                    color = onCardText
                )
                Text(
                    text = if (showNumber) "EXP 12/29   CVV 847" else "EXP ••/••   CVV •••",
                    style = MaterialTheme.typography.labelMedium,
                    color = onCardText.copy(alpha = 0.85f)
                )
            }
            Text(
                text = "Monthly Cap: ${formatCents(monthlyLimitCents)}",
                style = MaterialTheme.typography.labelLarge,
                color = onCardText
            )
        }
    }
}

private fun cardBrush(theme: CardFinishTheme): Brush = when (theme) {
    CardFinishTheme.OBSIDIAN -> Brush.linearGradient(
        listOf(Color(0xFF141A16), Color(0xFF0A0D0B))
    )
    CardFinishTheme.NEON_MINT -> Brush.linearGradient(
        listOf(NeonMint, MintBright)
    )
    CardFinishTheme.CARBON_HOLO -> Brush.linearGradient(
        listOf(Color(0xFF182420), CyanHolo.copy(alpha = 0.45f), Color(0xFF101512))
    )
    CardFinishTheme.EMERALD_METAL -> Brush.linearGradient(
        listOf(Color(0xFF0A4D2A), Color(0xFF052414), NeonMint.copy(alpha = 0.4f))
    )
}

private fun encodeSignatureStrokes(strokes: List<List<Offset>>): String {
    if (strokes.isEmpty()) return ""
    val encoded = strokes.joinToString("|") { stroke ->
        stroke.joinToString(";") { pt ->
            String.format(Locale.US, "%.3f,%.3f", pt.x, pt.y)
        }
    }
    return encoded.take(14500)
}

private fun decodeSignatureStrokes(data: String): List<List<Offset>> {
    if (data.isBlank()) return emptyList()
    return data.split("|").mapNotNull { strokeStr ->
        val pts = strokeStr.split(";").mapNotNull { ptStr ->
            val parts = ptStr.split(",")
            val x = parts.getOrNull(0)?.toFloatOrNull()
            val y = parts.getOrNull(1)?.toFloatOrNull()
            if (x != null && y != null) Offset(x, y) else null
        }
        pts.takeIf { it.size >= 2 }
    }
}
