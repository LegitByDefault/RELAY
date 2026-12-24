# RELAY 1.27 device-test checklist

Use this after installing a debug APK built from the commit being tested. Debug builds install as a separate `com.legitbydefault.relay.debug` package and display as RELAY TEST, so they can coexist with an existing RELAY installation without replacing its data. They are isolated test installs; settings and message history are not shared with the normal RELAY package. Record the commit SHA and APK SHA-256 with the results. CI tests are not hardware verification.

## Operator-first controls and menu layout
- [ ] The two-row category bar shows OPERATE, MESSAGES, RECEIVE, REPEATER, TRANSMIT, AUDIO / PTT, STATION, PREFERENCES, HELP, and ADVANCED without horizontal scrolling.
- [ ] Operate opens a compact panel with listening, Compose, Ping, manual CW ID, Parrot Mode, recent transcription, and CW contacts.
- [ ] The operator summary accurately tracks RX Listening/Paused, Parrot Mode On/Off, and TX Active/Idle while controls are changed and transmissions start/finish.
- [ ] Single-choice settings use radio controls; independent toggles use checkboxes.
- [ ] Audio / PTT is grouped into transmit audio, receive audio, push-to-talk, and diagnostics sections.
- [ ] Disabled actions appear disabled and cannot be invoked.

## Installation and identity
- [ ] Installs and launches without crashing.
- [ ] Test build appears as RELAY TEST; About shows developer LegitByDefault and retained modem attribution. Confirm it is the separate .debug package and the existing RELAY app and its history remain installed.
- [ ] Main header shows RE in bold white and LAY in bold red.
- [ ] Blue QRA / CWID button starts the configured manual CW identification.
- [ ] Red STOP TX button appears only during an active modem/CW transmission; tapping it stops the current audio and releases PTT.
- [ ] Stopping an ACK-requesting direct message cancels its associated automatic retries; queued acknowledgement control packets remain safely queued.
- [ ] Status strip returns to Listening or Listening Paused after completed or stopped transmission.
- [ ] Sent messages show a blue dot; received messages a white dot; delivery confirmations a green dot; failed/no-confirmation entries a red dot; awaiting-confirmation entries keep their existing appearance.
- [ ] Main status strip displays white text on red against the black interface and reports operating state clearly.
- [ ] Operator summary remains visible and correctly reports RX Listening/Paused, Parrot Mode On/Off, and TX Active/Idle.
- [ ] Launcher icon is the supplied red-and-white mark on black.
- [ ] Existing settings and message history survive an app update.

## Permissions and startup
- [ ] Microphone permission is requested and the app enters Listening.
- [ ] Denying microphone permission produces a clear status instead of a crash.
- [ ] Notification permission is requested on Android 13+.
- [ ] Location permission is requested only after tapping Insert GPS Location.
- [ ] If Android Location Services are off, RELAY offers to open system Location settings; after enabling them manually, tapping Insert GPS Location again inserts coordinates.
- [ ] Confirm RELAY does not silently toggle the device-wide Location setting or turn it off on exit.

## External audio interface and PTT
- [ ] System-default input/output route works with the built-in phone microphone and speaker.
- [ ] Confirm that modem and CW playback actually use the selected physical output device, not merely that Android accepted the preferred-device request; verify behavior during connection, disconnection, and reconnection.
- [ ] 3.5 mm headset microphone input is selected and carries modem/CW/spoken-callsign receive audio.
- [ ] 3.5 mm headset/headphone output is selected and carries modem/CW transmit audio.
- [ ] USB audio interface input and output are selected independently and both work.
- [ ] Removing a selected audio device falls back to Android routing; reconnecting it reapplies the selected route.
- [ ] With an explicit 3.5 mm/USB/phone-speaker output selected, a missing or rejected route blocks modem, ACK/retry, and CW transmission instead of silently using another output.
- [ ] Removing the active selected output during modem TX aborts an incomplete packet and preserves it for retry; a packet whose playback marker completed is recorded as complete.
- [ ] Removing the active selected output during CW ID stops it, releases USB PTT, and preserves a manual ID request.
- [ ] If the CW AudioTrack rejects the selected output route, no CW audio or PTT keying occurs and the manual ID request remains pending.
- [ ] Reconnecting the selected output or switching to System Default resumes held queued transmissions.
- [ ] Changing input route marks a spoken-recognition discontinuity without opening a second recorder.
- [ ] With PTT set to Off, RELAY does not toggle USB serial lines; manual PTT and interface-controlled VOX can be used.
- [ ] USB serial device discovery lists the intended adapter and Android permission can be granted.
- [ ] USB Serial RTS PTT keys the radio before modem and CW audio; the configured 120 ms key-up lead is sufficient.
- [ ] USB Serial DTR PTT works on an adapter/radio cable wired for DTR control.
- [ ] Active-high and active-low polarity settings are tested only with a safe dummy load or otherwise controlled setup.
- [ ] PTT releases after a completed modem transmission and CW ID.
- [ ] PTT releases after interrupted/aborted transmission and when RELAY backgrounds or closes.
- [ ] Disconnecting the USB serial PTT adapter during modem/CW transmission aborts the transmission and releases control as safely as the hardware permits.
- [ ] Selecting USB serial PTT with no compatible/connected device blocks transmit rather than sending unkeyed audio.
- [ ] Reconnecting the selected adapter restores the configured PTT route; duplicate matching devices require explicit selection.
- [ ] Test with an audio-only VOX interface while app-controlled PTT remains Off.

**Not covered by generic USB serial PTT:** vendor-specific CAT, CM108 GPIO PTT, dedicated stereo PTT-tone injection, and proprietary RoIP/network control. Test these only when a supported device-specific implementation exists.

## COFDM text modem
- [ ] Ping transmits and is recognized by a second compatible endpoint.
- [ ] Short, medium, and 170-byte messages decode correctly.
- [ ] Callsign and timestamp are correct on received and transmitted entries.
- [ ] UTF-8 text survives encode/decode without truncation or broken characters.
- [ ] RX/TX channel and sample-rate selections behave as configured.
- [ ] Spectrum/spectrogram can be opened and closed without interrupting normal receive.


## RELAY v1 direct-message delivery and ACK
- [ ] Install the same test build on two compatible Android/radio stations; use distinct station callsigns and verify each is configured correctly.
- [ ] Send a short direct message with the ACK option enabled (default); verify the recipient receives it once and the sender reports delivery only after a valid ACK is received.
- [ ] Verify the recipient's ACK is sent only after the received message has been durably saved; restart the recipient after receipt and confirm the message remains in history.
- [ ] Verify the sender retains a pending delivery record across an app restart before ACK receipt and retries only within the configured bounded retry policy.
- [ ] Confirm a failed/absent ACK never causes the sender to mark the message delivered.
- [ ] Send a direct message with the ACK option unchecked; verify the message sends without creating an ACK-tracked delivery state.
- [ ] Send a broadcast message; verify it does not use direct-message ACK behavior.
- [ ] Confirm unrelated senders or mismatched message IDs cannot satisfy a pending delivery.

## CW decoder
- [ ] Decode a known callsign at 10, 20, 35, and 40 WPM.
- [ ] Test tones at 300, 350, 700, 1150, and 1200 Hz.
- [ ] Test left, right, and summed stereo input where supported.
- [ ] Noise-only audio does not produce a false callsign.
- [ ] Clear and disable controls reset/hide decoded text as expected.

## Spoken callsign recognition
- [ ] Enable spoken callsign recognition; the bundled offline model loads without a network connection.
- [ ] Confirm speech recognition uses the existing shared AudioRecord stream and does not open a second microphone.
- [ ] Recognize a compact GMRS callsign such as SYKE452.
- [ ] Recognize NATO spelling: “Sierra Yankee Kilo Echo Four Five Two.”
- [ ] Recognize ASR grouped suffix forms: “SYKE 452” and “SYKE-452.”
- [ ] Recognize individually spoken characters/digits: “S Y K E 4 5 2.”
- [ ] Recognize “ABCD for six three” as ABCD463 when GMRS or Unknown format is selected.
- [ ] Select GMRS, HAM, and Unknown from the direct Select Callsign Format dialog; each selection is reflected in the menu and applied to recognition.
- [ ] Recognize a US amateur callsign such as KL4RCS, including NATO spelling.
- [ ] Confirm two independent finalized utterances of the same valid callsign within 30 seconds are required for acceptance.
- [ ] Confirm interim recognition hypotheses are never accepted as callsigns.
- [ ] Confirm duplicate callbacks from one utterance cannot count as the second observation; repeated mentions after confirmation do not generate repeated alerts/duplicate contact entries; the suppression cache remains bounded.
- [ ] Confirm an audio discontinuity clears an unconfirmed first observation and requires two fresh finalized utterances.
- [ ] Confirm a second matching utterance after 30 seconds does not confirm the first; it starts a new 30-second window.
- [ ] Confirm ordinary phrases such as “please call 452” do not create CALL452 as a candidate.
- [ ] Noise and ordinary conversation do not add false contacts.
- [ ] Confirm format recognition does not display or imply FCC license verification.
- [ ] Test model load, CPU/memory use, and stable operation during an extended receive session.
- [ ] Pause/resume and input-route changes do not reuse stale buffered audio or confirm across a discontinuity.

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
- [ ] Radio Audio Transcription keeps the five-entry live display; tapping it opens the most recent 25 timestamped entries in a scrollable overlay.
- [ ] Transcription history survives disabling/re-enabling the live panel and app restart.
- [ ] Manual transcription export saves a UTF-8 TXT file through Android's document picker.
- [ ] Automatic transcription export creates/updates the RELAY session TXT under app-specific Documents/RELAY; disabling the option stops updates.
- [ ] Clearing transcription history removes its local history and automatic export file.
- [ ] Clear Session allows independent selection of message/delivery history, transcription history, CW display, and recognized callsign contacts.
- [ ] Individual callsign conversation saves as a UTF-8 TXT file in chronological order.
- [ ] Canceling the document picker does not crash or clear the message log.
- [ ] Recreating the Activity while the picker is open does not create an empty export.

## Persistence and lifecycle
- [ ] Quick messages remain editable and persist after restart.
- [ ] Add two quick messages without manual line breaks; each remains a separate entry after saving and reopening the editor.
- [ ] Removing one quick message does not alter adjacent entries.
- [ ] Selecting a quick message highlights it; Use selected opens only that item in the composer.
- [ ] Text fields show a red blinking cursor on supported Android versions.
- [ ] CW ID settings and countdown persist after restart.
- [ ] Parrot delay, debounce, and blocked callsigns persist after restart.
- [ ] Notification preferences persist after restart.
- [ ] Backgrounding during ordinary modem TX stops audio, logs interruption, and restores outgoing text to the draft.
- [ ] Backgrounding during Parrot TX stops audio and logs interruption.
- [ ] Returning to the foreground restores Listening when no transmission is active.

## Known protocol limitation
- [ ] Verify RELAY v1 direct-message delivery and ACK interoperability between two compatible stations. ACK/retry logic is implemented in source, but must not be considered hardware-verified until the two-radio test passes.
- [ ] RELAY v1 is not cryptographically authenticated and has no network-wide hop-count/loop-prevention field.
