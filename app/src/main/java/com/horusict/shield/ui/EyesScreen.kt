/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.horusict.shield.Actions
import com.horusict.shield.App
import com.horusict.shield.Eyes
import com.horusict.shield.Fix
import com.horusict.shield.L

/** The map of eyes (Eyes.kt): what each app the person installed can see right now; a tap opens that app's settings. */
@Composable
fun EyesScreen() {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { App.loadEyes() }
    Page(L.t("خريطة العيون", "خريطة العيون", "Map of eyes")) {
        Text(L.t("التطبيقات التي ثبّتّها ويمكنها رؤية كل شيء من هذه الأشياء الآن. وجود تطبيق هنا لا يعني أنه يتجسس: اسأل نفسك هل يحتاج إلى ذلك. لا تظهر التطبيقات التي جاءت مع الهاتف.",
            "التطبيقات اللي سطّبتها وتقدر تشوف كل حاجة من دول دلوقتي. وجود تطبيق هنا مش معناه إنه بيتجسس: اسأل نفسك هو محتاج ده ليه. التطبيقات اللي جاية مع الموبايل مش بتظهر هنا.",
            "The apps you installed that can see each of these right now. Being here does not mean an app is spying: ask yourself whether it needs this. Apps that came with the phone are not shown."), color = C.Text2, fontSize = 14.sp)
        val eyes = App.eyes
        if (eyes == null) { Text(L.t("جارٍ قراءة الهاتف...", "بيقرا الموبايل...", "Reading the phone..."), color = C.Muted, fontSize = 14.sp); return@Page }
        eyes.forEach { e ->
            val net = if (e.kind == Eyes.Kind.NETWORK) App.eyesNet else emptyList()
            var all by remember(e.kind) { mutableStateOf(false) }
            HCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(Eyes.name(e.kind), color = C.Text, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text("${e.who.size + net.size}", color = if (e.who.any { it.outside }) C.Warn else C.Muted, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
                if (e.who.isEmpty() && net.isEmpty()) Text(if (e.kind == Eyes.Kind.NETWORK) L.t("لم نجد شيئًا يعترضه", "ملقيناش حاجة واقفة في سكته", "Nothing found in its way") else L.t("لا تطبيقات", "مفيش تطبيقات", "No apps"), color = C.Muted, fontSize = 13.sp)
                net.forEach { Text(it, color = C.Text2, fontSize = 14.sp) }
                (if (all) e.who else e.who.take(5)).forEach { w ->
                    Column(Modifier.fillMaxWidth().clickable { Actions.open(ctx, Fix.APP_SETTINGS, w.pkg) }.heightIn(min = 44.dp).padding(vertical = 6.dp)) {
                        Text(w.label, color = C.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        val sub = listOfNotNull(if (w.outside) L.t("من خارج المتجر", "من برّه المتجر", "from outside a store") else null, w.note.ifEmpty { null }).joinToString(" · ")
                        if (sub.isNotEmpty()) Text(sub, color = if (w.outside) C.Warn else C.Muted, fontSize = 12.sp)
                    }
                }
                if (!all && e.who.size > 5) ActionText(L.t("اعرض الكل", "اعرض الكل", "Show all"), C.Gold) { all = true }
            }
        }
        Secondary(L.t("صلاحيات أندرويد", "صلاحيات أندرويد", "Android's permission manager"), { openPermissionManager(ctx) }, Modifier.fillMaxWidth())
    }
}
