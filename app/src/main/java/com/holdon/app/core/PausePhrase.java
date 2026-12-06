package com.holdon.app.core;

import java.text.Normalizer;
import java.util.Locale;

/**
 * The sentence you type to pause Steady for a payment. Case, punctuation and extra
 * spaces don't matter; every word does.
 */
public final class PausePhrase {

    public static final String DEFAULT = "main sirf paise de raha hun, usse message nahi karunga";

    private PausePhrase() {}

    public static boolean matches(String expected, String typed) {
        String e = normalize(expected);
        return !e.isEmpty() && e.equals(normalize(typed));
    }

    /** Lower case, letters and digits only, single spaces between words. */
    public static String normalize(String s) {
        if (s == null) return "";
        String n = Normalizer.normalize(s, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
        StringBuilder b = new StringBuilder();
        boolean gap = false;
        for (int i = 0; i < n.length(); ) {
            int cp = n.codePointAt(i);
            i += Character.charCount(cp);
            int type = Character.getType(cp);
            boolean keep = Character.isLetterOrDigit(cp)
                    || type == Character.NON_SPACING_MARK || type == Character.COMBINING_SPACING_MARK;
            if (keep) {
                if (gap && b.length() > 0) b.append(' ');
                b.appendCodePoint(cp);
                gap = false;
            } else {
                gap = true;
            }
        }
        return b.toString();
    }
}
