# RELAY project audit — 2026-12-15

## What this source tree contains

This is an Android application derived from the Rattlegram audio modem project. The Android package namespace and application ID are `com.legitbydefault.relay`; the Gradle configuration declares version `1.18` (version code `19`), min SDK 21, target/compile SDK 36, Android Gradle Plugin 8.13.1, Gradle wrapper 8.13, and NDK 28.2.13676358.

The Java activity and native C++ modem implement audio-based UTF-8 text transmission and reception, call-sign metadata, ping, message history/export, configurable audio sample rates and channels, spectrum/spectrogram display, and a receive-and-repeat mode labelled “Parrot Mode” with delay and duplicate suppression.

## Features not found in this source tree

A source scan found no implementation of GPS/location exchange, CW/Morse ID, delivery acknowledgements, a contact/address book, dispatch/SAR workflows, or a networked relay/mesh transport. These are not hidden behind the existing Parrot Mode setting: that mode repeats a decoded message over the audio modem.

## Existing APK check

`RELAY-debug.apk` passed ZIP integrity validation. It contains `librelay.so` for arm64-v8a, armeabi-v7a, x86, and x86_64. DEX files contain the RELAY application namespace. SHA-256: `2b6837f136fd1e34a24e5702966746d26bc0b6733262a109c4f104beba0aeebc`.

This is an archive/content check, not an install or runtime test. No connected Android device/emulator is available in this environment.

## Build status

A fresh build has not yet been verified. The local environment lacks an installed Android SDK and Gradle distribution, and its attempt to download Gradle 8.13 failed because DNS/network access was unavailable. A GitHub Actions workflow, `.github/workflows/android-build.yml`, has been committed to build a debug APK using Java 17, Android SDK 36, NDK 28.2.13676358, and CMake 3.22.1. As of this audit update, no run or fresh APK artifact from that workflow has been verified. The existing APK archive check above is not a substitute for a fresh build or device test.

## GitHub publication status

The source archive `RELAY-Android-Studio-Source.zip` was uploaded to the public repository `LegitByDefault/RELAY`. GitHub Actions run [49672106078](https://github.com/LegitByDefault/RELAY/actions/runs/49672106078) completed successfully and extracted the project into `rattlegram-56bba44527f37963deefc675cc909a97dbb6b149/`. The extracted project tree is present on the default branch and includes the Gradle wrapper, app module, native sources, and project configuration.

The Android debug-build workflow is committed at [android-build.yml](https://github.com/LegitByDefault/RELAY/blob/main/.github/workflows/android-build.yml). Its execution and APK artifact remain unverified.

## Next engineering steps

1. Run the GitHub Actions Android debug-build workflow and inspect the build result and APK artifact.
2. Install the resulting APK on two Android devices; test transmit/receive, audio routing, and Parrot Mode behavior.
3. Define and implement the missing application requirements as separate, testable features. Do not describe planned features as implemented.
4. Add automated tests for protocol framing, message parsing, duplicate suppression, and modem edge cases where practical.
