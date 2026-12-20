# RELAY delivery acknowledgement protocol — design investigation

Status: **not implemented; protocol design only**

## Findings from the current modem source

- The COFDM header carries a base-37 callsign and an operation-mode value. The decoder validates the header with a CRC before staging the callsign and mode.
- The header does not carry a destination callsign or a per-message identifier.
- The text payload is a zero-terminated byte string. The encoder selects one of three payload modes (680, 1024, or 1360 data bits) based on payload length; the decoder restores a 170-byte payload buffer.
- The current receive path exposes the decoded callsign and payload as a received text message. There is no modem-level receipt or return-path correlation mechanism.

## Why a simple ACK is unsafe

Sending a second ordinary text message such as "ACK" after every received message is not a delivery receipt:
- It cannot unambiguously identify which message is being acknowledged.
- It cannot identify the intended recipient on a shared channel.
- Acknowledgements could themselves be acknowledged or repeated, creating ACK storms and Parrot Mode loops.
- A third station could mistake an unrelated ACK for its own receipt.
- A delayed ACK could be associated with a newer message from the same callsign.

## Compatibility constraint

A fully transparent, reliable ACK cannot be added solely in the Android UI while preserving the existing wire format. Existing header metadata has no destination or message ID. A new packet type or envelope therefore needs explicit protocol-version semantics.

A printable prefix inside the existing text payload would be visible as ordinary text to older clients and is not a transparent compatibility solution. Reusing an existing operation mode without updating all decoders would cause legacy decoders to reject or misinterpret the frame.

## Requirements for a safe protocol revision

1. Define an explicit versioned data/ACK packet type.
2. Include a source identity, destination identity, and sufficiently large message ID.
3. Bind the ACK to the exact source, destination, and message ID; never acknowledge an ACK.
4. Define retry limits, timeout behavior, duplicate suppression, and expiry.
5. Define how legacy nodes behave: ignore unsupported packet types without displaying corrupted text or retransmitting them.
6. Keep delivery state distinct from "transmission completed" and "heard by another receiver".
7. Add codec-level encode/decode tests, collision and duplicate tests, and multi-node loop tests before enabling automatic ACKs.
8. Make ACK behavior opt-in until interoperability is demonstrated.

## Recommendation

Do not ship automatic ACKs in the current protocol. First introduce and test a versioned packet envelope with explicit message and ACK types. Keep the current text packet format unchanged for legacy traffic. Only claim "delivered" after a matching ACK has been decoded; otherwise show "sent" or "unconfirmed".
