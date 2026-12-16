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


## RELAY feature completion scope — 2026-12-15

This roadmap is for RELAY only. Do not mix in requirements from Lodestar or any optical/camera-based application.

### Existing foundation (verified in source)
- COFDM audio-text transmit and receive using the existing native modem.
- Callsign metadata and ping.
- Local message history and TXT export.
- Configurable audio sample rate, channel selection, and audio source.
- Spectrum and spectrogram display.
- Parrot Mode with configurable delay and duplicate debounce.
- Existing app icon artwork must be preserved exactly; do not substitute or redraw it.

### Confirmed requested additions
1. Incoming-message notification sound and vibration, with user-configurable enable/disable and behavior.
2. Conversations grouped by sender callsign, with timestamps.
3. Delivery/receipt confirmation.
4. GPS action that inserts editable coordinates into the message composer; never transmit location without the user choosing to insert/send it.
5. Editable predefined/quick-response messages.
6. Configurable notification display and retention.
7. CW/Morse station identification with persistent settings for callsign, speed, tone, interval, automatic/manual mode, and a visible countdown to the next automatic ID.
8. CW decoder that detects and displays decoded Morse text/callsigns.
9. Expanded Parrot/repeater controls: delay, hop limit, expiry, duplicate suppression, filtering, queue management, and CW ID scheduling.
10. VOX-triggered audio recording.
11. Voice-to-text/transcription.
12. Configurable code-phrase reactions (sound, vibration, flashlight, notification, recording, or configured action), with explicit user control over each action.
13. Radio-focused black-screen interface with Receive/Transmit controls, configurable displayed/retained notifications, and auto-dimming.

### Explicitly deferred
- Message envelope/protocol redesign.
- Audio diagnostics.
Do not silently reintroduce these deferred items.

### Dependencies and engineering cautions
- The current modem payload is a legacy fixed-size text payload. Do not claim end-to-end delivery receipts unless a compatible acknowledgement mechanism is implemented and verified between two RELAY devices. Keep any protocol extension backward-compatible; if that cannot be achieved without the deferred envelope redesign, mark delivery confirmation as blocked rather than faking a receipt.
- GPS coordinates must be inserted only on explicit user action. Request location permission only when the GPS insertion feature is used; allow manual editing and manual coordinate entry.
- Android microphone recording is already central to the modem. VOX recording and transcription must not interrupt active modem receive/transmit audio or corrupt decoder operation.
- Flashlight and notification actions require runtime/platform permission handling where applicable and must be individually configurable.
- CW ID scheduling must be persistent, visibly count down, and avoid interrupting an active modem transmission or receive operation.
- Verify repeater hop/expiry/queue behavior with duplicate and loop tests; do not rely on a single-device UI check.
- Preserve the existing app ID, modem implementation, settings, history, and supplied icon artwork unless a specific migration is required and documented.

### Delivery standard
Implement in small source-controlled stages. Each stage must include updated source, tests or explicit test gaps, a successful GitHub Actions Android build, and an APK artifact with a descriptive filename. Do not call an APK device-tested unless it has actually been installed and exercised on hardware. The app has no connected device available in the development environment.

### Suggested implementation order
1. Message model/conversation grouping, timestamps, quick replies, notification preferences and sound/vibration.
2. GPS coordinate insertion and permission flow.
3. Parrot safety controls (hop limit, expiry, filters, queue) with loop tests.
4. CW ID settings/scheduler/countdown and manual ID.
5. CW decoder and decoded-message display.
6. VOX recording and transcription, with audio-session arbitration.
7. Code-phrase action engine and radio-focused screen/auto-dim.
8. Revisit delivery receipts only after a compatible modem-level acknowledgement design is proven without violating the deferred envelope constraint.
