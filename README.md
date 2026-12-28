<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/logo-dark.svg">
    <img src="docs/logo-light.svg" alt="Vyoo" height="90">
  </picture>
</p>

Vyoo is a native Android and Android TV client for [Kyoo](https://github.com/zoriya/Kyoo), the
self-hosted media server. Stream your library or download it to watch offline, with styled ASS
subtitles. It needs Android 9 or later and Kyoo 5.5 or later.

There is also [Vyoo for Linux](https://github.com/valonsodev/vyoo-desktop).

| | | |
| --- | --- | --- |
| ![Home](fastlane/metadata/android/en-US/images/phoneScreenshots/1.jpg) | ![Library](fastlane/metadata/android/en-US/images/phoneScreenshots/2.jpg) | ![Series page](fastlane/metadata/android/en-US/images/phoneScreenshots/3.jpg) |

![Android TV](fastlane/metadata/android/en-US/images/tvScreenshots/1.jpg)

## Install

Download the APK for your device from the
[latest release](https://github.com/valonsodev/vyoo-mobile/releases/latest). Most phones and newer
TVs use `arm64-v8a`; many Android TV sticks use `armeabi-v7a`.

## Build

You need JDK 21 and the Android SDK, with `ANDROID_HOME` set.

```sh
git clone https://github.com/valonsodev/vyoo-mobile
cd vyoo-mobile
./gradlew :app:assembleDebug
```

The APKs, one per processor type, are in `app/build/outputs/apk/debug`. Most phones use
`arm64-v8a`.

## License

[GPL-3.0](LICENSE). The screenshots show [Blender Studio](https://studio.blender.org/films/) films, licensed
[CC BY](https://creativecommons.org/licenses/by/4.0/).
