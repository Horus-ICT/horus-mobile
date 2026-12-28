/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

import org.json.JSONArray
import org.json.JSONObject

/**
 * Egyptian bank, wallet and telecom apps that people get faked most often.
 * Package names were checked one by one against their Google Play pages.
 *
 * What this adds on top of the threat intel:
 *  - Arabic names, so a fake called "انستاباي" is caught like one called "InstaPay"
 *  - the official app's status: from the store, from outside the store, or its signature changed
 *  - modified WhatsApp builds (GB, YO, FM...) and WhatsApp installed from outside the store
 *
 * Signatures are learnt on the phone itself: the first time an official package is seen
 * installed from a store, its signing certificate is remembered. If the same package later
 * shows a different certificate, it was replaced by a copy that is not the official one.
 */
object EgApps {
    /**
     * [pins]: SHA-1 of the official signing certificate(s), uppercase hex. When known (set in Horus Studio),
     * an official package with any other certificate is a fake even if it came from a store, and even if
     * it was the first copy this phone ever saw.
     */
    data class Brand(val name: String, val nameAr: String, val packages: Set<String>, val rx: Regex, val pins: Set<String> = emptySet())

    private fun rx(s: String) = Regex(s, RegexOption.IGNORE_CASE)

    val builtin = listOf(
        Brand("InstaPay", "إنستاباي", setOf("com.egyptianbanks.instapay"), rx("instapay|insta.?pay|[اإ]نستا ?باي")),
        Brand("NBE Mobile", "البنك الأهلي المصري", setOf("com.ofss.obdx.and.nbe.com.eg"), rx("\\bnbe\\b|al.?ahly|ahly.?bank|national bank of egypt|البنك ال[اأ]هلي|ال[اأ]هلي المصري")),
        Brand("CIB", "البنك التجاري الدولي", setOf("com.cibeg.ddc1.digitalbanking.live", "com.CIB.Digital.MB", "com.cibeg.dxp.businessbanking.prod", "com.CIBEgyptSecureToken"), rx("\\bcib\\b|cibeg|التجاري الدولي")),
        Brand("Banque Misr", "بنك مصر", setOf("com.BanqueMisr.MobileBanking", "com.BanqueMisr.CorpMobileBanking", "com.emeint.android.mwallet.bm", "com.BankMisrSoftToken"), rx("banque.?misr|banquemisr|\\bbm.?online\\b|\\bbm.?wallet\\b|بنك مصر")),
        Brand("Banque du Caire", "بنك القاهرة", setOf("com.bdc.eg.mobile"), rx("banque.?du.?caire|\\bbdc\\b|بنك القاهرة")),
        Brand("QNB Egypt", "بنك QNB", setOf("eg.com.qnb.eazymobile", "com.emeint.android.mwallet.qnb"), rx("\\bqnb\\b")),
        Brand("AAIB", "البنك العربي الأفريقي", setOf("com.aaib"), rx("\\baaib\\b|العربي ال[اأ]فريقي")),
        Brand("Vodafone Cash", "فودافون كاش", setOf("com.emeint.android.myservices"), rx("vodafone.?cash|vf.?cash|ana.?vodafone|فودافون ?كاش|[اأ]نا فودافون")),
        Brand("Orange Cash", "أورنج كاش", setOf("com.orange.eg.money", "com.orange.mobinilandme"), rx("orange.?(cash|money)|[اأ]ورن[جچ] ?كاش")),
        Brand("e& money", "اتصالات كاش", setOf("com.etisalat.ewallet", "com.etisalat"), rx("e&.?money|etisalat.?cash|\\becash\\b|اتصالات ?كاش")),
        Brand("WE Pay", "وي باي", setOf("com.TE.WEWallet", "com.ucare.we"), rx("\\bwe.?pay\\b|وي ?باي")),
        Brand("Fawry", "فوري", setOf("com.fawry.myfawry", "cash.fawry"), rx("fawry|^فوري|فوري ?(كاش|بلس|\\+)")),
        Brand("valU", "فاليو", setOf("com.efgh.customer"), rx("\\bvalu\\b|فاليو")),
        Brand("Telda", "تلدا", setOf("io.telda.app"), rx("telda|تلدا")),
    )

    /** Horus Studio can replace the list (assets/studio/egapps.json); otherwise the built-in one. */
    val brands: List<Brand> get() = Studio.brands ?: builtin
    private val officialPkgs: Map<String, Brand> get() = buildMap { brands.forEach { b -> b.packages.forEach { put(it, b) } } }
    fun brandOf(pkg: String): Brand? = officialPkgs[pkg]

    /** The brand an app's name or package imitates, if any (and it is not that brand's own package). */
    fun imitates(a: AppInfo): Brand? {
        if (officialPkgs.containsKey(a.pkg)) return null
        return imitatesName(a.label, a.pkg)
    }

    // ------------------------------------------------------------------ look-alike names
    // Fakes rarely use the exact name. They swap letters that look the same (I/l, 0/o, Cyrillic а),
    // add or drop one letter (Vodafone Kash, Instapey), or write the Arabic name with other alef or ya forms.
    private val arForms = mapOf('أ' to 'ا', 'إ' to 'ا', 'آ' to 'ا', 'ٱ' to 'ا', 'ة' to 'ه', 'ى' to 'ي', 'ؤ' to 'و', 'ئ' to 'ي',
        'چ' to 'ج', 'گ' to 'ك', 'ڤ' to 'ف', 'پ' to 'ب')

    /** Lowercase, look-alike letters folded, Arabic letter forms unified, only letters kept. */
    fun norm(s: String): String = UrlCheck.skeleton(s).map { arForms[it] ?: it }
        .filter { it.isLetter() && it !in '\u064B'..'\u065F' && it != '\u0640' }.joinToString("")

    /** Names too generic to match on their own (e& money becomes "emoney"). */
    private val generic = setOf("emoney", "wallet", "mobile", "banking")
    private fun keys(b: Brand) = listOf(b.name, b.nameAr).map { norm(it) }.filter { it.length >= 5 && it !in generic }.distinct()

    /** True when [label] contains [key] spelled with at most one change (two for long names). */
    internal fun near(label: String, key: String): Boolean {
        if (label.contains(key)) return true
        if (key.length < 6) return false
        val max = if (key.length >= 10) 2 else 1
        for (len in key.length - 1..key.length + 1) {
            if (len > label.length) continue
            for (i in 0..label.length - len) if (UrlCheck.distance(label.substring(i, i + len), key) <= max) return true
        }
        return false
    }

    /** The brand that a name or package imitates: the brand's pattern, or its name spelled almost the same. */
    fun imitatesName(label: String, pkg: String = ""): Brand? {
        brands.firstOrNull { it.rx.containsMatchIn(label) || (pkg.isNotEmpty() && it.rx.containsMatchIn(pkg)) }?.let { return it }
        val n = norm(label)
        if (n.length < 4) return null
        return brands.firstOrNull { b -> keys(b).any { near(n, it) } }
    }

    // ------------------------------------------------------------------ official signatures
    /** The certificates an official package must carry: pins set in Horus Studio, else the one learnt on this phone. */
    fun expected(pkg: String, learnt: Map<String, Set<String>> = pins()): Set<String>? =
        brandOf(pkg)?.pins?.takeIf { it.isNotEmpty() } ?: learnt[pkg]

    /** True when the app's certificate is not one of [expected]; false when it matches or nothing is known yet. */
    fun certMismatch(expected: Set<String>?, certs: List<String>): Boolean =
        !expected.isNullOrEmpty() && certs.isNotEmpty() && certs.none { it.uppercase() in expected }

    /** Apps that can watch or control what happens inside a bank app: they read the screen, the notifications or draw on top. */
    data class Watcher(val app: AppInfo, val powers: List<String>, val outside: Boolean)
    fun watchers(d: DeviceData): List<Watcher> = d.apps.filter { !it.system && it.pkg != d.selfPkg }.mapNotNull { a ->
        val p = buildList {
            if (a.pkg in d.accessibility) add(L.t("يقرأ الشاشة ويتحكم فيها (Accessibility)", "بيقرا الشاشة ويتحكم فيها (Accessibility)", "Reads and controls the screen (Accessibility)"))
            if (a.pkg in d.notifListeners) add(L.t("يقرأ الإشعارات ورموز OTP", "بيقرا الإشعارات وأكواد OTP", "Reads notifications and OTP codes"))
            if (a.overlay) add(L.t("يظهر فوق التطبيقات", "بيظهر فوق التطبيقات", "Draws over other apps"))
            if (a.pkg in d.admins) add(L.t("مسؤول جهاز", "Device admin", "Device admin"))
        }
        if (p.isEmpty()) null else Watcher(a, p, Analyzer.isSideloaded(a, d.selfPkg))
    }.sortedWith(compareByDescending<Watcher> { it.outside }.thenByDescending { it.powers.size })

    val whatsappOfficial = setOf("com.whatsapp", "com.whatsapp.w4b")
    /** Modified WhatsApp builds. They ask for your WhatsApp account and are a common way to plant spyware. */
    val whatsappMods = setOf("com.gbwhatsapp", "com.yowhatsapp", "com.fmwhatsapp", "com.obwhatsapp", "com.whatsapp.plus", "com.whatsapp.gold", "com.aerowhatsapp", "com.gbwhatsapp3", "com.nswhatsapp", "com.jtwhatsapp")
    private val whatsappName = rx("whats.?app|واتس ?[اآ]ب|واتساب")
    fun looksLikeWhatsapp(a: AppInfo) = a.pkg !in whatsappOfficial && (a.pkg in whatsappMods || whatsappName.containsMatchIn(a.label))

    // ------------------------------------------------------------------ learnt signatures
    /** pkg -> signing certificate SHA-1s seen when it came from a store */
    fun pins(): Map<String, Set<String>> = try {
        val o = JSONObject(Prefs.str("egPins") ?: "{}")
        buildMap { o.keys().forEach { k -> val a = o.optJSONArray(k) ?: JSONArray(); put(k, (0 until a.length()).map { a.optString(it) }.toSet()) } }
    } catch (e: Exception) { emptyMap() }

    /** Remembers the certificate of every official app installed from a store, and of WhatsApp. */
    fun learn(d: DeviceData) {
        val cur = pins().toMutableMap()
        var changed = false
        for (a in d.apps) {
            if (a.system || a.certSha1.isEmpty()) continue
            if (brandOf(a.pkg) == null && a.pkg !in whatsappOfficial) continue
            if (Analyzer.isSideloaded(a, d.selfPkg)) continue
            if (cur.containsKey(a.pkg)) continue
            cur[a.pkg] = a.certSha1.map { it.uppercase() }.toSet(); changed = true
        }
        if (changed) {
            val o = JSONObject(); cur.forEach { (k, v) -> o.put(k, JSONArray(v.toList())) }
            Prefs.put("egPins", o.toString())
        }
    }

    /**
     * The real bank or wallet app, as far as the phone can tell: an official package name, readable certificates that
     * match the known ones, and it came with the phone or from a store. Network watch leaves only these outside its VPN,
     * so a wrong "yes" would hide a fake from the watch: any doubt is "no".
     * [starterIsSystem]: the app that started the install came with the phone (moving to a new phone). An ordinary app
     * can write a store's name as the installer, but not hide that it started the install (Android 11+).
     */
    fun genuine(a: AppInfo, selfPkg: String, learnt: Map<String, Set<String>>, starterIsSystem: Boolean): Boolean {
        if (brandOf(a.pkg) == null || a.certSha1.isEmpty()) return false
        if (certMismatch(expected(a.pkg, learnt), a.certSha1)) return false
        if (a.system) return true
        return !Analyzer.isSideloaded(a, selfPkg) && (a.initiator == null || a.initiator == a.installer || starterIsSystem)
    }

    enum class Status { STORE, OUTSIDE, SIG_CHANGED }
    data class Found(val app: AppInfo, val brand: String, val status: Status)

    /** Official bank, wallet and WhatsApp apps on the phone, with their status. Used by the Bank apps screen. */
    fun found(d: DeviceData): List<Found> {
        val p = pins()
        return d.apps.filter { !it.system && (brandOf(it.pkg) != null || it.pkg in whatsappOfficial) }.map { a ->
            val name = brandOf(a.pkg)?.let { L.t(it.nameAr, it.nameAr, it.name) } ?: "WhatsApp"
            val st = when {
                certMismatch(expected(a.pkg, p), a.certSha1) -> Status.SIG_CHANGED
                Analyzer.isSideloaded(a, d.selfPkg) -> Status.OUTSIDE
                else -> Status.STORE
            }
            Found(a, name, st)
        }.sortedBy { it.status != Status.SIG_CHANGED && it.status != Status.OUTSIDE }
    }
}
