/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Screen { HOME, PROTECT, SCANNING, RESULT, QUESTION, LINK, TOOLS, REPORTS, SETTINGS, REVIEW, ABOUT, LEGAL, ASK, BANKAPPS, REPAIR, WHATSAPP, TRACKERS, HELP, SCAMREPORT, TIMELINE, APK, EYES, ACCOUNTS, SCAMMED, HELPME }

/** App-wide state. Lives as long as the process, so a rotation or theme change keeps the scan. */
object App {
    val scope = MainScope()
    lateinit var ctx: Context

    var screen by mutableStateOf(Screen.HOME)
    private val origins = setOf(Screen.HOME, Screen.PROTECT, Screen.TOOLS, Screen.SETTINGS, Screen.RESULT, Screen.QUESTION, Screen.LINK, Screen.HELPME, Screen.SCAMMED)
    private val openedFrom = HashMap<Screen, Screen>()
    /** where the back arrow of the current screen returns to: the page it was opened from */
    val back: Screen get() = openedFrom[screen] ?: Screen.TOOLS
    /** the question of the report that is open; null = all the steps in order */
    var question: Question? by mutableStateOf(null)
    fun openQuestion(q: Question?) { question = q; screen = Screen.QUESTION }
    /** Opens a service. From another service (not a page that lists them), back returns to where that one was opened. */
    fun go(s: Screen) { if (s != screen) openedFrom[s] = if (screen in origins) screen else back; screen = s }
    /** "Send something to Horus", empty. */
    fun openSend() { linkText = ""; linkResult = null; msgResult = null; qr = null; qrMsg = ""; linkTapped = false; linkLookAlike = null; go(Screen.LINK) }
    /** Checks what the person pasted: a link, the words of a message, or both. */
    fun checkSent(text: String) {
        if (linkBusy || text.isBlank()) return
        val k = Sent.kind(text)
        qr = null; qrMsg = ""; linkResult = null; msgResult = null; linkTapped = false; linkLookAlike = null
        if (k.words) checkMessage(text.take(4000))
        if (k.link) checkLink(text.take(4000)) else linkText = text.take(4000)
        if (BuildConfig.DEBUG) android.util.Log.i("HorusTest", "sent link=${k.link} words=${k.words}")
    }
    /** the launch screen with the logo, shown once per process start */
    var splash by mutableStateOf(true)
    /** true until the first-start screen (language, what the app does) has been passed once */
    var welcome by mutableStateOf(false)
    /** the time of the alert whose notification was tapped; the timeline shows that event first (0 = none) */
    var alertAt by mutableStateOf(0L)
    /** the timeline opened from a notification goes back to Home, not to a report */
    val timelineBack: Screen get() = if (result != null && alertAt == 0L) Screen.RESULT else Screen.HOME
    var scanStep by mutableIntStateOf(0)
    var device: DeviceData? by mutableStateOf(null)
    var result: ScanResult? by mutableStateOf(null)
    var lastScore by mutableStateOf<Int?>(null)
    var lastScanAt by mutableStateOf(0L)
    var lastVerdict by mutableStateOf<String?>(null)
    var scanDeep by mutableStateOf(false)
    var autoHours by mutableIntStateOf(0)
    var usageAccess by mutableStateOf(false)
    var rootDetected by mutableStateOf(false)
    var rootOn by mutableStateOf(false)
    var rootBusy by mutableStateOf(false)
    var rootMsg by mutableStateOf("")
    var rootUndo by mutableStateOf(listOf<RootScan.Undo>())
    var notifyAllowed by mutableStateOf(true)

    var linkText by mutableStateOf("")
    /** goes up when another app hands something over, so the page starts from its top and the answer is on screen */
    var arrived by mutableIntStateOf(0)
    var linkBusy by mutableStateOf(false)
    var linkResult: UrlResult? by mutableStateOf(null)
    /** set when the link arrived because the user tapped it in another app (Horus Shield chosen as the browser) */
    var linkTapped by mutableStateOf(false)
    /** instant on-phone result for a tapped link: the bank or wallet the site pretends to be */
    var linkLookAlike: UrlCheck.LookAlike? by mutableStateOf(null)
    /** Horus Shield is the app that opens links, so every tapped link is checked first */
    var linkGuard by mutableStateOf(false)
    /** a message shared to Horus Shield (SMS, WhatsApp) and what its words ask for; read on the phone only */
    var msgText by mutableStateOf("")
    var msgResult: MsgCheck.Result? by mutableStateOf(null)

    /** what the last QR picture held ([qrMsg] says when no code was found); read on the phone only */
    var qr: QrCheck.Payload? by mutableStateOf(null)
    var qrBusy by mutableStateOf(false)
    var qrMsg by mutableStateOf("")

    /**
     * Reads a QR code from a picture. [run] = the person picked the picture in Horus Shield, so a link in it is
     * checked at once; a picture shared from another app only fills the field (another app must not be able to
     * make Horus Shield send requests). Words in the code go to the message check, which stays on the phone.
     */
    fun checkQr(uri: android.net.Uri, run: Boolean) {
        if (qrBusy) return
        qrBusy = true; qr = null; qrMsg = ""; linkResult = null; msgResult = null; linkTapped = false; linkLookAlike = null
        scope.launch {
            val text = withContext(Dispatchers.IO) { readQr(uri) }
            qrBusy = false
            if (BuildConfig.DEBUG) android.util.Log.i("HorusTest", "qr " + (text?.let { QrCheck.classify(it).kind } ?: "none"))
            if (text == null) {
                qrMsg = L.t("لم نجد كود QR واضحًا في الصورة. صوّره من قريب وفي إضاءة جيدة، أو اقصص الصورة حول الكود.", "ملقيناش كود QR واضح في الصورة. صوّره من قريب وفي نور كويس، أو قص الصورة حوالين الكود.",
                    "No clear QR code was found in the picture. Take it closer and in good light, or crop the picture around the code.")
                return@launch
            }
            val p = QrCheck.classify(text)
            qr = p
            when (p.kind) {
                QrCheck.Kind.LINK -> { linkText = p.link!!.take(2048); if (p.text.trim() != p.link) checkMessage(p.text); if (run) checkLink(linkText) }
                QrCheck.Kind.TEXT, QrCheck.Kind.SMS -> { linkText = ""; checkMessage(p.text) }
                else -> linkText = ""
            }
        }
    }

    /** Loads the picture small enough to read quickly (longest side about 1600 px) and decodes the code in it. */
    private fun readQr(uri: android.net.Uri): String? = try {
        val cr = ctx.contentResolver
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 1600) sample *= 2
        val bmp = cr.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }) }
        if (bmp == null) null else {
            val px = IntArray(bmp.width * bmp.height)
            bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
            QrCheck.decode(px, bmp.width, bmp.height).also { bmp.recycle() }
        }
    } catch (e: Exception) { null } catch (e: OutOfMemoryError) { null }
    /** "Check an app before you install it": what the last APK file holds and the verdict; read on the phone only */
    var apkFacts: ApkCheck.Facts? by mutableStateOf(null)
    var apkResult: ApkCheck.Result? by mutableStateOf(null)
    var apkBusy by mutableStateOf(false)
    var apkMsg by mutableStateOf("")

    /**
     * Copies the chosen or shared APK into the app's cache (at most 300 MB), reads it with the package manager
     * without installing it, judges it, then deletes the copy. Nothing is sent anywhere.
     */
    fun checkApk(uri: android.net.Uri) {
        if (apkBusy) return
        apkBusy = true; apkFacts = null; apkResult = null; apkMsg = ""
        scope.launch {
            val f = withContext(Dispatchers.IO) { readApk(uri) }
            if (f == null) {
                apkMsg = L.t("تعذّرت قراءة الملف كتطبيق أندرويد. تأكد أنه ملف APK كامل وليس رابطًا أو ملفًا مضغوطًا.", "مقدرناش نقرا الملف كتطبيق أندرويد. اتأكد إنه ملف APK كامل مش لينك ولا ملف مضغوط.",
                    "The file could not be read as an Android app. Make sure it is a complete APK file, not a link or an archive.")
            } else {
                val i = intel ?: withContext(Dispatchers.IO) { Intel.get(ctx) }.also { intel = it }
                apkFacts = f
                apkResult = ApkCheck.judge(f, i, EgApps.pins())
            }
            if (BuildConfig.DEBUG) android.util.Log.i("HorusTest", "apk " + (apkResult?.verdict ?: "unreadable") + " " + (f?.pkg ?: "-") + " brand=" + apkResult?.brand + (f?.shape?.let { " hidden=${it.hidden} carried=${it.carried.size} tampered=${it.tampered.size}" } ?: ""))
            apkBusy = false
        }
    }

    @Suppress("DEPRECATION")
    private fun readApk(uri: android.net.Uri): ApkCheck.Facts? {
        val dir = java.io.File(ctx.cacheDir, "apkcheck").apply { mkdirs() }
        val file = java.io.File(dir, "check.apk")
        try {
            val md = java.security.MessageDigest.getInstance("SHA-256")
            var total = 0L
            ctx.contentResolver.openInputStream(uri)?.use { inp ->
                file.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = inp.read(buf); if (n < 0) break
                        total += n; if (total > 300L * 1024 * 1024) return null
                        md.update(buf, 0, n); out.write(buf, 0, n)
                    }
                }
            } ?: return null
            val pm = ctx.packageManager
            var flags = android.content.pm.PackageManager.GET_PERMISSIONS or android.content.pm.PackageManager.GET_SERVICES or android.content.pm.PackageManager.GET_RECEIVERS or
                android.content.pm.PackageManager.GET_ACTIVITIES or android.content.pm.PackageManager.GET_PROVIDERS
            flags = flags or (if (android.os.Build.VERSION.SDK_INT >= 28) android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES else android.content.pm.PackageManager.GET_SIGNATURES)
            val pi = pm.getPackageArchiveInfo(file.path, flags) ?: return null
            val ai = pi.applicationInfo
            val label = if (ai != null) { ai.sourceDir = file.path; ai.publicSourceDir = file.path; ai.loadLabel(pm).toString() } else pi.packageName
            val sigs: Array<android.content.pm.Signature>? = if (android.os.Build.VERSION.SDK_INT >= 28) pi.signingInfo?.let { si -> if (si.hasMultipleSigners()) si.apkContentsSigners else si.signingCertificateHistory } else pi.signatures
            val cf = java.security.cert.CertificateFactory.getInstance("X.509")
            val certs = sigs.orEmpty().map { sg ->
                val b = sg.toByteArray()
                val sha1 = java.security.MessageDigest.getInstance("SHA-1").digest(b).joinToString("") { "%02X".format(it) }
                val x = try { cf.generateCertificate(java.io.ByteArrayInputStream(b)) as java.security.cert.X509Certificate } catch (e: Exception) { null }
                Triple(sha1, x?.subjectX500Principal?.name ?: "", x?.let { SignerId.of(it) } ?: "")
            }
            fun bound(perm: String, list: Array<out android.content.pm.ComponentInfo>?) = list.orEmpty().any { c ->
                when (c) { is android.content.pm.ServiceInfo -> c.permission == perm; is android.content.pm.ActivityInfo -> c.permission == perm; else -> false }
            }
            // the classes the manifest names, except those of optional modules, which are not in this file
            // (one typed loop per kind: mixing the kinds in one list made the shrunk build fail Android's code check at start)
            val classes = ArrayList<String>()
            if (ai != null && ai.flags and android.content.pm.ApplicationInfo.FLAG_HAS_CODE != 0) {
                ai.className?.let { classes.add(it) }
                pi.activities?.forEach { c: android.content.pm.ActivityInfo -> if (c.splitName == null) classes.add(c.targetActivity ?: c.name) }
                pi.receivers?.forEach { c: android.content.pm.ActivityInfo -> if (c.splitName == null) classes.add(c.name) }
                pi.services?.forEach { c: android.content.pm.ServiceInfo -> if (c.splitName == null) classes.add(c.name) }
                pi.providers?.forEach { c: android.content.pm.ProviderInfo -> if (c.splitName == null) classes.add(c.name) }
            }
            return ApkCheck.Facts(
                pkg = pi.packageName, label = label.take(100), version = pi.versionName ?: "",
                perms = pi.requestedPermissions.orEmpty().toSet(),
                accessibility = bound("android.permission.BIND_ACCESSIBILITY_SERVICE", pi.services),
                notifListener = bound("android.permission.BIND_NOTIFICATION_LISTENER_SERVICE", pi.services),
                deviceAdmin = bound("android.permission.BIND_DEVICE_ADMIN", pi.receivers),
                certSha1 = certs.map { it.first }, certSubjects = certs.map { it.second }, signerIds = certs.map { it.third }.filter { it.isNotEmpty() },
                sha256 = md.digest().joinToString("") { "%02x".format(it) },
                shape = ApkFile.read(file, classes),
            )
        } catch (e: Exception) { return null } catch (e: OutOfMemoryError) { return null }
        finally { file.delete() }
    }

    fun checkMessage(text: String) {
        msgText = text
        val reported = (intel?.communityPhones ?: emptySet()) + ScamReports.list().filter { it.kind == "phone" }.map { it.value }
        msgResult = MsgCheck.check(text, reported)
    }

    var intel: IntelData? by mutableStateOf(null)
    var intelBusy by mutableStateOf(false)
    var intelMsg by mutableStateOf("")

    var update: UpdateInfo? by mutableStateOf(null)
    var updateBusy by mutableStateOf(false)
    var updateProgress by mutableIntStateOf(-1)
    var updateMsg by mutableStateOf("")
    var needInstallPermission by mutableStateOf(false)

    /** "system", "dark" or "light" */
    var theme by mutableStateOf("dark")
    /** true right after a scan finishes, so the result screen plays the stamp once */
    var justScanned by mutableStateOf(false)
    /** protection score of the scan before the one on screen */
    var scoreBefore by mutableStateOf<Int?>(null)

    // repair check
    var repairBusy by mutableStateOf(false)
    var repairSavedAt by mutableStateOf(0L)
    var repairChanges: List<RepairCheck.Change>? by mutableStateOf(null)
    /** the repair witness: what was opened between saving the state and getting the phone back; read on request, never stored */
    var repairSeen: RepairWatch.Report? by mutableStateOf(null)
    // bank apps screen: a quick read of the phone, no full scan needed
    var bankApps: List<EgApps.Found>? by mutableStateOf(null)
    var bankWatchers: List<EgApps.Watcher> by mutableStateOf(emptyList())
    // scam reports
    var reportsVersion by mutableIntStateOf(0)
    var reportMsg by mutableStateOf("")
    /** a link or number handed over from a check result, so "report it" opens the form already filled in: kind to value */
    var reportPrefill: Pair<String, String>? by mutableStateOf(null)

    /** Opens the scam report form with this link or number already typed in. */
    fun reportFrom(kind: String, value: String) { reportMsg = ""; reportPrefill = kind to value; go(Screen.SCAMREPORT) }

    fun chooseTheme(t: String) { theme = t; Prefs.put("theme", t) }

    fun init(c: Context) {
        ctx = c.applicationContext
        Prefs.init(ctx)
        L.load()
        Studio.load(ctx)
        scope.launch {
            val a = withContext(Dispatchers.IO) { Studio.fetchAlert() }
            Studio.alert = a?.takeIf { !Studio.dismissed(it) }
            withContext(Dispatchers.IO) { Control.fetch(); Canary.check(ctx) }
        }
        theme = Prefs.str("theme") ?: "dark"
        Prefs.put("useCounts", null)   // which services were opened was counted for Home's tiles, which are gone
        if (Prefs.str("welcomed") == null) {
            // people who used the app before this screen existed skip it
            if (Prefs.str("lang") != null || Prefs.long("lastScanAt") > 0L || Prefs.str("lastScore") != null) Prefs.put("welcomed", "1")
            else {
                welcome = true
                // first guess only; nothing is saved until the person presses Start
                if (java.util.Locale.getDefault().language == "ar") L.lang = "eg"
            }
        }
        lastScore = Prefs.str("lastScore")?.toIntOrNull()
        lastScanAt = Prefs.long("lastScanAt")
        lastVerdict = Prefs.str("lastVerdict")
        scope.launch { val kept = withContext(Dispatchers.IO) { LastReport.load(ctx) }; if (result == null && screen != Screen.SCANNING) result = kept }
        autoHours = AutoScan.hours()
        rootOn = RootScan.enabled()
        rootUndo = RootScan.undoList()
        scope.launch { rootDetected = withContext(Dispatchers.IO) { RootScan.looksRooted(ctx) } }
        if (intel == null) scope.launch {
            intel = withContext(Dispatchers.IO) { Intel.get(ctx) }
            val age = intel?.let { Intel.ageDays(it) } ?: 99
            val checked = Prefs.long("intelChecked")
            if (Intel.dueForUpdate(age, Intel.metered(ctx)) && System.currentTimeMillis() - checked > 6 * 3600_000L) updateIntel(quiet = true)
        }
        maybeCheckUpdate()
        UpdateCheck.schedule(ctx)
        IntelWork.schedule(ctx)
        repairSavedAt = RepairCheck.savedAt(ctx)
        if (ScamReports.list().any { !it.sent }) scope.launch { if (withContext(Dispatchers.IO) { ScamReports.sendPending() } > 0) reportsVersion++ }
        // evidence files hold full system logs: never keep them longer than a day
        scope.launch(Dispatchers.IO) {
            val old = System.currentTimeMillis() - 24 * 3600_000L
            listOf("evidence", "updates").forEach { d -> java.io.File(ctx.cacheDir, d).listFiles()?.forEach { if (it.lastModified() < old) it.delete() } }
        }
    }

    /** Leaves the first-start screen for good, keeping the language shown on it. */
    fun finishWelcome() {
        Prefs.put("lang", L.lang)
        Prefs.put("welcomed", "1")
        welcome = false
        if (BuildConfig.DEBUG) android.util.Log.i("HorusTest", "welcome done lang=" + L.lang)
    }

    fun setLang(code: String) {
        L.lang = if (code in listOf("en", "ar", "eg")) code else "en"
        Prefs.put("lang", L.lang)
        val d = device; val i = intel
        if (d != null && i != null) { result = Analyzer.analyze(d, i).also { LastReport.save(ctx, it) } }
        else result = LastReport.load(ctx) // a kept report is in one language; in another it is not shown
    }

    /** Removes the kept report and what was read for it. The score and date of earlier scans stay (History). */
    fun forgetReport() { result = null; device = null; question = null; LastReport.delete(ctx) }

    fun refreshFromPrefs() {
        lastScore = Prefs.str("lastScore")?.toIntOrNull()
        lastScanAt = Prefs.long("lastScanAt")
        lastVerdict = Prefs.str("lastVerdict")
    }

    fun setAuto(h: Int) {
        autoHours = h
        AutoScan.apply(ctx, h)
    }

    // ---------------------------------------------------------------- check again after a fix
    /** The finding the person went to fix from the report, and when; checked again when they come back. */
    private var fixing: Finding? = null
    private var fixingAt = 0L
    var fixNote by mutableStateOf<String?>(null)
    var fixOk by mutableStateOf(false)
    var rechecking by mutableStateOf(false)

    fun beginFix(f: Finding) { fixing = f; fixingAt = System.currentTimeMillis(); fixNote = null }

    /** Back from Settings: run the same kind of scan again, quietly, and say whether that finding is gone. */
    fun recheck() {
        val f = fixing ?: return
        if (System.currentTimeMillis() - fixingAt > 20 * 60_000L || (screen != Screen.RESULT && screen != Screen.QUESTION) || rechecking) return
        fixing = null
        val deep = result?.deep == true
        rechecking = true
        scope.launch {
            val i = intel ?: withContext(Dispatchers.IO) { Intel.get(ctx) }.also { intel = it }
            val d = withContext(Dispatchers.IO) { Collector.collect(ctx, deep) { } }
            val r = withContext(Dispatchers.Default) { Analyzer.analyze(d, i) }
            device = d; result = r
            withContext(Dispatchers.IO) { LastReport.save(ctx, r) }
            lastScore = r.score; lastScanAt = r.atMillis; lastVerdict = r.verdict
            Prefs.put("lastScore", r.score.toString()); Prefs.putLong("lastScanAt", r.atMillis); Prefs.put("lastVerdict", r.verdict)
            fixOk = r.findings.none { it.key == f.key }
            fixNote = if (fixOk) L.t("تم: لم يعد يظهر \"${f.title}\"", "تمام: \"${f.title}\" مبقاش موجود", "Done: \"${f.title}\" is gone")
                else L.t("ما زال موجودًا: \"${f.title}\". جرّب الخطوة مرة أخرى أو افتح التفاصيل.", "لسه موجود: \"${f.title}\". جرّب الخطوة تاني أو افتح التفاصيل.", "Still there: \"${f.title}\". Try the step again or open the details.")
            rechecking = false
        }
    }

    fun startScan(deep: Boolean = true) {
        if (screen == Screen.SCANNING) return
        scanDeep = deep
        screen = Screen.SCANNING
        scanStep = 0
        scope.launch {
            val started = System.currentTimeMillis()
            val i = intel ?: withContext(Dispatchers.IO) { Intel.get(ctx) }.also { intel = it }
            val d = withContext(Dispatchers.IO) { Collector.collect(ctx, deep) { step -> scope.launch { scanStep = step } } }
            val r = withContext(Dispatchers.Default) { Analyzer.analyze(d, i) }
            val wait = 1800 - (System.currentTimeMillis() - started)
            if (wait > 0) delay(wait)
            withContext(Dispatchers.IO) { Collector.saveSnapshot(d, r); LastReport.save(ctx, r) }
            device = d; result = r
            lastScore = r.score; lastScanAt = r.atMillis
            Prefs.put("lastScore", r.score.toString()); Prefs.putLong("lastScanAt", r.atMillis)
            lastVerdict = r.verdict; Prefs.put("lastVerdict", r.verdict)
            scoreBefore = History.list().firstOrNull()?.score
            History.add(r, auto = false)
            scope.launch(Dispatchers.IO) { Mdr.afterScan(d, r) } // only if the person allowed the summary
            justScanned = true
            screen = Screen.RESULT
        }
    }

    fun checkLink(text: String) {
        if (linkBusy || text.isBlank()) return
        linkText = text
        linkBusy = true
        linkResult = null
        scope.launch {
            val i = intel ?: withContext(Dispatchers.IO) { Intel.get(ctx) }.also { intel = it }
            var r = withContext(Dispatchers.IO) { UrlCheck.check(text, i, connected = { Intel.connected(ctx) }) }
            if (r.ok && r.domain.isNotEmpty() && ScamReports.reportedDomain(r.domain)) r = r.copy(
                verdict = if (r.verdict == "danger") "danger" else "suspicious",
                signals = listOf(Signal("bad", L.t("أنت أبلغت عن هذا الموقع من قبل على أنه احتيال.", "إنت بلّغت عن الموقع ده قبل كده إنه نصب.", "You reported this site as a scam before."))) + r.signals,
            )
            linkResult = r
            linkBusy = false
        }
    }

    /** Reads the phone (quick, no deep scan) and fills the bank apps screen. */
    fun loadBankApps() {
        scope.launch {
            val d = withContext(Dispatchers.IO) { Collector.collect(ctx, false) { } }
            bankApps = withContext(Dispatchers.Default) { EgApps.found(d) }
            bankWatchers = withContext(Dispatchers.Default) { EgApps.watchers(d) }
        }
    }

    /** the map of eyes, read again each time it is opened (null while reading) */
    var eyes: List<Eyes.Eye>? by mutableStateOf(null)
    var eyesNet by mutableStateOf(listOf<String>())
    fun loadEyes() {
        scope.launch {
            val d = withContext(Dispatchers.IO) { Collector.collect(ctx, false) { } }
            eyesNet = Eyes.network(d)
            eyes = Eyes.build(d) { Analyzer.isSideloaded(it, ctx.packageName) }
            if (BuildConfig.DEBUG) android.util.Log.i("HorusTest", "eyes " + eyes?.joinToString(" ") { e -> e.kind.name + "=" + e.who.joinToString(",") { it.pkg } } + " keyboard=" + d.keyboard)
        }
    }

    fun repairSave() {
        if (repairBusy) return
        repairBusy = true
        scope.launch {
            withContext(Dispatchers.IO) { val d = Collector.collect(ctx, false) { }; RepairCheck.save(ctx, d) }
            repairSavedAt = RepairCheck.savedAt(ctx); repairChanges = null; repairSeen = null
            repairBusy = false
        }
    }

    fun repairCompare() {
        if (repairBusy) return
        repairBusy = true
        scope.launch {
            repairChanges = withContext(Dispatchers.IO) { val d = Collector.collect(ctx, false) { }; RepairCheck.compare(ctx, d) }
            repairBusy = false
        }
    }

    /** [backAt]: when the person says they got the phone back, so their own use is not counted. */
    fun repairLook(backAt: Long) {
        val from = repairSavedAt
        scope.launch { repairSeen = withContext(Dispatchers.IO) { RepairWatch.read(ctx, from, backAt) } }
    }

    fun repairClear() { RepairCheck.clear(ctx); repairSavedAt = 0L; repairChanges = null; repairSeen = null }

    fun report(kind: String, value: String, channel: String) {
        ScamReports.add(kind, value, channel)
        reportsVersion++
        reportMsg = L.t("جارٍ الإرسال...", "بيبعت...", "Sending...")
        scope.launch {
            val n = withContext(Dispatchers.IO) { ScamReports.sendPending() }
            reportsVersion++
            reportMsg = if (n > 0) L.t("وصل البلاغ. شكرًا لأنك تحمي غيرك.", "البلاغ وصل. شكرًا إنك بتحمي غيرك.", "Report received. Thank you for protecting others.")
                else L.t("حُفظ البلاغ على هاتفك، وسيُرسل تلقائيًا عند توفر الاتصال.", "البلاغ اتحفظ على موبايلك، وهيتبعت لوحده أول ما النت يبقى متاح.", "Saved on your phone. It will be sent automatically when a connection is available.")
        }
    }

    fun updateIntel(quiet: Boolean = false) {
        if (intelBusy) return
        intelBusy = true
        if (!quiet) intelMsg = ""
        scope.launch {
            val before = intel?.generatedAt ?: ""
            val err = withContext(Dispatchers.IO) { Intel.update(ctx, Intel.metered(ctx)) }
            intel = withContext(Dispatchers.IO) { Intel.get(ctx) }
            if (!quiet) intelMsg = when {
                err == "badsig" -> L.t("توقيع الملف الذي نُزّل غير سليم، لذا رُفض.", "الملف اللي نزل توقيعه مش سليم، فاترفض.", "The downloaded file failed the signature check and was rejected.")
                err != null -> L.t("تعذّر الوصول إلى خادم التحديث. تحقق من اتصالك بالإنترنت.", "مقدرناش نوصل لسيرفر التحديث. اتأكد من النت.", "Could not reach the update server. Check your connection.")
                (intel?.generatedAt ?: "") == before -> L.t("قاعدة التهديدات محدّثة بالفعل.", "قاعدة التهديدات محدّثة بالفعل.", "Threat intel is already up to date.")
                else -> L.t("حُدّثت قاعدة التهديدات.", "اتحدّثت قاعدة التهديدات.", "Threat intel updated.")
            }
            intelBusy = false
        }
    }

    /** Called on every app open; asks GitHub at most every 30 minutes. */
    fun maybeCheckUpdate() {
        if (update == null && System.currentTimeMillis() - Prefs.long("updateChecked") > 30 * 60_000L) checkUpdate(quiet = true)
    }

    fun checkUpdate(quiet: Boolean = false) {
        if (!BuildConfig.SELF_UPDATE || updateBusy) return
        updateBusy = true
        if (!quiet) updateMsg = ""
        scope.launch {
            val r = withContext(Dispatchers.IO) { try { Result.success(Updater.check()) } catch (e: Exception) { Result.failure(e) } }
            r.onSuccess { info ->
                update = info
                // seen in the app already, so the background check will not notify for it again
                if (info != null) Prefs.put("notifiedUpdate", info.code.toString())
                if (!quiet && info == null) updateMsg = L.t("لديك أحدث نسخة.", "عندك آخر نسخة.", "You have the latest version.")
            }.onFailure { if (!quiet) updateMsg = L.t("تعذّر الوصول إلى خادم التحديث. تحقق من اتصالك بالإنترنت.", "مقدرناش نوصل لسيرفر التحديث. اتأكد من النت.", "Could not reach the update server. Check your connection.") }
            updateBusy = false
        }
    }

    /** Download, verify and open Android's installer. Asks for the install permission first if needed. */
    fun installUpdate() {
        val info = update ?: return
        if (!BuildConfig.SELF_UPDATE || updateBusy) return
        if (!Updater.canInstall(ctx)) { needInstallPermission = true; return }
        needInstallPermission = false
        updateBusy = true; updateProgress = 0; updateMsg = ""
        scope.launch {
            val r = withContext(Dispatchers.IO) {
                try { Result.success(Updater.download(ctx, info) { p -> scope.launch { updateProgress = p } }) } catch (e: Exception) { Result.failure(e) }
            }
            updateBusy = false; updateProgress = -1
            r.onSuccess { f ->
                try { Updater.install(ctx, f) } catch (e: Exception) { updateMsg = L.t("تعذّر فتح شاشة التثبيت.", "مقدرناش نفتح شاشة التسطيب.", "Could not open the installer.") }
            }.onFailure { e ->
                updateMsg = if (e.message == "sha") L.t("الملف الذي نُزّل لا يطابق النسخة الرسمية، لذا رُفض ولم يُثبَّت.", "الملف اللي نزل مش مطابق للنسخة الرسمية، فاترفض ومتسطّبش.", "The download did not match the official build, so it was rejected and not installed.")
                else L.t("لم يكتمل التنزيل بشكل صحيح. حاول مرة أخرى.", "التنزيل موقفش صح. جرّب تاني.", "The download did not finish. Try again.")
            }
        }
    }

    // ------------------------------------------------------------------ root mode
    fun enableRoot() {
        if (rootBusy) return
        rootBusy = true; rootMsg = ""
        scope.launch {
            val ok = withContext(Dispatchers.IO) { Su.granted() }
            if (ok) { Prefs.put("rootMode", "1"); rootOn = true; rootMsg = L.t("فُعّل وضع Root، وسيستخدمه الفحص العميق التالي.", "وضع Root اتفعّل. الفحص العميق الجاي هيستخدمه.", "Root mode is on. The next deep scan will use it.") }
            else rootMsg = L.t("رُفضت صلاحية Root أو أنها غير موجودة. إن كان لديك Magisk، فافتحه واسمح لـ Horus Shield من Superuser.", "صلاحية Root اترفضت أو مش موجودة. لو عندك Magisk، افتحه واسمح لـ Horus Shield من Superuser.", "Root access was refused or is not available. If you use Magisk, open it and allow Horus Shield under Superuser.")
            rootBusy = false
        }
    }

    fun disableRoot() { Prefs.put("rootMode", null); rootOn = false; rootMsg = "" }

    /** Runs a root response action after the user confirmed it; returns through rootMsg. */
    fun rootAction(fx: Fix, pkg: String) {
        if (rootBusy) return
        rootBusy = true
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                when (fx) {
                    Fix.ROOT_STOP -> RootScan.stop(pkg)
                    Fix.ROOT_DISABLE -> RootScan.disable(pkg)
                    Fix.ROOT_BLOCKNET -> {
                        val uid = try { ctx.packageManager.getApplicationInfo(pkg, 0).uid } catch (e: Exception) { -1 }
                        uid >= 10000 && RootScan.blockNet(pkg, uid)
                    }
                    else -> false
                }
            }
            rootUndo = RootScan.undoList()
            rootMsg = if (ok) L.t("نُفّذ على $pkg.", "اتنفّذ على $pkg.", "Done for $pkg.") else L.t("لم يُنفَّذ. تأكد من أن Horus Shield ما زال مسموحًا له بصلاحية Root.", "متنفّذش. اتأكد إن Horus Shield لسه مسموحله بـ Root.", "It did not work. Make sure Horus Shield still has root access.")
            rootBusy = false
        }
    }

    fun rootUndoAction(u: RootScan.Undo) {
        if (rootBusy) return
        rootBusy = true
        scope.launch {
            val ok = withContext(Dispatchers.IO) { RootScan.undo(u.kind, u.pkg, u.uid) }
            rootUndo = RootScan.undoList()
            rootMsg = if (ok) L.t("أُعيد: ${u.pkg}", "اترجع: ${u.pkg}", "Restored: ${u.pkg}") else L.t("تعذّرت الإعادة.", "مقدرناش نرجّعه.", "Could not restore it.")
            rootBusy = false
        }
    }

    fun exportEvidence(c: Context) {
        if (rootBusy) return
        rootBusy = true; rootMsg = L.t("جارٍ جمع السجلات...", "بيجمع السجلات...", "Collecting logs...")
        scope.launch {
            val summary = result?.let { Actions.summary(it, device) } ?: ""
            val i = withContext(Dispatchers.IO) { try { RootScan.exportEvidence(ctx, summary) } catch (e: Exception) { null } }
            rootBusy = false
            if (i == null) rootMsg = L.t("تعذّر جمع السجلات.", "مقدرناش نجمع السجلات.", "Could not collect the logs.")
            else { rootMsg = ""; try { c.startActivity(i) } catch (e: Exception) { } }
        }
    }
}
