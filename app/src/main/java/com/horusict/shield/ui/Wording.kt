/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.horusict.shield.Actions
import com.horusict.shield.App
import com.horusict.shield.BuildConfig
import com.horusict.shield.Check
import com.horusict.shield.CheckState
import com.horusict.shield.Finding
import com.horusict.shield.Fix
import com.horusict.shield.History
import com.horusict.shield.Intel
import com.horusict.shield.L
import com.horusict.shield.MsgCheck
import com.horusict.shield.R
import com.horusict.shield.ScanResult
import com.horusict.shield.Screen
import com.horusict.shield.Studio
import com.horusict.shield.Updater
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Shared wording and dates used by several screens (moved from Screens.kt).
internal val hm = SimpleDateFormat("HH:mm", Locale.US)

// ------------------------------------------------------------------ shared wording
fun verdictWord(v: String?): String = when (v) {
    "compromised" -> L.t("مخترق", "مخترق", "Hacked"); "suspicious" -> L.t("راجِع", "راجع", "Review"); "exposed" -> L.t("مكشوف", "مكشوف", "Exposed"); else -> L.t("سليم", "سليم", "Clean")
}

fun verdictTitle(v: String?): String = when (v) {
    "compromised" -> L.t("توجد علامات اختراق", "فيه علامات اختراق", "Signs of compromise"); "suspicious" -> L.t("يحتاج إلى مراجعة", "محتاج مراجعة", "Needs a review")
    "exposed" -> L.t("لا علامات اختراق، لكنه مكشوف", "مفيش علامات اختراق، بس مكشوف", "No signs of compromise, but exposed"); else -> L.t("لم نجد علامات اختراق", "مالقيناش علامات اختراق", "No signs of compromise found")
}

fun verdictSub(v: String?, iocs: Int = 0): String = when (v) {
    "compromised" -> if (iocs > 0) L.t("علامات اختراق: $iocs", "علامات اختراق: $iocs", "$iocs signs of compromise") else L.t("توجد علامات اختراق", "فيه علامات اختراق", "Signs of compromise")
    "suspicious" -> L.t("توجد أمور تحتاج إلى التحقق منها", "فيه حاجات محتاجة تتأكد منها", "Some things need checking")
    "exposed" -> L.t("مكشوف لثغرات مستغلة", "مكشوف لثغرات مستغلة", "Open to exploited flaws")
    else -> L.t("لا توجد علامات اختراق", "مفيش علامات اختراق", "No signs of compromise")
}

fun scoreLine(score: Int): String = L.t("درجة الأمان $score%", "درجة الأمان $score%", "Security score $score%")

fun ringText(deep: Boolean, at: Long, apps: Int): String {
    val d = SimpleDateFormat("dd MMM yyyy", Locale.US).format(Date(if (at > 0) at else System.currentTimeMillis())).uppercase(Locale.US)
    return "HORUS SHIELD · " + (if (deep) "DEEP SCAN" else "QUICK SCAN") + " · $d · " + (if (apps > 0) "$apps APPS · " else "")
}

fun dayLabel(at: Long): String {
    val cal = java.util.Calendar.getInstance()
    val today = cal.get(java.util.Calendar.DAY_OF_YEAR) to cal.get(java.util.Calendar.YEAR)
    cal.timeInMillis = at
    val that = cal.get(java.util.Calendar.DAY_OF_YEAR) to cal.get(java.util.Calendar.YEAR)
    cal.timeInMillis = System.currentTimeMillis(); cal.add(java.util.Calendar.DAY_OF_YEAR, -1)
    val yest = cal.get(java.util.Calendar.DAY_OF_YEAR) to cal.get(java.util.Calendar.YEAR)
    return when (that) {
        today -> L.t("اليوم ", "النهارده ", "Today ") + hm.format(Date(at))
        yest -> L.t("أمس ", "امبارح ", "Yesterday ") + hm.format(Date(at))
        else -> SimpleDateFormat("dd/MM  HH:mm", Locale.US).format(Date(at))
    }
}

/** Arabic counted noun: 1 and 2 have their own words, 3 to 10 take the plural, 11 and up the singular. */
fun arCount(n: Long, one: String, two: String, few: String, many: String): String = when {
    n == 1L -> one
    n == 2L -> two
    n in 3..10 -> "$n $few"
    else -> "$n $many"
}

/** "6 ساعات" but "12 ساعة": Arabic counts change after ten. */
fun hoursAr(h: Int): String = arCount(h.toLong(), "ساعة", "ساعتين", "ساعات", "ساعة")

private val dialCode = Regex("[*#]{1,2}[0-9]+#")
/** Phone codes read left to right; inside Arabic text they would otherwise show with the signs swapped (#21#*). */
fun codes(s: String): String = dialCode.replace(s) { "\u2066" + it.value + "\u2069" }

fun agoLabel(at: Long): String {
    val m = ((System.currentTimeMillis() - at) / 60000).coerceAtLeast(0)
    val h = m / 60; val d = m / 1440
    return when {
        m < 1 -> L.t("آخر فحص الآن", "آخر فحص دلوقتي", "Last scan just now")
        m < 60 -> L.t("آخر فحص منذ " + arCount(m, "دقيقة", "دقيقتين", "دقائق", "دقيقة"), "آخر فحص من " + arCount(m, "دقيقة", "دقيقتين", "دقايق", "دقيقة"), "Last scan $m min ago")
        m < 60 * 24 -> L.t("آخر فحص منذ " + arCount(h, "ساعة", "ساعتين", "ساعات", "ساعة"), "آخر فحص من " + arCount(h, "ساعة", "ساعتين", "ساعات", "ساعة"), if (h == 1L) "Last scan 1 hour ago" else "Last scan $h hours ago")
        else -> L.t("آخر فحص منذ " + arCount(d, "يوم", "يومين", "أيام", "يومًا"), "آخر فحص من " + arCount(d, "يوم", "يومين", "أيام", "يوم"), if (d == 1L) "Last scan 1 day ago" else "Last scan $d days ago")
    }
}

/** "you can fix N things to lower the risk", with the Arabic count words right. */
fun fixableLine(n: Int): String = L.t(
    "يمكنك ضبط " + arCount(n.toLong(), "أمر واحد", "أمرين", "أمور", "أمرًا") + " لتقليل الخطر",
    "تقدر تظبط " + arCount(n.toLong(), "حاجة واحدة", "حاجتين", "حاجات", "حاجة") + " علشان تقلل الخطر",
    if (n == 1) "You can fix 1 thing to lower the risk" else "You can fix $n things to lower the risk",
)

fun potential(r: ScanResult): Pair<Int, Int>? {
    if (r.verdict == "compromised") return null
    val gains = (r.findings.filter { it.fixes.isNotEmpty() }.map { it.sev.weight } +
        r.checks.filter { it.fix != null }.map { when (it.state) { CheckState.FAIL -> 3; CheckState.WARN -> 1; else -> 0 } })
        .filter { it > 0 }.sortedDescending()
    if (gains.isEmpty()) return null
    val n = minOf(3, gains.size)
    val to = minOf(100, r.score + gains.take(n).sum())
    return if (to > r.score) n to to else null
}

fun ageText(days: Int): String = when {
    days < 1 -> L.t("أُنشئ اليوم", "اتعمل النهارده", "created today")
    days < 31 -> L.t("أُنشئ منذ $days يوم", "اتعمل من $days يوم", "created $days days ago")
    days < 365 -> L.t("عمره ${days / 30} شهر", "عمره ${days / 30} شهر", "${days / 30} months old")
    else -> L.t("عمره ${days / 365} سنة", "عمره ${days / 365} سنة", "${days / 365} years old")
}

fun autoLabel(h: Int): String = when (h) {
    0 -> L.t("معطّل", "مقفول", "Off"); 12 -> L.t("كل 12 ساعة", "كل 12 ساعة", "Every 12 h"); 24 -> L.t("كل يوم", "كل يوم", "Daily"); else -> L.t("كل $h ساعات", "كل $h ساعات", "Every $h h")
}

fun gradeOf(v: Int): String = when { v >= 85 -> L.t("ممتاز", "ممتاز", "Excellent"); v >= 70 -> L.t("جيد", "كويس", "Good"); v >= 50 -> L.t("يحتاج إلى تحسين", "محتاج شغل", "Needs work"); else -> L.t("ضعيف", "ضعيف", "Weak") }

fun answerOf(v: String): String = when (v) {
    "compromised" -> L.t("غالبًا نعم: توجد علامات اختراق", "غالبًا أيوه: فيه علامات اختراق", "Probably yes: signs of compromise")
    "suspicious" -> L.t("غير متأكدين: توجد أمور تحتاج إلى التحقق منها", "مش متأكدين: فيه حاجات محتاجة تتأكد منها", "Not sure: some things need checking")
    "exposed" -> L.t("لا توجد علامات اختراق، لكن الهاتف مكشوف لثغرات مستغلة", "مفيش علامات اختراق، بس الموبايل مكشوف لثغرات مستغلة", "No signs of compromise, but the phone is open to exploited flaws")
    else -> L.t("لا، لا توجد علامات اختراق", "لأ، مفيش علامات اختراق", "No signs of compromise")
}

fun verdictColor(v: String): Color = when (v) { "compromised" -> C.Danger; "suspicious", "exposed" -> C.Warn; else -> C.Safe }
