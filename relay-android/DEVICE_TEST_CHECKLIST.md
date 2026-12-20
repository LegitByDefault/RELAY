# RELAY 1.20 device-test checklist

Use this after installing a debug APK built from the commit being tested. Record the commit SHA and APK SHA-256 with the results. CI tests are not hardware verification.

## Installation and identity
- [ ] Installs and launches without crashing.
- [ ] App label is RELAY; About shows developer LegitByDefault and retained modem attribution.
- [ ] Launcher icon is the supplied red-and-white mark on black.
- [ ] Existing settings and message history survive an app update.

## Permissions and startup
- [ ] Microphone permission is requested and the app enters Listening.
- [ ] Denying microphone permission produces a clear status instead of a crash.
- [ ] Notification permission is requested on Android 13+.
- [ ] Location permission is requested only after tapping Insert GPS Location.

## COFDM text modem
- [ ] Ping transmits and is recognized by a second compatible endpoint.
- [ ] Short, medium, and 170-byte messages decode correctly.
- [ ] Callsign and timestamp are correct on received and transmitted entries.
- [ ] UTF-8 text survives encode/decode without truncation or broken characters.
- [ ] RX/TX channel and sample-rate selections behave as configured.
- [ ] Spectrum/spectrogram can be opened and closed without interrupting normal receive.

## CW decoder
- [ ] Decode a known callsign at 10, 20, 35, and 40 WPM.
- [ ] Test tones at 300, 350, 700, 1150, and 1200 Hz.
- [ ] Test left, right, and summed stereo input where supported.
- [ ] Noise-only audio does not produce a false callsign.
- [ ] Clear and disable controls reset/hide decoded text as expected.

## CW identification
- [ ] Configure callsign, speed, tone, interval, and automatic mode.
- [ ] Manual Send ID Now transmits the configured callsign.
- [ ] Automatic ID follows the configured interval and countdown.
- [ ] A manual ID requested during modem TX runs after the modem TX completes.
- [ ] Backgrounding during a manual ID preserves the manual request for resume.
- [ ] Backgrounding during an automatic ID leaves it due without converting it into a manual request.
- [ ] CW ID does not overlap a modem transmission.

## Parrot Mode
- [ ] Configured delay is respected.
- [ ] Blocked callsigns are filtered before retransmission.
- [ ] Same callsign and payload are suppressed within the debounce window.
- [ ] Different callsigns or payloads are not incorrectly suppressed.
- [ ] A message can be repeated again after debounce expiry.
- [ ] Zero debounce allows repeats.
- [ ] Backgrounding during the delay cancels the pending repeat and permits a later retry.
- [ ] Backgrounding during active retransmission stops audio and permits a later retry.
- [ ] App returns to Listening after a completed or canceled repeat.
- [ ] Two-node loop test does not create continuous retransmission. Record any loop behavior; no hop-count feature is implemented.

## GPS insertion and notifications
- [ ] Fresh location is inserted into the open composer and remains editable.
- [ ] Approximate/coarse location works when fine location is not granted.
- [ ] Denied permission or unavailable location leaves the message unchanged.
- [ ] Closing the composer or backgrounding RELAY cancels a pending location request.
- [ ] Incoming notification appears with sound and vibration enabled.
- [ ] Sound-only, vibration-only, both-off, and permission-denied cases behave as configured.

## Message history and exports
- [ ] Conversations group entries by callsign.
- [ ] Selecting an entry opens its text in the composer without transmitting.
- [ ] Full message log saves as a UTF-8 TXT file.
- [ ] Individual callsign conversation saves as a UTF-8 TXT file in chronological order.
- [ ] Canceling the document picker does not crash or clear the message log.
- [ ] Recreating the Activity while the picker is open does not create an empty export.

## Persistence and lifecycle
- [ ] Quick messages remain editable and persist after restart.
- [ ] CW ID settings and countdown persist after restart.
- [ ] Parrot delay, debounce, and blocked callsigns persist after restart.
- [ ] Notification preferences persist after restart.
- [ ] Backgrounding during ordinary modem TX stops audio, logs interruption, and restores outgoing text to the draft.
- [ ] Backgrounding during Parrot TX stops audio and logs interruption.
- [ ] Returning to the foreground restores Listening when no transmission is active.

## Known protocol limitation
- [ ] Do not mark delivery acknowledgements as passed: reliable ACKs are not implemented. The current modem format has no verified per-message ID or destination-address semantics.
