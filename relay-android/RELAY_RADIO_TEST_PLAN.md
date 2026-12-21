# RELAY 1.20 radio test plan

This plan covers the first real-radio validation of RELAY v1 direct messages and Parrot Mode. CI passing confirms the Java tests and Android APK build; it does **not** prove that two radios exchange the new modem modes correctly over the air.

## Test setup

- Install the same RELAY 1.20 debug APK on two Android devices.
- Use two compatible radios and a simplex channel/frequency both stations are authorized to use.
- Configure matching modem/audio settings on both devices.
- Set distinct station callsigns on the two RELAY installs.
- Start with Parrot Mode disabled on both stations.

Record the device model, Android version, radio model, carrier frequency, input/output audio rates, channel selection, carrier frequency setting, and noise-symbol setting for each station.

## A. Legacy compatibility

1. Leave the recipient field blank on Station A.
2. Send a short legacy message.
3. Confirm Station B receives it as ordinary text.
4. Confirm the legacy message path still works with RELAY v1 features enabled.

Expected: legacy traffic remains on the existing operation modes and is unaffected by the direct-message envelope.

## B. Direct message with ACK

1. On Station A, compose a message addressed to Station B's callsign.
2. Leave Request delivery confirmation checked.
3. Send a short ASCII message, then a message containing multibyte UTF-8 characters.
4. Confirm Station B displays each message once.
5. Confirm Station A receives a delivery confirmation for each matching message ID.

Expected: Station B only displays packets addressed to its callsign; ACK packets are not shown as chat; Station A marks delivery confirmed only after a matching ACK arrives.

## C. Address filtering and policy

1. Send a direct message addressed to a third callsign that is not Station B.
2. Confirm Station B does not display it and does not ACK it.
3. In FCC-format lock mode, try a non-standard destination and confirm the app rejects it.
4. In Open mode, try a custom alphanumeric destination within the modem's nine-character field.
5. Confirm the nine-character transport limit remains enforced in both modes.

Expected: misaddressed data is ignored; Open mode relaxes format recognition but does not exceed the modem field width.

## D. ACK disabled and retry/expiry behavior

1. Send a direct message with Request delivery confirmation unchecked.
2. Confirm Station B receives it and Station A does not create a pending delivery record.
3. For retry testing, send another message with ACK requested and prevent the ACK from reaching Station A while allowing the data to reach Station B.
4. Observe retries at approximately 30, 60, and 120 seconds after the prior transmission.
5. Confirm the message is eventually reported as unconfirmed, never delivered, if no ACK arrives.

Expected: four total transmissions at most (initial plus three retries); an interrupted retry does not consume an attempt; no false delivery confirmation.

## E. Restart persistence

1. Send a direct message with ACK requested.
2. Background or close Station A after the initial send but before the next retry.
3. Reopen RELAY.
4. Confirm the pending record is restored and the retry schedule resumes.
5. Repeat with an ACK arriving before the next retry; confirm the queued retry is skipped.

Expected: pending state survives app restart; a matching ACK removes the pending record.

## F. Parrot Mode

1. Enable Parrot Mode on a third RELAY station acting as the repeater.
2. Set a one-second repeat delay and a 60-second debounce window.
3. Send a direct message from Station A to Station B through the repeater.
4. Confirm the repeater forwards the original packet unchanged and does not generate its own ACK.
5. Confirm Station B's ACK is forwarded back to Station A.
6. Send the same packet again within the debounce window and confirm it is suppressed.
7. Disable Parrot Mode while a repeat is waiting in its delay period; confirm it does not transmit.
8. Disable Parrot Mode during an active repeat; confirm transmission aborts and receive resumes.

Expected: one repeat per sender/payload within the debounce window; ACKs traverse the repeater unchanged; disabling Parrot Mode cancels delayed or active repeats.

## G. Boundary and regression checks

- Send a direct message at the 128-byte UTF-8 limit.
- Attempt one byte over the limit; the composer should prevent sending.
- Confirm blank-recipient broadcast still supports its legacy capacity.
- Confirm direct messages and delivery status appear under the peer's conversation.
- Reply from a conversation and confirm the recipient field is prefilled with that peer.
- Export the peer conversation to TXT and verify timestamps and message order.
- Confirm CW decoding, automatic CW ID, manual CW ID, and the CW contact book still operate while direct messaging is enabled.

## Results log

For each test, record pass/fail, both callsigns, radio/audio settings, approximate signal conditions, and any unexpected display or retry behavior. Keep failed cases with the corresponding RELAY log export and timestamp.
