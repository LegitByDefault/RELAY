# RELAY delivery acknowledgement protocol — design and codec foundation

Status: **Java envelope codec, secure message-ID generator, and initial receive filtering implemented; native modes 17–19 build-verified; ACK generation/correlation and over-the-air delivery remain unimplemented**

## Existing modem findings

- The COFDM header carries a base-37 sender callsign and an 8-bit operation-mode value protected by header CRC/BCH.
- The current decoder accepts only operation modes 14–16 for text frames. It explicitly returns `STATUS_NOPE` for other nonzero modes.
- Existing payload capacities are 85, 128, and 170 bytes. The current encoder selects these modes from payload length.
- The header has no destination callsign or message identifier. Existing text packets are effectively broadcast.
- The current receive path treats successfully decoded payloads as user text; the repeater forwards decoded payloads without application-level ACK semantics.

## Proposed versioned mode allocation

Preserve modes 14–16 unchanged for legacy text. Reserve three new modes:

| Mode | Capacity | Purpose |
|---|---:|---|
| 17 | 85 bytes | Short RELAY v1 envelope |
| 18 | 128 bytes | Medium RELAY v1 envelope |
| 19 | 170 bytes | Long RELAY v1 envelope |

Legacy decoders currently reject unknown nonzero modes. Updated RELAY decoders must explicitly accept 17–19. This provides a clean legacy ignore behavior rather than showing control packets as text.

## RELAY v1 envelope

The Java codec implements this fixed-width envelope. Decoding also requires all bytes after the CRC to remain zero, matching the modem's zero-padding convention and preventing hidden trailing data:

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

Fixed overhead is 42 bytes, allowing up to 128 UTF-8 message bytes in the 170-byte modem payload. ACK packets have an empty body and flags set to zero. The sender callsign remains in the existing modem header.

The 20-character Base32 field has a 100-bit namespace. `RelayMessageId` generates IDs using `SecureRandom`; IDs are generated per outgoing packet and do not require persistent counter state.

## ACK and delivery rules

1. ACK only a data packet whose request flag is set and whose destination exactly matches the receiving station's configured callsign.
2. ACK destination is the original sender callsign; the ACK carries the exact original message ID.
3. ACK packets never request ACKs and are never acknowledged.
4. Duplicate data packets with the same sender, destination, and message ID are displayed once. If ACK was requested, resend the ACK so a lost receipt can be recovered.
5. Bound retries and use timeout plus randomized backoff.
6. Broadcast packets do not request ACKs.
7. Show `delivered` only after a matching ACK. Audio playback completion means `sent`; otherwise status remains `unconfirmed`.
8. Repeaters forward versioned packets but do not generate end-station ACKs. ACK frames may be forwarded once with duplicate suppression and must never trigger another ACK.
9. ACK behavior remains opt-in and requires a configured station callsign.

## Implementation sequence

1. **Completed:** Java envelope codec, including strict field validation, UTF-8 validation, CRC checking, fixed-width zero-padding, and proposed mode selection.
2. **Build-verified:** native encoder support for modes 17–19; preserve modes 14–16 selection and coding unchanged.
3. **Build-verified:** native decoder accepts modes 17–19 and uses the matching 85/128/170-byte polar-code configurations; operation mode was already exposed to Java.
4. **Completed:** cryptographically random 100-bit message-ID generation and exact mode-capacity boundary tests.
5. **Completed:** initial receive-path v1 discrimination and destination filtering; malformed v1 frames are dropped by the repeater rather than forwarded.
5. **Initial receive filtering implemented:** v1 data is shown only when addressed to the local callsign; ACK control frames and misaddressed packets are not shown as chat; malformed `RLY1` frames are not allowed to fall through as legacy text. Transparent repeaters validate v1 frames and forward the original payload unchanged.
6. Add outgoing pending-delivery records, bounded retries, and duplicate receive storage.
7. Add ACK generation and correlation, with explicit loop prevention.
8. Add native round-trip and multi-node/repeater tests before enabling ACKs.

## Why a plain-text "ACK" is not sufficient

A normal text reply cannot identify the exact message, destination, or retry attempt. It can be confused with another station's traffic, cause repeater loops, or falsely acknowledge the wrong message. A versioned envelope is required.

## Current safety boundary

The codec and message-ID generator are tested Java foundations. Native mode support compiles and the Android debug workflow passes, but the codec is not wired into transmission or reception. No automatic ACKs are sent, and no UI claims delivery confirmation. Existing RELAY traffic remains unchanged until packet routing, receive filtering, and interoperability tests are complete.


## Delivery-state foundation

`RelayDeliveryTracker` now provides a tested in-memory state machine for explicitly ACK-requesting direct packets:

- accepts only well-formed v1 data packets whose destination and ID match the tracked record;
- matches ACKs only when the ACK destination is the local station and the modem sender is the intended peer;
- retries the original immutable packet after 30, 60, and 120 second backoff intervals (four total transmissions);
- expires an unacknowledged record after the final response window without reporting it delivered;
- ignores duplicate, wrong-peer, and wrong-local-destination ACKs.

This is a Java foundation only. It is not yet connected to the UI, modem transmit queue, persistent storage, or incoming ACK receive path. The app must not show delivery confirmation until those integrations are complete.
