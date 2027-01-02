/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

/**
 * Reads the text of a message the user shared to Horus Shield (SMS, WhatsApp, Messenger) and looks for
 * the signs of the common scams in Egypt: someone asking for the code you received, money asked for a prize,
 * a job, a parcel, a "case" or a sick relative, remote-control apps, "I sent you money by mistake", and numbers
 * other users reported. Everything runs on the phone; the text is never sent anywhere.
 *
 * It looks for what the sender ASKS you to do, not for words alone, so a real bank SMS that gives you a code
 * and says "do not share it" is not flagged.
 */
object MsgCheck {
    data class Result(val verdict: String, val signals: List<Signal>, val kinds: Set<String>, val link: String?)

    // ---------------------------------------------------------------- text
    private val tashkeel = Regex("[\\u064B-\\u0652\\u0670\\u0640]")
    private val arDigits = "٠١٢٣٤٥٦٧٨٩"
    internal fun norm(s: String): String {
        val b = StringBuilder(s.length)
        for (c in tashkeel.replace(s.lowercase(), "")) b.append(when (c) {
            'أ', 'إ', 'آ', 'ٱ' -> 'ا'; 'ى' -> 'ي'; 'ة' -> 'ه'; 'ؤ' -> 'و'; 'ئ' -> 'ي'
            in arDigits -> '0' + arDigits.indexOf(c)
            '’', '\'' -> '\''
            else -> c
        })
        return b.toString()
    }
    private fun sentences(t: String) = t.split(Regex("[.!?؟\\n؛]+")).map { it.trim() }.filter { it.isNotEmpty() }
    private fun tokens(s: String) = s.split(Regex("[\\s,،:()\"«»\\-]+")).filter { it.isNotEmpty() }
    /** the word without a leading و / ف (and) */
    private fun bare(w: String) = if (w.length > 3 && (w[0] == 'و' || w[0] == 'ف')) w.substring(1) else w
    /** word lists are written naturally and normalised once, the same way as the message */
    private val normCache = HashMap<String, String>()
    private fun n(w: String) = synchronized(normCache) { normCache.getOrPut(w) { norm(w) } }
    private fun any(t: String, words: List<String>) = words.any { t.contains(n(it)) }

    // ---------------------------------------------------------------- word lists (normalised by n() when used)
    /** asking you to hand something over */
    private val askVerbs = listOf("ابعت", "تبعت", "ارسل", "ترسل", "اعط", "تعط", "ادين", "اديني", "ديني", "تديني", "قولي", "قوللي", "قولنا",
        "اخبرن", "تخبرن", "اقرا", "تقرا", "محتاج", "نحتاج", "احتاج", "تحتاج", "عايزين", "عاوزين", "مطلوب", "تزودن", "زودن",
        "give", "send", "share", "tell", "forward", "read", "provide", "need", "require", "reply", "confirm")
    /** typing it into a page ("write the PIN", "enter your card number"): whole words only, so "دخلت" (I entered) is not one */
    private val typeVerbs = setOf("اكتب", "اكتبي", "اكتبه", "تكتب", "تكتبي", "ادخل", "ادخلي", "تدخل", "سجل", "enter", "type", "verify")
    /** a code that is a shop's discount, not a secret ("use promo code EID25") */
    private val promo = listOf("خصم", "الخصم", "كوبون", "بروموكود", "برومو", "discount", "promo", "coupon", "voucher")
    /** things nobody should ask you for */
    private val secrets = listOf("كود", "رمز", "otp", "الرقم السري", "رقم سري", "باسورد", "باسوورد", "كلمه المرور", "كلمه السر",
        "رقم البطاقه", "رقم بطاقت", "رقم الكارت", "رقم الفيزا", "سته عشر رقم", "16 رقم", "اسم المستخدم", "apple id",
        "cvv", "password", "passcode", "pin", "code", "verification code", "security code", "card number")
    private val negations = setOf("لا", "لن", "مش", "ماتبعتش", "متبعتش", "متديش", "ابدا", "don't", "dont", "never", "not")

    private val payVerbs = listOf("حول", "تحول", "حطهم", "حط", "تحط", "ادفع", "تدفع", "ابعت", "تبعت", "ارسل", "اشحن", "استثمر",
        "transfer", "pay", "deposit", "send", "invest")
    /** words that start like a payment verb but are not one ("around it", "around you", "sentence") */
    private val notPay = setOf("حوله", "حولك", "حولها", "حولهم", "حولنا", "sentence")
    private val needVerbs = listOf("محتاج", "نحتاج", "احتاج", "تحتاج", "need")
    private val money = listOf("جنيه", "ريال", "دولار", "درهم", "يورو", "دينار", "الف", "الاف", "تلاف", "مليون", "المبلغ", "مبلغ", "egp", "usd", "$", "pounds")
    private val currency = listOf("جنيه", "ريال", "دولار", "درهم", "يورو", "دينار", "الف", "الاف", "تلاف", "egp", "usd")
    private val channels = listOf("فودافون كاش", "اورانج كاش", "اتصالات كاش", "وي باي", "فوري", "انستاباي", "instapay", "محفظه", "الحساب ده", "هذا الحساب",
        "الرقم ده", "هذا الرقم", "حساب شخصي", "الحساب الشخصي", "كروت شحن", "حواله", "المبلغ", "vodafone cash", "wallet")
    /** the reason the money is asked for: the bait of each scam type */
    private val bait = mapOf(
        "prize" to listOf("مبروك", "تهانينا", "كسبت", "ربحت", "فزت", "فايز", "فائز", "جايزه", "جائزه", "السحب", "قرعه", "مسابقه", "you won", "winner", "prize", "congratulations"),
        "job" to listOf("وظيفه", "راتب", "فيزا عمل", "تاشيره", "عقد العمل", "التوظيف", "job", "salary", "visa"),
        "parcel" to listOf("شحنه", "طرد", "جمارك", "جمركيه", "parcel", "customs", "shipment"),
        "police" to listOf("قضيه", "كفاله", "غرامه", "امر قبض", "القبض", "مباحث", "النيابه", "الشرطه", "court", "arrest", "fine"),
        "emergency" to listOf("مستشفي", "عمليه", "حاله حرجه", "حرج", "تبرع", "خيريه", "اغاثه", "hospital", "surgery", "donation"),
        "rental" to listOf("عربون", "شقه", "deposit", "apartment"),
        "invest" to listOf("ارباح", "ربح", "عائد", "مضاعف", "تضاعف", "مليونير", "بيتكوين", "كريبتو", "عملات رقميه", "العملات الرقميه", "تداول", "استثمار", "profit", "crypto", "bitcoin", "returns"),
        // not "I'll pay you back" alone: a relative asking for a loan says that too
        "romance" to listOf("مساعده ماليه", "مجمد", "حسابي البنكي", "حسابي فيه مشكله", "account is frozen"),
        "fees" to listOf("رسوم", "fees", "fee"),
        // "Mum, my phone broke, this is my new number, send me 3000"
        "newnumber" to listOf("رقمي الجديد", "ده رقمي", "رقم جديد ليا", "تليفوني اتكسر", "تليفوني ضاع", "تليفوني اتسرق", "موبايلي اتكسر", "موبايلي ضاع", "موبايلي اتسرق", "هاتفي ضاع", "هاتفي تعطل", "new number", "lost my phone", "phone is broken", "broke my phone"),
    )
    private val won = listOf("ربحت", "كسبت", "فزت", "فايز", "فائز", "you won", "you have won", "winner")
    private val callWords = listOf("اتصل", "كلمنا", "كلم ", "تواصل", "واتساب", "call", "contact", "whatsapp")
    /** easy daily income: two of these three, with an amount and a word for earning */
    private val fromHome = listOf("من البيت", "من المنزل", "من بيتك", "من منزلك", "اونلاين", "اون لاين", "from home", "online")
    private val earning = listOf("دخل", "اجر", "راتب", "مرتب", "تكسب", "اكسب", "شغل", "للعمل", "عمل من", "وظيفه", "earn", "income", "salary", "work", "job")
    private val everyDay = listOf("دخل يومي", "يوميا", "في اليوم", "يومي", "باليوم", "daily", "per day", "a day")
    private val noExperience = listOf("من غير خبره", "بدون خبره", "لا يشترط خبره", "مش محتاج خبره", "no experience")
    /** "money was taken, if it was not you go here" */
    private val notYou = listOf("لو مش انت", "لو مش حضرتك", "اذا لم تكن انت", "ان لم تكن انت", "لو معملتش", "اذا لم تقم", "if this was not you", "if this wasn't you", "if it wasn't you", "if not you")
    private val taken = listOf("سحب", "خصم", "تحويل", "شراء", "withdrawn", "withdrawal", "charged", "transferred", "purchase")
    private val unpaidFine = listOf("لديك مخالف", "عليك مخالف", "مخالفه مروريه", "مخالفات مروريه", "مخالفه غير مدفوعه", "غرامه غير مدفوعه", "عليك غرامه", "لديك غرامه", "unpaid fine", "traffic fine", "unpaid toll", "traffic ticket", "parking fine")
    private val settle = listOf("سدد", "سداد", "ادفع", "دفع", "pay")
    private val guaranteed = listOf("مضمون", "بدون مخاطره", "من غير مخاطره", "guaranteed", "risk free", "risk-free")
    private val urgency = listOf("هيتقفل", "هيتوقف", "هيتلغي", "سيتم ايقاف", "سيتم تجميد", "سيتم اغلاق", "ستتوقف", "سيوقف", "ستغلق", "تجميده", "خلال ساعه",
        "خلال ساعتين", "خلال نص ساعه", "خلال نصف ساعه", "خلال ربع ساعه", "خلال عشر دقايق", "خلال 24 ساعه", "قبل فوات", "امر قبض", "امر بالقبض",
        "هتخسر", "ستخسر", "هتروح", "نهاييا", "نهائيا", "will be suspended", "will be blocked", "will be closed", "within 24 hours", "last warning")
    private val claims = listOf("البنك", "بنك ", "المصرف", "واتساب", "whatsapp", "فودافون", "اورانج", "اتصالات", "شركه الاتصالات", "مباحث", "الشرطه",
        "النيابه", "وزاره", "مايكروسوفت", "ابل", "جوجل", "غوغل", "انستاباي", "instapay", "البريد", "bank", "microsoft", "apple", "google")
    private val remoteApps = listOf("anydesk", "any desk", "teamviewer", "team viewer", "rustdesk", "quicksupport", "انى ديسك", "اني ديسك", "تيم فيور")
    private val linkWords = listOf("الاجهزه المرتبطه", "الاجهزه المربوطه", "ربط جهاز", "اربط جهاز", "ربط الجهاز", "linked devices", "link a device", "link device", "link with phone number")
    private val inWhatsapp = listOf("في واتساب", "في الواتساب", "في الواتس", "جوه واتساب", "جوه الواتس", "داخل واتساب", "داخل الواتساب", "in whatsapp", "into whatsapp", "in your whatsapp", "into your whatsapp")
    /** "enter the code you received on WhatsApp" goes into another app: an ordinary login, not pairing */
    private val delivered = listOf("وصل", "جالك", "جالي", "جاتلك", "استلمت", "بعتنا", "بعتناه", "ارسلنا", "المرسل", "received", "sent", "you got")
    private val enterVerbs = setOf("اكتب", "اكتبي", "اكتبه", "تكتب", "ادخل", "ادخلي", "دخل", "دخلي", "تدخل", "حط", "حطي", "تحط", "امسح", "امسحي", "صور", "اختار", "اختر", "وافق", "enter", "type", "scan", "put", "confirm", "tap", "select")
    private val photoLure = listOf("لقيت صورتك", "لقيت صوره ليك", "لقيت صورك", "وجدت صورتك", "شوف صورتك", "دي صورتك", "مش دي صورتك", "found your photo", "is this you", "your photo is")
    private val knownHosts = listOf("facebook.com", "fb.watch", "instagram.com", "whatsapp.com", "youtube.com", "youtu.be", "tiktok.com", "photos.google.com", "drive.google.com", "photos.app.goo.gl", "icloud.com", "onedrive.com", "1drv.ms", "dropbox.com", "wetransfer.com", "we.tl", "x.com", "twitter.com")
    private fun known(host: String) = host.lowercase().let { h -> knownHosts.any { h == it || h.endsWith(".$it") } }
    private val egMobile = Regex("(?<!\\d)(?:\\+?20|0020)?0?1[0125]\\d{8}(?!\\d)")

    // ---------------------------------------------------------------- the check
    fun check(raw: String, reportedPhones: Set<String> = emptySet()): Result {
        val text = norm(raw.take(4000))
        val kinds = LinkedHashSet<String>()
        val sigs = ArrayList<Signal>()
        val ss = sentences(text)

        // 1. asks for a code, PIN, password or card number (and is not "do not share it")
        if (ss.any { asksSecret(it) }) {
            kinds += "secret"
            sigs += Signal("bad", L.t("الرسالة تطلب منك رمز تحقق أو رقمًا سريًا أو كلمة مرور أو بيانات بطاقة. لا يطلب أي بنك أو محفظة أو واتساب أو شركة اتصالات هذا أبدًا، لا في رسالة ولا في مكالمة. لا ترسله لأحد.",
                "الرسالة بتطلب منك كود أو رقم سري أو باسورد أو بيانات كارت. مفيش بنك ولا محفظة ولا واتساب ولا شركة اتصالات بيطلب كده أبدًا، لا في رسالة ولا في مكالمة. متبعتهوش لحد.",
                "The message asks you for a code, a PIN, a password or card details. No bank, wallet, WhatsApp or phone company ever asks for these, by message or by call. Do not send it to anyone."))
        }
        // 1b. linking someone else's device to your WhatsApp (GhostPairing): you type their pairing code, or scan their QR
        if (ss.any { asksPairing(it) }) {
            kinds += "pairing"
            sigs += Signal("bad", L.t("الرسالة تطلب أن تكتب كودًا داخل واتساب أو تربط جهازًا. بهذا تضيف جهاز المحتال إلى حسابك فيقرأ كل رسائلك، ويظل واتساب عندك يعمل عاديًا. لا تكتبه. وإن كتبته، فافتح واتساب › الإعدادات › الأجهزة المرتبطة وأخرج ما لا تعرفه.",
                "الرسالة بتطلب تكتب كود جوه واتساب أو تربط جهاز. كده بتضيف جهاز النصاب على حسابك فيقرا كل رسايلك، وواتساب عندك هيفضل شغال عادي. متكتبوش. ولو كتبته، افتح واتساب › الإعدادات › الأجهزة المرتبطة وخرّج اللي متعرفوش.",
                "The message asks you to type a code into WhatsApp or link a device. That adds the scammer's device to your account: it reads all your messages while your WhatsApp keeps working normally. Do not type it. If you did, open WhatsApp › Settings › Linked devices and log out what you do not know."))
        }
        // 2. remote-control app
        val install = ss.any { s -> val t = tokens(s).map(::bare); t.any { it.startsWith("نزل") || it.startsWith("حمل") || it == "install" || it == "download" } && any(s, listOf("برنامج", "تطبيق", "app")) }
        if (any(text, remoteApps) || (install && any(text, listOf("عن بعد", "remote", "رقم", "كود", "code")))) {
            kinds += "remote"
            sigs += Signal("bad", L.t("الرسالة تطلب تنزيل برنامج أو إعطاء رقم ليتحكم أحد في جهازك عن بُعد. بهذا يرى المحتال كل ما على شاشتك، ومنها تطبيق البنك. لا تنزّل شيئًا.",
                "الرسالة بتطلب تنزّل برنامج أو تدّي رقم علشان حد يتحكم في جهازك من بعيد. كده النصاب هيشوف كل اللي على شاشتك، ومنها تطبيق البنك. متنزّلش حاجة.",
                "The message asks you to install an app or give a number so someone can control your device remotely. The scammer then sees everything on your screen, including your bank app. Install nothing."))
        }
        // 3. money asked for, with a scam's bait (prize, job, parcel, case, emergency, rent, profits, "help me")
        val baits = bait.filter { (_, w) -> any(text, w) }.keys
        // the amount is often in the sentence before the order ("3000 pounds. Transfer now")
        val moneyAsk = ss.indices.any { i -> asksMoney(if (i > 0) ss[i - 1] + " " + ss[i] else ss[i]) }
        if (moneyAsk && baits.isNotEmpty()) {
            kinds += "money"
            val why = when {
                "prize" in baits -> L.t("جائزة لم تشترك فيها", "جايزة إنت مدخلتش فيها", "a prize you never entered")
                "police" in baits -> L.t("قضية أو غرامة", "قضية أو غرامة", "a court case or a fine")
                "parcel" in baits -> L.t("شحنة عليها جمارك", "شحنة عليها جمارك", "a parcel with customs fees")
                "job" in baits -> L.t("وظيفة", "وظيفة", "a job")
                "emergency" in baits -> L.t("مريض أو حالة طارئة", "حد عيان أو حالة طارئة", "a sick person or an emergency")
                "rental" in baits -> L.t("حجز شقة", "حجز شقة", "holding a flat")
                "newnumber" in baits -> L.t("قريب أو صديق غيّر رقمه", "قريب أو صاحب غيّر رقمه", "a relative or friend with a new number")
                "invest" in baits -> L.t("أرباح مضمونة", "أرباح مضمونة", "guaranteed profits")
                else -> L.t("مساعدة مؤقتة أو رسوم", "مساعدة مؤقتة أو رسوم", "temporary help or fees")
            }
            sigs += Signal("bad", L.t("الرسالة تطلب تحويل مال مقابل $why. هذا هو شكل أشهر عمليات النصب: الجهات الحقيقية لا تطلب رسومًا مقدمًا على محفظة أو رقم شخصي. لا تحوّل شيئًا قبل أن تتأكد بنفسك من الجهة نفسها.",
                "الرسالة بتطلب تحوّل فلوس علشان $why. ده شكل أشهر عمليات النصب: الجهات الحقيقية مش بتطلب رسوم مقدمًا على محفظة أو رقم شخصي. متحوّلش حاجة قبل ما تتأكد بنفسك من الجهة نفسها.",
                "The message asks you to send money for $why. This is the shape of the most common scams: real organisations do not ask for fees up front to a wallet or a personal number. Send nothing until you have checked with the organisation yourself."))
        }
        // 4. "I sent you money by mistake, send it back"
        if (any(text, listOf("بالغلط", "بالخطا", "غلط", "by mistake")) && any(text, listOf("حولت", "حولتلك", "اتحول", "اتحولك", "بعتلك", "تحويل", "sent you", "transferred"))
            && any(text, listOf("رجع", "ترجع", "ارجاع", "send it back", "return"))) {
            kinds += "mistake"
            sigs += Signal("bad", L.t("«حوّلت لك مالًا بالخطأ، أعده» حيلة معروفة: غالبًا لم يصلك شيء، أو وصلك مال مسروق. افتح تطبيق البنك أو المحفظة بنفسك وتأكد من رصيدك، ولا تُعِد شيئًا إلا عن طريق البنك.",
                "«حوّلتلك فلوس بالغلط، رجّعها» دي حيلة معروفة: غالبًا مفيش حاجة وصلتك، أو اللي وصلك فلوس مسروقة. افتح تطبيق البنك أو المحفظة بنفسك وشوف رصيدك، ومترجّعش حاجة غير عن طريق البنك.",
                "\"I sent you money by mistake, send it back\" is a known trick: usually nothing arrived, or what arrived is stolen money. Open your bank or wallet app yourself to check, and return nothing except through the bank."))
        }
        // 5. a number other users reported
        val phones = egMobile.findAll(text.replace(Regex("(?<=\\d)[\\s-](?=\\d)"), "")).map { it.value }.toList()
        val reported = phones.firstOrNull { p -> reportedPhones.any { r -> samePhone(r, p) } }
        if (reported != null) {
            kinds += "reported"
            sigs += Signal("bad", L.t("الرقم $reported أبلغ عنه مستخدمون آخرون على أنه نصب.", "الرقم $reported متبلّغ عنه من مستخدمين تانيين إنه نصب.", "The number $reported was reported by other users as a scam."))
        }
        // 6. a bank that asks you to call a mobile number
        if (phones.isNotEmpty() && any(text, listOf("البنك", "بنك ", "المصرف", "bank")) && any(text, callWords)) {
            kinds += "bankmobile"
            sigs += Signal("warn", L.t("رسالة باسم بنك تطلب منك الاتصال برقم محمول. البنوك في مصر لها أرقام قصيرة (مثل 19623) مكتوبة على ظهر بطاقتك؛ اتصل بالرقم المكتوب على البطاقة لا بالرقم المرسل.",
                "رسالة باسم بنك بتقولك كلّم رقم موبايل. البنوك في مصر ليها أرقام قصيرة (زي 19623) مكتوبة على ضهر الكارت؛ كلّم الرقم اللي على الكارت مش الرقم اللي في الرسالة.",
                "A message in a bank's name asks you to call a mobile number. Banks in Egypt use short numbers (such as 19623) printed on the back of your card; call that number, not the one in the message."))
        }
        // 6b. "you won, call this mobile to collect"
        if ("money" !in kinds && phones.isNotEmpty() && any(text, won) && any(text, callWords)) {
            kinds += "callprize"
            sigs += Signal("warn", L.t("الرسالة تقول إنك ربحت، وتطلب الاتصال برقم محمول لتستلم. الجوائز الحقيقية لا تُستلم هكذا: بعد المكالمة يطلبون رسومًا أو بيانات بطاقتك. لا تتصل.",
                "الرسالة بتقولك كسبت وعايزاك تكلّم رقم موبايل علشان تستلم. الجوايز الحقيقية مش بتتسلم كده: بعد المكالمة بيطلبوا رسوم أو بيانات الكارت. متكلمهمش.",
                "The message says you won and asks you to call a mobile number to collect. Real prizes do not work like this: on the call they ask for fees or your card details. Do not call."))
        }
        // 6c. easy daily income, from home or without experience
        if ("money" !in kinds && any(text, currency) && any(text, earning) && listOf(fromHome, everyDay, noExperience).count { any(text, it) } >= 2) {
            kinds += "easyjob"
            sigs += Signal("warn", L.t("الرسالة تعرض دخلًا سهلًا كل يوم من المنزل أو بلا خبرة. يبدأ كثير من عمليات النصب هكذا: يدفعون لك مبلغًا صغيرًا أولًا ثم يطلبون منك إيداع مال. لا تدفع شيئًا لتعمل.",
                "الرسالة بتعرض دخل سهل كل يوم من البيت أو من غير خبرة. كتير من النصب بيبدأ كده: يدفعولك مبلغ صغير الأول وبعدين يطلبوا منك تحط فلوس. متدفعش حاجة علشان تشتغل.",
                "The message offers easy daily income from home or without experience. Many scams start this way: they pay you a little first, then ask you to deposit money. Never pay to work."))
        }
        // 7. guaranteed profits
        // a bank certificate ("شهادة بعائد 27%") is a real fixed return, not this
        if ("money" !in kinds && ("invest" in baits || any(text, guaranteed)) && !any(text, listOf("شهاده", "شهادات", "وديعه", "certificate"))
            && any(text, listOf("بالميه", "بالمايه", "بالمئه", "%", "مرات", "مضاعف", "تضاعف", "مليونير"))
            && any(text, listOf("استثمار", "استثمر", "تداول", "بيتكوين", "كريبتو", "عملات رقميه", "ذكاء اصطناعي", "خوارزم", "بوت", "invest", "crypto", "trading"))) {
            kinds += "invest"
            sigs += Signal("warn", L.t("تعد الرسالة بأرباح كبيرة ومضمونة من الاستثمار أو العملات الرقمية. لا يوجد ربح مضمون بهذا الحجم؛ وهذا أسلوب شائع لسرقة المدخرات.",
                "الرسالة بتوعدك بأرباح كبيرة ومضمونة من الاستثمار أو العملات الرقمية. مفيش ربح مضمون بالشكل ده؛ ده أسلوب مشهور لسرقة الفلوس.",
                "The message promises large, guaranteed profits from investing or crypto. No such profit is guaranteed; this is a common way to steal savings."))
        }
        // 8. pressure in a company's or authority's name
        val pressure = any(text, urgency)
        if (pressure && any(text, claims)) {
            kinds += "pressure"
            sigs += Signal("warn", L.t("الرسالة تتكلم باسم جهة (بنك أو شركة أو جهة رسمية) وتهدد بإيقاف أو خسارة خلال وقت قصير. الاستعجال هو أهم أداة للمحتال: لا تنفّذ شيئًا من الرسالة، وتواصل مع الجهة من رقمها أو تطبيقها الرسمي.",
                "الرسالة بتتكلم باسم جهة (بنك أو شركة أو جهة رسمية) وبتهدد بإيقاف أو خسارة في وقت قصير. الاستعجال ده أهم سلاح للنصاب: متعملش حاجة من اللي في الرسالة، وكلّم الجهة من رقمها أو تطبيقها الرسمي.",
                "The message speaks in the name of a company or authority and threatens a block or a loss within a short time. Haste is the scammer's main tool: do nothing the message says, and contact the organisation through its official number or app."))
        }
        // 9. a lure with a link to a site that is not the official one: the commonest scam SMS in Egypt
        //    ("you won, go here", "your parcel is held, pay here", "your account will be stopped, update here")
        val link = UrlCheck.extract(raw)
        val host = link?.let { runCatching { java.net.URI(if (it.contains("://")) it else "https://$it").host }.getOrNull() }
        val lure = baits.any { it in setOf("prize", "parcel", "fees") } || pressure ||
            any(text, listOf("حدث بياناتك", "تحديث بياناتك", "تحديث البيانات", "تفعيل حسابك", "استلام الجائزه", "استلام جائزتك", "update your details", "verify your account", "claim your")) ||
            (any(text, notYou) && any(text, taken)) || (any(text, unpaidFine) && any(text, settle))
        if (host != null && lure && !UrlCheck.isOfficial(host)) {
            kinds += "lurelink"
            sigs += Signal("warn", L.t("الرسالة تعدك بجائزة أو شحنة أو تهددك بإيقاف خدمة، ثم ترسلك إلى موقع ليس الموقع الرسمي ($host). هذا شكل أشهر رسائل النصب: لا تفتح الرابط ولا تكتب فيه شيئًا. إن كان الأمر حقيقيًا ستجده في التطبيق الرسمي.",
                "الرسالة بتوعدك بجايزة أو شحنة أو بتهددك بإيقاف خدمة، وبعدين بتوديك على موقع مش الموقع الرسمي ($host). ده شكل أشهر رسايل النصب: متفتحش اللينك ومتكتبش فيه حاجة. لو الموضوع حقيقي هتلاقيه في التطبيق الرسمي.",
                "The message promises a prize or a parcel, or threatens to stop a service, then sends you to a site that is not the official one ($host). This is the shape of the most common scam messages: do not open the link or type anything into it. If it is real, you will find it in the official app."))
        }
        // 10. "I found your photo" with a link: how GhostPairing starts, often from a friend's stolen account
        if (host != null && !UrlCheck.isOfficial(host) && !known(host) && any(text, photoLure)) {
            kinds += "photolure"
            sigs += Signal("warn", L.t("«وجدت صورتك» مع رابط حيلة معروفة لسرقة واتساب، وقد تأتي من حساب صديق سُرق. لا تفتح الرابط، واسأل صديقك بمكالمة.", "«لقيت صورتك» ومعاها لينك دي حيلة معروفة لسرقة واتساب، وممكن تيجي من حساب صاحبك بعد ما اتسرق. متفتحش اللينك، واسأل صاحبك بمكالمة.",
                "\"I found your photo\" with a link is a known way to steal WhatsApp accounts, and it can come from a friend's stolen account. Do not open the link; ask your friend by phone."))
        }
        val verdict = when {
            kinds.any { it in setOf("secret", "pairing", "remote", "money", "mistake", "reported") } -> "danger"
            kinds.isNotEmpty() -> "suspicious"
            else -> "none"
        }
        return Result(verdict, sigs, kinds, link)
    }

    /** A request for a secret in one sentence: an asking verb near a secret, not negated, and not a code being delivered. */
    private fun asksSecret(s: String): Boolean {
        val t = tokens(s)
        val bt = t.map(::bare)
        val verbAt = bt.indices.filter { i -> (askVerbs.any { bt[i].startsWith(n(it)) } || bt[i] in typeVerbs) && !negated(t, i) }
        if (verbAt.isEmpty()) return false
        for (sec in secrets.map(::n)) {
            var from = 0
            while (true) {
                val at = s.indexOf(sec, from); if (at < 0) break
                from = at + 1
                if (sec.all { it in 'a'..'z' } && (s.getOrNull(at - 1)?.isLetter() == true || s.getOrNull(at + sec.length)?.isLetter() == true)) continue
                val ti = tokenIndex(s, at)
                // "your code is 482913": a code being given to you, not asked for
                if (t.drop(ti).take(5).any { Regex("^\\d{4,8}$").matches(it) }) continue
                // "promo code EID25": a discount code, not a secret
                if ((maxOf(0, ti - 2)..minOf(t.size - 1, ti + 2)).any { k -> promo.any { t[k].contains(n(it)) } }) continue
                if (verbAt.any { kotlin.math.abs(it - ti) <= 10 }) return true
            }
        }
        return false
    }

    /** Asks for a code to go INTO WhatsApp, or for a device to be linked. A code WhatsApp or a shop sends you is neither. */
    private fun asksPairing(s: String): Boolean {
        val t = tokens(s)
        if (t.indices.none { bare(t[it]) in enterVerbs && !negated(t, it) }) return false
        val code = any(s, listOf("كود", "الرمز", "رمز", "code", "qr"))
        return any(s, linkWords) && code || any(s, inWhatsapp) && code && !any(s, delivered)
    }

    private fun asksMoney(s: String): Boolean {
        val bt = tokens(s).map(::bare)
        val t = tokens(s)
        val pay = bt.indices.any { i -> payVerbs.any { v -> bt[i].startsWith(n(v)) } && bt[i] !in notPay && !negated(t, i) }
        val need = bt.any { w -> needVerbs.any { w.startsWith(n(it)) } }
        val amount = any(s, money)
        return (pay && (amount || any(s, channels))) || (need && amount && any(s, currency))
    }

    private fun negated(t: List<String>, i: Int) = (maxOf(0, i - 2) until i).any { t[it] in negations || bare(t[it]) in negations } ||
        t[i].startsWith("مت") && t[i].endsWith("ش")

    private fun tokenIndex(s: String, charAt: Int) = tokens(s.substring(0, charAt)).size

    internal fun samePhone(a: String, b: String): Boolean {
        fun core(x: String) = x.filter { it.isDigit() }.removePrefix("0020").removePrefix("20").removePrefix("0")
        val ca = core(a); val cb = core(b)
        return ca.length >= 9 && ca == cb
    }
}
