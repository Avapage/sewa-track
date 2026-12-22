package com.avapage.sewatrack

import androidx.compose.animation.animateColorAsState
import kotlinx.coroutines.launch
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object Palette {
    val Paper = Color(0xFFF6F1E7)
    val Card = Color(0xFFFFFBF2)
    val Ink = Color(0xFF1C2420)
    val Muted = Color(0xFF5A665E)
    val Line = Color(0xFFD8CFBB)
    val Green = Color(0xFF0E5B45)
    val GreenSoft = Color(0xFFDCEDE3)
    val Amber = Color(0xFFB96A00)
    val AmberSoft = Color(0xFFF7E3C2)
    val Red = Color(0xFFB3261E)
    val RedSoft = Color(0xFFF6D9D5)
    val Blue = Color(0xFF1D4E89)
    val BlueSoft = Color(0xFFD8E4F2)
    val Gold = Color(0xFFE8A13A)
    val SurfaceVariant = Color(0xFFEEE5D2)
}

@Composable
fun SewaTrackTheme(content: @Composable () -> Unit) {
    val colors = lightColorScheme(
        primary = Palette.Green,
        onPrimary = Color.White,
        primaryContainer = Palette.GreenSoft,
        onPrimaryContainer = Palette.Green,
        background = Palette.Paper,
        onBackground = Palette.Ink,
        surface = Palette.Card,
        onSurface = Palette.Ink,
        surfaceVariant = Color(0xFFEEE5D2),
        onSurfaceVariant = Palette.Muted,
        surfaceContainer = Palette.Paper,
        surfaceContainerLow = Palette.Paper,
        surfaceContainerHigh = Palette.Paper,
        surfaceContainerHighest = Palette.Paper,
        outline = Palette.Line,
        error = Palette.Red
    )
    val type = Typography(
        headlineMedium = TextStyle(fontFeatureSettings = "tnum", fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 30.sp),
        titleLarge = TextStyle(fontFeatureSettings = "tnum", fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 24.sp),
        titleMedium = TextStyle(fontFeatureSettings = "tnum", fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 20.sp),
        bodyLarge = TextStyle(fontFeatureSettings = "tnum", fontSize = 16.sp, lineHeight = 22.sp),
        bodyMedium = TextStyle(fontFeatureSettings = "tnum", fontSize = 14.sp, lineHeight = 19.sp),
        bodySmall = TextStyle(fontFeatureSettings = "tnum", fontSize = 12.5.sp, lineHeight = 17.sp),
        labelLarge = TextStyle(fontFeatureSettings = "tnum", fontWeight = FontWeight.SemiBold, fontSize = 14.sp),
        labelMedium = TextStyle(fontFeatureSettings = "tnum", fontWeight = FontWeight.SemiBold, fontSize = 12.sp),
        labelSmall = TextStyle(fontFeatureSettings = "tnum", fontWeight = FontWeight.Bold, fontSize = 10.5.sp, letterSpacing = 0.8.sp)
    )
    MaterialTheme(colorScheme = colors, typography = type, content = content)
}

val Tabular = FontFamily.Monospace

/**
 * Subtle press feedback: the surface dips to 98.5 percent while pressed and
 * springs back. Pass the same interaction source to clickable.
 */
@Composable
fun Modifier.pressScale(interaction: MutableInteractionSource): Modifier {
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.985f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "pressScale"
    )
    return this.graphicsLayer { scaleX = scale; scaleY = scale }
}

@Composable
fun StatusPill(text: String, fg: Color, bg: Color) {
    Box(
        Modifier.clip(RoundedCornerShape(50)).background(bg)
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(text.uppercase(), style = MaterialTheme.typography.labelSmall, color = fg,
            maxLines = 1, softWrap = false)
    }
}

fun rentalPill(r: Rental): Pair<String, Pair<Color, Color>> = when {
    r.status == RentalStatus.BATAL -> Lang.t("Batal", "Cancelled") to (Palette.Muted to Color(0xFFE7DFCE))
    r.status == RentalStatus.SELESAI -> Lang.t("Selesai", "Completed") to (Palette.Green to Palette.GreenSoft)
    r.isOverdue() -> Lang.t("Telat", "Overdue") to (Palette.Red to Palette.RedSoft)
    r.status == RentalStatus.KELUAR && r.endDay == today().toEpochDay() ->
        Lang.t("Kembali hari ini", "Due back today") to (Palette.Amber to Palette.AmberSoft)
    r.status == RentalStatus.KELUAR -> Lang.t("Sedang disewa", "Out on rent") to (Palette.Blue to Palette.BlueSoft)
    r.startDay == today().toEpochDay() -> when (r.method) {
        Method.ANTAR -> Lang.t("Antar hari ini", "Deliver today") to (Palette.Blue to Palette.BlueSoft)
        Method.COD -> Lang.t("COD hari ini", "COD today") to (Palette.Blue to Palette.BlueSoft)
        Method.AMBIL -> Lang.t("Diambil hari ini", "Pickup today") to (Palette.Blue to Palette.BlueSoft)
    }
    else -> "Booking" to (Palette.Muted to Color(0xFFE7DFCE))
}

@Composable
fun SectionTitle(text: String, trailing: String? = null) {
    Row(
        Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(Palette.Gold))
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        if (trailing != null) StatusPill(trailing, Palette.Muted, Color(0xFFEDE4CF))
    }
}

@Composable
fun LedgerCard(
    modifier: Modifier = Modifier,
    accent: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    Surface(
        modifier = modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.pressScale(interaction) else Modifier)
            .then(
                if (onClick != null)
                    Modifier.clickable(interactionSource = interaction, indication = null) { onClick() }
                else Modifier
            ),
        shape = RoundedCornerShape(16.dp),
        color = Palette.Card,
        shadowElevation = 1.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, Palette.Line.copy(alpha = 0.55f))
    ) {
        Box(Modifier.fillMaxWidth().padding(15.dp)) { content() }
    }
}

@Composable
fun AccentBar(color: Color) {
    Box(
        Modifier.width(5.dp).height(46.dp)
            .clip(RoundedCornerShape(3.dp)).background(color)
    )
}

@Composable
fun MoneyField(
    label: String, value: Long, onValue: (Long) -> Unit,
    modifier: Modifier = Modifier, helper: String? = null
) {
    OutlinedTextField(
        value = if (value == 0L) "" else value.toString(),
        onValueChange = { onValue(parseRupiah(it)) },
        label = { Text(label) },
        prefix = { Text("Rp") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        supportingText = helper?.let { { Text(it) } },
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Palette.Green, unfocusedBorderColor = Palette.Line,
            focusedContainerColor = Palette.Card, unfocusedContainerColor = Palette.Card
        )
    )
}

@Composable
fun TextFieldS(
    label: String, value: String, onValue: (String) -> Unit,
    modifier: Modifier = Modifier, keyboard: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true, helper: String? = null
) {
    val isSearch = label.contains("Cari", ignoreCase = true) || label.contains("Search", ignoreCase = true)
    OutlinedTextField(
        value = value, onValueChange = onValue,
        label = { Text(label) }, singleLine = singleLine,
        leadingIcon = if (isSearch) {
            { Icon(Icons.Filled.Search, contentDescription = null, tint = Palette.Muted) }
        } else null,
        trailingIcon = if (value.isNotEmpty()) {
            {
                IconButton(onClick = { onValue("") }) {
                    Icon(Icons.Filled.Close, contentDescription = Lang.t("Bersihkan", "Clear"), tint = Palette.Muted)
                }
            }
        } else null,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        visualTransformation = if (keyboard == KeyboardType.Password ||
            keyboard == KeyboardType.NumberPassword
        ) androidx.compose.ui.text.input.PasswordVisualTransformation()
        else androidx.compose.ui.text.input.VisualTransformation.None,
        supportingText = helper?.let { { Text(it) } },
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Palette.Green, unfocusedBorderColor = Palette.Line,
            focusedContainerColor = Palette.Card, unfocusedContainerColor = Palette.Card
        )
    )
}

@Composable
fun ChoiceChips(
    options: List<String>, selected: Int, onSelect: (Int) -> Unit
) {
    androidx.compose.foundation.layout.BoxWithConstraints(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(Palette.SurfaceVariant).padding(4.dp)
    ) {
        val segW = maxWidth / options.size
        val offsetX by androidx.compose.animation.core.animateDpAsState(
            segW * selected,
            androidx.compose.animation.core.spring(
                dampingRatio = 0.85f,
                stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow
            ),
            label = "segmentedPill"
        )
        Box(
            Modifier.offset(x = offsetX).width(segW).height(42.dp)
                .clip(RoundedCornerShape(11.dp)).background(Palette.Green)
        )
        Row(Modifier.fillMaxWidth()) {
            options.forEachIndexed { i, label ->
                val active = i == selected
                val chipFg by animateColorAsState(
                    if (active) Color.White else Palette.Ink, label = "chipFg"
                )
                Box(
                    Modifier.weight(1f).height(42.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .clickable { onSelect(i) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(label, style = MaterialTheme.typography.labelLarge, color = chipFg, maxLines = 1)
                }
            }
        }
    }
}

@Composable
fun WrapChips(
    options: List<String>, selected: Int, onSelect: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.chunked(3).forEachIndexed { rowIndex, row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                row.forEachIndexed { colIndex, label ->
                    val i = rowIndex * 3 + colIndex
                    val active = i == selected
                    val chipInteraction = remember { MutableInteractionSource() }
                    val chipBg by animateColorAsState(
                        if (active) Palette.Green else Palette.Card, label = "wrapChipBg"
                    )
                    val chipFg by animateColorAsState(
                        if (active) Color.White else Palette.Ink, label = "wrapChipFg"
                    )
                    Box(
                        Modifier.weight(1f).pressScale(chipInteraction).clip(RoundedCornerShape(12.dp))
                            .background(chipBg)
                            .border(1.dp, if (active) Palette.Green else Palette.Line, RoundedCornerShape(12.dp))
                            .clickable(interactionSource = chipInteraction, indication = null) { onSelect(i) }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            label, style = MaterialTheme.typography.labelMedium,
                            maxLines = 1, textAlign = TextAlign.Center,
                            color = chipFg
                        )
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
fun PrimaryButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    var done by remember { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    Button(
        onClick = {
            haptic.performHapticFeedback(
                androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress
            )
            onClick()
            done = true
            scope.launch {
                kotlinx.coroutines.delay(900)
                done = false
            }
        }, enabled = enabled, interactionSource = interaction,
        modifier = Modifier.fillMaxWidth().height(52.dp).pressScale(interaction),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Palette.Green)
    ) {
        androidx.compose.animation.AnimatedContent(
            targetState = done, label = "loadingSuccess",
            transitionSpec = {
                (androidx.compose.animation.scaleIn() + androidx.compose.animation.fadeIn())
                    .togetherWith(androidx.compose.animation.scaleOut() + androidx.compose.animation.fadeOut())
            }
        ) { success ->
            if (success) {
                Icon(
                    androidx.compose.material.icons.Icons.Default.Check,
                    contentDescription = Lang.t("Berhasil", "Done"), tint = Color.White
                )
            } else {
                Text(text, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
fun GhostButton(text: String, color: Color = Palette.Green, onClick: () -> Unit) {
    TextButton(onClick = onClick) { Text(text, color = color, style = MaterialTheme.typography.labelLarge) }
}

@Composable
fun EmptyState(title: String, body: String, action: String? = null, onAction: (() -> Unit)? = null) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 36.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.size(54.dp).clip(CircleShape).background(Palette.GreenSoft),
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Filled.CheckCircle, contentDescription = null,
            tint = Palette.Green, modifier = Modifier.size(28.dp)) }
        Spacer(Modifier.height(14.dp))
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = Palette.Muted)
        if (action != null && onAction != null) {
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = onAction, shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Palette.Green)
            ) { Text(action) }
        }
    }
}

@Composable
fun KvRow(label: String, value: String, bold: Boolean = false, valueColor: Color = Palette.Ink) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label, style = MaterialTheme.typography.bodyMedium, color = Palette.Muted,
            modifier = Modifier.weight(1f).padding(end = 16.dp)
        )
        Text(
            value, maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            style = if (bold) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
            color = valueColor, fontFamily = if (value.any { it.isDigit() }) Tabular else null,
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
            modifier = Modifier.widthIn(max = 190.dp)
        )
    }
}

/** Formal financial statement rows: label left, dotted leader, amount in a fixed right-aligned column. */
@Composable
fun ReportRow(
    label: String,
    amount: String,
    bold: Boolean = false,
    indent: Int = 0,
    amountColor: Color = Palette.Ink,
    labelColor: Color = Palette.Ink
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 5.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        Text(
            label,
            style = if (bold) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyMedium,
            fontWeight = if (bold) androidx.compose.ui.text.font.FontWeight.Bold else null,
            color = labelColor,
            modifier = Modifier.padding(start = (indent * 16).dp)
        )
        Box(
            Modifier.weight(1f).padding(horizontal = 8.dp, vertical = 4.dp)
                .height(1.dp).background(Palette.Line)
        )
        Text(
            amount,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (bold) androidx.compose.ui.text.font.FontWeight.Bold else null,
            color = amountColor,
            fontFamily = Tabular,
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
            modifier = Modifier.width(136.dp)
        )
    }
}

@Composable
fun ReportSection(number: String, title: String) {
    Spacer(Modifier.height(16.dp))
    Text(
        "$number.  ${title.uppercase()}",
        style = MaterialTheme.typography.labelLarge,
        color = Palette.Green,
        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
    )
    Spacer(Modifier.height(2.dp))
    Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.Line))
}

@Composable
fun ReportTotalRule() {
    Spacer(Modifier.height(4.dp))
    Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.Ink))
    Spacer(Modifier.height(2.dp))
    Box(Modifier.fillMaxWidth().height(2.dp).background(Palette.Ink))
}


@Composable
fun ShortageLines(shortages: List<AppData.Shortage>, desiredQty: Int = 1) {
    if (shortages.isEmpty()) return
    Column(
        Modifier.fillMaxWidth().padding(top = 6.dp)
            .clip(RoundedCornerShape(10.dp)).background(Palette.RedSoft)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(
            if (desiredQty > 1) Lang.t("Kurang untuk $desiredQty paket:", "Not enough for $desiredQty packages:") else Lang.t("Paket belum bisa dibentuk, kurang:", "This package cannot be assembled yet, missing:"),
            style = MaterialTheme.typography.labelLarge, color = Palette.Red
        )
        shortages.forEach { shortage ->
            Text(
                "• " + shortage.describe(),
                style = MaterialTheme.typography.bodySmall, color = Palette.Red
            )
        }
    }
}
