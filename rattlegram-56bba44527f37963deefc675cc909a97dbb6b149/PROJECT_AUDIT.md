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

A fresh build could not be run here. This environment has Java 21 but no installed Gradle executable, Android SDK/platform tools, or cached Gradle wrapper distribution. The project wrapper requires downloading Gradle 8.13 from `services.gradle.org`; the download probe failed because DNS/network access is unavailable (`Could not resolve host`). Therefore no fresh APK build or device test is claimed.

## GitHub publication status

The GitHub repository `LegitByDefault/RELAY` was verified as public with push permission, but its default branch was previously observed to contain only the initial README. The available GitHub connector can create Git blobs/trees/commits, but its tools do not accept a local container file path or provide a bulk archive upload endpoint. This environment therefore has not published the source archive to GitHub. No claim of successful publication should be made until the repository contents are independently checked.

## Next engineering steps

1. Establish a reproducible Android build environment with Gradle 8.13, Android SDK 36, NDK 28.2.13676358, and CMake 3.22.1.
2. Build and install the current baseline; test transmit/receive between two devices and the audio repeater behavior.
3. Define and implement the missing application requirements as separate, testable features. Do not describe planned features as implemented.
4. Publish the complete source tree to `LegitByDefault/RELAY` and verify the committed tree and default branch.
