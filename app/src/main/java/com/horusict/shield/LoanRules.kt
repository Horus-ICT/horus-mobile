/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

/**
 * Loan apps that can reach the names and photos later used to shame or blackmail a borrower. The yardstick is Google
 * Play's own Financial Services policy (support.google.com/googleplay/android-developer/answer/9876821), which bans
 * personal-loan apps, lead generators and loan calculators from contacts, photos and videos, storage, precise location
 * and phone numbers. Text messages and the call log are added because they serve the same abuse.
 * It judges what the app can reach. It never says an app is unlicensed or a fraud: the phone cannot know that.
 */
object LoanRules {
    private const val P = "android.permission."
    private val names = setOf(P + "READ_CONTACTS")
    private val photos = setOf(P + "READ_MEDIA_IMAGES", P + "READ_MEDIA_VIDEO")
    private val messages = setOf(P + "READ_SMS", P + "RECEIVE_SMS", P + "READ_CALL_LOG")
    private val place = setOf(P + "ACCESS_FINE_LOCATION", P + "READ_PHONE_NUMBERS")
    /** Reaches photos only up to Android 12; newer versions ignore it. */
    private val storage = setOf(P + "READ_EXTERNAL_STORAGE", P + "WRITE_EXTERNAL_STORAGE")

    // whole words (plus common loan compounds): "download" and "انقراض" are not loans, and "السلف" alone is a religious word
    private val latin = Regex("(^|[^a-z])((?:easy|fast|quick|instant|smart|cash|micro|my|get|go|vip|pro|happy|best|eg)?loans?(?:app|cash|now|eg|pro|plus|go)?|microloans?|lending|cash ?advance)([^a-z]|$)", RegexOption.IGNORE_CASE)
    private val arabic = setOf("قرض", "قروض", "قرضي", "قرضك", "سلفه", "سلفني", "سلفتي", "سلفتك", "سلفيات", "اقتراض", "تمويل", "تمويلك")

    fun isLoan(label: String, pkg: String): Boolean {
        if (latin.containsMatchIn(label) || latin.containsMatchIn(pkg)) return true
        val words = label.map { when (it) { 'أ', 'إ', 'آ' -> 'ا'; 'ة' -> 'ه'; 'ى' -> 'ي'; else -> it } }.joinToString("").filter { it !in '\u064B'..'\u0652' && it != '\u0640' }.split(Regex("[^\\p{L}]+"))
        return words.any { w -> w in arabic || w.removePrefix("ال") in arabic || w.removePrefix("لل") in arabic }
    }

    /** What it can be used for, among [perms]. [sdk]: the phone's Android version. */
    fun reach(perms: Set<String>, sdk: Int): List<String> = buildList {
        if (perms.any { it in names }) add(L.t("جهات الاتصال", "الأسماء والأرقام", "your contacts"))
        if (perms.any { it in photos } || sdk < 33 && perms.any { it in storage }) add(L.t("الصور والفيديو", "الصور والفيديو", "your photos and videos"))
        if (perms.any { it in messages }) add(L.t("الرسائل أو سجل المكالمات", "الرسايل أو سجل المكالمات", "your messages or call log"))
        if (perms.any { it in place }) add(L.t("موقعك الدقيق أو رقم هاتفك", "مكانك بالظبط أو رقمك", "your exact location or phone number"))
    }

    private fun shaming(perms: Set<String>, sdk: Int) = perms.any { it in names || it in photos || it in messages } || sdk < 33 && perms.any { it in storage }

    /**
     * null: not a loan app, or it asks for none of this. HIGH: from outside a store and it already reaches names, photos
     * or messages. MED: the same from a store. LOW: it only asks for them, or reaches the location.
     */
    fun judge(a: AppInfo, outside: Boolean, sdk: Int): Sev? = when {
        a.system || !isLoan(a.label, a.pkg) || reach(a.requested + a.granted, sdk).isEmpty() -> null
        shaming(a.granted, sdk) -> if (outside) Sev.HIGH else Sev.MED
        else -> Sev.LOW
    }

    fun finding(a: AppInfo, sev: Sev, sdk: Int, name: String, installer: String): Finding {
        val has = reach(a.granted, sdk); val asks = reach(a.requested + a.granted, sdk)
        val now = sev != Sev.LOW || has.isNotEmpty()
        val what = (if (now) has else asks).joinToString(L.t("، ", "، ", ", "))
        return Finding(
            key = "loan-data:${a.pkg}", sev = sev, ioc = sev == Sev.HIGH, pkg = a.pkg,
            title = if (now) L.t("تطبيق قروض يصل إلى بياناتك: ${a.label}", "تطبيق قروض واصل لبياناتك: ${a.label}", "A loan app can reach your private data: ${a.label}")
                else L.t("تطبيق قروض يطلب أكثر مما يحتاج: ${a.label}", "تطبيق قروض بيطلب أكتر من اللي محتاجه: ${a.label}", "A loan app asks for more than it needs: ${a.label}"),
            why = (if (now) L.t("يصل الآن إلى: $what. ", "واصل دلوقتي لـ: $what. ", "It can now reach: $what. ") else L.t("يطلب الوصول إلى: $what. ", "بيطلب يوصل لـ: $what. ", "It asks for: $what. ")) +
                L.t("تمنع سياسة Google Play تطبيقات القروض من جهات الاتصال والصور والموقع الدقيق، لأن بعضها استخدمها في التشهير بالمقترضين وتهديد معارفهم. هذا لا يعني أن التطبيق غير مرخّص: نحكم على ما يصل إليه فقط.",
                    "سياسة Google Play بتمنع تطبيقات القروض من الأسماء والصور والمكان بالظبط، لأن فيه تطبيقات استخدمتها في فضح الناس وتهديد معارفهم. ده مش معناه إن التطبيق مش مرخّص: إحنا بنحكم على اللي واصل له بس.",
                    "Google Play's policy bans loan apps from contacts, photos and exact location, because some used them to shame borrowers and threaten the people they know. This does not mean the app is unlicensed: we judge only what it can reach."),
            todo = (if (now) L.t("افتح صلاحيات التطبيق وأوقف هذه الصلاحيات. ما نُسخ من قبل لا يعود بإيقافها. ", "افتح صلاحيات التطبيق واقفل الصلاحيات دي. اللي اتنسخ قبل كده مش هيرجع لما تقفلها. ", "Open the app's permissions and turn them off. That does not take back anything already copied. ")
                else L.t("لا تسمح له بها. ", "متوافقش عليها. ", "Do not allow them. ")) +
                L.t("إن هددك أحد، فلا تدفع مقابل السكوت: صوّر الرسائل واحتفظ بها، وبلّغ 108.", "لو حد هددك، متدفعش علشان يسكت: صوّر الرسايل واحتفظ بيها، وبلّغ 108.", "If anyone threatens you, do not pay for silence: screenshot the messages, keep them and report to 108."),
            evidence = listOf("${L.t("التطبيق", "التطبيق", "App")}: $name", "${L.t("المصدر", "المصدر", "Installer")}: $installer"),
            fixes = listOf(Fix.APP_SETTINGS, Fix.UNINSTALL),
        )
    }
}
