package com.holdon.app.core;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * Decides whether a piece of on-screen or typed text refers to the person.
 * Pure Java so it can be unit tested without a device.
 */
public final class Matcher {

    /** Typed text shorter than this never counts as a partial match. */
    static final int MIN_TYPED_PREFIX = 4;
    /** Phone fragments shorter than this are ignored (too many false hits). */
    static final int MIN_PHONE_DIGITS = 7;

    private final List<String> words = new ArrayList<>();
    private final List<String> phonesFull = new ArrayList<>();
    private final List<String> phonesLast10 = new ArrayList<>();

    public Matcher(Collection<String> rawKeywords) {
        for (String raw : rawKeywords) {
            if (raw == null) continue;
            String k = normalize(raw);
            if (k.isEmpty()) continue;
            if (isPhone(raw)) {
                String d = digits(raw);
                phonesFull.add(d);
                phonesLast10.add(d.length() > 10 ? d.substring(d.length() - 10) : d);
            } else if (k.length() >= 2) {
                words.add(k);
            }
        }
    }

    public boolean isEmpty() {
        return words.isEmpty() && phonesFull.isEmpty();
    }

    /** Text shown in a title bar, header or address bar. */
    public boolean matchesTitle(String text) {
        if (text == null) return false;
        String t = normalize(text);
        if (t.isEmpty()) return false;
        for (String w : words) {
            if (containsWord(t, w)) return true;
        }
        String d = digits(text);
        if (d.length() >= MIN_PHONE_DIGITS) {
            for (String p : phonesLast10) {
                if (d.contains(p)) return true;
            }
        }
        return false;
    }

    /**
     * True when a piece of text is just them: a list row title, a share-sheet label, a
     * sender label. Stricter than {@link #matchesTitle} so that previews like
     * "Riya: haha" in a group row, or "Riya and 3 others", are not hidden.
     */
    public boolean isExactly(String text) {
        if (text == null) return false;
        String t = stripEdges(normalize(text));
        if (t.isEmpty()) return false;
        for (String w : words) {
            if (t.equals(w)) return true;
        }
        if (!hasLetter(t)) {
            String d = digits(t);
            if (d.length() >= MIN_PHONE_DIGITS) {
                for (String p : phonesLast10) {
                    if (d.endsWith(p)) return true;
                }
            }
        }
        return false;
    }

    /** Text typed into a search box or "To:" field. Partial input counts. */
    public boolean matchesTyped(String text) {
        if (text == null) return false;
        if (matchesTitle(text)) return true;
        String t = normalize(text);
        if (t.length() >= MIN_TYPED_PREFIX) {
            for (String w : words) {
                if (w.startsWith(t)) return true;
            }
        }
        String d = digits(text);
        if (d.length() >= MIN_PHONE_DIGITS && d.length() == lettersAndDigitsLength(text)) {
            for (int i = 0; i < phonesFull.size(); i++) {
                if (phonesFull.get(i).contains(d) || phonesLast10.get(i).contains(d)) return true;
            }
        }
        return false;
    }

    /** Instagram activity that is not them reaching out to you. */
    private static final String[] INSTAGRAM_NOT_A_MESSAGE = {
            "liked your", "posted", "started following", "followed you", "requested to follow",
            "commented", "tagged you", "is live", "started a live", "added to their story",
            "new story", "shared a post", "shared a reel", "suggested for you", "might know"
    };

    /**
     * True when a notification is a direct message or call from the person.
     *
     * @param instagram Instagram puts the sender at the start of the body
     *                  ("name: hi", "name sent you a reel") and also notifies about
     *                  likes and stories, which must not unlock. WhatsApp does not use
     *                  a body prefix for direct chats; there it usually means a group.
     */
    public boolean matchesNotification(String title, String text, String conversationTitle,
                                       boolean isGroup, boolean instagram) {
        if (isGroup) return false;
        if (title != null && title.contains(" @ ")) return false; // WhatsApp "Sender @ Group"
        if (instagram && text != null) {
            String t = normalize(text);
            for (String phrase : INSTAGRAM_NOT_A_MESSAGE) {
                if (t.contains(phrase)) return false;
            }
        }
        if (matchesTitle(title)) return true;
        if (matchesTitle(conversationTitle)) return true;
        if (instagram && text != null) {
            String t = normalize(text);
            for (String w : words) {
                if (t.startsWith(w + ":") || t.startsWith(w + " sent") || t.startsWith(w + " replied")
                        || t.startsWith(w + " reacted") || t.startsWith(w + " is calling")) {
                    return true;
                }
            }
        }
        return false;
    }

    // ---- helpers ---------------------------------------------------------

    /** Folds fancy Unicode letters, lowercases, drops @ and ~, collapses spaces. */
    static String normalize(String s) {
        String n = Normalizer.normalize(s, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
        n = n.replace("​", "").replace("‌", "").replace("‍", "").replace("⁠", "");
        n = n.replaceAll("[@~]", " ");
        n = n.replaceAll("\\s+", " ").trim();
        return n;
    }

    static String digits(String s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '0' && c <= '9') b.append(c);
        }
        return b.toString();
    }

    /** Drops emoji, symbols and spaces from both ends ("Riya ❤️" becomes "riya"). */
    static String stripEdges(String s) {
        int a = 0;
        int b = s.length();
        while (a < b && !isWordChar(s.charAt(a))) a++;
        while (b > a && !isWordChar(s.charAt(b - 1))) b--;
        return s.substring(a, b);
    }

    private static boolean hasLetter(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (Character.isLetter(s.charAt(i))) return true;
        }
        return false;
    }

    private static int lettersAndDigitsLength(String s) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) {
            if (Character.isLetterOrDigit(s.charAt(i))) n++;
        }
        return n;
    }

    static boolean isPhone(String raw) {
        String stripped = raw.replaceAll("[\\s+()\\-.]", "");
        return stripped.length() >= MIN_PHONE_DIGITS && stripped.chars().allMatch(c -> c >= '0' && c <= '9');
    }

    /** Substring match that refuses to fire inside a longer word ("ria" in "maria"). */
    static boolean containsWord(String text, String word) {
        int from = 0;
        while (true) {
            int i = text.indexOf(word, from);
            if (i < 0) return false;
            int end = i + word.length();
            boolean leftOk = i == 0 || !isWordChar(text.charAt(i - 1));
            boolean rightOk = end == text.length() || !isWordChar(text.charAt(end));
            if (leftOk && rightOk) return true;
            from = i + 1;
        }
    }

    private static boolean isWordChar(char c) {
        return Character.isLetterOrDigit(c) || c == '_';
    }
}
