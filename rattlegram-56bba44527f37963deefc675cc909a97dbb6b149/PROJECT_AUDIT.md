# RELAY project audit — 2026-12-15

## Verified project baseline

RELAY is an Android audio-text messaging application derived from the Rattlegram audio modem project. The application ID and namespace are `com.legitbydefault.relay`. The current Gradle configuration declares version `1.18` (version code `19`), min SDK 21, target/compile SDK 36, Android Gradle Plugin 8.13.1, Gradle wrapper 8.13, and NDK 28.2.13676358.

The Java activity and native C++ modem implement audio-based UTF-8 text transmission and reception, call-sign metadata, ping, message history/export, configurable audio sample rates and channels, spectrum/spectrogram display, and a receive-and-repeat mode labelled “Parrot Mode” with delay and duplicate suppression.

The current launcher icon is the user's supplied red/white RELAY icon. Preserve it unchanged in future builds.

## Features not found in this source tree

A source scan found no implementation of GPS/location exchange, CW/Morse ID, delivery acknowledgements, a contact/address book, dispatch/SAR workflows, or a networked relay/mesh transport. Parrot Mode repeats a decoded message over the audio modem; it is not a networked mesh relay.

## Current build and APK verification

GitHub Actions build run [49676899469](https://github.com/LegitByDefault/RELAY/actions/runs/49676899469), commit `1128bb26f6c72614bf90a49a0fe8a9e3c62c70fe`, completed successfully. The `RELAY-debug-apk` artifact was downloaded and the APK passed ZIP integrity validation.

APK SHA-256: `34eab3ba9c66399a339a419933a359a806e6ff31c34946175801dce33076bc5d`.

The APK contains `librelay.so` for arm64-v8a, armeabi-v7a, x86, and x86_64. The user installed this build successfully after removing an older RELAY installation that occupied the same package ID. The installation conflict was not evidence of a signing-key mismatch.

Installation is verified by the user. Full runtime behavior, two-device transmit/receive, and Parrot Mode have not yet been independently tested.

## Repository publication

The complete Android source tree is present in the public `LegitByDefault/RELAY` repository on the default branch. The extracted project is under `rattlegram-56bba44527f37963deefc675cc909a97dbb6b149/`.

## Next engineering steps

1. Preserve the modem implementation and supplied red/white launcher icon.
2. Review message presentation and history behavior before changing the UI; keep received messages separated and identifiable by callsign.
3. Add developer diagnostics/system information and a useful exportable diagnostic report without exposing private message content by default.
4. Define each new feature as a separate, testable change. Do not describe planned features as implemented.
5. Arrange two-device tests for transmit/receive and Parrot Mode before making claims about RF/audio performance.
