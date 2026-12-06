package com.holdon.app.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PausePhraseTest {

    private static final String P = "main sirf paise de raha hun, usse message nahi karunga";

    @Test
    public void exactPhraseMatches() {
        assertTrue(PausePhrase.matches(P, P));
    }

    @Test
    public void caseSpacesAndPunctuationDontMatter() {
        assertTrue(PausePhrase.matches(P, "  Main sirf paise de raha hun usse   MESSAGE nahi karunga. "));
    }

    @Test
    public void missingWordFails() {
        assertFalse(PausePhrase.matches(P, "main sirf paise de raha hun, usse message karunga"));
    }

    @Test
    public void typoFails() {
        assertFalse(PausePhrase.matches(P, "main sirf paise de raha hun, usse mesage nahi karunga"));
    }

    @Test
    public void partialPhraseFails() {
        assertFalse(PausePhrase.matches(P, "main sirf paise de raha hun"));
    }

    @Test
    public void wordsRunTogetherFail() {
        assertFalse(PausePhrase.matches(P, "mainsirf paise de raha hun, usse message nahi karunga"));
    }

    @Test
    public void emptyExpectedNeverMatches() {
        // A blank phrase would make pausing free.
        assertFalse(PausePhrase.matches("", ""));
        assertFalse(PausePhrase.matches("  ,. ", ""));
        assertFalse(PausePhrase.matches(null, null));
    }

    @Test
    public void devanagariKeepsVowelSigns() {
        assertTrue(PausePhrase.matches("मैं सिर्फ़ पैसे दे रहा हूँ", "मैं सिर्फ़ पैसे दे रहा हूँ"));
        // Dropping the trailing vowel signs must not count as the same words.
        assertFalse(PausePhrase.matches("पैसे दे", "पैस द"));
    }

    @Test
    public void normalizeOutput() {
        assertEquals("a b c", PausePhrase.normalize(" A, b...C! "));
    }
}
