/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

/**
 * "Check an app before you install it": an APK file someone sent (WhatsApp, Telegram, a download) is read on the phone,
 * never installed and never uploaded. Reading it (package, name, permissions, signer, file fingerprint) is in
 * App.checkApk; this file only judges what was read, so the rules can be tested off the phone.
 */
object ApkCheck {
    /** What the file says about itself. [certSha1]: signer certificates, uppercase hex. [sha256]: the whole file. */
    data class Facts(
        val pkg: String,
        val label: String,
        val version: String,
        val perms: Set<String>,
        val accessibility: Boolean,
        val notifListener: Boolean,
        val deviceAdmin: Boolean,
        val certSha1: List<String>,
        val certSubjects: List<String>,
        val sha256: String,
        /** How the file is built (ApkFile). */
        val shape: ApkFile.Shape = ApkFile.Shape(),
        /** The keys it is signed with, as [SignerId] writes them. */
        val signerIds: List<String> = emptyList(),
    )

    data class Result(val verdict: String, val signals: List<Signal>, val brand: String?)

    private const val P = "android.permission."
    private val smsPerms = setOf(P + "READ_SMS", P + "RECEIVE_SMS")
    private val spyPerms = listOf(
        P + "RECORD_AUDIO" to Triple("الميكروفون", "المايك", "the microphone"),
        P + "CAMERA" to Triple("الكاميرا", "الكاميرا", "the camera"),
        P + "ACCESS_FINE_LOCATION" to Triple("موقعك الدقيق", "مكانك بالظبط", "your exact location"),
        P + "READ_CONTACTS" to Triple("جهات الاتصال", "الأسماء والأرقام", "your contacts"),
        P + "READ_CALL_LOG" to Triple("سجل المكالمات", "سجل المكالمات", "your call log"),
        P + "READ_SMS" to Triple("الرسائل", "الرسايل", "your text messages"),
    )

    /**
     * The verdict: "danger" (a known bad file, stalkerware, a fake of an official app), "suspicious" (powers that
     * banking trojans and spy apps use together), or "none" (no signs found; never "safe").
     * [learnt]: official signing certificates this phone has seen from a store (EgApps.pins()).
     */
    fun judge(f: Facts, intel: IntelData, learnt: Map<String, Set<String>> = emptyMap(), sdk: Int = android.os.Build.VERSION.SDK_INT.let { if (it > 0) it else 35 }): Result {
        val s = ArrayList<Signal>()
        var verdict = "none"
        fun bad(msa: String, eg: String, en: String) { s.add(Signal("bad", L.t(msa, eg, en))); verdict = "danger" }
        fun warn(msa: String, eg: String, en: String) { s.add(Signal("warn", L.t(msa, eg, en))); if (verdict == "none") verdict = "suspicious" }
        fun note(msa: String, eg: String, en: String) = s.add(Signal("note", L.t(msa, eg, en)))

        val h = f.sha256.lowercase()
        if (h.isNotEmpty() && h in intel.malwareHashes) bad(
            "بصمة هذا الملف مسجّلة كبرمجية خبيثة في قاعدة التهديدات. لا تثبّته.",
            "بصمة الملف ده متسجلة كبرمجية خبيثة في قاعدة التهديدات. متسطّبهوش.",
            "This file's fingerprint is listed as malware in the threat intel. Do not install it.")
        else f.signerIds.firstNotNullOfOrNull { intel.badSigners[it] }?.let { k -> warn(
            "موقّع بالمفتاح نفسه الذي وُقّعت به ملفات خبيثة معروفة (${k.family}، عددها ${k.files}). لا تثبّته إلا إذا كنت تثق بمصدره.",
            "متوقّع بنفس المفتاح اللي اتوقّع بيه ملفات خبيثة معروفة (${k.family}، عددها ${k.files}). متسطّبهوش غير لو واثق في مصدره.",
            "It is signed with the same key as ${k.files} known malware files (${k.family}). Do not install it unless you trust where it came from.") }

        val stalker = intel.byPackage[f.pkg] ?: f.certSha1.firstNotNullOfOrNull { intel.byCert[it.uppercase()] }
        if (stalker != null) bad(
            "هذا برنامج تجسس معروف (${stalker.name}). يُثبَّت عادة على هاتف شخص آخر لمراقبته.",
            "ده برنامج تجسس معروف (${stalker.name}). بيتسطّب عادة على موبايل حد تاني علشان يراقبه.",
            "This is known stalkerware (${stalker.name}). It is usually installed on someone else's phone to watch them.")

        val official = EgApps.brandOf(f.pkg)
        var brand: String? = official?.name
        if (official != null) {
            val expected = EgApps.expected(f.pkg, learnt)
            if (EgApps.certMismatch(expected, f.certSha1)) bad(
                "يحمل اسم حزمة «${official.name}» الرسمي، لكن توقيعه ليس توقيع التطبيق الرسمي. هذه نسخة مزيفة.",
                "واخد اسم حزمة «${official.name}» الرسمي، بس توقيعه مش توقيع التطبيق الرسمي. دي نسخة مضروبة.",
                "It uses the official «${official.name}» package name, but it is not signed like the official app. This is a fake copy.")
            else note(
                "يحمل اسم حزمة «${official.name}». حتى لو كان أصليًا، ثبّت تطبيقات البنوك والمحافظ من Google Play فقط.",
                "واخد اسم حزمة «${official.name}». حتى لو أصلي، سطّب تطبيقات البنوك والمحافظ من Google Play بس.",
                "It uses the «${official.name}» package name. Even if it is genuine, install bank and wallet apps from Google Play only.")
        } else {
            EgApps.imitatesName(f.label, f.pkg)?.let { b ->
                brand = b.name
                bad("اسمه يشبه «${b.name}» لكنه ليس التطبيق الرسمي. التطبيقات البنكية المزيفة تسرق الرقم السري ورموز التحقق.",
                    "اسمه شبه «${b.name}» بس هو مش التطبيق الرسمي. تطبيقات البنوك المضروبة بتسرق الباسورد وأكواد التحقق.",
                    "Its name looks like «${b.name}» but it is not the official app. Fake bank apps steal your PIN and verification codes.")
            }
        }
        if (f.pkg in EgApps.whatsappMods) bad(
            "نسخة معدّلة من واتساب. تطلب حساب واتساب الخاص بك وتُستخدم كثيرًا لزرع برامج التجسس.",
            "نسخة معدّلة من واتساب. بتطلب حساب واتساب بتاعك وبتتستخدم كتير لزرع برامج التجسس.",
            "A modified WhatsApp. It asks for your WhatsApp account and is a common way to plant spyware.")
        else if (f.pkg !in EgApps.whatsappOfficial && Regex("whats.?app|واتس ?[اآ]ب|واتساب", RegexOption.IGNORE_CASE).containsMatchIn(f.label)) warn(
            "اسمه فيه «واتساب» لكنه ليس واتساب الرسمي. إن طلب رقمك أو كود واتساب فهو نسخة معدّلة؛ لا تكمل.",
            "اسمه فيه «واتساب» بس هو مش واتساب الرسمي. لو طلب رقمك أو كود واتساب يبقى نسخة معدّلة؛ متكملش.",
            "Its name has \"WhatsApp\" in it, but it is not the official WhatsApp. If it asks for your number or a WhatsApp code, it is a modified copy: stop.")

        // powers that only make sense together for stealing codes or taking over the phone
        val sms = f.perms.any { it in smsPerms }
        if (f.accessibility && sms) warn(
            "يطلب قراءة الرسائل والتحكم في الشاشة (Accessibility) معًا. هذا ما تفعله التطبيقات التي تسرق رموز التحقق البنكية.",
            "بيطلب يقرا الرسايل ويتحكم في الشاشة (Accessibility) مع بعض. ده اللي بتعمله التطبيقات اللي بتسرق أكواد البنك.",
            "It asks to read text messages and to control the screen (Accessibility) together. That is what apps that steal bank codes do.")
        if (f.accessibility && (P + "SYSTEM_ALERT_WINDOW") in f.perms) warn(
            "يطلب التحكم في الشاشة والظهور فوق التطبيقات معًا، وهو أسلوب أحصنة طروادة البنكية لعرض شاشة دخول مزيفة.",
            "بيطلب يتحكم في الشاشة ويظهر فوق التطبيقات مع بعض، وده أسلوب أحصنة طروادة البنكية علشان تعرض شاشة دخول مزيفة.",
            "It asks to control the screen and to draw over other apps together, the way banking trojans show a fake login screen.")
        if (f.notifListener && sms) warn(
            "يطلب قراءة الإشعارات والرسائل معًا، فيستطيع رؤية كل رمز تحقق يصلك.",
            "بيطلب يقرا الإشعارات والرسايل مع بعض، فيقدر يشوف أي كود تحقق يوصلك.",
            "It asks to read notifications and text messages, so it can see every verification code you get.")
        if (f.accessibility && (P + "REQUEST_INSTALL_PACKAGES") in f.perms) warn(
            "يطلب التحكم في الشاشة وتثبيت تطبيقات أخرى معًا، وهو شكل التطبيقات التي تنزّل برامج خبيثة بعد تثبيتها.",
            "بيطلب يتحكم في الشاشة ويسطّب تطبيقات تانية مع بعض، وده شكل التطبيقات اللي بتنزّل برامج خبيثة بعد ما تتسطّب.",
            "It asks to control the screen and to install other apps, the pattern of apps that download malware after they are installed.")
        if (f.deviceAdmin) warn(
            "يطلب أن يصبح «مسؤول الجهاز»، فيصعب حذفه ويستطيع قفل الهاتف أو مسحه.",
            "بيطلب يبقى «مسؤول الجهاز»، فيبقى صعب يتمسح ويقدر يقفل الموبايل أو يمسحه.",
            "It asks to become a device admin, which makes it hard to remove and lets it lock or wipe the phone.")
        if (f.accessibility && (P + "FOREGROUND_SERVICE_MEDIA_PROJECTION") in f.perms) warn(
            "يطلب رؤية شاشتك والتحكم فيها معًا، مثل برامج التحكم عن بُعد. إن طلب منك متصل تثبيته فالأغلب أنها عملية نصب: أغلق المكالمة.",
            "بيطلب يشوف شاشتك ويتحكم فيها مع بعض، زي برامج التحكم عن بعد. لو حد كلمك وطلب تسطّبه فالأغلب إنه نصب: اقفل المكالمة.",
            "It asks to see your screen and control it, like remote-control apps. If a caller told you to install it, it is most likely a scam: hang up.")

        // how the file is built. Packing alone is only a note: some honest companies, banks included, protect their code this way
        val installs = (P + "REQUEST_INSTALL_PACKAGES") in f.perms
        if (f.shape.hidden) {
            if (official == null && (f.accessibility || sms || f.notifListener || f.deviceAdmin || installs)) warn(
                "يخفي معظم الكود الخاص به، فلا يمكن معرفة ما يفعله، ويطلب في الوقت نفسه صلاحيات خطيرة. البرامج الخبيثة تتخفى هكذا كثيرًا.",
                "مخبّي معظم الكود بتاعه، فمحدش يقدر يعرف بيعمل إيه، وفي نفس الوقت بيطلب صلاحيات خطيرة. البرامج الخبيثة بتستخبى كده كتير.",
                "It hides most of its code, so what it does cannot be read, and it also asks for dangerous access. Malware often hides this way.")
            else note(
                "يخفي معظم الكود الخاص به، فلم نستطع قراءة ما يفعله. بعض الشركات تفعل ذلك لحماية برامجها، والبرامج الخبيثة تفعله أيضًا.",
                "مخبّي معظم الكود بتاعه، فمقدرناش نقرا بيعمل إيه. فيه شركات بتعمل كده علشان تحمي برامجها، والبرامج الخبيثة بتعمله كمان.",
                "It hides most of its code, so we could not read what it does. Some companies do this to protect their apps, and malware does it too.")
        }
        if (f.shape.carried.isNotEmpty()) {
            if (installs) warn(
                "يحمل بداخله تطبيقًا آخر كاملًا ويطلب إذن تثبيت التطبيقات. هكذا تعمل التطبيقات التي تزرع برنامجًا خبيثًا بعد تثبيتها.",
                "شايل جواه تطبيق تاني كامل وبيطلب إذن يسطّب تطبيقات. دي طريقة التطبيقات اللي بتزرع برنامج خبيث بعد ما تتسطّب.",
                "It carries another complete app inside and asks to install apps. That is how apps that plant malware after installing work.")
            else note("يحمل بداخله تطبيقًا آخر كاملًا.", "شايل جواه تطبيق تاني كامل.", "It carries another complete app inside.")
        }
        if (f.shape.tampered.isNotEmpty()) warn(
            "بنية هذا الملف محرّفة بحيث تفشل برامج الفحص في قراءته. أدوات صنع التطبيقات العادية لا تفعل ذلك.",
            "تركيبة الملف ده متلعوب فيها علشان برامج الفحص متعرفش تقراه. أدوات عمل التطبيقات العادية مش بتعمل كده.",
            "This file was altered so that checking tools fail to read it. Ordinary app-building tools do not do that.")
        // storage access alone still reaches photos on Android 12 and older
        if (official == null && LoanRules.isLoan(f.label, f.pkg)) LoanRules.reach(f.perms, sdk).takeIf { it.isNotEmpty() }?.let { r -> warn(
            "تطبيق قروض يطلب: ${r.joinToString("، ")}. سياسة Google Play تمنع تطبيقات القروض من ذلك، وقد استُخدم في التشهير بالمقترضين.",
            "تطبيق قروض بيطلب: ${r.joinToString("، ")}. سياسة Google Play بتمنع تطبيقات القروض من كده، واتستخدم قبل كده في فضح الناس.",
            "A loan app that asks for: ${r.joinToString(", ")}. Google Play's policy bans loan apps from this, and it has been used to shame borrowers.") }
        if (f.certSubjects.any { it.contains("CN=Android Debug", ignoreCase = true) }) note(
            "موقّع بمفتاح تجربة (Android Debug)، لا بمفتاح شركة. التطبيقات الحقيقية المنشورة لا تُوقّع هكذا.",
            "متوقّع بمفتاح تجربة (Android Debug)، مش بمفتاح شركة. التطبيقات الحقيقية المنشورة مش بتتوقّع كده.",
            "It is signed with a test key (Android Debug), not a company key. Real published apps are not signed this way.")

        val spy = spyPerms.filter { it.first in f.perms }.map { it.second }
        if (spy.isNotEmpty()) note(
            "يطلب الوصول إلى: " + spy.joinToString("، ") { it.first } + ".",
            "بيطلب يوصل لـ: " + spy.joinToString("، ") { it.second } + ".",
            "It asks for access to: " + spy.joinToString(", ") { it.third } + ".")
        return Result(verdict, s, brand)
    }
}
