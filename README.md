# TimeUp

**Reclaim** is an Android app that helps you take your time back from social media.

You choose the apps that steal your time and set **one combined daily limit** for all of them. When the limit is used up, opening any of those apps shows a calm reading screen with articles picked from your interests, instead of the app. The limit can only be changed **once every 30 days**, so a weak moment can't undo your goal.

**Everything stays on your phone.** No account, no analytics, no server. Articles are fetched from public RSS feeds.

## What is in this repo

| Folder | What it is |
|---|---|
| [`Reclaim/`](Reclaim) | The Android app (Kotlin, Jetpack Compose, Material 3) |
| [`designs/`](designs) | Screen designs and the app icon exported from Google Stitch |
| [`docs/`](docs) | The beta download website (hosted on Vercel) and the [privacy policy](docs/privacy.html) |

## Build it

You need the Android SDK (Android Studio installs it) and JDK 17 or newer.

```
cd Reclaim
.\gradlew.bat :app:assembleDebug        # Windows
./gradlew :app:assembleDebug            # macOS / Linux
```

The APK appears in `Reclaim/app/build/outputs/apk/debug/`. Run the unit tests with `gradlew :app:testDebugUnitTest`.

## Supported Android versions

Android 7.0 (API 24) up to Android 17. Built for Android 16 (API 36).

Android 7.0 is the lowest the current libraries allow. Android 6 and older would need older, riskier versions of the app's core libraries, so they are not supported.

## Permissions

Reclaim asks for two special permissions, and explains why on screen before you grant them:

- **Usage Access**, to add up how long you spend in the apps you chose.
- **Accessibility Service**, to notice when one of those apps opens. It reads only the app's package name, never your screen, messages or text. It also looks at the title of the phone's Settings screens, so it can close the Accessibility and App info pages once your limit is used up.

**Locked on for the day.** Once the day's limit is used up, Reclaim closes the Accessibility and App info pages in Settings until midnight, so blocking cannot be switched off in a weak moment. There is no setting to turn this off; the only way out is uninstalling Reclaim. It is a strong nudge, not an unbreakable lock: Android's quick-settings tile, uninstalling from the launcher, and safe mode are outside Reclaim's reach. Banking apps may refuse to open while it holds.

**Keeping blocking on.** Android switches an app's accessibility service **off** if the app is force-stopped. On vivo, iQOO, Xiaomi and Oppo phones, swiping Reclaim away from recent apps or using "clear all" counts as a force-stop. Lock Reclaim in the recent-apps screen so it is skipped. If blocking is ever off, the Home screen shows a "Blocking is off" warning with a button to turn it back on.

**Focus sessions.** In Settings you can schedule a session: pick a date, a start time and an end time (or tap "Start now for 1 hour"). While it runs, every app is closed except calls, the home screen, Reclaim and any apps you allowed for that session. Settings is closed too. A running session cannot be stopped, shortened or removed, and changing the phone's date or time does not end it (the phone's uptime clock is used until it restarts). Sessions last 5 minutes to 12 hours. Banking apps are closed unless you allow them.

**Silence notifications (optional).** During a focus session Reclaim can turn notification banners and sounds down, and puts your own Do Not Disturb settings back afterwards. Calls still ring. This needs Do Not Disturb access, which you grant once on the Focus sessions screen. Reclaim never reads your notifications.

**Backup blocker (optional).** With "Display over other apps" allowed, the daily limit and focus sessions keep working while the Accessibility service is off or not running. It reads the usage log once a second, so it is slightly slower. If the phone force-stops Reclaim, nothing can run until Reclaim is opened again. To reduce that, Reclaim shows a permanent "Reclaim is on" notification and can ask to be left out of battery restrictions.

**Keep Reclaim running.** Settings has a guide for vivo/iQOO, Xiaomi/Redmi/POCO, Samsung, Oppo/Realme/OnePlus, Huawei/Honor and other phones, showing which battery and auto-start switches to change so the phone does not stop Reclaim in the background.

## Roadmap: test first, then the Play Store

Reclaim is **free**. There is no payment and no account, and it keeps no data off your phone. The plan for releasing it:

1. **Beta download (live): [reclaim-android.vercel.app](https://reclaim-android.vercel.app).** A simple website with a **Download** button offers the Android app file (`.apk`). Open it **on an Android phone** to install, try it, and send feedback. On a computer or an iPhone the page explains that Reclaim is Android-only.
2. **Improve it.** Feedback from testers decides what gets fixed or changed.
3. **Google Play Store (planned).** Once the beta has settled, the app will be published on Google Play.

Right now it is a **beta**: available from the website above, and not yet on the Play Store.

### What to expect when you install the beta

Because the beta is installed from a website and not from the Play Store, Android will ask for a few extra steps:

- Allow your browser to **install unknown apps**. Play Protect may show an "unknown developer" warning, so choose "Install anyway".
- On Android 13 and newer, the accessibility switch may be greyed out. Open **App info for Reclaim**, tap the **⋮** menu, choose **Allow restricted settings**, then turn on Reclaim in Accessibility settings.

The Play Store version will not need these steps.
