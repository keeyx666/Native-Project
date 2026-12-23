#!/usr/bin/env python3
"""Bounded PES 2018 PESX save-file decryption.

Implements the PESX stream transform described by the public pesXdecrypter
format reference. It validates all encrypted segment lengths before allocating
or decrypting payloads. It is research tooling only; it does not write game
saves or modify Android production code.
"""
from __future__ import annotations

from dataclasses import dataclass
import struct


PES18_MASTER_KEY = bytes.fromhex(
    "47 51 83 38 83 9E 85 3A "
    "FA 39 08 DC 86 AF 0C B5 "
    "C4 0E E4 E4 15 E3 CB 64 "
    "1B 8A F1 E5 2C BD 4D 1B "
    "A4 D6 A1 97 2C 4B D1 DA "
    "FA CD 7E B4 8A 18 C9 E8 "
    "C5 3E 1A 8B 19 45 01 F8 "
    "8B 85 97 8B 78 7B 3C 2E"
)
ENCRYPTION_HEADER_SIZE = 320
PES18_FILE_HEADER_SIZE = 208
MAX_DATA_BYTES = 64 * 1024 * 1024
MAX_LOGO_BYTES = 16 * 1024 * 1024
MAX_DESCRIPTION_BYTES = 4 * 1024 * 1024
MAX_SERIAL_UNITS = 65536
MASK32 = 0xFFFFFFFF


class PesxError(ValueError):
    """Invalid or unsupported PESX encrypted save data."""


class Mt19937:
    """MT19937 init_by_array + genrand_int32, using 32-bit unsigned arithmetic."""

    N = 624
    M = 397
    MATRIX_A = 0x9908B0DF
    UPPER_MASK = 0x80000000
    LOWER_MASK = 0x7FFFFFFF

    def __init__(self, key: bytes):
        if len(key) != 64:
            raise PesxError(f"PESX stream key must be 64 bytes, got {len(key)}")
        init_key = list(struct.unpack("<16I", key))
        self.mt = [0] * self.N
        self.mti = self.N + 1
        self._init_by_array(init_key)

    def _init_genrand(self, seed: int) -> None:
        self.mt[0] = seed & MASK32
        for i in range(1, self.N):
            previous = self.mt[i - 1]
            self.mt[i] = (1812433253 * (previous ^ (previous >> 30)) + i) & MASK32
        self.mti = self.N

    def _init_by_array(self, init_key: list[int]) -> None:
        self._init_genrand(19650218)
        i, j = 1, 0
        k = max(self.N, len(init_key))
        for _ in range(k):
            previous = self.mt[i - 1]
            self.mt[i] = (
                (self.mt[i] ^ ((previous ^ (previous >> 30)) * 1664525))
                + init_key[j] + j
            ) & MASK32
            i += 1
            j += 1
            if i >= self.N:
                self.mt[0] = self.mt[self.N - 1]
                i = 1
            if j >= len(init_key):
                j = 0
        for _ in range(self.N - 1):
            previous = self.mt[i - 1]
            self.mt[i] = (
                (self.mt[i] ^ ((previous ^ (previous >> 30)) * 1566083941)) - i
            ) & MASK32
            i += 1
            if i >= self.N:
                self.mt[0] = self.mt[self.N - 1]
                i = 1
        self.mt[0] = 0x80000000
        self.mti = self.N

    def next_u32(self) -> int:
        if self.mti >= self.N:
            mag01 = (0, self.MATRIX_A)
            for kk in range(self.N - self.M):
                y = (self.mt[kk] & self.UPPER_MASK) | (self.mt[kk + 1] & self.LOWER_MASK)
                self.mt[kk] = (self.mt[kk + self.M] ^ (y >> 1) ^ mag01[y & 1]) & MASK32
            for kk in range(self.N - self.M, self.N - 1):
                y = (self.mt[kk] & self.UPPER_MASK) | (self.mt[kk + 1] & self.LOWER_MASK)
                self.mt[kk] = (self.mt[kk + (self.M - self.N)] ^ (y >> 1) ^ mag01[y & 1]) & MASK32
            y = (self.mt[self.N - 1] & self.UPPER_MASK) | (self.mt[0] & self.LOWER_MASK)
            self.mt[self.N - 1] = (self.mt[self.M - 1] ^ (y >> 1) ^ mag01[y & 1]) & MASK32
            self.mti = 0
        y = self.mt[self.mti]
        self.mti += 1
        y ^= y >> 11
        y ^= (y << 7) & 0x9D2C5680
        y ^= (y << 15) & 0xEFC60000
        y ^= y >> 18
        return y & MASK32


def _rol32(value: int, shift: int) -> int:
    return ((value << shift) | (value >> (32 - shift))) & MASK32


def _ror32(value: int, shift: int) -> int:
    return ((value >> shift) | (value << (32 - shift))) & MASK32


def crypt_stream(data: bytes, key: bytes) -> bytes:
    """PESX cryptStream; symmetric XOR transform."""
    rng = Mt19937(key)
    c0, c1, c2, c3 = (rng.next_u32() for _ in range(4))
    out = bytearray(len(data))
    full_words = len(data) // 4
    for i in range(full_words):
        offset = i * 4
        word = struct.unpack_from("<I", data, offset)[0]
        c4 = rng.next_u32()
        struct.pack_into("<I", out, offset, (c4 ^ c3 ^ c2 ^ c1 ^ c0 ^ word) & MASK32)
        c0 = _ror32(c1, 15)
        c1 = _rol32(c2, 11)
        c2 = _rol32(c3, 7)
        c3 = _ror32(c4, 13)
    tail = len(data) & 3
    if tail:
        offset = full_words * 4
        rest = int.from_bytes(data[offset:], "little")
        rest ^= rng.next_u32() ^ c3 ^ c2 ^ c1 ^ c0
        out[offset:] = (rest & ((1 << (tail * 8)) - 1)).to_bytes(tail, "little")
    return bytes(out)


def _reverse_each_8_bytes(data: bytes) -> bytes:
    if len(data) != 64:
        raise PesxError("PES18 master key must be exactly 64 bytes")
    return b"".join(data[i:i + 8][::-1] for i in range(0, 64, 8))


def _xor_u64_words(data: bytes, value: int) -> bytes:
    if len(data) != 64:
        raise PesxError("PESX rolling key must be exactly 64 bytes")
    words = struct.unpack("<8Q", data)
    return struct.pack("<8Q", *(word ^ value for word in words))


def crypt_header(data: bytes, master_key: bytes) -> bytes:
    if len(data) != ENCRYPTION_HEADER_SIZE:
        raise PesxError("PESX encryption header must be exactly 320 bytes")
    header_key = bytearray(data[256:320])
    shuffled_master = _reverse_each_8_bytes(master_key)
    for i in range(64):
        header_key[i] ^= shuffled_master[i]
    result = bytearray(crypt_stream(data, bytes(header_key)))
    # The final key material is intentionally copied verbatim by the format.
    result[256:320] = data[256:320]
    return bytes(result)


@dataclass(frozen=True)
class PesxFile:
    encryption_header: bytes
    file_header: bytes
    description: bytes
    logo: bytes
    data: bytes
    serial: bytes
    data_size: int
    logo_size: int
    description_size: int
    serial_units: int
    file_type: str
    game_version: str


def decrypt_edit_file(
    encrypted: bytes,
    master_key: bytes = PES18_MASTER_KEY,
    *,
    require_edit_type: bool = False,
) -> PesxFile:
    """Decrypt one bounded PES18 PESX file and validate all declared segments."""
    if len(master_key) != 64:
        raise PesxError("PES18 master key length is invalid")
    minimum = ENCRYPTION_HEADER_SIZE + PES18_FILE_HEADER_SIZE
    if len(encrypted) < minimum:
        raise PesxError(f"PESX input is truncated: {len(encrypted)} < {minimum}")

    input_header = encrypted[:ENCRYPTION_HEADER_SIZE]
    encryption_header = crypt_header(input_header, master_key)
    rolling = bytearray(encryption_header[:64])
    repeated = encryption_header[64:256]
    for i, value in enumerate(repeated):
        rolling[i & 63] ^= value

    cursor = ENCRYPTION_HEADER_SIZE
    enc_file_header = encrypted[cursor:cursor + PES18_FILE_HEADER_SIZE]
    cursor += PES18_FILE_HEADER_SIZE
    file_header = crypt_stream(
        enc_file_header,
        _xor_u64_words(bytes(rolling), PES18_FILE_HEADER_SIZE),
    )
    if len(file_header) != PES18_FILE_HEADER_SIZE:
        raise PesxError("decrypted PESX file header has an invalid size")

    file_type_raw = file_header[144:176]
    game_version_raw = file_header[176:208]
    file_type = file_type_raw.split(b"\\x00", 1)[0].decode("ascii", "replace").strip()
    game_version = game_version_raw.split(b"\\x00", 1)[0].decode("ascii", "replace").strip()
    if require_edit_type and "EDIT" not in file_type.upper():
        raise PesxError(
            f"PESX file type is not EDIT: {file_type!r} "
            f"(input={len(encrypted)} bytes, version={game_version!r})"
        )

    data_size, logo_size, desc_size, serial_units = struct.unpack_from("<4I", file_header, 64)
    if data_size > MAX_DATA_BYTES:
        raise PesxError(
            f"PESX data segment too large: {data_size} "
            f"(input={len(encrypted)} bytes, logo={logo_size}, description={desc_size}, "
            f"serial_units={serial_units}, file_type={file_type!r}, version={game_version!r})"
        )
    if logo_size > MAX_LOGO_BYTES:
        raise PesxError(
            f"PESX logo segment too large: {logo_size} "
            f"(input={len(encrypted)} bytes, data={data_size}, description={desc_size}, "
            f"file_type={file_type!r}, version={game_version!r})"
        )
    if desc_size > MAX_DESCRIPTION_BYTES:
        raise PesxError(
            f"PESX description segment too large: {desc_size} "
            f"(input={len(encrypted)} bytes, data={data_size}, logo={logo_size}, "
            f"file_type={file_type!r}, version={game_version!r})"
        )
    if serial_units > MAX_SERIAL_UNITS:
        raise PesxError(
            f"PESX serial string too large: {serial_units} "
            f"(input={len(encrypted)} bytes, file_type={file_type!r}, version={game_version!r})"
        )
    serial_size = serial_units * 2
    expected_total = minimum + desc_size + logo_size + data_size + serial_size
    if expected_total != len(encrypted):
        raise PesxError(
            f"PESX segment lengths resolve to {expected_total} bytes, input has {len(encrypted)} "
            f"(data={data_size}, logo={logo_size}, description={desc_size}, "
            f"serial_units={serial_units}, file_type={file_type!r}, version={game_version!r})"
        )

    def take(size: int) -> bytes:
        nonlocal cursor
        value = encrypted[cursor:cursor + size]
        cursor += size
        return value

    description_enc = take(desc_size)
    logo_enc = take(logo_size)
    data_enc = take(data_size)
    serial_enc = take(serial_size)
    description = crypt_stream(description_enc, _xor_u64_words(bytes(rolling), 0))
    logo = crypt_stream(logo_enc, _xor_u64_words(bytes(rolling), 1))
    data = crypt_stream(data_enc, _xor_u64_words(bytes(rolling), 2))
    serial = crypt_stream(serial_enc, _xor_u64_words(bytes(rolling), 3))

    return PesxFile(
        encryption_header=encryption_header,
        file_header=file_header,
        description=description,
        logo=logo,
        data=data,
        serial=serial,
        data_size=data_size,
        logo_size=logo_size,
        description_size=desc_size,
        serial_units=serial_units,
        file_type=file_type,
        game_version=game_version,
    )


def encrypt_fixture(
    data: bytes,
    *,
    description: bytes = b"",
    logo: bytes = b"",
    serial: bytes = b"",
    master_key: bytes = PES18_MASTER_KEY,
    file_type: bytes = b"EDIT",
    game_version: bytes = b"PES 2018",
    encryption_header_plain: bytes | None = None,
) -> bytes:
    """Build a synthetic PESX test fixture; not used to modify real saves."""
    if len(serial) % 2:
        raise PesxError("serial fixture must have even byte length")
    if len(master_key) != 64:
        raise PesxError("master key length invalid")
    header_plain = bytearray(PES18_FILE_HEADER_SIZE)
    struct.pack_into("<4I", header_plain, 64, len(data), len(logo), len(description), len(serial) // 2)
    header_plain[144:144 + min(32, len(file_type))] = file_type[:32]
    header_plain[176:176 + min(32, len(game_version))] = game_version[:32]

    if encryption_header_plain is None:
        # Fixed deterministic key material for tests.
        encryption_header_plain = bytes((i * 13 + 7) & 0xFF for i in range(256)) + bytes((i * 29 + 3) & 0xFF for i in range(64))
    if len(encryption_header_plain) != ENCRYPTION_HEADER_SIZE:
        raise PesxError("synthetic encryption header length invalid")
    encryption_header_encrypted = crypt_header(encryption_header_plain, master_key)
    rolling = bytearray(encryption_header_plain[:64])
    for i, value in enumerate(encryption_header_plain[64:256]):
        rolling[i & 63] ^= value

    header_enc = crypt_stream(
        bytes(header_plain),
        _xor_u64_words(bytes(rolling), PES18_FILE_HEADER_SIZE),
    )
    desc_enc = crypt_stream(description, _xor_u64_words(bytes(rolling), 0))
    logo_enc = crypt_stream(logo, _xor_u64_words(bytes(rolling), 1))
    data_enc = crypt_stream(data, _xor_u64_words(bytes(rolling), 2))
    serial_enc = crypt_stream(serial, _xor_u64_words(bytes(rolling), 3))
    return encryption_header_encrypted + header_enc + desc_enc + logo_enc + data_enc + serial_enc
