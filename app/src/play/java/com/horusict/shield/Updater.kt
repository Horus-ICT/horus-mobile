/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

import android.content.Context
import java.io.File

/**
 * Google Play build: Play delivers app updates, so there is no self-update here.
 * No version check, no download, no install permission (Play policy does not allow
 * REQUEST_INSTALL_PACKAGES for self-updating). Same API as the direct build so shared code compiles.
 */
object Updater {
    fun check(): UpdateInfo? = null
    fun canInstall(ctx: Context): Boolean = false
    fun openInstallPermission(ctx: Context) {}
    fun download(ctx: Context, info: UpdateInfo, progress: (Int) -> Unit): File = throw UnsupportedOperationException("play")
    fun signerSelfTest(ctx: Context): Boolean = false
    fun install(ctx: Context, file: File) {}
}
