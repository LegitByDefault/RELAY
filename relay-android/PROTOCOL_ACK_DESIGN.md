# RELAY delivery acknowledgement protocol

Status: **Direct-message transmission, receive filtering, automatic ACK replies, persistent pending-delivery tracking, bounded retries, and delivery expiry are implemented and CI-build-verified. Over-the-air interoperability has not yet been verified.**

## Transport compatibility

- Legacy broadcast text continues to use modem operation modes 14–16 unchanged.
- The composer keeps the recipient field optional. A blank recipient uses the legacy broadcast path.
- A populated recipient uses a RELAY v1 envelope and requires a compatible updated RELAY peer.
- RELAY v1 uses operation modes 17–19 for 85-, 128-, and 170-byte modem payload capacities.
- Older decoders reject unknown nonzero modes 17–19; they should ignore these packets rather than display control data as chat.

## RELAY v1 envelope

The Java codec implements a fixed-width envelope. Decoding requires all bytes after the CRC to be zero, matching the modem's zero-padding convention and preventing hidden trailing data.

| Field | Bytes | Meaning |
|---|---:|---|
| Magic/version | 4 | Literal `RLY1` |
| Type | 1 | `D` data or `A` acknowledgement |
| Flags | 1 | `1` requests ACK; `0` does not |
| Destination | 9 | Uppercase A–Z/0–9 callsign, space-padded |
| Message ID | 20 | Uppercase Base32 identifier |
| Body length | 3 | Decimal UTF-8 byte count, 000–128 |
| Body | 0–128 | UTF-8 message bytes; NUL prohibited |
| CRC | 4 | Uppercase hexadecimal CRC-16/CCITT-FALSE |

Fixed overhead is 42 bytes, leaving up to 128 UTF-8 message bytes in a 170-byte modem payload. ACK packets have an empty body and flags set to zero. The sender callsign remains in the existing modem header.

The 20-character Base32 field has a 100-bit namespace. `RelayMessageId` generates IDs using `SecureRandom`; IDs are generated per outgoing packet and do not require persistent counter state.

## Direct-message and ACK behavior

1. The composer accepts a destination callsign and enforces the 128-byte UTF-8 body limit for direct packets.
2. Delivery confirmation is requested by default for direct messages, but the checkbox can be cleared.
3. The app registers the pending packet before the initial transmission begins with attempt count zero and synchronously commits that pending record to SharedPreferences. If the commit fails, RELAY removes the in-memory record, makes a best-effort rollback commit, and refuses to start transmission. The initial attempt and its response deadline are committed only after the complete AudioTrack playback marker is reached; an interrupted initial transmission remains pending and is made eligible for a prompt full retry.
4. The receiver accepts data only when the envelope destination matches its configured station callsign.
5. If the request flag is set, the receiver queues an ACK addressed to the original sender and containing the exact original message ID.
6. ACK frames do not request ACKs and are not shown as ordinary chat.
7. ACK correlation requires the modem sender to match the intended peer, the ACK destination to match the local station, and the message ID to match a pending record.
8. Duplicate data frames are acknowledged again but displayed/notified only once per sender and message ID within the bounded receive cache.
9. A repeater validates RELAY v1 frames and forwards the original payload unchanged. It does not generate end-station ACKs.
10. Receiver ACK control frames are held in a bounded 32-entry FIFO. The queue is persisted in SharedPreferences, validates the complete ACK envelope on restore, and deduplicates by destination plus message ID. An ACK remains at the queue head until the AudioTrack playback marker confirms the complete transmission; interrupted sends therefore remain eligible for retry.

## Pending delivery, retry, and expiry

- Pending sender-side delivery records and receiver-side ACK control frames are stored in SharedPreferences and restored when RELAY starts. Restored ACKs observe a fresh two-second turnaround delay before transmission.
- The tracker is bounded to 128 pending messages and rejects duplicate message IDs rather than replacing existing records.
- The original immutable packet is retransmitted after 30, 60, and 120 seconds: four total transmissions including the initial send.
- A retry is marked in-flight when claimed, but the attempt count and next response deadline are committed only after the AudioTrack playback marker confirms the complete retry frame.
- If app pause or audio failure interrupts the retry, the in-flight claim is cleared and the retry is rescheduled promptly without consuming an attempt. If the process dies while a retry is claimed, restore recognizes the in-flight snapshot and makes it due after a short recovery delay. This deliberately favors a possible duplicate over silently skipping a retry; receiver-side message-ID deduplication suppresses duplicate display/notification.
- The tracker continues to read the earlier five-field preference format and the current six-field format, so the retry-state addition does not discard pending deliveries from an older installed build.
- After the final retry's 120-second response window, the record expires and RELAY reports that confirmation was not received. It never marks an unacknowledged message delivered.
- ACK replies take priority over scheduled retries. Queued ACKs and already-due retries also take priority over scheduled CW IDs, so station identification does not hold up delivery control traffic.
- The receive duplicate cache is bounded to 512 entries with a six-hour in-memory retention window.

## Validation and limitations

- Java codec tests cover envelope validation, CRC, UTF-8, padding, malformed frames, and operation-mode boundaries.
- Delivery tracker tests cover ACK identity matching, duplicate IDs, persistence/restore, bounded backoff, interrupted retries, and expiry.
- Native encoder/decoder support for modes 17–19 has passed Android CI builds.
- The current CI workflow runs regression tests and builds the debug APK.
- **No two-radio over-the-air test has yet verified the full data → ACK → delivered sequence.** Native round-trip, two-station, and repeater-path tests remain required before treating interoperability as proven.
- CRC detects accidental corruption; callsign headers and ACKs are not cryptographically authenticated. A matching ACK is a delivery receipt, not proof of identity or a security guarantee.
