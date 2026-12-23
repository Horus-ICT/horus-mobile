/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

/**
 * The one-line answer at the top of the report, decided only by evidence, in four steps:
 *  compromised  evidence of an attack on this phone: known spyware or malware, a connection to a known control
 *               server, preloaded malware, or a system that failed its own boot verification
 *  suspicious   strong signs that need the owner's answer (a hidden app uploading, the system changed or hidden,
 *               the chip's certificate revoked, a faked update date, an unlocked bootloader)
 *  exposed      no sign of an attack, but the phone is open to flaws that are used in real attacks
 *  clean        none of the above ("no signs found", never "protected")
 * [basis] says which findings decided it, so the report can say why in plain words.
 */
object Verdict {
    /** Tampering signs that are not proof of an attack but always need an answer. */
    internal val TAMPER = setOf("bootloader-unlocked", "patch-mismatch", "attest-revoked")
    internal val EXPOSURE = setOf("android-kev", "android-eol")

    private fun isCompromise(f: Finding) = (f.sev == Sev.CRIT && f.ioc) || f.key == "boot-failed"
    private fun isSuspicious(f: Finding) = f.ioc || f.key in TAMPER
    private fun isExposure(f: Finding) = f.key in EXPOSURE || f.key.startsWith("app-flaw-used:") || (f.key == "android-patch" && f.sev == Sev.HIGH)

    fun of(findings: List<Finding>): String = when {
        findings.any(::isCompromise) -> "compromised"
        findings.any(::isSuspicious) -> "suspicious"
        findings.any(::isExposure) -> "exposed"
        else -> "clean"
    }

    /** The findings behind the verdict, most serious first, at most three. Empty for "clean". */
    fun basis(findings: List<Finding>): List<Finding> {
        val pick: (Finding) -> Boolean = when (of(findings)) {
            "compromised" -> ::isCompromise
            "suspicious" -> ::isSuspicious
            "exposed" -> ::isExposure
            else -> return emptyList()
        }
        return findings.filter(pick).sortedBy { it.sev.rank }.take(3)
    }
}
