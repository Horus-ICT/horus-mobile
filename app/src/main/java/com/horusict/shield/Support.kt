/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

/**
 * Android versions Google no longer fixes. "Your update is late" is no help when no update will come, so such a phone
 * gets a plan instead: what to stop doing on it, and what to look for in the next one.
 */
object Support {
    /**
     * The oldest version in Google's monthly bulletin: Android 14 in the bulletin of 2026-12-01 (Android 13 was last in
     * the one of 2025-12-01). Check it when a new Android comes out: source.android.com/docs/security/bulletin
     */
    const val OLDEST_SDK = 34
    const val OLDEST_NAME = "14"

    /** Some makers keep fixing an old version themselves: a recent patch means this phone is still looked after. */
    fun ended(sdk: Int, patchAgeDays: Int?): Boolean = sdk < OLDEST_SDK && (patchAgeDays == null || patchAgeDays > 120)

    /** What the scan adds, whether or not the patch date could be read ([patchAgeDays] null, [shownPatch] empty). */
    fun judge(sdk: Int, release: String, patchAgeDays: Int?, shownPatch: String): Finding? =
        if (ended(sdk, patchAgeDays)) finding(release, shownPatch.ifBlank { L.t("غير معروف", "مش معروف", "unknown") }) else null

    fun finding(release: String, shownPatch: String): Finding = Finding(
        key = "android-eol", sev = Sev.HIGH,
        title = L.t("أندرويد $release لم تعد Google تصلح ثغراته", "أندرويد $release جوجل بطّلت تصلّح ثغراته", "Google no longer fixes Android $release"),
        why = L.t("تبدأ نشرة الإصلاحات الشهرية من أندرويد $OLDEST_NAME. أي ثغرة جديدة ستبقى مفتوحة على هذا الهاتف ما لم تصدر شركته تحديثًا.", "نشرة الإصلاحات الشهرية بتبدأ من أندرويد $OLDEST_NAME. أي ثغرة جديدة هتفضل مفتوحة على الموبايل ده لو شركته منزّلتش تحديث.",
            "The monthly fixes start at Android $OLDEST_NAME. Any new flaw stays open on this phone unless its maker ships an update."),
        todo = L.t("جرّب أولًا الإعدادات › تحديث النظام. إن لم يوجد: لا تستخدم عليه البنك أو المحافظ إن كان عندك هاتف أحدث، ثبّت التطبيقات من Google Play فقط، حدّث Chrome وواتساب دائمًا، وأوقف البلوتوث وNFC حين لا تحتاجهما. وعند شراء هاتف، اسأل عن عدد سنوات التحديثات الأمنية.",
            "جرّب الأول الإعدادات › تحديث النظام. لو مفيش: متستخدمش عليه البنك أو المحافظ لو عندك موبايل أحدث، سطّب التطبيقات من Google Play بس، حدّث Chrome وواتساب دايمًا، واقفل البلوتوث وNFC لما متكونش محتاجهم. ولما تشتري موبايل، اسأل هياخد تحديثات أمنية كام سنة.",
            "Try Settings › System update first. If there is none: do not use banking or wallets on it if you have a newer phone, install apps only from Google Play, keep Chrome and WhatsApp up to date, and turn off Bluetooth and NFC when you do not need them. When you buy a phone, ask how many years of security updates it gets."),
        evidence = listOf("Android $release", "Security patch: $shownPatch"), fixes = listOf(Fix.UPDATE),
    )
}
