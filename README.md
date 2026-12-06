# Hold On (installs as "Steady")

From version 1.2 the app installs as **Steady** (`com.holdon.steady`), separate from the first build,
so it can be installed without uninstalling the original Hold On.

An Android app that keeps you out of one person's WhatsApp chat, Instagram profile,
Instagram DMs and search until they text you first. Nothing is blocked on their side,
nobody is notified, and the app has no internet permission, so nothing leaves your phone.

## How it works

- **Locked** (the default once you turn it on): if their name, number or username shows up
  in a chat header, profile header, search box, "To:" field or browser address bar, the app
  backs you out and shows a "Not now" screen with a box to write what you wanted to say.
- **Hidden from lists**: while locked, a blank "Hidden" box covers every row where they appear in
  WhatsApp and Instagram (chat list, DM inbox, forward and share lists, calls, stories, search results)
  and swallows taps, so you can't open or send to them from there. Their messages in shared groups are
  covered too. Nothing is deleted.
- **Unlocks by itself** the moment a WhatsApp or Instagram notification from them arrives
  (DMs and calls; group messages, likes and story posts don't count). It stays unlocked for
  6, 12 or 24 hours (your choice) and every new message from them extends it.
- **Switching it off takes 1, 6 or 24 hours** (your choice, set before turning it on). While it's on,
  the app also backs you out of its own Uninstall, Force stop and Accessibility screens.
- **"They texted me, but it's still locked"**: if their message came in while WhatsApp was
  open, there may be no notification to catch. This button unlocks after a 15 minute wait, for 2 hours.

## Build the APK

**Option A: GitHub builds it for you (no Android Studio).**
Push this folder to a private GitHub repo. The included workflow
(`.github/workflows/build.yml`) runs the tests, builds the APK and publishes it under **Releases**
on the repo page, where `HoldOn.apk` downloads straight to your phone.

```
git init && git add . && git commit -m "Hold On"
gh repo create holdon --private --source=. --push
```

**Option B: Android Studio.** File > Open > this folder, let Gradle sync, plug in your phone with
USB debugging on, press Run. If Studio offers an Android Gradle Plugin upgrade, accept it.

## Install and set up on the phone

In India and some other countries, Play Protect blocks sideloaded apps that ask for Accessibility or
notification access. Turn off Play Store > profile > Play Protect > gear > Scan apps with Play Protect,
install, then turn it back on. Builds are signed with the committed `app/debug.keystore`, so later
builds install over earlier ones.

1. Download `HoldOn.apk` to the phone and open it. Allow "Install unknown apps" for your file manager
   when asked. If Play Protect warns, choose **Install anyway** (it's your own unsigned build).
2. Open **Hold On** and tap **Open** next to Accessibility, then turn on **Hold On**.
   On Android 13 and newer it will probably be greyed out as a "Restricted setting". Go back to Hold On,
   tap **App info**, tap the three dots at the top right, choose **Allow restricted settings**, then
   try Accessibility again.
3. Tap **Open** next to Notification access and turn on **Hold On**.
4. Under **Who**, add every way they show up, one per line:
   - their name exactly as WhatsApp shows it
   - their WhatsApp number with country code (needed if you've deleted the contact)
   - their Instagram username
   - their Instagram display name
5. Pick your rules and tap **Turn protection on**.
6. Settings > Apps > Hold On > Battery: set it to **Unrestricted** so the phone doesn't kill it.
   On Xiaomi, Oppo, Vivo and Realme, also turn on **Autostart** for it.
7. Don't use WhatsApp Chat Lock on their chat: it hides their name from Hold On and from notifications,
   so the app can neither see the chat nor notice when they text.
8. Keep notifications on for their chat in WhatsApp and Instagram, or the unlock can't see their message.
9. If you still follow them on Instagram, mute their posts and stories. Otherwise their name passing
   the top of your feed or their story bubble will trigger it too.

## Limits, honestly

- Android only. iPhones don't let apps read the screen like this.
- It's a strong speed bump, not a vault: safe mode, a computer with ADB, WhatsApp Web or a second
  phone all get around it. It's built to outlast a 3am urge, not to imprison you.
- WhatsApp and Instagram change their layouts. If something slips through or a normal screen gets
  blocked, the matching is in `GuardService.findPerson` and `core/Matcher.java`.

## Tests

`./gradlew testDebugUnitTest` runs the unit tests for the matching and lock rules
(`app/src/test/java/com/holdon/app/core`).
