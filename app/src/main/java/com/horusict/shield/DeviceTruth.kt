/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

import java.time.LocalDate

/**
 * Turns the security chip's record (Attest.kt) and Google's bulletins (OSV, via the signed pack) into findings.
 * Pure functions, no Android calls, so unit tests cover every branch.
 */
object DeviceTruth {

    /** The patch level to judge the phone by: what Settings claims, unless the chip says it is older. */
    fun effectivePatch(claimed: LocalDate?, a: Attest.Result?): LocalDate? {
        val chip = a?.takeIf { it.status == Attest.Status.HARDWARE }?.osPatch ?: return claimed
        val chipDate = try { LocalDate.of(chip / 100, chip % 100, 1) } catch (e: Exception) { return claimed }
        return if (claimed == null || chipDate.isBefore(claimed.withDayOfMonth(1))) chipDate else claimed
    }

    class Truth(val findings: List<Finding>, val verified: List<String>)

    fun attestation(a: Attest.Result?, claimedPatch: String, revoked: Set<String>): Truth {
        val f = ArrayList<Finding>(); val ok = ArrayList<String>()
        if (a == null) return Truth(f, ok)
        val ev = buildList {
            add(L.t("فحص شريحة الأمان: ${a.status}", "فحص شريحة الأمان: ${a.status}", "Security chip check: ${a.status}"))
            if (a.status == Attest.Status.HARDWARE) {
                add("Verified boot: ${a.boot}, bootloader ${if (a.locked == true) "locked" else if (a.locked == false) "unlocked" else "unknown"}")
                a.osPatch?.let { add("Chip patch level: ${it / 100}-${"%02d".format(it % 100)}") }
                a.vendorPatch?.let { add("Vendor patch level: $it") }
                add(if (a.strongBox) "StrongBox" else "TEE")
            }
        }
        if (a.status == Attest.Status.REVOKED || (a.status == Attest.Status.HARDWARE && a.serials.any { it in revoked })) {
            f += Finding(
                key = "attest-revoked", sev = Sev.HIGH,
                title = L.t("شهادة شريحة الأمان في هاتفك ملغاة من Google", "شهادة شريحة الأمان في موبايلك ملغية من Google", "Google has revoked your phone's security-chip certificate"),
                why = L.t("تلغي Google هذه الشهادة عندما يتسرب مفتاح المصنع. والمفاتيح المسرّبة تُستخدم لإخفاء الـ Root أو تزوير هوية الهاتف، أو قد يكون الهاتف مقلَّدًا.",
                    "Google بتلغي الشهادة دي لما مفتاح المصنع يتسرّب. المفاتيح المتسربة بتتستخدم علشان تخبّي الـ Root أو تزوّر هوية الموبايل، أو ممكن يكون الموبايل مضروب.",
                    "Google revokes this certificate when a factory key leaks. Leaked keys are used to hide root or fake a phone's identity, or the phone may be a counterfeit."),
                todo = L.t("إن اشتريت الهاتف مستعملًا أو من مصدر غير رسمي، فاعرضه على مركز صيانة معتمد من الشركة المصنعة. ولا تعتمد عليه في تطبيقات البنوك حتى تتأكد.",
                    "لو اشتريت الموبايل مستعمل أو من مكان مش رسمي، اعرضه على مركز صيانة معتمد من الشركة. ومتعتمدش عليه في تطبيقات البنوك لحد ما تتأكد.",
                    "If you bought the phone used or unofficially, have the maker's authorised service centre check it. Do not rely on it for banking apps until you are sure."),
                evidence = ev,
            )
            return Truth(f, ok)
        }
        if (a.status != Attest.Status.HARDWARE) return Truth(f, ok) // could not confirm: we say nothing rather than guess
        when {
            a.boot == Attest.Boot.FAILED -> f += Finding(
                key = "boot-failed", sev = Sev.CRIT,
                title = L.t("شريحة الأمان تقول إن النظام فشل في التحقق", "شريحة الأمان بتقول إن السيستم فشل في التحقق", "The security chip says the system failed verification"),
                why = L.t("أي أن النظام المثبت تغيّر بعد أن وقّعته الشركة المصنعة. هذه علامة تلاعب بالنظام نفسه.", "يعني السيستم اللي على الموبايل اتغيّر بعد ما الشركة وقّعته. دي علامة تلاعب في السيستم نفسه.",
                    "The installed system changed after the maker signed it. This is a sign the system itself was tampered with."),
                todo = L.t("انسخ صورك وملفاتك المهمة، ثم ثبّت النظام الرسمي من مركز صيانة معتمد.", "خد نسخة من صورك وملفاتك المهمة، وبعدين نزّل السوفت وير الرسمي في مركز صيانة معتمد.", "Back up your photos and files, then have the official firmware installed at an authorised service centre."),
                evidence = ev,
            )
            a.locked == false || a.boot == Attest.Boot.UNVERIFIED -> f += Finding(
                key = "bootloader-unlocked", sev = Sev.HIGH,
                title = L.t("الـ Bootloader مفتوح (أكدته شريحة الأمان)", "الـ Bootloader مفتوح (شريحة الأمان أكدت ده)", "The bootloader is unlocked (confirmed by the security chip)"),
                why = L.t("مع الـ Bootloader المفتوح يستطيع أي شخص يمسك الهاتف أن يغيّر النظام نفسه ويزرع ما يريد، حتى دون معرفة رمز القفل في بعض الحالات.",
                    "والـ Bootloader مفتوح، أي حد يمسك الموبايل يقدر يغيّر السيستم نفسه ويزرع اللي عايزه، وأحيانًا من غير ما يعرف رمز القفل.",
                    "With an unlocked bootloader, anyone holding the phone can change the system itself and plant what they want, sometimes without knowing the lock code."),
                todo = L.t("إن لم تكن أنت من فتحه، فهذا مؤشر قوي على العبث بالهاتف: انسخ بياناتك وأعد تثبيت النظام الرسمي واقفل الـ Bootloader في مركز صيانة معتمد.",
                    "لو مش إنت اللي فتحته، دي علامة قوية إن حد لعب في الموبايل: خد نسخة من بياناتك ونزّل السوفت وير الرسمي واقفل الـ Bootloader في مركز صيانة معتمد.",
                    "If you did not unlock it, this strongly suggests someone tampered with the phone: back up your data, reinstall the official firmware and relock the bootloader at an authorised service centre."),
                evidence = ev,
            )
            a.boot == Attest.Boot.SELF_SIGNED && a.locked == true -> ok += L.t("نظام مخصص موقَّع والـ Bootloader مقفول (مثل GrapheneOS)، وأكدته شريحة الأمان", "سيستم مخصص موقّع والـ Bootloader مقفول (زي GrapheneOS)، وشريحة الأمان أكدت ده",
                "A custom signed system with a locked bootloader (like GrapheneOS), confirmed by the security chip")
            a.boot == Attest.Boot.VERIFIED && a.locked == true -> ok += L.t("شريحة الأمان أكدت أن النظام أصلي والـ Bootloader مقفول", "شريحة الأمان أكدت إن السيستم أصلي والـ Bootloader مقفول",
                "The security chip confirms the system is genuine and the bootloader is locked")
        }
        val claimed = Attest.claimedPatch(claimedPatch)
        val chip = a.osPatch
        if (claimed != null && chip != null && Attest.monthsBetween(claimed, chip) >= 2) f += Finding(
            key = "patch-mismatch", sev = Sev.HIGH,
            title = L.t("تاريخ التحديث الأمني الظاهر في الإعدادات غير حقيقي", "تاريخ التحديث الأمني اللي في الإعدادات مش حقيقي", "The security update date in Settings is not real"),
            why = L.t("الإعدادات تقول ${claimedPatch.take(7)}، لكن شريحة الأمان تقول ${chip / 100}-${"%02d".format(chip % 100)}. يحدث هذا في الأنظمة المعدّلة التي تُظهر تاريخًا أحدث من الحقيقي، فتبقى الثغرات القديمة مفتوحة وأنت تظن أنها أُصلحت.",
                "الإعدادات بتقول ${claimedPatch.take(7)}، بس شريحة الأمان بتقول ${chip / 100}-${"%02d".format(chip % 100)}. ده بيحصل في السيستمات المعدّلة اللي بتعرض تاريخ أحدث من الحقيقي، فالثغرات القديمة بتفضل مفتوحة وإنت فاكر إنها اتصلحت.",
                "Settings says ${claimedPatch.take(7)}, but the security chip says ${chip / 100}-${"%02d".format(chip % 100)}. Modified systems do this to look up to date, leaving old flaws open while you think they are fixed."),
            todo = L.t("اعتمد التاريخ الذي تقوله الشريحة. ثبّت النظام الرسمي للهاتف من الشركة أو من مركز صيانة معتمد.", "اعتمد على التاريخ اللي الشريحة بتقوله. نزّل السوفت وير الرسمي من الشركة أو من مركز صيانة معتمد.",
                "Go by the chip's date. Install the phone's official firmware from the maker or an authorised service centre."),
            evidence = ev, fixes = listOf(Fix.UPDATE),
        )
        return Truth(f, ok)
    }

    class Missing(val kev: Kev, val exact: Boolean)

    /**
     * Exploited Android flaws this phone has not been fixed for. With Google's patch level for the flaw (exact = true),
     * it is missing when that patch level is after the phone's. Without one (some vendor bulletins), the old rule:
     * CISA added it more than a month after the phone's patch level.
     */
    fun missingKev(kev: List<Kev>, patch: LocalDate, soc: String, maker: String, model: String): List<Missing> {
        val m = maker.lowercase()
        val pixel = m.contains("google") && model.lowercase().contains("pixel")
        return kev.filter { k ->
            k.vendor == "Android" || k.vendor == "Google" ||
                (k.vendor == "Qualcomm" && Regex("qcom|qualcomm|sm\\d|msm|kona|lahaina|taro|kalama|pineapple").containsMatchIn(soc)) ||
                (k.vendor == "Samsung" && m.contains("samsung")) ||
                (k.vendor == "Arm" && Regex("mt\\d|mediatek|exynos|tensor|gs\\d|zuma|unisoc").containsMatchIn(soc))
        }.mapNotNull { k ->
            val spl = k.spl?.takeIf { !k.splPixel || pixel }
            when {
                spl != null -> if (spl.isAfter(patch)) Missing(k, true) else null
                k.splPixel -> null // fixed in a Pixel bulletin; other makers ship it in their own, we cannot tell
                else -> k.dateAdded?.takeIf { it.isAfter(patch.plusDays(31)) }?.let { Missing(k, false) }
            }
        }
    }

    /** How many fixes from Google's bulletins came after this phone's patch level. */
    fun missingFixes(counts: Map<LocalDate, Int>, patch: LocalDate): Int = counts.filterKeys { it.isAfter(patch) }.values.sum()
}
