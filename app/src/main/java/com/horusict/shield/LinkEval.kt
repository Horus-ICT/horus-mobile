/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

import android.content.Context
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Debug builds only: the link-check benchmark (tools/link_eval.py). Reads labelled links from
 * files/eval-in.tsv (id, label, group, online 0/1, url), runs the same UrlCheck.check the app uses,
 * and writes files/eval-out.tsv. The labels come from outside sources (OpenPhish, phishunt.io via the pack,
 * Tranco), never from Horus Shield itself, so the app does not grade its own work.
 */
object LinkEval {
    fun run(ctx: Context) {
        val inp = File(ctx.filesDir, "eval-in.tsv")
        val out = File(ctx.filesDir, "eval-out.tsv")
        val done = File(ctx.filesDir, "eval-done")
        done.delete(); out.delete()
        if (!inp.exists()) { done.writeText("no-input"); return }
        L.load()
        // the newest signed pack, as a user would have it today
        val upd = Intel.update(ctx)
        val intel = Intel.get(ctx)
        val rows = inp.readLines(Charsets.UTF_8).mapNotNull { l -> l.split('\t').takeIf { it.size >= 5 } }
        val res = arrayOfNulls<String>(rows.size)
        val pool = Executors.newFixedThreadPool(8)
        rows.forEachIndexed { i, r ->
            pool.execute {
                val t0 = System.currentTimeMillis()
                res[i] = try {
                    val x = UrlCheck.check(r[4], intel, online = r[3] == "1")
                    val levels = x.signals.groupingBy { it.level }.eachCount()
                    val inList = x.domain.isNotEmpty() && intel.phishing?.has(x.domain) == true
                    val top = x.signals.firstOrNull()?.text?.replace(Regex("[\\t\\n\\r]"), " ")?.take(160) ?: ""
                    listOf(r[0], x.verdict, x.reach, x.domain, if (inList) "1" else "0",
                        (levels["bad"] ?: 0).toString(), (levels["warn"] ?: 0).toString(), (levels["note"] ?: 0).toString(),
                        if (x.pageRead) "1" else "0", x.ageDays?.toString() ?: "", (System.currentTimeMillis() - t0).toString(), top).joinToString("\t")
                } catch (e: Exception) {
                    listOf(r[0], "error", "", "", "0", "0", "0", "0", "0", "", (System.currentTimeMillis() - t0).toString(), (e.message ?: "").take(120)).joinToString("\t")
                }
            }
        }
        pool.shutdown()
        pool.awaitTermination(40, TimeUnit.MINUTES)
        out.writeText(res.filterNotNull().joinToString("\n") + "\n", Charsets.UTF_8)
        done.writeText("ok intel=${intel.date} update=${upd ?: "ok"} rows=${rows.size}")
        android.util.Log.i("HorusTest", "linkeval done rows=${rows.size} intel=${intel.date}")
    }
}
