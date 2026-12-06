package com.holdon.app;

import android.content.Context;
import android.content.SharedPreferences;

import com.holdon.app.core.LockState;
import com.holdon.app.core.PausePhrase;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Everything is stored on the phone only. Nothing leaves the device. */
public final class Prefs implements LockState.Store {

    private static final String FILE = "holdon";
    private static final String K_KEYWORDS = "keywords";
    private static final String K_DRAFTS = "drafts";
    private static final String K_LAST_UNLOCK = "last_unlock_source";
    private static final String K_PAUSE_PHRASE = "pause_phrase";

    private final SharedPreferences sp;

    public Prefs(Context context) {
        sp = context.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    public LockState lock() {
        return new LockState(this);
    }

    // ---- LockState.Store ----

    @Override public long getLong(String key, long def) { return sp.getLong(key, def); }
    @Override public void putLong(String key, long value) { sp.edit().putLong(key, value).apply(); }
    @Override public boolean getBoolean(String key, boolean def) { return sp.getBoolean(key, def); }
    @Override public void putBoolean(String key, boolean value) { sp.edit().putBoolean(key, value).apply(); }

    // ---- keywords ----

    public String getKeywordsText() {
        return sp.getString(K_KEYWORDS, "");
    }

    public void setKeywordsText(String text) {
        sp.edit().putString(K_KEYWORDS, text == null ? "" : text.trim()).apply();
    }

    public List<String> getKeywords() {
        List<String> out = new ArrayList<>();
        for (String line : getKeywordsText().split("\n")) {
            String t = line.trim();
            if (!t.isEmpty()) out.add(t);
        }
        return out;
    }

    // ---- pause to pay ----

    public String getPausePhrase() {
        String p = sp.getString(K_PAUSE_PHRASE, "");
        return PausePhrase.normalize(p).isEmpty() ? PausePhrase.DEFAULT : p;
    }

    /** A blank phrase falls back to the default, so pausing never becomes free. */
    public void setPausePhrase(String phrase) {
        sp.edit().putString(K_PAUSE_PHRASE, phrase == null ? "" : phrase.trim()).apply();
    }

    // ---- what unlocked it last ----

    public void setLastUnlockSource(String source) {
        sp.edit().putString(K_LAST_UNLOCK, source).apply();
    }

    public String getLastUnlockSource() {
        return sp.getString(K_LAST_UNLOCK, "");
    }

    // ---- drafts: things written instead of sent ----

    public void addDraft(long time, String text) {
        try {
            JSONArray arr = new JSONArray(sp.getString(K_DRAFTS, "[]"));
            JSONObject o = new JSONObject();
            o.put("t", time);
            o.put("s", text);
            arr.put(o);
            sp.edit().putString(K_DRAFTS, arr.toString()).apply();
        } catch (JSONException ignored) {
            // Corrupt store: start fresh rather than crash.
            sp.edit().putString(K_DRAFTS, "[]").apply();
        }
    }

    /** Newest first. Each entry is {time, text}. */
    public List<Object[]> getDrafts() {
        List<Object[]> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(sp.getString(K_DRAFTS, "[]"));
            for (int i = arr.length() - 1; i >= 0; i--) {
                JSONObject o = arr.getJSONObject(i);
                out.add(new Object[]{o.getLong("t"), o.getString("s")});
            }
        } catch (JSONException ignored) {
            // Return whatever parsed.
        }
        return out;
    }

    public void clearDrafts() {
        sp.edit().putString(K_DRAFTS, "[]").apply();
    }
}
