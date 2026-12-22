/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

/**
 * "I was scammed": what to do in the first hour, in the order that saves the most. A person in shock does not need a
 * list of everything; they say what happened and get only the steps that apply. Pure. Promises nothing: it never says
 * the money will come back, and it gives no phone number that was not checked (the bank's is on the person's own card).
 */
object Rescue {
    /** What happened; more than one can be true. */
    enum class What { SENT_MONEY, GAVE_CODE, CARD, REMOTE, INSTALLED, WHATSAPP, THREAT }
    enum class Step { DISCONNECT, BANK, CARD, WALLET, REMOVE_APP, WHATSAPP, PASSWORDS, EVIDENCE, REPORT, NO_PAY, NO_RECOVERY }

    fun steps(w: Set<What>): List<Step> {
        if (w.isEmpty()) return emptyList()
        val money = w.any { it == What.SENT_MONEY || it == What.GAVE_CODE || it == What.CARD || it == What.REMOTE || it == What.INSTALLED }
        val inside = What.REMOTE in w || What.INSTALLED in w
        return buildList {
            if (What.THREAT in w) add(Step.NO_PAY)
            if (inside) add(Step.DISCONNECT) // someone inside the phone sees every step after this one
            if (money) add(Step.BANK)
            if (What.CARD in w) add(Step.CARD)
            if (What.SENT_MONEY in w || What.GAVE_CODE in w) add(Step.WALLET)
            if (What.WHATSAPP in w) add(Step.WHATSAPP)
            if (inside) add(Step.REMOVE_APP)
            if (inside || What.GAVE_CODE in w) add(Step.PASSWORDS)
            add(Step.EVIDENCE)
            add(Step.REPORT)
            if (money) add(Step.NO_RECOVERY)
        }
    }

    fun name(w: What): String = when (w) {
        What.SENT_MONEY -> L.t("حوّلت مالًا", "حوّلت فلوس", "I sent money")
        What.GAVE_CODE -> L.t("أعطيت كودًا أو كلمة مرور", "اديت كود أو باسورد", "I gave a code or password")
        What.CARD -> L.t("أعطيت بيانات البطاقة", "اديت بيانات الكارت", "I gave my card details")
        What.REMOTE -> L.t("تحكّم أحد في هاتفي", "حد اتحكم في موبايلي", "Someone controlled my phone")
        What.INSTALLED -> L.t("ثبّت تطبيقًا أرسلوه", "سطّبت تطبيق بعتوه", "I installed an app they sent")
        What.WHATSAPP -> L.t("سُرق واتساب", "واتساب اتسرق", "My WhatsApp was stolen")
        What.THREAT -> L.t("يهددونني", "بيهددوني", "They are threatening me")
    }

    fun title(s: Step): String = when (s) {
        Step.DISCONNECT -> L.t("اقطع الإنترنت الآن", "اقطع النت دلوقتي", "Cut the internet now")
        Step.BANK -> L.t("اتصل بالبنك فورًا", "كلّم البنك فورًا", "Call your bank right away")
        Step.CARD -> L.t("أوقف البطاقة", "وقّف الكارت", "Stop the card")
        Step.WALLET -> L.t("غيّر الرقم السري للمحفظة وإنستاباي", "غيّر الرقم السري للمحفظة وإنستاباي", "Change your wallet and InstaPay PINs")
        Step.REMOVE_APP -> L.t("افحص الهاتف واحذف التطبيق", "افحص الموبايل وامسح التطبيق", "Scan the phone and remove the app")
        Step.WHATSAPP -> L.t("استرجع واتساب", "رجّع واتساب", "Take WhatsApp back")
        Step.PASSWORDS -> L.t("غيّر كلمات المرور من جهاز آخر", "غيّر الباسوردات من جهاز تاني", "Change your passwords from another device")
        Step.EVIDENCE -> L.t("احفظ الدليل قبل أن يختفي", "احفظ الدليل قبل ما يختفي", "Save the evidence before it disappears")
        Step.REPORT -> L.t("بلّغ على 108", "بلّغ على 108", "Report to 108")
        Step.NO_PAY -> L.t("لا تدفع لمن يهددك", "متدفعش للي بيهددك", "Do not pay whoever threatens you")
        Step.NO_RECOVERY -> L.t("احذر من «نرجّع لك أموالك»", "خد بالك من «هنرجّعلك فلوسك»", "Beware of \"we will recover your money\"")
    }

    fun text(s: Step): String = when (s) {
        Step.DISCONNECT -> L.t("أنهِ المكالمة، وشغّل وضع الطيران. بهذا يفقد من يتحكم في هاتفك الاتصال به. استخدم هاتفًا آخر للخطوة التالية.", "اقفل المكالمة، وشغّل وضع الطيران. كده اللي بيتحكم في موبايلك هيفقد الاتصال بيه. استخدم موبايل تاني للخطوة الجاية.",
            "End the call and turn on airplane mode. Whoever controls your phone loses the connection. Use another phone for the next step.")
        Step.BANK -> L.t("الرقم على ظهر بطاقتك أو داخل التطبيق الرسمي، لا من جوجل ولا من رسالة. قل: «حدث احتيال، أوقفوا التحويلات والحساب»، واطلب رقم الشكوى. كل دقيقة تفرق، لكن استرجاع المال غير مضمون.",
            "الرقم على ضهر الكارت أو جوه التطبيق الرسمي، مش من جوجل ولا من رسالة. قول: «اتنصب عليا، وقّفوا التحويلات والحساب»، واطلب رقم الشكوى. كل دقيقة بتفرق، بس رجوع الفلوس مش مضمون.",
            "The number is on the back of your card or in the official app, not from a web search or a message. Say: \"I was scammed, stop the transfers and the account\", and ask for a complaint number. Every minute counts, but getting the money back is not guaranteed.")
        Step.CARD -> L.t("اطلب من البنك إيقافها وإصدار بطاقة جديدة، أو أوقفها بنفسك من تطبيق البنك.", "اطلب من البنك يوقفه ويطلّعلك كارت جديد، أو وقّفه بنفسك من تطبيق البنك.", "Ask the bank to block it and issue a new one, or freeze it yourself in the bank's app.")
        Step.WALLET -> L.t("من التطبيق الرسمي نفسه. وإن كانت محفظة على خطك، فاتصل بخدمة عملاء شركتك من رقمها الرسمي وأبلغهم بالتحويل.", "من التطبيق الرسمي نفسه. ولو محفظة على خطك، كلّم خدمة عملاء شركتك من رقمها الرسمي وبلّغهم بالتحويل.",
            "In the official app itself. If it is a wallet on your line, call your operator's official customer service and report the transfer.")
        Step.REMOVE_APP -> L.t("يجد الفحص ما ثُبّت وما حصل عليه من صلاحيات. احفظ ملخص الفحص قبل الحذف، فهو دليل.", "الفحص هيلاقي اللي اتسطّب والصلاحيات اللي خدها. احفظ ملخص الفحص قبل المسح، ده دليل.",
            "The scan finds what was installed and what access it got. Save the scan summary before removing anything: it is evidence.")
        Step.WHATSAPP -> L.t("ثبّت واتساب وسجّل برقمك مرة أخرى: يخرج السارق فورًا. ثم فعّل التحقق بخطوتين، وأبلغ معارفك ألا يحوّلوا مالًا باسمك.", "سطّب واتساب وسجّل برقمك تاني: الحرامي بيخرج على طول. وبعدين شغّل التحقق بخطوتين، وقول لمعارفك محدش يحوّل فلوس باسمك.",
            "Install WhatsApp and register your number again: that logs the thief out. Then turn on two-step verification, and tell your contacts not to send money in your name.")
        Step.PASSWORDS -> L.t("البريد أولًا، ثم البنك، ثم فيسبوك. لا تغيّرها من هاتف ما زال عليه التطبيق.", "الإيميل الأول، وبعدين البنك، وبعدين فيسبوك. متغيّرهاش من موبايل لسه عليه التطبيق.", "Email first, then the bank, then Facebook. Do not do it from a phone that still has the app.")
        Step.EVIDENCE -> L.t("صوّر الشاشة: المحادثة والرقم وإيصال التحويل. لا تحذف المحادثة ولا تحظر الرقم قبل ذلك. واكتب ما حدث في البيان بالأسفل.", "صوّر الشاشة: الشات والرقم وإيصال التحويل. متمسحش الشات ولا تعمل بلوك قبل كده. واكتب اللي حصل في البيان اللي تحت.",
            "Take screenshots: the chat, the number, the transfer receipt. Do not delete the chat or block the number before that. Write down what happened in the note below.")
        Step.REPORT -> L.t("خط الإبلاغ عن جرائم الإنترنت. ويمكنك تقديم بلاغ بنفسك في أقرب وحدة لمباحث الإنترنت، ومعك البيان والصور.", "خط الإبلاغ عن جرائم الإنترنت. وتقدر تروح تعمل محضر في أقرب وحدة لمباحث الإنترنت، ومعاك البيان والصور.",
            "The line for reporting internet crime. You can also file a report in person at the nearest internet-crime unit, with the note and screenshots.")
        Step.NO_PAY -> L.t("الدفع لا يوقف التهديد، بل يزيده. لا ترسل شيئًا آخر، واحتفظ بالرسائل، وأخبر شخصًا تثق به. لست وحدك ولست المخطئ.", "الدفع مش بيوقف التهديد، ده بيزوّده. متبعتش أي حاجة تانية، واحتفظ بالرسايل، وقول لحد بتثق فيه. إنت مش لوحدك ومش غلطان.",
            "Paying does not stop threats, it brings more. Send nothing else, keep the messages, and tell someone you trust. You are not alone and it is not your fault.")
        Step.NO_RECOVERY -> L.t("من يعدك باسترجاع المال مقابل رسوم محتال آخر، حتى لو قال إنه من البنك أو الشرطة.", "أي حد يوعدك يرجّع الفلوس مقابل رسوم ده نصاب تاني، حتى لو قال إنه من البنك أو المباحث.", "Anyone who promises to get your money back for a fee is another scammer, even if they say they are from the bank or the police.")
    }

    /** A plain statement for the bank and the police report, built from what the person typed. Kept nowhere. */
    fun note(w: Set<What>, whenAt: String, amount: String, to: String, how: String): String {
        fun line(k: String, v: String) = if (v.isBlank()) null else "$k: ${v.trim()}"
        return listOfNotNull(
            L.t("بيان بواقعة احتيال إلكتروني", "بيان بواقعة احتيال إلكتروني", "Statement about an online scam"),
            line(L.t("وقت الواقعة", "وقت الواقعة", "When"), whenAt),
            line(L.t("ما حدث", "اللي حصل", "What happened"), w.sortedBy { it.ordinal }.joinToString(L.t("، ", "، ", ", ")) { name(it) }),
            line(L.t("المبلغ", "المبلغ", "Amount"), amount),
            line(L.t("رقم أو حساب المحتال", "رقم أو حساب النصاب", "The scammer's number or account"), to),
            line(L.t("التفاصيل", "التفاصيل", "Details"), how),
        ).joinToString("\n")
    }
}
