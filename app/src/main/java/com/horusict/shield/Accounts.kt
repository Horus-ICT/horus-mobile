/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

/**
 * The monthly account review. A stranger's device linked to WhatsApp or signed in to Google shows nothing on this phone,
 * so no scan can see it: only the person can look. This opens the right page for each account, says what to look for,
 * remembers when it was last done and reminds them once a month. Horus never reads the accounts and sends nothing.
 */
object Accounts {
    enum class Item { WHATSAPP, GOOGLE, LOCATION, GOOGLE_APPS, FORWARDING, TELEGRAM, FACEBOOK }

    const val DAY = 24 * 3600_000L
    const val EVERY = 30 * DAY
    private const val DONE = "acctDone"

    // ---------------------------------------------------------------- pure
    /** "WHATSAPP=1700000000000,GOOGLE=..."; anything malformed is dropped rather than trusted. */
    fun parse(s: String?): Map<Item, Long> = s.orEmpty().split(',').mapNotNull { p ->
        val kv = p.split('=')
        val i = Item.entries.firstOrNull { it.name == kv[0] }; val t = kv.getOrNull(1)?.toLongOrNull()
        if (kv.size == 2 && i != null && t != null && t > 0) i to t else null
    }.toMap()
    fun encode(m: Map<Item, Long>) = m.entries.sortedBy { it.key.ordinal }.joinToString(",") { "${it.key.name}=${it.value}" }

    fun fresh(at: Long?, now: Long) = at != null && now - at in 0 until EVERY

    /**
     * Remind when the person has done a review before (the first one is their choice), the newest answer is a month old,
     * and the last reminder is a month old too: one reminder a month, never a nag.
     */
    fun due(done: Map<Item, Long>, remindedAt: Long, now: Long, on: Boolean): Boolean {
        val last = done.values.maxOrNull() ?: return false
        return on && now - last >= EVERY && now - remindedAt >= EVERY
    }

    // ---------------------------------------------------------------- phone
    fun done(): Map<Item, Long> = parse(Prefs.str(DONE))
    fun mark(i: Item, at: Long = System.currentTimeMillis()) = Prefs.put(DONE, encode(done() + (i to at)))
    fun unmark(i: Item) = Prefs.put(DONE, encode(done() - i))
    var remindOn: Boolean
        get() = Prefs.str("acctRemind") != "0"
        set(v) { Prefs.put("acctRemind", if (v) "1" else "0") }

    @SuppressLint("MissingPermission")
    fun remind(ctx: Context, force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && !due(done(), Prefs.long("acctReminded"), now, remindOn)) return
        try {
            val ch = "horus_reminders"
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(ch) == null) nm.createNotificationChannel(NotificationChannel(ch, L.t("التذكيرات", "التذكيرات", "Reminders"), NotificationManager.IMPORTANCE_DEFAULT))
            val open = Intent(ctx, MainActivity::class.java).putExtra("horus_open_accounts", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val n = NotificationCompat.Builder(ctx, ch).setSmallIcon(R.drawable.ic_notify)
                .setContentTitle(L.t("حان وقت مراجعة حساباتك", "ميعاد مراجعة حساباتك", "Time to review your accounts"))
                .setContentText(L.t("خمس دقائق: هل دخل أحد على واتساب أو Google؟", "خمس دقايق: حد دخل على واتساب أو Google بتوعك؟", "Five minutes: is anyone else in your WhatsApp or Google?"))
                .setAutoCancel(true).setColor(0xFFD4AF37.toInt()).setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setContentIntent(PendingIntent.getActivity(ctx, 7, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)).build()
            NotificationManagerCompat.from(ctx).notify(46, n)
            Prefs.putLong("acctReminded", now)
        } catch (e: Exception) { }
    }

    // ---------------------------------------------------------------- words
    fun title(i: Item): String = when (i) {
        Item.WHATSAPP -> L.t("واتساب: الأجهزة المرتبطة", "واتساب: الأجهزة المرتبطة", "WhatsApp: linked devices")
        Item.GOOGLE -> L.t("Google: الأجهزة المسجّلة", "Google: الأجهزة المتسجلة", "Google: signed-in devices")
        Item.LOCATION -> L.t("مشاركة موقعك", "مشاركة مكانك", "Location sharing")
        Item.GOOGLE_APPS -> L.t("تطبيقات لها دخول على حساب Google", "تطبيقات ليها دخول على حساب Google", "Apps with access to your Google account")
        Item.FORWARDING -> L.t("تحويل المكالمات", "تحويل المكالمات", "Call forwarding")
        Item.TELEGRAM -> L.t("تيليجرام: الأجهزة", "تليجرام: الأجهزة", "Telegram: devices")
        Item.FACEBOOK -> L.t("فيسبوك وإنستجرام: أماكن الدخول", "فيسبوك وإنستجرام: أماكن الدخول", "Facebook and Instagram: where you are logged in")
    }

    fun look(i: Item): String = when (i) {
        Item.WHATSAPP -> L.t("الإعدادات › الأجهزة المرتبطة. كل جهاز هنا يقرأ رسائلك كلها. هل تعرفها جميعًا؟", "الإعدادات › الأجهزة المرتبطة. أي جهاز هنا بيقرا كل رسايلك. إنت عارفهم كلهم؟", "Settings › Linked devices. Every device here reads all your messages. Do you know them all?")
        Item.GOOGLE -> L.t("كل جهاز هنا يصل إلى بريدك وصورك وموقعك. هل فيها جهاز لا تعرفه؟", "أي جهاز هنا واصل لإيميلك وصورك ومكانك. فيه جهاز متعرفوش؟", "Every device here reaches your email, photos and location. Is there one you do not know?")
        Item.LOCATION -> L.t("في الصفحة اختر «مشاركة الموقع الجغرافي». من يرى مكانك الآن؟", "في الصفحة اختار «مشاركة الموقع الجغرافي». مين شايف مكانك دلوقتي؟", "On the page choose Location Sharing. Who can see where you are now?")
        Item.GOOGLE_APPS -> L.t("تطبيقات ومواقع سمحت لها من قبل. هل فيها ما لم تعد تستخدمه أو لا تعرفه؟", "تطبيقات ومواقع سمحتلها قبل كده. فيها حاجة مبقتش تستخدمها أو متعرفهاش؟", "Apps and sites you once allowed. Is there one you no longer use or do not know?")
        Item.FORWARDING -> L.t("اضغط اتصال بعد فتح الكود. يجب أن يقول الرد إن التحويل غير مفعّل. هل ظهر رقم لا تعرفه؟", "دوس اتصال بعد ما الكود يفتح. المفروض الرد يقول إن التحويل مش متفعّل. ظهر رقم متعرفوش؟", "Press call after the code opens. The answer should say forwarding is off. Did a number you do not know show up?")
        Item.TELEGRAM -> L.t("الإعدادات › الأجهزة. هل فيها جلسة لا تعرفها؟", "الإعدادات › الأجهزة. فيه جلسة متعرفهاش؟", "Settings › Devices. Is there a session you do not know?")
        Item.FACEBOOK -> L.t("في التطبيق: الإعدادات › مركز الحسابات › كلمة السر والأمان › أماكن تسجيل الدخول. هل فيها جهاز لا تعرفه؟", "في التطبيق: الإعدادات › مركز الحسابات › كلمة السر والأمان › أماكن تسجيل الدخول. فيه جهاز متعرفوش؟", "In the app: Settings › Accounts Center › Password and security › Where you're logged in. Is there a device you do not know?")
    }

    /** What to do when the answer is "something is wrong". */
    fun fix(i: Item): String = when (i) {
        Item.WHATSAPP -> L.t("اضغط على الجهاز ثم «تسجيل الخروج». بعدها فعّل التحقق بخطوتين من إعدادات الحساب. ولا تكتب في واتساب أي كود أرسله لك أحد.", "دوس على الجهاز وبعدين «تسجيل الخروج». وبعدها شغّل التحقق بخطوتين من إعدادات الحساب. ومتكتبش في واتساب أي كود حد بعتهولك.", "Tap the device, then Log out. Then turn on two-step verification in Account settings. Never type into WhatsApp a code someone sent you.")
        Item.GOOGLE -> L.t("اضغط على الجهاز ثم «تسجيل الخروج»، ثم غيّر كلمة المرور من جهاز تثق به.", "دوس على الجهاز وبعدين «تسجيل الخروج»، وبعدها غيّر الباسورد من جهاز واثق فيه.", "Tap the device, then Sign out, and change the password from a device you trust.")
        Item.LOCATION -> L.t("اضغط «إيقاف» بجانب الاسم. إن كان إيقافها قد يعرّضك لخطر من شخص قريب، فاقرأ خطة الأمان أولًا.", "دوس «إيقاف» جنب الاسم. لو إيقافها ممكن يعرّضك لخطر من حد قريب، اقرا خطة الأمان الأول.", "Tap Stop next to the name. If stopping it could put you in danger from someone close, read the safety plan first.")
        Item.GOOGLE_APPS -> L.t("افتح التطبيق في القائمة وأزل وصوله.", "افتح التطبيق في القايمة وشيل وصوله.", "Open the app in the list and remove its access.")
        Item.FORWARDING -> L.t("اتصل بالكود ##002# لإلغاء كل أنواع التحويل، ثم اطلب *#21# مرة أخرى للتأكد.", "اتصل بالكود ##002# علشان تلغي كل أنواع التحويل، وبعدين اطلب *#21# تاني علشان تتأكد.", "Dial ##002# to cancel all forwarding, then dial *#21# again to check.")
        Item.TELEGRAM -> L.t("اختر «إنهاء كل الجلسات الأخرى»، ثم فعّل التحقق بخطوتين.", "اختار «إنهاء كل الجلسات التانية»، وبعدين شغّل التحقق بخطوتين.", "Choose \"Terminate all other sessions\", then turn on two-step verification.")
        Item.FACEBOOK -> L.t("اختر الجهاز وسجّل خروجه، ثم غيّر كلمة المرور وفعّل التحقق بخطوتين.", "اختار الجهاز وخرّجه، وبعدين غيّر الباسورد وشغّل التحقق بخطوتين.", "Select the device and log it out, then change the password and turn on two-factor authentication.")
    }
}
