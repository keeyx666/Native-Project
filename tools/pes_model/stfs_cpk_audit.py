#!/usr/bin/env python3
"""Read-only STFS/CON validator and single-inner-CPK extractor for PES 2018.

The layout and header field offsets follow the public PES2018 recomp STFS
reader (StfsHeader.kt, StfsLayout.kt, StfsPackage.kt), but this implementation
is independently bounded and streams one package at a time.
"""
from __future__ import annotations

import hashlib
import json
import math
import os
from pathlib import Path
import struct
import zlib

BLOCK = 0x1000
PER_TABLE = 0xAA
PER_LEVEL1 = 0x70E4
MAX_BLOCK = 0xFFFFFF
TITLE_ID = 0x4A3007D3
CONTENT_DLC = 1
MAX_FILE_TABLE_BLOCKS = 16


class StfsError(ValueError):
    pass


def be16(b: bytes, o: int) -> int:
    return struct.unpack_from(">H", b, o)[0]


def be16s(b: bytes, o: int) -> int:
    return struct.unpack_from(">h", b, o)[0]


def be24(b: bytes, o: int) -> int:
    return int.from_bytes(b[o:o + 3], "big")


def be32(b: bytes, o: int) -> int:
    return struct.unpack_from(">I", b, o)[0]


def le16(b: bytes, o: int) -> int:
    return struct.unpack_from("<H", b, o)[0]


def le24(b: bytes, o: int) -> int:
    return int.from_bytes(b[o:o + 3], "little")


def safe_inner_name(name: str) -> bool:
    return (
        bool(name)
        and name not in {".", ".."}
        and "/" not in name
        and "\\" not in name
        and "\x00" not in name
        and all(ord(ch) >= 0x20 for ch in name)
    )


class StfsPackage:
    def __init__(self, path: Path):
        self.path = path
        self.file = path.open("rb")
        self.size = path.stat().st_size
        self.magic = ""
        self.header_size = 0
        self.layout = ""
        self.content_type = 0
        self.metadata_version = 0
        self.title_id = 0
        self.display_name = ""
        self.block_separation = 0
        self.file_table_blocks = 0
        self.file_table_block = 0
        self.allocated_blocks = 0
        self.entries: list[dict[str, object]] = []
        try:
            self._parse_header()
        except Exception:
            self.close()
            raise

    def close(self) -> None:
        if not self.file.closed:
            self.file.close()

    def __enter__(self):
        return self

    def __exit__(self, exc_type, exc, tb):
        self.close()

    def read_at(self, offset: int, length: int) -> bytes:
        if offset < 0 or length < 0 or offset + length > self.size:
            raise StfsError(
                f"read out of bounds: offset=0x{offset:x}, length=0x{length:x}, size=0x{self.size:x}"
            )
        self.file.seek(offset)
        data = self.file.read(length)
        if len(data) != length:
            raise StfsError(f"short read at 0x{offset:x}: {len(data)}/{length}")
        return data

    def data_offset(self, block: int) -> int:
        if block < 0 or block > MAX_BLOCK:
            raise StfsError(f"STFS block {block} outside 24-bit range")
        if self.layout == "persistent":
            header_blocks, top_tables, duplicates = 11, 1, 1
        elif self.layout == "save":
            if block >= PER_LEVEL1:
                raise StfsError("SAVE STFS layout >= 0x70E4 blocks is not validated")
            header_blocks, top_tables, duplicates = 10, 2, 2
        else:
            raise StfsError(f"unsupported STFS layout {self.layout}")
        tables = 0
        if block >= PER_TABLE:
            tables += (block // PER_TABLE + 1) * duplicates
        if block >= PER_LEVEL1:
            tables += (block // PER_LEVEL1 + 1) * duplicates
        offset = (header_blocks + top_tables + block + tables) * BLOCK
        if offset + BLOCK > self.size:
            raise StfsError(f"STFS block {block} maps past package end")
        return offset

    def l0_offset(self, block: int) -> int:
        if block < 0 or block > MAX_BLOCK:
            raise StfsError("invalid STFS block for hash table")
        if block // PER_TABLE == 0:
            header_blocks = 11 if self.layout == "persistent" else 10
            return header_blocks * BLOCK
        return self.data_offset((block // PER_TABLE) * PER_TABLE) - (
            (1 if self.layout == "persistent" else 2) * BLOCK
        )

    def l0_record(self, block: int) -> tuple[bytes, int]:
        offset = self.l0_offset(block) + (block % PER_TABLE) * 0x18
        raw = self.read_at(offset, 0x18)
        return raw[:20], be24(raw, 0x15)

    def read_data_block(self, block: int) -> bytes:
        payload = self.read_at(self.data_offset(block), BLOCK)
        expected, _ = self.l0_record(block)
        actual = hashlib.sha1(payload).digest()
        if actual != expected:
            raise StfsError(
                f"STFS data block 0x{block:x} SHA-1 mismatch: "
                f"table={expected.hex()} actual={actual.hex()}"
            )
        return payload

    def _parse_header(self) -> None:
        if self.size < 0xC000 + BLOCK:
            raise StfsError("STFS package is too short for its header and first data block")
        head = self.read_at(0, 0x1000)
        self.magic = head[:4].decode("latin-1")
        if self.magic not in {"CON ", "LIVE", "PIRS"}:
            raise StfsError(f"not an STFS package: magic {self.magic!r}")

        self.header_size = be32(head, 0x340)
        if self.header_size == 0xAD0E:
            self.layout = "persistent"
            header_blocks, top_tables = 11, 1
        elif self.header_size == 0x971A:
            self.layout = "save"
            header_blocks, top_tables = 10, 2
        else:
            raise StfsError(f"unsupported STFS header hash layout 0x{self.header_size:x}")
        if math.ceil(self.header_size / BLOCK) != header_blocks:
            raise StfsError("STFS header size does not match the expected layout")
        self.content_type = be32(head, 0x344)
        self.metadata_version = be32(head, 0x348)
        self.title_id = be32(head, 0x360)
        self.display_name = head[0x411:0x511].decode("utf-16-be", "replace").split("\x00", 1)[0].strip()
        if head[0x379] != 0x24:
            raise StfsError(f"invalid volume descriptor size 0x{head[0x379]:02x}")
        self.block_separation = head[0x37B]
        self.file_table_blocks = le16(head, 0x37C)
        self.file_table_block = le24(head, 0x37E)
        self.allocated_blocks = be32(head, 0x395)
        if not 1 <= self.file_table_blocks <= MAX_FILE_TABLE_BLOCKS:
            raise StfsError(f"file table block count {self.file_table_blocks} outside 1..{MAX_FILE_TABLE_BLOCKS}")
        if self.allocated_blocks <= 0:
            raise StfsError("STFS allocated block count is zero")
        if self.file_table_block + self.file_table_blocks > self.allocated_blocks:
            raise StfsError("STFS file table exceeds allocated blocks")
        if self.layout == "save" and self.allocated_blocks > PER_LEVEL1:
            raise StfsError("SAVE STFS package exceeds validated block range")

        first_table = (header_blocks + top_tables - top_tables) * BLOCK
        first_table = (header_blocks) * BLOCK
        stored_header_sha = self.read_at(0x32C, 20)
        actual_header_sha = hashlib.sha1(self.read_at(0x344, first_table - 0x344)).digest()
        if actual_header_sha != stored_header_sha:
            raise StfsError("STFS header SHA-1 mismatch")

        table = bytearray()
        for i in range(self.file_table_blocks):
            table.extend(self.read_data_block(self.file_table_block + i))
        self.entries = self._parse_file_table(bytes(table))
        if not self.entries:
            raise StfsError("STFS file table is empty")
        self._validate_entries()
        # Independently confirm that the top hash table maps data block 0.
        self.read_data_block(0)

    def _parse_file_table(self, data: bytes) -> list[dict[str, object]]:
        entries = []
        for offset in range(0, len(data) - 0x3F, 0x40):
            raw = data[offset:offset + 0x40]
            if raw[0] == 0:
                break
            flags = raw[0x28]
            name_length = flags & 0x3F
            if not 1 <= name_length <= 0x28:
                raise StfsError(f"invalid STFS file-table name length {name_length}")
            name = raw[:name_length].decode("latin-1")
            if not safe_inner_name(name):
                raise StfsError(f"unsafe STFS file-table name {name!r}")
            entry = {
                "index": len(entries),
                "name": name,
                "flags": flags,
                "consecutive": bool(flags & 0x40),
                "directory": bool(flags & 0x80),
                "blocks": le24(raw, 0x29),
                "start": le24(raw, 0x2F),
                "parent": be16s(raw, 0x32),
                "size": be32(raw, 0x34),
            }
            entries.append(entry)
        return entries

    def _validate_entries(self) -> None:
        for entry in self.entries:
            parent = int(entry["parent"])
            if parent < -1 or parent >= len(self.entries):
                raise StfsError(f"bad parent index {parent} on {entry['name']}")
            if entry["directory"]:
                continue
            blocks = int(entry["blocks"])
            size = int(entry["size"])
            start = int(entry["start"])
            if blocks == 0 and size:
                raise StfsError(f"{entry['name']} has bytes but no STFS data blocks")
            if blocks and start >= self.allocated_blocks:
                raise StfsError(f"{entry['name']} start block beyond allocated range")
            if entry["consecutive"] and start + blocks > self.allocated_blocks:
                raise StfsError(f"{entry['name']} consecutive blocks exceed allocated range")
            if size > blocks * BLOCK:
                raise StfsError(f"{entry['name']} size exceeds its declared block count")
        # Parent chains must be acyclic and point to directory entries.
        for entry in self.entries:
            seen = set()
            current = entry
            while int(current["parent"]) >= 0:
                index = int(current["parent"])
                if index in seen:
                    raise StfsError(f"STFS parent cycle at entry {index}")
                seen.add(index)
                parent_entry = self.entries[index]
                if not parent_entry["directory"]:
                    raise StfsError(f"STFS parent entry {index} is not a directory")
                current = parent_entry

    def entry_path(self, entry: dict[str, object]) -> str:
        parts = [str(entry["name"])]
        current = entry
        seen = {int(entry["index"])}
        while int(current["parent"]) >= 0:
            parent_index = int(current["parent"])
            if parent_index in seen:
                raise StfsError("STFS parent cycle")
            seen.add(parent_index)
            current = self.entries[parent_index]
            parts.append(str(current["name"]))
        parts.reverse()
        return "/".join(parts)

    def stream_entry(self, entry: dict[str, object], output: Path) -> dict[str, object]:
        if entry["directory"]:
            raise StfsError("cannot stream STFS directory entry")
        remaining = int(entry["size"])
        block = int(entry["start"])
        blocks = int(entry["blocks"])
        seen = set()
        digest = hashlib.sha256()
        crc = 0
        written = 0
        output.parent.mkdir(parents=True, exist_ok=True)
        with output.open("wb") as sink:
            for _ in range(blocks):
                if remaining <= 0:
                    break
                if block in seen:
                    raise StfsError(f"STFS data block chain loop at {block}")
                seen.add(block)
                payload = self.read_data_block(block)
                take = min(BLOCK, remaining)
                sink.write(payload[:take])
                digest.update(payload[:take])
                crc = zlib.crc32(payload[:take], crc)
                written += take
                remaining -= take
                if remaining <= 0:
                    break
                if entry["consecutive"]:
                    block += 1
                else:
                    _, next_block = self.l0_record(block)
                    if next_block == MAX_BLOCK:
                        raise StfsError(f"STFS chain ended before {entry['name']} was complete")
                    if next_block >= self.allocated_blocks:
                        raise StfsError(f"STFS next block {next_block} outside allocated range")
                    block = next_block
        if remaining != 0 or written != int(entry["size"]):
            output.unlink(missing_ok=True)
            raise StfsError(f"{entry['name']} truncated: wrote {written}/{entry['size']}")
        return {
            "size": written,
            "sha256": digest.hexdigest(),
            "crc32": f"{crc & 0xFFFFFFFF:08X}",
            "blocks_read": len(seen),
        }


    def _advance_block(self, entry: dict[str, object], block: int) -> int:
        if entry["consecutive"]:
            next_block = block + 1
        else:
            _, next_block = self.l0_record(block)
        if next_block == MAX_BLOCK or next_block >= self.allocated_blocks:
            raise StfsError(f"STFS block chain ended or escaped allocation after block {block}")
        return next_block

    def read_entry_range(self, entry: dict[str, object], offset: int, length: int) -> bytes:
        size = int(entry["size"])
        if offset < 0 or length < 0 or offset + length > size:
            raise StfsError(f"inner-file range {offset}+{length} exceeds {size}")
        if length == 0:
            return b""
        first_index = offset // BLOCK
        last_index = (offset + length - 1) // BLOCK
        block = int(entry["start"])
        seen = set()
        for _ in range(first_index):
            if block in seen:
                raise StfsError("STFS block chain loop while seeking inner-file range")
            seen.add(block)
            block = self._advance_block(entry, block)
        output = bytearray()
        cursor = offset
        for logical_index in range(first_index, last_index + 1):
            if block in seen:
                raise StfsError("STFS block chain loop while reading inner-file range")
            seen.add(block)
            payload = self.read_data_block(block)
            begin = cursor % BLOCK
            take = min(BLOCK - begin, offset + length - cursor)
            output.extend(payload[begin:begin + take])
            cursor += take
            if logical_index < last_index:
                block = self._advance_block(entry, block)
        if len(output) != length:
            raise StfsError(f"short inner-file range: {len(output)}/{length}")
        return bytes(output)

    def hash_entry(self, entry: dict[str, object]) -> dict[str, object]:
        remaining = int(entry["size"])
        block = int(entry["start"])
        blocks = int(entry["blocks"])
        digest = hashlib.sha256()
        crc = 0
        seen = set()
        bytes_read = 0
        for logical_index in range(blocks):
            if remaining <= 0:
                break
            if block in seen:
                raise StfsError("STFS block chain loop while hashing inner file")
            seen.add(block)
            payload = self.read_data_block(block)
            take = min(BLOCK, remaining)
            digest.update(payload[:take])
            crc = zlib.crc32(payload[:take], crc)
            remaining -= take
            bytes_read += take
            if remaining > 0 and logical_index + 1 < blocks:
                block = self._advance_block(entry, block)
        if remaining != 0:
            raise StfsError(f"inner file ended {remaining} bytes early")
        return {
            "size": bytes_read,
            "sha256": digest.hexdigest(),
            "crc32": f"{crc & 0xFFFFFFFF:08X}",
            "blocks_read": len(seen),
        }


def extract_inner_cpk(package_path: Path, output_cpk: Path) -> dict[str, object]:
    with StfsPackage(package_path) as package:
        if package.magic not in {"CON ", "LIVE", "PIRS"}:
            raise StfsError("unrecognized STFS magic")
        if package.title_id != TITLE_ID:
            raise StfsError(f"wrong PES18 title ID 0x{package.title_id:08X}")
        if package.content_type != CONTENT_DLC:
            raise StfsError(f"not DLC content type: 0x{package.content_type:X}")
        files = [entry for entry in package.entries if not entry["directory"]]
        if len(files) != 1:
            raise StfsError(f"expected one inner file in DLC STFS package, found {len(files)}")
        inner = files[0]
        inner_name = str(inner["name"])
        if not inner_name.lower().endswith(".cpk"):
            raise StfsError(f"expected inner CPK, found {inner_name}")
        if int(inner["size"]) <= 0:
            raise StfsError("inner CPK is empty")

        extraction = package.stream_entry(inner, output_cpk)
        with output_cpk.open("rb") as stream:
            magic = stream.read(5)
        if len(magic) < 5 or magic[:4] != b"CPK " or magic[4] not in (0x00, 0xFF):
            output_cpk.unlink(missing_ok=True)
            raise StfsError(f"inner file {inner_name} has invalid CPK magic/variant {magic.hex()}")
        return {
            "stfs_magic": package.magic,
            "header_size": f"0x{package.header_size:04X}",
            "layout": package.layout,
            "content_type": package.content_type,
            "metadata_version": package.metadata_version,
            "title_id": f"0x{package.title_id:08X}",
            "display_name": package.display_name,
            "allocated_blocks": package.allocated_blocks,
            "file_table_blocks": package.file_table_blocks,
            "file_table": [
                {
                    "path": package.entry_path(entry),
                    "directory": bool(entry["directory"]),
                    "size": int(entry["size"]),
                    "blocks": int(entry["blocks"]),
                    "start_block": int(entry["start"]),
                    "consecutive": bool(entry["consecutive"]),
                }
                for entry in package.entries
            ],
            "inner_cpk_name": inner_name,
            "inner_cpk": extraction,
            "inner_cpk_magic": magic.decode("latin-1"),
        }


def main() -> int:
    import argparse
    parser = argparse.ArgumentParser()
    parser.add_argument("package", type=Path)
    parser.add_argument("--output-cpk", type=Path, required=True)
    parser.add_argument("--output-json", type=Path, required=True)
    args = parser.parse_args()
    try:
        report = extract_inner_cpk(args.package, args.output_cpk)
    except Exception as exc:
        report = {"status": "failed", "error": str(exc)}
        args.output_json.parent.mkdir(parents=True, exist_ok=True)
        args.output_json.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
        print(json.dumps(report))
        return 2
    report["status"] = "verified"
    args.output_json.parent.mkdir(parents=True, exist_ok=True)
    args.output_json.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(json.dumps({"status": report["status"], "inner_cpk_name": report["inner_cpk_name"], "sha256": report["inner_cpk"]["sha256"]}))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
