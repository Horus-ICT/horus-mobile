package com.horusict.shield
class DeepData; class RootData; object Attest { class Result }
object Studio { fun on(k: String) = true; val brands: List<EgApps.Brand>? = null }
object Analyzer { fun isSideloaded(a: AppInfo, me: String) = true }
fun main(a: Array<String>) {
    // *.facts files written by facts.py; hashes.txt and stalker.txt written by judge.py
    val hashes = java.io.File(a[1], "hashes.txt").readLines().toSet()
    val st = java.io.File(a[1], "stalker.txt").readLines().map { it.split('\t') }.map { Stalker(it[0], it[1], it[2].split(',').filter { x -> x.isNotEmpty() }, it[3].split(',').filter { x -> x.isNotEmpty() }) }
    val intel = IntelData("lab", "lab", st, emptyMap(), emptyMap(), emptyList(), emptyList(), emptySet(), hashes)
    val none = IntelData("lab", "lab", st, emptyMap(), emptyMap(), emptyList(), emptyList(), emptySet())
    L.lang = "en"
    println("file\twith_list\trules_only\twhy")
    java.io.File(a[0]).listFiles()!!.filter { it.name.endsWith(".facts") }.sorted().forEach { f ->
        try {
            val l = f.readLines(); fun s(i: Int) = l[i].split('\t').filter { it.isNotEmpty() }.toSet()
            val classes = l.drop(9)
            val shape = ApkFile.read(java.io.File(l[8]), classes)
            val x = ApkCheck.Facts(l[0], l[1], "", s(2), l[3][0] == '1', l[3][1] == '1', l[3][2] == '1', s(4).toList(), emptyList(), l[5], shape)
            val r = ApkCheck.judge(x, intel, sdk = 34); val q = ApkCheck.judge(x, none, sdk = 34)
            println(f.nameWithoutExtension + "\t" + r.verdict + "\t" + q.verdict + "\t" + q.signals.filter { it.level != "note" }.joinToString(" | ") { it.text })
        } catch (e: Throwable) { println(f.nameWithoutExtension + "\terror\terror\t" + e) }
    }
}
