package com.holdon.app.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;

import org.junit.Test;

public class MatcherTest {

    private final Matcher m = new Matcher(Arrays.asList(
            "Riya Kapoor", "riya.k_22", "+91 98765 43210", "  ", null));

    @Test
    public void headerWithExactNameMatches() {
        assertTrue("chat header with full name", m.matchesTitle("Riya Kapoor"));
    }

    @Test
    public void headerWithEmojiAndCaseMatches() {
        assertTrue(m.matchesTitle("RIYA KAPOOR ❤️"));
    }

    @Test
    public void fancyUnicodeUsernameIsFolded() {
        // Mathematical bold letters, as used in some Instagram display names
        assertTrue(m.matchesTitle("𝐫𝐢𝐲𝐚.k_22"));
    }

    @Test
    public void usernameInsideBrowserUrlMatches() {
        assertTrue(m.matchesTitle("instagram.com/riya.k_22/"));
    }

    @Test
    public void nameInsideLongerWordDoesNotMatch() {
        assertFalse("'riya.k_22' must not fire inside 'xriya.k_22x'", m.matchesTitle("xriya.k_22x"));
        assertFalse(m.matchesTitle("Supriya Kapoorwala"));
    }

    @Test
    public void keywordFollowedByMoreLettersDoesNotMatch() {
        assertFalse("right edge: a different, longer handle", m.matchesTitle("riya.k_223"));
        assertFalse(m.matchesTitle("Riya Kapoorwala"));
    }

    @Test
    public void unrelatedTitleDoesNotMatch() {
        assertFalse(m.matchesTitle("Mom"));
        assertFalse(m.matchesTitle(""));
        assertFalse(m.matchesTitle(null));
    }

    @Test
    public void phoneInHeaderMatchesWithOrWithoutCountryCode() {
        assertTrue(m.matchesTitle("+91 98765 43210"));
        assertTrue(m.matchesTitle("098765-43210"));
        assertTrue(m.matchesTitle("wa.me/919876543210"));
    }

    @Test
    public void differentPhoneDoesNotMatch() {
        assertFalse(m.matchesTitle("+91 98765 43211"));
    }

    @Test
    public void typedPrefixOfNameMatches() {
        assertTrue("4+ chars of the start of a keyword", m.matchesTyped("riya"));
        assertTrue(m.matchesTyped("Riya Ka"));
        assertTrue(m.matchesTyped("@riya.k"));
    }

    @Test
    public void shortTypedPrefixDoesNotMatch() {
        assertFalse("3 chars is too short to judge", m.matchesTyped("riy"));
    }

    @Test
    public void typedTextThatIsNotAPrefixDoesNotMatch() {
        assertFalse(m.matchesTyped("rohan"));
        assertFalse(m.matchesTyped("kapo"));
    }

    @Test
    public void typedPartialPhoneMatches() {
        assertTrue(m.matchesTyped("9876543"));
        assertTrue(m.matchesTyped("+91 98765 43"));
    }

    @Test
    public void typedShortOrMixedDigitsDoNotMatch() {
        assertFalse("6 digits is too short", m.matchesTyped("987654"));
        assertFalse("digits mixed with words are not a number search", m.matchesTyped("room 9876543"));
    }

    @Test
    public void whatsappDirectNotificationMatches() {
        assertTrue(m.matchesNotification("Riya Kapoor", "hey", null, false, false));
        assertTrue("contact deleted, WhatsApp shows the number",
                m.matchesNotification("+91 98765 43210", "hey", null, false, false));
        assertTrue("missed call", m.matchesNotification("Riya Kapoor", "Missed voice call", null, false, false));
    }

    @Test
    public void groupNotificationsNeverUnlock() {
        assertFalse(m.matchesNotification("Riya Kapoor", "hi", "College gang", true, false));
        assertFalse(m.matchesNotification("Riya Kapoor @ College gang", "hi", null, false, false));
        assertFalse("WhatsApp group body prefix is not trusted",
                m.matchesNotification("College gang", "Riya Kapoor: hi", null, false, false));
    }

    @Test
    public void instagramBodyPrefixUnlocksOnlyWhenAllowed() {
        assertTrue(m.matchesNotification("Instagram", "riya.k_22: hii", null, false, true));
        assertTrue(m.matchesNotification("Instagram", "riya.k_22 sent you a reel", null, false, true));
        assertFalse("story posts are not messages",
                m.matchesNotification("Instagram", "riya.k_22 posted a story", null, false, true));
    }

    @Test
    public void instagramActivityWithUsernameTitleDoesNotUnlock() {
        assertFalse(m.matchesNotification("riya.k_22", "riya.k_22 liked your photo.", null, false, true));
        assertFalse(m.matchesNotification("riya.k_22", "riya.k_22 started a live video.", null, false, true));
        assertTrue("same title with a real DM body unlocks",
                m.matchesNotification("riya.k_22", "hey, you up?", null, false, true));
    }

    @Test
    public void exactRowTitlesAreHidden() {
        assertTrue("chat list row title", m.isExactly("Riya Kapoor"));
        assertTrue("trailing emoji", m.isExactly("Riya Kapoor ❤️"));
        assertTrue("WhatsApp push name prefix", m.isExactly("~ riya.k_22"));
        assertTrue("share sheet label", m.isExactly("riya.k_22"));
        assertTrue("number shown for a deleted contact", m.isExactly("+91 98765 43210"));
    }

    @Test
    public void previewsAndMentionsAreNotHidden() {
        assertFalse("group row preview", m.isExactly("Riya Kapoor: haha"));
        assertFalse(m.isExactly("Liked by riya.k_22 and others"));
        assertFalse(m.isExactly("Riya Kapoor, Rohan, You"));
        assertFalse("different number", m.isExactly("+91 98765 43211"));
        assertFalse("number inside words", m.isExactly("call 9876543210 now"));
        assertFalse(m.isExactly(""));
        assertFalse(m.isExactly(null));
    }

    @Test
    public void stripEdgesKeepsInnerText() {
        assertEquals("riya kapoor", Matcher.stripEdges(" ✨riya kapoor!! "));
        assertEquals("riya_", Matcher.stripEdges("riya_ "));
    }

    @Test
    public void emptyKeywordListMatchesNothing() {
        Matcher empty = new Matcher(Collections.<String>emptyList());
        assertTrue(empty.isEmpty());
        assertFalse(empty.matchesTitle("anything"));
        assertFalse(empty.matchesTyped("anything"));
    }

    @Test
    public void normalizeStripsHandlesAndSpaces() {
        assertEquals("riya kapoor", Matcher.normalize("  ~Riya   Kapoor "));
        assertEquals("riya.k_22", Matcher.normalize("@riya.k_22"));
    }
}
