package com.horusict.shield

import com.horusict.shield.ui.notesFor
import org.junit.Assert.assertEquals
import org.junit.Test

/** The update card shows the release notes in the person's language only (the notes hold English, then Arabic). */
class UpdateNotesTest {
    private val notes = """What's new in Horus Shield:
• Horus Guard (optional)
• A clear verdict after each scan

الجديد في Horus Shield:
• حارس حورس (اختياري)
• حكم واضح بعد كل فحص"""

    @Test fun eachLanguageGetsItsOwnPart() {
        assertEquals(listOf("• Horus Guard (optional)", "• A clear verdict after each scan"), notesFor(notes, arabic = false))
        assertEquals(listOf("• حارس حورس (اختياري)", "• حكم واضح بعد كل فحص"), notesFor(notes, arabic = true))
    }

    @Test fun notesInOneLanguageAreShownAsTheyAre() {
        assertEquals(listOf("• one", "• two"), notesFor("• one\n• two", arabic = true))
        assertEquals(emptyList<String>(), notesFor("", arabic = false))
    }
}
