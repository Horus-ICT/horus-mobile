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
import com.horusict.shield.Accounts
import com.horusict.shield.App
import com.horusict.shield.BuildConfig
import com.horusict.shield.Check
import com.horusict.shield.Control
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
import com.horusict.shield.Usage
import com.horusict.shield.Updater
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** A tab screen: content plus the bottom bar. */
@Composable
fun TabScreen(tab: Tab, content: @Composable () -> Unit) {
    Backdrop {
        Box(Modifier.weight(1f).fillMaxWidth()) { content() }
        BottomBar(tab) { t ->
            App.screen = when (t) {
                Tab.SECURITY -> Screen.HOME
                Tab.PROTECT -> Screen.PROTECT
                Tab.TOOLS -> Screen.TOOLS
                Tab.SETTINGS -> Screen.SETTINGS
            }
        }
    }
}

// ------------------------------------------------------------------ shield drawing
private object ShieldPaths {
    val shield = PathParser().parsePathString("M50 4 L92 18 V52 C92 80 74 100 50 108 C26 100 8 80 8 52 V18 Z").toPath()
    val hole = PathParser().parsePathString("M45 54 L42 76 H58 L55 54 Z").toPath()
}

/** The gold shield from the design, optionally with a keyhole. Drawn in a 100 x 112 box. */
@Composable
fun GoldShield(modifier: Modifier, keyhole: Boolean = false) {
    Canvas(modifier) {
        val s = minOf(size.width / 100f, size.height / 112f)
        translate((size.width - 100f * s) / 2f, (size.height - 112f * s) / 2f) {
            scale(s, s, pivot = Offset.Zero) {
                drawPath(ShieldPaths.shield, Brush.radialGradient(listOf(Color(0xFF0E3A48), Color(0xFF0D1529)), center = Offset(50f, 45f), radius = 60f))
                drawPath(ShieldPaths.shield, Brush.verticalGradient(listOf(Color(0xFFF3D98E), Color(0xFFA9831F)), 0f, 112f), style = Stroke(4.5f, join = StrokeJoin.Round))
                if (keyhole) {
                    val g = Brush.verticalGradient(listOf(Color(0xFFF3D98E), Color(0xFFA9831F)), 30f, 80f)
                    drawCircle(g, 11f, Offset(50f, 46f)); drawPath(ShieldPaths.hole, g)
                }
            }
        }
    }
}

// ------------------------------------------------------------------ SPLASH
/** The mark alone on the night navy: no wings, rings or spaced capitals, like the rest of the redesign. */
@Composable
fun SplashScreen() {
    Backdrop {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            HorusEye(Modifier.width(160.dp))
            Spacer(Modifier.height(20.dp))
            Text("Horus Shield", color = C.Text, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, style = Ltr)
            Spacer(Modifier.height(64.dp))
        }
    }
}

// ------------------------------------------------------------------ HOME
/**
 * Home: one status card that says what was found and why, one main button, the services.
 * The card follows the verdict: no scan yet, no signs (with the settings you can fix),
 * needs a review, or signs of compromise (then the main button leads to the steps).
 */
@Composable
fun HomeScreen() = TabScreen(Tab.SECURITY) {
    val last = App.lastScore
    val v = App.lastVerdict
    val r = App.result
    val danger = last != null && v == "compromised"
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            HorusEye(Modifier.width(38.dp))
            Spacer(Modifier.width(8.dp))
            Text("Horus Shield", color = C.Text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, style = Ltr)
        }
        UpdateBanner()
        UpdateNeededBanner()
        AlertBanner()
        AlertsOffBanner()
        StatusCard(last, v, r)
        if (last != null) Text(
            L.t("سجل الفحوصات", "الفحوصات اللي فاتت", "Scan history"), color = C.Text2, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { App.go(Screen.REPORTS) }.heightIn(min = 44.dp).padding(vertical = 12.dp),
        )
        when {
            danger && r != null -> Primary(L.t("اعرف ماذا تفعل", "اعرف تعمل إيه", "See what to do"), { App.screen = Screen.RESULT })
            last == null -> Primary(L.t("أجرِ أول فحص", "اعمل أول فحص", "Run a first scan"), { App.startScan(deep = true) })
            else -> Primary(L.t("افحص موبايلي", "افحص موبايلي", "Scan my phone"), { App.startScan(deep = true) })
        }
        LiveProtectStrip()
        Text(L.t("ماذا تريد أن تفعل؟", "عايز تعمل إيه؟", "What do you want to do?"), color = C.Text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp))
        // at most 4 tiles: the services this person opens most (counted on the phone only), then Studio's order;
        // every service is in the Services tab. "Someone is watching me" has its own row below, so it is never a tile too.
        val tiles = Usage.order(Studio.homeOrder, Usage.counts(), listOf("ask", "apk"))
            .filter { Studio.on(it) && it != "help" }.mapNotNull { homeTileSpec(it) }.take(4)
        tiles.chunked(2).forEach { pair ->
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEach { t -> HomeTile(t.icon, t.label, t.hint, Modifier.weight(1f), t.go) }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        // calm by default; red only when the last scan found signs of compromise
        if (Studio.on("help")) HCard(Modifier.fillMaxWidth(), border = if (danger) C.Danger.copy(alpha = 0.55f) else null, bg = if (danger) C.DangerBg else null,
            onClick = { App.go(Screen.HELP) }, padding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Ico(R.drawable.ic_lifebuoy, if (danger) C.Danger else C.Text2, 22.dp); Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(L.t("أحدهم يراقبني", "حد بيراقبني", "Someone is watching me"), color = C.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text(L.t("خطة آمنة وأرقام المساعدة", "خطة آمنة وأرقام المساعدة", "A safe plan and helplines"), color = C.Muted, fontSize = 13.sp)
                }
                Ico(if (L.ar) R.drawable.ic_chev_left else R.drawable.ic_chev_right, C.Dim, 18.dp)
            }
        }
        HCard(Modifier.fillMaxWidth(), onClick = { App.go(Screen.SCAMMED) }, padding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Ico(R.drawable.ic_warning, C.Text2, 22.dp); Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(L.t("تعرّضتُ لاحتيال", "اتنصب عليّا", "I was scammed"), color = C.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text(L.t("ماذا تفعل في أول ساعة", "تعمل إيه في أول ساعة", "What to do in the first hour"), color = C.Muted, fontSize = 13.sp)
                }
                Ico(if (L.ar) R.drawable.ic_chev_left else R.drawable.ic_chev_right, C.Dim, 18.dp)
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

/** Compact live-protection status strip on Home: shows active shields at a glance and opens the Protect tab. */
@Composable
private fun LiveProtectStrip() {
    val guardOn = com.horusict.shield.Guard.on
    val pauseOn = guardOn && com.horusict.shield.Guard.pause
    val netOn = com.horusict.shield.NetWatch.supported && com.horusict.shield.NetWatch.on
    val pills = buildList {
        add(L.t("الحارس", "الحارس", "Guard") to guardOn)
        add(L.t("وقفة حورس", "وقفة حورس", "Pause") to pauseOn)
        if (com.horusict.shield.NetWatch.supported) add(L.t("الشبكة", "الشبكة", "Net Watch") to netOn)
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        pills.forEach { (label, on) ->
            Row(
                Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                    .background(if (on) C.SafeBg else C.Surface)
                    .border(1.dp, if (on) C.Safe.copy(alpha = 0.4f) else C.Line, RoundedCornerShape(12.dp))
                    .clickable { App.screen = Screen.PROTECT }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Dot(if (on) C.Safe else C.Dim, 7.dp)
                Spacer(Modifier.width(6.dp))
                Text(label, color = if (on) C.Text else C.Muted, fontSize = 12.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
            }
        }
    }
}

/** The status card at the top of Home. Words come from the verdict and the last report's own findings. */
@Composable
private fun StatusCard(last: Int?, v: String?, r: ScanResult?) {
    if (last == null) {
        HCard(Modifier.fillMaxWidth(), padding = PaddingValues(18.dp)) {
            Illustration(R.drawable.illus_first, 120.dp, Modifier.align(Alignment.CenterHorizontally))
            StatusLabel(C.Muted, L.t("لم يُجرَ أي فحص بعد", "لسه مفيش فحص", "No scan yet"))
            Text(L.t("أجرِ أول فحص لتعرف حالة هاتفك", "اعمل أول فحص علشان تعرف حالة موبايلك", "Run a first scan to see how your phone is doing"), color = C.Text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text(L.t("يجري الفحص كله على هاتفك، ولا يخرج منه شيء عنك.", "الفحص كله بيتم على موبايلك، ومفيش حاجة عنك بتطلع برّه.", "The whole scan runs on your phone; nothing about you leaves it."), color = C.Text2, fontSize = 15.sp)
        }
        return
    }
    val col = verdictColor(v ?: "clean")
    // the report lists the most important things first; the card shows the first three
    val items = r?.findings?.let { f -> if (v == "compromised") f.filter { it.ioc }.ifEmpty { f } else f }.orEmpty()
    HCard(Modifier.fillMaxWidth(), border = if (v == "compromised") C.Danger.copy(alpha = 0.55f) else null, bg = if (v == "compromised") C.DangerBg else null, padding = PaddingValues(18.dp)) {
        // with no signs and nothing to fix the heading says it all; a label saying the same would repeat it
        if (v == "compromised" || v == "suspicious" || v == "exposed" || items.isNotEmpty()) StatusLabel(col, when (v) { "compromised" -> L.t("خطر", "خطر", "Danger"); "suspicious" -> L.t("يحتاج إلى مراجعة", "محتاج مراجعة", "Needs a review"); "exposed" -> L.t("مكشوف", "مكشوف", "Exposed"); else -> L.t("لا علامات اختراق", "مفيش علامات اختراق", "No signs of compromise") })
        val head = when {
            v == "compromised" -> L.t("توجد علامات اختراق", "فيه علامات اختراق", "Signs of compromise")
            v == "suspicious" -> L.t("توجد أمور تحتاج إلى التحقق منها", "فيه حاجات محتاجة تتأكد منها", "Some things need checking")
            v == "exposed" -> L.t("لا علامات اختراق، لكن الهاتف مكشوف لثغرات مستغلة", "مفيش علامات اختراق، بس الموبايل مكشوف لثغرات مستغلة", "No signs of compromise, but open to exploited flaws")
            items.isNotEmpty() -> fixableLine(items.size)
            else -> L.t("لم نجد علامات اختراق", "مالقيناش علامات اختراق", "No signs of compromise found")
        }
        Text(head, color = C.Text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        items.take(3).forEach { f ->
            Row(verticalAlignment = Alignment.Top) {
                Text("•", color = col, fontSize = 15.sp); Spacer(Modifier.width(8.dp))
                Text(f.title, color = C.Text2, fontSize = 15.sp, maxLines = 2)
            }
        }
        Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(agoLabel(App.lastScanAt), color = C.Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
            // with signs of compromise the main button already opens the report
            if (r != null && v != "compromised") Text(L.t("اعرض التقرير", "اعرض التقرير", "View report") + " " + fwd(), color = C.Gold, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { App.screen = Screen.RESULT }.heightIn(min = 44.dp).padding(horizontal = 4.dp, vertical = 11.dp))
        }
    }
}

@Composable
private fun StatusLabel(color: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Dot(color, 10.dp); Spacer(Modifier.width(8.dp))
        Text(text, color = color, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

private class TileSpec(val icon: Int, val label: String, val hint: String, val go: () -> Unit)

private fun homeTileSpec(id: String): TileSpec? = when (id) {
    "link" -> TileSpec(R.drawable.ic_link, L.t("افحص رابطًا", "افحص لينك", "Check a link"), L.t("قبل أن تفتحه", "قبل ما تفتحه", "Before you open it")) { App.linkResult = null; App.msgResult = null; App.qr = null; App.qrMsg = ""; App.go(Screen.LINK) }
    "bank" -> TileSpec(R.drawable.ic_bank, L.t("تطبيقات البنوك", "تطبيقات البنوك", "Bank apps"), L.t("رسمية أم مزيفة؟", "رسمية ولا مزيفة؟", "Official or fake?")) { App.bankApps = null; App.go(Screen.BANKAPPS) }
    "whatsapp" -> TileSpec(R.drawable.ic_phone, L.t("واتساب والمكالمات", "واتساب والمكالمات", "WhatsApp and calls"), L.t("امنع سرقة حسابك", "امنع سرقة حسابك", "Stop account theft")) { App.go(Screen.WHATSAPP) }
    "report" -> TileSpec(R.drawable.ic_flag, L.t("أبلغ عن احتيال", "بلّغ عن نصب", "Report a scam"), L.t("رابط أو رقم", "لينك أو رقم", "A link or number")) { App.reportMsg = ""; App.go(Screen.SCAMREPORT) }
    "repair" -> TileSpec(R.drawable.ic_wrench, L.t("قبل الصيانة وبعدها", "قبل التصليح وبعده", "Repair check"), if (App.repairSavedAt > 0) L.t("قارن الآن", "قارن دلوقتي", "Compare now") else L.t("احفظ حالة الهاتف", "احفظ حالة الموبايل", "Save the phone's state")) { App.go(Screen.REPAIR) }
    "trackers" -> TileSpec(R.drawable.ic_radar, L.t("أجهزة التتبع", "أجهزة التتبع", "Trackers"), L.t("مثل AirTag", "زي AirTag", "AirTag and others")) { App.go(Screen.TRACKERS) }
    "help" -> TileSpec(R.drawable.ic_lifebuoy, L.t("أحدهم يراقبني", "حد بيراقبني", "Someone is watching me"), L.t("خطة آمنة", "خطة آمنة", "A safe plan")) { App.go(Screen.HELP) }
    "apk" -> TileSpec(R.drawable.ic_shield_key, L.t("افحص تطبيقًا", "افحص تطبيق", "Check an app"), L.t("قبل أن تثبّته", "قبل ما تسطّبه", "Before installing")) { App.apkFacts = null; App.apkResult = null; App.apkMsg = ""; App.go(Screen.APK) }
    "ask" -> TileSpec(R.drawable.ic_chat, L.t("اسأل حورس", "اسأل حورس", "Ask Horus"), L.t("أسئلة ونصائح", "أسئلة ونصايح", "Questions and tips")) { Ask.open(Screen.HOME) }
    else -> null
}

/**
 * Shown when Horus Studio asks this version to update (the signed control file's minVersion). It only asks:
 * the app keeps working. Hidden once the update itself is on screen.
 */
@Composable
fun UpdateNeededBanner() {
    if (!Control.updateNeeded() || App.update != null) return
    val ctx = LocalContext.current
    HCard(Modifier.fillMaxWidth(), border = C.Warn.copy(alpha = 0.8f)) {
        Row(verticalAlignment = Alignment.Top) {
            Ico(R.drawable.ic_warning, C.Warn, 24.dp); Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(L.t("حدّث Horus Shield", "حدّث Horus Shield", "Update Horus Shield"), color = C.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(L.t("نسختك قديمة ولم تعد تحصل على كل التحسينات والإصلاحات. حدّثها في أقرب وقت.", "نسختك قديمة ومش بتاخد كل التحسينات والإصلاحات. حدّثها في أقرب وقت.",
                    "Your version is out of date and no longer gets every fix. Please update soon."), color = C.Text2, fontSize = 13.sp)
            }
        }
        if (BuildConfig.SELF_UPDATE) ActionText(L.t("ابحث عن التحديث", "دوّر على التحديث", "Check for the update"), C.Warn) { App.checkUpdate() }
        else ActionText(L.t("افتح Google Play", "افتح Google Play", "Open Google Play"), C.Warn) {
            val id = ctx.packageName
            try { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("market://details?id=$id")).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
            catch (e: Exception) { try { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://play.google.com/store/apps/details?id=$id")).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e2: Exception) { } }
        }
    }
}

/** The urgent warning sent from Horus Studio: plain text, dismissible. */
@Composable
fun AlertBanner() {
    val a = Studio.alert ?: return
    val col = if (a.level == "danger") C.Danger else C.Warn
    HCard(Modifier.fillMaxWidth(), border = col.copy(alpha = 0.8f)) {
        Row(verticalAlignment = Alignment.Top) {
            Ico(R.drawable.ic_warning, col, 24.dp); Spacer(Modifier.width(10.dp))
            Text(Studio.text(a), color = C.Text, fontSize = 14.sp, modifier = Modifier.weight(1f))
        }
        ActionText(L.t("فهمت", "تمام، فهمت", "Got it"), col) { Studio.dismiss(a) }
    }
}

/** Something is watching (Guard, network watch or the automatic scan) but its notifications are blocked: say so, and fix it. */
@Composable
fun AlertsOffBanner() {
    val ctx = LocalContext.current
    if (App.notifyAllowed || !(com.horusict.shield.Guard.on || com.horusict.shield.NetWatch.on || App.autoHours > 0)) return
    HCard(Modifier.fillMaxWidth(), border = C.Warn.copy(alpha = 0.8f)) {
        Row(verticalAlignment = Alignment.Top) {
            Ico(R.drawable.ic_bell, C.Warn, 24.dp); Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(L.t("التنبيهات متوقفة", "التنبيهات مقفولة", "Alerts are off"), color = C.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(L.t("يراقب حورس الهاتف، لكنه لا يستطيع إخبارك بما يحدث.", "حورس بيراقب الموبايل، بس مش قادر يقولك إيه اللي بيحصل.", "Horus is watching the phone but cannot tell you what happens."), color = C.Text2, fontSize = 14.sp)
            }
        }
        ActionText(L.t("اسمح بالتنبيهات", "اسمح بالتنبيهات", "Allow alerts"), C.Warn) {
            try { ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, ctx.packageName).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) { }
        }
    }
}

@Composable
private fun HomeTile(icon: Int, label: String, hint: String, modifier: Modifier, onClick: () -> Unit) {
    HCard(modifier.fillMaxHeight().heightIn(min = 92.dp), onClick = onClick, padding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)) {
        Ico(icon, C.Gold, 24.dp)
        Text(label, color = C.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2)
        Text(hint, color = C.Muted, fontSize = 13.sp, maxLines = 2)
    }
}

// ------------------------------------------------------------------ SERVICES (the Tools tab)
@Composable
fun ToolsScreen() = TabScreen(Tab.TOOLS) {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxSize()) {
        TopBar(L.t("الخدمات", "الخدمات", "Services"), null)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (listOf("link", "bank", "whatsapp", "report").any { Studio.on(it) }) {
            SectionTitle(L.t("فلوسك وحساباتك", "فلوسك وحساباتك", "Your money and accounts"))
            HCard(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 14.dp, vertical = 2.dp)) {
                if (Studio.on("link")) ListRow(L.t("افحص رابطًا", "افحص لينك", "Check a link"), L.t("قبل أن تفتح أي رابط من واتساب أو رسالة", "قبل ما تفتح أي لينك من واتساب أو رسالة", "Before you open a link from WhatsApp or a message"), icon = R.drawable.ic_link, onClick = { App.linkResult = null; App.msgResult = null; App.qr = null; App.qrMsg = ""; App.go(Screen.LINK) }, last = !Studio.on("bank") && !Studio.on("whatsapp") && !Studio.on("report"))
                if (Studio.on("bank")) ListRow(L.t("تطبيقات البنوك والمحافظ", "تطبيقات البنوك والمحافظ", "Bank and wallet apps"), L.t("هل إنستاباي والبنك والمحفظة هي النسخ الرسمية؟", "إنستاباي والبنك والمحفظة رسميين ولا لأ؟", "Are InstaPay, your bank and wallet the official apps?"), icon = R.drawable.ic_bank, onClick = { App.bankApps = null; App.go(Screen.BANKAPPS) }, last = !Studio.on("whatsapp") && !Studio.on("report"))
                if (Studio.on("whatsapp")) ListRow(L.t("واتساب والمكالمات", "واتساب والمكالمات", "WhatsApp and calls"), L.t("اكشف تحويل مكالماتك وأمّن حساب واتساب", "اكشف تحويل مكالماتك وأمّن حساب واتساب", "Find call forwarding and secure your WhatsApp"), icon = R.drawable.ic_phone, onClick = { App.go(Screen.WHATSAPP) }, last = !Studio.on("report"))
                ListRow(L.t("راجع حساباتك", "راجع حساباتك", "Review your accounts"), Accounts.done().values.maxOrNull()?.let { L.t("آخر مراجعة: ", "آخر مراجعة: ", "Last review: ") + dayLabel(it) } ?: L.t("هل دخل أحد على واتساب أو Google؟", "حد دخل على واتساب أو Google بتوعك؟", "Is anyone else in your WhatsApp or Google?"),
                    icon = R.drawable.ic_check_circle, onClick = { App.go(Screen.ACCOUNTS) })
                ListRow(L.t("تعرّضت لنصب", "اتنصب عليّ", "I was scammed"), L.t("خطوات الساعة الأولى ومذكرة للبنك والبلاغ", "خطوات أول ساعة ومذكرة للبنك والبلاغ", "First-hour steps and a note for the bank"),
                    icon = R.drawable.ic_lifebuoy, onClick = { App.go(Screen.SCAMMED) }, last = !Studio.on("report"))
                if (Studio.on("report")) ListRow(L.t("أبلغ عن احتيال", "بلّغ عن نصب", "Report a scam"), L.t("رابط أو رقم احتيال وصلك", "لينك أو رقم نصب جالك", "A scam link or number you received"), icon = R.drawable.ic_flag, onClick = { App.reportMsg = ""; App.go(Screen.SCAMREPORT) }, last = true)
            }
            }
            SectionTitle(L.t("خصوصيتك", "خصوصيتك", "Your privacy"))
            HCard(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 14.dp, vertical = 2.dp)) {
                if (Studio.on("help")) ListRow(L.t("أحدهم يراقبني", "حد بيراقبني", "Someone is watching me"), L.t("خطة آمنة خطوة بخطوة، وأرقام المساعدة في مصر", "خطة آمنة خطوة بخطوة، وأرقام المساعدة في مصر", "A safe plan step by step, and helplines in Egypt"), icon = R.drawable.ic_lifebuoy, onClick = { App.go(Screen.HELP) })
                if (Studio.on("trackers")) ListRow(L.t("أجهزة التتبع بالبلوتوث", "أجهزة التتبع بالبلوتوث", "Bluetooth trackers"), L.t("أجهزة مثل AirTag قد تكون قريبة منك", "أجهزة زي AirTag ممكن تكون جنبك", "AirTag, SmartTag and Tile near you"), icon = R.drawable.ic_radar, onClick = { App.go(Screen.TRACKERS) })
                ListRow(L.t("خريطة العيون", "خريطة العيون", "Map of eyes"), L.t("من يرى شاشتك وما تكتبه وصورك ورسائلك", "مين شايف شاشتك واللي بتكتبه وصورك ورسايلك", "Who can see your screen, typing, photos and messages"),
                    icon = R.drawable.art_eye, onClick = { App.go(Screen.EYES) }, last = true)
            }
            SectionTitle(L.t("موبايلك", "موبايلك", "Your phone"))
            HCard(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 14.dp, vertical = 2.dp)) {
                if (Studio.on("apk")) ListRow(L.t("افحص تطبيقًا قبل تثبيته", "افحص تطبيق قبل ما تسطّبه", "Check an app before installing"), L.t("ملف APK وصلك على واتساب أو تليجرام", "ملف APK جالك على واتساب أو تليجرام", "An APK file you got on WhatsApp or Telegram"),
                    icon = R.drawable.ic_shield_key, onClick = { App.apkFacts = null; App.apkResult = null; App.apkMsg = ""; App.go(Screen.APK) })
                ListRow(L.t("افحص موبايلي", "افحص موبايلي", "Scan my phone"), L.t("برامج التجسس والتطبيقات المزيفة والإعدادات الخطرة", "برامج التجسس والتطبيقات المزيفة والإعدادات الخطر", "Spyware, fake apps and risky settings"), icon = R.drawable.ic_shield_pulse, onClick = { App.startScan(deep = true) })
                ListRow(L.t("سجل الفحوصات", "الفحوصات اللي فاتت", "Scan history"), L.t("كل التقارير السابقة", "كل التقارير اللي فاتت", "All earlier reports"), icon = R.drawable.ic_horus_scroll, onClick = { App.go(Screen.REPORTS) })
                if (Studio.on("repair")) ListRow(L.t("قبل الصيانة وبعدها", "قبل التصليح وبعده", "Before and after repair"), if (App.repairSavedAt > 0) L.t("الحالة محفوظة · قارن الآن", "الحالة متحفظة · قارن دلوقتي", "State saved · compare now") else L.t("احفظ حالة الهاتف قبل تسليمه لمحل صيانة", "احفظ حالة الموبايل قبل ما تسلّمه لمحل تصليح", "Save the phone's state before handing it in"),
                    icon = R.drawable.ic_wrench, onClick = { App.go(Screen.REPAIR) }, last = !Studio.on("ask"))
                if (Studio.on("ask")) ListRow(L.t("اسأل حورس", "اسأل حورس", "Ask Horus"), L.t("أسئلة ونصائح أمنية، دون إنترنت", "أسئلة ونصايح أمنية، من غير نت", "Questions and security tips, offline"), icon = R.drawable.ic_chat, onClick = { Ask.open(Screen.TOOLS) }, last = true)
            }
            Text(L.t("قاعدة التهديدات واستهلاك البيانات وأدوات الخبراء في الإعدادات.", "قاعدة التهديدات واستهلاك البيانات وأدوات الخبراء في الإعدادات.", "Threat intel, data usage and expert tools are in Settings."), color = C.Dim, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
            Spacer(Modifier.height(16.dp))
        }
    }
}

// ------------------------------------------------------------------ REPORTS
@Composable
fun ReportsScreen() = Backdrop {
    val history = remember(App.lastScanAt) { History.list() }
    Column(Modifier.fillMaxSize()) {
        TopBar(L.t("سجل الفحوصات", "الفحوصات اللي فاتت", "Scan history"), { App.screen = App.back })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val r = App.result
            if (r != null) HCard(Modifier.fillMaxWidth(), accent = true, onClick = { App.screen = Screen.RESULT }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GoldShield(Modifier.size(width = 44.dp, height = 50.dp), keyhole = true)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(L.t("آخر تقرير", "آخر تقرير", "Latest report"), color = C.Muted, fontSize = 12.sp)
                        Text(verdictTitle(r.verdict), color = C.Text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text(scoreLine(r.score) + "  ·  " + dayLabel(r.atMillis), color = C.GoldLight, fontSize = 13.sp)
                    }
                    Ico(if (L.ar) R.drawable.ic_chev_left else R.drawable.ic_chev_right, C.Gold, 20.dp)
                }
            }
            SectionTitle(L.t("آخر الفحوصات", "آخر الفحوصات", "Recent scans"))
            if (history.isEmpty()) {
                Illustration(R.drawable.illus_history, 150.dp, Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp))
                Text(L.t("لا توجد فحوصات بعد.", "لسه مفيش فحوصات.", "No scans yet."), color = C.Muted, fontSize = 14.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
                Primary(L.t("فحص الجهاز", "فحص الجهاز", "Scan device"), { App.startScan(deep = true) })
            } else HCard(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 14.dp, vertical = 2.dp)) {
                history.forEachIndexed { i, e ->
                    val kind = when { e.auto -> L.t("تلقائي", "تلقائي", "Automatic"); e.deep -> L.t("عميق", "عميق", "Deep"); else -> L.t("سريع", "سريع", "Quick") }
                    ListRow(dayLabel(e.at), kind + "  ·  " + verdictSub(e.verdict), last = i == history.lastIndex) {
                        Text("${e.score}%", color = if (e.verdict == "compromised") C.Danger else scoreColor(e.score), fontFamily = Montserrat, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, style = Ltr)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

// ------------------------------------------------------------------ ABOUT
@Composable
fun AboutScreen() {
    val intel = App.intel
    val ctx = LocalContext.current
    Backdrop {
        TopBar(L.t("حول التطبيق", "حول التطبيق", "About"), { App.screen = Screen.SETTINGS })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                HorusEye(Modifier.width(130.dp))
                Spacer(Modifier.height(10.dp))
                Wordmark(18f)
                Text("v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", color = C.Muted, fontSize = 13.sp, style = Ltr)
            }
            HCard(Modifier.fillMaxWidth()) {
                Text(L.t("التطوير والملكية", "تطوير وملكية", "Developed and owned by"), color = C.Muted, fontSize = 13.sp)
                Text(Owner.name(), color = C.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(L.t("صُنع في مصر", "صُنع في مصر", "Made in Egypt"), color = C.GoldLight, fontSize = 14.sp)
                Text(Owner.copyright(), color = C.Text2, fontSize = 13.sp)
                Text(L.t("يُمنع نسخ التطبيق أو تعديله أو إعادة نشره دون إذن كتابي.", "ممنوع نسخ التطبيق أو تعديله أو إعادة نشره من غير إذن مكتوب.", "Copying, modifying or republishing the app without written permission is prohibited."), color = C.Dim, fontSize = 12.sp)
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Secondary(L.t("شروط الاستخدام", "شروط الاستخدام", "Terms of use"), { LegalPage.page = 0; App.screen = Screen.LEGAL }, Modifier.weight(1f))
                    Secondary(L.t("الخصوصية", "الخصوصية", "Privacy"), { LegalPage.page = 1; App.screen = Screen.LEGAL }, Modifier.weight(1f))
                }
                Secondary(L.t("التراخيص ومصادر البيانات", "التراخيص ومصادر البيانات", "Licences and data sources"), { LegalPage.page = 2; App.screen = Screen.LEGAL }, Modifier.fillMaxWidth())
                fun open(u: String) { try { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(u)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) { } }
                ActionText(L.t("الموقع الرسمي: horusict.com", "الموقع الرسمي: horusict.com", "Official website: horusict.com")) { open(Owner.website) }
            }
            HCard(Modifier.fillMaxWidth()) {
                Text(L.t("قاعدة التهديدات", "قاعدة التهديدات", "Threat intel"), color = C.Text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                val src = when (intel?.source) { "downloaded" -> L.t("محدّثة وموقّعة", "متحدّثة وموقّعة", "updated and signed"); "bundled" -> L.t("المرفقة مع التطبيق", "اللي جاية مع التطبيق", "bundled with the app"); else -> "—" }
                Text(L.t("التاريخ: ", "التاريخ: ", "Date: ") + (intel?.date ?: "—") + "  ·  " + src + (intel?.let { Intel.ageDays(it) }?.let { L.t("  ·  منذ $it يوم", "  ·  من $it يوم", "  ·  $it days old") } ?: ""), color = C.Text2, fontSize = 13.sp)
                if (intel != null) Text(L.t("${intel.stalkerware.size} برنامج تجسس، ${intel.c2Domains.size} نطاق تحكم، ${intel.malwareUrls.size} رابط خبيث، ${intel.kev.size} ثغرة أندرويد مستغلة", "${intel.stalkerware.size} برنامج تجسس، ${intel.c2Domains.size} دومين تحكم، ${intel.malwareUrls.size} لينك خبيث، ${intel.kev.size} ثغرة أندرويد مستغلة",
                    "${intel.stalkerware.size} stalkerware apps, ${intel.c2Domains.size} command domains, ${intel.malwareUrls.size} malware links, ${intel.kev.size} exploited Android flaws"), color = C.Muted, fontSize = 12.sp)
                Secondary(if (App.intelBusy) L.t("جارٍ التحديث...", "بيحدّث...", "Updating...") else L.t("حدّث الآن", "حدّث دلوقتي", "Update now"), { App.updateIntel() }, Modifier.fillMaxWidth(), enabled = !App.intelBusy)
                if (App.intelMsg.isNotEmpty()) Text(App.intelMsg, color = C.GoldLight, fontSize = 13.sp)
                Text(L.t("لا يُقبل الملف إلا إذا طابق توقيعه الرقمي مفتاح Horus Shield، فلا يستطيع أحد إرسال قاعدة مزيفة.", "الملف بيتقبل بس لو توقيعه الرقمي مطابق لمفتاح Horus Shield، فمحدش يقدر يبعت قاعدة مزيفة.", "A pack is accepted only if its digital signature matches the Horus Shield key, so nobody can push a fake one."), color = C.Dim, fontSize = 12.sp)
            }
            HCard(Modifier.fillMaxWidth()) {
                Text(L.t("تحديث التطبيق", "تحديث التطبيق", "App updates"), color = C.Text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(L.t("نسختك الحالية: ", "النسخة اللي عندك: ", "Installed version: ") + BuildConfig.VERSION_NAME, color = C.Text2, fontSize = 13.sp)
                if (!BuildConfig.SELF_UPDATE) Text(L.t("تصلك التحديثات من Google Play.", "التحديثات بتوصلك من Google Play.", "Updates come through Google Play."), color = C.Text2, fontSize = 13.sp)
                else Secondary(if (App.updateBusy && App.updateProgress < 0) L.t("جارٍ البحث...", "بيدوّر...", "Checking...") else L.t("ابحث عن تحديث", "دوّر على تحديث", "Check for updates"), { App.checkUpdate() }, Modifier.fillMaxWidth(), enabled = !App.updateBusy)
                if (App.updateMsg.isNotEmpty() && App.update == null) Text(App.updateMsg, color = C.GoldLight, fontSize = 13.sp)
            }
            UpdateBanner()
            Spacer(Modifier.height(16.dp))
        }
    }
}

/**
 * The release notes are written English first, then Arabic. Show only the part in the person's language,
 * and only the first lines until they ask for more, so the card never pushes the scan button off the screen.
 */
internal fun notesFor(notes: String, arabic: Boolean): List<String> {
    val lines = notes.lines().map { it.trim() }.filter { it.isNotEmpty() }
    val firstAr = lines.indexOfFirst { l -> l.any { it in '\u0600'..'\u06FF' } }
    val part = when {
        firstAr < 0 -> lines
        arabic -> lines.drop(firstAr)
        firstAr == 0 -> lines
        else -> lines.take(firstAr)
    }
    // the heading line ("What's new in Horus Shield:") repeats the card's title
    return part.filterIndexed { i, l -> !(i == 0 && l.endsWith(":")) }
}

@Composable
fun UpdateBanner() {
    val u = App.update ?: return
    val ctx = LocalContext.current
    var all by remember(u.name) { mutableStateOf(false) }
    HCard(Modifier.fillMaxWidth(), accent = true) {
        Text(L.t("توجد نسخة جديدة: ", "فيه نسخة جديدة: ", "New version available: ") + u.name, color = C.GoldLight, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        val notes = notesFor(u.notes, L.ar)
        if (notes.isNotEmpty()) {
            Text((if (all) notes else notes.take(3)).joinToString("\n"), color = C.Text2, fontSize = 13.sp)
            if (notes.size > 3) ActionText(if (all) L.t("أقل", "أقل", "Less") else L.t("كل الجديد (${notes.size})", "كل الجديد (${notes.size})", "Everything new (${notes.size})")) { all = !all }
        }
        if (App.needInstallPermission) {
            Text(L.t("يحتاج أندرويد إلى أن تسمح لـ Horus Shield بتثبيت تحديثاته. فعّل «Allow from this source» ثم عُد واضغط تحديث مرة أخرى.", "أندرويد محتاج تسمح لـ Horus Shield يسطّب التحديثات بتاعته. فعّل «Allow from this source» وارجع دوس تحديث تاني.",
                "Android needs you to let Horus Shield install its own updates. Turn on «Allow from this source», come back and tap Update again."), color = C.Text, fontSize = 13.sp)
            Secondary(L.t("افتح الإذن", "افتح الإذن", "Open the permission"), { Updater.openInstallPermission(ctx) }, Modifier.fillMaxWidth())
        }
        val p = App.updateProgress
        Primary(if (p >= 0) L.t("جارٍ التنزيل $p%", "بينزّل $p%", "Downloading $p%") else L.t("نزّل وحدّث", "نزّل وحدّث", "Download and update"), { App.installUpdate() }, enabled = !App.updateBusy)
        Text(L.t("نتحقق من مطابقة الملف للنسخة الرسمية قبل التثبيت، ولن تُحذف إعداداتك ونتائجك.", "بنتأكد إن الملف مطابق للنسخة الرسمية قبل التسطيب، وإعداداتك ونتايجك مش هتتمسح.",
            "The file is checked against the official build before installing; your settings and results are kept."), color = C.Dim, fontSize = 12.sp)
        if (App.updateMsg.isNotEmpty()) Text(App.updateMsg, color = C.Danger, fontSize = 13.sp)
    }
}
