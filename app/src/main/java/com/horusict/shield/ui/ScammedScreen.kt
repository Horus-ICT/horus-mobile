/*
 * Horus Shield
 * Copyright (c) 2026 Horus ICT (horusict.com). All rights reserved.
 * Proprietary and confidential. Unauthorized copying, modification or distribution is prohibited.
 */
package com.horusict.shield.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.horusict.shield.Actions
import com.horusict.shield.App
import com.horusict.shield.L
import com.horusict.shield.Rescue
import com.horusict.shield.Rescue.Step
import com.horusict.shield.Screen

/**
 * What the person wrote on this page. In memory only, never saved to storage: it survives a visit to the report or the accounts
 * page, and goes when the app closes, on "Clear what I wrote", or on Quick exit.
 */
internal object ScamNote {
    var what by mutableStateOf(setOf<Rescue.What>())
    var time by mutableStateOf("")
    var amount by mutableStateOf("")
    var to by mutableStateOf("")
    var how by mutableStateOf("")
    fun clear() { what = emptySet(); time = ""; amount = ""; to = ""; how = "" }
}

/** "I was scammed" (Rescue.kt): the person says what happened and gets only the steps that apply, in order. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScammedScreen() {
    val ctx = LocalContext.current
    var what by ScamNote::what
    var time by ScamNote::time
    var amount by ScamNote::amount
    var to by ScamNote::to
    var how by ScamNote::how
    Page(L.t("تعرّضتُ لاحتيال", "اتنصب عليّا", "I was scammed")) {
        Text(L.t("خذ نفسًا. يحدث هذا لأشخاص أذكياء كل يوم. ماذا حدث؟ اختر كل ما ينطبق.", "خد نفسك. ده بيحصل لناس شاطرة كل يوم. إيه اللي حصل؟ اختار كل اللي ينطبق.", "Take a breath. This happens to smart people every day. What happened? Pick everything that applies."), color = C.Text, fontSize = 15.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Rescue.What.entries.forEach { w -> Choice(Rescue.name(w), w in what) { what = if (w in what) what - w else what + w } }
        }
        val steps = Rescue.steps(what)
        steps.forEachIndexed { n, s ->
            HCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.Top) {
                    Text("${n + 1}", color = C.Gold, fontSize = 20.sp, fontWeight = FontWeight.Bold); Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(Rescue.title(s), color = C.Text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text(Rescue.text(s), color = C.Text2, fontSize = 14.sp)
                        when (s) {
                            Step.REPORT -> {
                                ActionText(L.t("اتصل 108", "اتصل 108", "Call 108")) { dial(ctx, "108") }
                                ActionText(L.t("أبلغ حورس عن الرقم أو الرابط", "بلّغ حورس عن الرقم أو اللينك", "Report the number or link to Horus")) { App.reportMsg = ""; App.go(Screen.SCAMREPORT) }
                            }
                            Step.REMOVE_APP -> ActionText(L.t("افحص الهاتف", "افحص الموبايل", "Scan the phone")) { App.startScan(deep = true) }
                            Step.WHATSAPP -> ActionText(L.t("افتح واتساب", "افتح واتساب", "Open WhatsApp")) { openWhatsApp(ctx) }
                            Step.PASSWORDS -> ActionText(L.t("راجع حساباتك", "راجع حساباتك", "Review your accounts")) { App.go(Screen.ACCOUNTS) }
                            else -> { }
                        }
                    }
                }
            }
        }
        if (steps.isNotEmpty()) {
            SectionTitle(L.t("بيان للبنك والبلاغ", "بيان للبنك والمحضر", "A note for the bank and the report"))
            Text(L.t("اكتبه الآن وأنت تتذكر. يبقى هنا حتى تغلق التطبيق أو تمسحه، ولا يُخزَّن ولا يُرسل إلى حورس. لا تكتب فيه كلمات مرور ولا رقم البطاقة كاملًا.", "اكتبه دلوقتي وإنت فاكر. هيفضل هنا لحد ما تقفل البرنامج أو تمسحه، ومش بيتخزّن ومش بيتبعت لحورس. متكتبش فيه باسوردات ولا رقم الكارت كامل.",
                "Write it now while you remember. It stays here until you close the app or clear it; it is not stored and not sent to Horus. Do not write passwords or the full card number."), color = C.Text2, fontSize = 13.sp)
            Field(time, L.t("متى حدث؟", "حصل إمتى؟", "When did it happen?")) { time = it }
            Field(amount, L.t("المبلغ", "المبلغ", "Amount")) { amount = it }
            Field(to, L.t("رقم أو حساب المحتال", "رقم أو حساب النصاب", "The scammer's number or account")) { to = it }
            Field(how, L.t("ماذا قالوا لك؟", "قالولك إيه؟", "What did they tell you?"), 5) { how = it }
            Primary(L.t("شارك البيان", "شارك البيان", "Share the note"), { Actions.shareText(ctx, Rescue.note(what, time, amount, to, how)) }, Modifier.fillMaxWidth())
            ActionText(L.t("امسح ما كتبته", "امسح اللي كتبته", "Clear what I wrote"), C.Muted) { ScamNote.clear() }
        }
    }
}

@Composable
private fun Field(v: String, hint: String, lines: Int = 1, set: (String) -> Unit) = OutlinedTextField(
    value = v, onValueChange = { set(it.take(1000)) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), maxLines = lines, singleLine = lines == 1,
    placeholder = { Text(hint, color = C.Dim) },
    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = C.Text, unfocusedTextColor = C.Text, focusedBorderColor = C.Gold, unfocusedBorderColor = C.Line, cursorColor = C.Gold, focusedContainerColor = C.Surface, unfocusedContainerColor = C.Surface),
)
