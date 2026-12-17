# RELAY project audit — 2026-12-17

## Scope
This repository is for RELAY only. Preserve the existing RELAY app identity, audio modem, user settings, message history, and supplied app icon. Do not mix requirements or source from other projects.

## Existing foundation
- COFDM audio-text transmit and receive using the existing native modem.
- Callsign metadata and ping.
- Local message history and TXT export.
- Configurable audio sample rate, channel selection, and audio source.
- Spectrum and spectrogram display.
- Parrot Mode with configurable delay and duplicate debounce.
- App ID: `com.legitbydefault.relay`; current baseline version 1.18 / versionCode 19.

## Confirmed additions and implementation order
1. Message conversations grouped by sender callsign, timestamps, editable quick messages, and configurable incoming-message sound/vibration notifications.
2. GPS action inserts editable coordinates into the composer; never transmit location without explicit user action.
3. Parrot safety controls: hop limit, expiry, filters, queue management, and duplicate suppression, verified with loop tests.
4. CW/Morse station identification: persistent callsign/speed/tone/interval settings, automatic/manual modes, visible countdown, and manual ID.
5. CW decoder with decoded text/callsign display.
6. VOX-triggered recording and voice-to-text with audio-session arbitration.
7. Configurable code-phrase reactions (sound, vibration, flashlight, notification, recording, or configured action), each independently controlled.
8. Radio-focused screen with Receive/Transmit controls, configurable displayed/retained notifications, and auto-dimming.
9. Delivery confirmation only if a compatible modem-level acknowledgement can be implemented and verified between two RELAY devices.

## Explicitly deferred
- Message envelope/protocol redesign.
- Audio diagnostics.
Do not silently reintroduce these items.

## Engineering constraints
- The modem uses a legacy fixed-size 170-byte text payload. Do not fake delivery receipts; mark them blocked if a real compatible acknowledgement cannot be proven without the deferred envelope redesign.
- GPS permission is requested only when the user invokes GPS insertion; allow editing and manual coordinates.
- VOX recording/transcription must not interrupt modem receive/transmit or corrupt decoding.
- CW scheduling must not interrupt active modem TX/RX.
- Repeater hop/expiry/queue behavior requires duplicate and loop testing.
- Preserve existing app ID, modem implementation, settings, history, and icon unless a documented migration is necessary.

## Completed in this change
- Added persistent editable quick messages. Each non-empty line is a separate phrase; phrases over 170 UTF-8 bytes are rejected. Selecting a phrase opens the existing composer, leaving transmission under the user's control.

## Delivery standard
Each feature stage must include source-controlled changes, tests or explicit test gaps, a successful GitHub Actions Android build, and a descriptively named APK artifact. Do not call an APK device-tested unless it has actually been installed and exercised on hardware.
