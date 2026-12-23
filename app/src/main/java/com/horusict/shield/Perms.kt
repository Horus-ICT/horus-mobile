/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.provider.Settings

/**
 * What Horus Shield can ask Android for, offered together on the first start (ui/Welcome.kt). The person ticks what he
 * agrees to and Android then confirms each one with its own dialog or settings page: no app can approve itself.
 * Order: Android's quick dialogs first, its settings pages last. Sharing with Horus review is not a permission and is
 * never offered here; it keeps its own consent screen and its switches stay off.
 */
enum class Need { NOTIFY, RADAR, VPN, LINKS, USAGE, UPDATES }

object Perms {
    /** [otherVpn]: Android runs one VPN at a time, so agreeing here would cut the person's own. */
    fun offered(sdk: Int, selfUpdate: Boolean, bluetooth: Boolean, browserRole: Boolean, otherVpn: Boolean): List<Need> = Need.entries.filter {
        when (it) {
            Need.NOTIFY -> sdk >= 33
            Need.RADAR -> bluetooth
            Need.VPN -> sdk >= 29 && !otherVpn
            Need.LINKS -> sdk >= 29 && browserRole
            Need.USAGE -> true
            Need.UPDATES -> selfUpdate
        }
    }

    /** What to ask for, in order: only what was ticked, and nothing Android already allows. */
    fun plan(offered: List<Need>, ticked: Set<Need>, granted: Set<Need>): List<Need> = offered.filter { it in ticked && it !in granted }

    fun offered(ctx: Context): List<Need> = offered(Build.VERSION.SDK_INT, BuildConfig.SELF_UPDATE,
        ctx.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE), browserRole(ctx) != null, otherVpn(ctx))

    fun granted(ctx: Context, n: Need): Boolean = when (n) {
        Need.NOTIFY -> AutoScan.notificationsAllowed(ctx)
        Need.RADAR -> Trackers.hasPermissions(ctx)
        Need.VPN -> NetWatch.on && NetWatch.consent(ctx) == null
        Need.LINKS -> Build.VERSION.SDK_INT >= 29 && browserRole(ctx)?.isRoleHeld(RoleManager.ROLE_BROWSER) == true
        Need.USAGE -> DeepScan.hasUsageAccess(ctx)
        Need.UPDATES -> Updater.canInstall(ctx)
    }

    /** Asked with Android's permission dialog; null when it is asked with a screen ([intents]). */
    fun runtime(n: Need): Array<String>? = when (n) {
        Need.NOTIFY -> arrayOf(Manifest.permission.POST_NOTIFICATIONS)
        Need.RADAR -> Trackers.permissions()
        else -> null
    }

    /** The screens that ask for it, best first: some phones do not have the exact page. */
    fun intents(ctx: Context, n: Need): List<Intent> {
        val me = Uri.parse("package:" + ctx.packageName)
        return when (n) {
            Need.VPN -> listOfNotNull(NetWatch.consent(ctx))
            Need.LINKS -> if (Build.VERSION.SDK_INT >= 29) listOfNotNull(browserRole(ctx)?.createRequestRoleIntent(RoleManager.ROLE_BROWSER)) else emptyList()
            Need.USAGE -> listOf(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, me), Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            Need.UPDATES -> listOf(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, me), Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES))
            else -> emptyList()
        }
    }

    private fun browserRole(ctx: Context): RoleManager? = try {
        if (Build.VERSION.SDK_INT >= 29) ctx.getSystemService(RoleManager::class.java)?.takeIf { it.isRoleAvailable(RoleManager.ROLE_BROWSER) } else null
    } catch (e: Exception) { null }

    private fun otherVpn(ctx: Context): Boolean = try {
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        !NetWatch.on && cm?.getNetworkCapabilities(cm.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
    } catch (e: Exception) { false }
}
