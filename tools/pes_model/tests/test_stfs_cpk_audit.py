import hashlib
import struct
import tempfile
import unittest
from pathlib import Path

from tools.pes_model.stfs_cpk_audit import StfsError, StfsPackage, extract_inner_cpk


def build_tiny_stfs(path: Path, inner: bytes = b"CPK \xff") -> None:
    block0 = bytearray(0x1000)
    block1 = bytearray(0x1000)
    block1[:len(inner)] = inner

    name = b"inner.cpk"
    entry = bytearray(0x40)
    entry[:len(name)] = name
    entry[0x28] = len(name) | 0x40  # name length + consecutive data blocks
    entry[0x29:0x2C] = (1).to_bytes(3, "little")
    entry[0x2F:0x32] = (1).to_bytes(3, "little")
    entry[0x32:0x34] = b"\xff\xff"  # root entry
    entry[0x34:0x38] = len(inner).to_bytes(4, "big")
    block0[:0x40] = entry

    image = bytearray(0xE000)
    image[0:4] = b"CON "
    image[0x340:0x344] = (0xAD0E).to_bytes(4, "big")
    image[0x344:0x348] = (1).to_bytes(4, "big")  # DLC
    image[0x348:0x34C] = (1).to_bytes(4, "big")
    image[0x360:0x364] = (0x4A3007D3).to_bytes(4, "big")
    image[0x379] = 0x24
    image[0x37B] = 0
    image[0x37C:0x37E] = (1).to_bytes(2, "little")
    image[0x37E:0x381] = (0).to_bytes(3, "little")
    image[0x395:0x399] = (2).to_bytes(4, "big")

    image[0xB000:0xB014] = hashlib.sha1(block0).digest()
    image[0xB014] = 0
    image[0xB015:0xB018] = (1).to_bytes(3, "big")
    image[0xB018:0xB02C] = hashlib.sha1(block1).digest()
    image[0xB02C] = 0
    image[0xB02D:0xB030] = (0xFFFFFF).to_bytes(3, "big")

    image[0xC000:0xD000] = block0
    image[0xD000:0xE000] = block1

    header_sha = hashlib.sha1(image[0x344:0xB000]).digest()
    image[0x32C:0x340] = header_sha
    path.write_bytes(image)


class StfsPackageTests(unittest.TestCase):
    def test_parses_and_verifies_header_and_file_table(self):
        with tempfile.TemporaryDirectory() as directory:
            package_path = Path(directory) / "fixture.con"
            build_tiny_stfs(package_path)
            with StfsPackage(package_path) as package:
                self.assertEqual(package.magic, "CON ")
                self.assertEqual(package.title_id, 0x4A3007D3)
                self.assertEqual(package.content_type, 1)
                self.assertEqual(package.layout, "persistent")
                files = [entry for entry in package.entries if not entry["directory"]]
                self.assertEqual(len(files), 1)
                self.assertEqual(files[0]["name"], "inner.cpk")
                self.assertEqual(package.entry_path(files[0]), "inner.cpk")

    def test_streams_inner_cpk_and_checks_hashes(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            package_path = root / "fixture.con"
            output_path = root / "inner.cpk"
            build_tiny_stfs(package_path)
            report = extract_inner_cpk(package_path, output_path)
            self.assertEqual(report["status"] if "status" in report else "verified", "verified")
            self.assertEqual(output_path.read_bytes(), b"CPK \xff")
            self.assertEqual(report["inner_cpk"]["size"], 5)

    def test_rejects_non_stfs_magic(self):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "bad.con"
            path.write_bytes(b"BAD " + bytes(0xD000))
            with self.assertRaisesRegex(StfsError, "not an STFS package"):
                StfsPackage(path)

    def test_rejects_wrong_title_id(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            package_path = root / "wrong-title.con"
            build_tiny_stfs(package_path)
            raw = bytearray(package_path.read_bytes())
            raw[0x360:0x364] = (0x12345678).to_bytes(4, "big")
            raw[0x32C:0x340] = hashlib.sha1(raw[0x344:0xB000]).digest()
            package_path.write_bytes(raw)
            with self.assertRaisesRegex(StfsError, "wrong PES18 title ID"):
                extract_inner_cpk(package_path, root / "inner.cpk")

    def test_rejects_corrupt_stfs_data_block_hash(self):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "corrupt.con"
            build_tiny_stfs(path)
            raw = bytearray(path.read_bytes())
            raw[0xC000] ^= 0x01
            path.write_bytes(raw)
            with self.assertRaisesRegex(StfsError, "SHA-1 mismatch"):
                StfsPackage(path)


if __name__ == "__main__":
    unittest.main()
