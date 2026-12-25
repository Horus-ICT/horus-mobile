/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.horusict.shield.Accounts
import com.horusict.shield.Accounts.Item
import com.horusict.shield.App
import com.horusict.shield.L
import com.horusict.shield.R
import com.horusict.shield.Screen

private fun installed(ctx: Context, pkg: String) = try { ctx.packageManager.getApplicationInfo(pkg, 0); true } catch (e: Exception) { false }

/** The monthly account review (Accounts.kt): open each page, look, answer. Horus only keeps the date of each answer. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccountsScreen() {
    val ctx = LocalContext.current
    var done by remember { mutableStateOf(Accounts.done()) }
    var bad by remember { mutableStateOf(setOf<Item>()) }
    var remind by remember { mutableStateOf(Accounts.remindOn) }
    val items = remember { Item.entries.filter { it != Item.TELEGRAM || installed(ctx, "org.telegram.messenger") } }
    val now = System.currentTimeMillis()
    val left = items.count { !Accounts.fresh(done[it], now) }
    Page(L.t("راجع حساباتك", "راجع حساباتك", "Review your accounts")) {
        Text(L.t("جهاز غريب مرتبط بواتساب أو Google لا يترك أثرًا على هاتفك، فلا يستطيع أي فحص رؤيته. افتح كل صفحة وانظر بنفسك. لا يقرأ حورس حساباتك.",
            "جهاز غريب مربوط بواتساب أو Google مش بيسيب أثر على موبايلك، فمفيش فحص يقدر يشوفه. افتح كل صفحة وبص بنفسك. حورس مش بيقرا حساباتك.",
            "A stranger's device linked to your WhatsApp or Google leaves no trace on your phone, so no scan can see it. Open each page and look for yourself. Horus does not read your accounts."), color = C.Text2, fontSize = 14.sp)
        Text(if (left == 0) L.t("راجعت كل شيء هذا الشهر", "راجعت كل حاجة الشهر ده", "All reviewed this month") else L.t("المتبقي: $left من ${items.size}", "فاضل: $left من ${items.size}", "Left: $left of ${items.size}"),
            color = if (left == 0) C.Safe else C.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        items.forEach { i ->
            val ok = Accounts.fresh(done[i], now)
            HCard(Modifier.fillMaxWidth(), border = if (i in bad) C.Warn.copy(alpha = 0.7f) else null) {
                Text((if (ok) "✓ " else "") + Accounts.title(i), color = if (ok) C.Safe else C.Text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(if (i in bad) Accounts.fix(i) else Accounts.look(i), color = C.Text2, fontSize = 14.sp)
                when (i) {
                    Item.WHATSAPP -> ActionText(L.t("افتح واتساب", "افتح واتساب", "Open WhatsApp")) { openWhatsApp(ctx) }
                    Item.GOOGLE -> ActionText(L.t("افتح صفحة Google", "افتح صفحة Google", "Open Google's page")) { openUrl(ctx, "https://myaccount.google.com/device-activity") }
                    Item.LOCATION -> ActionText(L.t("افتح صفحة Google", "افتح صفحة Google", "Open Google's page")) { openUrl(ctx, "https://myaccount.google.com/people-and-sharing") }
                    Item.GOOGLE_APPS -> ActionText(L.t("افتح صفحة Google", "افتح صفحة Google", "Open Google's page")) { openUrl(ctx, "https://myaccount.google.com/connections") }
                    Item.FORWARDING -> ActionText(codes(if (i in bad) L.t("اطلب ##002#", "اطلب ##002#", "Dial ##002#") else L.t("اطلب *#21#", "اطلب *#21#", "Dial *#21#"))) { dial(ctx, if (i in bad) "##002#" else "*#21#") }
                    Item.TELEGRAM -> ActionText(L.t("افتح تيليجرام", "افتح تليجرام", "Open Telegram")) { try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("tg://settings/devices")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) { } }
                    Item.FACEBOOK -> { }
                }
                if (i == Item.LOCATION && i in bad) ActionText(L.t("خطة الأمان", "خطة الأمان", "Safety plan"), C.Warn) { App.go(Screen.HELP) }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Choice(if (i in bad) L.t("أصلحته", "صلّحته", "Fixed it") else L.t("كله أعرفه", "كله أعرفه", "I know them all"), ok && i !in bad) { Accounts.mark(i); bad = bad - i; done = Accounts.done() }
                    if (i !in bad) Choice(L.t("هناك شيء غريب", "فيه حاجة غريبة", "Something is wrong"), false) { Accounts.unmark(i); bad = bad + i; done = Accounts.done() }
                }
            }
        }
        HCard(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 14.dp, vertical = 2.dp)) {
            ListRow(L.t("ذكّرني كل شهر", "فكّرني كل شهر", "Remind me every month"), L.t("إشعار واحد في الشهر", "إشعار واحد في الشهر", "One notification a month"), icon = R.drawable.ic_bell, last = true) {
                GoldSwitch(remind) { v -> Accounts.remindOn = v; remind = v }
            }
        }
    }
}
