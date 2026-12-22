# RELAY project audit — 2026-12-21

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
10. RELAY v1 direct messages with destination filtering, peer-qualified ACK replies, duplicate suppression, persisted pending-delivery records, bounded retries, and explicit delivery expiry. Legacy broadcast text remains on its existing modem modes.
11. Durable receiver ACK queue, with full-frame playback confirmation before dequeue and retry after interruption/restart.
12. CW callsign recognition and optional automatic retention of recognized contacts, with retained contact history persisted locally.
13. Configurable FCC-format callsign policy versus open alphanumeric identifier mode. This is format checking, not a live FCC database assignment check.
14. In-app OpenCallbook callsign lookup. Displays the matched callsign, licensee name, service, status, expiration, and official FCC record link when available. Lookup is on-demand; the app does not present a format match as proof of FCC assignment or license validity. The lookup provider may retain queries and its FCC-derived dataset may lag current records.
15. Independent persistent audio input/output routing: Android system default, 3.5 mm headset, USB audio interface, or phone built-in input/output. Routes the shared modem/CW/spoken-callsign receive stream and modem/CW transmit audio; detects audio-device attach/detach and reapplies preferences. Physical adapter behavior remains unverified.
16. USB serial PTT for common FTDI, CP210x, CH34x, and CDC adapters. User selects RTS or DTR and active-high/active-low logic; Android USB permission is requested; selected VID/PID is remembered; hardware flow control is disabled; a 120 ms key-up lead is used; PTT is released at playback completion, abort, pause, disconnect, and destruction. Transmission is blocked if the selected serial PTT device/line is unavailable. Queued ACKs/retries and CW IDs wait for the required PTT route and resume after reconnection. Default is no app-controlled PTT, allowing manual PTT or interface VOX.
17. Offline spoken callsign recognition using Vosk on the shared AudioRecord path. Converts incoming mono/stereo audio to 16 kHz mono PCM16 through a bounded queue and background worker; supports compact callsigns, NATO phonetics, spelled characters/digits, and grouped/hyphenated GMRS digit suffixes. Requires two independent finalized utterances within 30 seconds; duplicate callbacks for one utterance cannot count twice. Common sentence-word prefixes are filtered in separated-suffix cases. Resampler and recognizer state reset at input-device changes, route changes, pause/resume, and invalid audio blocks. This remains callsign-format recognition, not FCC verification or identity authentication.
18. Explicit output-route readiness gating. When a wired/USB/built-in output is selected, RELAY holds modem transmissions, queued ACKs, delivery retries, and CW IDs unless that output route was successfully applied and remains available. At startup, modem and CW AudioTracks begin with a silent lead-in, then poll `getRoutedDevice()` for the exact selected sink before asserting USB serial PTT; failure aborts playback and preserves queued work. The repeater path uses the same startup route check and PTT sequence. Removing the active selected output aborts incomplete modem output and preserves pending work; a packet whose playback marker completed is not reclassified as interrupted. CW output loss stops the track, releases USB PTT, and preserves a manual ID request. System Default remains the opt-in fallback route. Android CI verifies compilation and regression tests; actual route negotiation, silence duration, PTT timing, and RF behavior remain hardware-test items.

## Build verification
- Latest CI-verified source before repeater route hardening: `2d33040e95b97216d33dac7cf47b3aabec16b1d1`. GitHub Actions run `50939362464` succeeded: JVM regression tests, Android debug APK build, bundled Vosk model checksum, and artifact upload all passed. Repeater route changes below are awaiting their own CI run.
- Latest CI-verified app source commit on main: `bede85dd6f354484466583c32499e7576d778fe6`.
- GitHub Actions main-branch run `50931909776` succeeded on 2026-12-22. The full JVM regression suite, Android debug APK build, Vosk model checksum verification, and artifact upload all passed.
- Artifact: `RELAY-debug-apk`, 61,620,892 bytes, artifact ID `17494151738`, expires 2027-01-05. SHA-256: `ebd2c9c3b4c95b935ee8a19188a4c3d374f990359a89d54fba2a0b47636c66ef`. It is a debug build, not release-signed.
- Run: https://github.com/LegitByDefault/RELAY/actions/runs/50931909776
- Parrot completion retains the decoder reservation until the main-thread repeat handoff, preventing ACK, retry, or manual TX from winning the transmitter between decode completion and repeat scheduling.
- Activity pause now cancels a queued Parrot handoff as well as a later delayed repeat. It drains the AudioRecord callback before checking decoder state, clears the decoder reservation, and recreates native decoder state when a partial frame was interrupted. Receive startup also verifies that the native decoder exists and reapplies the ultrasonic setting before recording resumes.
- Changing input sample rate, channel, or audio source now also discards an incomplete modem decode before replacing the AudioRecord instance. A completed Parrot decode with a queued handoff is preserved rather than accidentally canceled.
- The passing source includes durable ACK queueing, ACK/retry priority over scheduled CW IDs, queued manual-ID status, playback-marker lifecycle-race handling, CW countdown pause/resume, and the Android vibration permission.
- Parrot duplicate-cache inputs now reject null or oversized protocol fields rather than truncating them into a different packet identity. Short zero-padded protocol fields remain normalized to their fixed 10-byte callsign and 170-byte payload sizes. Regression coverage verifies malformed-input rejection, bounded oldest-entry eviction, zero-debounce behavior, fixed-width equality, and retry eligibility after a canceled repeat.
- Delivery retries are claimed separately from completed attempts. An attempt and its next response deadline are committed only after the full retry audio frame reaches the playback marker. Interrupted retries are rescheduled without consuming an attempt; a process-restarted in-flight retry is made due after a short recovery delay. Restore supports both the earlier five-field preference snapshot and the current six-field snapshot, and rejects malformed retry-state flags. Regression coverage includes retry timing, expiry, interrupted sends, process restart, and legacy preference migration.
- CW ID playback now uses `AudioTrack.Builder` as well as the modem output path. Gradle DSL deprecation warnings for the module's CMake version and namespace assignments were removed; the explicit BuildConfig feature setting replaces the deprecated project-wide switch.
- Modem TX completion uses an AudioTrack playback-position marker at the end of all successfully queued frames. The marker callback is marshalled to the main-thread handler before lifecycle and message-log changes. Incomplete writes take the interruption path rather than being logged as successful. Abort cleanup stops and flushes AudioTrack so queued audio from an interrupted/prebuffer-failed transmission is discarded.
- The marker target uses wrapping unsigned 32-bit playback-frame arithmetic with minSdk-compatible Java. `AudioFrameMarkerTest` covers exact/after/before comparisons and counter wraparound. On Activity pause, RELAY checks both the callback flag and playback-head position so completed audio is not mislabeled interrupted while its callback is still queued.
- If `setNotificationMarkerPosition()` rejects the marker, RELAY clears the drain-pending guard before entering the abort path. This prevents the abort guard from suppressing cleanup and leaving `modemTxBusy` stuck true.
- The native encoder maps RELAY v1 frames to operation modes 17–19 from the explicit envelope body length; the native decoder accepts those modes with the matching polar-code capacities. The Android CI build compiles the native library, but it does not perform an audio loopback test.
- USB audio routing and serial PTT are source-implemented and CI-verified, but physical 3.5 mm/USB adapters, PTT polarity, timing, radio cabling, and actual RF keying remain untested.
- CI and synthetic unit tests are not end-to-end hardware verification. No test on the user's Android phone and RA89 has been performed.

## Parrot Mode status and constraints
- Implemented: configurable delay, duplicate debounce, blocked-callsign filtering, bounded duplicate cache, retry after a canceled delayed repeat, and foreground lifecycle cancellation.
- The current app stops modem transmissions when backgrounded and records an interruption entry. A partially transmitted Parrot packet is removed from the duplicate cache so it can be retried.
- The retransmit path is deliberately single-message and half-duplex: it stages one decoded frame, stops listening, prepares its audio, and schedules playback after the configured delay. It is not a multi-message receive queue; the receiver is stopped during transmit, so a queue cannot accumulate RF messages during that interval.
- No verified network hop-count field exists in the legacy 170-byte text format. Do not claim hop-limit support. No per-message expiry is implemented; duplicate debounce is a local time window only.
- Completed modem TX waits for the playback head to reach a marker placed after the final queued frame before logging success and resuming receive. This path has passed CI compilation and unit tests, but still needs audio-loopback and radio testing on hardware.
- Any queue/expiry change must preserve receive/transmit arbitration and be tested for loops, duplicate handling, and recovery to listening.

## Remaining implementation order
- Startup route confirmation is implemented for ordinary modem, ACK/retry, repeater, and CW playback. Each explicit route is checked against Android's active routed-device ID after silent pre-roll and before external PTT assertion. Physical route negotiation and PTT timing remain hardware-test items.
1. Parrot Mode source review is complete for the current implementation, including the decoder-to-transmitter arbitration handoff. Keep its single-message half-duplex behavior explicit; do not add a queue that cannot actually receive while transmitting. A compatible hop counter requires a protocol change and loop testing.
2. Continue source-level lifecycle, scheduler, and persistence review for direct messages, ACKs, CW, modem TX, and USB PTT; the principal arbitration, retry, ACK-queue, Activity pause/resume, and PTT release paths have been reviewed, but further edge-case review remains.
3. Complete the full code-level regression/build pass before asking for phone/radio testing.
4. After code-level completion, perform the user's two-radio over-the-air verification of the RELAY v1 direct-message → ACK → delivered sequence, plus external audio routing and USB PTT validation. These remain unverified on hardware.
5. Release signing and comprehensive user documentation remain final delivery work after device testing. UI cleanup follows the user's device-test findings.

## Explicitly deferred or unconfirmed scope
- VOX-triggered recording and voice-to-text/transcription.
- Device-specific CAT commands, CM108 GPIO PTT, dedicated stereo PTT-tone injection, and proprietary RoIP/network control. These require specific hardware/protocol documentation and validation; there is no universal RoIP control protocol implemented here.
- Configurable reactions to recognized code phrases.
- A dedicated black-screen radio interface with Receive/Transmit controls and auto-dimming.
- Audio diagnostics.
- Any further envelope redesign beyond the implemented RELAY v1 direct-message/ACK frame. The current protocol is not cryptographically authenticated and still needs two-radio interoperability testing.
- Multi-hop hop-count metadata and network-wide loop prevention.

The VOX, code-phrase, and radio-screen items appeared in earlier scope brainstorming but were not confirmed as required implementation work. Do not treat them as blockers or add behavior for them without a clear user decision.

## Additional verified RELAY behavior
- Full message-log export and individual callsign-conversation export use Android's Create Document picker to save UTF-8 `.txt` files.
- Pending export content is included in saved instance state so an Activity recreation while the document picker is open does not silently produce an empty file.
- Launcher foreground PNGs in the mipmap resource folders show the supplied red-and-white mark on black. The obsolete green upstream vector asset has been removed from the active source tree.
- Manual CW ID requests are distinguished from automatic CW IDs: backgrounding re-queues an interrupted manual request, while an interrupted automatic ID remains due according to its persisted schedule.
- Any active modem transmission is stopped when RELAY leaves the foreground. Interrupted ordinary outgoing text is restored to the composer draft; interrupted Parrot traffic is removed from the duplicate cache so it can be retried. The log records the interruption rather than implying the transmission completed.
- ACKs remain at the durable queue head until the AudioTrack playback marker confirms full transmission; interrupted or process-restarted sends can be retried without silently dropping the control frame.
- CW countdown callbacks are removed while the Activity is paused and restarted on resume, avoiding an unnecessary one-second background UI timer.
- The manifest declares `android.permission.VIBRATE` for the configurable incoming-notification vibration mode.
- Pending GPS updates are canceled when the composer closes or the app backgrounds, preventing an old location callback from populating a later composer.

## Engineering constraints
- Never mark an unacknowledged message delivered. RELAY v1 has a source-implemented, CRC-checked ACK exchange and bounded retries, but end-to-end radio interoperability remains unverified until tested between two compatible stations.
- GPS permission is requested only when the user invokes GPS insertion; allow editing and manual coordinates.
- VOX recording/transcription must not interrupt modem receive/transmit or corrupt decoding.
- CW scheduling must not interrupt active modem TX/RX.
- Preserve app ID, modem implementation, settings, history, and supplied icon unless a documented migration is necessary.

## Delivery standard
Each feature stage requires source-controlled changes, tests or explicit test gaps, a successful GitHub Actions Android build, and a descriptively named APK artifact. Do not claim device testing without an actual hardware test.
