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
6. CW decoder and decoded-text display. CW processing is isolated from the COFDM decoder state and consumes captured audio samples independently. Internal processing resolution is 10 ms. Regression coverage includes noise rejection, O/S, K6GWE from 10–40 WPM, CQ CQ at 20 and 35 WPM, K6GWE/P at 20 and 35 WPM, stereo left/right/summed channels, and configured tone endpoints from 300–1200 Hz.
7. Configurable repeater CW ID with automatic ID scheduling, manual ID trigger, visible countdown, and persisted settings.
8. Android 1.20 native modem port: frequency-domain synchronization, improved fading-channel demodulation, updated soft-decision/polar decoding and SIMD implementations, plus the ultrasonic decoder-range control connected through RELAY's JNI bridge.
9. Android output uses AudioTrack.Builder. App ID and RELAY JNI names remain unchanged.

## Build verification
- Latest source commit: `4d1575f9a97beba376095e69ad8658bf773d260e`.
- GitHub Actions run `50623727133` (run #105) succeeded on 2026-12-20. All workflow steps passed: setup, checkout, Java/Android SDK setup, dependency/build component installation, CW decoder regression tests, debug APK build, and artifact upload.
- Artifact: `RELAY-debug-apk`, 6,287,935 bytes, SHA-256 `992116025213a89cb3c31a0d5e2d62a5468c0cc869d15c588c897552fb440398`. Artifact ID `17365550345`; expires 2027-01-03. The APK is a debug build, not release-signed.
- Modem TX completion now uses an AudioTrack playback-position marker at the end of all successfully queued frames. The marker callback is marshalled to the main-thread handler before lifecycle and message-log changes. Incomplete writes take the interruption path rather than being logged as successful. Abort cleanup stops and flushes the AudioTrack so queued audio from an interrupted/prebuffer-failed transmission is discarded.
- The marker target is expressed in AudioTrack's wrapping frame-position units. Android documents that the playback head resets on stop/flush and that marker position zero disables the marker; both facts are relevant to future changes to this logic.
- If `setNotificationMarkerPosition()` rejects the marker, RELAY clears the drain-pending guard before entering the abort path. This avoids the abort guard suppressing its own cleanup and leaving `modemTxBusy` stuck true.
- CI and synthetic unit tests are not end-to-end hardware verification. No test on the user's Android phone and RA89 has been performed.

## Parrot Mode status and constraints
- Implemented: configurable delay, duplicate debounce, blocked-callsign filtering, bounded duplicate cache, retry after a canceled delayed repeat, and foreground lifecycle cancellation.
- The current app stops modem transmissions when backgrounded and records an interruption entry. A partially transmitted Parrot packet is removed from the duplicate cache so it can be retried.
- Not implemented: bounded multi-message queue and expiry policy.
- Current retransmit path stages one decoded message, stops listening, prepares its audio, and schedules playback after the configured delay. Do not describe this as a queue.
- Completed modem TX now waits for the playback head to reach a marker placed after the final queued frame before logging success and resuming receive. The marker callback is marshalled to the main handler. This path has passed CI compilation and unit tests, but still needs audio-loopback and radio testing on hardware.
- The modem uses a legacy fixed-size 170-byte text payload and has no verified hop-count metadata. A local repeat counter cannot enforce a network-wide hop limit. Do not claim hop-limit support without a compatible protocol design and loop testing.
- Any queue/expiry change must preserve receive/transmit arbitration and be tested for loops, duplicate handling, and recovery to listening.

## Remaining implementation order
1. Complete Parrot Mode review: safe receive/transmit scheduling, expiry semantics, and queue behavior only if compatible with the existing modem flow. No fake hop limit.
2. Delivery confirmation only if a compatible acknowledgement can be designed and verified without pretending ordinary text is a modem-level receipt.
3. VOX-triggered recording and voice-to-text with audio-session arbitration; must not interrupt modem receive/transmit or corrupt decoding.
4. Configurable code-phrase reactions, each independently controlled.
5. Radio-focused screen with Receive/Transmit controls, configurable notifications, and auto-dimming.

## Explicitly deferred
- Message envelope/protocol redesign (still blocks reliable delivery acknowledgements). See [PROTOCOL_ACK_DESIGN.md](PROTOCOL_ACK_DESIGN.md) for the source-level investigation and requirements; this is documentation, not an implemented feature.
- Audio diagnostics.
- Envelope/enhanced message metadata and per-message ACK IDs.

## Additional verified RELAY behavior
- Full message-log export and individual callsign-conversation export use Android's Create Document picker to save UTF-8 `.txt` files.
- Pending export content is included in saved instance state so an Activity recreation while the document picker is open does not silently produce an empty file.
- Launcher foreground PNGs in the mipmap resource folders show the supplied red-and-white mark on black. The obsolete green upstream vector asset has been removed from the active source tree.
- Manual CW ID requests are distinguished from automatic CW IDs: backgrounding re-queues an interrupted manual request, while an interrupted automatic ID remains due according to its persisted schedule.
- Any active modem transmission is stopped when RELAY leaves the foreground. Interrupted ordinary outgoing text is restored to the composer draft; interrupted Parrot traffic is removed from the duplicate cache so it can be retried. The log records the interruption rather than implying the transmission completed.
- Pending GPS updates are canceled when the composer closes or the app backgrounds, preventing an old location callback from populating a later composer.

## Engineering constraints
- Do not fake delivery receipts. Mark them blocked if a real compatible acknowledgement cannot be proven without the deferred envelope redesign.
- GPS permission is requested only when the user invokes GPS insertion; allow editing and manual coordinates.
- VOX recording/transcription must not interrupt modem receive/transmit or corrupt decoding.
- CW scheduling must not interrupt active modem TX/RX.
- Preserve app ID, modem implementation, settings, history, and supplied icon unless a documented migration is necessary.

## Delivery standard
Each feature stage requires source-controlled changes, tests or explicit test gaps, a successful GitHub Actions Android build, and a descriptively named APK artifact. Do not claim device testing without an actual hardware test.
