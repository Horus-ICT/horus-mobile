/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

/**
 * Who installed whom. Banking malware often arrives in two steps: a harmless-looking app (the dropper), which then
 * installs the real one. Android records which app started each install ("initiating package") and that record cannot
 * be changed later, unlike the installer name. An APK the person opens is started by the phone's own installer, and a
 * phone-to-phone transfer by a system app, so neither appears here.
 */
object InstallTree {
    /** Stores and installers people choose on purpose; installing apps is what they are for. */
    private val installers = setOf("org.fdroid.fdroid", "org.fdroid.basic", "com.looker.droidify", "com.machiav3.neostore", "com.aurora.store", "com.apkpure.aegon", "cm.aptoide.pt",
        "com.uptodown", "com.apkmirror.helper.prod", "com.aefyr.sai", "dev.imranr.obtainium", "com.epicgames.portal", "com.taptap.global", "com.valvesoftware.android.steam.community")

    /** The app on this phone that installed [a], when a person installed that app too; null for stores, the phone itself and adb. */
    fun parent(a: AppInfo, byPkg: Map<String, AppInfo>, stores: Set<String>, self: String): AppInfo? {
        if (a.system) return null
        val by = a.initiator ?: a.installer ?: return null // before Android 11 only the installer name exists
        if (by == a.pkg || by == self || by in stores || by in installers) return null
        return byPkg[by]?.takeIf { !it.system }
    }

    /** HIGH when the app that did it came from outside a store itself; MED when a store app did it. */
    fun finding(a: AppInfo, by: AppInfo, byOutside: Boolean, name: String, byName: String, date: String): Finding = Finding(
        key = "dropped-by:${a.pkg}", sev = if (byOutside) Sev.HIGH else Sev.MED, ioc = byOutside, pkg = a.pkg,
        title = L.t("تطبيق ثبّته تطبيق آخر، لا أنت ولا المتجر: ${a.label}", "تطبيق سطّبه تطبيق تاني، مش إنت ولا المتجر: ${a.label}", "An app installed by another app, not by you or a store: ${a.label}"),
        why = L.t("سجّل أندرويد أن ${by.label} هو من بدأ تثبيته. تصل برامج سرقة الحسابات كثيرًا على خطوتين: تطبيق يبدو عاديًا، ثم يثبّت التطبيق الحقيقي.",
            "أندرويد مسجّل إن ${by.label} هو اللي بدأ تسطيبه. برامج سرقة الحسابات كتير بتيجي على خطوتين: تطبيق شكله عادي، وبعدين يسطّب التطبيق الحقيقي.",
            "Android recorded that ${by.label} started the install. Account-stealing malware often comes in two steps: an ordinary-looking app, which then installs the real one."),
        todo = L.t("إن لم تكن وافقت على ذلك وأنت تعرف السبب، فاحذف التطبيقين معًا: إن حذفت واحدًا فقد يعيد الآخر تثبيته.", "لو مش إنت اللي وافقت وإنت عارف السبب، امسح الاتنين مع بعض: لو مسحت واحد ممكن التاني يرجّعه.",
            "If you did not agree to this knowing why, uninstall both: if you remove only one, the other may bring it back."),
        evidence = listOf("${L.t("التطبيق", "التطبيق", "App")}: $name", "${L.t("ثبّته", "سطّبه", "Installed by")}: $byName", "${L.t("تاريخ التثبيت", "اتسطّب", "Installed")}: $date"),
        fixes = listOf(Fix.UNINSTALL, Fix.APP_SETTINGS),
    )
}
