/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

import org.json.JSONArray
import java.util.concurrent.TimeUnit

/** The oldest safe version of an app, from the signed threat pack: [minCode] is compared with the versionCode, or [minName] with the version's name. */
data class AppFloor(
    val pkg: String,
    val minCode: Long,
    /** When the fix came out and who described the flaw, shown as evidence. */
    val fixed: String,
    val ref: String,
    /** Only matters when this app is the phone's SMS app (it does not receive anything otherwise). */
    val smsOnly: Boolean = false,
    /** Needs no tap from the person. */
    val zeroClick: Boolean = false,
    /** Used in real attacks: only then does the verdict become "exposed". */
    val exploited: Boolean = false,
    /** The version as the store shows it ("2.26.7.11"), for makers that publish that and not the versionCode; [minCode] is 0 then. */
    val minName: String = "",
) {
    /** True only when the app's version was read and is lower. */
    fun above(a: AppInfo): Boolean {
        if (minName.isEmpty()) return a.versionCode in 1 until minCode
        val x = Doors.parts(a.version) ?: return false; val y = Doors.parts(minName) ?: return false
        for (i in 0 until maxOf(x.size, y.size)) { val c = x.getOrElse(i) { 0L }.compareTo(y.getOrElse(i) { 0L }); if (c != 0) return c < 0 }
        return false
    }
}

/** One way content from a stranger reaches the phone, and whether what opens it is up to date. */
data class Door(val label: String, val app: String, val state: CheckState, val detail: String)

/**
 * "Where a stranger could get in": the apps that open messages, pictures, sound and web pages sent by people the owner
 * does not know, often before he looks at them. Three questions, all answered on the phone:
 *  1. Is one of them older than the fix of a published flaw? (the pack's list; a finding)
 *  2. Have they all stopped updating? Apps that get a new version every week or two, none of them touched for
 *     [STALLED_DAYS] days, mean automatic updates are off: one cause, one finding, and it needs no list.
 *  3. One of them alone is old: a line in the report, not a finding. Age is not proof of a flaw.
 * An open door is not proof that anyone came in, and nothing here says so.
 */
object Doors {
    internal const val STALLED_DAYS = 45
    internal const val OLD_DAYS = 60
    private const val PLAY = "com.android.vending"
    private const val GMESSAGES = "com.google.android.apps.messaging"
    /** Files on the system partition carry a fixed date (2009); such an app is as old as the system image. */
    private val FIXED_DATE = TimeUnit.DAYS.toMillis(365L * 45)   // 2014-12-21

    /** Apps with a new version every week or two on Google Play: the only ones whose age says something. */
    private val chats = listOf("com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger", "com.facebook.orca")
    private val webViews = setOf("com.google.android.webview", "com.android.chrome", "com.google.android.trichromelibrary")
    /** On older phones Chrome does this one's work and it sits unused, so its age matters only when it is the one in use. */
    private const val WEBVIEW = "com.google.android.webview"
    private const val CHROME = "com.android.chrome"
    private const val GMAIL = "com.google.android.gm"
    private val oftenUpdated = (chats + webViews + GMAIL + GMESSAGES).toSet()

    /** Shipped with the app, used until a pack that has its own list arrives. */
    val BUILTIN = listOf(
        // Build 328483 checks attachment names for everyone; earlier ones could be made to run code by a message alone.
        AppFloor(GMESSAGES, 328_483_000L, "2026-11", "towerofhanoi.it, 2026-12-21", smsOnly = true, zeroClick = true),
    )

    private val DOTTED = Regex("^\\d{1,9}(\\.\\d{1,9})+")

    /** "2.26.7.11 beta" -> 2, 26, 7, 11; null when the name does not start with a dotted number, so nothing is said about it. */
    internal fun parts(v: String): List<Long>? = DOTTED.find(v.trim())?.value?.split('.')?.map { it.toLong() }

    private val PKG = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+$")

    /** The pack's list; null when the pack has none, so [BUILTIN] stays in use. An entry that makes no sense is dropped. */
    fun parse(a: JSONArray?): List<AppFloor>? {
        if (a == null) return null
        return (0 until a.length()).mapNotNull { a.optJSONObject(it) }.mapNotNull { x ->
            val pkg = x.optString("pkg"); val min = x.optLong("min", 0L); val name = x.optString("minName").take(40)
            if (!PKG.matches(pkg) || (min > 0L) == (name.isNotEmpty()) || (name.isNotEmpty() && parts(name) == null)) null
            else AppFloor(pkg, min, x.optString("fixed").take(20), x.optString("ref").take(80), x.optBoolean("smsOnly"), x.optBoolean("zeroClick"), x.optBoolean("exploited"), name)
        }
    }

    class Report(val doors: List<Door>, val findings: List<Finding>)

    /** Whole days since [a] last changed, or null when the phone does not say. */
    internal fun age(a: AppInfo, now: Long, buildTime: Long): Int? {
        val t = if (a.lastUpdate > FIXED_DATE) a.lastUpdate else buildTime
        return if (t <= FIXED_DATE || t > now) null else TimeUnit.MILLISECONDS.toDays(now - t).toInt()
    }

    /** [patchAge] and [patchShown] are the phone's own security update, already judged by the scan. */
    fun judge(d: DeviceData, floors: List<AppFloor>, patchAge: Int?, patchShown: String): Report {
        val by = d.apps.associateBy { it.pkg }
        val live = { p: String? -> p?.let { by[it] }?.takeIf { it.enabled } }
        val sms = live(d.defaultSms)
        val web = live(d.webView)

        val flawed = floors.filter { f -> live(f.pkg)?.let { f.above(it) } == true && (!f.smsOnly || d.defaultSms == f.pkg) && (f.pkg != WEBVIEW || d.webView == WEBVIEW) }
        val flawedPkgs = flawed.map { it.pkg }.toSet()
        val P = CheckState.PASS; val W = CheckState.WARN; val F = CheckState.FAIL

        fun line(label: String, a: AppInfo): Door {
            val days = age(a, d.atMillis, d.buildTime)
            return when {
                a.pkg in flawedPkgs -> Door(label, a.label, F, L.t("نسخة أقدم من إصلاح ثغرة معروفة", "نسخة أقدم من إصلاح ثغرة معروفة", "Older than the fix of a known flaw"))
                days == null || a.pkg !in oftenUpdated -> Door(label, a.label, P, L.t("لا توجد ثغرة معروفة في قائمتنا", "مفيش ثغرة معروفة في قايمتنا", "No known flaw on our list"))
                days >= OLD_DAYS -> Door(label, a.label, W, L.t("آخر تحديث منذ $days يومًا", "آخر تحديث من $days يوم", "Last updated $days days ago"))
                else -> Door(label, a.label, P, L.t("محدّث", "محدّث", "Up to date"))
            }
        }

        val doors = ArrayList<Door>()
        sms?.let { doors.add(line(L.t("الرسائل", "الرسايل", "Text messages"), it)) }
        chats.mapNotNull { live(it) }.forEach { doors.add(line(L.t("المحادثات", "الشات", "Chats"), it)) }
        live(GMAIL)?.let { doors.add(line(L.t("البريد", "الإيميل", "Email"), it)) }
        web?.let { doors.add(line(L.t("الصفحات داخل التطبيقات", "الصفحات جوه التطبيقات", "Pages inside apps"), it)) }
        if (web?.pkg != CHROME) live(CHROME)?.let { doors.add(line(L.t("المتصفح", "المتصفح", "Browser"), it)) }
        // pictures and sound are opened by Android itself, so they follow the system's security update
        if (patchAge != null) doors.add(Door(L.t("الصور والصوت", "الصور والصوت", "Pictures and sound"), "Android", if (patchAge <= 60) P else if (patchAge <= 120) W else F,
            L.t("مع تحديث النظام: $patchShown", "مع تحديث النظام: $patchShown", "With the system update: $patchShown")))

        val out = ArrayList<Finding>()
        flawed.forEach { f -> live(f.pkg)?.let { out.add(flaw(f, it)) } }

        // 2. everything stopped: judged only where Google Play does the updating
        val judged = (listOfNotNull(sms, web) + chats.mapNotNull { live(it) } + listOfNotNull(live(GMAIL), live(CHROME))).distinctBy { it.pkg }
            .filter { it.pkg in oftenUpdated && (it.system || it.installer == PLAY) }
            .mapNotNull { a -> age(a, d.atMillis, d.buildTime)?.let { a to it } }
        val newest = judged.minOfOrNull { it.second }
        if (live(PLAY) != null && judged.size >= 3 && newest != null && newest >= STALLED_DAYS) out.add(stalled(judged, newest))
        return Report(doors, out)
    }

    private fun flaw(f: AppFloor, a: AppInfo) = Finding(
        key = (if (f.exploited) "app-flaw-used:" else "app-flaw:") + f.pkg, sev = Sev.HIGH, pkg = f.pkg,
        title = L.t("${a.label}: نسخة أقدم من إصلاح ثغرة معروفة", "${a.label}: نسخة أقدم من إصلاح ثغرة معروفة", "${a.label}: older than the fix of a known flaw"),
        why = (if (f.zeroClick) L.t("يستقبل هذا التطبيق رسائل من أي شخص، والثغرة لا تحتاج إلى أن تضغط على شيء.", "التطبيق ده بيستقبل رسايل من أي حد، والثغرة مش محتاجة إنك تدوس على حاجة.", "This app receives messages from anyone, and the flaw needs no tap from you.")
            else L.t("هذا التطبيق يفتح محتوى يرسله أشخاص لا تعرفهم.", "التطبيق ده بيفتح حاجات بيبعتها ناس متعرفهاش.", "This app opens content sent by people you do not know.")) + " " +
            (if (f.exploited) L.t("وقد استُخدمت في هجمات حقيقية.", "واتستخدمت في هجمات حقيقية.", "It has been used in real attacks.") + " " else "") +
            L.t("هذا يعني أن هاتفك معرّض لها، لا أن أحدًا استخدمها ضدك.", "ده معناه إن موبايلك معرّض ليها، مش إن حد استخدمها ضدك.", "This means your phone is open to it, not that anyone used it against you."),
        todo = L.t("افتح صفحة التطبيق في Google Play واضغط تحديث. إن لم يظهر زر التحديث، فأعد المحاولة بعد يوم.", "افتح صفحة التطبيق على Google Play ودوس تحديث. لو الزرار مش ظاهر، جرّب تاني بعد يوم.", "Open the app's page on Google Play and tap Update. If there is no Update button, try again in a day."),
        evidence = listOf("${f.pkg} ${a.version} (${a.versionCode})", "Fixed in ${f.minName.ifEmpty { f.minCode.toString() }} (${f.fixed})", f.ref).filter { it.isNotBlank() },
        fixes = listOf(Fix.STORE_APP),
    )

    private fun stalled(judged: List<Pair<AppInfo, Int>>, newest: Int) = Finding(
        key = "updates-stalled", sev = Sev.MED,
        title = L.t("توقفت التطبيقات عن التحديث منذ $newest يومًا", "التطبيقات واقفة عن التحديث من $newest يوم", "Your apps stopped updating $newest days ago"),
        why = L.t("هذه التطبيقات تصدر نسخة جديدة كل أسبوع أو أسبوعين، ولم يُحدَّث أي منها. الأرجح أن التحديث التلقائي متوقف، فتبقى الثغرات مفتوحة بعد إصلاحها.",
            "التطبيقات دي بتنزّل نسخة جديدة كل أسبوع أو اتنين، ومفيش ولا واحد فيهم اتحدّث. الأغلب إن التحديث التلقائي واقف، فالثغرات بتفضل مفتوحة حتى بعد ما تتصلح.",
            "These apps get a new version every week or two, and none of them was updated. Automatic updates are probably off, so flaws stay open after they are fixed."),
        todo = L.t("افتح Google Play، واضغط صورتك، ثم «إدارة التطبيقات والجهاز»، وحدّث الكل. وبعدها: الإعدادات › تفضيلات الشبكة › التحديث التلقائي للتطبيقات.",
            "افتح Google Play، ودوس على صورتك، وبعدين «إدارة التطبيقات والجهاز»، وحدّث الكل. وبعدها: الإعدادات › تفضيلات الشبكة › التحديث التلقائي للتطبيقات.",
            "Open Google Play, tap your picture, then Manage apps & device, and update all. After that: Settings › Network preferences › Auto-update apps."),
        evidence = judged.sortedByDescending { it.second }.map { (a, n) -> "${a.label}: $n days" },
        fixes = listOf(Fix.STORE_UPDATES),
    )
}
