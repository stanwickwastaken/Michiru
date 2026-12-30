# Michiru

<p align="center">
<img src="docs/screenshots/banner.jpg" width="100%" alt="Michiru">
</p>

An Android app to learn Japanese: vocabulary and kanji reviews, kana practice, grammar lessons, stories to read and sentences to write. Free, with no account and no ads.

- Android 7.0 or later.
- Download the APK from the [Releases](../../releases) page.
- News and updates: [subscribe to the newsletter](https://stanwickpadidly.substack.com).

## Screenshots

<picture>
<source media="(max-width: 767px)" srcset="docs/screenshots/row1_2.webp">
<img src="docs/screenshots/row1_4.webp" width="100%" alt="Main menu, kana selection, vocabulary levels and vocabulary review">
</picture>

<picture>
<source media="(max-width: 767px)" srcset="docs/screenshots/row2_2.webp">
<img src="docs/screenshots/row2_4.webp" width="100%" alt="Word meaning in a story, sentence analysis, grammar lesson and look-alike kanji">
</picture>

<picture>
<source media="(max-width: 767px)" srcset="docs/screenshots/row3_2.webp">
<img src="docs/screenshots/row3_4.webp" width="100%" alt="Grammar practice, expression, sentence writing and story writing">
</picture>

<picture>
<source media="(max-width: 767px)" srcset="docs/screenshots/row4_2.webp">
<img src="docs/screenshots/row4_4.webp" width="100%" alt="Story library, cram, statistics and music track editor">
</picture>

## Build

Open the folder in Android Studio, or run `./gradlew :app:assembleGithubRelease` (GitHub version, which looks for new releases; `assemblePlayRelease` builds without that). The music speed and pitch library is already built in `app/src/main/jniLibs`; `tools/build_stretch.sh` rebuilds it with the Android NDK.

## License

GPL v3 or later, with additional terms: see [NOTICE.md](NOTICE.md). Content sources are listed in [SOURCES.md](SOURCES.md), and the [privacy policy](PRIVACY.md) is here.

Support the author: https://ko-fi.com/stanwickpadidly
