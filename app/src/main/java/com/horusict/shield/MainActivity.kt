/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.horusict.shield.ui.AboutScreen
import com.horusict.shield.ui.C
import com.horusict.shield.ui.HomeScreen
import com.horusict.shield.ui.LinkScreen
import com.horusict.shield.ui.ResultScreen
import com.horusict.shield.ui.ScanningScreen

private val horusType = androidx.compose.material3.Typography().let { t ->
    fun f(s: androidx.compose.ui.text.TextStyle) = s.copy(fontFamily = com.horusict.shield.ui.Cairo, lineHeight = androidx.compose.ui.unit.TextUnit(1.55f, androidx.compose.ui.unit.TextUnitType.Em))
    t.copy(
        displayLarge = f(t.displayLarge), displayMedium = f(t.displayMedium), displaySmall = f(t.displaySmall),
        headlineLarge = f(t.headlineLarge), headlineMedium = f(t.headlineMedium), headlineSmall = f(t.headlineSmall),
        titleLarge = f(t.titleLarge), titleMedium = f(t.titleMedium), titleSmall = f(t.titleSmall),
        bodyLarge = f(t.bodyLarge), bodyMedium = f(t.bodyMedium), bodySmall = f(t.bodySmall),
        labelLarge = f(t.labelLarge), labelMedium = f(t.labelMedium), labelSmall = f(t.labelSmall),
    )
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        App.init(this)
        handle(intent)
        setContent {
            val sysDark = androidx.compose.foundation.isSystemInDarkTheme()
            val light = when (App.theme) { "light" -> true; "dark" -> false; else -> !sysDark }
            if (C.light != light) C.light = light
            androidx.compose.runtime.LaunchedEffect(light) {
                val t = android.graphics.Color.TRANSPARENT
                enableEdgeToEdge(
                    statusBarStyle = if (light) SystemBarStyle.light(t, t) else SystemBarStyle.dark(t),
                    navigationBarStyle = if (light) SystemBarStyle.light(t, t) else SystemBarStyle.dark(t),
                )
            }
            MaterialTheme(colorScheme = (if (light) androidx.compose.material3.lightColorScheme(primary = C.Gold, onPrimary = C.OnGold, background = C.Bg, surface = C.Surface, onSurface = C.Text, onBackground = C.Text) else darkColorScheme(primary = C.Gold, onPrimary = C.OnGold, background = C.Bg, surface = C.Surface, onSurface = C.Text, onBackground = C.Text)), typography = horusType) {
                CompositionLocalProvider(LocalLayoutDirection provides if (L.ar) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                    Surface(Modifier.fillMaxSize(), color = C.Bg, contentColor = C.Text) {
                        androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                            BackHandler(enabled = App.screen != Screen.HOME && App.screen != Screen.SCANNING) { App.screen = when (App.screen) { Screen.LEGAL -> Screen.ABOUT; Screen.ABOUT -> Screen.SETTINGS; Screen.REVIEW, Screen.LINK, Screen.BANKAPPS, Screen.REPAIR, Screen.WHATSAPP, Screen.TRACKERS, Screen.HELP, Screen.SCAMREPORT, Screen.APK, Screen.EYES, Screen.ACCOUNTS, Screen.SCAMMED, Screen.HELPME, Screen.REPORTS -> App.back; Screen.TIMELINE -> App.timelineBack; Screen.QUESTION -> Screen.RESULT; Screen.ASK -> com.horusict.shield.ui.Ask.back; else -> Screen.HOME } }
                            androidx.compose.runtime.LaunchedEffect(Unit) {
                                if (App.screen != Screen.HOME) App.splash = false
                                else { kotlinx.coroutines.delay(400); App.splash = false }
                            }
                            if (App.splash) com.horusict.shield.ui.SplashScreen() else if (App.welcome && App.screen == Screen.HOME) com.horusict.shield.ui.WelcomeScreen() else androidx.compose.animation.AnimatedContent(
                                targetState = App.screen,
                                transitionSpec = {
                                    androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(180)) togetherWith
                                        androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(130))
                                },
                                label = "horus_nav",
                            ) { target ->
                                when (target) {
                                    Screen.HOME -> HomeScreen()
                                    Screen.PROTECT -> com.horusict.shield.ui.ProtectScreen()
                                    Screen.SCANNING -> ScanningScreen()
                                    Screen.RESULT -> ResultScreen()
                                    Screen.QUESTION -> com.horusict.shield.ui.QuestionScreen()
                                    Screen.LINK -> LinkScreen()
                                    Screen.SETTINGS -> com.horusict.shield.ui.SettingsScreen()
                                    Screen.TOOLS -> com.horusict.shield.ui.ToolsScreen()
                                    Screen.REPORTS -> com.horusict.shield.ui.ReportsScreen()
                                    Screen.ABOUT -> AboutScreen()
                                    Screen.REVIEW -> com.horusict.shield.ui.ReviewScreen()
                                    Screen.LEGAL -> com.horusict.shield.ui.LegalScreen()
                                    Screen.ASK -> com.horusict.shield.ui.AskScreen()
                                    Screen.BANKAPPS -> com.horusict.shield.ui.BankAppsScreen()
                                    Screen.REPAIR -> com.horusict.shield.ui.RepairScreen()
                                    Screen.WHATSAPP -> com.horusict.shield.ui.WhatsAppScreen()
                                    Screen.TRACKERS -> com.horusict.shield.ui.TrackersScreen()
                                    Screen.HELP -> com.horusict.shield.ui.HelpScreen()
                                    Screen.HELPME -> com.horusict.shield.ui.HelpMeScreen()
                                    Screen.SCAMREPORT -> com.horusict.shield.ui.ScamReportScreen()
                                    Screen.TIMELINE -> com.horusict.shield.ui.TimelineScreen()
                                    Screen.APK -> com.horusict.shield.ui.ApkScreen()
                                    Screen.EYES -> com.horusict.shield.ui.EyesScreen()
                                    Screen.ACCOUNTS -> com.horusict.shield.ui.AccountsScreen()
                                    Screen.SCAMMED -> com.horusict.shield.ui.ScammedScreen()
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (App.needInstallPermission && Updater.canInstall(this)) App.needInstallPermission = false
        if (App.screen == Screen.HOME) App.refreshFromPrefs()
        App.maybeCheckUpdate()
        App.usageAccess = DeepScan.hasUsageAccess(this)
        App.notifyAllowed = AutoScan.notificationsAllowed(this)
        App.linkGuard = com.horusict.shield.ui.isLinkGuard(this)
        App.recheck()
        TrackerWatch.resume(this)
    }

    private var refusedAt = 0L

    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        if (!OverlayGuard.refuses(App.screen, ev.flags)) return super.dispatchTouchEvent(ev)
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - refusedAt > 4_000) {
            refusedAt = now
            android.widget.Toast.makeText(this, L.t(
                "تطبيق آخر يعرض نافذة فوق حورس شيلد، لذلك أوقفنا اللمس في هذه الشاشة. أغلق الفقاعات أو فلتر الشاشة ثم حاول مجددًا.",
                "فيه برنامج تاني حاطط شاشة فوق حورس شيلد، فوقفنا اللمس في الشاشة دي. اقفل الفقاعات أو فلتر الشاشة وجرّب تاني.",
                "Another app is showing a window over Horus Shield, so touches are off on this screen. Close bubbles or screen filters and try again.",
            ), android.widget.Toast.LENGTH_LONG).show()
        }
        return true
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(i: Intent?) {
        if (i?.getBooleanExtra("horus_trackers", false) == true) { i.removeExtra("horus_trackers"); App.screen = Screen.TRACKERS }
        if (i != null && BuildConfig.DEBUG) {
            // test hooks used by the automated smoke test (debug builds only)
            i.getStringExtra("horus_lang")?.let { App.setLang(it) }
            i.getStringExtra("horus_theme")?.let { App.chooseTheme(it) }
            when (i.getStringExtra("horus_screen")) { "about" -> App.screen = Screen.ABOUT; "home" -> App.screen = Screen.HOME; "legal" -> App.screen = Screen.LEGAL; "settings" -> App.screen = Screen.SETTINGS; "link" -> App.screen = Screen.LINK; "tools" -> App.screen = Screen.TOOLS; "reports" -> App.screen = Screen.REPORTS; "review" -> App.screen = Screen.REVIEW; "ask" -> com.horusict.shield.ui.Ask.open(Screen.TOOLS); "bankapps" -> App.screen = Screen.BANKAPPS; "repair" -> App.screen = Screen.REPAIR; "whatsapp" -> App.screen = Screen.WHATSAPP; "trackers" -> App.screen = Screen.TRACKERS; "radar" -> { Trackers.demo(); App.screen = Screen.TRACKERS }; "help" -> App.screen = Screen.HELP; "scamreport" -> App.screen = Screen.SCAMREPORT; "apk" -> App.screen = Screen.APK; "eyes" -> App.screen = Screen.EYES; "accounts" -> App.screen = Screen.ACCOUNTS; "scammed" -> App.screen = Screen.SCAMMED; "helpme" -> App.go(Screen.HELPME); "send" -> App.openSend() }
            i.getStringExtra("horus_question")?.let { q -> App.openQuestion(Question.entries.firstOrNull { it.name.equals(q, true) }) }
            if (i.getBooleanExtra("horus_autoscan", false)) App.startScan(deep = i.getBooleanExtra("horus_deep", true))
            if (i.getBooleanExtra("horus_rootmode", false)) { App.rootDetected = true; App.enableRoot() }
            if (i.hasExtra("horus_auto")) App.setAuto(i.getIntExtra("horus_auto", 0))
            if (i.getBooleanExtra("horus_runworker", false)) androidx.work.WorkManager.getInstance(this).enqueue(androidx.work.OneTimeWorkRequestBuilder<ScanWorker>().build())
            if (i.getBooleanExtra("horus_testnotify", false)) { val (t, b) = AlertRules.scan(AlertRules.News.OUTSIDE, true); AutoScan.notify(this, t, b) }
            if (i.getBooleanExtra("horus_trackerwatch", false)) TrackerWatch.start(this)
            if (i.getBooleanExtra("horus_trackerwatch_off", false)) { TrackerWatch.stop(this); android.util.Log.i("HorusTest", "trackerwatch on=" + TrackerWatch.on) }
            if (i.getBooleanExtra("horus_guard", false)) { Guard.clear(); Guard.start(this) }
            // a tap on the newest Guard alert's notification, without the notification shade
            if (i.getBooleanExtra("horus_lastalert", false)) Guard.events().firstOrNull { it.alert }?.let { i.putExtra("horus_open_alert", it.at) }
            // network watch: the test allows the VPN with appops, then asks for this name from the shell
            if (i.getBooleanExtra("horus_netwatch", false)) { NetWatch.testDomain = "c2-test.horusict.com"; NetWatch.testAround = i.getStringExtra("horus_around"); NetWatch.start(this) }
            if (i.getBooleanExtra("horus_netwatch_off", false)) NetWatch.stop(this)
            if (i.hasExtra("horus_netblock")) NetWatch.block = i.getBooleanExtra("horus_netblock", false)
            i.getStringExtra("horus_ask")?.let { com.horusict.shield.ui.Ask.open(Screen.TOOLS); com.horusict.shield.ui.Ask.ask(it) }
            i.getStringExtra("horus_asktopic")?.let { com.horusict.shield.ui.Ask.open(Screen.RESULT, it) }
            // link-check benchmark: labelled links from outside sources (tools/link_eval.py), results to files/eval-out.tsv
            if (i.getBooleanExtra("horus_linkeval", false)) Thread { LinkEval.run(this) }.start()
            if (i.getBooleanExtra("horus_selftest", false)) Thread { android.util.Log.i("HorusSelfTest", "signer=" + Updater.signerSelfTest(this) + " local192=" + UrlCheck.isLocalTarget("192.168.1.1") + " localhost=" + UrlCheck.isLocalTarget("localhost") + " public=" + UrlCheck.isLocalTarget("google.com")) }.start()
            // new features: write what they found to the log so the smoke test can assert on it
            if (i.getBooleanExtra("horus_repairsave", false)) Thread { RepairCheck.save(this, Collector.collect(this, false) { }); android.util.Log.i("HorusTest", "repair-saved") }.start()
            if (i.getBooleanExtra("horus_repaircompare", false)) { App.repairSavedAt = RepairCheck.savedAt(this); App.screen = Screen.REPAIR; App.repairCompare() }
            if (i.getBooleanExtra("horus_acctremind", false)) Accounts.remind(this, force = true)
            if (i.getBooleanExtra("horus_repairwatch", false)) Thread {
                val now = System.currentTimeMillis(); val r = RepairWatch.read(this, now - 30 * 60_000L, now)
                android.util.Log.i("HorusTest", "repairwatch private=" + r?.private?.joinToString(",") { it.pkg + ":" + it.what })
            }.start()
            if (i.getBooleanExtra("horus_lookalike", false)) {
                val cases = listOf("c1beg-online.com", "banquemlsr.com", "instapay-eg.net", "nbe-eg.verify-account.top", "xn--nb-olc.com", "xn--fwry-53d.com", "cibeg.com", "www.nbe.com.eg", "google.com", "orange-range.com", "www.facebook.com")
                android.util.Log.i("HorusTest", "lookalike " + cases.joinToString(" ") { c -> c + "=" + (UrlCheck.offline("https://$c/")?.official ?: "none") })
            }
            i.getStringExtra("horus_alert")?.let { Studio.alert = Studio.parseAlert(it) }
            if (i.getBooleanExtra("horus_studio", false)) {
                val saved = L.overrides
                L.overrides = mapOf("Services" to arrayOf("خدمات مُعدّلة", null, "Edited services"))
                val lang = L.lang
                android.util.Log.i("HorusTest", "studio override=" + L.t("الخدمات", "الخدمات", "Services") + " keep=" + L.t("التقارير", "التقارير", "Reports") + " lang=" + lang)
                L.overrides = saved
                android.util.Log.i("HorusTest", "studio features=" + Studio.homeOrder.size + " helplines=" + Studio.helplines.size + " brands=" + EgApps.brands.size + " bank=" + Studio.on("bank"))
                fun frame(type: Int, len: Int, status: Int, n: Int) = ByteArray(n).also { it[0] = type.toByte(); if (n > 1) it[1] = len.toByte(); if (n > 2) it[2] = status.toByte() }
                val cats = listOf(frame(0x12, 0x19, 0x10, 27), frame(0x12, 0x19, 0x30, 27), frame(0x12, 0x19, 0x00, 27), frame(0x12, 0x02, 0x10, 4), frame(0x07, 0x19, 0x10, 27), frame(0x12, 0x19, 0x10, 20)).map { Trackers.appleCategory(it) }
                val t0 = 1_700_000_000_000L
                val mv = Trackers.movesWith(listOf(Trackers.Spot(t0, 30.000, 31.000), Trackers.Spot(t0 + 20 * 60_000L, 30.010, 31.000)))
                val still = Trackers.movesWith(listOf(Trackers.Spot(t0, 30.000, 31.000), Trackers.Spot(t0 + 3 * 3600_000L, 30.000, 31.001)))
                val quick = Trackers.movesWith(listOf(Trackers.Spot(t0, 30.000, 31.000), Trackers.Spot(t0 + 5 * 60_000L, 30.010, 31.000)))
                android.util.Log.i("HorusTest", "trackers cats=" + cats.joinToString(",") + " moving=$mv still=$still quick=$quick")
                val ok = mutableListOf<Boolean>()
                ok += Trackers.zoneOf(Trackers.meters(-66, -60.0)) == 0
                ok += Trackers.zoneOf(Trackers.meters(-66, -75.0)) == 1
                ok += Trackers.zoneOf(Trackers.meters(-66, -85.0)) == 2
                ok += Trackers.zoneOf(Trackers.meters(-66, -95.0)) == 3
                ok += Trackers.smoothNext(null, listOf(-60, -90, -61)) == -61.0
                ok += Trackers.smoothNext(-61.0, listOf(-60, -90, -61, -71, -71)) == -65.0
                ok += Trackers.appleSeparated(frame(0x12, 0x19, 0x10, 27)) == true
                ok += Trackers.appleSeparated(frame(0x12, 0x02, 0x10, 4)) == false
                ok += Trackers.appleSeparated(frame(0x07, 0x19, 0x10, 27)) == null
                val a = Trackers.Seen("AA", Trackers.Kind.APPLE, -60, -60, t0, t0, 5, 1, 1, -60.0, true)
                ok += Trackers.pickStitch(listOf(a), Trackers.Kind.APPLE, 1, -63, t0 + 6_000L)?.addr == "AA"
                ok += Trackers.pickStitch(listOf(a), Trackers.Kind.APPLE, 1, -63, t0 + 60_000L) == null
                ok += Trackers.pickStitch(listOf(a), Trackers.Kind.APPLE, 1, -90, t0 + 6_000L) == null
                ok += Trackers.pickStitch(listOf(a), Trackers.Kind.TILE, null, -63, t0 + 6_000L) == null
                val follower = a.copy(last = t0 + 40 * 60_000L)
                ok += Trackers.level(Trackers.score(follower, 3, true)) == 2
                val pods = Trackers.Seen("BB", Trackers.Kind.APPLE, -80, -80, t0, t0 + 60_000L, 5, 3, 2, -80.0, false)
                ok += Trackers.level(Trackers.score(pods, 1, false)) == 0
                android.util.Log.i("HorusTest", "radar checks=${ok.count { it }}/${ok.size}" + ok.withIndex().filter { !it.value }.joinToString("") { " fail${it.index}" })
                val bk = mutableListOf<Boolean>()
                fun im(label: String) = EgApps.imitatesName(label)?.name
                bk += im("lnstaPay") == "InstaPay"
                bk += im("انستا باى") == "InstaPay"
                bk += im("Vodafone Kash") == "Vodafone Cash"
                bk += im("Orange Cach") == "Orange Cash"
                bk += im("البنك الاهلى المصرى") == "NBE Mobile"
                bk += im("Banque Misrr") == "Banque Misr"
                bk += im("Ϝawry") == null || im("Ϝawry") == "Fawry"
                bk += im("Calculator") == null
                bk += im("Telegram") == null
                bk += im("E-Money Wallet") == null
                bk += im("WhatsApp") == null
                bk += EgApps.certMismatch(setOf("AA11"), listOf("BB22"))
                bk += !EgApps.certMismatch(setOf("AA11"), listOf("aa11"))
                bk += !EgApps.certMismatch(null, listOf("BB22"))
                bk += !EgApps.certMismatch(emptySet(), listOf("BB22"))
                android.util.Log.i("HorusTest", "bank checks=${bk.count { it }}/${bk.size}" + bk.withIndex().filter { !it.value }.joinToString("") { " fail${it.index}" })
                // same vector as build_intel.py bloom(["evil.example", "phish.test", "cib-eg-login.com"])
                val bl = Bloom.from(org.json.JSONObject("""{"m":64,"k":15,"n":3,"bits":"rLTyntJKCik="}"""))
                val bo = listOf(bl?.has("evil.example") == true, bl?.has("phish.test") == true, bl?.has("cib-eg-login.com") == true,
                    bl?.has("good.example") == false, bl?.has("google.com") == false)
                android.util.Log.i("HorusTest", "intel bloom=${bo.count { it }}/${bo.size}")
                val p1 = UrlCheck.readPage("<html><title>البنك الأهلي المصري - تسجيل الدخول</title><form><input name=u><input type=\"password\" name=p></form></html>")
                val p2 = UrlCheck.readPage("<html><title>Card</title><form><input autocomplete=cc-number name=n><input name=cvv></form></html>")
                val p3 = UrlCheck.readPage("<html><title>أخبار اليوم</title><p>البنك الأهلي يرفع الفائدة</p></html>")
                val p4 = UrlCheck.readPage("<html><form><p>ادخل رمز التحقق المرسل</p><input autocomplete=one-time-code></form></html>")
                val pr = listOf(p1.password && p1.brand?.contains("NBE") == true, p2.card && !p2.password, !p3.password && !p3.card && !p3.code, p4.code && !p4.card)
                android.util.Log.i("HorusTest", "link page=${pr.count { it }}/${pr.size}" + pr.withIndex().filter { !it.value }.joinToString("") { " fail${it.index}" })
                // QR check: a code drawn here is read back and sorted; only a web address may count as a link
                val qrOk = mutableListOf<Boolean>()
                fun qrRound(t: String): String? {
                    val mtx = com.google.zxing.qrcode.QRCodeWriter().encode(t, com.google.zxing.BarcodeFormat.QR_CODE, 0, 0, mapOf(com.google.zxing.EncodeHintType.CHARACTER_SET to "UTF-8"))
                    val px = IntArray(mtx.width * mtx.height * 16)
                    val w = mtx.width * 4
                    for (y in 0 until mtx.height * 4) for (x in 0 until w) px[y * w + x] = if (mtx.get(x / 4, y / 4)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
                    return QrCheck.decode(px, w, mtx.height * 4)
                }
                qrOk += qrRound("https://nbe-eg.verify-account.top/login") == "https://nbe-eg.verify-account.top/login"
                qrOk += QrCheck.classify("https://instapay.eg").kind == QrCheck.Kind.LINK
                qrOk += QrCheck.classify("javascript:alert(1)").link == null
                qrOk += QrCheck.classify("WIFI:S:Free;T:nopass;;").wifiOpen
                android.util.Log.i("HorusTest", "qr checks=${qrOk.count { it }}/${qrOk.size}")
                android.util.Log.i("HorusTest", "studio alert-parse=" + (Studio.parseAlert("{\"active\":true,\"id\":\"t1\",\"text\":{\"en\":\"Test\"}}")?.id) + " inactive=" + Studio.parseAlert("{\"active\":false,\"id\":\"t2\",\"text\":{\"en\":\"x\"}}"))
            }
            if (i.getBooleanExtra("horus_dump", false)) Thread {
                val d = Collector.collect(this, false) { }
                val r = Analyzer.analyze(d, Intel.get(this))
                Collector.saveSnapshot(d, r)
                r.findings.forEach { f -> android.util.Log.i("HorusTest", "finding ${f.sev} ${f.key}") }
                Question.entries.forEach { q -> val fs = Questions.findings(r, q); android.util.Log.i("HorusTest", "question $q ${Questions.state(fs)} ${fs.size}") }
                r.doors.forEach { x -> android.util.Log.i("HorusTest", "door ${x.state} ${x.app}") }
                d.apps.filter { it.pkg == d.defaultSms || it.pkg == d.webView }.forEach { a -> android.util.Log.i("HorusTest", "door-app ${a.pkg} code=${a.versionCode} age=${Doors.age(a, d.atMillis, d.buildTime)}") }
                // the security-chip check ran without crashing; on the emulator it is software-attested, so it must say nothing
                android.util.Log.i("HorusTest", "attest status=${d.attest?.status} verdict=${r.verdict} basis=${r.basis.size}")
                // what Horus Guard saw while the test apps were installed (it was started before them)
                Guard.events().forEach { e -> android.util.Log.i("HorusTest", "guard ${e.kind} alert=${e.alert} ${e.pkgs.joinToString(",")}") }
                EgApps.found(d).forEach { f -> android.util.Log.i("HorusTest", "bankapp ${f.app.pkg} ${f.status}") }
                RepairCheck.compare(this, d)?.forEach { c -> android.util.Log.i("HorusTest", "repair ${c.sev} ${c.pkg ?: "-"} ${c.text}") }
                android.util.Log.i("HorusTest", "normalize link=" + ScamReports.normalize("link", "nbe-eg.verify.top/x") + " phone=" + ScamReports.normalize("phone", "010 1234 5678") + " bad=" + ScamReports.normalize("link", "hello"))
                android.util.Log.i("HorusTest", "dump-done")
            }.start()
            // QR check end to end: a code is drawn into a PNG, then read back through the same path as a shared picture
            if (i.getBooleanExtra("horus_qrfile", false)) {
                val mtx = com.google.zxing.qrcode.QRCodeWriter().encode("https://nbe-eg.verify-account.top/login", com.google.zxing.BarcodeFormat.QR_CODE, 600, 600)
                val bmp = android.graphics.Bitmap.createBitmap(mtx.width, mtx.height, android.graphics.Bitmap.Config.ARGB_8888)
                for (y in 0 until mtx.height) for (x in 0 until mtx.width) bmp.setPixel(x, y, if (mtx.get(x, y)) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
                val f = java.io.File(cacheDir, "qr-test.png")
                f.outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
                App.checkQr(android.net.Uri.fromFile(f), run = false)
                App.arrived++; App.screen = Screen.LINK
            }
            // app check end to end: an installed test app's own APK file is read like a shared file
            i.getStringExtra("horus_apkof")?.let { p ->
                try { App.checkApk(android.net.Uri.fromFile(java.io.File(packageManager.getApplicationInfo(p, 0).sourceDir))); App.screen = Screen.APK } catch (e: Exception) { }
            }
            if (i.getBooleanExtra("horus_testupdnotify", false)) UpdateCheck.post(this, UpdateInfo(BuildConfig.VERSION_CODE + 1, "1.0.${BuildConfig.VERSION_CODE + 1}", "", "", ""))
            if (i.getBooleanExtra("horus_fakeupdate", false)) App.update = UpdateInfo(BuildConfig.VERSION_CODE + 1, "1.0.${BuildConfig.VERSION_CODE + 1}", "https://github.com/Horus-ICT/horus-mobile-releases/releases/download/apk/HorusShield.apk", "0".repeat(64), "تجربة: شاشة التحديث")
        }
        if (i != null && i.getBooleanExtra("horus_open_review", false)) {
            i.removeExtra("horus_open_review")
            if (Mdr.offered) { App.screen = Screen.REVIEW; return }
        }
        if (i != null && i.getBooleanExtra("horus_open_accounts", false)) {
            i.removeExtra("horus_open_accounts")
            App.screen = Screen.ACCOUNTS
            return
        }
        // a Guard, network or bait alert: straight to what happened (only opens a screen, so no token is needed)
        val alertAt = i?.getLongExtra("horus_open_alert", 0L) ?: 0L
        if (i != null && alertAt > 0L) {
            i.removeExtra("horus_open_alert")
            App.alertAt = alertAt
            App.screen = Screen.TIMELINE
            if (BuildConfig.DEBUG) android.util.Log.i("HorusTest", "alert opened " + (Guard.events().firstOrNull { it.at == alertAt }?.kind ?: "unknown"))
            return
        }
        if (i != null && i.getBooleanExtra("horus_open_about", false)) {
            i.removeExtra("horus_open_about")
            App.screen = Screen.ABOUT
            App.checkUpdate(quiet = true)
            return
        }
        val openTok = i?.getStringExtra("horus_open_result")
        if (i != null && openTok != null) {
            i.removeExtra("horus_open_result")
            // a wrong token (another app guessing) is ignored and leaves the real notification working
            if (openTok != Prefs.str("openToken")) return
            Prefs.put("openToken", null)
            App.refreshFromPrefs()
            App.startScan(deep = true)
            return
        }
        if (i != null && i.action == Intent.ACTION_VIEW && (i.data?.scheme?.lowercase() ?: "") in listOf("http", "https")) {
            // a link the user tapped in WhatsApp, SMS or any app, with Horus Shield chosen as the browser.
            // The on-phone look-alike check runs first; if it finds nothing the full check runs at once
            // (it never connects to the phone itself or to devices on the local network).
            val link = i.data.toString().take(2048)
            App.linkResult = null
            App.msgResult = null
            App.qr = null; App.qrMsg = ""
            App.linkText = link
            App.linkLookAlike = UrlCheck.offline(link)
            App.linkTapped = true
            if (BuildConfig.DEBUG) android.util.Log.i("HorusTest", "tapped " + (App.linkLookAlike?.let { "lookalike ${it.host} as ${it.official}" } ?: "clean"))
            // no bank look-alike: run the full check at once, so the user never sees a "fine" that only covered banks
            if (App.linkLookAlike == null) App.checkLink(link)
            App.arrived++; App.screen = Screen.LINK
            i.action = Intent.ACTION_MAIN
            return
        }
        if (i != null && (i.action == Intent.ACTION_VIEW || i.action == Intent.ACTION_SEND) && i.type == "application/vnd.android.package-archive") {
            // an app file opened with or shared to Horus Shield: read on the phone, never installed
            @Suppress("DEPRECATION")
            val apk = (if (i.action == Intent.ACTION_VIEW) i.data else if (android.os.Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(Intent.EXTRA_STREAM, android.net.Uri::class.java) else i.getParcelableExtra<android.net.Uri>(Intent.EXTRA_STREAM)) ?: return
            App.checkApk(apk)
            App.screen = Screen.APK
            i.action = Intent.ACTION_MAIN
            return
        }
        if (i?.action != Intent.ACTION_SEND) return
        if (i.type?.startsWith("image/") == true) {
            // a picture shared to Horus Shield: its QR code is read on the phone; a link in it only fills the field
            @Suppress("DEPRECATION")
            val img = (if (android.os.Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(Intent.EXTRA_STREAM, android.net.Uri::class.java) else i.getParcelableExtra<android.net.Uri>(Intent.EXTRA_STREAM)) ?: return
            App.checkQr(img, run = false)
            App.arrived++; App.screen = Screen.LINK
            i.action = Intent.ACTION_MAIN
            return
        }
        val text = i.getStringExtra(Intent.EXTRA_TEXT) ?: return
        // the words of a shared message are read on the phone at once (nothing is sent). A link in it only fills
        // in the field: its check starts when the user taps Check link, so another app cannot make Horus Shield
        // send requests on its behalf
        val t = text.take(4000)
        App.linkResult = null
        App.qr = null; App.qrMsg = ""
        App.linkTapped = false; App.linkLookAlike = null
        // a link shared alone is not a message: no words to judge, so no verdict shows before the link is checked
        if (Sent.kind(t).words) App.checkMessage(t) else { App.msgText = ""; App.msgResult = null }
        App.linkText = (App.msgResult?.link ?: UrlCheck.extract(t) ?: "").take(2048)
        if (BuildConfig.DEBUG) android.util.Log.i("HorusTest", "shared " + App.msgResult?.verdict + " " + App.msgResult?.kinds?.joinToString(",") + " link=" + App.linkText.isNotEmpty())
        App.arrived++; App.screen = Screen.LINK
        i.action = Intent.ACTION_MAIN
    }
}
