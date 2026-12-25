# Michiru

An Android app to learn Japanese: vocabulary and kanji reviews, kana practice, grammar lessons, stories to read and sentences to write. Free, with no account and no ads.

- Android 7.0 or later.
- Download the APK from the [Releases](../../releases) page.
- News and updates: [subscribe to the newsletter](https://stanwickpadidly.substack.com).
- The GitHub version and a store version are signed with different keys, so one cannot update the other. To move from one to the other, save your data to a file in the settings, then load it in the new one.

## Build

Open the folder in Android Studio, or run `./gradlew :app:assembleGithubRelease` (GitHub version, which looks for new releases; `assemblePlayRelease` builds without that). The music speed and pitch library is already built in `app/src/main/jniLibs`; `tools/build_stretch.sh` rebuilds it with the Android NDK.

## License

GPL v3 or later, with additional terms: see [NOTICE.md](NOTICE.md). Content sources are listed in [SOURCES.md](SOURCES.md), and the [privacy policy](PRIVACY.md) is here.

Support the author: https://ko-fi.com/stanwickpadidly
