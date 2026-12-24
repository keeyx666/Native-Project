from __future__ import annotations

import struct

MAGIC = b"CRILAYLA"
HEADER_SIZE = 0x10
ORIGINAL_HEADER_SIZE = 0x100
DEFAULT_MAX_OUTPUT = 64 * 1024 * 1024


class CrilaylaError(ValueError):
    """Invalid or unsupported CRILAYLA payload."""


class _ReverseBitReader:
    def __init__(self, data: bytes, start: int, end_exclusive: int):
        if start < 0 or end_exclusive < start or end_exclusive > len(data):
            raise CrilaylaError("compressed bitstream bounds are invalid")
        self._data = data
        self._cursor = end_exclusive - 1
        self._start = start
        self._pool = 0
        self._bits_left = 0

    def read(self, bit_count: int) -> int:
        if not 1 <= bit_count <= 16:
            raise CrilaylaError(f"unsupported bit read width: {bit_count}")
        value = 0
        produced = 0
        while produced < bit_count:
            if self._bits_left == 0:
                if self._cursor < self._start:
                    raise CrilaylaError("CRILAYLA bitstream ended before output was complete")
                self._pool = self._data[self._cursor]
                self._cursor -= 1
                self._bits_left = 8
            take = min(self._bits_left, bit_count - produced)
            value = (value << take) | (
                (self._pool >> (self._bits_left - take)) & ((1 << take) - 1)
            )
            self._bits_left -= take
            produced += take
        return value


def decompress_crilayla(
    payload: bytes,
    *,
    expected_size: int | None = None,
    max_output_size: int = DEFAULT_MAX_OUTPUT,
) -> bytes:
    """Decompress CRILAYLA to the original 0x100-byte header plus data body."""
    if max_output_size < ORIGINAL_HEADER_SIZE:
        raise CrilaylaError("configured output limit is smaller than the original header")
    if len(payload) < HEADER_SIZE + ORIGINAL_HEADER_SIZE:
        raise CrilaylaError("CRILAYLA payload is shorter than its fixed headers")
    if payload[:8] != MAGIC:
        raise CrilaylaError("CRILAYLA magic is missing")

    body_size, header_offset = struct.unpack_from("<II", payload, 8)
    if body_size > max_output_size - ORIGINAL_HEADER_SIZE:
        raise CrilaylaError(
            f"CRILAYLA output exceeds configured limit: body={body_size}, cap={max_output_size}"
        )
    total_size = ORIGINAL_HEADER_SIZE + body_size
    if expected_size is not None and total_size != expected_size:
        raise CrilaylaError(
            f"CRILAYLA size mismatch: header={total_size}, TOC ExtractSize={expected_size}"
        )

    # CRILAYLA's preserved source header is the final 0x100 bytes. The offset
    # in its 0x10-byte header is relative to the byte immediately after it.
    expected_header_offset = len(payload) - HEADER_SIZE - ORIGINAL_HEADER_SIZE
    if header_offset != expected_header_offset:
        raise CrilaylaError(
            "CRILAYLA original-header offset does not match the bounded payload layout"
        )
    header_start = HEADER_SIZE + header_offset
    header_end = header_start + ORIGINAL_HEADER_SIZE
    if header_start < HEADER_SIZE or header_end != len(payload):
        raise CrilaylaError("CRILAYLA original 0x100-byte header is outside payload bounds")

    output = bytearray(total_size)
    output[:ORIGINAL_HEADER_SIZE] = payload[header_start:header_end]
    if body_size == 0:
        return bytes(output)

    reader = _ReverseBitReader(payload, HEADER_SIZE, header_start)
    output_end = total_size - 1
    bytes_output = 0
    vle_widths = (2, 3, 5, 8)

    while bytes_output < body_size:
        destination = output_end - bytes_output
        if reader.read(1):
            distance = reader.read(13) + 3
            length = 3
            for width in vle_widths:
                part = reader.read(width)
                length += part
                if part != (1 << width) - 1:
                    break
            else:
                while True:
                    part = reader.read(8)
                    length += part
                    if part != 0xFF:
                        break

            if length > body_size - bytes_output:
                raise CrilaylaError("CRILAYLA back-reference overruns declared output size")
            source = destination + distance
            for _ in range(length):
                current_destination = output_end - bytes_output
                if source <= current_destination or source > output_end:
                    raise CrilaylaError("CRILAYLA back-reference points outside produced data")
                output[current_destination] = output[source]
                bytes_output += 1
                source -= 1
        else:
            output[destination] = reader.read(8)
            bytes_output += 1

    return bytes(output)


def extract_cpk_payload(
    stored: bytes,
    *,
    stored_size: int,
    extract_size: int,
    max_output_size: int = DEFAULT_MAX_OUTPUT,
) -> tuple[bytes, str]:
    """Pass through raw CPK data or decode only a verified CRILAYLA signature."""
    if stored_size != len(stored) or stored_size < 0 or extract_size < 0:
        raise CrilaylaError("CPK entry stored-size metadata mismatch")
    if extract_size > max_output_size:
        raise CrilaylaError(
            f"CPK entry output exceeds configured limit: size={extract_size}, cap={max_output_size}"
        )
    if stored_size == extract_size:
        return stored, "raw"
    if stored[:8] != MAGIC:
        raise CrilaylaError(
            "CPK entry is compressed (FileSize != ExtractSize) but is not CRILAYLA"
        )
    decoded = decompress_crilayla(
        stored, expected_size=extract_size, max_output_size=max_output_size
    )
    return decoded, "crilayla"
