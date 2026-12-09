/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

import java.util.concurrent.TimeUnit

/** Runs commands through su (Magisk / KernelSU). Every call shows up in the root manager's log. */
object Su {
    fun run(script: String, timeoutMs: Long = 45_000): String? = try {
        val p = ProcessBuilder("su").redirectErrorStream(true).start()
        val out = StringBuilder()
        val reader = Thread {
            try { p.inputStream.bufferedReader().forEachLine { if (out.length < 4_000_000) out.append(it).append('\n') } } catch (e: Exception) { }
        }
        reader.start()
        p.outputStream.bufferedWriter().use { it.write(script); it.write("\nexit\n") }
        reader.join(timeoutMs)
        if (!p.waitFor(2, TimeUnit.SECONDS)) p.destroyForcibly()  // a hung su must not keep running
        out.toString()
    } catch (e: Exception) { null }

    /** Triggers the root manager's prompt the first time. */
    fun granted(): Boolean = run("id", 20_000)?.contains("uid=0") == true
}
