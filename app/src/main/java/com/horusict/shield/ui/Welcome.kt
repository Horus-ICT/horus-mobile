/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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

/**
 * Shown once, on the first start: pick a language, read in three lines what the app does and does not do,
 * then start. It asks for no permission: each feature explains and asks for its own when it is opened.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WelcomeScreen() {
    androidx.compose.runtime.LaunchedEffect(Unit) { if (com.horusict.shield.BuildConfig.DEBUG) android.util.Log.i("HorusTest", "welcome shown lang=" + L.lang) }
    // Start stays pinned at the bottom, so it is reachable on small screens and with large text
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
        Text(L.t("لن نطلب أي إذن الآن. كل خدمة تشرح لماذا تحتاج إذنها عندما تفتحها.",
                "مش هنطلب أي إذن دلوقتي. كل خدمة بتشرح محتاجة إذنها ليه لما تفتحها.",
                "No permission is asked now. Each service explains why it needs its permission when you open it."),
            color = C.Muted, fontSize = 13.sp)
    }
    Primary(L.t("ابدأ", "يلا نبدأ", "Start"), { App.finishWelcome() }, Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp))
    }
}

internal val welcomeLangs = listOf("eg" to "العربية (المصرية)", "ar" to "العربية (الفصحى)", "en" to "English")

@Composable
private fun Point(icon: Int, text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Ico(icon, C.Gold, 22.dp); Spacer(Modifier.width(12.dp))
        Text(text, color = C.Text2, fontSize = 14.sp, modifier = Modifier.weight(1f))
    }
}
