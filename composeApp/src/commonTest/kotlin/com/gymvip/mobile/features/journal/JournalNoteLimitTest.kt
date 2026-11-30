package com.gymvip.mobile.features.journal

import kotlin.test.Test
import kotlin.test.assertEquals

class JournalNoteLimitTest {
    @Test fun acceptsOneHundredWordsWithLineBreaksAndRejectsTheNextWord() {
        val valid = List(100) { "entrenamiento" }.joinToString("\n")
        assertEquals(100, journalWordCount(valid))
        assertEquals(valid, acceptJournalText("", valid))
        assertEquals(valid, acceptJournalText(valid, "$valid extra"))
    }
    @Test fun oldNotesCanBeReducedWithoutLosingTheirOriginalText() {
        val original = List(150) { "nota" }.joinToString(" ")
        val reduced = List(120) { "nota" }.joinToString(" ")
        assertEquals(reduced, acceptJournalText(original, reduced))
        assertEquals(original, acceptJournalText(original, "$original otra"))
    }
    @Test fun countsWhitespaceWithoutCountingPunctuationAsAnotherWord() {
        assertEquals(4, journalWordCount("  Hola,\t¿cómo\n estás hoy?  "))
        assertEquals(0, journalWordCount(" \n\t"))
    }
}
