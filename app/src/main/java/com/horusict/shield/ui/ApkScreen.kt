/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.horusict.shield.App
import com.horusict.shield.L
import com.horusict.shield.R
import com.horusict.shield.Studio

/** "Check an app before you install it": pick or share an APK file; it is read on the phone, never installed or sent. */
@Composable
fun ApkScreen() {
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) App.checkApk(uri) }
    fun choose() = pick.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream"))
    val f = App.apkFacts
    val r = App.apkResult
    Page(L.t("افحص تطبيقًا قبل تثبيته", "افحص تطبيق قبل ما تسطّبه", "Check an app before installing")) {
        Text(L.t("إن أرسل لك أحد ملف تطبيق (APK) على واتساب أو تليجرام، فلا تثبّته قبل أن تفحصه هنا. يقرأ Horus Shield الملف على هاتفك فقط، ولا يثبّته ولا يرسله إلى أي مكان.",
            "لو حد بعتلك ملف تطبيق (APK) على واتساب أو تليجرام، متسطّبهوش قبل ما تفحصه هنا. Horus Shield بيقرا الملف على موبايلك بس، ومش بيسطّبه ولا بيبعته لأي حتة.",
            "If someone sent you an app file (APK) on WhatsApp or Telegram, do not install it before checking it here. Horus Shield reads the file on your phone only; it does not install it or send it anywhere."),
            color = C.Text2, fontSize = 14.sp)
        Primary(L.t("اختر ملف التطبيق", "اختار ملف التطبيق", "Choose the app file"), { choose() }, enabled = !App.apkBusy)
        if (App.apkBusy) Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(18.dp), color = C.Teal, strokeWidth = 2.dp)
            Spacer(Modifier.width(10.dp))
            Text(L.t("جارٍ قراءة الملف...", "بيقرا الملف...", "Reading the file..."), color = C.Muted, fontSize = 13.sp)
        }
        if (App.apkMsg.isNotEmpty()) Text(App.apkMsg, color = C.Warn, fontSize = 14.sp)
        if (f != null && r != null && !App.apkBusy) {
            val vc = when (r.verdict) { "danger" -> C.Danger; "suspicious" -> C.Warn; else -> C.Muted }
            HCard(Modifier.fillMaxWidth(), border = vc.copy(alpha = 0.6f), bg = if (r.verdict == "danger") C.DangerBg else null, padding = PaddingValues(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Ico(if (r.verdict == "none") R.drawable.ic_shield_check else R.drawable.ic_warning, vc, 40.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(when (r.verdict) {
                        "danger" -> L.t("خطر: لا تثبّت هذا التطبيق", "خطر: متسطّبش التطبيق ده", "Danger: do not install this app")
                        "suspicious" -> L.t("مشبوه: لا تثبّته إلا إن كنت تعرف مصدره جيدًا", "مشبوه: متسطّبهوش غير لو عارف مصدره كويس", "Suspicious: install it only if you know exactly where it came from")
                        else -> L.t("لم نجد علامات خطر في هذا الملف", "ملقيناش علامات خطر في الملف ده", "No danger signs found in this file")
                    }, color = vc, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                }
                Text(f.label + (if (f.version.isNotEmpty()) "  ·  " + f.version else ""), color = C.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(f.pkg, color = C.Muted, fontSize = 12.sp, style = Ltr)
                if (r.verdict == "none") Text(L.t("هذا لا يعني أن التطبيق آمن: البرامج الخبيثة الجديدة لا تظهر في أي قائمة في أيامها الأولى. الأفضل دائمًا أن تثبّت التطبيقات من Google Play.",
                    "ده مش معناه إن التطبيق آمن: البرامج الخبيثة الجديدة مش بتبقى في أي قايمة في أول أيامها. الأحسن دايمًا تسطّب التطبيقات من Google Play.",
                    "That does not mean the app is safe: new malware is on no list in its first days. It is always better to install apps from Google Play."), color = C.Text2, fontSize = 13.sp)
            }
            if (r.signals.isNotEmpty()) {
                SectionTitle(L.t("ما وجدناه", "لقينا إيه", "What we found"))
                HCard(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
                    r.signals.forEach { s ->
                        Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.Top) {
                            Box(Modifier.padding(top = 2.dp)) { Ico(if (s.level == "note") R.drawable.ic_circle else R.drawable.ic_warning, levelColor(s.level), 18.dp) }
                            Spacer(Modifier.width(10.dp))
                            Text(s.text, color = if (s.level == "note") C.Text2 else C.Text, fontSize = 15.sp, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
            if (r.verdict != "none") Text(L.t("احذف الملف من التنزيلات ومن المحادثة، ولا تفتحه. وإن كنت قد ثبّته بالفعل فافحص هاتفك الآن.",
                "امسح الملف من التنزيلات ومن المحادثة، ومتفتحوش. ولو كنت سطّبته خلاص افحص موبايلك دلوقتي.",
                "Delete the file from Downloads and from the chat, and do not open it. If you already installed it, scan your phone now."), color = vc, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            if (r.verdict != "none" && Studio.on("report")) ActionText(L.t("أبلغ عن الرقم الذي أرسله", "بلّغ عن الرقم اللي بعته", "Report the number that sent it")) { App.reportMsg = ""; App.go(com.horusict.shield.Screen.SCAMREPORT) }
            Secondary(L.t("افحص ملفًا آخر", "افحص ملف تاني", "Check another file"), { choose() }, Modifier.fillMaxWidth(), enabled = !App.apkBusy)
        }
    }
}
