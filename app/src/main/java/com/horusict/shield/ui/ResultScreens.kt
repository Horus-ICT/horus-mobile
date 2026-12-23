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

// The scan in progress and its report (moved from Screens.kt).
// ------------------------------------------------------------------ SCANNING
@Composable
fun ScanningScreen() {
    val steps = listOf(
        L.t("قراءة قائمة التطبيقات", "قراءة قايمة التطبيقات", "Reading the app list"),
        L.t("فحص التطبيقات والتوقيعات", "فحص التطبيقات والتوقيعات", "Checking apps and signatures"),
        L.t("فحص الصلاحيات", "فحص الصلاحيات", "Checking permissions"),
        L.t("فحص الشبكة والشهادات", "فحص الشبكة والشهادات", "Checking network and certificates"),
        L.t("حساب النتيجة", "حساب النتيجة", "Working out the result"),
    ) + (if (App.scanDeep) listOf(
        L.t("بصمات التطبيقات", "بصمات التطبيقات", "App fingerprints"),
        L.t("الـ DNS والتحكم في الهاتف", "الـ DNS والتحكم في الموبايل", "DNS and device control"),
        L.t("البيانات المُرسَلة", "البيانات اللي اتبعتت", "Data sent out"),
    ) else emptyList())
    val step = App.scanStep.coerceIn(0, steps.size)
    val prog by animateFloatAsState((step + 0.5f) / steps.size, tween(600), label = "p")
    val pct = (prog.coerceIn(0f, 1f) * 100).toInt()
    val safeCol = C.Safe
    val goldCol = C.Gold
    val trackCol = C.Line
    Backdrop {
        TopBar(L.t("فحص الجهاز", "فحص الجهاز", "Scanning"), null)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(164.dp).align(Alignment.CenterHorizontally).padding(top = 8.dp), contentAlignment = Alignment.Center) {
                androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                    val stroke = androidx.compose.ui.graphics.drawscope.Stroke(width = 7.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
                    drawArc(color = trackCol, startAngle = 0f, sweepAngle = 360f, useCenter = false, style = stroke)
                    drawArc(
                        brush = Brush.sweepGradient(listOf(safeCol, goldCol, safeCol)),
                        startAngle = -90f,
                        sweepAngle = 360f * prog.coerceIn(0.06f, 1f),
                        useCenter = false,
                        style = stroke,
                    )
                }
                HorusEye(Modifier.width(72.dp))
            }
            Text("$pct%", color = C.Gold, fontFamily = Montserrat, fontSize = 30.sp, fontWeight = FontWeight.SemiBold, style = Ltr, modifier = Modifier.align(Alignment.CenterHorizontally))
            Text(L.t("جارٍ فحص الجهاز…", "جاري فحص الجهاز…", "Scanning the device…"), color = C.Text, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.CenterHorizontally))
            HCard(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
                steps.forEachIndexed { i, s ->
                    val done = i < step; val now = i == step
                    Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                        when {
                            done -> Ico(R.drawable.ic_check_circle, C.Safe, 20.dp)
                            // a Faience/Gold ring with a dot: clear in both live view and still screenshots
                            now -> Box(Modifier.size(20.dp).border(2.dp, C.Safe, CircleShape), contentAlignment = Alignment.Center) { Dot(C.Gold, 8.dp) }
                            else -> Ico(R.drawable.ic_circle, C.Line, 20.dp)
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(s, color = when { now -> C.Text; done -> C.Text2; else -> C.Muted }, fontSize = 15.sp, fontWeight = if (now) FontWeight.SemiBold else FontWeight.Normal)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

// ------------------------------------------------------------------ RESULT (report)
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ResultScreen() {
    val r = App.result ?: run { App.screen = Screen.HOME; return }
    val ctx = LocalContext.current
    var confirm by remember { mutableStateOf<Finding?>(null) }
    var rootAsk by remember { mutableStateOf<Pair<Finding, Fix>?>(null) }
    var sevFilter by remember(r.atMillis) { mutableIntStateOf(0) } // 0=all, 1=crit+high, 2=med, 3=low
    val nHigh = remember(r.findings) { r.findings.count { it.sev == com.horusict.shield.Sev.CRIT || it.sev == com.horusict.shield.Sev.HIGH } }
    val nMed = remember(r.findings) { r.findings.count { it.sev == com.horusict.shield.Sev.MED } }
    val nLow = remember(r.findings) { r.findings.count { it.sev == com.horusict.shield.Sev.LOW } }
    val visibleFindings = remember(r.findings, sevFilter) {
        when (sevFilter) {
            1 -> r.findings.filter { it.sev == com.horusict.shield.Sev.CRIT || it.sev == com.horusict.shield.Sev.HIGH }
            2 -> r.findings.filter { it.sev == com.horusict.shield.Sev.MED }
            3 -> r.findings.filter { it.sev == com.horusict.shield.Sev.LOW }
            else -> r.findings
        }
    }
    Backdrop {
        TopBar(L.t("تقرير الفحص", "تقرير الفحص", "Scan report"), { App.screen = Screen.HOME }) {
            Box(Modifier.size(48.dp).clip(CircleShape).clickable { Actions.shareText(ctx, Actions.summary(r, App.device)) }, contentAlignment = Alignment.Center) { Ico(R.drawable.ic_share, C.Muted, 22.dp) }
        }
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                val stamp0 = remember { Animatable(if (App.justScanned) 0f else 1f) }
                val haptic = LocalHapticFeedback.current
                LaunchedEffect(r.atMillis) {
                    if (App.justScanned) {
                        App.justScanned = false
                        stamp0.animateTo(1f, tween(320, easing = FastOutSlowInEasing))
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                }
                val k = stamp0.value
                val tc = verdictColor(r.verdict)
                Column(Modifier.fillMaxWidth().graphicsLayer { alpha = k; val sc = 1.06f - 0.06f * k; scaleX = sc; scaleY = sc }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)).background(if (r.verdict == "compromised") C.DangerBg else if (r.verdict == "suspicious" || r.verdict == "exposed") C.IconBg else C.SafeBg), contentAlignment = Alignment.Center) {
                        Ico(if (r.verdict != "clean") R.drawable.ic_warning else R.drawable.ic_horus_lotus, tc, 28.dp)
                    }
                    Text(verdictTitle(r.verdict), color = C.Text, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    Text(reportLead(r), color = C.Text2, fontSize = 15.sp)
                    // why we say this: the findings that decided the verdict, in the report's own words
                    if (r.basis.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(L.t("لماذا نقول هذا:", "ليه بنقول كده:", "Why we say this:"), color = C.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        r.basis.forEach { b -> Row(verticalAlignment = Alignment.Top) { Text("•", color = tc, fontSize = 14.sp); Spacer(Modifier.width(8.dp)); Text(b, color = C.Text2, fontSize = 14.sp) } }
                    }
                    Text((if (r.deep) L.t("فحص عميق", "فحص عميق", "Deep scan") else L.t("فحص سريع", "فحص سريع", "Quick scan")) + L.t("، ", "، ", ", ") + dayLabel(r.atMillis), color = C.Muted, fontSize = 13.sp)
                    val before = App.scoreBefore
                    if (before != null && before != r.score) Text(
                        if (r.score > before) L.t("ارتفعت درجة الأمان من $before% إلى ${r.score}%", "درجة الأمان زادت من $before% لـ ${r.score}%", "Security score went up from $before% to ${r.score}%")
                        else L.t("انخفضت درجة الأمان من $before% إلى ${r.score}%", "درجة الأمان نزلت من $before% لـ ${r.score}%", "Security score went down from $before% to ${r.score}%"),
                        color = if (r.score > before) C.Safe else C.Warn, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            // the numbers in one line, so what to do comes right after the verdict
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    HCard(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
                        val sc = if (r.verdict == "compromised") C.Danger else scoreColor(r.score)
                        val p = potential(r)
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(L.t("درجة الأمان", "درجة الأمان", "Security score"), color = C.Text2, fontSize = 15.sp, modifier = Modifier.weight(1f))
                            Text("${r.score}%", color = sc, fontSize = 22.sp, fontWeight = FontWeight.Bold, style = Ltr)
                        }
                        Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(C.Line)) {
                            if (p != null && p.second > r.score) Box(Modifier.fillMaxWidth(p.second / 100f).fillMaxHeight().background(C.Safe.copy(alpha = 0.35f)))
                            Box(Modifier.fillMaxWidth(r.score / 100f).fillMaxHeight().background(sc))
                        }
                        // the score also counts settings and apps, so "no signs" and 68% are not a contradiction
                        if (r.verdict != "compromised" && r.verdict != "suspicious" && r.score < 85) Text(L.t("تقيس هذه النسبة إعدادات الهاتف والتطبيقات، لا علامات الاختراق فقط.", "النسبة دي بتقيس إعدادات الموبايل والتطبيقات، مش علامات الاختراق بس.", "This score measures the phone's settings and apps, not only signs of compromise."), color = C.Muted, fontSize = 13.sp)
                        if (p != null) Text(L.t("أول ${p.first} خطوات في الأسفل توصلك إلى ${p.second}%", "أول ${p.first} حاجات تحت توصلك لـ ${p.second}%", "The first ${p.first} things below take you to ${p.second}%"), color = C.Muted, fontSize = 13.sp)
                    }
                    // a quick scan leaves things unchecked: the deep scan stays the first button
                    if (!r.deep) Primary(L.t("أجرِ فحصًا عميقًا", "اعمل فحص عميق", "Run a deep scan"), { App.startScan(deep = true) })
                }
            }
            item { FixNote() }
            item { SectionTitle(if (r.findings.isEmpty()) L.t("لا يوجد ما يستدعي التصرف", "مفيش حاجة محتاجة تتصرف فيها", "Nothing needs action") else L.t("ابدأ بهذا الترتيب (${r.findings.size})", "ابدأ بالترتيب ده (${r.findings.size})", "Start in this order (${r.findings.size})")) }
            if (r.findings.size > 1) item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Choice(L.t("الكل (${r.findings.size})", "الكل (${r.findings.size})", "All (${r.findings.size})"), sevFilter == 0) { sevFilter = 0 }
                    if (nHigh > 0) Choice(L.t("خطير ($nHigh)", "خطير ($nHigh)", "Critical & High ($nHigh)"), sevFilter == 1) { sevFilter = 1 }
                    if (nMed > 0) Choice(L.t("متوسط ($nMed)", "متوسط ($nMed)", "Medium ($nMed)"), sevFilter == 2) { sevFilter = 2 }
                    if (nLow > 0) Choice(L.t("منخفض ($nLow)", "بسيط ($nLow)", "Low ($nLow)"), sevFilter == 3) { sevFilter = 3 }
                }
            }
            itemsIndexed(visibleFindings, key = { _, f -> f.key }) { i, f -> FindingRow(i + 1, f) { fx ->
                when {
                    fx == Fix.UNINSTALL && f.stalker -> confirm = f
                    fx == Fix.ROOT_STOP || fx == Fix.ROOT_DISABLE || fx == Fix.ROOT_BLOCKNET -> rootAsk = f to fx
                    else -> { App.beginFix(f); Actions.open(ctx, fx, f.pkg) }
                }
            } }
            item { BeyondPhoneCard(r) }
            item { Secondary(L.t("ماذا حدث على هاتفك (الخط الزمني)", "إيه اللي حصل على موبايلك (الخط الزمني)", "What happened on your phone (timeline)"), { App.go(Screen.TIMELINE) }, Modifier.fillMaxWidth()) }
            if (r.deep) item { Secondary(L.t("افحص مرة أخرى", "افحص تاني", "Scan again"), { App.startScan(deep = true) }, Modifier.fillMaxWidth()) }
            if (r.changes.isNotEmpty()) item {
                SectionTitle(L.t("ما تغيّر منذ آخر فحص", "اتغيّر من آخر فحص", "Changed since last scan"))
                HCard(Modifier.fillMaxWidth()) { r.changes.forEach { Text(it, color = C.Text2, fontSize = 14.sp) } }
            }
            item {
                SectionTitle(L.t("إعدادات الأمان", "إعدادات الأمان", "Security settings"))
                var showOk by remember { mutableStateOf(false) }
                val bad = r.checks.filter { it.state != CheckState.PASS }
                val ok = r.checks.filter { it.state == CheckState.PASS }
                HCard(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)) {
                    bad.forEach { CheckRow(it) }
                    if (ok.isNotEmpty()) {
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { showOk = !showOk }, verticalAlignment = Alignment.CenterVertically) {
                            Ico(R.drawable.ic_check_circle, C.Safe, 20.dp); Spacer(Modifier.width(10.dp))
                            Text(L.t("${ok.size} إعدادات سليمة", "${ok.size} إعدادات تمام", "${ok.size} settings are fine"), color = C.Safe, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            Text(if (showOk) L.t("إخفاء", "اخفي", "Hide") else L.t("عرضها", "اعرضها", "Show"), color = C.GoldLight, fontSize = 13.sp)
                        }
                        if (showOk) ok.forEach { CheckRow(it) }
                    }
                }
            }
            if (r.doors.isNotEmpty()) item {
                SectionTitle(L.t("من أين يمكن أن يدخل غريب", "الغريب يقدر يدخل منين", "Where a stranger could get in"))
                HCard(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)) {
                    Text(L.t("هذه تفتح ما يرسله أشخاص لا تعرفهم، وأحيانًا قبل أن تراه. التحديث هو القفل.", "دي بتفتح اللي بيبعته ناس متعرفهاش، وساعات قبل ما تشوفه. التحديث هو القفل.", "These open what people you do not know send you, sometimes before you see it. Updating is the lock."), color = C.Muted, fontSize = 13.sp)
                    r.doors.forEach { d ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(d.label + (if (L.ar) "، " else ", ") + d.app, color = C.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                Text(d.detail, color = C.Muted, fontSize = 13.sp)
                            }
                            Spacer(Modifier.width(10.dp))
                            Text(when (d.state) { CheckState.PASS -> L.t("سليم", "تمام", "OK"); else -> L.t("حدّث", "حدّث", "Update") }, color = checkColor(d.state), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            item {
                SectionTitle(L.t("من يستطيع سماعك ورؤيتك", "مين يقدر يسمعك ويشوفك", "Who can hear and see you"))
                HCard(Modifier.fillMaxWidth()) {
                    Text(L.t("التطبيقات التي ثبّتها والتي تملك هذه الصلاحيات الآن:", "التطبيقات اللي إنت مسطّبها ومعاها الصلاحيات دي دلوقتي:", "Apps you installed that hold these permissions now:"), color = C.Muted, fontSize = 13.sp)
                    r.exposure.forEach { e ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                            Column(Modifier.weight(1f)) {
                                Text(e.label, color = C.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                Text(if (e.apps.isEmpty()) L.t("لا يوجد أي تطبيق", "ولا تطبيق", "None") else e.apps.joinToString(if (L.ar) "، " else ", "), color = C.Muted, fontSize = 13.sp)
                            }
                            Text(e.apps.size.toString(), color = if (e.apps.isEmpty()) C.Safe else C.GoldLight, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    ActionText(L.t("افتح مدير الصلاحيات", "افتح مدير الصلاحيات", "Open permission manager")) { openPermissionManager(ctx) }
                }
            }
            if (r.verified.isNotEmpty()) item {
                SectionTitle(L.t("تحققنا من", "اتأكدنا من", "Verified"))
                HCard(Modifier.fillMaxWidth()) { r.verified.forEach { Text(it, color = C.Text2, fontSize = 14.sp) } }
            }
            item {
                Text(L.t("يرى التطبيق ما يسمح أندرويد لأي تطبيق برؤيته، دون Root. وقد لا تظهر هنا برامج التجسس المتقدمة جدًا. إن كان شكّك قويًا، فافحص الهاتف أيضًا ببرنامج Horus Shield على الكمبيوتر عبر الكابل.", "التطبيق بيشوف اللي أندرويد بيسمح لأي تطبيق يشوفه، من غير Root. برامج التجسس المتقدمة جدًا ممكن متبانش هنا. لو شاكك جامد، افحص الموبايل كمان من برنامج Horus Shield على الكمبيوتر بالكابل.",
                    "The app sees what Android lets any app see, without root. Very advanced spyware may not show here. If you strongly suspect something, also scan the phone with Horus Shield on a computer over USB."),
                    color = C.Dim, fontSize = 12.sp, modifier = Modifier.padding(vertical = 16.dp))
            }
        }
    }
    rootAsk?.let { (f, fx) ->
        val what = when (fx) {
            Fix.ROOT_STOP -> L.t("سيُغلق التطبيق الآن. وإن كان يعمل تلقائيًا فسيعود بعد قليل.", "هيقفل التطبيق دلوقتي. لو بيشتغل لوحده هيرجع تاني بعد شوية.", "This closes the app now. If it starts itself, it will come back later.")
            Fix.ROOT_DISABLE -> L.t("سيُعطَّل التطبيق بالكامل حتى تعيده. لن تُحذف بياناته، ويمكنك إعادته من الإعدادات.", "هيعطّل التطبيق بالكامل لحد ما ترجّعه. بياناته مش هتتمسح، وتقدر ترجّعه من الإعدادات.", "This disables the app until you restore it. Its data is kept, and you can restore it from Settings.")
            else -> L.t("سيُمنع التطبيق من الوصول إلى الإنترنت حتى تعيده أو تعيد تشغيل الهاتف.", "هيمنع التطبيق يوصل للنت لحد ما ترجّعه أو تعمل Restart للموبايل.", "This blocks the app from the internet until you restore it or restart the phone.")
        }
        AlertDialog(
            onDismissRequest = { rootAsk = null }, shape = RoundedCornerShape(12.dp),
            containerColor = C.Surface, titleContentColor = C.Text, textContentColor = C.Text2,
            title = { Text(Actions.label(fx)) },
            text = { Text(what + "\n\n" + (f.pkg ?: "") + if (f.stalker) L.t("\n\nقد يلاحظ من ثبّت برنامج التجسس ذلك.", "\n\nاللي سطّب برنامج التجسس ممكن يلاحظ.", "\n\nWhoever installed the stalkerware may notice.") else "") },
            confirmButton = { TextButton(onClick = { rootAsk = null; f.pkg?.let { App.rootAction(fx, it) } }) { Text(L.t("نفّذ", "نفّذ", "Do it"), color = C.Danger) } },
            dismissButton = { TextButton(onClick = { rootAsk = null }) { Text(L.t("إلغاء", "إلغاء", "Cancel"), color = C.GoldLight) } },
        )
    }
    if (App.rootMsg.isNotEmpty() && App.screen == Screen.RESULT) {
        AlertDialog(
            onDismissRequest = { App.rootMsg = "" }, containerColor = C.Surface, textContentColor = C.Text, shape = RoundedCornerShape(12.dp),
            text = { Text(App.rootMsg) }, confirmButton = { TextButton(onClick = { App.rootMsg = "" }) { Text(L.t("حسنًا", "تمام", "OK"), color = C.GoldLight) } },
        )
    }
    confirm?.let { f ->
        AlertDialog(
            onDismissRequest = { confirm = null }, shape = RoundedCornerShape(12.dp),
            containerColor = C.Surface, titleContentColor = C.Text, textContentColor = C.Text2,
            title = { Text(L.t("قبل حذفه", "قبل ما تمسحه", "Before you remove it")) },
            text = { Text(L.t("سيعلم من ثبّت برنامج التجسس هذا أنه حُذف. إن شعرت بأن هناك خطرًا عليك منه، فاحفظ الملخص أولًا واطلب المساعدة من شخص تثق به، ثم احذفه.", "اللي سطّب برنامج التجسس ده هيعرف إنه اتمسح. لو حاسس إن فيه خطر عليك منه، احفظ الملخص الأول واطلب مساعدة من حد تثق فيه، وبعدين امسحه.",
                "Whoever installed this stalkerware will notice it is gone. If you feel at risk from them, save the summary first and get help from someone you trust, then remove it.")) },
            confirmButton = { TextButton(onClick = { confirm = null; App.beginFix(f); Actions.open(ctx, Fix.UNINSTALL, f.pkg) }) { Text(L.t("فهمت، احذفه", "فاهم، امسحه", "I understand, remove it"), color = C.Danger) } },
            dismissButton = { TextButton(onClick = { confirm = null; Actions.shareText(ctx, Actions.summary(r, App.device)) }) { Text(L.t("احفظ الملخص أولًا", "احفظ الملخص الأول", "Save the summary first"), color = C.GoldLight) } },
        )
    }
}

/** The sentence under the verdict: how many apps were checked and what the steps below are for. */
fun reportLead(r: ScanResult): String {
    val apps = r.appCount.toLong()
    val appsMsa = arCount(apps, "تطبيقًا واحدًا", "تطبيقين", "تطبيقات", "تطبيقًا"); val appsEg = arCount(apps, "تطبيق واحد", "تطبيقين", "تطبيقات", "تطبيق")
    val n = r.findings.size
    return when (r.verdict) {
        "compromised" -> {
            val i = r.iocCount.toLong()
            L.t("وجدنا " + arCount(i, "علامة اختراق واحدة", "علامتي اختراق", "علامات اختراق", "علامة اختراق") + ". نفّذ الخطوات في الأسفل بالترتيب.",
                "لقينا " + arCount(i, "علامة اختراق واحدة", "علامتين اختراق", "علامات اختراق", "علامة اختراق") + ". اعمل الخطوات اللي تحت بالترتيب.",
                if (i == 1L) "We found 1 sign of compromise. Do the steps below in order." else "We found $i signs of compromise. Do the steps below in order.")
        }
        "suspicious" -> L.t("فحصنا $appsMsa. توجد أمور تحتاج إلى التحقق منها، ابدأ بالخطوات في الأسفل.", "فحصنا $appsEg. فيه حاجات محتاجة تتأكد منها، ابدأ بالخطوات اللي تحت.", "We checked $apps apps. Some things need checking; start with the steps below.")
        "exposed" -> L.t("فحصنا $appsMsa ولم نجد علامات على هجوم، لكن الهاتف لم يحصل بعد على إصلاحات لثغرات استُخدمت في هجمات حقيقية.", "فحصنا $appsEg ومالقيناش علامات هجوم، بس الموبايل لسه مخدش إصلاحات لثغرات اتستخدمت في هجمات حقيقية.",
            "We checked $apps apps and found no signs of an attack, but the phone has not yet received fixes for flaws used in real attacks.")
        else -> if (n == 0) L.t("فحصنا $appsMsa ولم نجد علامات اختراق.", "فحصنا $appsEg ومالقيناش علامات اختراق.", "We checked $apps apps and found no signs of compromise.")
            else L.t("فحصنا $appsMsa ولم نجد علامات اختراق. " + fixableLine(n) + ".", "فحصنا $appsEg ومالقيناش علامات اختراق. " + fixableLine(n) + ".", "We checked $apps apps and found no signs of compromise. " + fixableLine(n) + ".")
    }
}

/** One number with its label, three to a row inside the report's summary card. */
@Composable
private fun MiniStat(value: String, label: String, color: Color, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = color, fontFamily = Montserrat, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, style = Ltr)
        Text(label, color = C.Muted, fontSize = 12.sp, textAlign = TextAlign.Center, maxLines = 2)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FindingRow(n: Int, f: Finding, onFix: (Fix) -> Unit) {
    var open by remember(f.key) { mutableStateOf(false) }
    val col = sevColor(f.sev)
    HCard(Modifier.fillMaxWidth(), border = if (f.ioc) col.copy(alpha = 0.6f) else null) {
        Row(verticalAlignment = Alignment.Top) {
            val nc = if (f.ioc) C.Danger else C.Warn
            Box(Modifier.size(28.dp).clip(CircleShape).border(1.5.dp, nc, CircleShape), contentAlignment = Alignment.Center) {
                Text(n.toString(), color = nc, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(f.title, color = C.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(f.why, color = C.Muted, fontSize = 13.sp)
                Text(L.t("ما الذي تفعله: ", "تعمل إيه: ", "What to do: ") + f.todo, color = C.Text2, fontSize = 13.sp)
                if (f.evidence.isNotEmpty()) {
                    Text(if (open) L.t("إخفاء التفاصيل", "اخفي التفاصيل", "Hide details") else L.t("التفاصيل (${f.evidence.size})", "التفاصيل (${f.evidence.size})", "Details (${f.evidence.size})"),
                        color = C.Muted, fontSize = 12.sp, modifier = Modifier.clickable { open = !open }.padding(vertical = 4.dp))
                    if (open) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(C.Bg).padding(10.dp)) {
                        f.evidence.forEach { Text(it, color = C.Muted, fontSize = 12.sp) }
                    }
                }
                val topic = AskKB.topicFor(f.key)
                if (f.fixes.isNotEmpty() || topic != null) FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    f.fixes.forEach { fx -> ActionText(Actions.label(fx)) { onFix(fx) } }
                    if (topic != null) ActionText(L.t("اشرح لي", "اشرحلي", "Explain")) { Ask.open(Screen.RESULT, topic) }
                }
            }
            Spacer(Modifier.width(6.dp))
            Box(Modifier.padding(top = 6.dp)) { Dot(col, 8.dp) }
        }
    }
}

@Composable
fun CheckRow(c: Check) {
    val ctx = LocalContext.current
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(c.name, color = C.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(c.detail + if (c.hint.isNotEmpty() && c.state != CheckState.PASS) "  ·  ${c.hint}" else "", color = C.Muted, fontSize = 12.sp)
            val fx = c.fix
            if (fx != null && c.state != CheckState.PASS) ActionText(L.t("افتح الإعداد", "افتح الإعداد", "Open the setting")) { Actions.open(ctx, fx) }
        }
        Spacer(Modifier.width(10.dp))
        Text(when (c.state) { CheckState.PASS -> L.t("سليم", "تمام", "OK"); CheckState.WARN -> L.t("راجِع", "راجع", "Check"); CheckState.FAIL -> L.t("خطر", "خطر", "Risk") },
            color = checkColor(c.state), fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}
