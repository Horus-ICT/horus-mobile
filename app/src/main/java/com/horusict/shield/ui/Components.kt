/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.horusict.shield.App
import com.horusict.shield.CheckState
import com.horusict.shield.L
import com.horusict.shield.R
import com.horusict.shield.Sev

/**
 * Horus Shield palette. Dark (default): night navy with gold kept for the main action and the mark.
 * Light: white surfaces with navy as the main colour. Status colours are fixed in both:
 * green = no signs, amber = review, red = danger. Every colour is read through a getter so
 * switching [light] recolours the whole app.
 */
object C {
    var light by mutableStateOf(false)
    private fun c(dark: Long, day: Long) = Color(if (light) day else dark)

    val Bg: Color get() = c(0xFF0E1726, 0xFFF5F6F8)
    val Surface: Color get() = c(0xFF16223A, 0xFFFFFFFF)
    val Line: Color get() = c(0xFF263452, 0xFFE1E5EC)
    /** gold: links, icons and the selected tab; the filled main button uses [Action] */
    val Gold: Color get() = c(0xFFD9B45A, 0xFF9A6F12)
    val GoldLight: Color get() = c(0xFFE3C47A, 0xFF7A580E)
    /** the filled main button: gold at night, navy by day */
    val Action: Color get() = c(0xFFD9B45A, 0xFF12203A)
    val OnGold: Color get() = c(0xFF1A1405, 0xFFFFFFFF)
    val Teal: Color get() = c(0xFF4FA3B8, 0xFF1F6F82)
    val TealLight: Color get() = c(0xFF8CCAD8, 0xFF1F6F82)
    val Text: Color get() = c(0xFFEEF1F6, 0xFF12203A)
    val Text2: Color get() = c(0xFFC9D1DF, 0xFF3A4660)
    val Muted: Color get() = c(0xFF9AA6BC, 0xFF5B6780)
    val Dim: Color get() = c(0xFF8C98AE, 0xFF667087)
    val Safe: Color get() = c(0xFF3FB68B, 0xFF1E8A5A)
    val Warn: Color get() = c(0xFFE3A43A, 0xFFA35F00)
    val Danger: Color get() = c(0xFFF08A7C, 0xFFC0392B)
    /** tinted card behind a danger verdict */
    val DangerBg: Color get() = c(0xFF2A1A22, 0xFFFDF0EE)
    val SafeBg: Color get() = c(0xFF173A33, 0xFFE3F4EC)
    /** soft square behind a list icon */
    val IconBg: Color get() = c(0xFF1E2C48, 0xFFF1F3F7)
    val Bar: Color get() = c(0xFF0B1320, 0xFFFFFFFF)

    // names used across the older screens
    val Lapis: Color get() = Teal
    val Carnelian: Color get() = Danger
    val Navy: Color get() = Bg
    val NavyDark: Color get() = Bar
    val Card: Color get() = Surface
    val Border: Color get() = Line
    val Green: Color get() = Safe
    val Red: Color get() = Danger
    val Orange: Color get() = Warn

    /** flat fills: the redesign drops the gold gradient and the radial glow */
    val goldBrush: Brush get() = Brush.verticalGradient(listOf(Action, Action))
    val bgBrush: Brush get() = Brush.verticalGradient(listOf(Bg, Bg))
}

/** IBM Plex Sans Arabic: one family for Arabic and Latin text (SIL Open Font License 1.1). */
val Plex = FontFamily(
    Font(R.font.ibmplex_arabic_regular, FontWeight.Normal),
    Font(R.font.ibmplex_arabic_medium, FontWeight.Medium),
    Font(R.font.ibmplex_arabic_semibold, FontWeight.SemiBold),
    Font(R.font.ibmplex_arabic_bold, FontWeight.Bold),
    Font(R.font.ibmplex_arabic_bold, FontWeight.ExtraBold),
)
/** kept for code that still refers to the previous font */
val Cairo = Plex
val Montserrat = FontFamily(Font(R.font.montserrat_medium, FontWeight.Medium), Font(R.font.montserrat_semibold, FontWeight.SemiBold))
/** kept for code that still refers to the previous font */
val Readex = Cairo

fun sevColor(s: Sev): Color = when (s) { Sev.CRIT -> C.Danger; Sev.HIGH -> C.Warn; Sev.MED -> C.GoldLight; Sev.LOW -> C.Muted }
fun scoreColor(v: Int): Color = when { v >= 70 -> C.Safe; v >= 50 -> C.Warn; else -> C.Danger }
fun checkColor(s: CheckState): Color = when (s) { CheckState.PASS -> C.Safe; CheckState.WARN -> C.Warn; CheckState.FAIL -> C.Danger }
fun levelColor(l: String): Color = when (l) { "bad" -> C.Danger; "warn" -> C.Warn; else -> C.Muted }
fun fwd(): String = if (L.ar) "←" else "→"
val Ltr = TextStyle(textDirection = TextDirection.Ltr)

// ------------------------------------------------------------------ art
/** The Horus Shield mark: the gold Eye of Horus. */
@Composable
fun HorusEye(modifier: Modifier = Modifier) {
    Image(painterResource(R.drawable.art_eye), contentDescription = "Horus Shield", modifier = modifier, contentScale = ContentScale.Fit)
}

/** Kept name for old call sites. */
@Composable
fun HorusMark(modifier: Modifier = Modifier, color: Color = C.Gold, pupil: Color = C.Danger, small: Boolean = false) = HorusEye(modifier)

@Composable
fun Decor(res: Int, modifier: Modifier = Modifier, alpha: Float = 1f) {
    Image(painterResource(res), contentDescription = null, modifier = modifier.alpha(alpha), contentScale = ContentScale.Fit)
}

/**
 * One of the line illustrations (drawable-nodpi/illus_*). They are a single-colour mask, tinted here:
 * gold at night, navy by day, so one file serves both themes.
 */
@Composable
fun Illustration(res: Int, size: Dp = 140.dp, modifier: Modifier = Modifier) {
    Image(painterResource(res), contentDescription = null, modifier = modifier.size(size), contentScale = ContentScale.Fit,
        colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(if (C.light) C.Text else C.Gold))
}

@Composable
fun Ico(res: Int, tint: Color = C.Gold, size: Dp = 24.dp, mirror: Boolean = false) {
    Icon(painterResource(res), contentDescription = null, tint = tint, modifier = Modifier.size(size))
}

@Composable
fun Wordmark(size: Float = 16f, color: Color = C.Gold) {
    Text("HORUS SHIELD", color = color, fontFamily = Montserrat, fontWeight = FontWeight.SemiBold, fontSize = size.sp, letterSpacing = (size * 0.25f).sp, style = Ltr, maxLines = 1)
}

// ------------------------------------------------------------------ building blocks
private val R8 = RoundedCornerShape(12.dp)
private val R12 = RoundedCornerShape(16.dp)

/** The app background: navy with a soft light from the top. */
@Composable
fun Backdrop(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().background(C.Bg).background(C.bgBrush), content = content)
}

/** A rounded card with a thin border. [accent] uses a gold border. */
@Composable
fun HCard(modifier: Modifier = Modifier, accent: Boolean = false, border: Color? = null, bg: Color? = null, onClick: (() -> Unit)? = null, padding: PaddingValues = PaddingValues(14.dp), content: @Composable ColumnScope.() -> Unit) {
    val b = border ?: if (accent) C.Gold.copy(alpha = 0.4f) else C.Line
    var m = modifier.clip(R12).background(bg ?: C.Surface).border(1.dp, b, R12)
    if (onClick != null) m = m.clickable(onClick = onClick)
    Column(m.padding(padding), verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
}

/** Kept for older screens: a card section. */
@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = HCard(modifier.fillMaxWidth(), content = content)

@Composable
fun AccentPanel(accent: Color, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = HCard(modifier.fillMaxWidth(), border = accent.copy(alpha = 0.6f), content = content)

@Composable
fun Hairline(color: Color = C.Line) { Box(Modifier.fillMaxWidth().height(1.dp).background(color)) }

/** Gold gradient button, the main action on a screen. */
@Composable
fun Primary(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Box(
        modifier.fillMaxWidth().height(56.dp).clip(R12)
            .background(if (enabled) C.Action else C.Line)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = if (enabled) C.OnGold else C.Dim, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
}

/** Gold outline button. */
@Composable
fun Secondary(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Box(
        modifier.heightIn(min = 46.dp).clip(R8).border(BorderStroke(1.5.dp, if (enabled) C.Gold else C.Line), R8)
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = if (enabled) C.GoldLight else C.Dim, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 2) }
}

@Composable
fun SmallLink(text: String, color: Color = C.GoldLight, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.heightIn(min = 48.dp), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
        Text(text, color = color, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun ActionText(text: String, color: Color = C.GoldLight, onClick: () -> Unit) {
    Box(Modifier.heightIn(min = 44.dp).clip(R8).clickable(onClick = onClick).padding(horizontal = 2.dp), contentAlignment = Alignment.CenterStart) {
        Text(text + "  " + fwd(), color = color, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun SectionTitle(text: String) {
    Spacer(Modifier.height(10.dp))
    Text(text, color = C.Muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 4.dp))
}

@Composable
fun Dot(color: Color, size: Dp = 10.dp) { Box(Modifier.size(size).clip(CircleShape).background(color)) }

/** A row inside a grouped settings card: title, optional subtitle, trailing content, chevron when clickable. */
@Composable
fun ListRow(title: String, sub: String? = null, subColor: Color = C.Muted, icon: Int? = null, onClick: (() -> Unit)? = null, last: Boolean = false, trailing: (@Composable RowScope.() -> Unit)? = null) {
    Column {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 64.dp).let { if (onClick != null) it.clickable(onClick = onClick) else it }.padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Box(Modifier.size(40.dp).clip(R8).background(C.IconBg), contentAlignment = Alignment.Center) { Ico(icon, C.Gold, 22.dp) }
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, color = C.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                if (sub != null) Text(sub, color = subColor, fontSize = 13.sp)
            }
            trailing?.invoke(this)
            if (onClick != null) { Spacer(Modifier.width(6.dp)); Ico(if (L.ar) R.drawable.ic_chev_left else R.drawable.ic_chev_right, C.Dim, 18.dp) }
        }
        if (!last) Hairline(C.Line.copy(alpha = 0.6f))
    }
}

/** Gold toggle drawn to match the design (on = gold). */
@Composable
fun GoldSwitch(on: Boolean, onChange: (Boolean) -> Unit) {
    Box(
        Modifier.size(width = 48.dp, height = 28.dp).clip(RoundedCornerShape(14.dp))
            .background(if (on) C.goldBrush else Brush.verticalGradient(listOf(Color(0xFF3A4256), Color(0xFF3A4256))))
            .clickable { onChange(!on) }.padding(3.dp),
        contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart,
    ) { Box(Modifier.size(22.dp).clip(CircleShape).background(if (on) Color(0xFFFFF8E6) else Color(0xFFEDE6D6))) }
}

@Composable
fun Choice(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.heightIn(min = 44.dp).clip(R8).background(if (selected) C.Gold.copy(alpha = 0.12f) else Color.Transparent)
            .border(if (selected) 1.5.dp else 1.dp, if (selected) C.Gold else C.Line, R8).clickable(onClick = onClick).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = if (selected) C.Gold else C.Text2, fontSize = 14.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, softWrap = false) }
}

/** One short line, with the long explanation behind "ليه؟". */
@Composable
fun Why(short: String, long: String, shortColor: Color = C.Text2) {
    var open by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    Text(short, color = shortColor, fontSize = 14.sp)
    Text(if (open) L.t("إخفاء", "اخفي", "Hide") else L.t("لماذا؟", "ليه؟", "Why?"), color = C.GoldLight, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.heightIn(min = 36.dp).clip(R8).clickable { open = !open }.padding(vertical = 8.dp))
    if (open) Text(long, color = C.Muted, fontSize = 13.sp)
}

/** Screen header: back chevron at the start, centred title, optional trailing slot. */
@Composable
fun TopBar(title: String?, onBack: (() -> Unit)?, extra: (@Composable () -> Unit)? = null) {
    Box(Modifier.fillMaxWidth().height(58.dp).padding(horizontal = 6.dp)) {
        Row(Modifier.align(Alignment.CenterStart), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
                Ico(if (L.ar) R.drawable.ic_chev_right else R.drawable.ic_chev_left, C.Text, 22.dp)
            }
        }
        if (title == null) Box(Modifier.align(Alignment.Center)) { Wordmark(15f) }
        else Text(title, color = C.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.Center), maxLines = 1)
        Row(Modifier.align(Alignment.CenterEnd), verticalAlignment = Alignment.CenterVertically) { extra?.invoke() }
    }
}

/** Three tabs: Home, Services, Settings. Past scans are reached from Home (Material: 3 to 5 destinations, each a different job). */
enum class Tab { SECURITY, TOOLS, SETTINGS }

@Composable
fun BottomBar(current: Tab, onSelect: (Tab) -> Unit) {
    Column(Modifier.fillMaxWidth().background(C.Bar)) {
        Hairline()
        Row(Modifier.fillMaxWidth().height(72.dp)) {
            Tab.entries.forEach { t ->
                val sel = t == current
                val col = if (sel) C.Gold else C.Muted
                Column(
                    Modifier.weight(1f).fillMaxSize().clickable { onSelect(t) },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    Box {
                        Ico(when (t) {
                            Tab.SECURITY -> if (sel) R.drawable.ic_home_filled else R.drawable.ic_home
                            Tab.TOOLS -> R.drawable.ic_grid
                            Tab.SETTINGS -> R.drawable.ic_gear
                        }, col, 24.dp)
                        // something waits in Settings: a new version, or notifications are off
                        if (t == Tab.SETTINGS && (App.update != null || !App.notifyAllowed)) Box(Modifier.align(Alignment.TopEnd).size(8.dp).clip(CircleShape).background(C.GoldLight))
                    }
                    Text(
                        when (t) { Tab.SECURITY -> L.t("الرئيسية", "الرئيسية", "Home"); Tab.TOOLS -> L.t("الخدمات", "الخدمات", "Services"); Tab.SETTINGS -> L.t("الإعدادات", "الإعدادات", "Settings") },
                        color = col, fontSize = 12.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                    )
                }
            }
        }
    }
}
