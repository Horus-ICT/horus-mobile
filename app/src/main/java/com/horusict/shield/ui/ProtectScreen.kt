/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.horusict.shield.App
import com.horusict.shield.AutoScan
import com.horusict.shield.Guard
import com.horusict.shield.L
import com.horusict.shield.Live
import com.horusict.shield.NetWatch
import com.horusict.shield.R

/**
 * Dedicated Live Protection tab: elevates Horus Guard, Horus Pause, Network Watch,
 * Bait File, and the Guard activity log out of Settings into a first-class destination.
 */
@Composable
fun ProtectScreen() = TabScreen(Tab.PROTECT) {
    val ctx = LocalContext.current
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        App.notifyAllowed = granted || AutoScan.notificationsAllowed(ctx)
    }
    // the switches live in plain storage, so every change below asks this header to read them again
    var rev by remember { mutableIntStateOf(0) }
    val live = remember(rev, App.notifyAllowed, App.usageAccess) { Live.State(Guard.on, Guard.pause, NetWatch.supported && NetWatch.on, App.notifyAllowed, App.usageAccess) }
    val activeCount = Live.working(live)
    val muted = Live.muted(live)
    val totalCount = if (NetWatch.supported) 3 else 2

    Column(Modifier.fillMaxSize()) {
        TopBar(L.t("الحماية الحية", "الحماية الحية", "Live protection"), null)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            HCard(
                Modifier.fillMaxWidth(),
                accent = activeCount > 0,
                bg = if (activeCount > 0) C.SafeBg else C.Surface,
                border = if (activeCount > 0) C.Safe.copy(alpha = 0.45f) else C.Line,
                padding = PaddingValues(16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(44.dp).clip(RoundedCornerShape(12.dp))
                            .background(if (activeCount > 0) C.Safe.copy(alpha = 0.18f) else C.IconBg),
                        contentAlignment = Alignment.Center,
                    ) {
                        Ico(R.drawable.ic_horus_wing, if (activeCount > 0) C.Safe else C.Muted, 24.dp)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (muted) L.t("التنبيهات مغلقة: لن يصلك أي تحذير", "التنبيهات مقفولة: مش هيوصلك أي تحذير", "Notifications are blocked: no warning will reach you")
                            else if (activeCount > 0) L.t("المراقبة اللحظية تعمل", "المراقبة اللحظية شغالة", "Live monitoring is on")
                            else L.t("المراقبة اللحظية متوقفة", "المراقبة اللحظية مقفولة", "Live monitoring is off"),
                            color = C.Text, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                        )
                        Text(
                            L.t(
                                "$activeCount من $totalCount دروع تعمل · على هاتفك فقط",
                                "$activeCount من $totalCount دروع شغالين · على موبايلك بس",
                                "$activeCount of $totalCount shields on · On-device only",
                            ),
                            color = if (activeCount > 0) C.Safe else C.Muted,
                            fontSize = 13.sp,
                        )
                        if (muted) ActionText(L.t("افتح إعدادات الإشعارات", "افتح إعدادات الإشعارات", "Open notification settings"), C.Warn) {
                            try { ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, ctx.packageName).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) { }
                        }
                    }
                }
            }

            GuardSection(onChange = { rev++ }) {
                if (android.os.Build.VERSION.SDK_INT >= 33 && !AutoScan.notificationsAllowed(ctx)) {
                    askNotify.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            if (com.horusict.shield.Mdr.offered) {
                SectionTitle(L.t("مراجعة خبراء حورس (MDR)", "مراجعة خبراء حورس (MDR)", "Horus expert review (MDR)"))
                HCard(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 14.dp, vertical = 2.dp)) {
                    ListRow(
                        L.t("مراجعة حورس", "مراجعة حورس", "Horus review"),
                        if (com.horusict.shield.Mdr.joined) L.t("تعمل · ما أُرسل ومن فتحه", "شغالة · اللي اتبعت ومين فتحه", "On · what was sent and who opened it")
                        else L.t("مجانية · فعّلها مباشرة دون كود", "مجانية · شغّلها على طول من غير كود", "Free · turn on directly, no code needed"),
                        subColor = if (com.horusict.shield.Mdr.joined) C.Safe else C.GoldLight,
                        icon = R.drawable.ic_shield_check,
                        onClick = { App.go(com.horusict.shield.Screen.REVIEW) },
                        last = true,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
