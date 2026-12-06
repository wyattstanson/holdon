package com.holdon.app;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** Package names the app watches. Keep in sync with res/xml/guard_config.xml. */
final class Apps {

    static final Set<String> MESSAGING = new HashSet<>(Arrays.asList(
            "com.whatsapp",
            "com.whatsapp.w4b",
            "com.instagram.android",
            "com.instagram.lite"));

    static final Set<String> BROWSERS = new HashSet<>(Arrays.asList(
            "com.android.chrome",
            "com.chrome.beta",
            "com.brave.browser",
            "org.mozilla.firefox",
            "com.sec.android.app.sbrowser",
            "com.microsoft.emmx",
            "com.opera.browser",
            "com.opera.mini.native",
            "com.duckduckgo.mobile.android",
            "com.mi.globalbrowser",
            "com.heytap.browser"));

    /** Screens where the app could be switched off or uninstalled. */
    static final Set<String> SYSTEM_GUARDED = new HashSet<>(Arrays.asList(
            "com.android.settings",
            "com.samsung.accessibility",
            "com.google.android.packageinstaller",
            "com.android.packageinstaller",
            "com.miui.securitycenter",
            "com.coloros.safecenter",
            "com.oplus.safecenter"));

    static boolean isInstagram(String pkg) {
        return pkg != null && pkg.startsWith("com.instagram");
    }

    private Apps() {}
}
