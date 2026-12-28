/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.horusict.shield.App
import com.horusict.shield.AutoScan
import com.horusict.shield.BuildConfig
import com.horusict.shield.DeepScan
import com.horusict.shield.Canary
import com.horusict.shield.Guard
import com.horusict.shield.GuardRules
import com.horusict.shield.L
import com.horusict.shield.NetWatch
import com.horusict.shield.Prefs
import com.horusict.shield.R
import com.horusict.shield.Screen
import com.horusict.shield.Studio
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val stampS = SimpleDateFormat("yyyy-MM-dd  HH:mm", Locale.US)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen() = TabScreen(Tab.SETTINGS) {
    val ctx = LocalContext.current
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> App.notifyAllowed = ok }
    var detailed by remember { mutableStateOf(Guard.detailed) }
    var langOpen by rememberSaveable { mutableStateOf(false) }
    val langs = listOf("en" to "English", "ar" to "العربية (الفصحى)", "eg" to "العربية (المصرية)")
    // root tools: only in the direct build, and only when Horus Studio has them switched on
    val rootTools = com.horusict.shield.BuildConfig.ROOT_TOOLS && Studio.on("root")
    var rootOpen by rememberSaveable { mutableStateOf(App.rootOn || App.rootDetected) }
    // test mode for Horus review (seven taps on the version line); state here so the section shows at once
    var tester by remember { mutableStateOf(com.horusict.shield.Mdr.tester) }
    fun openNotifSettings() {
        try { ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, ctx.packageName).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) { }
    }
    Column(Modifier.fillMaxSize()) {
        TopBar(L.t("الإعدادات", "الإعدادات", "Settings"), null)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {

            HCard(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 14.dp, vertical = 2.dp)) {
                ListRow(
                    L.t("الحماية الحية", "الحماية الحية", "Live protection"),
                    if (Guard.on) L.t("حارس حورس يعمل · افتح تبويب الحماية", "حارس حورس شغال · افتح تاب الحماية", "Horus Guard is on · open Protect tab")
                    else L.t("حارس حورس ووقفة حورس ومراقب الشبكة", "حارس حورس ووقفة حورس ومراقب الشبكة", "Horus Guard, Horus Pause and Network Watch"),
                    subColor = if (Guard.on) C.Safe else C.Muted,
                    icon = R.drawable.ic_shield_pulse,
                    onClick = { App.screen = Screen.PROTECT },
                    last = true,
                )
            }

            SectionTitle(L.t("الفحص والتنبيهات", "الفحص والتنبيهات", "Scans and alerts"))
            HCard(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 14.dp, vertical = 2.dp)) {
                ListRow(L.t("الفحص التلقائي", "الفحص التلقائي", "Automatic scan"), if (App.autoHours > 0) autoLabel(App.autoHours) else L.t("معطّل", "مقفول", "Off"), icon = R.drawable.ic_clock) {
                    GoldSwitch(App.autoHours > 0) { on ->
                        App.setAuto(if (on) 6 else 0)
                        if (on && android.os.Build.VERSION.SDK_INT >= 33 && !AutoScan.notificationsAllowed(ctx)) askNotify.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
                if (App.autoHours > 0) {
                    FlowRow(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        AutoScan.choices.filter { it > 0 }.forEach { h -> Choice(autoLabel(h), App.autoHours == h) { App.setAuto(h) } }
                    }
                    val last = Prefs.long("lastAutoScan")
                    Text(if (last > 0) L.t("آخر فحص تلقائي: ", "آخر فحص تلقائي: ", "Last automatic scan: ") + stampS.format(Date(last)) else L.t("أول فحص تلقائي بعد ${hoursAr(App.autoHours)}.", "أول فحص تلقائي بعد ${hoursAr(App.autoHours)}.", "First automatic scan in ${App.autoHours} hours."),
                        color = C.Muted, fontSize = 12.sp, modifier = Modifier.padding(bottom = 8.dp))
                    Hairline(C.Line.copy(alpha = 0.6f))
                }
                ListRow(L.t("تنبيهات الأمان", "تنبيهات الأمان", "Security alerts"), if (App.notifyAllowed) L.t("سنرسل إليك تنبيهًا إن ظهر شيء", "هنبعتلك تنبيه لو ظهرت حاجة", "You will be alerted if something shows up") else L.t("معطّلة: لن تعرف إن وجد الفحص شيئًا", "مقفولة: مش هتعرف لو الفحص لقى حاجة", "Off: you will not hear about findings"),
                    subColor = if (App.notifyAllowed) C.Muted else C.Warn, icon = R.drawable.ic_bell) {
                    GoldSwitch(App.notifyAllowed) { on ->
                        if (on && android.os.Build.VERSION.SDK_INT >= 33) askNotify.launch(android.Manifest.permission.POST_NOTIFICATIONS) else openNotifSettings()
                    }
                }
                ListRow(L.t("تفاصيل في التنبيه", "تفاصيل في التنبيه", "Details in alerts"),
                    if (detailed) L.t("يذكر ما حدث", "بيقول اللي حصل", "Says what happened") else L.t("نص عام فقط", "نص عام بس", "Neutral text only"), icon = R.drawable.ic_padlock) {
                    GoldSwitch(detailed) { v -> Guard.detailed = v; detailed = v }
                }
                Explain(L.t("إن كنت تخشى أن يقرأ أحد إشعاراتك، فأوقف التفاصيل: سيقول كل تنبيه فقط إن هناك ما يحتاج انتباهك. وإن وجد الفحص علامات مراقبة، يبقى التنبيه عامًا دائمًا حتى لا ينتبه من يراقبك. أما تحذير وقفة حورس فيظهر كاملًا دائمًا.",
                    "لو خايف حد يقرا إشعاراتك، اقفل التفاصيل: كل تنبيه هيقول بس إن فيه حاجة محتاجة انتباهك. ولو الفحص لقى علامات مراقبة، التنبيه بيفضل عام دايمًا علشان اللي بيراقبك ما ياخدش باله. أما تحذير وقفة حورس فبيظهر كامل دايمًا.",
                    "If you fear someone reads your notifications, turn details off: every alert will only say something needs your attention. When a scan finds signs of someone watching you, the alert always stays neutral, so it does not warn them. Horus Pause warnings are always shown in full."))
                ListRow(L.t("مراقبة استهلاك البيانات", "مراقبة استهلاك البيانات", "Data-usage monitoring"), if (App.usageAccess) L.t("مسموح", "مسموح", "Allowed") else L.t("يلزم إذن Usage access", "محتاج إذن Usage access", "Needs Usage access"),
                    subColor = if (App.usageAccess) C.Safe else C.Warn, icon = R.drawable.ic_bars, onClick = { DeepScan.openUsageAccess(ctx) })
                ListRow(L.t("قاعدة التهديدات", "قاعدة التهديدات", "Threat intel"), if (App.intelBusy) L.t("جارٍ التحديث...", "بيحدّث...", "Updating...") else App.intelMsg.ifEmpty { L.t("آخر تحديث ", "آخر تحديث ", "Updated ") + (App.intel?.date ?: "—") + L.t("، اضغط للتحديث", "، دوس للتحديث", ", tap to update") },
                    icon = R.drawable.ic_shield_key, onClick = { App.updateIntel() }, last = true)
            }

            // expert tools are not for most people: their own section, only where they exist
            if (rootTools) {
                SectionTitle(L.t("متقدم", "متقدم", "Advanced"))
                HCard(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 14.dp, vertical = 2.dp)) {
                ListRow(L.t("أدوات الخبراء (Root)", "أدوات الخبراء (Root)", "Expert tools (root)"), if (App.rootOn) L.t("مفعّل", "شغال", "On") else if (App.rootDetected) L.t("متاح", "متاح", "Available") else L.t("معطّل · الهاتف ليس عليه Root", "مقفول · الموبايل مش عليه Root", "Off · the phone is not rooted"),
                    icon = R.drawable.ic_terminal, onClick = { rootOpen = !rootOpen }, last = !rootOpen)
                if (rootOpen) Column(Modifier.padding(bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { RootSection() }
                }
            }

            SectionTitle(L.t("اللغة والمظهر", "اللغة والشكل", "Language and look"))
            var themeOpen by remember { mutableStateOf(false) }
            HCard(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 14.dp, vertical = 2.dp)) {
                ListRow(L.t("اللغة", "اللغة", "Language"), langs.first { it.first == L.lang }.second, icon = R.drawable.ic_lang, onClick = { langOpen = !langOpen })
                if (langOpen) FlowRow(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    langs.forEach { (code, name) -> Choice(name, L.lang == code) { App.setLang(code) } }
                }
                val themes = listOf(
                    "system" to L.t("مثل الهاتف", "زي الموبايل", "Match phone"),
                    "dark" to L.t("داكن", "داكن", "Dark"),
                    "light" to L.t("فاتح", "فاتح", "Light"),
                )
                ListRow(L.t("المظهر", "المظهر", "Appearance"), themes.first { it.first == App.theme }.second,
                    icon = R.drawable.ic_moon, onClick = { themeOpen = !themeOpen }, last = !themeOpen)
                if (themeOpen) FlowRow(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    themes.forEach { (code, name) -> Choice(name, App.theme == code) { App.chooseTheme(code) } }
                }
            }

            // Horus review: hidden until Horus Studio switches it on by name
            if (com.horusict.shield.Mdr.offered || tester) {
                SectionTitle(L.t("مراجعة حورس", "مراجعة حورس", "Horus review"))
                HCard(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 14.dp, vertical = 2.dp)) {
                    ListRow(L.t("خبير من حورس يراجع تنبيهاتك", "خبير من حورس يراجع تنبيهاتك", "A Horus expert reviews your alerts"),
                        if (com.horusict.shield.Mdr.joined) L.t("تعمل · ما أُرسل ومن فتحه", "شغالة · اللي اتبعت ومين فتحه", "On · what was sent and who opened it") else L.t("مطفأة · مجانية، وأنت تختار ما يُرسل", "مقفولة · مجانية، وإنت بتختار اللي يتبعت", "Off · free, and you choose what is sent"),
                        subColor = if (com.horusict.shield.Mdr.joined) C.Safe else C.Muted, icon = R.drawable.ic_shield_check, onClick = { App.go(Screen.REVIEW) }, last = true)
                }
            }

            SectionTitle(L.t("خصوصيتك", "خصوصيتك", "Your privacy"))
            HCard(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)) {
                Why(
                    if (com.horusict.shield.Mdr.joined) L.t("يتم الفحص على الهاتف. لا يُرسل إلى حورس إلا ما اخترته في مراجعة حورس.", "الفحص بيتم على الموبايل. مفيش حاجة بتتبعت لحورس غير اللي اخترته في مراجعة حورس.", "Scans run on the phone. Only what you chose in Horus review is sent to Horus.")
                    else L.t("يتم الفحص على الهاتف، ولا تُرسل بياناتك إلى أي خادم.", "الفحص بيتم على الموبايل، ومش بيبعت بياناتك لأي سيرفر.", "Scans run on the phone and send none of your data to any server."),
                    L.t("لا يحذف Horus Shield أي شيء ولا يغيّره من تلقاء نفسه، ولا يقرأ رسائلك ولا صورك. ما يخرج من الهاتف: تنزيل قاعدة التهديدات والتحديثات، وعند فحص رابط نطلب عنوان الصفحة فقط ونستعلم من rdap.org عن عمر النطاق.", "Horus Shield مش بيمسح ولا بيغيّر حاجة لوحده، ومش بيقرا رسايلك ولا صورك. اللي بيخرج من الموبايل: تنزيل قاعدة التهديدات والتحديثات، ولما تفحص لينك بنطلب عنوان الصفحة بس ونسأل rdap.org عن عمر الدومين.",
                        "Horus Shield never removes or changes anything on its own and never reads your messages or photos. What leaves the phone: the threat intel and app updates, and when you check a link, requests that read the page text without running it and a domain-age lookup at rdap.org."),
                )
            }

            SectionTitle(L.t("عن التطبيق", "عن الأبلكيشن", "About the app"))
            HCard(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 14.dp, vertical = 2.dp)) {
                ListRow(L.t("حول التطبيق والتحديثات", "حول التطبيق والتحديثات", "About and updates"), icon = R.drawable.ic_shield_check, onClick = { App.screen = Screen.ABOUT })
                ListRow(L.t("الدعم والتواصل", "الدعم والتواصل", "Support and contact"), Owner.contact, icon = R.drawable.ic_chat, onClick = {
                    val mail = android.content.Intent(android.content.Intent.ACTION_SENDTO, android.net.Uri.parse("mailto:" + Owner.contact))
                        .putExtra(android.content.Intent.EXTRA_SUBJECT, "Horus Shield " + com.horusict.shield.BuildConfig.VERSION_NAME).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    try { ctx.startActivity(mail) } catch (e: Exception) {
                        try { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(Owner.website)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e2: Exception) { }
                    }
                }, last = true)
            }

            // tapping the version line seven times shows Horus review on this phone, for testing before it opens
            var taps by remember { mutableStateOf(0) }
            Text("Horus Shield " + BuildConfig.VERSION_NAME + ", Horus ICT", color = C.Dim, fontSize = 12.sp, style = Ltr,
                modifier = Modifier.fillMaxWidth().clickable {
                    taps++
                    if (taps >= 7) { taps = 0; tester = !tester; com.horusict.shield.Mdr.tester = tester }
                }.padding(vertical = 16.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            if (tester) Text(L.t("وضع التجربة: مراجعة حورس ظاهرة على هذا الهاتف.", "وضع التجربة: مراجعة حورس ظاهرة على الموبايل ده.", "Test mode: Horus review is shown on this phone."),
                color = C.Muted, fontSize = 12.sp, modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}

@Composable
private fun RootSection() {
    val ctx = LocalContext.current
    if (App.rootMsg.isNotEmpty() && App.screen == Screen.SETTINGS) Text(App.rootMsg, color = C.GoldLight, fontSize = 13.sp)
    if (!App.rootDetected && !App.rootOn) {
        Why(
            L.t("وضع Root معطّل لأن الهاتف ليس عليه Root، وهذا أفضل لأمانك.", "وضع Root مقفول لأن الموبايل مش عليه Root، وده الأفضل لأمانك.", "Root mode is off because the phone is not rooted. That is safer for you."),
            L.t("على الهواتف التي عليها Root (Magisk أو KernelSU)، يكشف هذا الوضع التطبيقات المتصلة الآن بخوادم تحكم، والبرامج المخفية، وتحويل حركة البيانات، ويستطيع إيقاف تطبيق خطر أو تعطيله بعد موافقتك. لا تفعّل Root لتجربته، فهو يُضعف حماية الهاتف.", "على الموبايلات اللي عليها Root (Magisk أو KernelSU)، الوضع ده بيكشف التطبيقات المتصلة دلوقتي بسيرفرات تحكم، والبرامج المخفية، وتحويل الترافيك، وبيقدر يوقّف أو يعطّل تطبيق خطر بعد موافقتك. متعملش Root علشان تجرّبه: ده بيضعّف حماية الموبايل.",
                "On rooted phones (Magisk or KernelSU), this mode spots apps connected right now to command servers, hidden programs and traffic redirection, and can stop or disable a dangerous app after you confirm. Do not root your phone to try it: rooting weakens its protection."),
            C.Muted,
        )
        return
    }
    if (!App.rootOn) {
        Why(
            L.t("الهاتف عليه Root، وهذا الوضع يتيح للفحص العميق رؤية أعمق.", "الموبايل عليه Root. الوضع ده بيخلّي الفحص العميق يشوف أعمق.", "The phone is rooted. This mode lets the deep scan look deeper."),
            L.t("إن سمحت لـ Horus Shield بالصلاحية، فسيفحص الفحص العميق الاتصالات القائمة لكل تطبيق ويقارنها بخوادم التحكم المعروفة، إضافة إلى البرامج العاملة ووحدات Magisk ونصوص الإقلاع وملف hosts وتحويل حركة البيانات. يستخدمها Horus Shield للقراءة فقط، ولا يغيّر شيئًا إلا بموافقتك على كل خطوة.", "لو سمحت لـ Horus Shield بالصلاحية، الفحص العميق هيشوف الاتصالات الشغالة لكل تطبيق ويقارنها بسيرفرات التحكم المعروفة، والبرامج الشغالة، وموديولات Magisk، وسكربتات الإقلاع، وملف hosts، وتحويل الترافيك. Horus Shield بيستخدمه للقراءة، ومش بيغيّر حاجة غير بموافقتك على كل خطوة.",
                "With root, the deep scan checks every app's live connections against known command servers, running programs, Magisk modules, boot scripts, the hosts file and traffic redirection. Horus Shield uses it to read, and changes nothing without your consent for each step."),
        )
        Secondary(if (App.rootBusy) L.t("بانتظار موافقة Magisk...", "مستني موافقة Magisk...", "Waiting for Magisk...") else L.t("فعّل وضع Root", "فعّل وضع Root", "Turn on root mode"), { App.enableRoot() }, Modifier.fillMaxWidth(), enabled = !App.rootBusy)
    } else {
        Text(L.t("مفعّل: يستخدمه الفحص العميق والفحص التلقائي.", "شغال: الفحص العميق والفحص التلقائي بيستخدموه.", "On: deep and automatic scans use it."), color = C.Safe, fontSize = 14.sp)
        var askEvidence by remember { mutableStateOf(false) }
        ActionText(if (App.rootBusy) L.t("جارٍ الجمع...", "بيجمع...", "Collecting...") else L.t("صدّر سجلات النظام كدليل", "صدّر سجلات النظام كدليل", "Export system logs as evidence")) { if (!App.rootBusy) askEvidence = true }
        if (askEvidence) androidx.compose.material3.AlertDialog(
            onDismissRequest = { askEvidence = false },
            containerColor = C.Surface,
            title = { Text(L.t("قبل التصدير", "قبل ما تصدّر", "Before you export"), color = C.Text, fontWeight = FontWeight.Bold) },
            text = { Text(L.t("يحتوي الملف على سجلات النظام كاملة، وقد تتضمن بيانات من تطبيقات أخرى مثل أسماء حسابات أو رسائل خطأ. شاركه فقط مع شخص أو جهة تثق بها، ويُحذف من الهاتف تلقائيًا بعد يوم.",
                "الملف فيه سجلات النظام كلها، وممكن يكون فيها بيانات من تطبيقات تانية زي أسماء حسابات أو رسايل أخطاء. شاركه بس مع حد أو جهة بتثق فيها، وبيتمسح من الموبايل لوحده بعد يوم.",
                "The file holds the full system logs, which can include data from other apps such as account names or error messages. Share it only with a person or organisation you trust. It is deleted from the phone after a day."), color = C.Text2) },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { askEvidence = false; App.exportEvidence(ctx) }) { Text(L.t("صدّر", "صدّر", "Export"), color = C.GoldLight) } },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { askEvidence = false }) { Text(L.t("إلغاء", "إلغاء", "Cancel"), color = C.Muted) } },
        )
        if (App.rootUndo.isNotEmpty()) {
            Text(L.t("ما عطّله Horus Shield أو قطع عنه الإنترنت:", "اللي Horus Shield عطّله أو قطع عنه النت:", "Apps Horus Shield disabled or cut off:"), color = C.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            App.rootUndo.forEach { u ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text((if (u.kind == "block") L.t("الإنترنت مقطوع: ", "نت مقطوع: ", "No internet: ") else L.t("معطّل: ", "متعطّل: ", "Disabled: ")) + u.pkg, color = C.Text2, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    SmallLink(L.t("استعادة", "رجّع", "Restore")) { App.rootUndoAction(u) }
                }
            }
        }
        ActionText(L.t("أوقف وضع Root", "اقفل وضع Root", "Turn off root mode"), C.Muted) { App.disableRoot() }
    }
}

/**
 * Horus Guard: on/off, alert wording, and what it has seen (kept on the phone). [askNotify] asks for notifications
 * when it is switched on, since an alert nobody sees protects nobody.
 */
@Composable
internal fun GuardSection(onChange: () -> Unit = { }, askNotify: () -> Unit) {
    val ctx = LocalContext.current
    var on by remember { mutableStateOf(Guard.on) }
    var events by remember { mutableStateOf(Guard.events()) }
    var showAll by rememberSaveable { mutableStateOf(false) }
    val fmt = remember { SimpleDateFormat("dd/MM  HH:mm", Locale.US) }
    SectionTitle(L.t("حارس حورس", "حارس حورس", "Horus Guard"))
    HCard(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 14.dp, vertical = 2.dp)) {
        ListRow(L.t("المراقبة اللحظية", "المراقبة اللحظية", "Real-time watch"),
            if (on && !App.notifyAllowed) L.t("يعمل، لكن التنبيهات مغلقة فلن يصلك شيء", "شغال، بس التنبيهات مقفولة فمش هيوصلك حاجة", "On, but notifications are blocked, so nothing will reach you") else if (on) L.t("يعمل: ينبهك فورًا", "شغال: بينبهك فورًا", "On: alerts you at once") else L.t("معطّل", "مقفول", "Off"),
            subColor = if (on && !App.notifyAllowed) C.Warn else if (on) C.Safe else C.Muted, icon = R.drawable.ic_shield_pulse) {
            GoldSwitch(on) { v -> if (v) { Guard.start(ctx); askNotify() } else Guard.stop(ctx); on = v; onChange() }
        }
        Explain(L.t("ينبهك إن اشتغلت الكاميرا أو الميكروفون والهاتف مقفول، أو حصل تطبيق على Accessibility أو قراءة الإشعارات أو صلاحية مسؤول الجهاز، أو ثُبّت تطبيق من خارج المتجر. يستمع فقط ولا يسجّل صوتًا ولا صورة، ويبقى إشعار صغير ظاهرًا ما دام يعمل.",
            "بينبهك لو الكاميرا أو المايك اشتغلوا والموبايل مقفول، أو تطبيق خد Accessibility أو قراية الإشعارات أو صلاحية مسؤول الجهاز، أو اتسطّب تطبيق من برّه المتجر. بيسمع بس ومش بيسجّل صوت ولا صورة، وبيفضل إشعار صغير ظاهر طول ما هو شغال.",
            "Alerts you if the camera or microphone turns on while the phone is locked, an app gets Accessibility, notification access or device admin, or an app is installed from outside a store. It only listens, never records sound or pictures, and shows a small notification while it is on."))
        if (on) {
            var pause by remember { mutableStateOf(Guard.pause) }
            Hairline(C.Line.copy(alpha = 0.6f))
            ListRow(L.t("وقفة حورس", "وقفة حورس", "Horus Pause"),
                if (!pause) L.t("معطّلة", "مقفولة", "Off") else if (App.usageAccess) L.t("تعمل: تحذرك قبل أن تضيع أموالك", "شغالة: بتحذرك قبل ما فلوسك تروح", "On: warns you before money is lost") else L.t("يلزم إذن Usage access: اضغط هنا", "محتاجة إذن Usage access: دوس هنا", "Needs Usage access: tap here"),
                subColor = if (!pause) C.Muted else if (App.usageAccess) C.Safe else C.Warn, icon = R.drawable.ic_warning, onClick = { if (!App.usageAccess) DeepScan.openUsageAccess(ctx) }) {
                GoldSwitch(pause) { v -> Guard.pause = v; pause = v; onChange(); if (v && !App.usageAccess) DeepScan.openUsageAccess(ctx) }
            }
            Explain(L.t("تحذرك إن فُتح تطبيق البنك أو المحفظة وأنت في مكالمة، أو فُتح برنامج تحكم عن بعد أثناء المكالمة، أو فتحت البنك بعد أن حصل تطبيق من خارج المتجر على صلاحية خطيرة. لا تعرف من يكلمك ولا تسمع المكالمة ولا ترى ما في تطبيق البنك، ولا توقف التحويل: تحذرك وأنت تقرر.",
                "بتحذرك لو تطبيق البنك أو المحفظة اتفتح وإنت في مكالمة، أو برنامج تحكم عن بعد اتفتح في المكالمة، أو فتحت البنك بعد ما تطبيق من برّه المتجر خد صلاحية خطيرة. مش بتعرف مين بيكلمك ولا بتسمع المكالمة ولا بتشوف اللي في تطبيق البنك، ومش بتوقف التحويل: بتحذرك وإنت اللي بتقرر.",
                "Warns you if a bank or wallet app is opened during a call, a remote-control app is opened during the call, or you open the bank after an app from outside a store was given risky access. It does not know who is calling, hear the call or see inside the bank app, and it does not stop a transfer: it warns you and you decide."))
        }
        if (NetWatch.supported) {
            var net by remember { mutableStateOf(NetWatch.on) }
            val vpnOk = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
                if (r.resultCode == android.app.Activity.RESULT_OK) { NetWatch.start(ctx); net = true; onChange() }
            }
            Hairline(C.Line.copy(alpha = 0.6f))
            ListRow(L.t("مراقبة الاتصالات", "مراقبة الاتصالات", "Network watch"),
                if (net) L.t("يعمل: ينبهك إن اتصل تطبيق بخادم تجسس معروف", "شغال: بينبهك لو تطبيق كلّم سيرفر تجسس معروف", "On: alerts you if an app contacts a known spyware server") else L.t("معطّل", "مقفول", "Off"),
                subColor = if (net) C.Safe else C.Muted, icon = R.drawable.ic_globe) {
                GoldSwitch(net) { v ->
                    if (!v) { NetWatch.stop(ctx); net = false; onChange() }
                    else { val i = NetWatch.consent(ctx); if (i == null) { NetWatch.start(ctx); net = true; onChange() } else vpnOk.launch(i) }
                }
            }
            Explain(L.t("يعمل كـ VPN داخل الهاتف لا يخرج منه: لا يمر به إلا سؤال \"ما عنوان هذا الموقع؟\"، ويقارن الاسم بقائمة خوادم التجسس، ولا يحفظ إلا ما يطابق القائمة. لا يحجب شيئًا إلا إن شغّلت الحجب. لا يعمل مع VPN آخر، ولا يرى شيئًا إن كان Private DNS مفعّلًا. تطبيقات البنوك والمحافظ الرسمية لا تمر به، لأن بعضها يرفض الدفع مع وجود VPN. فإن رفض تطبيق الدفع مع ذلك، فأوقف المراقبة أثناء الدفع.",
                "بيشتغل كـ VPN جوه الموبايل ومش بيطلع برّه: مش بيعدّي فيه غير سؤال \"عنوان الموقع ده إيه؟\"، وبيقارن الاسم بقايمة سيرفرات التجسس، ومش بيحفظ غير اللي يطابق القايمة. ومش بيمنع حاجة غير لو شغّلت الحجب. مش بيشتغل مع VPN تاني، ومش بيشوف حاجة لو Private DNS شغال. تطبيقات البنوك والمحافظ الرسمية مش بتعدّي عليه، عشان بعضها بيرفض الدفع لو فيه VPN. ولو تطبيق الدفع رفض برضه، اقفل المراقبة وإنت بتدفع.",
                "Works as a VPN that stays inside the phone: only \"what is this site's address?\" questions pass through it, each name is checked against the list of spyware servers and only matches are kept. Nothing is blocked unless you turn blocking on. It cannot run with another VPN, and sees nothing while Private DNS is on. Official bank and wallet apps do not go through it, because some refuse to pay while a VPN is on. If a payment app still refuses, turn the watch off while you pay."))
            if (net) {
                var block by remember { mutableStateOf(NetWatch.block) }
                Hairline(C.Line.copy(alpha = 0.6f))
                ListRow(L.t("احجب خوادم التجسس المعروفة", "احجب سيرفرات التجسس المعروفة", "Block known spyware servers"),
                    if (block) L.t("يعمل: لا يستطيع أي تطبيق الوصول إليها", "شغال: محدش يقدر يوصل لها", "On: no app can reach them") else L.t("معطّل: ينبهك فقط", "مقفول: بينبهك بس", "Off: alerts only"),
                    subColor = if (block) C.Safe else C.Muted, icon = R.drawable.ic_shield_check) {
                    GoldSwitch(block) { v -> NetWatch.block = v; block = v }
                }
                Explain(L.t("عند تشغيله، يرد الهاتف نفسه على اسم أي خادم في القائمة بأنه غير موجود، فلا يصل إليه برنامج التجسس، وتظل تصلك التنبيهات. القائمة تضم خوادم تحكم معروفة فقط، لا مواقع عادية.",
                    "لما تشغّله، الموبايل نفسه بيرد على اسم أي سيرفر في القايمة إنه مش موجود، فبرنامج التجسس ميوصلّوش، والتنبيهات بتفضل توصلك. القايمة فيها سيرفرات تحكم معروفة بس، مش مواقع عادية.",
                    "When on, the phone itself answers that any server on the list does not exist, so spyware cannot reach it, and you still get the alerts. The list holds known control servers only, not ordinary sites."))
            }
        }
        if (Canary.supported) {
            var bait by remember { mutableStateOf(Canary.on) }
            var askBait by remember { mutableStateOf(false) }
            if (askBait) androidx.compose.material3.AlertDialog(
                onDismissRequest = { askBait = false },
                containerColor = C.Surface,
                title = { Text(L.t("تشغيل ملف الطُعم؟", "نشغّل ملف الطُعم؟", "Turn on the bait file?"), color = C.Text, fontWeight = FontWeight.Bold) },
                text = { Text(L.t("سيضع Horus Shield ملفًا اسمه ${Canary.FILE} في مجلد التنزيلات. لا تفتح الرابط الذي فيه بنفسك. إن أوقفت الميزة يُحذف الملف.",
                    "Horus Shield هيحط ملف اسمه ${Canary.FILE} في فولدر التنزيلات. متفتحش اللينك اللي فيه بنفسك. لو قفلت الميزة الملف بيتمسح.",
                    "Horus Shield will put a file named ${Canary.FILE} in your Downloads folder. Do not open the link inside it yourself. Turning the feature off deletes the file."), color = C.Text2) },
                confirmButton = { androidx.compose.material3.TextButton(onClick = { askBait = false; if (Canary.enable(ctx)) bait = true }) { Text(L.t("شغّل", "شغّل", "Turn on"), color = C.GoldLight) } },
                dismissButton = { androidx.compose.material3.TextButton(onClick = { askBait = false }) { Text(L.t("إلغاء", "إلغاء", "Cancel"), color = C.Muted) } },
            )
            Hairline(C.Line.copy(alpha = 0.6f))
            ListRow(L.t("ملف الطُعم", "ملف الطُعم", "Bait file"),
                if (!bait) L.t("معطّل", "مقفول", "Off") else if (Canary.openedAt > 0) L.t("فُتح رابطه!", "لينكه اتفتح!", "Its link was opened!") else L.t("موضوع في التنزيلات ولم يُفتح رابطه", "موجود في التنزيلات ولينكه متفتحش", "In Downloads; its link has not been opened"),
                subColor = if (Canary.openedAt > 0) C.Danger else if (bait) C.Safe else C.Muted, icon = R.drawable.ic_flag) {
                // it writes a file to Downloads, so say what it will do before doing it
                GoldSwitch(bait) { v -> if (v) askBait = true else { Canary.disable(ctx); bait = false } }
            }
            Explain(L.t("يضع ملفًا باسم ${Canary.FILE} في التنزيلات فيه رابط لا يعرفه أحد. لا تفتحه أنت. إن فتحه أحد، فهذا دليل على أن ملفات هاتفك أُخذت. يسأل التطبيق مرة في اليوم موقع horusict.com إن فُتح الرابط، ولا يرسل إلا رمز الرابط العشوائي.",
                "بيحط ملف اسمه ${Canary.FILE} في التنزيلات فيه لينك محدش يعرفه. متفتحوش إنت. لو حد فتحه، ده دليل إن ملفات موبايلك اتاخدت. البرنامج بيسأل موقع horusict.com مرة في اليوم لو اللينك اتفتح، ومش بيبعت غير رمز اللينك العشوائي.",
                "Puts a file named ${Canary.FILE} in Downloads with a link nobody knows. Do not open it yourself. If someone opens it, that is evidence your phone's files were taken. Once a day the app asks horusict.com whether the link was opened, sending only the link's random code."))
        }
        Hairline(C.Line.copy(alpha = 0.6f))
        val alerts = events.filter { it.alert }
        Text(if (events.isEmpty()) L.t("لم يسجّل الحارس أي حدث بعد.", "الحارس لسه مسجّلش أي حدث.", "Horus Guard has not recorded anything yet.")
            else L.t("سجّل الحارس ${events.size} حدثًا، منها ${alerts.size} تنبيهًا.", "الحارس سجّل ${events.size} حدث، منهم ${alerts.size} تنبيه.", "Horus Guard recorded ${events.size} events, ${alerts.size} of them alerts."),
            color = C.Text2, fontSize = 13.sp, modifier = Modifier.padding(vertical = 8.dp))
        // the list itself opens on request: the count says whether there is anything to look at
        (if (showAll) events else emptyList()).forEach { e ->
            Column(Modifier.padding(bottom = 8.dp)) {
                Text((if (e.alert) "⚠ " else "") + Guard.title(e), color = if (e.alert) C.Warn else C.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(fmt.format(Date(e.at)) + (if (e.pkgs.isNotEmpty()) "  ·  " + e.pkgs.take(3).joinToString(", ") { Guard.labelOf(ctx, it) } else "") + (if (e.detail.isNotEmpty()) "  ·  " + e.detail else ""),
                    color = C.Muted, fontSize = 12.sp, style = Ltr)
            }
        }
        if (events.isNotEmpty() && !showAll) ActionText(L.t("اعرض السجل", "اعرض السجل", "Show the log"), C.Gold) { showAll = true }
        if (events.isNotEmpty()) ActionText(L.t("امسح السجل", "امسح السجل", "Clear the log"), C.Muted) { Guard.clear(); events = emptyList() }
    }
}

/**
 * How a switch works, folded behind one short link so the settings stay a list of switches.
 * The full text is the same as before; it only opens when asked.
 */
@Composable
private fun Explain(text: String) {
    var open by rememberSaveable(text) { mutableStateOf(false) }
    Text(if (open) L.t("إخفاء", "اخفي", "Hide") else L.t("كيف يعمل؟", "بيشتغل إزاي؟", "How it works"), color = C.GoldLight, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.heightIn(min = 40.dp).clickable { open = !open }.padding(vertical = 8.dp))
    if (open) Text(text, color = C.Muted, fontSize = 12.sp, modifier = Modifier.padding(bottom = 8.dp))
}
