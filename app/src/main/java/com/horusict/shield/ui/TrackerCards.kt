/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.horusict.shield.App
import com.horusict.shield.L
import com.horusict.shield.MyTrackers
import com.horusict.shield.OwnCheck
import com.horusict.shield.R
import com.horusict.shield.Screen
import com.horusict.shield.TrackerWatch
import com.horusict.shield.Trackers
import kotlinx.coroutines.delay

/** The automatic watch: a switch, what it does in plain words before anything is asked for, and what stops it. */
@Composable
fun TrackerWatchCard() {
    val ctx = LocalContext.current
    var on by remember(TrackerWatch.running) { mutableStateOf(TrackerWatch.on) }
    var refused by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        // notifications may be refused: the watch still runs and the banner says that nothing can reach the person
        if (Trackers.hasPermissions(ctx)) { TrackerWatch.start(ctx); on = true; refused = false } else refused = true
    }
    val bad = if (on) TrackerWatch.problemText(TrackerWatch.problem ?: if (TrackerWatch.running) null else "fail") else null
    HCard(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 14.dp, vertical = 2.dp)) {
        ListRow(L.t("المراقبة التلقائية", "المراقبة التلقائية", "Automatic watch"),
            if (!on) L.t("متوقفة. شغّلها إن شككت أن أحدًا يتتبعك", "مقفولة. شغّلها لو شاكك إن حد بيتتبعك", "Off. Turn it on if you suspect someone is tracking you")
            else bad ?: if (!App.notifyAllowed) L.t("تعمل، لكن التنبيهات مغلقة فلن يصلك شيء", "شغالة، بس التنبيهات مقفولة فمش هيوصلك حاجة", "On, but notifications are blocked, so nothing will reach you")
            else L.t("تعمل: تنبهك إن تحرّك جهاز معك", "شغالة: هتنبهك لو جهاز بيتحرك معاك", "On: alerts you if a tracker moves with you"),
            subColor = if (!on) C.Muted else if (bad != null || !App.notifyAllowed) C.Warn else C.Safe, icon = R.drawable.ic_bell, last = true) {
            GoldSwitch(on) { v ->
                if (!v) { TrackerWatch.stop(ctx); on = false }
                else ask.launch(TrackerWatch.permissions())
            }
        }
        Text(L.t("تستخدم موقعك والبلوتوث حتى والتطبيق مغلق أو غير مستخدم: تستمع نصف دقيقة كل 10 إلى 20 دقيقة، وتحفظ مكانًا تقريبيًا على الهاتف فقط لمدة 24 ساعة. تستهلك بطارية أكثر، ويظهر إشعار ما دامت تعمل. بعد إعادة تشغيل الهاتف افتح التطبيق مرة لتعود. أوقفها متى شئت، ويبقى البحث اليدوي متاحًا.",
            "بتستخدم موقعك والبلوتوث حتى والتطبيق مقفول أو مش مستخدم: بتسمع نص دقيقة كل 10 لـ 20 دقيقة، وبتحفظ مكان تقريبي على الموبايل بس لمدة 24 ساعة. بتاخد بطارية أكتر، وبيظهر إشعار طول ما هي شغالة. لو الموبايل اتقفل وفتح، افتح التطبيق مرة علشان ترجع. اقفلها في أي وقت، والدوّير اليدوي موجود زي ما هو.",
            "Uses your location and Bluetooth even when the app is closed or not in use: it listens for half a minute every 10 to 20 minutes and keeps a rough place, on the phone only, for 24 hours. It uses more battery and shows a notification while on. After a phone restart, open the app once to go on. Switch it off any time; searching by hand always works."), color = C.Muted, fontSize = 13.sp)
        if (refused) Text(L.t("لا تعمل المراقبة دون إذن الأجهزة القريبة والموقع الدقيق.", "المراقبة مش هتشتغل من غير إذن الأجهزة القريبة والموقع الدقيق.", "The watch cannot work without nearby devices and precise location permission."), color = C.Warn, fontSize = 13.sp)
    }
}

/** What the watch found while the app was closed. */
@Composable
fun TrackerAlertsPanel() {
    var list by remember(TrackerWatch.checkedAt) { mutableStateOf(TrackerWatch.alerts()) }
    val now = System.currentTimeMillis()
    val open = list.filter { a -> Trackers.Kind.entries.firstOrNull { it.name == a.type.substringBefore(':') }?.let { !MyTrackers.isMine(a.addr, it, MyTrackers.marks, now) } != false }
    if (open.isEmpty()) return
    AccentPanel(C.Danger) {
        Text(L.t("وجدت المراقبة جهازًا قد يتحرك معك", "المراقبة لقت جهاز ممكن يكون بيتحرك معاك", "The watch found a tracker that may be moving with you"), color = C.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        open.forEach { Text(TrackerWatch.words(it), color = C.Text2, fontSize = 13.sp) }
        Text(L.t("ابدأ البحث الآن، ثم اضغط على الجهاز واختر «تأكد هل هو جهازك».", "ابدأ الدوّير دلوقتي، ودوس على الجهاز واختار «اتأكد هو بتاعك ولا لأ».", "Start searching now, then tap the device and choose \"Check whether it is yours\"."), color = C.Text2, fontSize = 13.sp)
        ActionText(L.t("أخفِ التنبيه", "اخفي التنبيه", "Dismiss"), C.Muted) { TrackerWatch.saveAlerts(emptyList()); list = emptyList() }
    }
}

/** [OwnCheck] on screen: hold the thing to the phone, put it down, walk away. */
@Composable
fun OwnCheckCard(addr: String, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val s = Trackers.seen.firstOrNull { it.addr == addr }
    // the tracker changed its address meanwhile: the old one falling silent then proves nothing
    val renamed = s == null && Trackers.seen.any { addr in it.aka }
    val samples = remember(addr) { mutableStateListOf<OwnCheck.Sample>() }
    var near by remember(addr) { mutableStateOf<Int?>(null) }
    var walked by remember(addr) { mutableStateOf(0L) }
    var result by remember(addr) { mutableStateOf<OwnCheck.Result?>(null) }
    LaunchedEffect(addr) { if (Trackers.scanning) Trackers.keepOn(ctx) else Trackers.start(ctx) }
    LaunchedEffect(s?.hits) { if (s != null && s.hits > 0) samples.add(OwnCheck.Sample(s.last, s.rssi)) }
    LaunchedEffect(walked, renamed) {
        while (walked > 0L && result == null) {
            // a search that stopped hears nothing, and nothing heard must not be read as "it is in the thing you left"
            result = if (!Trackers.scanning || renamed || Trackers.blocked(ctx) != null) OwnCheck.Result.UNSURE else OwnCheck.away(near ?: -100, samples.toList(), walked, System.currentTimeMillis())
            delay(1000)
        }
    }
    val r = result
    AccentPanel(when (r) { OwnCheck.Result.THIS_THING -> C.Safe; OwnCheck.Result.WITH_YOU -> C.Danger; else -> C.Gold }) {
        Text(L.t("هل هو جهازك؟", "هو بتاعك؟", "Is it yours?") + (s?.let { "  ·  " + Trackers.label(it) } ?: ""), color = C.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        when {
            r == OwnCheck.Result.THIS_THING -> {
                Text(L.t("ضعفت الإشارة حين ابتعدت، فالجهاز على الأغلب في الشيء الذي تركته. افحصه بعينك: إن كان جهازًا وضعته أنت فأكّد أنه لك. وإن لم تكن وضعت فيه جهازًا، فقد خبّأه أحد هناك.",
                    "الإشارة ضعفت لما بعدت، يبقى الجهاز غالبًا في الحاجة اللي سبتها. بص عليها بعينك: لو ده جهاز إنت اللي حاطه، أكّد إنه بتاعك. ولو محطتش فيها جهاز، يبقى ممكن حد خبّاه هناك.",
                    "The signal weakened as you walked away, so the tracker is most likely in the thing you left. Look at it: if you put that tracker there, confirm it is yours. If you did not, someone may have hidden it there."), color = C.Text2, fontSize = 14.sp)
                if (s != null) ActionText(L.t("رأيته، وهو لي", "شفته، وهو بتاعي", "I saw it, and it is mine")) { MyTrackers.mark(s, true); onClose() }
                ActionText(L.t("ليس لي: ماذا أفعل؟", "مش بتاعي: أعمل إيه؟", "Not mine: what do I do?"), C.Danger) { App.go(Screen.HELP) }
            }
            r == OwnCheck.Result.WITH_YOU -> {
                Text(L.t("ما زالت الإشارة قوية بعد أن تركت ذلك الشيء، فالجهاز على الأغلب ما زال معك: فتّش ملابسك وجيوبك وغطاء الهاتف، ثم كرر الاختبار مع شيء آخر.",
                    "الإشارة لسه قوية بعد ما سبت الحاجة دي، يبقى الجهاز غالبًا لسه معاك: فتّش هدومك وجيوبك وجراب الموبايل، وبعدين كرر الاختبار مع حاجة تانية.",
                    "The signal is still strong after you left that thing, so the tracker is most likely still with you: check your clothes, pockets and phone case, then repeat the check with something else."), color = C.Text2, fontSize = 14.sp)
                ActionText(L.t("مساعدة: أحدهم يراقبني", "مساعدة: حد بيراقبني", "Help: someone is watching me"), C.Danger) { App.go(Screen.HELP) }
            }
            r == OwnCheck.Result.UNSURE -> Text(L.t("لم تكفِ القراءات لنعرف. كرر الاختبار وابتعد أكثر.", "القراءات مش كفاية علشان نعرف. كرر الاختبار وابعد أكتر.", "The readings do not settle it. Repeat the check and walk farther."), color = C.Text2, fontSize = 14.sp)
            walked > 0L -> Text(L.t("ابتعد نحو 10 أمتار ومعك الهاتف فقط، وانتظر... ", "ابعد حوالي 10 متر ومعاك الموبايل بس، واستنى... ", "Walk about 10 metres away with only the phone, and wait... ") + (s?.let { "${it.rssi} dBm" } ?: ""), color = C.Text2, fontSize = 14.sp)
            near != null -> {
                Text(L.t("الإشارة قوية. اترك الشيء مكانه، بعيدًا عن حقيبتك، ثم اضغط الزر وابتعد.", "الإشارة قوية. سيب الحاجة مكانها، بعيد عن شنطتك، ودوس الزرار وابعد.", "The signal is strong. Leave the thing where it is, away from your bag, then tap the button and walk away."), color = C.Text2, fontSize = 14.sp)
                Secondary(L.t("تركته، سأبتعد الآن", "سبته، وهبعد دلوقتي", "I left it, walking away now"), { Trackers.keepOn(ctx); walked = System.currentTimeMillis() }, Modifier.fillMaxWidth())
            }
            else -> Text(L.t("أخرج شيئًا واحدًا تظن أن الجهاز فيه، كالمفاتيح، وحده بعيدًا عن حقيبتك، وألصقه بظهر الهاتف.", "طلّع حاجة واحدة فاكر إن الجهاز فيها، زي المفاتيح، لوحدها بعيد عن شنطتك، ولزّقها في ضهر الموبايل.",
                "Take out one thing you think the tracker is in, such as your keys, on its own and away from your bag, and hold it against the back of the phone.") + (s?.let { "  ·  ${it.rssi} dBm" } ?: ""), color = C.Text2, fontSize = 14.sp)
        }
        LaunchedEffect(samples.size) { if (near == null) near = OwnCheck.near(samples) }
        if (r != null && r != OwnCheck.Result.THIS_THING) ActionText(L.t("كرر الاختبار", "كرر الاختبار", "Repeat the check")) {
            samples.clear(); near = null; walked = 0L; result = null
            if (Trackers.scanning) Trackers.keepOn(ctx) else Trackers.start(ctx)
        }
        ActionText(L.t("إغلاق", "اقفل", "Close"), C.Muted, onClose)
    }
}
