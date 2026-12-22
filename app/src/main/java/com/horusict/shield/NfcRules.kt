/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

/**
 * Card relay over NFC (NGate, SuperCard X, WindRelay and others): an app from outside a store reads the bank card held
 * to the phone and passes it live to a thief at a cash machine, or makes the phone pay with the thief's card. It needs
 * only NFC and the internet, no permission the person is asked about, so the permission rules miss it.
 * Sources: CERT Polska 2025-11 (NGate registers a payment service), ESET 2026-04, Kaspersky 2026-01, Group-IB 2026-08.
 */
object NfcRules {
    const val NFC = "android.permission.NFC"
    private const val INTERNET = "android.permission.INTERNET"

    /** RELAY: it can act as a bank card at a terminal. DEFAULT: and the phone pays with it. READER: it can read a card. */
    enum class Risk { READER, RELAY, DEFAULT }

    /** Only apps from outside a store: wallets and card readers in the stores use the same features honestly. */
    fun judge(a: AppInfo, outside: Boolean, defaultPay: String?): Risk? = when {
        a.system || !outside || INTERNET !in a.requested -> null
        a.nfcPay && a.pkg == defaultPay -> Risk.DEFAULT
        a.nfcPay -> Risk.RELAY
        NFC in a.requested -> Risk.READER
        else -> null
    }

    fun finding(a: AppInfo, r: Risk, name: String, installer: String): Finding {
        val pay = r != Risk.READER
        return Finding(
            key = (if (pay) "nfc-relay:" else "nfc-reader:") + a.pkg,
            sev = when (r) { Risk.DEFAULT -> Sev.CRIT; Risk.RELAY -> Sev.HIGH; Risk.READER -> Sev.MED }, ioc = pay, pkg = a.pkg,
            title = when (r) {
                Risk.DEFAULT -> L.t("هاتفك يدفع بتطبيق من خارج المتجر: ${a.label}", "موبايلك بيدفع بتطبيق من برّه المتجر: ${a.label}", "Your phone pays with an app from outside a store: ${a.label}")
                Risk.RELAY -> L.t("تطبيق من خارج المتجر يستطيع أن يعمل كبطاقة بنك: ${a.label}", "تطبيق من برّه المتجر يقدر يشتغل ككارت بنك: ${a.label}", "An app from outside a store can act as a bank card: ${a.label}")
                Risk.READER -> L.t("تطبيق من خارج المتجر يستطيع قراءة بطاقة البنك بالـ NFC: ${a.label}", "تطبيق من برّه المتجر يقدر يقرا كارت البنك بالـ NFC: ${a.label}", "An app from outside a store can read a bank card over NFC: ${a.label}")
            },
            why = if (pay) L.t("سجّل نفسه كوسيلة دفع لا تلامسية ويتصل بالإنترنت. هكذا تعمل برامج نقل البطاقة: تجعل هاتفك أو هاتف اللص يدفع ببطاقة ليست معه.", "سجّل نفسه كوسيلة دفع باللمس وبيتصل بالنت. برامج نقل الكارت بتشتغل كده: بتخلي موبايلك أو موبايل الحرامي يدفع بكارت مش معاه.",
                "It registered as a contactless payment method and uses the internet. That is how card-relay malware works: it makes a phone pay with a card that is not there.")
            else L.t("معه NFC والإنترنت. تطلب برامج نقل البطاقة منك أن تلمس بطاقتك بظهر الهاتف «للتحقق» وتكتب الرقم السري، ثم تنقلها إلى لص عند ماكينة سحب. وقد يكون تطبيقًا عاديًا يقرأ البطاقات الذكية.", "معاه NFC ونت. برامج نقل الكارت بتقولك المس الكارت بضهر الموبايل «للتأكيد» واكتب الرقم السري، وبتنقله لحرامي واقف عند ماكينة ATM. وممكن يكون تطبيق عادي بيقرا الكروت الذكية.",
                "It has NFC and the internet. Card-relay malware asks you to hold your card to the phone \"to verify it\" and type the PIN, then passes it to a thief at a cash machine. It may also be an ordinary smart-card reader."),
            todo = if (pay) L.t("إن لم تكن تعرف هذا التطبيق جيدًا فاحذفه. لا تلمس بطاقتك بالهاتف ولا تكتب رقمها السري بطلب من أحد. وإن فعلت، فأوقف البطاقة من البنك الآن.", "لو مش عارف التطبيق ده كويس امسحه. متلمسش كارتك بالموبايل ولا تكتب الرقم السري علشان حد طلب. ولو عملت كده، وقّف الكارت من البنك دلوقتي.",
                "If you do not know this app well, uninstall it. Never hold your card to the phone or type its PIN because someone asked. If you did, have the bank stop the card now.")
            else L.t("إن لم تكن تعرف سبب حاجته إلى NFC فاحذفه. لا يطلب أي بنك أن تلمس بطاقتك بالهاتف وتكتب رقمها السري.", "لو مش عارف محتاج NFC ليه امسحه. مفيش بنك بيطلب منك تلمس الكارت بالموبايل وتكتب الرقم السري.",
                "If you do not know why it needs NFC, uninstall it. No bank asks you to hold your card to the phone and type its PIN."),
            evidence = listOf("${L.t("التطبيق", "التطبيق", "App")}: $name", "${L.t("المصدر", "المصدر", "Installer")}: $installer"),
            fixes = listOf(Fix.UNINSTALL, Fix.APP_SETTINGS),
        )
    }
}
