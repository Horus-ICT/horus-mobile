/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Language switch: "en" English (default), "ar" Modern Standard Arabic, "eg" Egyptian Arabic.
 *  Every user-facing string goes through L.t(msa, eg, en). */
object L {
    var lang by mutableStateOf("en")
    val ar: Boolean get() = lang != "en"
    /** Text edits made in Horus Studio, keyed by the original English text: en -> [msa, eg, en]. */
    @Volatile var overrides: Map<String, Array<String?>> = emptyMap()
    fun t(a: String, e: String): String = t(a, a, e)
    fun t(msa: String, eg: String, en: String): String {
        val o = overrides[en]
        return when (lang) { "ar" -> o?.get(0) ?: msa; "eg" -> o?.get(1) ?: eg; else -> o?.get(2) ?: en }
    }
    fun load() { lang = when (Prefs.str("lang")) { "ar" -> "ar"; "eg" -> "eg"; else -> "en" } }
}

object Prefs {
    private var sp: SharedPreferences? = null
    fun init(ctx: Context) {
        if (sp == null) sp = ctx.applicationContext.getSharedPreferences("horus", Context.MODE_PRIVATE)
    }
    fun str(key: String): String? = sp?.getString(key, null)
    fun put(key: String, value: String?) {
        sp?.edit()?.apply { if (value == null) remove(key) else putString(key, value) }?.apply()
    }
    fun long(key: String): Long = sp?.getLong(key, 0L) ?: 0L
    fun putLong(key: String, value: Long) { sp?.edit()?.putLong(key, value)?.apply() }
}

enum class Sev(val weight: Int, val rank: Int) { CRIT(25, 0), HIGH(8, 1), MED(3, 2), LOW(1, 3) }

enum class Fix {
    APP_SETTINGS, UNINSTALL, ACCESSIBILITY, SECURITY, NOTIFICATIONS, UPDATE, LOCK,
    DEVELOPER, NETWORK, VPN, UNKNOWN_SOURCES,
    ROOT_STOP, ROOT_DISABLE, ROOT_BLOCKNET,
    /** The app's own page on Google Play; Google Play's list of waiting updates. */
    STORE_APP, STORE_UPDATES,
}

data class Finding(
    val key: String,
    val sev: Sev,
    val title: String,
    val why: String,
    val todo: String,
    val evidence: List<String> = emptyList(),
    val pkg: String? = null,
    val fixes: List<Fix> = emptyList(),
    val ioc: Boolean = false,
    val stalker: Boolean = false,
)

enum class CheckState { PASS, WARN, FAIL }

data class Check(
    val name: String,
    val state: CheckState,
    val detail: String,
    val hint: String = "",
    val fix: Fix? = null,
)

data class Exposure(val label: String, val apps: List<String>)

data class ScanResult(
    val atMillis: Long,
    val score: Int,
    val grade: String,
    val verdict: String,
    val headline: String,
    val findings: List<Finding>,
    val checks: List<Check>,
    val changes: List<String>,
    val verified: List<String>,
    val exposure: List<Exposure>,
    val appCount: Int,
    val userAppCount: Int,
    val intelDate: String,
    val deep: Boolean,
    val iocCount: Int,
    /** Titles of the findings that decided the verdict (Verdict.basis), shown as "why we say this". */
    val basis: List<String> = emptyList(),
    /** Where content from strangers comes in, and whether it is up to date (Doors.kt). */
    val doors: List<Door> = emptyList(),
)

data class AppInfo(
    val pkg: String,
    val label: String,
    val version: String,
    val installer: String?,
    val firstInstall: Long,
    val system: Boolean,
    val launcher: Boolean,
    val granted: Set<String>,
    val requested: Set<String>,
    val certSha1: List<String>,
    val certSubjects: List<String>,
    val overlay: Boolean,
    val canInstall: Boolean?,
    /** Who actually started the install (Android 11+). The system records it and an installer cannot fake it. */
    val initiator: String? = null,
    /** Declares a contactless payment service (HCE, category "payment"): it can act as a bank card. */
    val nfcPay: Boolean = false,
    /** "All files access" is on for this app (Android 11+). */
    val allFiles: Boolean = false,
    /** The "isMonitoringTool" value Google Play requires from monitoring apps; null when the app declares none. */
    val monitor: String? = null,
    val versionCode: Long = 0L,
    /** When the app was last installed or updated; a fixed old date for an untouched system app (Doors.age). */
    val lastUpdate: Long = 0L,
    val enabled: Boolean = true,
    /** The keys it is signed with, as [SignerId] writes them. */
    val signerIds: List<String> = emptyList(),
)

data class Snapshot(
    val apps: Set<String>,
    val acc: Set<String>,
    val admins: Set<String>,
    val score: Int?,
    val iocs: Set<String>,
)

data class DeviceData(
    val atMillis: Long,
    val selfPkg: String,
    val apps: List<AppInfo>,
    val accessibility: Set<String>,
    val notifListeners: Set<String>,
    val admins: Set<String>,
    val secure: Boolean,
    val encryption: Int,
    val devOptions: Boolean,
    val adb: Boolean,
    val adbWifi: Boolean,
    val sdk: Int,
    val release: String,
    val patch: String,
    val buildTags: String,
    val suPaths: List<String>,
    val soc: String,
    val maker: String,
    val model: String,
    val privateDnsActive: Boolean?,
    val privateDnsHost: String?,
    val vpn: Boolean,
    val proxy: String?,
    val userCerts: List<String>,
    val prev: Snapshot?,
    val deep: DeepData?,
    val root: RootData? = null,
    /** The default SMS app's package; it receives every OTP first. */
    val defaultSms: String? = null,
    /** The app the phone pays with over NFC, when Android lets us read it. */
    val defaultPay: String? = null,
    /** Keyboards that are switched on, and the one in use; accessibility services that declare themselves a disability tool. */
    val keyboards: Set<String> = emptySet(),
    val keyboard: String? = null,
    val accTools: Set<String> = emptySet(),
    /** What the phone's security chip says about boot state and patch level (Attest.kt). */
    val attest: Attest.Result? = null,
    /** When the bait file's link was first opened (Canary.kt), 0 if never or not switched on. */
    val baitOpenedAt: Long = 0L,
    val baitCountry: String = "",
    /** The app that draws web pages inside other apps, and when this system image was built. */
    val webView: String? = null,
    val buildTime: Long = 0L,
)

data class Signal(val level: String, val text: String)

data class UrlResult(
    val ok: Boolean,
    val error: String = "",
    val url: String = "",
    val finalUrl: String = "",
    val domain: String = "",
    val chain: List<String> = emptyList(),
    val ageDays: Int? = null,
    val reach: String = "",
    val verdict: String = "",
    val signals: List<Signal> = emptyList(),
    /** The page itself was read (text only) to see what it asks for. */
    val pageRead: Boolean = false,
)
