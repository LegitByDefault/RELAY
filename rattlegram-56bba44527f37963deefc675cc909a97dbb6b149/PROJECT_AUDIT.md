# RELAY project audit — 2026-12-17

## Scope
This repository is for RELAY only. Preserve the existing RELAY app identity, audio modem, user settings, message history, and supplied app icon.

## Existing foundation
- COFDM audio-text transmit and receive using the existing native modem.
- Callsign metadata and ping.
- Local message history and TXT export.
- Configurable audio sample rate, channel selection, and audio source.
- Spectrum and spectrogram display.
- Parrot Mode with configurable delay and duplicate debounce.
- App ID: `com.legitbydefault.relay`; baseline version 1.18 / versionCode 19.

## Implemented additions (source present; build status noted)
1. Editable quick messages. Each non-empty line is a phrase; phrases exceeding 170 UTF-8 bytes are rejected. Selecting a phrase opens the composer and does not transmit automatically.
2. Conversations grouped by sender callsign; selecting a logged message opens it in the composer for editing/reuse.
3. Incoming-message notifications with independently configurable sound and vibration. Android 13+ notification permission is requested through the existing permission flow.
4. GPS action requests location permission only when invoked and inserts editable coordinates into the composer. It does not transmit automatically.
5. Parrot Mode blocked-callsign filter. Callsigns are normalized to uppercase and filtered before retransmission.
6. The tracked source-extraction workflow is intentionally inert. The ZIP at the repository root is an old bootstrap snapshot, not the source of truth. Do not re-enable automatic extraction; edit tracked project files directly.

## Build verification
- Latest verified Android debug build: GitHub Actions run #26 (`50172707178`).
- Commit: `06cb074f5f61d0758b13ac6711b9c923211ee97f`.
- Result: successful compile/package; artifact `RELAY-debug-apk` uploaded.
- Earlier failures #18 and #21–#23 were historical intermediate commits; #26 is the current passing build.
- This is build verification only. The additions above have not yet been confirmed by an end-to-end test on the user's Android phone and radio.

## Parrot Mode status and constraints
- Implemented: configurable delay, duplicate debounce, and blocked-callsign filtering.
- Not implemented: bounded multi-message queue and expiry policy.
- Current retransmit path stages one decoded message, stops listening, prepares its audio, and schedules playback after the configured delay. Do not describe this as a queue.
- The modem uses a legacy fixed-size 170-byte text payload and has no verified hop-count metadata. A local repeat counter cannot enforce a network-wide hop limit. Do not claim hop-limit support without a compatible protocol design and loop testing.
- Any queue/expiry change must preserve receive/transmit arbitration and be tested for loops, duplicate handling, and recovery to listening.

## Remaining implementation order
1. Complete Parrot Mode review: safe receive/transmit scheduling, expiry semantics, and queue behavior only if compatible with the existing modem flow. No fake hop limit.
2. CW decoder with decoded text/callsign display. Keep CW detection separate from the COFDM decoder state and share the captured audio samples without interrupting modem RX/TX.
4. VOX-triggered recording and voice-to-text with audio-session arbitration; must not interrupt modem receive/transmit or corrupt decoding.
5. Configurable code-phrase reactions, each independently controlled.
6. Radio-focused screen with Receive/Transmit controls, configurable notifications, and auto-dimming.
7. Delivery confirmation only if a compatible modem-level acknowledgement can be implemented and verified.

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
