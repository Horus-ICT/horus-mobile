/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield.ui

import androidx.compose.animation.core.Animatable
import com.horusict.shield.QrCheck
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
import com.horusict.shield.Sent
import com.horusict.shield.Studio
import com.horusict.shield.Updater
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// The link check, the shared-message card, and the "check links I tap" helpers (moved from Screens.kt).
// ------------------------------------------------------------------ links tapped in other apps
/** True when the user chose Horus Shield as the browser, so tapped links are checked first. */
internal fun isLinkGuard(ctx: android.content.Context): Boolean = try {
    if (android.os.Build.VERSION.SDK_INT >= 29) {
        val rm = ctx.getSystemService(android.app.role.RoleManager::class.java)
        rm != null && rm.isRoleAvailable(android.app.role.RoleManager.ROLE_BROWSER) && rm.isRoleHeld(android.app.role.RoleManager.ROLE_BROWSER)
    } else {
        ctx.packageManager.resolveActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://example.com")), android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName == ctx.packageName
    }
} catch (e: Exception) { false }

/** Asks Android to make Horus Shield the app that opens links, or opens the default apps settings. */
internal fun askLinkGuard(ctx: android.content.Context) {
    if (android.os.Build.VERSION.SDK_INT >= 29) try {
        val rm = ctx.getSystemService(android.app.role.RoleManager::class.java)
        if (rm != null && rm.isRoleAvailable(android.app.role.RoleManager.ROLE_BROWSER)) {
            // Android shows this request only to an activity that waits for the answer
            val act = generateSequence(ctx) { (it as? android.content.ContextWrapper)?.baseContext }.filterIsInstance<android.app.Activity>().firstOrNull()
            if (act != null) { act.startActivityForResult(rm.createRequestRoleIntent(android.app.role.RoleManager.ROLE_BROWSER), 71); return }
        }
    } catch (e: Exception) { }
    for (i in listOf(android.content.Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS), android.content.Intent(android.provider.Settings.ACTION_SETTINGS))) {
        try { ctx.startActivity(i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)); return } catch (e: Exception) { }
    }
}

/** Hands the link to a real browser (never back to Horus Shield). False when there is no other browser. */
internal fun openInBrowser(ctx: android.content.Context, link: String): Boolean {
    val u = (com.horusict.shield.UrlCheck.extract(link) ?: link).trim().let { if (Regex("^https?://", RegexOption.IGNORE_CASE).containsMatchIn(it)) it else "https://$it" }
    val view = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(u)).addCategory(android.content.Intent.CATEGORY_BROWSABLE)
    val others = try { ctx.packageManager.queryIntentActivities(view, android.content.pm.PackageManager.MATCH_ALL).filter { it.activityInfo.packageName != ctx.packageName } } catch (e: Exception) { emptyList() }
    if (others.isEmpty()) return false
    val pick = others.firstOrNull { it.activityInfo.packageName == "com.android.chrome" } ?: others.singleOrNull()
    return try {
        if (pick != null) ctx.startActivity(view.setClassName(pick.activityInfo.packageName, pick.activityInfo.name).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        else ctx.startActivity(android.content.Intent.createChooser(view, L.t("افتح الرابط في", "افتح اللينك في", "Open the link in"))
            .putExtra(android.content.Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(android.content.ComponentName(ctx, com.horusict.shield.MainActivity::class.java)))
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: Exception) { false }
}

internal fun openPermissionManager(ctx: android.content.Context) {
    val tries = listOf(
        android.content.Intent("android.intent.action.MANAGE_PERMISSIONS"),
        android.content.Intent(android.provider.Settings.ACTION_PRIVACY_SETTINGS),
        android.content.Intent(android.provider.Settings.ACTION_SETTINGS),
    )
    for (i in tries) { try { ctx.startActivity(i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)); return } catch (e: Exception) { } }
}

// ------------------------------------------------------------------ LINK
@Composable
fun LinkScreen() {
    var text by remember(App.linkText) { mutableStateOf(App.linkText) }
    val r = App.linkResult
    val ctx = LocalContext.current
    var noBrowser by remember(App.linkText) { mutableStateOf(false) }
    val m = App.msgResult
    // a QR picture chosen here: no permission (the system photo picker), read on the phone, a link in it checked at once
    val pickQr = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) App.checkQr(uri, run = true)
    }
    val q = App.qr
    // a shared message without a link: only its words are checked, so the link field is not shown
    val msgOnly = m != null && m.link == null && q == null && App.linkText.isBlank()
    Backdrop {
        TopBar(if (msgOnly) L.t("فحص الرسالة", "فحص الرسالة", "Message check") else L.t("أرسل إلى حورس", "ابعت لحورس حاجة", "Send to Horus"), { App.screen = App.back })
        val scroll = rememberScrollState()
        androidx.compose.runtime.LaunchedEffect(App.arrived) { scroll.scrollTo(0) }
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (msgOnly && m != null) MessageCard(m)
            if (q != null) QrCard(q)
            if (App.qrMsg.isNotEmpty()) Text(App.qrMsg, color = C.Warn, fontSize = 14.sp)
            if (q != null && q.kind != QrCheck.Kind.LINK) {
                // words in the code (or an SMS it prepares) were read by the message check, on the phone
                if (m != null) MessageCard(m)
                Secondary(L.t("افحص كود QR آخر", "افحص كود QR تاني", "Check another QR code"),
                    { pickQr.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly)) }, Modifier.fillMaxWidth(), enabled = !App.qrBusy)
            }
            if (!msgOnly && (q == null || q.kind == QrCheck.Kind.LINK)) {
            // nothing pasted yet: a picture of what this screen is for
            if (r == null && text.isBlank() && !App.linkTapped) Illustration(R.drawable.illus_link, 130.dp, Modifier.align(Alignment.CenterHorizontally))
            Text(L.t("الصق أي شيء وصلك وتشك فيه، وسيعرف حورس وحده إن كان رابطًا أو رسالة. لا يفتح حورس الصفحة، والرسالة تُقرأ على هاتفك فقط.", "الزق أي حاجة جاتلك وشاكك فيها، وحورس يعرف لوحده هي لينك ولا رسالة. حورس مش بيفتح الصفحة، والرسالة بتتقرا على موبايلك بس.",
                "Paste anything you received and are not sure about; Horus knows whether it is a link or a message. It does not open the page, and a message is read on your phone only."), color = C.Text2, fontSize = 14.sp)
            if (App.linkTapped) {
                val la = App.linkLookAlike
                if (la != null) HCard(Modifier.fillMaxWidth(), border = C.Danger.copy(alpha = 0.7f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Ico(R.drawable.ic_warning, C.Danger, 40.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(L.t("تحذير: موقع يشبه «${la.brand}»", "تحذير: موقع شبه «${la.brand}»", "Warning: a site posing as «${la.brand}»"), color = C.Danger, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                    }
                    Text(la.host, color = C.Text, fontSize = 13.sp, style = Ltr)
                    Text(L.t("هذا الرابط الذي ضغطت عليه ليس موقع «${la.brand}» الرسمي (${la.official}) بل مكتوب ليشبهه. لا تكتب فيه كلمة مرور ولا رمز تحقق ولا بيانات بطاقة. إن احتجت إلى البنك أو المحفظة فافتح التطبيق الرسمي أو اكتب ${la.official} بنفسك.",
                        "اللينك اللي دوست عليه مش موقع «${la.brand}» الرسمي (${la.official})، ده متكتب علشان يتشبّه بيه. متكتبش فيه باسورد ولا كود ولا بيانات كارت. لو محتاج البنك أو المحفظة افتح التطبيق الرسمي أو اكتب ${la.official} بإيدك.",
                        "The link you tapped is not the official «${la.brand}» site (${la.official}); it is spelled to look like it. Do not type a password, a code or card details into it. If you need your bank or wallet, open the official app or type ${la.official} yourself."), color = C.Text2, fontSize = 13.sp)
                    ActionText(L.t("افتحه في المتصفح على أي حال", "افتحه في المتصفح برضه", "Open it in the browser anyway"), color = C.Muted) { noBrowser = !openInBrowser(ctx, App.linkText) }
                } else HCard(Modifier.fillMaxWidth(), border = C.Line) {
                    Text(L.t("لا يشبه موقع بنك أو محفظة. ويجري الآن الفحص الكامل: القوائم، والتحويلات، وعمر النطاق، وما تطلبه الصفحة.", "مش شبه موقع بنك أو محفظة. والفحص الكامل شغال دلوقتي: القوايم، والتحويلات، وعمر الدومين، والصفحة طالبة إيه.",
                        "Not posing as a bank or wallet. The full check is running now: lists, redirects, domain age, and what the page asks for."), color = C.Text2, fontSize = 13.sp)
                    Secondary(L.t("افتحه في المتصفح", "افتحه في المتصفح", "Open in the browser"), { noBrowser = !openInBrowser(ctx, App.linkText) })
                }
                if (noBrowser) Text(L.t("لا يوجد متصفح آخر على الهاتف لفتح الرابط.", "مفيش متصفح تاني على الموبايل يفتح اللينك.", "There is no other browser on the phone to open the link."), color = C.Warn, fontSize = 13.sp)
            }
            OutlinedTextField(
                value = text, onValueChange = { text = it }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp),
                placeholder = { Text(L.t("الصق هنا", "الزق هنا", "Paste here"), color = C.Muted) }, textStyle = androidx.compose.ui.text.TextStyle(color = C.Text, fontSize = 15.sp, textDirection = androidx.compose.ui.text.style.TextDirection.Content),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { App.checkSent(text) }), minLines = 3, maxLines = 6,
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = C.Gold, unfocusedBorderColor = C.Line, cursorColor = C.Gold, focusedContainerColor = C.Surface, unfocusedContainerColor = C.Surface),
            )
            Primary(if (App.linkBusy) L.t("جارٍ الفحص...", "بيفحص...", "Checking...") else L.t("افحص", "افحص", "Check"), { App.checkSent(text) }, enabled = !App.linkBusy && text.isNotBlank())
            // the words of a shared message, under the button so the link check stays where it was
            // always shown for a shared message, so the person knows its words were read too
            // with a link in it, a quiet message goes under the link's result: the link is what decides
            val after = m != null && m.verdict == "none" && Sent.quiet(App.msgText) == Sent.Quiet.LINK
            if (m != null && !after) MessageCard(m)
            if (App.linkBusy) Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(18.dp), color = C.Teal, strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text(L.t("يتتبع التحويلات ويستعلم عن عمر النطاق...", "بيتبع التحويلات ويسأل عن عمر الدومين...", "Following redirects and looking up the domain age..."), color = C.Muted, fontSize = 13.sp)
            }
            if (r != null && !App.linkBusy) {
                if (!r.ok) Text(L.t("هذا ليس رابطًا صحيحًا. الصق الرابط كاملًا كما وصلك.", "ده مش لينك صحيح. الزق اللينك كامل زي ما جالك.", "That is not a valid link. Paste the whole link as you received it."), color = C.Danger, fontSize = 14.sp)
                else {
                    val vc = when (r.verdict) { "danger" -> C.Danger; "suspicious" -> C.Warn; "trusted" -> C.Safe; else -> C.Text2 }
                    HCard(Modifier.fillMaxWidth(), border = vc.copy(alpha = 0.6f), bg = if (r.verdict == "danger") C.DangerBg else null, padding = PaddingValues(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Ico(if (r.verdict == "trusted") R.drawable.ic_shield_check else R.drawable.ic_warning, vc, 40.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(when (r.verdict) { "danger" -> L.t("خطر: لا تفتح هذا الرابط", "خطر: متفتحش اللينك ده", "Danger: do not open this link"); "suspicious" -> L.t("مشبوه: لا تُدخل فيه أي بيانات", "مشبوه: متكتبش فيه أي بيانات", "Suspicious: type nothing into it"); "trusted" -> L.t("موقع معروف", "موقع معروف", "A well-known site"); else -> if (r.reach == "offline") L.t("لا يوجد إنترنت: الفحص ناقص", "مفيش نت: الفحص ناقص", "No internet: the check is incomplete") else L.t("موقع غير معروف: لا نستطيع ضمانه", "موقع مش معروف: مش هنقدر نضمنه", "Unknown site: we cannot vouch for it") },
                                    color = vc, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                                r.ageDays?.let { Text(L.t("النطاق ", "الدومين ", "Domain ") + ageText(it), color = C.Muted, fontSize = 13.sp) }
                            }
                        }
                        Text(r.finalUrl, color = C.Text, fontSize = 13.sp, style = Ltr)
                        var meta = L.t("النطاق الفعلي: ", "الدومين الفعلي: ", "Actual domain: ") + r.domain
                        if (r.chain.size > 1) meta += "  ·  " + L.t("${r.chain.size - 1} تحويل", "${r.chain.size - 1} تحويل", "${r.chain.size - 1} redirects")
                        Text(meta, color = C.Muted, fontSize = 12.sp)
                        if (r.verdict == "trusted") Text(L.t("موقع رسمي أو من أشهر المواقع، وعمره أكثر من سنة، ولا توجد عليه علامات خطر. ومع ذلك تأكد من أن العنوان هو الذي تقصده.", "موقع رسمي أو من أشهر المواقع، وعمره أكتر من سنة، ومفيش عليه علامات خطر. برضه اتأكد إن العنوان هو اللي إنت قاصده.",
                            "An official or very popular site, over a year old, with no danger signs. Still check that the address is the one you mean."), color = C.Text2, fontSize = 13.sp)
                        if (r.reach == "offline") Text(L.t("فُحص شكل الرابط والقوائم المحفوظة على هاتفك فقط. اتصل بالإنترنت وأعد الفحص قبل أن تفتحه.", "اتفحص شكل اللينك والقوايم اللي على موبايلك بس. افتح النت وافحصه تاني قبل ما تفتحه.", "Only the link's shape and the lists on your phone were checked. Connect to the internet and check again before you open it."), color = C.Text2, fontSize = 13.sp)
                        else if (r.verdict == "unknown") Text(L.t("لم نجد عليه علامات احتيال، لكنه ليس موقعًا معروفًا لنا، وصفحات الاحتيال الجديدة لا تظهر في أي قائمة في أيامها الأولى. لا تكتب فيه كلمة مرور ولا رمز تحقق ولا بيانات بطاقة إلا إن كنت متأكدًا أنه موقع الجهة نفسها، والأفضل أن تدخل إليها من تطبيقها الرسمي.",
                            "ملقيناش عليه علامات نصب، بس هو مش موقع معروف لينا، وصفحات النصب الجديدة مش بتبقى في أي قايمة في أول أيامها. متكتبش فيه باسورد ولا كود ولا بيانات كارت غير لو متأكد إنه موقع الجهة نفسها، والأحسن تدخل من التطبيق الرسمي بتاعها.",
                            "We found no scam signs, but it is not a site we know, and new scam pages are on no list in their first days. Do not type a password, a code or card details unless you are sure it is that organisation's own site; better, use its official app."), color = C.Text2, fontSize = 13.sp)
                        if (r.pageRead) Text(L.t("قرأ Horus Shield نص الصفحة دون تشغيلها ليعرف ما تطلبه منك.", "Horus Shield قرا نص الصفحة من غير ما يشغّلها علشان يعرف هي طالبة منك إيه.", "Horus Shield read the page's text, without running it, to see what it asks you for."), color = C.Muted, fontSize = 12.sp)
                    }
                    if (r.signals.isNotEmpty()) {
                        SectionTitle(L.t("السبب", "ليه", "Why"))
                        // the reasons in one card, each with its own level colour
                        HCard(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
                            r.signals.forEach { s ->
                                Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.Top) {
                                    Box(Modifier.padding(top = 2.dp)) { Ico(if (s.level == "note" || s.level == "hint") R.drawable.ic_circle else R.drawable.ic_warning, levelColor(s.level), 18.dp) }
                                    Spacer(Modifier.width(10.dp))
                                    Text(s.text, color = if (s.level == "note" || s.level == "hint") C.Text2 else C.Text, fontSize = 15.sp, modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                    // one tap from a bad result to a report that already holds the link
                    if ((r.verdict == "danger" || r.verdict == "suspicious") && Studio.on("report"))
                        Primary(L.t("أبلغ عن هذا الرابط", "بلّغ عن اللينك ده", "Report this link"), { App.reportFrom("link", com.horusict.shield.UrlCheck.extract(text) ?: text.trim()) })
                }
            }
            if (m != null && after) MessageCard(m)
            }
            SectionTitle(L.t("أو اختر ملفًا", "أو اختار ملف", "Or choose a file"))
            HCard(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 14.dp, vertical = 2.dp)) {
                ListRow(if (App.qrBusy) L.t("جارٍ قراءة الكود...", "بيقرا الكود...", "Reading the code...") else L.t("صورة فيها كود QR", "صورة فيها كود QR", "A picture with a QR code"), L.t("من الصور التي عندك", "من الصور اللي عندك", "From your pictures"),
                    icon = R.drawable.ic_grid, last = !Studio.on("apk"), onClick = { if (!App.qrBusy) pickQr.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly)) })
                if (Studio.on("apk")) ListRow(L.t("ملف تطبيق APK", "ملف تطبيق APK", "An app file (APK)"), L.t("قبل أن تثبّته", "قبل ما تسطّبه", "Before you install it"), icon = R.drawable.ic_shield_key, last = true,
                    onClick = { App.apkFacts = null; App.apkResult = null; App.apkMsg = ""; App.go(com.horusict.shield.Screen.APK) })
            }
            SectionTitle(L.t("مراقبة الروابط التي تضغطها", "مراقبة اللينكات اللي بتدوس عليها", "Watch the links you tap"))
            HCard(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 14.dp, vertical = 2.dp)) {
                ListRow(
                    if (App.linkGuard) L.t("المراقبة تعمل", "المراقبة شغّالة", "Watching is on") else L.t("افحص كل رابط قبل فتحه", "افحص كل لينك قبل ما يفتح", "Check every link before it opens"),
                    if (App.linkGuard) L.t("كل رابط تضغطه في واتساب أو رسالة يُفحص أولًا على هاتفك بحثًا عن مواقع مزيفة تشبه البنوك والمحافظ.", "أي لينك تدوس عليه في واتساب أو رسالة بيتفحص الأول على موبايلك علشان المواقع المزيفة اللي شبه البنوك والمحافظ.", "Every link you tap in WhatsApp or a message is checked on your phone first for fake bank and wallet sites.")
                    else L.t("اختر Horus Shield متصفحًا: يفحص الرابط على هاتفك بحثًا عن مواقع تشبه البنوك والمحافظ، ثم يفتحه في متصفحك.", "اختار Horus Shield كمتصفح: بيفحص اللينك على موبايلك لو شبه موقع بنك أو محفظة، وبعدين يفتحه في متصفحك.", "Choose Horus Shield as the browser: it checks the link on your phone for fake bank and wallet sites, then opens it in your browser."),
                    subColor = if (App.linkGuard) C.Safe else C.Muted, icon = R.drawable.ic_link, onClick = { askLinkGuard(ctx) }, last = true,
                )
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

/** What a QR code holds, shown before anything is opened. Only a web link goes on to the link check. */
@Composable
private fun QrCard(q: QrCheck.Payload) {
    val warn = q.kind == QrCheck.Kind.APP || (q.kind == QrCheck.Kind.WIFI && q.wifiOpen)
    HCard(Modifier.fillMaxWidth(), border = (if (warn) C.Warn else C.Line).copy(alpha = 0.7f), padding = PaddingValues(16.dp)) {
        Text(when (q.kind) {
            QrCheck.Kind.LINK -> L.t("الكود يحتوي على رابط", "الكود فيه لينك", "The code holds a link")
            QrCheck.Kind.WIFI -> L.t("الكود يحتوي على شبكة Wi-Fi", "الكود فيه شبكة Wi-Fi", "The code holds a Wi-Fi network")
            QrCheck.Kind.PHONE -> L.t("الكود يحتوي على رقم هاتف", "الكود فيه رقم تليفون", "The code holds a phone number")
            QrCheck.Kind.SMS -> L.t("الكود يجهّز رسالة SMS", "الكود بيجهّز رسالة SMS", "The code prepares a text message")
            QrCheck.Kind.EMAIL -> L.t("الكود يحتوي على بريد إلكتروني", "الكود فيه إيميل", "The code holds an email address")
            QrCheck.Kind.APP -> L.t("الكود يفتح تطبيقًا أو أمرًا، لا صفحة ويب", "الكود بيفتح تطبيق أو أمر، مش صفحة ويب", "The code opens an app or a command, not a web page")
            QrCheck.Kind.TEXT -> L.t("الكود يحتوي على نص", "الكود فيه كلام", "The code holds text")
        }, color = if (warn) C.Warn else C.Text, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
        Text(if (q.kind == QrCheck.Kind.WIFI) (q.wifiName ?: "") else q.text.take(300), color = C.Text2, fontSize = 13.sp, style = Ltr)
        when (q.kind) {
            QrCheck.Kind.LINK -> Text(if (App.linkBusy || App.linkResult != null) L.t("لم يُفتح الرابط. نتيجة فحصه تحت.", "اللينك متفتحش. نتيجة فحصه تحت.", "The link was not opened. Its check is below.")
                else L.t("لم يُفتح الرابط. اضغط «افحص» تحت لنفحصه.", "اللينك متفتحش. دوس «افحص» تحت علشان نفحصه.", "The link was not opened. Tap \"Check\" below to check it."), color = C.Muted, fontSize = 13.sp)
            QrCheck.Kind.WIFI -> Text(if (q.wifiOpen) L.t("شبكة مفتوحة بلا كلمة مرور: أي شخص قريب يستطيع رؤية ما ترسله عليها. لا تدخل منها إلى البنك أو المحفظة.", "شبكة مفتوحة من غير باسورد: أي حد قريب يقدر يشوف اللي بتبعته عليها. متدخلش منها على البنك أو المحفظة.", "An open network with no password: anyone nearby can see what you send over it. Do not use your bank or wallet on it.")
                else L.t("تأكد من أن اسم الشبكة هو شبكة المكان فعلًا قبل أن تتصل بها.", "اتأكد إن اسم الشبكة هو شبكة المكان فعلًا قبل ما تتصل بيها.", "Check that this is really the place's network before you join it."), color = C.Text2, fontSize = 13.sp)
            QrCheck.Kind.PHONE, QrCheck.Kind.SMS -> Text(L.t("لا تتصل ولا ترسل قبل أن تتأكد من الجهة من رقمها الرسمي. رسائل SMS من كود QR قد تكون اشتراكًا مدفوعًا.", "متتصلش ومتبعتش قبل ما تتأكد من الجهة من رقمها الرسمي. رسايل SMS من كود QR ممكن تبقى اشتراك بفلوس.", "Do not call or send before checking the organisation's official number. A text message from a QR code can be a paid subscription."), color = C.Text2, fontSize = 13.sp)
            QrCheck.Kind.APP -> Text(L.t("Horus Shield لا يفتح هذا النوع. إن كان يطلب دفعًا أو تثبيت تطبيق فلا تكمل إلا من التطبيق الرسمي للجهة.", "Horus Shield مش بيفتح النوع ده. لو طالب دفع أو تسطيب تطبيق متكملش غير من التطبيق الرسمي للجهة.", "Horus Shield does not open this kind. If it asks for a payment or an app install, go on only from the organisation's official app."), color = C.Text2, fontSize = 13.sp)
            else -> {}
        }
    }
}

/** What the words of a shared message ask for. Never says the message is safe: only that no signs were found. */
@Composable
private fun MessageCard(m: MsgCheck.Result) {
    // "nothing found" is only said about a real message; about a link, a number or a stray word it would be false comfort
    if (m.verdict == "none") when (Sent.quiet(App.msgText)) {
        Sent.Quiet.CLEAR -> { }
        Sent.Quiet.LINK -> return Neutral(L.t("الحكم للرابط، لا للكلام", "الحكم للينك مش للكلام", "The link decides, not the words"),
            L.t("قُرئ كلام الرسالة وليس فيه طلب رمز أو كلمة مرور، لكن هذا لا يعني أن الرابط سليم. نتيجة فحص الرابط هي المهمة.", "قرينا كلام الرسالة ومفيهوش طلب كود أو باسورد، بس ده مش معناه إن اللينك سليم. نتيجة فحص اللينك هي المهمة.",
                "The words were read and ask for no code or password, but that does not mean the link is safe. The link's own check is what matters."))
        Sent.Quiet.NUMBER -> return Neutral(L.t("هذا رقم فقط، ولا يمكن الحكم عليه", "ده رقم بس، ومينفعش نحكم عليه", "This is only a number, so it cannot be judged"),
            L.t("ليس في قائمة الأرقام المبلَّغ عنها، وهذا لا يعني أنه آمن. الصق نص الرسالة نفسها ليقرأه حورس.", "مش في قايمة الأرقام المتبلّغ عنها، وده مش معناه إنه أمان. الزق كلام الرسالة نفسها وحورس يقراه.",
                "It is not on the list of reported numbers, which does not mean it is safe. Paste the message itself and Horus will read it."))
        Sent.Quiet.SHORT -> return Neutral(L.t("الكلام قليل ولا يكفي للحكم", "الكلام قليل ومايكفيش نحكم", "Too few words to judge"),
            L.t("الصق الرسالة كاملة كما وصلتك، أو الرابط كاملًا.", "الزق الرسالة كاملة زي ما جاتلك، أو اللينك كامل.", "Paste the whole message as you received it, or the whole link."))
    }
    val vc = when (m.verdict) { "danger" -> C.Danger; "suspicious" -> C.Warn; else -> C.Muted }
    HCard(Modifier.fillMaxWidth(), border = vc.copy(alpha = 0.6f), bg = if (m.verdict == "danger") C.DangerBg else null, padding = PaddingValues(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Ico(if (m.verdict == "none") R.drawable.ic_shield_check else R.drawable.ic_warning, vc, 40.dp)
            Spacer(Modifier.width(12.dp))
            Text(when (m.verdict) {
                "danger" -> L.t("خطر: هذه رسالة نصب على الأرجح", "خطر: دي غالبًا رسالة نصب", "Danger: this is most likely a scam message")
                "suspicious" -> L.t("مشبوهة: لا تنفّذ ما تطلبه", "مشبوهة: متعملش اللي بتطلبه", "Suspicious: do not do what it asks")
                else -> L.t("لم نجد علامات نصب في نص الرسالة", "ملقيناش علامات نصب في كلام الرسالة", "No scam signs found in the message text")
            }, color = vc, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
        }
        Text(App.msgText.take(280).let { if (App.msgText.length > 280) "$it…" else it }, color = C.Muted, fontSize = 12.sp)
        if (m.verdict == "none") Text(L.t("قرأ Horus Shield كلمات الرسالة على هاتفك فقط، ولم يجد فيها طلب رمز أو كلمة مرور، ولا طلب مال مقابل جائزة أو رسوم. هذا لا يثبت أن المرسل هو من يدّعي: إن طلبت الرسالة شيئًا يخص مالك أو حسابك فتأكد من الجهة عبر تطبيقها أو رقمها الرسمي.",
            "Horus Shield قرا كلام الرسالة على موبايلك بس، وملقاش فيها طلب كود أو باسورد، ولا طلب فلوس علشان جايزة أو رسوم. ده مش معناه إن اللي باعتها هو اللي بيقول عليه: لو الرسالة طالبة حاجة تخص فلوسك أو حسابك اتأكد من الجهة من تطبيقها أو رقمها الرسمي.",
            "Horus Shield read the words of the message, on your phone only, and found no request for a code or password and no money asked for a prize or a fee. That does not prove the sender is who they claim: if it asks for anything about your money or account, check with the organisation through its official app or number."), color = C.Text2, fontSize = 13.sp)
        m.signals.forEach { s -> Text(s.text, color = if (s.level == "bad") C.Text else C.Text2, fontSize = 14.sp) }
        if (m.verdict == "danger") Text(L.t("لا ترد عليها، ولا تتصل بأي رقم فيها، ولا تفتح روابطها.", "متردش عليها، ومتكلمش أي رقم فيها، ومتفتحش اللينكات اللي فيها.", "Do not reply, do not call any number in it, and do not open its links."), color = vc, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        if (m.verdict != "none" && Studio.on("report")) ActionText(L.t("أبلغ عن الرقم أو الرابط", "بلّغ عن الرقم أو اللينك", "Report the number or link")) {
            val l = m.link
            if (l != null) App.reportFrom("link", l) else { App.reportMsg = ""; App.screen = Screen.SCAMREPORT }
        }
    }
}

/** What Horus cannot judge, said plainly: no shield, no colour, no "nothing found". */
@Composable
private fun Neutral(title: String, text: String) = HCard(Modifier.fillMaxWidth(), padding = PaddingValues(16.dp)) {
    Text(title, color = C.Text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    Text(text, color = C.Text2, fontSize = 13.sp)
}
