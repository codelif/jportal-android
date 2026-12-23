# JPortal for Android

The JIIT webportal, as an app. A native Kotlin and Jetpack Compose remake of [JPortal](https://github.com/codeblech/jportal), rebuilt after the portal moved students to Google sign-in.

Unofficial. Not affiliated with or endorsed by JIIT.

## What's in it

<p align="center">
  <img src="app/src/test/screenshots/attendance_light.png" width="160">
  <img src="app/src/test/screenshots/subject_light.png" width="160">
  <img src="app/src/test/screenshots/academics_dark.png" width="160">
  <img src="app/src/test/screenshots/exams_dark.png" width="160">
  <img src="app/src/test/screenshots/planner_light.png" width="160">
</p>

- attendance, counted class by class
- how many classes you can skip, or need to attend (the actual reason you are here)
- exam schedule with rooms, seats and a countdown (nobody asked for the countdown)
- your week's classes on a timeline that follows your scroll, the [jpoop-planner](https://github.com/codelif/jpoop-planner) way (now you know which room you're late to)
- SGPA, CGPA, grade cards and marks (viewer discretion advised)
- a CGPA what-if for the semesters to come (hope is free)
- works offline (unlike the portal, which barely works online)

## Install

[<img src="https://fdroid.gitlab.io/artwork/badge/get-it-on.png" alt="Get it on F-Droid" height="80">](https://f-droid.org/packages/in.codelif.jportal.android/)
[<img src="https://play.google.com/intl/en_us/badges/static/images/badges/en_badge_web_generic.png" alt="Get it on Google Play" height="80">](https://play.google.com/store/apps/details?id=in.codelif.jportal.android)
[<img src="https://raw.githubusercontent.com/ImranR98/Obtainium/main/assets/graphics/badge_obtainium.png" alt="Get it on Obtainium" height="80">](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/codelif/jportal-android)
[<img src="https://raw.githubusercontent.com/rubenpgrady/get-it-on-github/refs/heads/main/get-it-on-github.png" alt="Get it on GitHub" height="80">](https://github.com/codelif/jportal-android/releases/latest)

Every release is built by CI from a signed tag, and the APK ships with a SHA-256 checksum.

## Building

Needs JDK 21 or newer and the Android SDK (compileSdk 37).

```sh
git clone --recurse-submodules https://github.com/codelif/jportal-android
cd jportal-android
./gradlew :app:assembleGithubDebug
```

This checkout builds the sibling `../ktjiit` directory as an included build, so local library changes are included in the APK. To use the pinned submodule instead, pass `-PktjiitDir=ktjiit`.

With USB debugging enabled and the phone connected and authorized:

```sh
./gradlew :app:assembleGithubDebug
adb devices
adb install -r app/build/outputs/apk/github/debug/app-github-debug.apk
```

The debug app installs alongside the released app. Sign in, then open Academics → Overview → Semesters to view available grades, including partial cards.

There are two flavors: `github` (can check GitHub for updates, once that is switched on in settings) and `play` (can't). F-Droid ships the `github` one.

## Contributing

Fixes are welcome, features too (talk to me first, in an issue). The ground rules, including the one on AI, are in [CONTRIBUTING.md](CONTRIBUTING.md).

## Privacy

Your portal session is sealed with an Android Keystore key and never leaves the phone except to talk to the portal. No analytics and no crash reporting. The "copy debug report" button under About is the only diagnostics, and it strips tokens, names and ids. The full policy is in [PRIVACY.md](PRIVACY.md).

## Credits

Big 🍆 Energy lives on in [Yash Malik](https://github.com/codeblech): [JPortal](https://github.com/codeblech/jportal) gave this app its design and its spirit, and its hand-drawn icon lives on as the YR Special in settings. Protocol groundwork from [jsjiit](https://github.com/codeblech/jsjiit) and [pyjiit](https://github.com/codelif/pyjiit). The planner's timeline comes from [jpoop-planner](https://github.com/codelif/jpoop-planner), its timetables from [jiit-planner-cdn](https://github.com/codelif/jiit-planner-cdn), and [foglomon](https://github.com/foglomon) got it started in this app. See NOTICE.

## License

GPL-3.0-only
