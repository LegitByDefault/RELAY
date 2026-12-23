# RELAY project audit — 2026-12-23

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
17. Offline spoken callsign recognition using Vosk on the shared AudioRecord path. Converts incoming mono/stereo audio to 16 kHz mono PCM16 through a bounded queue and background worker; supports compact callsigns, NATO phonetics, spelled characters/digits, and grouped/hyphenated GMRS digit suffixes. Two independent finalized utterances of the same valid callsign are required within 30 seconds; duplicate callbacks from one utterance do not count, and an audio discontinuity clears unconfirmed observations. Interim hypotheses are not accepted. Recently confirmed callsigns are suppressed using a bounded 512-entry FIFO cache to avoid repeated alerts. Common sentence-word prefixes are filtered in separated-suffix cases. Resampler and recognizer state reset at input-device changes, route changes, pause/resume, and invalid audio blocks. This remains callsign-format recognition, not FCC verification or identity authentication.
18. Menu reorganization into Messaging, Receive Tools, Transmit Tools, Audio Configuration, Radio Operations, Contacts and Lookup, Station Setup, Preferences, Help and Information, and Advanced. Optional radio-audio transcription uses the existing offline Vosk runtime and shared AudioRecord stream; it does not open a second microphone. Low-confidence words are shown as `[unknown]`; disabling transcription hides and clears its temporary panel. Transcription is separate from callsign recognition.\n19. Explicit output-route readiness gating. When a wired/USB/built-in output is selected, RELAY holds modem transmissions, queued ACKs, delivery retries, and CW IDs unless that output route was successfully applied and remains available. At startup, modem and CW AudioTracks begin with a silent lead-in, then poll `getRoutedDevice()` for the exact selected sink before asserting USB serial PTT; failure aborts playback and preserves queued work. The repeater path uses the same startup route check and PTT sequence. Removing the active selected output aborts incomplete modem output and preserves pending work; a packet whose playback marker completed is not reclassified as interrupted. CW output loss stops the track, releases USB PTT, and preserves a manual ID request. System Default remains the opt-in fallback route. Android CI verifies compilation and regression tests; actual route negotiation, silence duration, PTT timing, and RF behavior remain hardware-test items.

## Build verification
- Latest feature merge: `99a11bf15f62224b939eb9e37e14b53c5a39e650` (PR #19 squash merge). This includes the two-independent-utterance spoken-callsign confirmation rule, bounded duplicate suppression, the white-on-red status strip against the black interface, and the expanded operator guide.
- GitHub Actions run `51426317379` (run #444) completed successfully on the PR head commit `ce97c342ec2af5454620fb278e04cdc67b5e0596` immediately before merge. Every step passed: Android SDK setup, isolated CW decoder regression tests, full JVM unit regression suite, Android lint, debug APK build, bundled offline speech-model verification, and APK artifact upload. Artifact: `RELAY-debug-apk`, ID `17703255741`, 61,646,976 bytes, expires 2027-01-06. Run: https://github.com/LegitByDefault/RELAY/actions/runs/51426317379.
- The successful run validated the exact PR head that was squash-merged into `main`; the merge changed commit identity, not source content.
- Latest executable-code commit before the receive durability fix: `5b236ce44773113f2f788704434f012bb297002d` — synchronizes publication of a newly started offline speech worker with Activity teardown. If teardown wins the lifecycle lock, the new worker is stopped instead of being orphaned; if publication wins, teardown captures and stops it.
- The prior executable-code commit `407b3f02673fea056d332662e6850b874c4b09d2` separately added cleanup for workers awaiting main-thread adoption.
- GitHub Actions run `51314838393` completed successfully on `5b236ce44773113f2f788704434f012bb297002d`. All steps passed: Android SDK setup, isolated CW decoder regression tests, full JVM unit regression suite, Android debug APK build, bundled Vosk model checksum verification, and APK artifact upload. The first attempt was blocked by Maven Central HTTP 429; rerunning the failed job completed successfully.
- Artifact: `RELAY-debug-apk`, artifact ID `17656440042`, 61,633,750 bytes, expires 2027-01-06. This is a debug APK, not a release-signed build. The embedded speech-model archive passed its pinned SHA-256 check: `30f26242c4eb449f948e42cb302dd7a686cb29a3423a8367f99ff41780942498`.
- Run: https://github.com/LegitByDefault/RELAY/actions/runs/51314838393
- Spoken-runtime lifecycle publication/teardown synchronization is covered by the successful Android build and current JVM regression suite. The worker tests cover queue draining, discontinuity reset, and engine cleanup; physical Android memory behavior and model switching during live radio use remain device-test items.
- Physical external-input/output routing, USB adapter behavior, PTT polarity/timing, cabling, and RF operation remain untested on hardware.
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

- Startup and permission recovery review confirms that microphone permission granted through the runtime prompt or Android Settings restores the recorder and persisted spoken-callsign option. Startup is guarded against duplicate speech-runtime creation; asynchronous startup results are generation-checked so stale results cannot replace a newer mode or re-enable a feature after it was disabled.
- Shared audio capture remains single-owner: the existing AudioRecord callback feeds the modem decoder, CW decoder, and a bounded PCM handoff to the offline speech worker. Recognition does not open a second microphone session or perform Vosk inference on the real-time callback.
- Input-device and source changes reset resampler/recognizer continuity; callbacks from replaced AudioRecord instances are ignored. Explicit input routing waits for Android to report the selected source before feeding the decoder. Pause drains the callback monitor, marks a speech discontinuity, cancels delayed Parrot work, and resume restores receive and retry scheduling.
- Speech worker regression tests cover queued-audio draining, discontinuity resets, bounded-queue overflow, defensive audio copies, final-result flushing, and engine cleanup after failure. This is source and JVM-test verification; real Android permission, routing, and device behavior still require the deferred device-test phase.

- Persistence review covered message-log bounds and restoration, CW contact retention, sender-qualified receive deduplication, pending ACK queue restoration, and direct-message delivery snapshots. Restored records are validated before use; malformed rows are skipped without discarding unrelated valid rows; queue/cache sizes are bounded; packet payloads are defensively copied.
- Delivery restoration handles both the current six-field snapshot and the legacy five-field form. Interrupted initial sends and claimed-but-unfinished retries become promptly eligible again without consuming a transmission attempt. Restored deadlines are bounded against wall-clock rollback or implausibly distant timestamps.
- CW contacts are retained only when the CW decoder or independently confirmed spoken-recognition path produces a callsign matching the configured recognizer patterns. The contact book is bounded to 250 entries and persists last-heard timestamps. This is format recognition, not identity or license authentication.
- Receive deduplication keys include both normalized sender and message ID, persist for a bounded six-hour window, and are limited to 512 entries. A duplicate incoming message can still trigger an ACK without duplicating its saved conversation entry.

- Follow-up source review of modem TX, Parrot Mode interruption, CW ID scheduling, and USB PTT lifecycle found no confirmed defect requiring a source change. The review verified that incomplete modem frames are aborted and flushed; outgoing ACKs remain queued until the full playback marker; interrupted retry attempts are returned to pending state; and a partially repeated Parrot frame is removed from the duplicate cache so it can be retried.
- CW manual requests remain pending if delivery control traffic or a due retry has priority, and an interrupted manual ID is re-queued. Automatic CW scheduling advances only after a completed playback marker. The CW path checks the selected output route before asserting external PTT and releases PTT on completion, interruption, route loss, pause, and destruction.
- Activity pause handling drains AudioRecord callbacks before inspecting decoder/repeater state, cancels a delayed Parrot start, and prevents stale playback callbacks from completing a newer transmission. Resume restores receive and delivery scheduling after permission and route checks.
- These additional findings are source-review results, not new hardware verification. The latest successful executable-code CI run is run `51317825523` on `3045f8a43b484a6a9ee2849559b979282c171403`; it includes synchronous receive-message persistence before ACK queueing.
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

20. Outgoing direct-message delivery tracking is committed synchronously to SharedPreferences before modem playback can start. If tracking setup or the synchronous commit fails, transmission is blocked and the in-memory pending record is removed, with a best-effort synchronous rollback. This prevents a crash/restart from losing a pending ACK record for a message that may already have gone over the air, and prevents an unstarted record from being retried as though it had been transmitted.

## December 23 follow-up — delivery durability and safe hardware-test build
- PR #20 added synchronous pre-transmission persistence for outgoing direct-message ACK tracking. PR CI run #447 passed all checks; the change was merged to main in commit d5d541960c2af1215ac049cdf914aad3d7a9a765. Main CI run #448 passed.
- PR #21 made failure cleanup exception-safe: if delivery tracking setup/serialization throws after registration, RELAY removes the unstarted pending record and attempts a synchronous rollback. PR CI run #451 passed all checks; merged to main in commit 2cee37efd4f1b9732489cd01cc22c4ea140dc3bc.
- PR #22 creates a side-by-side debug installation with application ID com.legitbydefault.relay.debug and launcher label RELAY TEST. Its settings and message history are isolated from the normal RELAY app, so it can be installed without uninstalling or replacing the existing production package. At that earlier PR snapshot, the spoken-callsign setting text described one finalized utterance as sufficient; this behavior and text were superseded by the December 23 two-utterance correction documented below. PR CI run #450 passed all checks and uploaded artifact RELAY-debug-apk, ID 17704667126, SHA-256 614a97ee6ad0c0b2fc87b8f315881b329e45b4186ebfb21a1f4c7847d70b7568, expires 2027-01-06. This artifact was built from the PR #22 head before PR #21 was merged; use the later main-branch artifact for the combined final state.
- Both PRs are merged. Main CI run #453 is the current build for combined main commit 5aaf9a1b5ce887dd3b14d93225433eceb347f2d3; it was queued at the time of this audit update. Run #452 was superseded/cancelled by the later main push.
- Physical testing remains outstanding. The safe test package is intended to protect the existing installation; it is a separate app with separate data. Do not treat the debug APK as a production release or as an in-place update.


## December 23 follow-up — spoken callsign confirmation correction
- Source review found that the spoken-callsign confirmation class accepted one finalized utterance immediately, contrary to the intended two-independent-utterance rule.
- Corrected the confirmation policy to require two distinct finalized utterance IDs containing the same valid callsign within 30 seconds. Duplicate callbacks from one utterance cannot confirm; a late second utterance starts a new window; an audio discontinuity clears unconfirmed observations; confirmed callsigns remain suppressed by the bounded 512-entry cache.
- Added regression coverage for the two-utterance requirement, duplicate callback rejection, the exact 30-second boundary, late observations, discontinuity reset, repeat suppression, bounded history, and full reset.
- Updated the in-app Help, settings description, and device-test checklist to match. Main-branch CI run #459 (`51440483781`) passed every step on executable-code commit `160c646cf2fc8403bcc867bd1b945b32fa8a29f6`: isolated CW decoder regression tests, full unit regression suite, Android lint, debug APK build, bundled offline Vosk model SHA-256 verification, and artifact upload. The artifact `RELAY-debug-apk` (ID `17708226980`, 61,647,757 bytes) expires 2027-01-06. Downloaded and inspected the artifact ZIP: it contains `RELAY-1.20-debug.apk` (91,298,085 bytes), SHA-256 `4100636c4f8063bd1a63796f1a2bed55d90bd614fdfbf0286d0edfb5c237e655`. Run: https://github.com/LegitByDefault/RELAY/actions/runs/51440483781. The current `main` head adds only the subsequent audit-note correction; no app source changed after the verified build.
