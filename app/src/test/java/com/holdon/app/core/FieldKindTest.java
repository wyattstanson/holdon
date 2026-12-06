package com.holdon.app.core;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class FieldKindTest {

    @Test
    public void whatsappComposerIsMessage() {
        assertEquals(FieldKind.MESSAGE, FieldKind.classify("Message", "com.whatsapp:id/entry"));
    }

    @Test
    public void composerIdAloneIsMessage() {
        assertEquals(FieldKind.MESSAGE, FieldKind.classify(null, "com.whatsapp:id/entry"));
        assertEquals(FieldKind.MESSAGE,
                FieldKind.classify(null, "com.instagram.android:id/row_thread_composer_edittext"));
    }

    @Test
    public void instagramComposerHintIsMessage() {
        assertEquals(FieldKind.MESSAGE, FieldKind.classify("Message...", null));
        assertEquals(FieldKind.MESSAGE, FieldKind.classify("Write a message...", null));
        assertEquals(FieldKind.MESSAGE, FieldKind.classify("Add a comment...", null));
    }

    @Test
    public void hindiComposerHintIsMessage() {
        assertEquals(FieldKind.MESSAGE, FieldKind.classify("संदेश", null));
    }

    @Test
    public void searchHintsAreSearch() {
        assertEquals(FieldKind.SEARCH, FieldKind.classify("Search...", null));
        assertEquals(FieldKind.SEARCH, FieldKind.classify("Ask Meta AI or Search", null));
        assertEquals(FieldKind.SEARCH, FieldKind.classify("Search name or number...", null));
        assertEquals(FieldKind.SEARCH, FieldKind.classify("खोजें", null));
    }

    @Test
    public void searchIdIsSearch() {
        assertEquals(FieldKind.SEARCH, FieldKind.classify(null, "com.whatsapp:id/search_input"));
        assertEquals(FieldKind.SEARCH,
                FieldKind.classify("", "com.instagram.android:id/action_bar_search_edit_text"));
    }

    @Test
    public void searchWinsOverMessage() {
        // A search box must never be let through because its hint also says "message".
        assertEquals(FieldKind.SEARCH, FieldKind.classify("Search messages", null));
        assertEquals(FieldKind.SEARCH, FieldKind.classify("Message", "com.x:id/search_box"));
    }

    @Test
    public void unknownWhenNothingToGoOn() {
        assertEquals(FieldKind.UNKNOWN, FieldKind.classify(null, null));
        assertEquals(FieldKind.UNKNOWN, FieldKind.classify("", "com.x:id/edit_text"));
        // "entry" must be the whole id, not part of one.
        assertEquals(FieldKind.UNKNOWN, FieldKind.classify(null, "com.x:id/entry_point"));
    }
}
