# Michiru

<p align="center">
<img src="docs/screenshots/banner.jpg" width="100%" alt="Michiru">
</p>

An Android app to learn Japanese: vocabulary and kanji reviews, kana practice, grammar lessons, stories to read and sentences to write. Free, with no account and no ads.

- Android 7.0 or later.
- Download the APK from the [Releases](../../releases) page.
- News and updates: [subscribe to the newsletter](https://stanwickpadidly.substack.com).

## Help bring Michiru to Google Play

Before Michiru can appear on Google Play, Google requires at least 12 testers to stay in a closed test for 14 days in a row. If you have an Android phone, you can help in a few minutes:

1. [Join the tester group](https://groups.google.com/g/michiru-testers) with the Google account you use on the Play Store.
2. [Accept the test invitation](https://play.google.com/apps/testing/com.stanwickpadidly.michiru) with the same account.
3. [Install Michiru from Google Play](https://play.google.com/store/apps/details?id=com.stanwickpadidly.michiru). If it says "Item not found", try again later.

Then stay in the test for at least 14 days and use the app when you like. Feedback is very welcome.

If you already have the app from GitHub, first save your data to a file (in the app's settings), uninstall it, install it from Google Play and load your file.

## Screenshots

<picture>
<source media="(max-width: 767px)" srcset="docs/screenshots/row1_2.webp">
<img src="docs/screenshots/row1_4.webp" width="100%" alt="Main menu, kana practice, vocabulary levels and vocabulary review">
</picture>

<picture>
<source media="(max-width: 767px)" srcset="docs/screenshots/row2_2.webp">
<img src="docs/screenshots/row2_4.webp" width="100%" alt="Grammar lesson, sentence writing, story library and word meaning in a story">
</picture>

<picture>
<source media="(max-width: 767px)" srcset="docs/screenshots/row3_2.webp">
<img src="docs/screenshots/row3_4.webp" width="100%" alt="Similar kanji, cram, statistics and music track editor">
</picture>

## Build

Open the folder in Android Studio, or run `./gradlew :app:assembleGithubRelease` (GitHub version, which looks for new releases; `assemblePlayRelease` builds without that). The music speed and pitch library is already built in `app/src/main/jniLibs`; `tools/build_stretch.sh` rebuilds it with the Android NDK.

## License

GPL v3 or later, with additional terms: see [NOTICE.md](NOTICE.md). Content sources are listed in [SOURCES.md](SOURCES.md), and the [privacy policy](PRIVACY.md) is here.

Support the author: https://ko-fi.com/stanwickpadidly
