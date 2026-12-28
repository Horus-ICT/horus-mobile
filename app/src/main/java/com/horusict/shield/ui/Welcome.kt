/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.horusict.shield.App
import com.horusict.shield.L
import com.horusict.shield.Need
import com.horusict.shield.NetWatch
import com.horusict.shield.Perms
import com.horusict.shield.R

/**
 * Shown once, on the first start, in two steps: pick a language and read in three lines what the app does and does not do;
 * then the permissions, all in one place, each with its reason. The person ticks what he agrees to and Android confirms
 * each one. Saying no to any of them, or to all, still opens the app, and the feature explains itself again when opened.
 */
@Composable
fun WelcomeScreen() {
    var step by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { if (com.horusict.shield.BuildConfig.DEBUG) android.util.Log.i("HorusTest", "welcome shown lang=" + L.lang) }
    BackHandler(enabled = step == 1) { step = 0 }
    if (step == 0) WelcomeIntro { step = 1 } else WelcomePermissions()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WelcomeIntro(next: () -> Unit) {
    // the button stays pinned at the bottom, so it is reachable on small screens and with large text
    Column(Modifier.fillMaxSize()) {
    Column(
        Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            HorusEye(Modifier.width(44.dp)); Spacer(Modifier.width(10.dp))
            Text("Horus Shield", color = C.Text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, style = Ltr)
        }
        Text(L.t("اختر لغتك", "اختار لغتك", "Choose your language"), color = C.Text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            welcomeLangs.forEach { (code, name) -> Choice(name, L.lang == code) { App.setLang(code) } }
        }
        Spacer(Modifier.height(4.dp))
        Text(L.t("ماذا يفعل Horus Shield؟", "Horus Shield بيعمل إيه؟", "What Horus Shield does"), color = C.Text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Point(R.drawable.ic_shield_pulse,
            L.t("يفحص هاتفك بحثًا عن تطبيقات تجسس وتطبيقات بنوك مزيفة، ويفحص الروابط والرسائل المشبوهة.",
                "بيفحص موبايلك يدوّر على تطبيقات تجسس وتطبيقات بنوك مضروبة، وبيفحص اللينكات والرسايل المشكوك فيها.",
                "Checks your phone for spying apps and fake bank apps, and checks suspicious links and messages."))
        Point(R.drawable.ic_padlock,
            L.t("الفحص يجري على هاتفك. لا يخرج شيء عنك منه إلا بموافقتك، وترى بالضبط ما أُرسل.",
                "الفحص بيحصل على موبايلك. مفيش حاجة عنك بتطلع منه غير بموافقتك، وبتشوف بالظبط إيه اللي اتبعت.",
                "The scan runs on your phone. Nothing about you leaves it without your consent, and you see exactly what was sent."))
        Point(R.drawable.ic_check_circle,
            L.t("لا يغيّر شيئًا وحده: يشرح ما وجده، وأنت تقرر. وإن لم يجد شيئًا يقول «لم نجد علامات»، فالفحص لا يضمن غياب كل خطر.",
                "مش بيغيّر حاجة لوحده: بيشرحلك لقى إيه، وانت اللي بتقرر. ولو ملقاش حاجة بيقول «ملقيناش علامات»، لأن مفيش فحص يضمن إن مفيش أي خطر.",
                "It changes nothing on its own: it explains what it found and you decide. If it finds nothing it says \"no signs found\": no scan can promise there is no risk at all."))
    }
    Primary(L.t("التالي", "التالي", "Next"), next, Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp))
    }
}

/** Every permission Horus Shield uses, ticked by the person, then confirmed by Android one after the other. */
@Composable
private fun WelcomePermissions() {
    val ctx = LocalContext.current
    val offered = remember { Perms.offered(ctx) }
    var ticked by remember { mutableStateOf(emptySet<Need>()) }
    var granted by remember { mutableStateOf(offered.filter { Perms.granted(ctx, it) }.toSet()) }
    var asked by remember { mutableStateOf(false) }
    val queue = remember { ArrayDeque<Need>() }
    // the launchers and the step after them call each other, so the step is kept where both can reach it
    val advance = remember { mutableStateOf({}) }
    val dialog = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { advance.value() }
    val page = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (queue.firstOrNull() == Need.VPN && r.resultCode == android.app.Activity.RESULT_OK) NetWatch.start(ctx)
        advance.value()
    }
    fun ask() {
        while (true) {
            val n = queue.firstOrNull() ?: break
            val p = Perms.runtime(n)
            if (p != null) { dialog.launch(p); return }
            val screens = Perms.intents(ctx, n)
            // a VPN that Android already allows needs no screen
            if (n == Need.VPN && screens.isEmpty()) NetWatch.start(ctx)
            for (i in screens) { try { page.launch(i); return } catch (e: Exception) { } }
            queue.removeFirst()
        }
        granted = offered.filter { Perms.granted(ctx, it) }.toSet()
        App.notifyAllowed = com.horusict.shield.AutoScan.notificationsAllowed(ctx)
        asked = true
        if (com.horusict.shield.BuildConfig.DEBUG) android.util.Log.i("HorusTest", "permissions ticked=" + ticked.sorted().joinToString(",") + " granted=" + granted.sorted().joinToString(","))
        if ((ticked - granted).isEmpty()) App.finishWelcome()
    }
    advance.value = { queue.removeFirstOrNull(); granted = offered.filter { Perms.granted(ctx, it) }.toSet(); ask() }
    val open = offered.filter { it !in granted }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(L.t("الأذونات التي يحتاجها حورس", "الصلاحيات اللي حورس محتاجها", "What Horus needs from you"), color = C.Text, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text(if (asked) L.t("بعض ما اخترته لم يُفعَّل. يمكنك المحاولة مرة أخرى أو المتابعة، وستعمل بقية الخدمات.", "فيه حاجات علّمت عليها ومتفعّلتش. جرّب تاني أو كمّل، وباقي الخدمات هتشتغل.", "Some of what you ticked is not on yet. Try again or continue; everything else works.")
                else L.t("اختر ما توافق عليه ثم اضغط «موافق». سيطلب منك أندرويد تأكيد كل إذن على حدة.", "علّم على اللي موافق عليه ودوس «موافق». أندرويد هيأكد معاك كل واحدة لوحدها.", "Tick what you agree to, then tap Agree. Android will confirm each one with you."),
                color = if (asked) C.Warn else C.Text2, fontSize = 15.sp)
            if (open.size > 1) Tickable(L.t("اختيار الكل", "علّم على الكل", "Select all"), null, open.all { it in ticked }, false) { on -> ticked = if (on) open.toSet() else emptySet() }
            HCard(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)) {
                offered.forEachIndexed { i, n ->
                    if (i > 0) Hairline(C.Line.copy(alpha = 0.6f))
                    Tickable(needTitle(n), needWhy(n), n in granted || n in ticked, n in granted) { on -> ticked = if (on) ticked + n else ticked - n }
                }
            }
            Text(L.t("هذه الأذونات للفحص على هاتفك فقط، ولا ترسل عنك شيئًا. ويمكنك إيقاف أي منها من إعدادات الهاتف.", "الصلاحيات دي للفحص على موبايلك بس، ومش بتبعت عنك حاجة. وتقدر تقفل أي واحدة من إعدادات الموبايل.", "These are only for checks on your phone and send nothing about you. You can turn any of them off in the phone's settings."), color = C.Muted, fontSize = 13.sp)
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Primary(if (asked) L.t("إعادة المحاولة", "جرّب تاني", "Try again") else L.t("موافق", "موافق", "Agree"), {
                queue.clear(); queue.addAll(Perms.plan(offered, ticked, granted)); ask()
            }, enabled = (ticked - granted).isNotEmpty())
            ActionText(if (asked) L.t("المتابعة", "كمّل", "Continue") else L.t("ليس الآن", "مش دلوقتي", "Not now")) { App.finishWelcome() }
        }
    }
}

@Composable
internal fun Tickable(title: String, why: String?, on: Boolean, done: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(value = on, enabled = !done, role = Role.Checkbox, onValueChange = change).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = on, onCheckedChange = null, enabled = !done, colors = CheckboxDefaults.colors(checkedColor = C.Action, checkmarkColor = C.OnGold, uncheckedColor = C.Muted, disabledCheckedColor = C.Safe))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = C.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            if (done) Text(L.t("مفعّل", "متفعّل", "On"), color = C.Safe, fontSize = 13.sp) else if (why != null) Text(why, color = C.Muted, fontSize = 13.sp)
        }
    }
}

private fun needTitle(n: Need) = when (n) {
    Need.NOTIFY -> L.t("الإشعارات", "الإشعارات", "Notifications")
    Need.RADAR -> L.t("الأجهزة القريبة والموقع", "الأجهزة القريبة والموقع", "Nearby devices and location")
    Need.VPN -> L.t("مراقبة الاتصالات (VPN)", "مراقبة الاتصالات (VPN)", "Network watch (VPN)")
    Need.LINKS -> L.t("فحص الروابط قبل فتحها", "فحص اللينكات قبل ما تفتح", "Check links before they open")
    Need.USAGE -> L.t("الوصول إلى بيانات الاستخدام", "الوصول لبيانات الاستخدام", "Usage access")
    Need.UPDATES -> L.t("تثبيت تحديثات حورس", "تسطيب تحديثات حورس", "Install Horus updates")
}

private fun needWhy(n: Need) = when (n) {
    Need.NOTIFY -> L.t("لنخبرك فور حدوث شيء دون أن تفتح التطبيق.", "علشان نقولك أول ما تحصل حاجة من غير ما تفتح التطبيق.", "So we can tell you the moment something happens.")
    Need.RADAR -> L.t("للبحث عن أجهزة تتبع مخفية مثل AirTag. لا يُرسل موقعك إلى أحد.", "علشان ندوّر على أجهزة تتبع مستخبية زي AirTag. مكانك مش بيتبعت لحد.", "To look for hidden trackers such as AirTag. Your location is sent to no one.")
    Need.VPN -> L.t("ينبهك إن اتصل تطبيق بخادم تجسس معروف. يعمل داخل هاتفك، ويوقف أي VPN آخر تستخدمه.", "بينبهك لو تطبيق كلّم سيرفر تجسس معروف. شغّال جوه موبايلك، وبيقفل أي VPN تاني بتستخدمه.", "Alerts you if an app contacts a known spyware server. It stays on your phone, and turns off any other VPN you use.")
    Need.LINKS -> L.t("يصبح حورس هو المتصفح الافتراضي: يفحص الرابط ثم يفتحه في متصفحك.", "حورس بيبقى المتصفح الافتراضي: بيفحص اللينك وبعدها يفتحه في متصفحك.", "Horus becomes the default browser: it checks the link, then opens it in your browser.")
    Need.USAGE -> L.t("لنعرف أي تطبيق يعمل خفية، ونحذرك إن فُتح تطبيق البنك أثناء مكالمة. ستفتح صفحة الإعدادات: فعّل Horus Shield ثم ارجع.", "علشان نعرف مين شغّال من وراك، ونحذرك لو تطبيق البنك اتفتح في مكالمة. هتفتحلك صفحة الإعدادات: شغّل Horus Shield وارجع.", "To see which apps run behind your back, and warn you if your bank app opens during a call. A settings page opens: turn on Horus Shield, then go back.")
    Need.UPDATES -> L.t("لتصلك النسخ الجديدة. ستفتح صفحة الإعدادات: فعّل السماح ثم ارجع. ويسألك أندرويد قبل كل تحديث.", "علشان توصلك النسخ الجديدة. هتفتحلك صفحة الإعدادات: شغّل السماح وارجع. وأندرويد بيسألك قبل كل تحديث.", "So new versions reach you. A settings page opens: allow it, then go back. Android still asks before every update.")
}

internal val welcomeLangs = listOf("eg" to "العربية (المصرية)", "ar" to "العربية (الفصحى)", "en" to "English")

@Composable
private fun Point(icon: Int, text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Ico(icon, C.Gold, 22.dp); Spacer(Modifier.width(12.dp))
        Text(text, color = C.Text2, fontSize = 14.sp, modifier = Modifier.weight(1f))
    }
}
