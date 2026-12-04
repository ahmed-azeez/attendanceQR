package com.hudoori.app

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

// ------------------------------------------------------------------ palette (teal + amber, light grey page, white cards)
val Indigo = Color(0xFF477A6D)          // primary teal
val IndigoDark = Color(0xFF365F54)
val Violet = Color(0xFFDB9A12)          // amber for text on white
val Amber = Color(0xFFF5B82E)           // amber fill (selected, main buttons)
val Cyan = Amber
val Bg = Color(0xFFF2F3F5)
val Ink = Color(0xFF2B2D31)
val Muted = Color(0xFF8A8F98)
val Line = Color(0xFFE6E8EB)
val SoftIndigo = Color(0xFFEDF3F1)
val PresentC = Color(0xFF2F9E6B)
val LateC = Color(0xFFE09A12)
val AbsentC = Color(0xFFE0524A)
val ExcusedC = Color(0xFF3B82C4)
val LeaveC = Color(0xFF8A63D2)
val HeaderBrush = Brush.linearGradient(listOf(Indigo, Indigo))

val Tajawal = FontFamily(
    Font(R.font.tajawal_regular, FontWeight.Normal), Font(R.font.tajawal_medium, FontWeight.Medium),
    Font(R.font.tajawal_bold, FontWeight.SemiBold), Font(R.font.tajawal_bold, FontWeight.Bold), Font(R.font.tajawal_extrabold, FontWeight.ExtraBold)
)
fun appTypography(): Typography {
    val t = Typography(); val f = Tajawal
    return Typography(
        t.displayLarge.copy(fontFamily = f), t.displayMedium.copy(fontFamily = f), t.displaySmall.copy(fontFamily = f),
        t.headlineLarge.copy(fontFamily = f), t.headlineMedium.copy(fontFamily = f), t.headlineSmall.copy(fontFamily = f),
        t.titleLarge.copy(fontFamily = f), t.titleMedium.copy(fontFamily = f), t.titleSmall.copy(fontFamily = f),
        t.bodyLarge.copy(fontFamily = f), t.bodyMedium.copy(fontFamily = f), t.bodySmall.copy(fontFamily = f),
        t.labelLarge.copy(fontFamily = f), t.labelMedium.copy(fontFamily = f), t.labelSmall.copy(fontFamily = f)
    )
}

fun statusColor(s: String): Color = when (s) { "present" -> PresentC; "late" -> LateC; "excused" -> ExcusedC; "leave" -> LeaveC; else -> AbsentC }
fun levelColor(lv: Int): Color = when (lv) { 0 -> PresentC; 1 -> LateC; 2 -> Color(0xFFEA580C); else -> AbsentC }

fun toast(ctx: android.content.Context, msg: String) = Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()

/** Builds a file off the main thread, then opens the share sheet. */
fun CoroutineScope.exportFile(ctx: android.content.Context, mime: String, onBusy: (Boolean) -> Unit = {}, build: () -> File) {
    launch {
        onBusy(true)
        try { val f = withContext(Dispatchers.IO) { build() }; Exports.share(ctx, f, mime) }
        catch (e: Exception) { toast(ctx, "تعذّر إنشاء الملف: ${e.message ?: ""}") }
        finally { onBusy(false) }
    }
}

// ------------------------------------------------------------------ building blocks
/**
 * Teal page header: back arrow · centred title · actions, then optional content, and a light sheet with rounded
 * top corners that the page continues on.
 */
@Composable
fun GradientHeader(title: String, subtitle: String = "", top: String = "حضوري", onBack: (() -> Unit)? = null, trailing: @Composable RowScope.() -> Unit = {}, bottom: @Composable ColumnScope.() -> Unit = {}) {
    Column(Modifier.fillMaxWidth().background(Indigo)) {
        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 18.dp).padding(top = 8.dp, bottom = 22.dp)) {
            Box(Modifier.fillMaxWidth().heightIn(min = 44.dp)) {
                Row(Modifier.align(Alignment.CenterStart), verticalAlignment = Alignment.CenterVertically) {
                    if (onBack != null) IconButton(onClick = onBack, Modifier.size(40.dp)) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "رجوع", tint = Color.White) }
                }
                Row(Modifier.align(Alignment.CenterEnd), verticalAlignment = Alignment.CenterVertically, content = trailing)
                Text(top, color = Color.White.copy(alpha = 0.72f), fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center, modifier = Modifier.align(Alignment.Center).padding(horizontal = 96.dp))
            }
            Text(title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            if (subtitle.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(subtitle, color = Color.White.copy(alpha = 0.82f), fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
            bottom()
        }
        Box(Modifier.fillMaxWidth().height(26.dp).clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)).background(Bg))
    }
}

@Composable
fun HeaderButton(text: String, onClick: () -> Unit) {
    Box(Modifier.clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.16f)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 7.dp)) {
        Text(text, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun SoftCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, pad: Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().shadow(3.dp, RoundedCornerShape(16.dp), ambientColor = Color.Black.copy(alpha = 0.06f), spotColor = Color.Black.copy(alpha = 0.08f))
            .clip(RoundedCornerShape(16.dp)).background(Color.White)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(pad),
        content = content
    )
}

/** Solid coloured tile (teal / amber) with white text, like the reference design. */
@Composable
fun StatTile(value: String, label: String, color: Color, emoji: String, modifier: Modifier = Modifier) {
    Column(modifier.shadow(6.dp, RoundedCornerShape(14.dp), ambientColor = color.copy(alpha = 0.35f), spotColor = color.copy(alpha = 0.35f))
        .clip(RoundedCornerShape(14.dp)).background(color).padding(horizontal = 14.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, fontSize = 12.sp, color = Color.White.copy(alpha = 0.9f), maxLines = 1, modifier = Modifier.weight(1f))
            Text(emoji, fontSize = 14.sp)
        }
        Spacer(Modifier.height(4.dp))
        Text(value, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White)
    }
}

@Composable
fun Pill(text: String, color: Color, modifier: Modifier = Modifier, bold: Boolean = true) {
    Text(text, color = color, fontSize = 12.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium, maxLines = 1,
        modifier = modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.12f)).padding(horizontal = 10.dp, vertical = 4.dp))
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 18.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = Ink, modifier = Modifier.weight(1f))
        if (action != null) Text(action, color = Indigo, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.clickable(onClick = onAction).padding(4.dp))
    }
}

@Composable
fun EmptyState(emoji: String, title: String, text: String, action: String? = null, onAction: () -> Unit = {}) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 30.dp, vertical = 36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(84.dp).clip(CircleShape).background(SoftIndigo), contentAlignment = Alignment.Center) { Text(emoji, fontSize = 38.sp) }
        Spacer(Modifier.height(14.dp))
        Text(title, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = Ink, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(text, color = Muted, fontSize = 13.sp, textAlign = TextAlign.Center)
        if (action != null) { Spacer(Modifier.height(16.dp)); PrimaryButton(action, onClick = onAction) }
    }
}

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, color: Color = Amber, enabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick = onClick, modifier = modifier.heightIn(min = 48.dp), enabled = enabled, shape = RoundedCornerShape(10.dp),
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Color.White)) { Text(text, fontWeight = FontWeight.Bold, fontSize = 15.sp) }
}

@Composable
fun SecondaryButton(text: String, modifier: Modifier = Modifier, color: Color = Indigo, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = modifier.heightIn(min = 46.dp), shape = RoundedCornerShape(10.dp),
        border = androidx.compose.foundation.BorderStroke(1.4.dp, color.copy(alpha = 0.5f))) { Text(text, color = color, fontWeight = FontWeight.Bold, fontSize = 14.sp) }
}

/** Horizontal chips (single choice); "" = all. */
@Composable
fun ChipRow(options: List<Pair<String, String>>, selected: String, modifier: Modifier = Modifier, onSelect: (String) -> Unit) {
    Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (v, l) ->
            val on = v == selected
            Text(l, color = if (on) Color.White else Ink, fontSize = 13.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) Amber else Color.White)
                    .border(1.dp, if (on) Amber else Line, RoundedCornerShape(50)).clickable { onSelect(v) }.padding(horizontal = 14.dp, vertical = 8.dp))
        }
    }
}

/** Read-only field that opens a list of choices. */
@Composable
fun DropdownField(label: String, value: String, options: List<Pair<String, String>>, modifier: Modifier = Modifier, isError: Boolean = false, enabled: Boolean = true, onSelect: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val shown = options.find { it.first == value }?.second ?: (if (value.startsWith("__")) "" else value)
    Box(modifier.fillMaxWidth()) {
        OutlinedTextField(shown, {}, readOnly = true, label = { Text(label) }, isError = isError, enabled = enabled, singleLine = true,
            trailingIcon = { Icon(Icons.Default.ArrowDropDown, null) },
            shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
        Box(Modifier.matchParentSize().clip(RoundedCornerShape(14.dp)).clickable(enabled = enabled) { open = true })
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { (v, l) -> DropdownMenuItem(text = { Text(l, fontWeight = if (v == value) FontWeight.Bold else FontWeight.Normal) }, onClick = { open = false; onSelect(v) }) }
        }
    }
}

/** Text field with suggestions from existing values. */
@Composable
fun SuggestField(label: String, value: String, suggestions: List<String>, modifier: Modifier = Modifier, isError: Boolean = false, keyboard: KeyboardType = KeyboardType.Text, onChange: (String) -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val list = suggestions.filter { it.isNotBlank() && it != value && (value.isBlank() || it.contains(value)) }.distinct().take(6)
    Column(modifier.fillMaxWidth()) {
        OutlinedTextField(value, onChange, label = { Text(label) }, isError = isError, singleLine = true, shape = RoundedCornerShape(14.dp),
            keyboardOptions = KeyboardOptions(keyboardType = keyboard),
            modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused })
        if (focused && list.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            list.forEach { s -> Text(s, fontSize = 12.sp, color = Indigo, modifier = Modifier.clip(RoundedCornerShape(50)).background(SoftIndigo).clickable { onChange(s) }.padding(horizontal = 10.dp, vertical = 5.dp)) }
        }
    }
}

/** Status chip that opens a menu: حاضر / متأخر / غائب / غائب بعذر / مجاز. */
@Composable
fun StatusMenu(status: String, enabled: Boolean, onChange: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val c = statusColor(status)
    Box {
        Row(Modifier.clip(RoundedCornerShape(50)).background(c.copy(alpha = 0.13f)).clickable(enabled = enabled) { open = true }
            .padding(start = 12.dp, end = if (enabled) 8.dp else 12.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(STATUS_LABELS[status] ?: status, color = c, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            if (enabled) Text(" ▾", color = c, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            STATUS_LABELS.forEach { (k, l) ->
                DropdownMenuItem(
                    text = { Text(l, color = statusColor(k), fontWeight = if (k == status) FontWeight.ExtraBold else FontWeight.Medium) },
                    leadingIcon = { Box(Modifier.size(10.dp).clip(CircleShape).background(statusColor(k))) },
                    trailingIcon = { if (k == status) Text("✓", color = statusColor(k), fontWeight = FontWeight.Bold) },
                    onClick = { open = false; if (k != status) onChange(k) })
            }
        }
    }
}

@Composable
fun Avatar(name: String, color: Color = Indigo, size: Dp = 40.dp) {
    val letter = name.trim().firstOrNull()?.toString() ?: "؟"
    Box(Modifier.size(size).clip(CircleShape).background(color.copy(alpha = 0.13f)), contentAlignment = Alignment.Center) {
        Text(letter, color = color, fontWeight = FontWeight.ExtraBold, fontSize = (size.value * 0.42f).sp)
    }
}

@Composable
fun ConfirmDialog(title: String, text: String, confirm: String, danger: Boolean = true, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title, fontWeight = FontWeight.Bold) }, text = { Text(text) },
        confirmButton = { TextButton(onClick = { onDismiss(); onConfirm() }) { Text(confirm, color = if (danger) AbsentC else Indigo, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } })
}

/** Bottom sheet of actions (exports, options): sits under the thumb. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActionsDialog(title: String, actions: List<Pair<String, () -> Unit>>, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Color.White, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 22.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Ink, modifier = Modifier.padding(bottom = 6.dp))
            actions.forEach { (label, f) ->
                Text(label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Ink,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(SoftIndigo).clickable { onDismiss(); f() }.padding(horizontal = 16.dp, vertical = 15.dp))
            }
        }
    }
}

@Composable
fun BusyOverlay(busy: Boolean) {
    if (busy) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.25f)).clickable(enabled = true) {}, contentAlignment = Alignment.Center) {
        Column(Modifier.clip(RoundedCornerShape(20.dp)).background(Color.White).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = Indigo)
            Spacer(Modifier.height(10.dp))
            Text("جارٍ التجهيز…", fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
fun rememberToast(): (String) -> Unit { val ctx = LocalContext.current; return remember(ctx) { { m: String -> toast(ctx, m) } } }
