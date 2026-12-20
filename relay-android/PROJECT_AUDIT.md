# RELAY project audit — 2026-12-20

## Scope
This repository is for RELAY only. Preserve the RELAY app identity, native audio modem, user settings, message history, and supplied app icon.

## Current platform and identity
- Application ID: `com.legitbydefault.relay`.
- App version: 1.20 / versionCode 20.
- Minimum Android version: API 23.
- Target SDK: 36.
- Developer string: LegitByDefault.

## Existing foundation
- COFDM audio-text transmit and receive.
- Callsign metadata and ping.
- Local message history and TXT export.
- Configurable audio sample rate, channel selection, and audio source.
- Spectrum and spectrogram display.
- Parrot Mode with configurable delay and duplicate debounce.

## Implemented RELAY additions
1. Editable quick messages. Each non-empty line is a phrase; phrases exceeding 170 UTF-8 bytes are rejected. Selecting a phrase opens the composer and does not transmit automatically.
2. Conversations grouped by sender callsign; selecting a logged message opens it in the composer for editing/reuse.
3. Incoming-message notifications with independently configurable sound and vibration. Android 13+ notification permission is requested through the existing permission flow.
4. GPS action requests location permission only when invoked and inserts editable coordinates into the composer. It does not transmit automatically.
5. Parrot Mode blocked-callsign filter. Callsigns are normalized to uppercase and filtered before retransmission.
6. CW decoder and decoded-text display. CW processing is isolated from the COFDM decoder state and consumes captured audio samples independently. Internal processing resolution is 10 ms. Regression coverage includes noise rejection, O/S, K6GWE from 10–40 WPM, CQ CQ at 20 and 35 WPM, and K6GWE/P at 20 and 35 WPM.
7. Configurable repeater CW ID with automatic ID scheduling, manual ID trigger, visible countdown, and persisted settings.
8. Android 1.20 native modem port: frequency-domain synchronization, improved fading-channel demodulation, updated soft-decision/polar decoding and SIMD implementations, plus the ultrasonic decoder-range control connected through RELAY's JNI bridge.
9. Android output uses AudioTrack.Builder. App ID and RELAY JNI names remain unchanged.

## Build verification
- Main branch CW decoder regression/build: run `50580525996`, commit `5d599d2f8e4f8aa14e12f2cf0905898598ee4c22`; successful tests and Android debug APK upload. Artifact ID `17346929886`.
- Rattlegram 1.20 port: run `50580584414`, commit `4dc8493eb410c7b57a051bb7cbbf6922791789bd`; successful tests and Android debug APK upload. Artifact ID `17347178957`.
- These are CI compile/package checks and synthetic unit tests only. No end-to-end test on the user's Android phone and radio has been performed.

## Parrot Mode status and constraints
- Implemented: configurable delay, duplicate debounce, and blocked-callsign filtering.
- Not implemented: bounded multi-message queue and expiry policy.
- Current retransmit path stages one decoded message, stops listening, prepares its audio, and schedules playback after the configured delay. Do not describe this as a queue.
- The modem uses a legacy fixed-size 170-byte text payload and has no verified hop-count metadata. A local repeat counter cannot enforce a network-wide hop limit. Do not claim hop-limit support without a compatible protocol design and loop testing.
- Any queue/expiry change must preserve receive/transmit arbitration and be tested for loops, duplicate handling, and recovery to listening.

## Remaining implementation order
1. Complete Parrot Mode review: safe receive/transmit scheduling, expiry semantics, and queue behavior only if compatible with the existing modem flow. No fake hop limit.
2. Delivery confirmation only if a compatible acknowledgement can be designed and verified without pretending ordinary text is a modem-level receipt.
3. VOX-triggered recording and voice-to-text with audio-session arbitration; must not interrupt modem receive/transmit or corrupt decoding.
4. Configurable code-phrase reactions, each independently controlled.
5. Radio-focused screen with Receive/Transmit controls, configurable notifications, and auto-dimming.

## Explicitly deferred
- Message envelope/protocol redesign.
- Audio diagnostics.

## Engineering constraints
- Do not fake delivery receipts. Mark them blocked if a real compatible acknowledgement cannot be proven without the deferred envelope redesign.
- GPS permission is requested only when the user invokes GPS insertion; allow editing and manual coordinates.
- VOX recording/transcription must not interrupt modem receive/transmit or corrupt decoding.
- CW scheduling must not interrupt active modem TX/RX.
- Preserve app ID, modem implementation, settings, history, and supplied icon unless a documented migration is necessary.

## Delivery standard
Each feature stage requires source-controlled changes, tests or explicit test gaps, a successful GitHub Actions Android build, and a descriptively named APK artifact. Do not claim device testing without an actual hardware test.
