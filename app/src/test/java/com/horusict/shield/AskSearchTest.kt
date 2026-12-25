/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

import com.horusict.shield.ui.AskKB
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import java.io.File

/** Ask Horus finds the right topic for how people really ask, and says it has no answer when the question is not its own. */
class AskSearchTest {
    private val json = File("src/main/assets/askhorus.json").readText()

    @Before fun load() = AskKB.read(json)

    /** null = must find nothing; "a|b" = either topic is a right answer */
    private val cases = listOf(
        "ازاي احمي الواتساب" to "whatsapp-2fa",
        "الواتساب بتاعي اتسرق" to "whatsapp-stolen",
        "واتس اتهكر اعمل ايه" to "whatsapp-stolen",
        "حد طلب مني كود" to "otp",
        "جالي كود على الموبايل وواحد بيطلبه" to "otp",
        "ازاي افحص لينك" to "link-check",
        "جالي رسالة من البنك فيها لينك" to "sus-link",
        "اعرف منين ان جوزي بيراقبني" to "someone-phone",
        "حد بيتجسس عليا" to "someone-phone",
        "ازاي امسح تطبيق" to "remove-app",
        "تطبيق مش راضي يتمسح" to "device-admin",
        "موبايلي اتسرق" to "lost-phone",
        "موبايلي ضاع" to "lost-phone",
        "ازاي احدث البرنامج" to "update",
        "البرنامج بيعمل ايه" to "what",
        "هل البرنامج بيبعت بياناتي" to "privacy-app",
        "اغير اللغة ازاي" to "language",
        "الواي فاي في الكافيه امان" to "wifi",
        "ازاي احمي موبايل ابني" to "kids",
        "كتبت بيانات الكارت في موقع" to "gave-details",
        "اتنصب عليا" to "gave-details",
        "فلوسي اتسحبت من البنك" to "gave-details",
        "الفيسبوك اتهكر" to "social-hacked",
        "ايه هو accessibility" to "accessibility",
        "شغل من البيت بفلوس كتير" to "scams",
        "كسبت جايزة" to "sus-link|scams",
        "محتاج روت" to "root",
        "عايز اكلم الدعم" to "contact",
        "انستاباي مزيف" to "fake-bank-app",
        "ازاي اقرا التقرير" to "read-report",
        "how do I remove an app" to "remove-app",
        "my whatsapp was hacked" to "whatsapp-stolen",
        "is public wifi safe" to "wifi",
        "كيف أفحص رابطًا؟" to "link-check",
        "شكل الباسورد القوي ايه" to "passwords",
        "فيه نسخة للايفون" to "iphone",
        "ازاي اعمل بيتزا" to null,
        "موبايلي بيسخن ليه" to null,
        "مين كسب الماتش" to null,
        "سعر الدولار كام" to null,
        "الجو عامل ايه بكرة" to null,
        "ازاي اطبخ رز" to null,
        "عايز اشتري عربية" to null,
        "البطارية بتخلص بسرعة" to null,
        "how to cook rice" to null,
        "what is the weather today" to null,
        "احسن موبايل اشتريه" to null,
        "asdf" to null,
        "واحد كلمني وقالي انه من البنك" to "sus-link|scams|otp",
        "ازاي احفظ القران" to null,
        "عندي صداع" to null,
        "ايه احسن اكلة" to null,
        "who won the match" to null,
        "best pizza in cairo" to null,
        "البرنامج مجاني" to "what|install",
    )

    @Test fun rightTopicOrNone() {
        val wrong = cases.filter { (q, want) ->
            val got = AskKB.search(q).firstOrNull()?.id
            if (want == null) got != null else got == null || got !in want.split("|")
        }.map { (q, want) -> "$q -> ${AskKB.search(q).firstOrNull()?.id}, want $want" }
        assertEquals(emptyList<String>(), wrong)
    }

    /** The guide never promises protection: "no signs found" is the most it may say. */
    @Test fun noPromises() {
        for (w in listOf("محمي:", "Protected:", "You are protected", "إنت محمي", "أنت محمي")) assertFalse(w, json.contains(w))
    }
}
