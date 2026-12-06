package com.holdon.app.core;

import java.util.Locale;

/**
 * What a text box is for, judged from its hint ("Search...", "Message") and its view id.
 * Typing her name in a search box is blocked; typing it in a message to someone else is not.
 */
public enum FieldKind {
    SEARCH, MESSAGE, UNKNOWN;

    private static final String[] SEARCH_WORDS = {"search", "find", "खोज"};
    private static final String[] MESSAGE_WORDS = {
            "message", "reply", "comment", "caption", "write", "संदेश", "मैसेज"
    };

    /**
     * Search wins when both show up, because a missed search box is the costly mistake.
     *
     * @param hint   the box's hint text, available even after you start typing
     * @param viewId the full resource name, such as "com.whatsapp:id/entry"
     */
    public static FieldKind classify(String hint, String viewId) {
        String h = hint == null ? "" : hint.toLowerCase(Locale.ROOT);
        String id = idName(viewId);
        if (containsAny(h, SEARCH_WORDS) || id.contains("search")) return SEARCH;
        if (containsAny(h, MESSAGE_WORDS)) return MESSAGE;
        // WhatsApp's composer is "entry"; Instagram's ids contain "composer".
        if (id.equals("entry") || id.contains("composer") || id.contains("comment")) return MESSAGE;
        return UNKNOWN;
    }

    private static String idName(String viewId) {
        if (viewId == null) return "";
        int slash = viewId.indexOf(":id/");
        String name = slash >= 0 ? viewId.substring(slash + 4) : viewId;
        return name.toLowerCase(Locale.ROOT);
    }

    private static boolean containsAny(String s, String[] words) {
        for (String w : words) {
            if (s.contains(w)) return true;
        }
        return false;
    }
}
