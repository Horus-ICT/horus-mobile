/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

/**
 * The map of eyes: for each thing worth hiding (screen, typing, messages, photos...), which apps can see it now.
 * Most spying needs no exploit, only an access somebody allowed. Pure: built from what the scan already read.
 * Apps that came with the phone are left out, as removing their access can break it; the screen says so.
 */
object Eyes {
    enum class Kind { SCREEN, TYPING, MESSAGES, NOTIFICATIONS, PHOTOS, MICROPHONE, CAMERA, PLACE, CONTACTS, NETWORK }
    /** [note]: what makes this one different (in use now, declared as a disability tool...), empty when nothing does. */
    data class Who(val pkg: String, val label: String, val outside: Boolean, val note: String = "")
    data class Eye(val kind: Kind, val who: List<Who>)

    private const val P = "android.permission."

    fun canSeePhotos(a: AppInfo, sdk: Int): Boolean =
        a.allFiles || P + "READ_MEDIA_IMAGES" in a.granted || P + "READ_MEDIA_VIDEO" in a.granted || sdk < 33 && P + "READ_EXTERNAL_STORAGE" in a.granted

    /** [outside] is the scan's own rule (Analyzer.isSideloaded), passed in so tests can run without the analyzer. */
    fun build(d: DeviceData, outside: (AppInfo) -> Boolean): List<Eye> {
        val user = d.apps.filter { !it.system && it.pkg != d.selfPkg }
        fun eye(k: Kind, note: (AppInfo) -> String = { "" }, has: (AppInfo) -> Boolean) =
            Eye(k, user.filter(has).map { Who(it.pkg, it.label, outside(it), note(it)) }.sortedWith(compareByDescending<Who> { it.outside }.thenByDescending { it.note.isNotEmpty() }.thenBy { it.label.lowercase() }))
        fun perm(vararg p: String): (AppInfo) -> Boolean = { a -> p.any { P + it in a.granted } }
        return listOf(
            eye(Kind.SCREEN, { if (it.pkg in d.accTools) L.t("يعلن أنه أداة لذوي الإعاقة", "بيقول إنه أداة لذوي الإعاقة", "says it is a disability tool") else "" }) { it.pkg in d.accessibility },
            eye(Kind.TYPING, { if (it.pkg == d.keyboard) L.t("لوحة المفاتيح المستخدمة الآن", "الكيبورد اللي شغال دلوقتي", "the keyboard in use now") else "" }) { it.pkg in d.keyboards },
            eye(Kind.MESSAGES, { if (it.pkg == d.defaultSms) L.t("تطبيق الرسائل الافتراضي", "تطبيق الرسايل الأساسي", "the default SMS app") else "" }) { it.pkg == d.defaultSms || perm("READ_SMS", "RECEIVE_SMS")(it) },
            eye(Kind.NOTIFICATIONS) { it.pkg in d.notifListeners },
            eye(Kind.PHOTOS, { if (it.allFiles) L.t("كل ملفات الهاتف", "كل ملفات الموبايل", "every file on the phone") else "" }) { canSeePhotos(it, d.sdk) },
            eye(Kind.MICROPHONE, has = perm("RECORD_AUDIO")),
            eye(Kind.CAMERA, has = perm("CAMERA")),
            eye(Kind.PLACE, { if (P + "ACCESS_BACKGROUND_LOCATION" in it.granted) L.t("حتى وهو مغلق", "حتى وهو مقفول", "even while closed") else "" }, perm("ACCESS_FINE_LOCATION", "ACCESS_BACKGROUND_LOCATION")),
            eye(Kind.CONTACTS, has = perm("READ_CONTACTS", "READ_CALL_LOG")),
            Eye(Kind.NETWORK, emptyList()),
        )
    }

    /** What stands between the phone and the internet; these are settings, not apps. */
    fun network(d: DeviceData): List<String> = buildList {
        if (d.vpn) add(L.t("VPN يعمل الآن: يمر به كل اتصالك", "فيه VPN شغال: كل اتصالك بيعدّي منه", "A VPN is on: all your traffic goes through it"))
        if (d.proxy != null) add(L.t("Proxy مضبوط: ", "Proxy متظبط: ", "A proxy is set: ") + d.proxy)
        if (d.userCerts.isNotEmpty()) add(L.t("شهادات أمان مضافة (${d.userCerts.size}): قد تسمح بقراءة اتصالك المشفّر", "شهادات أمان متضافة (${d.userCerts.size}): ممكن تخلي حد يقرا اتصالك المشفّر", "Added security certificates (${d.userCerts.size}): they can allow encrypted traffic to be read"))
    }

    fun name(k: Kind): String = when (k) {
        Kind.SCREEN -> L.t("شاشتك، وينقر بدلًا منك", "شاشتك، ويدوس بدالك", "Your screen, and taps for you")
        Kind.TYPING -> L.t("كل ما تكتبه", "كل اللي بتكتبه", "Everything you type")
        Kind.MESSAGES -> L.t("رسائل SMS ورموز البنك", "رسايل SMS وأكواد البنك", "Text messages and bank codes")
        Kind.NOTIFICATIONS -> L.t("الإشعارات، ومنها واتساب", "الإشعارات، ومنها واتساب", "Notifications, WhatsApp included")
        Kind.PHOTOS -> L.t("صورك وملفاتك", "صورك وملفاتك", "Your photos and files")
        Kind.MICROPHONE -> L.t("صوتك", "صوتك", "Your voice")
        Kind.CAMERA -> L.t("الكاميرا", "الكاميرا", "The camera")
        Kind.PLACE -> L.t("مكانك بالضبط", "مكانك بالظبط", "Your exact location")
        Kind.CONTACTS -> L.t("الأسماء وسجل المكالمات", "الأسماء وسجل المكالمات", "Contacts and call log")
        Kind.NETWORK -> L.t("اتصالك بالإنترنت", "اتصالك بالنت", "Your internet traffic")
    }

    /**
     * A keyboard sees every password and message typed. One from outside a store is a sign when it is the one in use;
     * a well-known keyboard from a store is only listed on the map.
     */
    fun keyboardFinding(d: DeviceData, a: AppInfo, outside: Boolean, name: String, installer: String): Finding? {
        if (a.system || !outside || a.pkg !in d.keyboards) return null
        val now = a.pkg == d.keyboard
        return Finding(
            key = "keyboard:${a.pkg}", sev = if (now) Sev.HIGH else Sev.MED, ioc = now, pkg = a.pkg,
            title = if (now) L.t("لوحة المفاتيح التي تكتب بها من خارج المتجر: ${a.label}", "الكيبورد اللي بتكتب بيه من برّه المتجر: ${a.label}", "The keyboard you type with came from outside a store: ${a.label}")
                else L.t("لوحة مفاتيح مفعّلة من خارج المتجر: ${a.label}", "كيبورد متفعّل من برّه المتجر: ${a.label}", "An enabled keyboard came from outside a store: ${a.label}"),
            why = L.t("ترى لوحة المفاتيح كل حرف تكتبه: كلمات المرور والرسائل وأرقام البطاقات. لوحات المفاتيح المزيفة من أبسط طرق التجسس.", "الكيبورد بيشوف كل حرف بتكتبه: الباسوردات والرسايل وأرقام الكروت. والكيبورد المضروب من أسهل طرق التجسس.",
                "A keyboard sees every letter you type: passwords, messages, card numbers. A fake keyboard is one of the simplest ways to spy."),
            todo = L.t("إن لم تكن أنت من ثبّته، فاختر لوحة مفاتيح الهاتف الأصلية من إعدادات اللغة والإدخال، ثم احذفه، وغيّر كلمات مرورك المهمة من جهاز آخر.", "لو مش إنت اللي سطّبته، اختار كيبورد الموبايل الأصلي من إعدادات اللغة والإدخال، وبعدين امسحه، وغيّر باسورداتك المهمة من جهاز تاني.",
                "If you did not install it, choose the phone's own keyboard in Language and input settings, uninstall this one, and change your important passwords from another device."),
            evidence = listOf("${L.t("التطبيق", "التطبيق", "App")}: $name", "${L.t("المصدر", "المصدر", "Installer")}: $installer"),
            fixes = listOf(Fix.APP_SETTINGS, Fix.UNINSTALL),
        )
    }
}
