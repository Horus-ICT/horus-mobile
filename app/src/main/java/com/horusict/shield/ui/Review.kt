/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.horusict.shield.App
import com.horusict.shield.L
import com.horusict.shield.Mdr
import com.horusict.shield.R
import com.horusict.shield.Screen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Horus review: the consent screen (before joining), then the page that shows everything sent to Horus, lets the
 * person switch each type off, reads the team's advice, shows who in Horus opened the data, and deletes it all.
 * Nothing is sent before the person taps "Agree" with at least one switch on. Every switch starts off.
 */
@Composable
fun ReviewScreen() {
    var joined by remember { mutableStateOf(Mdr.joined) }
    Page(L.t("مراجعة حورس", "مراجعة حورس", "Horus review"), back = Screen.SETTINGS) {
        if (joined) Joined { joined = false } else ConsentForm { joined = true }
    }
}

@Composable
private fun Bulleted(title: String, color: Color, items: List<String>) {
    Text(title, color = color, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    items.forEach { Text("•  $it", color = C.Text2, fontSize = 14.sp) }
}

@Composable
private fun WhatWeSee() = HCard(Modifier.fillMaxWidth()) {
    Bulleted(L.t("ما يراه فريق حورس", "اللي فريق حورس بيشوفه", "What the Horus team sees"), C.Safe, listOf(
        L.t("نتيجة الفحص ودرجته وأسبابها", "نتيجة الفحص ودرجته وأسبابها", "The scan verdict, score and reasons"),
        L.t("تاريخ آخر تحديث أمني ونسخة أندرويد ونوع الهاتف", "تاريخ آخر تحديث أمني ونسخة أندرويد ونوع الموبايل", "The security update date, Android version and phone model"),
        L.t("حالة شريحة الأمان", "حالة شريحة الأمان", "The security chip's state"),
        L.t("اسم التطبيق الخطر فقط إن وُجد", "اسم البرنامج الخطر بس لو اتلقى", "Only the name of an app that was flagged"),
        L.t("عند الانضمام فقط: شهادة من شريحة الأمان تثبت أنه هاتف حقيقي عليه تطبيق حورس الأصلي، مع حالة الإقلاع وتاريخ التحديث (بلا رقم ولا IMEI)",
            "وقت الانضمام بس: شهادة من شريحة الأمان بتثبت إنه موبايل حقيقي عليه تطبيق حورس الأصلي، ومعاها حالة التشغيل وتاريخ التحديث (من غير رقم ولا IMEI)",
            "When joining only: a certificate from the security chip proving it is a real phone with the original Horus app, with its boot state and update date (no number or IMEI)"),
    ))
    Spacer(Modifier.height(8.dp))
    Bulleted(L.t("ما لا يُرسل أبدًا", "اللي عمره ما بيتبعت", "What is never sent"), C.Danger, listOf(
        L.t("رسائلك وصورك وملفاتك ومكالماتك وجهات اتصالك", "رسايلك وصورك وملفاتك ومكالماتك وجهات الاتصال", "Your messages, photos, files, calls and contacts"),
        L.t("مكانك، والروابط التي تفحصها", "مكانك، واللينكات اللي بتفحصها", "Your location, and the links you check"),
        L.t("قائمة كل تطبيقاتك، ورقمك وبريدك", "قايمة كل برامجك، ورقمك وإيميلك", "The list of all your apps, your number and email"),
    ))
}

@Composable
private fun ConsentForm(onJoined: () -> Unit) {
    var summary by rememberSaveable { mutableStateOf(false) }
    var guard by rememberSaveable { mutableStateOf(false) }
    var network by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf("") }
    var invite by rememberSaveable { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    Text(L.t("هل تريد أن يراجع فريق حورس هاتفك؟", "عاوز فريق حورس يراجع موبايلك؟", "Do you want the Horus team to review your phone?"), color = C.Text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
    Text(L.t("خبير من حورس يطّلع على حالة الأمان فقط، ويخبرك بما تفعل إن ظهر خطر. الخدمة مجانية، وأنت من يختار، ويمكنك الإيقاف في أي وقت. ليست مراقبة على مدار الساعة: تُراجع التنبيهات في أيام العمل.",
        "خبير من حورس بيشوف حالة الأمان بس، ويقولك تعمل إيه لو ظهر خطر. الخدمة مجانية، وإنت اللي بتختار، وتقدر توقّف في أي وقت. مش مراقبة 24 ساعة: التنبيهات بتتراجع في أيام الشغل.",
        "A Horus expert looks at the security state only and tells you what to do if there is a risk. It is free, you choose, and you can stop at any time. It is not round-the-clock monitoring: alerts are reviewed on working days."),
        color = C.Text2, fontSize = 14.sp)
    WhatWeSee()
    SectionTitle(L.t("اختر ما يُرسل (كلها مطفأة في البداية)", "اختار اللي يتبعت (كلهم مقفولين من الأول)", "Choose what is sent (all off to start)"))
    HCard(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 14.dp, vertical = 2.dp)) {
        ListRow(L.t("ملخص الفحص", "ملخص الفحص", "Scan summary"), L.t("بعد كل فحص", "بعد كل فحص", "After each scan"), icon = R.drawable.ic_shield_check) { GoldSwitch(summary) { summary = it } }
        ListRow(L.t("تنبيهات الحارس", "تنبيهات الحارس", "Horus Guard alerts"), L.t("الكاميرا والميكروفون والصلاحيات الخطرة", "الكاميرا والمايك والصلاحيات الخطيرة", "Camera, microphone and risky permissions"), icon = R.drawable.ic_shield_pulse) { GoldSwitch(guard) { guard = it } }
        ListRow(L.t("تنبيهات الاتصالات", "تنبيهات الاتصالات", "Network watch alerts"), L.t("اسم الخادم واسم التطبيق فقط", "اسم السيرفر واسم البرنامج بس", "Only the server's name and the app's name"), icon = R.drawable.ic_globe, last = true) { GoldSwitch(network) { network = it } }
    }
    Text(L.t("لا يستطيع أحد في حورس التحكم في هاتفك أو حذف شيء منه. كل ما يُرسل تراه في صفحة \"ما أُرسل إلى حورس\"، وتحذفه كله بزر واحد. تُحذف الملخصات بعد 90 يومًا والتنبيهات بعد سنة، ويكتمل الحذف من النسخ الاحتياطية المشفّرة خلال 30 يومًا.",
        "محدش في حورس يقدر يتحكم في موبايلك أو يمسح منه حاجة. كل اللي بيتبعت بتشوفه في صفحة \"اللي اتبعت لحورس\"، وتمسحه كله بزرار واحد. الملخصات بتتمسح بعد 90 يوم والتنبيهات بعد سنة، والمسح من النسخ الاحتياطية المشفّرة بيكمل خلال 30 يوم.",
        "No one at Horus can control your phone or delete anything on it. Everything sent is shown on the \"What was sent to Horus\" page, and one button deletes it all. Summaries are deleted after 90 days, alerts after a year, and deletion from the encrypted backups completes within 30 days."),
        color = C.Muted, fontSize = 12.sp)
    OutlinedTextField(
        value = invite, onValueChange = { invite = it.filter { ch -> ch.isLetterOrDigit() }.take(8).uppercase(); err = "" }, singleLine = true,
        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), textStyle = Ltr.copy(color = C.Text, fontSize = 16.sp),
        label = { Text(L.t("رمز الدعوة (إن كان لديك)", "كود الدعوة (لو معاك)", "Invite code (if you have one)"), color = C.Muted) },
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = C.Gold, unfocusedBorderColor = C.Line, cursorColor = C.Gold, focusedContainerColor = C.Surface, unfocusedContainerColor = C.Surface),
    )
    if (err.isNotEmpty()) Text(err, color = C.Warn, fontSize = 14.sp)
    val chosen = Mdr.Consent(summary, guard, network)
    Primary(if (busy) L.t("جارٍ الإرسال...", "بيبعت...", "Sending...") else L.t("أوافق، أرسل ما اخترته", "موافق، ابعت اللي اخترته", "I agree, send what I chose"), {
        busy = true; err = ""
        scope.launch {
            val why = withContext(Dispatchers.IO) { Mdr.join(chosen, invite) }
            busy = false
            if (why == null) onJoined() else err = when (why) {
                "closed" -> L.t("الخدمة لم تُفتح بعد. سنعلن عنها في التطبيق.", "الخدمة لسه ما اتفتحتش. هنعلن عنها في التطبيق.", "The service is not open yet. We will announce it in the app.")
                "bad-invite" -> L.t("رمز الدعوة غير صحيح أو استُخدم أو انتهت مدته.", "كود الدعوة غلط أو اتستخدم قبل كده أو مدته خلصت.", "The invite code is wrong, already used, or expired.")
                "full" -> L.t("اكتمل العدد المتاح الآن. جرّب لاحقًا.", "العدد المتاح دلوقتي اكتمل. جرّب بعدين.", "The places available now are full. Try later.")
                "slow-down" -> L.t("محاولات كثيرة. جرّب غدًا.", "محاولات كتير. جرّب بكرة.", "Too many tries. Try tomorrow.")
                else -> L.t("تعذّر الاتصال. تحقق من الإنترنت وجرّب مرة أخرى.", "مقدرناش نتصل. اتأكد من النت وجرّب تاني.", "Could not connect. Check the internet and try again.")
            }
        }
    }, enabled = chosen.any && !busy)
    // declining is as easy and as visible as agreeing
    Secondary(L.t("لا، أبقِه على الهاتف فقط", "لأ، خليها على الموبايل بس", "No, keep it on the phone only"), { App.screen = Screen.SETTINGS }, Modifier.fillMaxWidth())
}

private val stamp = SimpleDateFormat("yyyy-MM-dd  HH:mm", Locale.US)
private fun isoShort(s: String) = s.replace('T', ' ').take(16)

@Composable
private fun Joined(onLeft: () -> Unit) {
    val scope = rememberCoroutineScope()
    var c by remember { mutableStateOf(Mdr.consent) }
    var note by remember { mutableStateOf("") }
    var askDelete by remember { mutableStateOf(false) }
    var sentOpen by rememberSaveable { mutableStateOf(-1) }
    val sent = remember(c) { Mdr.sent() }
    fun set(next: Mdr.Consent) {
        if (!next.any) { note = L.t("لإيقاف كل شيء استخدم \"احذف بياناتي\" بالأسفل.", "علشان توقّف كل حاجة استخدم \"امسح بياناتي\" تحت.", "To stop everything, use \"Delete my data\" below."); return }
        scope.launch {
            val ok = withContext(Dispatchers.IO) { Mdr.change(next) }
            if (ok) { c = next; note = "" } else note = L.t("تعذّر الحفظ. تحقق من الإنترنت.", "مقدرناش نحفظ. اتأكد من النت.", "Could not save. Check the internet.")
        }
    }
    AccentPanel(C.Safe) {
        Text(L.t("مراجعة حورس تعمل", "مراجعة حورس شغالة", "Horus review is on"), color = C.Safe, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Text(L.t("رقم جهازك في الخدمة: ", "رقم جهازك في الخدمة: ", "Your device number in the service: ") + Mdr.id, color = C.Text2, fontSize = 13.sp)
        Text(L.t("فريق حورس يراجع التنبيهات في أيام العمل، ويرسل إليك الخطوات هنا.", "فريق حورس بيراجع التنبيهات في أيام الشغل، وبيبعتلك الخطوات هنا.", "The Horus team reviews alerts on working days and sends you the steps here."), color = C.Muted, fontSize = 12.sp)
    }
    // fetch the team's advice and who opened the data as soon as the page opens
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var msgs by remember { mutableStateOf(Mdr.messages()) }
    var opened by remember { mutableStateOf(Mdr.opened()) }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { Mdr.sync(ctx.applicationContext, notify = false) }
        if (!Mdr.joined) { onLeft(); return@LaunchedEffect }
        msgs = Mdr.messages(); opened = Mdr.opened()
    }
    if (msgs.isNotEmpty()) {
        SectionTitle(L.t("رسائل فريق حورس", "رسايل فريق حورس", "Messages from the Horus team"))
        msgs.forEach { m -> HCard(Modifier.fillMaxWidth(), accent = true) {
            Text(isoShort(m.at), color = C.Muted, fontSize = 12.sp, style = Ltr)
            Text(m.text, color = C.Text, fontSize = 15.sp)
        } }
        Text(L.t("فريق حورس لا يطلب منك أبدًا كلمة مرور أو رمزًا. إن طُلب ذلك، فلا ترسله.", "فريق حورس عمره ما يطلب منك باسورد أو كود. لو حد طلب كده، متبعتوش.", "The Horus team never asks for a password or a code. If you are asked, do not send it."), color = C.Warn, fontSize = 12.sp)
    }
    SectionTitle(L.t("ما يُرسل", "اللي بيتبعت", "What is sent"))
    HCard(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 14.dp, vertical = 2.dp)) {
        ListRow(L.t("ملخص الفحص", "ملخص الفحص", "Scan summary"), icon = R.drawable.ic_shield_check) { GoldSwitch(c.summary) { set(c.copy(summary = it)) } }
        ListRow(L.t("تنبيهات الحارس", "تنبيهات الحارس", "Horus Guard alerts"), icon = R.drawable.ic_shield_pulse) { GoldSwitch(c.guard) { set(c.copy(guard = it)) } }
        ListRow(L.t("تنبيهات الاتصالات", "تنبيهات الاتصالات", "Network watch alerts"), icon = R.drawable.ic_globe, last = true) { GoldSwitch(c.network) { set(c.copy(network = it)) } }
    }
    if (note.isNotEmpty()) Text(note, color = C.Warn, fontSize = 13.sp)

    SectionTitle(L.t("ما أُرسل إلى حورس", "اللي اتبعت لحورس", "What was sent to Horus"))
    HCard(Modifier.fillMaxWidth()) {
        if (sent.isEmpty()) Text(L.t("لم يُرسل شيء بعد.", "لسه متبعتش حاجة.", "Nothing has been sent yet."), color = C.Muted, fontSize = 14.sp)
        sent.forEachIndexed { i, s ->
            val what = when (s.kind) { "summary" -> L.t("ملخص الفحص", "ملخص الفحص", "Scan summary"); "guard" -> L.t("تنبيه الحارس", "تنبيه الحارس", "Horus Guard alert"); "join" -> L.t("الانضمام وشهادة شريحة الأمان", "الانضمام وشهادة شريحة الأمان", "Joining and the security chip's certificate"); else -> L.t("تنبيه الاتصالات", "تنبيه الاتصالات", "Network watch alert") }
            Column(Modifier.padding(bottom = 8.dp)) {
                Text(stamp.format(Date(s.at)) + "  ·  " + what + (if (s.ok) "" else L.t("  ·  لم يصل", "  ·  موصلش", "  ·  not delivered")), color = if (s.ok) C.Text else C.Warn, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                if (sentOpen == i) Text(try { JSONObject(s.body).toString(2) } catch (e: Exception) { s.body }, color = C.Text2, fontSize = 12.sp, style = Ltr)
                SmallLink(if (sentOpen == i) L.t("إخفاء", "اخفي", "Hide") else L.t("اعرض المحتوى بالضبط", "اعرض المحتوى بالظبط", "Show exactly what was sent")) { sentOpen = if (sentOpen == i) -1 else i }
            }
        }
    }

    SectionTitle(L.t("من فتح بياناتك في حورس", "مين فتح بياناتك في حورس", "Who at Horus opened your data"))
    HCard(Modifier.fillMaxWidth()) {
        if (opened.isEmpty()) Text(L.t("لم يفتحها أحد بعد.", "محدش فتحها لسه.", "No one has opened it yet."), color = C.Muted, fontSize = 14.sp)
        opened.forEach { o ->
            val what = when {
                o.what == "viewed" -> L.t("اطّلع على البيانات", "شاف البيانات", "viewed the data")
                o.what == "message" -> L.t("أرسل رسالة", "بعت رسالة", "sent a message")
                o.what.startsWith("alert:") -> L.t("غيّر حالة تنبيه", "غيّر حالة تنبيه", "changed an alert's status")
                else -> o.what
            }
            Text(isoShort(o.at) + "  ·  @" + o.by + "  ·  " + what, color = C.Text2, fontSize = 13.sp, style = Ltr)
        }
    }

    Spacer(Modifier.height(6.dp))
    Secondary(L.t("احذف بياناتي من عند حورس وأوقف الخدمة", "امسح بياناتي من عند حورس ووقّف الخدمة", "Delete my data at Horus and stop the service"), { askDelete = true }, Modifier.fillMaxWidth())
    if (askDelete) AlertDialog(
        onDismissRequest = { askDelete = false }, containerColor = C.Surface,
        title = { Text(L.t("حذف كل بياناتك؟", "تمسح كل بياناتك؟", "Delete all your data?"), color = C.Text, fontWeight = FontWeight.Bold) },
        text = { Text(L.t("يُحذف من عند حورس الآن كل ما أُرسل من هاتفك ورسائل الفريق، ويتوقف الإرسال، وتُحذف من النسخ الاحتياطية المشفّرة خلال 30 يومًا. يبقى الفحص على هاتفك كما هو.", "هيتمسح من عند حورس دلوقتي كل اللي اتبعت من موبايلك ورسايل الفريق، والإرسال هيقف، ومن النسخ الاحتياطية المشفّرة خلال 30 يوم. الفحص على موبايلك هيفضل زي ما هو.",
            "Everything sent from your phone and the team's messages are deleted at Horus now, and from the encrypted backups within 30 days, and sending stops. Scanning on your phone stays as it is."), color = C.Text2) },
        confirmButton = { TextButton(onClick = {
            askDelete = false
            scope.launch {
                val ok = withContext(Dispatchers.IO) { Mdr.forget() }
                if (ok) onLeft() else note = L.t("تعذّر الحذف. تحقق من الإنترنت وجرّب مرة أخرى.", "مقدرناش نمسح. اتأكد من النت وجرّب تاني.", "Could not delete. Check the internet and try again.")
            }
        }) { Text(L.t("احذف", "امسح", "Delete"), color = C.Danger) } },
        dismissButton = { TextButton(onClick = { askDelete = false }) { Text(L.t("إلغاء", "إلغاء", "Cancel"), color = C.Muted) } },
    )
}
