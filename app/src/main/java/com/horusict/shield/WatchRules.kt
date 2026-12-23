/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

/**
 * Monitoring apps by what they are and do, for the ones no list knows yet.
 *  - DECLARED: the app says so itself. Google Play requires monitoring apps to carry the "isMonitoringTool" flag
 *    (support.google.com/googleplay/android-developer/answer/12955211).
 *  - PATTERN: it can hear, see and read at once, and hides or came from outside a store. Each access alone is ordinary.
 *  - DRIP: a little data every single day, under the size the upload rules look for.
 */
object WatchRules {
    private const val P = "android.permission."

    /** The senses of a spy: what each group of access gives it. One point each, however many permissions are in the group. */
    fun senses(a: AppInfo, d: DeviceData): Set<String> = buildSet {
        fun has(vararg p: String) = p.any { P + it in a.granted }
        if (a.pkg in d.accessibility) add("screen")
        if (a.pkg in d.notifListeners) add("notifications")
        if (has("RECORD_AUDIO")) add("microphone")
        if (has("CAMERA")) add("camera")
        if (has("ACCESS_BACKGROUND_LOCATION") || d.sdk < 29 && has("ACCESS_FINE_LOCATION")) add("location always")
        if (has("READ_SMS", "RECEIVE_SMS") || a.pkg == d.defaultSms) add("messages")
        if (has("READ_CALL_LOG")) add("call log")
        if (has("READ_CONTACTS")) add("contacts")
        if (Eyes.canSeePhotos(a, d.sdk)) add("photos")
    }

    /**
     * Five senses for an app that hides, or six for one from outside a store. A store app with an icon is never judged:
     * a messenger from a store has as many, and the map of eyes already shows it.
     */
    fun pattern(a: AppInfo, d: DeviceData, outside: Boolean): Boolean {
        if (a.system) return false
        val n = senses(a, d).size
        return !a.launcher && n >= 5 || outside && n >= 6
    }

    /** [days]: megabytes sent on each of the last seven days. Six of seven days with 2 MB or more, under 50 MB in all. */
    fun drip(a: AppInfo, d: DeviceData, outside: Boolean, days: List<Long>): Boolean =
        !a.system && (outside || !a.launcher) && days.size == 7 && days.count { it >= 2 } >= 6 && days.sum() < 50 && senses(a, d).size >= 2

    /** The flag's value as the rules compare it; null when it is missing or blank, which declares nothing. */
    fun flag(raw: Any?): String? = raw?.toString()?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }

    /**
     * [outside]: not from a store. Any app can write "enterprise_management" in its own manifest, so that word lowers the
     * finding only for a store app, where Google reviews the claim. From outside a store it stays as serious as any other.
     */
    fun declared(a: AppInfo, name: String, installer: String, outside: Boolean): Finding? {
        val m = flag(a.monitor) ?: return null
        if (a.system) return null
        val company = m == "enterprise_management"
        val work = company && !outside
        return Finding(
            key = "monitoring-tool:${a.pkg}", sev = if (work) Sev.MED else Sev.HIGH, ioc = !work, pkg = a.pkg, stalker = !work,
            title = L.t("تطبيق مراقبة يعلن ذلك بنفسه: ${a.label}", "تطبيق مراقبة وبيقول كده بنفسه: ${a.label}", "A monitoring app, by its own declaration: ${a.label}"),
            why = if (work) L.t("يعلن أنه لإدارة أجهزة الشركات ومراقبة الموظفين. هذا طبيعي في هاتف عمل فقط.", "بيقول إنه لإدارة أجهزة الشركات ومراقبة الموظفين. ده طبيعي في موبايل الشغل بس.", "It says it is for companies to manage and monitor staff. That is normal on a work phone only.")
                else if (company) L.t("يقول إنه لإدارة أجهزة الشركات، لكنه جاء من خارج المتجر، وأي تطبيق يستطيع أن يكتب ذلك عن نفسه. إن لم تكن جهة عملك هي من ثبّتته، فقد يكون أحد يراقبك.", "بيقول إنه لإدارة أجهزة الشركات، بس جه من برّه المتجر، وأي تطبيق يقدر يكتب كده عن نفسه. لو مش شغلك اللي سطّبه، ممكن يكون حد بيراقبك.",
                    "It says it is for companies, but it came from outside a store, and any app can write that about itself. If your employer did not install it, someone may be watching you.")
                else L.t("صُنع ليرى شخص آخر ما على هذا الهاتف، غالبًا لمتابعة الأبناء. إن كان هذا هاتفك أنت وأنت بالغ، فمن ثبّته يراقبك.", "معمول علشان حد تاني يشوف اللي على الموبايل ده، غالبًا لمتابعة الأولاد. لو ده موبايلك إنت وإنت كبير، يبقى اللي سطّبه بيراقبك.",
                    "It is made for someone else to see what is on this phone, usually a parent. If this is your own phone and you are an adult, whoever installed it is watching you."),
            todo = L.t("إن كنت تعرفه ووافقت عليه فلا مشكلة. وإن لم تكن، فلا تحذفه فورًا: من ثبّته سيعرف. اقرأ خطة الأمان أولًا.", "لو عارفه وموافق عليه مفيش مشكلة. ولو لأ، متمسحوش على طول: اللي سطّبه هيعرف. اقرا خطة الأمان الأول.",
                "If you know it and agreed to it, that is fine. If not, do not remove it straight away: whoever installed it will know. Read the safety plan first."),
            evidence = listOf("${L.t("التطبيق", "التطبيق", "App")}: $name", "isMonitoringTool: $m", "${L.t("المصدر", "المصدر", "Installer")}: $installer"),
            fixes = listOf(Fix.APP_SETTINGS, Fix.UNINSTALL),
        )
    }

    fun patternFinding(a: AppInfo, d: DeviceData, name: String, installer: String): Finding = Finding(
        key = "watch-pattern:${a.pkg}", sev = Sev.HIGH, ioc = true, pkg = a.pkg, stalker = true,
        title = L.t("تطبيق يستطيع مراقبة كل شيء تقريبًا: ${a.label}", "تطبيق يقدر يراقب كل حاجة تقريبًا: ${a.label}", "An app that can watch almost everything: ${a.label}"),
        why = (if (!a.launcher) L.t("بلا أيقونة على الشاشة، و", "من غير أيقونة على الشاشة، و", "It has no icon on the screen, and ") else L.t("جاء من خارج المتجر، و", "جه من برّه المتجر، و", "It came from outside a store, and ")) +
            L.t("يصل إلى ${senses(a, d).size} أشياء خاصة في وقت واحد. كل صلاحية وحدها عادية، لكن اجتماعها هو شكل برامج التجسس.", "واصل لـ ${senses(a, d).size} حاجات خاصة في نفس الوقت. كل صلاحية لوحدها عادية، بس تجميعهم مع بعض هو شكل برامج التجسس.",
                "it reaches ${senses(a, d).size} private things at once. Each access alone is ordinary; together they are the shape of spyware."),
        todo = L.t("إن لم تكن تعرفه، فلا تحذفه فورًا إن شعرت بخطر: احفظ ملخص الفحص واقرأ خطة الأمان، ثم اسحب صلاحياته واحذفه.", "لو مش عارفه، متمسحوش على طول لو حاسس بخطر: احفظ ملخص الفحص واقرا خطة الأمان، وبعدين اسحب صلاحياته وامسحه.",
            "If you do not know it, do not remove it straight away if you feel at risk: save the scan summary and read the safety plan, then take its access away and uninstall it."),
        evidence = listOf("${L.t("التطبيق", "التطبيق", "App")}: $name", "${L.t("المصدر", "المصدر", "Installer")}: $installer") + senses(a, d).map { "+ $it" },
        fixes = listOf(Fix.APP_SETTINGS, Fix.UNINSTALL),
    )

    fun dripFinding(a: AppInfo, days: List<Long>, name: String): Finding = Finding(
        key = "daily-upload:${a.pkg}", sev = if (a.launcher) Sev.MED else Sev.HIGH, ioc = !a.launcher, pkg = a.pkg,
        title = L.t("${a.label} يرسل بيانات كل يوم", "${a.label} بيبعت بيانات كل يوم", "${a.label} sends data every day"),
        why = L.t("كمية صغيرة كل يوم طوال الأسبوع، ويصل إلى أشياء خاصة على هاتفك. قد يكون ذلك طبيعيًا، وقد يكون تسريبًا بطيئًا حتى لا تلاحظه.", "كمية صغيرة كل يوم طول الأسبوع، وواصل لحاجات خاصة على موبايلك. ممكن يكون طبيعي، وممكن يكون تسريب بالراحة علشان متاخدش بالك.",
            "A small amount every day of the week, and it reaches private things on your phone. It may be normal, or a slow leak meant to go unnoticed."),
        todo = L.t("إن لم تكن تعرف ماذا يرسل، فلا تحذفه فورًا إن شعرت بخطر: احفظ ملخص الفحص واقرأ خطة الأمان، ثم احذفه.", "لو مش عارف بيبعت إيه، متمسحوش على طول لو حاسس بخطر: احفظ ملخص الفحص واقرا خطة الأمان، وبعدين امسحه.",
            "If you do not know what it sends, do not remove it straight away if you feel at risk: save the scan summary and read the safety plan, then uninstall it."),
        evidence = listOf("${L.t("التطبيق", "التطبيق", "App")}: $name", "MB / day: ${days.joinToString(" ")}"), fixes = listOf(Fix.APP_SETTINGS, Fix.UNINSTALL),
    )
}
