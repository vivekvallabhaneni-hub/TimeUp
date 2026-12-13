# Google Play submission notes (version 1.0.0, versionCode 5)

Package name: `com.vivek.reclaim` (cannot be changed after publishing)
Upload file: `play/Reclaim-1.0.0.aab` (not committed; rebuild with `gradlew :app:bundleRelease`)
Icon: `play/icon-512.png`

Google changes these forms and rules often. Check each answer against what Play Console asks.

## Store listing

**App name:** Reclaim: daily app limit

**Short description (80 characters max):**
One daily limit for distracting apps, focus sessions, and something to read.

**Full description:**
Reclaim helps you take your time back from social media.

• One daily limit: pick the apps that pull you in and give them a shared time budget.
• A kind heads-up shortly before your time runs out.
• When time is up, a calm breathing pause and articles picked from your interests.
• Focus sessions: choose a date and time, and other apps stay closed while you study or work. Calls, Settings and the apps you allow stay open.
• Optional: silence notifications during a focus session.
• Your limit can be changed once every 30 days.

No account, no ads, no analytics. What you set up stays on your phone.

Reclaim uses the Accessibility service to see which app has just opened, so it can cover the apps you chose. It does not read your screen, messages or anything you type.

**Category:** Productivity

**Ready:** feature graphic `play/feature-graphic.png`, screenshots in `play/screenshots/`.

**Still needed from you:** a support email address and the demo video.

## Privacy policy URL

`docs/privacy-play.html` is written for this version. It must be online before you submit (for example
`https://reclaim-android.vercel.app/privacy-play.html`). The current `privacy.html` describes the website
version, which behaves differently.

## Data safety

- Does the app collect or share user data? **No.** Everything stays on the device.
- The app downloads public article feeds; those websites see the phone's IP address, as with any web page.

## Permission declarations (suggested wording)

**Accessibility service** (not declared as an accessibility tool):
Reclaim is a digital wellbeing app. The service receives window-change events to learn which app is in front,
so it can cover apps the user chose once their self-set daily limit is used up, or during a focus session the
user scheduled. It does not retrieve window content. It does not stop the user from turning off or
uninstalling anything. A disclosure and consent screen is shown before the user is sent to enable it.

**Usage access:** adds up the time spent in the chosen apps to apply the daily limit.

**Display over other apps:** optional backup that covers a chosen app when the accessibility service is not running.

**Foreground service (special use):** keeps the user's own app limit and focus sessions enforced, with a visible notification.

**Do Not Disturb access:** optional; silences notifications during a focus session and restores the previous setting.

## Demo video for the Accessibility declaration

Show: opening Reclaim, the consent screen, turning the service on, a chosen app being covered, and turning
the service off again in Settings.

## Testing and release

1. Create the app, upload the `.aab` to an internal test first and install it from Play on a real phone.
2. New personal accounts: run the closed test Play Console asks for (currently 12 testers for 14 days), then apply for production.

The website APK and the Play version are signed differently if Play manages the signing key, so someone with
the website version must uninstall it before installing from Play.
