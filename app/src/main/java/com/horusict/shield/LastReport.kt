/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * The last report, kept on the phone so closing the app does not lose it. One file in the app's private storage (other apps
 * cannot read it, and backups are off), replaced by every scan. It goes on "Delete the report" and on Quick exit. Never sent.
 * It is kept in the language it was written in, so after a change of language it is not shown.
 */
object LastReport {
    private const val NAME = "last-report.json"
    private const val V = 1

    fun save(ctx: Context, r: ScanResult) { try { File(ctx.filesDir, NAME).writeText(write(r, L.lang)) } catch (e: Exception) { } }
    fun load(ctx: Context): ScanResult? = try { File(ctx.filesDir, NAME).takeIf { it.exists() }?.let { read(it.readText(), L.lang) } } catch (e: Exception) { null }
    fun delete(ctx: Context) { File(ctx.filesDir, NAME).delete() }

    internal fun write(r: ScanResult, lang: String): String {
        fun arr(x: List<String>) = JSONArray(x)
        return JSONObject().put("v", V).put("lang", lang).put("at", r.atMillis).put("score", r.score).put("grade", r.grade).put("verdict", r.verdict)
            .put("headline", r.headline).put("changes", arr(r.changes)).put("verified", arr(r.verified)).put("apps", r.appCount).put("user", r.userAppCount)
            .put("intel", r.intelDate).put("deep", r.deep).put("iocs", r.iocCount).put("basis", arr(r.basis))
            .put("findings", JSONArray(r.findings.map { f -> JSONObject().put("key", f.key).put("sev", f.sev.name).put("title", f.title).put("why", f.why).put("todo", f.todo)
                .put("ev", arr(f.evidence)).put("pkg", f.pkg ?: "").put("fixes", arr(f.fixes.map { it.name })).put("ioc", f.ioc).put("stalker", f.stalker) }))
            .put("checks", JSONArray(r.checks.map { c -> JSONObject().put("name", c.name).put("state", c.state.name).put("detail", c.detail).put("hint", c.hint).put("fix", c.fix?.name ?: "") }))
            .put("exposure", JSONArray(r.exposure.map { JSONObject().put("label", it.label).put("apps", arr(it.apps)) }))
            .put("doors", JSONArray(r.doors.map { JSONObject().put("label", it.label).put("app", it.app).put("state", it.state.name).put("detail", it.detail) }))
            .toString()
    }

    /** null when it was written in another language or by a version that kept it differently. A half-read report is never shown. */
    internal fun read(json: String, lang: String): ScanResult? = try {
        val o = JSONObject(json)
        fun JSONObject.strs(k: String) = getJSONArray(k).let { a -> List(a.length()) { a.getString(it) } }
        fun objs(k: String) = o.getJSONArray(k).let { a -> List(a.length()) { a.getJSONObject(it) } }
        fun fix(n: String) = Fix.entries.firstOrNull { it.name == n }
        if (o.getInt("v") != V || o.getString("lang") != lang) null
        else ScanResult(
            atMillis = o.getLong("at"), score = o.getInt("score"), grade = o.getString("grade"), verdict = o.getString("verdict"), headline = o.getString("headline"),
            findings = objs("findings").map { f -> Finding(f.getString("key"), Sev.valueOf(f.getString("sev")), f.getString("title"), f.getString("why"), f.getString("todo"),
                f.strs("ev"), f.getString("pkg").ifEmpty { null }, f.strs("fixes").mapNotNull { fix(it) }, f.getBoolean("ioc"), f.getBoolean("stalker")) },
            checks = objs("checks").map { c -> Check(c.getString("name"), CheckState.valueOf(c.getString("state")), c.getString("detail"), c.getString("hint"), fix(c.getString("fix"))) },
            changes = o.strs("changes"), verified = o.strs("verified"),
            exposure = objs("exposure").map { Exposure(it.getString("label"), it.strs("apps")) },
            appCount = o.getInt("apps"), userAppCount = o.getInt("user"), intelDate = o.getString("intel"), deep = o.getBoolean("deep"), iocCount = o.getInt("iocs"),
            basis = o.strs("basis"),
            doors = objs("doors").map { Door(it.getString("label"), it.getString("app"), CheckState.valueOf(it.getString("state")), it.getString("detail")) },
        )
    } catch (e: Exception) { null }
}
