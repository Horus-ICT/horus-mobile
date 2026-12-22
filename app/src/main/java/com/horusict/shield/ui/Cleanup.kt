/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.horusict.shield.App
import com.horusict.shield.Guard
import com.horusict.shield.History
import com.horusict.shield.L
import com.horusict.shield.ScanResult
import com.horusict.shield.Screen
import com.horusict.shield.Timeline
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** After a fix from the report: the result of checking again, or that it is being checked. */
@Composable
fun FixNote() {
    val note = App.fixNote
    if (App.rechecking) HCard(Modifier.fillMaxWidth()) {
        Text(L.t("نتحقق إن كانت الخطوة نجحت…", "بنتأكد إن الخطوة نجحت…", "Checking whether the step worked…"), color = C.Text2, fontSize = 14.sp)
    } else if (note != null) HCard(Modifier.fillMaxWidth(), border = (if (App.fixOk) C.Safe else C.Warn).copy(alpha = 0.6f)) {
        Text(note, color = if (App.fixOk) C.Safe else C.Warn, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        ActionText(L.t("حسنًا", "تمام", "OK"), C.Muted) { App.fixNote = null }
    }
}

/**
 * A phone that was spied on usually means accounts were reached too. Shown when the verdict is not clean: the steps
 * beyond the phone, each with a button where Android allows one. Nothing is done for the person; every step is theirs.
 */
@Composable
fun BeyondPhoneCard(r: ScanResult) {
    if (r.verdict != "compromised" && r.verdict != "suspicious") return
    val ctx = LocalContext.current
    SectionTitle(L.t("خارج الهاتف: حساباتك", "برّه الموبايل: حساباتك", "Beyond the phone: your accounts"))
    HCard(Modifier.fillMaxWidth()) {
        Text(L.t("من يتجسس على الهاتف يصل غالبًا إلى الحسابات أيضًا. نفّذ هذه الخطوات، ويُفضّل من هاتف آخر تثق فيه إن كان هاتفك مخترقًا.",
            "اللي بيتجسس على الموبايل غالبًا بيوصل للحسابات كمان. اعمل الخطوات دي، والأحسن من موبايل تاني واثق فيه لو موبايلك مخترق.",
            "Whoever spies on a phone usually reaches the accounts too. Do these steps, ideally from another phone you trust if yours is compromised."), color = C.Text2, fontSize = 14.sp)
        Step(L.t("واتساب: الأجهزة المرتبطة", "واتساب: الأجهزة المرتبطة", "WhatsApp: linked devices"),
            L.t("افتح واتساب › الإعدادات › الأجهزة المرتبطة، وسجّل الخروج من أي جهاز لا تعرفه. ثم فعّل التحقق بخطوتين.", "افتح واتساب › الإعدادات › الأجهزة المرتبطة، واخرج من أي جهاز متعرفوش. وبعدين شغّل التحقق بخطوتين.",
                "Open WhatsApp › Settings › Linked devices and log out any device you do not know. Then turn on two-step verification."),
            L.t("افتح واتساب", "افتح واتساب", "Open WhatsApp")) { openWhatsApp(ctx) }
        Step(L.t("حساب Google: الأجهزة والنشاط", "حساب Google: الأجهزة والنشاط", "Google account: devices and activity"),
            L.t("راجع الأجهزة المسجّلة في حسابك وأخرج أي جهاز لا تعرفه، ثم غيّر كلمة المرور.", "راجع الأجهزة المتسجلة في حسابك وطلّع أي جهاز متعرفوش، وبعدين غيّر الباسورد.",
                "Review the devices signed in to your account, remove any you do not know, then change the password."),
            L.t("افتح صفحة Google", "افتح صفحة Google", "Open Google's page")) { openUrl(ctx, "https://myaccount.google.com/device-activity") }
        Step(L.t("تحويل المكالمات", "تحويل المكالمات", "Call forwarding"),
            L.t("يحوّل بعض المحتالين مكالماتك ورسائل التحقق إلى رقمهم. اطلب الكود واضغط اتصال: إن ظهر رقم لا تعرفه، فألغِ التحويل بالكود ##002#.", "بعض النصابين بيحوّلوا مكالماتك ورسايل التحقق لرقمهم. اطلب الكود ودوس اتصال: لو ظهر رقم متعرفوش، الغي التحويل بالكود ##002#.",
                "Some scammers forward your calls and verification messages to their number. Dial the code and press call: if a number you do not know shows, cancel forwarding with ##002#."),
            L.t("اطلب *#21#", "اطلب *#21#", "Dial *#21#")) { dial(ctx, "*#21#") }
        Step(L.t("المحافظ والبنوك", "المحافظ والبنوك", "Wallets and banks"),
            L.t("غيّر الرقم السري لمحفظة الموبايل وإنستاباي وتطبيقات البنوك من هاتف تثق فيه، واتصل بالبنك إن رأيت عملية لا تعرفها.", "غيّر الرقم السري لمحفظة الموبايل وإنستاباي وتطبيقات البنوك من موبايل واثق فيه، وكلّم البنك لو شفت عملية متعرفهاش.",
                "Change the PINs of your mobile wallet, InstaPay and banking apps from a phone you trust, and call the bank about any transaction you do not recognise."),
            null) { }
        Step(L.t("البريد وكلمات المرور", "الإيميل والباسوردات", "Email and passwords"),
            L.t("غيّر كلمة مرور بريدك أولًا (فمنه تُستعاد باقي الحسابات)، ثم فيسبوك وباقي الحسابات المهمة.", "غيّر باسورد الإيميل الأول (منه بيترجع باقي الحسابات)، وبعدين فيسبوك وباقي الحسابات المهمة.",
                "Change your email password first (it recovers every other account), then Facebook and other important accounts."),
            null) { }
        if (r.findings.any { it.stalker }) Text(L.t("إن كان من زرع برنامج التجسس شخصًا قريبًا منك، فاقرأ خطة الأمان قبل حذف أي شيء.", "لو اللي زرع برنامج التجسس حد قريب منك، اقرا خطة الأمان قبل ما تمسح أي حاجة.",
            "If someone close to you planted the stalkerware, read the safety plan before removing anything."), color = C.Warn, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        if (r.findings.any { it.stalker }) ActionText(L.t("خطة الأمان", "خطة الأمان", "Safety plan"), C.Warn) { App.go(Screen.HELP) }
    }
}

@Composable
private fun Step(title: String, text: String, button: String?, onClick: () -> Unit) {
    Column(Modifier.padding(top = 10.dp)) {
        Text(title, color = C.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Text(text, color = C.Text2, fontSize = 14.sp)
        if (button != null) ActionText(button) { onClick() }
    }
}

/** The alert whose notification was tapped, in full, above everything else. Gone when the screen is left. */
@Composable
private fun AlertCard() {
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { App.alertAt = 0L } }
    val ctx = LocalContext.current
    val e = remember(App.alertAt) { if (App.alertAt == 0L) null else Guard.events().firstOrNull { it.at == App.alertAt } } ?: return
    AccentPanel(C.Danger) {
        Text(Guard.title(e), color = C.Text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Text(Guard.body(ctx, e), color = C.Text2, fontSize = 14.sp)
        Primary(L.t("افحص الهاتف الآن", "افحص الموبايل دلوقتي", "Scan the phone now"), { App.startScan(deep = true) }, Modifier.fillMaxWidth())
    }
}

/** What happened on the phone, in order (Timeline.kt). */
@Composable
fun TimelineScreen() {
    val ctx = LocalContext.current
    val fmt = remember { SimpleDateFormat("yyyy-MM-dd  HH:mm", Locale.US) }
    val items = remember(App.device, App.result) { Timeline.build(App.device, Guard.events(), History.list(), System.currentTimeMillis(),
        sideloaded = { a -> com.horusict.shield.Analyzer.isSideloaded(a, ctx.packageName) }, spoofed = { a -> com.horusict.shield.Analyzer.spoofedStore(a) }) { Guard.labelOf(ctx, it) } }
    Page(L.t("ماذا حدث على هاتفك", "إيه اللي حصل على موبايلك", "What happened on your phone"), back = App.timelineBack) {
        AlertCard()
        Text(L.t("التطبيقات المثبتة في آخر 90 يومًا ومن أين جاءت، وما رآه حارس حورس، وتغيّر حكم الفحص. اقرأها بالترتيب: القصة أوضح من كل علامة وحدها.",
            "التطبيقات اللي اتسطّبت في آخر 90 يوم وجت منين، واللي حارس حورس شافه، وإزاي حكم الفحص اتغيّر. اقراها بالترتيب: القصة أوضح من كل علامة لوحدها.",
            "Apps installed in the last 90 days and where they came from, what Horus Guard saw, and how the scan's verdict changed. Read it in order: the story says more than each sign alone."),
            color = C.Text2, fontSize = 14.sp)
        if (App.device == null) Text(L.t("أجرِ فحصًا أولًا لتظهر التطبيقات المثبتة هنا.", "اعمل فحص الأول علشان التطبيقات المتسطبة تظهر هنا.", "Run a scan first to see installed apps here."), color = C.Muted, fontSize = 13.sp)
        if (items.isEmpty()) Text(L.t("لا يوجد ما يُعرض في آخر 90 يومًا.", "مفيش حاجة تتعرض في آخر 90 يوم.", "Nothing to show in the last 90 days."), color = C.Muted, fontSize = 14.sp)
        HCard(Modifier.fillMaxWidth()) {
            items.forEach { e ->
                val col = when (e.level) { Timeline.Level.DANGER -> C.Danger; Timeline.Level.WARN -> C.Warn; Timeline.Level.INFO -> C.Muted }
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
                    Text("●", color = col, fontSize = 12.sp, modifier = Modifier.padding(top = 3.dp)); Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(e.title, color = C.Text, fontSize = 14.sp, fontWeight = if (e.level == Timeline.Level.INFO) FontWeight.Normal else FontWeight.SemiBold)
                        Text(fmt.format(Date(e.at)) + if (e.detail.isNotEmpty()) "  ·  " + e.detail else "", color = C.Muted, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}
