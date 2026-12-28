/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.system.OsConstants
import androidx.core.content.ContextCompat
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.Executors

/**
 * Network watch (optional, Android 10+): a VPN that never leaves the phone and carries only DNS questions.
 * Only the address of a made-up DNS server is routed into it, so all other traffic goes straight out as before.
 * Each question is passed to the network's own DNS server unchanged and the answer handed back; the name is checked
 * against the threat pack's control-server list, and Android says which app asked (getConnectionOwnerUid).
 * On a match, the person is alerted ("<app> contacted a known <spyware> server"). Nothing is blocked unless the person
 * switched blocking on (then a matched name gets "no such name" from the phone itself), nothing is stored except those matches, and nothing is sent anywhere unless the person joined Horus review and switched network
 * alerts on (Mdr.kt): then the matched name and the app's package name.
 * Genuine bank and wallet apps (EgApps.genuine) are left outside the VPN: some payment apps refuse to work while Android
 * says a VPN is on. Fakes, copies from outside a store and every other app stay watched.
 * Limits, said plainly: an app that looks for a VPN on the whole phone, not on its own connection, can still see this one; with Private DNS on, Android asks over TLS and network watch sees nothing; another VPN app
 * cannot run at the same time; an app that uses its own DNS-over-HTTPS is not seen.
 */
object NetWatch {
    internal const val ADDR = "10.111.222.1"
    internal const val DNS = "10.111.222.2"
    val supported: Boolean get() = Build.VERSION.SDK_INT >= 29
    val on: Boolean get() = Prefs.str("netWatch") == "1"
    /** Off by default. On: a name in the control-server list is answered "no such name", so the app cannot reach it. */
    var block: Boolean
        get() = Prefs.str("netBlock") == "1"
        set(v) = Prefs.put("netBlock", if (v) "1" else null)
    /** Debug builds only: a name the emulator test asks for, treated as a known control server. */
    @Volatile internal var testDomain: String? = null
    /** Debug builds only: an app the emulator test asks to leave out, as if it came from a store. */
    @Volatile internal var testAround: String? = null

    /** Bank and wallet apps on this phone that go around the VPN. */
    internal fun around(ctx: Context): List<String> {
        val pm = ctx.packageManager
        val learnt = EgApps.pins()
        return EgApps.brands.flatMap { it.packages }.distinct().filter { p ->
            try {
                val sys = isSystem(ctx, p) ?: return@filter false
                val by = if (sys) null else Collector.initiatorOf(pm, p)
                val a = AppInfo(p, p, "", if (sys) null else Collector.installerOf(pm, p), 0L, sys, true, emptySet(), emptySet(),
                    Collector.certsOf(pm, p).map { it.first }, emptyList(), false, null, initiator = by)
                (BuildConfig.DEBUG && p == testAround) || EgApps.genuine(a, ctx.packageName, learnt, by != null && isSystem(ctx, by) == true)
            } catch (e: Exception) { false }
        }
    }

    /** null when the app is not installed. */
    private fun isSystem(ctx: Context, pkg: String): Boolean? = try {
        ctx.packageManager.getApplicationInfo(pkg, 0).flags and ApplicationInfo.FLAG_SYSTEM != 0
    } catch (e: PackageManager.NameNotFoundException) { null }

    /** The intent asking the person to allow the VPN, or null if already allowed. */
    fun consent(ctx: Context): Intent? = VpnService.prepare(ctx)

    fun start(ctx: Context) {
        Prefs.put("netWatch", "1")
        try { ctx.startService(Intent(ctx, NetWatchService::class.java)) } catch (e: Exception) { }
    }

    fun stop(ctx: Context) {
        Prefs.put("netWatch", null)
        try { ctx.startService(Intent(ctx, NetWatchService::class.java).setAction("stop")) } catch (e: Exception) { }
    }
}

class NetWatchService : VpnService() {
    @Volatile private var tun: ParcelFileDescriptor? = null
    @Volatile private var running = false
    private val pool = Executors.newFixedThreadPool(4)
    private val seen = HashMap<String, Long>()
    private var bad: Map<String, String> = emptyMap()

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "stop" || !NetWatch.on) { shutdown(); stopSelf(); return START_NOT_STICKY }
        if (running) return START_STICKY
        Prefs.init(this); L.load()
        bad = try { Intel.get(this).c2Domains } catch (e: Exception) { emptyMap() }
        // establish() only works for the app Android has prepared as the VPN. Settings prepares it when the person
        // agrees; a start from the background (after a reboot, or the test) must prepare it here. prepare() returns
        // null when the person's earlier consent still stands, otherwise the consent screen, which a service cannot
        // show: then the watch stays off until they turn it on again in Settings.
        if (try { VpnService.prepare(this) } catch (e: Exception) { Intent() } != null) {
            if (BuildConfig.DEBUG) android.util.Log.i("HorusTest", "netwatch off: no VPN consent")
            stopSelf(); return START_NOT_STICKY
        }
        if (!open()) {
            if (BuildConfig.DEBUG) android.util.Log.i("HorusTest", "netwatch off: establish failed")
            stopSelf(); return START_NOT_STICKY
        }
        try {
            ContextCompat.registerReceiver(this, added, IntentFilter(Intent.ACTION_PACKAGE_ADDED).apply { addDataScheme("package") }, ContextCompat.RECEIVER_NOT_EXPORTED)
        } catch (e: Exception) { }
        return START_STICKY
    }

    /** Opens the VPN, or replaces the open one when the list of apps left outside it changed (Android fixes it at opening). */
    private fun open(): Boolean {
        val around = NetWatch.around(this)
        val t = try {
            Builder().setSession("Horus Shield")
                .addAddress(NetWatch.ADDR, 32)
                .addDnsServer(NetWatch.DNS)
                .addRoute(NetWatch.DNS, 32) // only DNS questions to the made-up server come in
                .setBlocking(true)
                .apply { around.forEach { try { addDisallowedApplication(it) } catch (e: PackageManager.NameNotFoundException) { } } }
                .establish()
        } catch (e: Exception) { null } ?: return false
        val old = tun
        tun = t; running = true
        try { old?.close() } catch (e: Exception) { }
        Thread({ loop(t) }, "netwatch").start()
        if (BuildConfig.DEBUG) android.util.Log.i("HorusTest", "netwatch on c2=${bad.size} around=[${around.joinToString()}]")
        return true
    }

    /** A bank or wallet app was installed while the watch is on. An update keeps the app's place, so it changes nothing. */
    private val added = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            if (running && !i.getBooleanExtra(Intent.EXTRA_REPLACING, false) && i.data?.schemeSpecificPart?.let { EgApps.brandOf(it) } != null) open()
        }
    }

    override fun onRevoke() { shutdown(); NetWatch.stop(this); super.onRevoke() }
    override fun onDestroy() { shutdown(); super.onDestroy() }

    private fun shutdown() {
        running = false
        try { unregisterReceiver(added) } catch (e: Exception) { }
        try { tun?.close() } catch (e: Exception) { }
        tun = null
    }

    private fun loop(t: ParcelFileDescriptor) {
        val input = FileInputStream(t.fileDescriptor)
        val output = FileOutputStream(t.fileDescriptor)
        val buf = ByteArray(32767)
        while (running && tun === t) {
            val n = try { input.read(buf) } catch (e: Exception) { -1 }
            if (n <= 0) { if (!running || tun !== t) break; continue }
            val q = Dns.parse(buf, n) ?: continue
            pool.execute { answer(q, output) }
        }
    }

    /** The network's own DNS server (not ours), so names resolve exactly as they would without network watch. */
    private fun upstream(): InetAddress {
        try {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            @Suppress("DEPRECATION")
            for (net in cm.allNetworks) {
                val caps = cm.getNetworkCapabilities(net) ?: continue
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) || !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) continue
                cm.getLinkProperties(net)?.dnsServers?.firstOrNull { it is Inet4Address }?.let { return it }
            }
        } catch (e: Exception) { }
        return InetAddress.getByName("1.1.1.1") // no network DNS found: a public resolver, only for this one question
    }

    private fun answer(q: Dns.Query, out: FileOutputStream) {
        if (check(q) && NetWatch.block) {
            // a known control server: answered here, the question never leaves the phone
            try { synchronized(out) { out.write(Dns.reply(q, Dns.blocked(q))) } } catch (e: Exception) { }
            if (BuildConfig.DEBUG) android.util.Log.i("HorusTest", "netwatch blocked ${q.name}")
            return
        }
        var s: DatagramSocket? = null
        try {
            s = DatagramSocket()
            protect(s)
            s.soTimeout = 4000
            s.send(DatagramPacket(q.payload, q.payload.size, upstream(), 53))
            val b = ByteArray(4096)
            val r = DatagramPacket(b, b.size)
            s.receive(r)
            val reply = Dns.reply(q, b.copyOf(r.length))
            synchronized(out) { out.write(reply) }
        } catch (e: Exception) { } finally { s?.close() }
    }

    /** Which app asked, and is the name a known control server? True for a known one (alerted at most once an hour). */
    private fun check(q: Dns.Query): Boolean {
        val test = NetWatch.testDomain
        val hit = (if (test != null && (q.name == test || q.name.endsWith(".$test"))) test to "test" else null) ?: Dns.match(q.name, bad) ?: return false
        val uid = try {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            cm.getConnectionOwnerUid(OsConstants.IPPROTO_UDP, InetSocketAddress(InetAddress.getByAddress(q.src), q.srcPort), InetSocketAddress(InetAddress.getByAddress(q.dst), q.dstPort))
        } catch (e: Exception) { -1 }
        val pkgs = if (uid >= 0) (try { packageManager.getPackagesForUid(uid)?.toList() } catch (e: Exception) { null } ?: listOf("uid $uid")) else emptyList()
        val key = pkgs.joinToString() + "|" + hit.first
        synchronized(seen) {
            val last = seen[key] ?: 0L
            if (System.currentTimeMillis() - last < 3600_000L) return true
            seen[key] = System.currentTimeMillis()
        }
        val e = GuardRules.Event(GuardRules.Kind.NET, System.currentTimeMillis(), alert = true, pkgs = pkgs, detail = "${q.name} (${hit.second})")
        Guard.log(e); Guard.alert(this, e)
        if (BuildConfig.DEBUG) android.util.Log.i("HorusTest", "netwatch hit ${q.name} uid=$uid")
        return true
    }
}
