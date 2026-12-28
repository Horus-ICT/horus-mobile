/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.horusict.shield.Actions
import com.horusict.shield.App
import com.horusict.shield.EgApps
import com.horusict.shield.Fix
import com.horusict.shield.L
import com.horusict.shield.MyTrackers
import com.horusict.shield.Prefs
import com.horusict.shield.R
import com.horusict.shield.ScamReports
import com.horusict.shield.Screen
import com.horusict.shield.Sev
import com.horusict.shield.Studio
import com.horusict.shield.Trackers
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal fun dial(ctx: Context, number: String) {
    try { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(number))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) { }
}

internal fun openUrl(ctx: Context, url: String) {
    try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) { }
}

/** Opens WhatsApp (or WhatsApp Business); if neither is on the phone, says so instead of doing nothing. */
internal fun openWhatsApp(ctx: Context) {
    if (openApp(ctx, "com.whatsapp") || openApp(ctx, "com.whatsapp.w4b")) return
    android.widget.Toast.makeText(ctx, L.t("واتساب غير مثبّت على هذا الهاتف.", "واتساب مش متسطّب على الموبايل ده.", "WhatsApp is not installed on this phone."), android.widget.Toast.LENGTH_LONG).show()
}

internal fun openApp(ctx: Context, pkg: String): Boolean {
    val i = ctx.packageManager.getLaunchIntentForPackage(pkg) ?: return false
    return try { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true } catch (e: Exception) { false }
}

private fun Context.activity(): Activity? { var c: Context? = this; while (c is ContextWrapper) { if (c is Activity) return c; c = c.baseContext }; return null }

private val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)

/** Scrolling page body under a top bar, used by all the screens below. */
@Composable
internal fun Page(title: String, back: Screen = App.back, extra: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Backdrop {
        TopBar(title, { App.screen = back }, extra)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            content()
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun Intro(text: String) = Text(text, color = C.Text2, fontSize = 14.sp)

@Composable
private fun Busy(text: String) = Row(verticalAlignment = Alignment.CenterVertically) {
    CircularProgressIndicator(Modifier.size(18.dp), color = C.Teal, strokeWidth = 2.dp)
    Spacer(Modifier.width(10.dp))
    Text(text, color = C.Muted, fontSize = 13.sp)
}

/** A numbered step card. */
@Composable
private fun Step(n: Int, title: String, body: String, action: (@Composable ColumnScope.() -> Unit)? = null) {
    HCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.Top) {
            Text(n.toString(), color = C.Gold, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.width(30.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = C.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(codes(body), color = C.Text2, fontSize = 13.sp)
                action?.invoke(this)
            }
        }
    }
}

// ------------------------------------------------------------------ 1. BANK APPS
@Composable
fun BankAppsScreen() {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { App.loadBankApps() }
    val list = App.bankApps
    Page(L.t("تطبيقات البنوك والمحافظ", "تطبيقات البنوك والمحافظ", "Bank and wallet apps")) {
        Intro(L.t("يتحقق Horus Shield من أن تطبيقات البنوك والمحافظ المصرية وواتساب على هاتفك هي النسخ الرسمية: من أين ثُبّتت، وهل تغيّر توقيعها منذ آخر مرة.",
            "Horus Shield بيتأكد إن تطبيقات البنوك والمحافظ المصرية وواتساب اللي على موبايلك هي النسخ الرسمية: اتسطبت منين، وتوقيعها اتغيّر من آخر مرة ولا لأ.",
            "Horus Shield checks that the Egyptian bank and wallet apps and WhatsApp on your phone are the official versions: where they were installed from, and whether their signature changed since last time."))
        when {
            list == null -> Busy(L.t("جارٍ القراءة...", "بيقرا...", "Reading..."))
            list.isEmpty() -> Panel { Text(L.t("لا يوجد على الهاتف أي تطبيق بنك أو محفظة من القائمة.", "مفيش على الموبايل أي تطبيق بنك أو محفظة من القايمة.", "None of the listed bank or wallet apps is on this phone."), color = C.Text2, fontSize = 14.sp) }
            else -> HCard(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 14.dp, vertical = 2.dp)) {
                list.forEachIndexed { i, f ->
                    val (txt, col) = when (f.status) {
                        EgApps.Status.STORE -> L.t("رسمي · من المتجر", "رسمي · من المتجر", "Official · from the store") to C.Safe
                        EgApps.Status.OUTSIDE -> L.t("من خارج المتجر · لا يمكن التأكد منه", "من برّه المتجر · مش هنقدر نتأكد منه", "From outside a store · cannot be confirmed") to C.Warn
                        EgApps.Status.SIG_CHANGED -> L.t("التوقيع تغيّر · ليس النسخة الرسمية", "التوقيع اتغيّر · مش النسخة الرسمية", "Signature changed · not the official copy") to C.Danger
                    }
                    ListRow(f.brand, "${f.app.label} · $txt", subColor = col, last = i == list.lastIndex,
                        onClick = if (f.status == EgApps.Status.STORE) null else ({ Actions.open(ctx, Fix.APP_SETTINGS, f.app.pkg) })) {
                        Dot(col)
                    }
                }
            }
        }
        val watchers = App.bankWatchers
        if (list != null) {
            SectionTitle(L.t("تطبيقات تستطيع مراقبة تطبيق البنك", "تطبيقات تقدر تراقب تطبيق البنك", "Apps that can watch your bank app"))
            if (watchers.isEmpty()) Panel {
                Text(L.t("لا يوجد تطبيق يستطيع قراءة الشاشة أو الإشعارات أو الظهور فوق تطبيق البنك.", "مفيش تطبيق يقدر يقرا الشاشة أو الإشعارات أو يظهر فوق تطبيق البنك.", "No app can read the screen or notifications, or draw over your bank app."), color = C.Safe, fontSize = 14.sp)
            } else {
                Text(L.t("هذه التطبيقات تستطيع رؤية ما يحدث داخل تطبيق البنك أو قراءة رموز OTP. هذا طبيعي لبعض التطبيقات المعروفة، لكن أي تطبيق لا تعرفه هنا خطر على حسابك.",
                    "التطبيقات دي تقدر تشوف اللي بيحصل جوه تطبيق البنك أو تقرا أكواد OTP. ده طبيعي لبعض التطبيقات المعروفة، بس أي تطبيق مش عارفه هنا خطر على حسابك.",
                    "These apps can see what happens inside your bank app or read OTP codes. That is normal for some well-known apps, but any app here that you do not know is a risk to your account."), color = C.Text2, fontSize = 13.sp)
                HCard(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 14.dp, vertical = 2.dp)) {
                    watchers.forEachIndexed { i, w ->
                        val col = if (w.outside) C.Danger else C.Warn
                        val src = if (w.outside) L.t("من خارج المتجر · ", "من برّه المتجر · ", "Outside a store · ") else ""
                        ListRow(w.app.label, src + w.powers.joinToString(" · "), subColor = col, last = i == watchers.lastIndex,
                            onClick = { Actions.open(ctx, Fix.APP_SETTINGS, w.app.pkg) }) { Dot(col) }
                    }
                }
            }
        }
        Text(L.t("يتعرّف أيضًا على التطبيقات المزيفة التي تحمل أسماء هذه البنوك بالعربي أو بالإنجليزي، حتى لو كُتب الاسم بحروف متشابهة أو بخطأ إملائي. وتظهر نتيجتها في الفحص.", "وكمان بيكشف التطبيقات المزيفة اللي شايلة أسماء البنوك دي بالعربي أو بالإنجليزي، حتى لو الاسم مكتوب بحروف شبهها أو بغلطة. ونتيجتها بتظهر في الفحص.",
            "It also spots fake apps that carry these banks' names in Arabic or English, even when the name uses look-alike letters or a typo. Those show up in the scan."), color = C.Muted, fontSize = 13.sp)
        Primary(L.t("فحص الجهاز", "افحص الجهاز", "Scan the phone"), { App.startScan(deep = true) })
        SectionTitle(L.t("التطبيقات التي يعرفها", "التطبيقات اللي يعرفها", "Apps it knows"))
        Text(EgApps.brands.joinToString(" · ") { L.t(it.nameAr, it.nameAr, it.name) } + " · WhatsApp", color = C.Muted, fontSize = 13.sp)
        val stored = list.orEmpty().filter { it.status == EgApps.Status.STORE && it.app.certSha1.isNotEmpty() }
        if (stored.isNotEmpty()) {
            SectionTitle(L.t("بصمات التوقيع (للمراجعة)", "بصمات التوقيع (للمراجعة)", "Signing fingerprints (for review)"))
            stored.forEach { f -> Text("${f.app.pkg}\nSHA-1 ${f.app.certSha1.first()}", color = C.Dim, fontSize = 11.sp, style = Ltr) }
        }
    }
}

// ------------------------------------------------------------------ 2. REPAIR CHECK
@Composable
fun RepairScreen() {
    val changes = App.repairChanges
    Page(L.t("قبل الصيانة وبعدها", "قبل التصليح وبعده", "Before and after repair")) {
        Intro(L.t("قبل أن تسلّم هاتفك لمحل صيانة، احفظ حالته. وعندما تستلمه، قارن لتعرف بالضبط ما الذي تغيّر: تطبيقات جديدة أو مخفية، أو صلاحيات، أو إعدادات، أو نظام أُعيد تثبيته.",
            "قبل ما تسلّم موبايلك لمحل تصليح، احفظ حالته. ولما تستلمه، قارن وهتعرف بالظبط إيه اللي اتغيّر: تطبيقات جديدة أو مخفية، صلاحيات، إعدادات، أو سوفت وير اتعاد تسطيبه.",
            "Before you hand your phone in for repair, save its state. When you get it back, compare to see exactly what changed: new or hidden apps, permissions, settings, or a reinstalled system."))
        if (App.repairBusy) Busy(L.t("جارٍ قراءة الهاتف...", "بيقرا الموبايل...", "Reading the phone..."))
        if (App.repairSavedAt == 0L) {
            HCard(Modifier.fillMaxWidth()) {
                Text(L.t("الأفضل أولًا: وضع الصيانة", "الأحسن الأول: وضع الصيانة", "Best first: maintenance mode"), color = C.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(L.t("بعض الهواتف فيها وضع يخفي صورك وتطبيقاتك عن الفني: ابحث في الإعدادات عن Maintenance mode في سامسونج أو Repair mode في بيكسل. إن وُجد فشغّله قبل التسليم.",
                    "فيه موبايلات فيها وضع بيخبي صورك وتطبيقاتك عن الفني: دوّر في الإعدادات على Maintenance mode في سامسونج أو Repair mode في بيكسل. لو لقيته شغّله قبل التسليم.",
                    "Some phones have a mode that hides your photos and apps from the technician: search Settings for Maintenance mode on Samsung or Repair mode on Pixel. If it is there, turn it on before you hand the phone in."), color = C.Text2, fontSize = 13.sp)
            }
            Step(1, L.t("قبل تسليم الهاتف", "قبل ما تسلّم الموبايل", "Before you hand it in"), L.t("اضغط حفظ. تبقى الحالة على هاتفك فقط.", "دوس حفظ. الحالة بتتحفظ على موبايلك بس.", "Tap Save. The state stays on your phone only."))
            Step(2, L.t("بعد الاستلام", "بعد ما تستلمه", "When you get it back"), L.t("افتح هذه الشاشة واضغط قارن قبل أن تُدخل أي كلمة مرور.", "افتح الشاشة دي ودوس قارن قبل ما تكتب أي باسورد.", "Open this screen and tap Compare before you type any password."))
            Primary(L.t("احفظ حالة الهاتف الآن", "احفظ حالة الموبايل دلوقتي", "Save the phone's state now"), { App.repairSave() }, enabled = !App.repairBusy)
        } else {
            Panel {
                Text(L.t("حُفظت الحالة", "الحالة متحفظة", "State saved"), color = C.Safe, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(stamp.format(Date(App.repairSavedAt)), color = C.Muted, fontSize = 13.sp)
            }
            Primary(L.t("قارن الآن", "قارن دلوقتي", "Compare now"), { App.repairCompare() }, enabled = !App.repairBusy)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Secondary(L.t("احفظ حالة جديدة", "احفظ حالة جديدة", "Save a new state"), { App.repairSave() }, Modifier.weight(1f), enabled = !App.repairBusy)
                Secondary(L.t("احذف الحالة", "امسح الحالة", "Delete the state"), { App.repairClear() }, Modifier.weight(1f), enabled = !App.repairBusy)
            }
        }
        if (changes != null && !App.repairBusy) {
            val serious = changes.count { it.sev == Sev.CRIT || it.sev == Sev.HIGH }
            AccentPanel(if (serious > 0) C.Danger else if (changes.isEmpty()) C.Safe else C.Warn) {
                Text(when {
                    changes.isEmpty() -> L.t("لم يتغير شيء", "مفيش حاجة اتغيّرت", "Nothing changed")
                    serious > 0 -> L.t("$serious تغييرات تحتاج انتباهك", "$serious تغييرات محتاجة انتباهك", "$serious changes need your attention")
                    else -> L.t("تغييرات بسيطة فقط", "تغييرات بسيطة بس", "Only minor changes")
                }, color = if (serious > 0) C.Danger else if (changes.isEmpty()) C.Safe else C.Warn, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                if (serious > 0) Text(L.t("لا تُدخل كلمات المرور أو بيانات البنك قبل حذف ما لا تعرفه. وإن وجدت تطبيقًا مخفيًا جديدًا، فشغّل فحصًا كاملًا.", "متكتبش باسوردات أو بيانات بنك قبل ما تمسح اللي مش عارفه. ولو لقيت تطبيق مخفي جديد، اعمل فحص كامل.",
                    "Do not type passwords or bank details until you remove what you do not recognise. If there is a new hidden app, run a full scan."), color = C.Text2, fontSize = 13.sp)
            }
            val ctx = LocalContext.current
            changes.forEach { c ->
                HCard(Modifier.fillMaxWidth(), onClick = c.pkg?.let { p -> { Actions.open(ctx, Fix.APP_SETTINGS, p) } }) {
                    Row(verticalAlignment = Alignment.Top) {
                        Dot(sevColor(c.sev)); Spacer(Modifier.width(10.dp))
                        Text(c.text, color = C.Text, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    }
                }
            }
            if (serious > 0) Primary(L.t("فحص كامل", "فحص كامل", "Full scan"), { App.startScan(deep = true) })
        }
        if (App.repairSavedAt > 0L) WitnessSection()
    }
}

/** The repair witness: which apps were opened while the phone was away (RepairWatch). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WitnessSection() {
    val ctx = LocalContext.current
    val r = App.repairSeen
    var back by remember { mutableStateOf(-1) }
    var chosenAt by remember { mutableStateOf(0L) }
    SectionTitle(L.t("شاهد الصيانة", "شاهد الصيانة", "Repair witness"))
    Intro(L.t("ماذا فُتح على هاتفك وهو بعيد عنك؟ يقرأ هذا من سجل الاستخدام في أندرويد. يعرف أن التطبيق فُتح ومتى، ولا يعرف ماذا شوهد أو نُسخ.",
        "إيه اللي اتفتح على موبايلك وهو بعيد عنك؟ بيقرا ده من سجل الاستخدام في أندرويد. بيعرف إن التطبيق اتفتح وإمتى، ومش بيعرف إيه اللي اتشاف أو اتنسخ.",
        "What was opened on your phone while it was away? This reads Android's own usage log. It knows an app was opened and when, not what was seen or copied."))
    if (!App.usageAccess) {
        Primary(L.t("اسمح بـ Usage access", "اسمح بـ Usage access", "Allow Usage access"), { com.horusict.shield.DeepScan.openUsageAccess(ctx) })
        return
    }
    Text(L.t("متى استلمت الهاتف؟", "استلمت الموبايل إمتى؟", "When did you get the phone back?"), color = C.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(0 to L.t("الآن", "دلوقتي", "Just now"), 1 to L.t("قبل ساعة", "من ساعة", "1 hour ago"), 3 to L.t("قبل 3 ساعات", "من 3 ساعات", "3 hours ago"),
            8 to L.t("قبل 8 ساعات", "من 8 ساعات", "8 hours ago"), 24 to L.t("أمس", "امبارح", "Yesterday")).forEach { (h, t) ->
            Choice(t, back == h) {
                back = h
                chosenAt = System.currentTimeMillis() - h * 3600_000L
                if (App.repairSavedAt > 0L && chosenAt > App.repairSavedAt) App.repairLook(chosenAt)
            }
        }
    }
    if (back < 0) return
    if (App.repairSavedAt <= 0L || chosenAt <= App.repairSavedAt) {
        Text(L.t("هذا الوقت قبل حفظ الحالة. اختر وقتًا بعده.", "الوقت ده قبل ما تحفظ الحالة. اختار وقت بعده.", "That is before the state was saved. Pick a later time."), color = C.Muted, fontSize = 13.sp)
        return
    }
    if (r == null || r.to != chosenAt) {
        Text(L.t("جارٍ قراءة سجل الاستخدام...", "جاري قراءة سجل الاستخدام...", "Reading the usage log..."), color = C.Muted, fontSize = 13.sp)
        return
    }
    val time = remember { java.text.SimpleDateFormat("dd/MM  HH:mm", java.util.Locale.US) }
    val counts = buildString {
        if (android.os.Build.VERSION.SDK_INT >= 28) append(L.t(" فتح القفل: ${r.unlocks}", " فتح القفل: ${r.unlocks}", " Unlocks: ${r.unlocks}"))
        if (android.os.Build.VERSION.SDK_INT >= 29) append(L.t("، إعادة التشغيل: ${r.restarts}", "، إعادة التشغيل: ${r.restarts}", ", restarts: ${r.restarts}"))
        if (isNotEmpty()) append(".")
    }
    AccentPanel(if (r.private.isNotEmpty()) C.Warn else C.Muted) {
        Text(when {
            r.private.isNotEmpty() -> L.t("فُتحت تطبيقات فيها بياناتك الخاصة: ${r.private.size}", "اتفتحت تطبيقات فيها حاجاتك الخاصة: ${r.private.size}", "Apps holding your private data were opened: ${r.private.size}")
            r.gap -> L.t("السجل ناقص: لا يمكن الحكم", "السجل ناقص: مينفعش نحكم", "The log is incomplete: it cannot tell")
            else -> L.t("لم يظهر في السجل فتح تطبيق فيه بيانات خاصة", "مظهرش في السجل إن تطبيق فيه حاجات خاصة اتفتح", "The log shows no app with private data being opened")
        }, color = C.Text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Text(L.t("من ${time.format(Date(r.from))} إلى ${time.format(Date(r.to))}.", "من ${time.format(Date(r.from))} لـ ${time.format(Date(r.to))}.",
            "From ${time.format(Date(r.from))} to ${time.format(Date(r.to))}.") + counts, color = C.Text2, fontSize = 13.sp)
        if (r.gap) Text(L.t("لا يتذكر الهاتف شيئًا في أول هذه المدة: ربما كان مغلقًا، أو أن أندرويد حذف السجل القديم.", "الموبايل مش فاكر حاجة في أول المدة دي: ممكن كان مقفول، أو أندرويد مسح السجل القديم.",
            "The phone remembers nothing from the start of this period: it may have been off, or Android deleted the older log."), color = C.Text2, fontSize = 13.sp)
        if (r.private.isNotEmpty()) Text(L.t("فتح التطبيق ليس دليلًا على نسخ شيء، وقد تكون أنت من فتحه قبل التسليم: راجع الأوقات. واسأل المحل عن السبب.", "إن التطبيق اتفتح مش دليل إن حاجة اتنسخت، وممكن تكون إنت اللي فتحته قبل التسليم: بص على الأوقات. واسأل المحل عن السبب.",
            "An app being opened is not proof that anything was copied, and it may have been you before handing it in: check the times. Ask the shop why."), color = C.Text2, fontSize = 13.sp)
    }
    r.apps.take(20).forEach { a ->
        HCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.Top) {
                Dot(if (a.what.private) C.Warn else C.Muted); Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(com.horusict.shield.Guard.labelOf(ctx, a.pkg) + "  ·  " + com.horusict.shield.RepairWatch.name(a.what), color = C.Text, fontSize = 14.sp, fontWeight = if (a.what.private) FontWeight.SemiBold else FontWeight.Normal)
                    val m = a.ms / 60_000L
                    val dur = when {
                        a.unclosed && m < 1 -> L.t("ظل مفتوحًا أو بلا إغلاق مسجّل", "فضل مفتوح أو مفيش قفل متسجل", "still open or no close logged")
                        m < 1 -> L.t("أقل من دقيقة", "أقل من دقيقة", "under a minute")
                        else -> L.t("$m دقيقة", "$m دقيقة", "$m min")
                    }
                    Text(time.format(Date(a.first)) + (if (a.last - a.first > 60_000L) " ← " + time.format(Date(a.last)) else "") + "  ·  " + dur + "  ·  ×${a.times}", color = C.Muted, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun Tick(on: Boolean, onClick: () -> Unit) = ActionText(if (on) L.t("✓ تم", "✓ تمام", "✓ Done") else L.t("علّم أنه تم", "علّم إنه اتعمل", "Mark as done"), if (on) C.Safe else C.GoldLight, onClick)

// ------------------------------------------------------------------ 3. WHATSAPP AND CALLS
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WhatsAppScreen() {
    val ctx = LocalContext.current
    var done by remember { mutableStateOf((Prefs.str("waDone") ?: "").split(',').filter { it.isNotEmpty() }.toSet()) }
    fun tick(k: String) { done = if (k in done) done - k else done + k; Prefs.put("waDone", done.joinToString(",")) }
    Page(L.t("واتساب والمكالمات", "واتساب والمكالمات", "WhatsApp and calls")) {
        Intro(L.t("أشهر طريقة لسرقة واتساب في مصر: يحوّل المحتال مكالماتك إلى رقمه، ثم يطلب رمز واتساب بمكالمة صوتية فيصله هو. هذه الخطوات تكشف ذلك وتمنعه.",
            "أشهر طريقة لسرقة واتساب في مصر: النصاب بيحوّل مكالماتك على رقمه، وبعدين يطلب كود واتساب بمكالمة صوتية فيوصله هو. الخطوات دي بتكشف ده وبتمنعه.",
            "The most common way WhatsApp accounts are stolen: the scammer forwards your calls to their number, then asks WhatsApp to send your code by voice call, which reaches them. These steps find and stop that."))
        SectionTitle(L.t("تحويل المكالمات", "تحويل المكالمات", "Call forwarding"))
        Step(1, L.t("افحص التحويل", "اكشف التحويل", "Check forwarding"),
            L.t("يفتح الاتصال بالرمز *#21#، فاضغط اتصال. يجب أن يكون الرد أن التحويل غير مفعّل. ثم جرّب *#67# و*#61# و*#62# (عند الانشغال، عدم الرد، عدم الوصول).", "هيفتح الاتصال بالكود *#21#، دوس اتصال. لازم الرد يقول إن التحويل مش مفعّل. وبعدين جرّب *#67# و*#61# و*#62# (لما تكون مشغول، أو مبتردّش، أو مقفول).",
                "Opens the dialer with *#21#: press call. The answer should say forwarding is not active. Then try *#67#, *#61# and *#62# (when busy, unanswered, unreachable).")) {
            // wraps: four codes do not fit one line on a small phone
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                listOf("*#21#", "*#67#", "*#61#", "*#62#").forEach { c -> Choice(codes(c), false) { dial(ctx, c) } }
            }
        }
        Step(2, L.t("ألغِ أي تحويل", "الغِ أي تحويل", "Cancel all forwarding"), L.t("إن وجدت تحويلًا لم تضبطه أنت، فاتصل بالرمز ##002# لإلغاء كل أنواع التحويل.", "لو لقيت تحويل إنت مش عامله، اتصل بالكود ##002# يلغي كل أنواع التحويل.", "If you find forwarding you did not set, dial ##002# to cancel every kind of forwarding.")) {
            Choice(codes("##002#"), false) { dial(ctx, "##002#") }
        }
        SectionTitle("WhatsApp")
        Step(3, L.t("الأجهزة المرتبطة", "الأجهزة المربوطة", "Linked devices"),
            L.t("واتساب › الإعدادات › الأجهزة المرتبطة. إن رأيت جهازًا أو متصفحًا لا تعرفه، فاضغط عليه ثم سجّل الخروج. هذه أسهل طريقة لقراءة رسائلك من كمبيوتر آخر.", "واتساب › الإعدادات › الأجهزة المربوطة. لو شفت جهاز أو متصفح مش عارفه، دوس عليه واعمل تسجيل خروج. دي أسهل طريقة حد يقرا رسايلك من كمبيوتر تاني.",
                "WhatsApp › Settings › Linked devices. If you see a device or browser you do not know, tap it and log out. It is the easiest way for someone to read your messages from another computer.")) {
            Row { ActionText(L.t("افتح واتساب", "افتح واتساب", "Open WhatsApp")) { openWhatsApp(ctx) }; Spacer(Modifier.width(12.dp)); Tick("linked" in done) { tick("linked") } }
        }
        Step(4, L.t("التحقق بخطوتين", "التحقق بخطوتين", "Two-step verification"),
            L.t("واتساب › الإعدادات › الحساب › التحقق بخطوتين. ضع رقمًا سريًا من 6 أرقام وبريدًا إلكترونيًا. فحتى لو حصل أحد على الرمز، لن يستطيع الدخول دون هذا الرقم.", "واتساب › الإعدادات › الحساب › التحقق بخطوتين. حط رقم سري من 6 أرقام وإيميل. حتى لو حد خد الكود، مش هيعرف يدخل من غير الرقم ده.",
                "WhatsApp › Settings › Account › Two-step verification. Set a 6-digit PIN and an email. Even if someone gets your code, they cannot get in without it.")) { Tick("2fa" in done) { tick("2fa") } }
        Step(5, L.t("لا تعطِ الرمز لأحد", "متدّيش الكود لحد", "Never share the code"),
            L.t("لا يطلب واتساب ولا البنك ولا شركة الاتصالات رمز التحقق منك أبدًا. ومن يطلبه، حتى لو كان صديقًا، فهو غالبًا حساب مسروق.", "لا واتساب ولا البنك ولا شركة المحمول بيطلبوا منك كود التحقق أبدًا. اللي يطلبه، حتى لو صاحبك، غالبًا حسابه متسرق.",
                "WhatsApp, banks and phone companies never ask you for the code. Anyone who does, even a friend, is usually a stolen account.")) { Tick("code" in done) { tick("code") } }
        Step(6, L.t("نسخة واتساب الرسمية", "نسخة واتساب الرسمية", "The official WhatsApp"),
            L.t("النسخ المعدّلة مثل GB وواتساب بلس خطر على حسابك. يكشفها الفحص، وتظهر حالتها في شاشة تطبيقات البنوك والمحافظ.", "النسخ المعدّلة زي GB وواتساب بلس خطر على حسابك. الفحص بيكشفها، وحالتها بتظهر في شاشة تطبيقات البنوك والمحافظ.",
                "Modified builds such as GB and WhatsApp Plus put your account at risk. The scan finds them, and their status shows on the Bank and wallet apps screen.")) {
            ActionText(L.t("تطبيقات البنوك والمحافظ", "تطبيقات البنوك والمحافظ", "Bank and wallet apps")) { App.go(Screen.BANKAPPS) }
        }
        Text(L.t("رموز التحويل معيارية وتعمل على فودافون وأورنج واتصالات (e&) ووي. وإن لم يرد الرمز، فاتصل بخدمة عملاء شركتك.", "أكواد التحويل معيارية وبتشتغل على فودافون وأورنج واتصالات (e&) ووي. لو الكود مردّش، كلّم خدمة عملاء شركتك.",
            "The forwarding codes are standard and work on Vodafone, Orange, e& and WE. If a code does not answer, call your operator."), color = C.Muted, fontSize = 12.sp)
    }
}

// ------------------------------------------------------------------ 4. TRACKERS
@Composable
fun TrackersScreen() {
    val ctx = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r -> if (r.values.all { it }) Trackers.start(ctx) else Trackers.problem = "perm" }
    DisposableEffect(Unit) { onDispose { Trackers.stop(ctx) } }
    remember { MyTrackers.load() }
    var forgot by remember { mutableStateOf(false) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Trackers.scanning) { while (Trackers.scanning) { now = System.currentTimeMillis(); delay(1000) } }
    Page(L.t("أجهزة التتبع بالبلوتوث", "أجهزة التتبع بالبلوتوث", "Bluetooth trackers")) {
        Intro(L.t("يبحث عن أجهزة التتبع الصغيرة القريبة منك، مثل AirTag أو SmartTag أو Tile، والتي قد تُخفى في حقيبة أو سيارة لمعرفة مكانك. يستمع فقط، ولا يتصل بأي جهاز.",
            "بيدوّر على أجهزة التتبع الصغيرة اللي جنبك، زي AirTag أو SmartTag أو Tile، اللي ممكن تتخبّى في شنطة أو عربية علشان حد يعرف مكانك. بيسمع بس، ومش بيتصل بأي جهاز.",
            "Looks for small trackers near you, such as AirTag, Samsung SmartTag and Tile, that can be hidden in a bag or car to follow where you go. It only listens and never connects to anything."))
        if (Trackers.scanning) {
            Busy(L.t("يبحث الآن... تحرّك ببطء حول حقيبتك أو سيارتك", "بيدوّر دلوقتي... اتحرك براحة حوالين شنطتك أو عربيتك", "Searching... move slowly around your bag or car") + "  ·  ${((now - Trackers.startedAt) / 1000).coerceAtLeast(0)}s")
            Secondary(L.t("إيقاف", "وقّف", "Stop"), { Trackers.stop(ctx) }, Modifier.fillMaxWidth())
        } else Primary(L.t("ابدأ البحث", "ابدأ الدوّير", "Start searching"), {
            if (Trackers.hasPermissions(ctx)) Trackers.start(ctx) else launcher.launch(Trackers.permissions())
        })
        Trackers.problem?.let { p ->
            AccentPanel(C.Warn) {
                Text(when (p) {
                    "nobt" -> L.t("هذا الهاتف لا يدعم Bluetooth Low Energy.", "الموبايل ده مش بيدعم Bluetooth Low Energy.", "This phone does not support Bluetooth Low Energy.")
                    "off" -> L.t("شغّل البلوتوث ثم اضغط ابدأ البحث.", "شغّل البلوتوث ودوس ابدأ الدوّير.", "Turn on Bluetooth, then tap Start searching.")
                    "location" -> L.t("شغّل خدمة الموقع. يشترطها أندرويد للبحث عن أجهزة البلوتوث، ولا يحفظ Horus Shield إلا مكانًا تقريبيًا على الهاتف لمدة 24 ساعة.", "شغّل الموقع (Location). أندرويد بيطلبه للدوّير على أجهزة البلوتوث، وHorus Shield بيحفظ مكان تقريبي بس على الموبايل لمدة 24 ساعة.", "Turn on Location. Android requires it to search for Bluetooth devices; Horus Shield keeps only a rough place, on the phone, for 24 hours.")
                    "perm" -> L.t("يلزم إذن الأجهزة القريبة والموقع. يشترطهما أندرويد للبحث، ولا يُرسل موقعك إلى أي جهة.", "محتاج إذن الأجهزة القريبة والموقع. أندرويد بيطلبهم للدوّير، وموقعك مش بيتبعت لأي حد.", "Nearby devices and location permission are needed. Android requires them to search; your location is never sent anywhere.")
                    else -> L.t("تعذّر بدء البحث. أوقف البلوتوث وشغّله ثم حاول مرة أخرى.", "مقدرناش نبدأ الدوّير. اقفل البلوتوث وافتحه وجرّب تاني.", "Could not start searching. Turn Bluetooth off and on, then try again.")
                }, color = C.Text, fontSize = 14.sp)
            }
        }
        TrackerAlertsPanel()
        // "moving with you" needs the same tracker at different places over time, never a single scan
        val blips = remember(Trackers.seen.toList(), Trackers.scanning, MyTrackers.owned, MyTrackers.marks, forgot) {
            val log = Trackers.log(); val days = Trackers.loadDays(); val at = System.currentTimeMillis()
            Trackers.seen.map { s ->
                val places = Trackers.placesSeen(s, log); val pt = Trackers.pattern(s, log); val mv = pt == MyTrackers.Pattern.WITH_YOU
                val has = MyTrackers.hasKind(s.kind, s.apple, MyTrackers.owned); val mine = MyTrackers.isMine(s, MyTrackers.marks, at)
                val sc = MyTrackers.adjust(Trackers.score(s, places, mv), s.sep, has, pt, mine)
                Blip(s, sc, Trackers.level(sc), Trackers.zone(s), Trackers.meters(s), places, mv, mine, has, pt, days[Trackers.typeOf(s)]?.size ?: 0)
            }.sortedByDescending { it.score }
        }
        var picked by remember { mutableStateOf<Int?>(null) }
        var checking by remember { mutableStateOf<String?>(null) }
        if (blips.any { it.moving && !it.mine }) AccentPanel(C.Danger) {
            Text(L.t("جهاز تتبع غير معروف قد يكون يتحرك معك", "جهاز تتبع مش معروف ممكن يكون بيتحرك معاك", "Unknown tracker may be moving with you"), color = C.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(L.t("ظهر الجهاز نفسه قريبًا منك في أماكن مختلفة خلال اليوم. فتّش حقيبتك وملابسك وسيارتك.", "نفس الجهاز ظهر جنبك في أماكن مختلفة النهارده. فتّش شنطتك وهدومك وعربيتك.", "The same tracker was near you at different places today. Check your bag, clothes and car."), color = C.Text2, fontSize = 13.sp)
        }
        if (Trackers.scanning || blips.isNotEmpty()) {
            TrackerRadar(blips, Trackers.scanning, picked) { picked = it }
            val sel = blips.firstOrNull { it.s.id == picked }
            val chk = checking
            if (chk != null) OwnCheckCard(chk) { checking = null }
            else if (sel != null) BlipCard(sel) { checking = it }
            else if (blips.isNotEmpty()) Text(L.t("اضغط على أي نقطة لتعرف تفاصيلها. المسافة تقريبية، والاتجاه على الرادار ليس الاتجاه الحقيقي.", "دوس على أي نقطة تعرف تفاصيلها. المسافة تقريبية، والاتجاه على الرادار مش الاتجاه الحقيقي.", "Tap a dot for details. Distance is rough, and the direction on the radar is not the real direction."), color = C.Muted, fontSize = 12.sp)
        }
        if (blips.isNotEmpty()) {
            SectionTitle(L.t("أجهزة قريبة (${blips.size})", "أجهزة قريبة (${blips.size})", "Nearby trackers (${blips.size})"))
            blips.forEach { b ->
                val s = b.s
                HCard(Modifier.fillMaxWidth(), border = if (b.level > 0) levelColor(b.level).copy(alpha = if (b.level == 2) 1f else 0.7f) else null, onClick = { picked = s.id }) {
                    Text(Trackers.label(s), color = C.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text(if (b.mine) L.t("قلت إنه لك", "قلت إنه بتاعك", "You said it is yours") else Trackers.levelName(b.level) + "  ·  ${b.score}/100", color = levelColor(b.level), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text(Trackers.zoneName(b.zone) + "  ·  ${s.rssi} dBm", color = if (b.zone <= 1) C.Warn else C.Muted, fontSize = 13.sp)
                    Text(L.t("ظاهر منذ ${(s.last - s.first) / 60_000L} دقيقة", "ظاهر من ${(s.last - s.first) / 60_000L} دقيقة", "Seen for ${(s.last - s.first) / 60_000L} min") + "  ·  " + s.addr, color = C.Dim, fontSize = 12.sp, style = Ltr)
                }
            }
        } else if (!Trackers.scanning && Trackers.startedAt > 0 && Trackers.problem == null) {
            AccentPanel(C.Safe) { Text(L.t("لم يُعثر على أي جهاز تتبع قريب.", "ملقيناش أي جهاز تتبع قريب.", "No trackers found nearby."), color = C.Safe, fontSize = 15.sp, fontWeight = FontWeight.Bold) }
        }
        // below what was found: a warning must be the first thing on the screen
        TrackerWatchCard()
        MyDevicesCard()
        SectionTitle(L.t("كيف تقرأ النتيجة", "تقرا النتيجة إزاي", "How to read the result"))
        Text(L.t("بحث واحد يوضح ما هو قريب منك الآن فقط. ابحث مرة أخرى بعد أن تنتقل إلى مكان آخر: إن ظهر الجهاز نفسه في أكثر من مكان، فسيخبرك Horus Shield أنه قد يتحرك معك. لذلك يحفظ الهاتف مكانًا تقريبيًا (نحو 100 متر) لكل جهاز تتبع ولكل بحث، على الهاتف فقط ولمدة 24 ساعة، ولا يُرسل إلى أي جهة.",
            "دوّير واحد بيقولك اللي قريب منك دلوقتي بس. دوّر تاني بعد ما تروح مكان تاني: لو نفس الجهاز ظهر في أكتر من مكان، Horus Shield هيقولك إنه ممكن يكون بيتحرك معاك. علشان كده الموبايل بيحفظ مكان تقريبي (حوالي 100 متر) لكل جهاز تتبع ولكل دوّير، على الموبايل بس ولمدة 24 ساعة، ومش بيتبعت لأي حد.",
            "One search only shows what is near you now. Search again after you move somewhere else: if the same tracker shows up in more than one place, Horus Shield tells you it may be moving with you. For that the phone keeps a rough place (about 100 m) for each tracker and each search, on the phone only and for 24 hours, and never sends it anywhere."), color = C.Text2, fontSize = 13.sp)
        Text(L.t("تغيّر معظم أجهزة التتبع هويتها مرة في اليوم على الأقل، لذلك قد يسألك Horus Shield عن جهازك من جديد.", "معظم أجهزة التتبع بتغيّر هويتها مرة في اليوم على الأقل، علشان كده ممكن Horus Shield يسألك عن جهازك تاني.",
            "Most trackers change their identity at least once a day, so Horus Shield may ask about your own device again."), color = C.Text2, fontSize = 13.sp)
        ActionText(L.t("امسح الأماكن المحفوظة", "امسح الأماكن المتحفظة", "Clear saved places"), C.Muted) { Trackers.forget(); forgot = true }
        if (forgot) Text(L.t("مُسحت الأماكن المحفوظة.", "اتمسحت الأماكن المتحفظة.", "Saved places were cleared."), color = C.Safe, fontSize = 13.sp)
        Text(L.t("ظهور جهاز من شبكة Apple Find My طبيعي إن كان بجانبك شخص لديه آيفون أو سماعات AirPods. لكن إن ظهر الجهاز نفسه وبقي قريبًا جدًا منك في أماكن مختلفة، أو بقي معك بعد ابتعادك عن الناس، فابحث في حقيبتك وملابسك وسيارتك: اقترب حتى تصبح الإشارة «قريب جدًا منك».",
            "ظهور جهاز من شبكة Apple Find My طبيعي لو جنبك حد معاه آيفون أو سماعات AirPods. لكن لو نفس الجهاز ظهر وفضل قريب منك جدًا في أماكن مختلفة، أو فضل معاك بعد ما بعدت عن الناس، دوّر في شنطتك وهدومك وعربيتك: قرّب لحد ما الإشارة تبقى «قريب منك جدًا».",
            "An Apple Find My device is normal if someone near you has an iPhone or AirPods. But if the same device stays very close to you in different places, or stays with you after you move away from people, search your bag, clothes and car: move until the signal says \"Very close to you\"."), color = C.Text2, fontSize = 13.sp)
        Text(L.t("إن وجدت جهازًا لا تعرفه، فلا ترمه فورًا إن شعرت بخطر: صوّره، واذهب إلى مكان آمن، واطلب المساعدة.", "لو لقيت جهاز مش بتاعك، متترموش على طول لو حاسس بخطر: صوّره، وروح مكان آمن، واطلب مساعدة.", "If you find one that is not yours and you feel at risk, do not throw it away straight away: photograph it, go somewhere safe, and get help."), color = C.Text2, fontSize = 13.sp)
        ActionText(L.t("مساعدة: أحدهم يراقبني", "مساعدة: حد بيراقبني", "Help: someone is watching me")) { App.go(Screen.HELP) }
    }
}

// ------------------------------------------------------------------ 5. HELP
@Composable
fun HelpScreen() {
    val ctx = LocalContext.current
    Page(L.t("أحدهم يراقبني", "حد بيراقبني", "Someone is watching me"), extra = {
        SmallLink(L.t("خروج سريع", "خروج سريع", "Quick exit"), C.Danger) {
            App.screen = Screen.HOME
            App.forgetReport()
            ScamNote.clear() // what was typed about a scam does not wait for the next person who opens the app
            ctx.activity()?.finishAndRemoveTask()
            try { ctx.startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) { }
        }
    }) {
        AccentPanel(C.Danger) {
            Text(L.t("إن كنت في خطر الآن، فاتصل بالشرطة على 122.", "لو إنت في خطر دلوقتي، كلّم الشرطة على 122.", "If you are in danger right now, call the police on 122."), color = C.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            ActionText(L.t("اتصل 122", "اتصل 122", "Call 122"), C.Danger) { dial(ctx, "122") }
        }
        // calm, after the emergency number: this page is read by someone who may be afraid
        Illustration(R.drawable.illus_help, 110.dp, Modifier.align(Alignment.CenterHorizontally))
        Intro(L.t("هذه الخطوات مكتوبة لمن يشك في أن شخصًا قريبًا منه، كزوج أو قريب أو زميل، يراقب هاتفه. خذ وقتك، ولا تفعل شيئًا يعرّضك للخطر.", "الخطوات دي معمولة لحد شاكك إن شخص قريب منه، زي جوز أو قريب أو زميل، بيراقب موبايله. خد وقتك، ومتعملش حاجة تعرّضك للخطر.",
            "These steps are for anyone who suspects that someone close to them, such as a partner, relative or colleague, is watching their phone. Take your time, and do nothing that puts you at risk."))
        Step(1, L.t("لا تواجه ولا تحذف فورًا", "متواجهش ومتمسحش على طول", "Do not confront or delete straight away"),
            L.t("حذف برنامج التجسس يُعلم من ثبّته، وقد يزيد الخطر عليك. خطّط أولًا، واستخدم جهازًا آخر تثق به للتواصل.", "مسح برنامج التجسس بيعرّف اللي سطّبه، وممكن يزوّد الخطر عليك. خطّط الأول، واستخدم جهاز تاني بتثق فيه للتواصل.",
                "Removing spyware alerts whoever installed it and may raise the risk to you. Plan first, and use another device you trust to reach out."))
        Step(2, L.t("احفظ الدليل", "احفظ الدليل", "Save the evidence"),
            L.t("شغّل فحصًا كاملًا، ثم شارك الملخص مع نفسك على بريد لا يعرفه أحد، أو صوّر الشاشة. يحتوي على اسم البرنامج وتاريخ تثبيته ومصدره.", "اعمل فحص كامل، وبعدين ابعت الملخص لنفسك على إيميل محدش يعرفه، أو صوّر الشاشة. فيه اسم البرنامج وتاريخ تسطيبه ومصدره.",
                "Run a full scan, then share the summary to an email nobody else knows, or take screenshots. It holds the program's name, install date and source.")) {
            val r = App.result
            ActionText(if (r != null) L.t("شارك ملخص آخر فحص", "شارك ملخص آخر فحص", "Share the last scan summary") else L.t("ابدأ فحصًا كاملًا", "ابدأ فحص كامل", "Start a full scan")) {
                if (r != null) Actions.shareText(ctx, Actions.summary(r, App.device)) else App.startScan(deep = true)
            }
        }
        Step(3, L.t("أمّن حساباتك من جهاز آخر", "أمّن حساباتك من جهاز تاني", "Secure your accounts from another device"),
            L.t("غيّر كلمة مرور Google وفيسبوك، وراجع الأجهزة المسجّلة في حسابك، وأوقف مشاركة الموقع في خرائط Google، وفعّل التحقق بخطوتين في واتساب.", "غيّر باسورد Google وفيسبوك، وراجع الأجهزة المتسجلة على حسابك، واقفل مشاركة الموقع في خرائط Google، وفعّل التحقق بخطوتين في واتساب.",
                "Change your Google and Facebook passwords, review the devices signed in to your account, turn off location sharing in Google Maps, and turn on WhatsApp two-step verification.")) {
            ActionText(L.t("أجهزة حساب Google", "أجهزة حساب Google", "Google account devices")) { openUrl(ctx, "https://myaccount.google.com/device-activity") }
            ActionText(L.t("واتساب وتحويل المكالمات", "واتساب وتحويل المكالمات", "WhatsApp and call forwarding")) { App.go(Screen.WHATSAPP) }
        }
        Step(4, L.t("ابحث عن أجهزة تتبع", "دوّر على أجهزة تتبع", "Look for trackers"), L.t("قد يُخفى AirTag أو جهاز تتبع في الحقيبة أو السيارة.", "ممكن يتخبّى AirTag أو جهاز تتبع في الشنطة أو العربية.", "An AirTag or tracker may be hidden in a bag or car.")) {
            ActionText(L.t("ابدأ البحث", "ابدأ الدوّير", "Start searching")) { App.go(Screen.TRACKERS) }
        }
        Step(5, L.t("اطلب المساعدة", "اطلب مساعدة", "Get help"), L.t("هذه الجهات تتلقى البلاغات بسرية:", "الجهات دي بتستقبل البلاغات بسرية:", "These services take reports confidentially:")) {
            val lines = Studio.helplines.ifEmpty {
                listOf(
                    Studio.Helpline("15115", "المجلس القومي للمرأة", "المجلس القومي للمرأة", "National Council for Women"),
                    Studio.Helpline("108", "الإبلاغ عن جرائم الإنترنت", "الإبلاغ عن جرائم الإنترنت", "Report internet crime"),
                    Studio.Helpline("16000", "خط نجدة الطفل (لمن هم دون 18)", "خط نجدة الطفل (لأقل من 18 سنة)", "Child helpline (under 18)"),
                )
            }
            lines.forEach { h -> ActionText(L.t(h.msa, h.eg, h.en) + ": " + h.number) { dial(ctx, h.number) } }
        }
        Step(6, L.t("بعد أن تصبح في أمان", "بعد ما تبقى في أمان", "Once you are safe"),
            L.t("احذف البرنامج، أو أعد ضبط المصنع إن لم تستطع حذفه، ثم غيّر كلمات المرور مرة أخرى.", "امسح البرنامج، أو اعمل Factory reset لو مش عارف تمسحه، وبعدين غيّر الباسوردات تاني.", "Remove the program, or factory reset if you cannot, then change your passwords again."))
        Text(L.t("لا يرسل Horus Shield أي شيء عنك إلى أي جهة. ولتقليل لفت الانتباه، يمكنك إيقاف إشعاراته.", "Horus Shield مش بيبعت أي حاجة عنك لأي حد. ولو عايز تقلّل لفت الانتباه، تقدر تقفل إشعاراته.", "Horus Shield sends nothing about you to anyone. To draw less attention, you can turn off its notifications."), color = C.Muted, fontSize = 12.sp)
        ActionText(L.t("إيقاف إشعارات Horus Shield", "اقفل إشعارات Horus Shield", "Turn off Horus Shield notifications")) {
            try { ctx.startActivity(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, ctx.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) { }
        }
    }
}

// ------------------------------------------------------------------ 6. SCAM REPORTS
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScamReportScreen() {
    val pre = remember { App.reportPrefill }
    var kind by rememberSaveable { mutableStateOf(pre?.first ?: "link") }
    var value by rememberSaveable { mutableStateOf(pre?.second ?: "") }
    var channel by rememberSaveable { mutableStateOf("") }
    var err by remember { mutableStateOf("") }
    // filled in from a link or message check: taken once, and the form says where it came from
    var filled by rememberSaveable { mutableStateOf(pre != null) }
    LaunchedEffect(Unit) { App.reportPrefill = null }
    val mine = remember(App.reportsVersion) { ScamReports.list().reversed() }
    Page(L.t("أبلغ عن احتيال", "بلّغ عن نصب", "Report a scam")) {
        Intro(L.t("وصلك رابط أو رقم احتيال؟ أبلغ عنه. تراجع Horus ICT البلاغات، وتضيف المؤكد منها إلى قاعدة التهديدات فيُحذَّر منها كل المستخدمين.", "جالك لينك أو رقم نصب؟ بلّغ عنه. Horus ICT بتراجع البلاغات، واللي يتأكد بيتضاف لقاعدة التهديدات فكل المستخدمين يتحذّروا منه.",
            "Got a scam link or number? Report it. Horus ICT reviews reports and adds confirmed ones to the threat intel, so every user is warned about them."))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Choice(L.t("رابط", "لينك", "Link"), kind == "link") { kind = "link"; err = "" }
            Choice(L.t("رقم هاتف", "رقم تليفون", "Phone number"), kind == "phone") { kind = "phone"; err = "" }
        }
        OutlinedTextField(
            value = value, onValueChange = { value = it.take(2048); err = "" }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), maxLines = 3,
            placeholder = { Text(if (kind == "link") "https://…" else "01xxxxxxxxx", color = C.Dim, style = Ltr) }, textStyle = Ltr.copy(color = C.Text, fontSize = 15.sp),
            keyboardOptions = KeyboardOptions(keyboardType = if (kind == "link") KeyboardType.Uri else KeyboardType.Phone),
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = C.Gold, unfocusedBorderColor = C.Line, cursorColor = C.Gold, focusedContainerColor = C.Surface, unfocusedContainerColor = C.Surface),
        )
        if (filled && value.isNotBlank()) Row(verticalAlignment = Alignment.CenterVertically) {
            Ico(R.drawable.ic_check_circle, C.Safe, 16.dp); Spacer(Modifier.width(6.dp))
            Text(L.t("كُتب تلقائيًا من نتيجة الفحص", "اتكتب لوحده من نتيجة الفحص", "Filled in from the check result"), color = C.Safe, fontSize = 13.sp)
        }
        Text(L.t("أين وصلك؟ اختر واحدًا", "جالك منين؟ اختار واحدة", "Where did it reach you? Pick one"), color = C.Muted, fontSize = 13.sp)
        val channels = listOf("whatsapp" to "WhatsApp", "sms" to L.t("رسالة SMS", "رسالة SMS", "SMS"), "call" to L.t("مكالمة", "مكالمة", "Call"), "facebook" to "Facebook", "telegram" to "Telegram", "other" to L.t("أخرى", "حاجة تانية", "Other"))
        // chips wrap as a whole onto the next line instead of breaking their words
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { channels.forEach { (k, t) -> Choice(t, channel == k) { channel = k } } }
        if (err.isNotEmpty()) Text(err, color = C.Danger, fontSize = 13.sp)
        Primary(L.t("أرسل البلاغ", "ابعت البلاغ", "Send report"), {
            val v = ScamReports.normalize(kind, value)
            if (v == null) err = if (kind == "link") L.t("هذا ليس رابطًا صحيحًا.", "ده مش لينك صحيح.", "That is not a valid link.") else L.t("هذا ليس رقم هاتف صحيحًا.", "ده مش رقم تليفون صحيح.", "That is not a valid phone number.")
            else { App.report(kind, v, channel); value = ""; filled = false }
        }, enabled = value.isNotBlank() && channel.isNotEmpty())
        if (App.reportMsg.isNotEmpty()) Text(App.reportMsg, color = C.Safe, fontSize = 13.sp)
        Text(L.t("يُرسل: الرابط أو الرقم، ومكان وصوله، ونسخة التطبيق ولغته فقط. لا يُرسل اسمك ولا رقمك ولا أي معرّف لهاتفك. ويحذّرك فحص الروابط من أي موقع أبلغت عنه.",
            "اللي بيتبعت: اللينك أو الرقم، وجالك منين، ونسخة البرنامج ولغته بس. مش بيتبعت اسمك ولا رقمك ولا أي حاجة تعرّف موبايلك. وفحص اللينكات بيحذّرك من أي موقع إنت بلّغت عنه.",
            "Sent: the link or number, where it reached you, and the app's version and language only. Not your name, your number or anything that identifies your phone. The link check warns you about any site you reported."), color = C.Muted, fontSize = 12.sp)
        if (mine.isNotEmpty()) {
            SectionTitle(L.t("بلاغاتك (${mine.size})", "بلاغاتك (${mine.size})", "Your reports (${mine.size})"))
            HCard(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 14.dp, vertical = 2.dp)) {
                mine.take(30).forEachIndexed { i, r ->
                    ListRow(r.value.take(60), stamp.format(Date(r.at)) + "  ·  " + if (r.sent) L.t("أُرسل", "اتبعت", "Sent") else L.t("في الانتظار", "مستني", "Waiting"),
                        subColor = if (r.sent) C.Safe else C.Warn, last = i == minOf(mine.size, 30) - 1) {
                        SmallLink(L.t("حذف", "امسح", "Delete"), C.Muted) { ScamReports.remove(r); App.reportsVersion++ }
                    }
                }
            }
        }
    }
}
