import json
import struct
import tempfile
import unittest
from pathlib import Path

from tools.pes_model.pes18_x360_gani_probe import GaniProbeError, build_report, parse_gani


def pack_bits(fields):
    values = []
    for value, count in fields:
        values.extend((value >> i) & 1 for i in range(count))
    out = bytearray((len(values) + 7) // 8)
    for i, bit in enumerate(values):
        out[i >> 3] |= bit << (i & 7)
    return bytes(out)


def make_gani(channel_type=0, value_size=12, payload=None, frames=12):
    if payload is None:
        if channel_type in (0, 5):
            payload = pack_bits([(0, value_size), (value_size // 2, value_size), (value_size // 3, value_size), (0, 1), (0, 1), (0, 1)]) + b"\x00"
        else:
            payload = struct.pack("<3e", 0.0, 1.0, -2.0) + b"\x00"
    node_offset = 0x20
    motion_offset = node_offset + 0x70
    group_offset = 0x20
    group_pos = motion_offset + group_offset
    descriptor_pos = group_pos + 8
    data_start = descriptor_pos + 8
    total = data_start + len(payload)
    data = bytearray(total)
    # Outer X360 header and motion node marker.
    struct.pack_into(">III", data, 0, 0x0BFCA2D2, node_offset, total)
    data[node_offset + 0x30:node_offset + 0x36] = b"MOTION"
    # One track group, one channel, frame count, ticks-per-frame.
    struct.pack_into(">IIII", data, motion_offset, 1, 0, 0x01000001, frames)
    data[motion_offset + 16] = 10
    struct.pack_into(">I", data, motion_offset + 20, group_offset)
    # One track group and one 8-byte channel descriptor.
    struct.pack_into(">I", data, group_pos, 0x12345678)
    data[group_pos + 4] = 1
    relative_data_offset = data_start - descriptor_pos
    struct.pack_into(">IhBB", data, descriptor_pos, relative_data_offset, 0, channel_type, value_size)
    data[data_start:] = payload
    return bytes(data)


class X360GaniProbeTests(unittest.TestCase):
    def test_decodes_big_endian_header_and_lsb_packed_quaternion(self):
        report = parse_gani(make_gani(), "sample.gani")
        self.assertEqual(report["motion"]["track_group_count"], 1)
        self.assertEqual(report["motion"]["channel_count"], 1)
        self.assertEqual(report["motion"]["frame_count"], 12)
        channel = report["channels"][0]
        self.assertEqual(channel["type_name"], "QUAT")
        self.assertEqual(channel["key_count"], 1)
        self.assertEqual(channel["keys"][0]["frame"], 0)
        self.assertEqual(len(channel["keys"][0]["quaternion_candidate_xyzw"]), 4)

    def test_decodes_little_endian_half_float_vector_payload(self):
        report = parse_gani(make_gani(channel_type=6, value_size=16), "sample.gani")
        channel = report["channels"][0]
        self.assertEqual(channel["type_name"], "VECTOR_DIFF")
        self.assertEqual(channel["keys"][0]["value"], [0.0, 1.0, -2.0])

    def test_rejects_wrong_magic(self):
        data = bytearray(make_gani())
        data[0] ^= 0xFF
        with self.assertRaises(GaniProbeError):
            parse_gani(bytes(data), "wrong.gani")

    def test_rejects_declared_size_mismatch(self):
        data = bytearray(make_gani())
        struct.pack_into(">I", data, 8, len(data) + 1)
        with self.assertRaises(GaniProbeError):
            parse_gani(bytes(data), "bad-size.gani")

    def test_rejects_out_of_range_channel_offset(self):
        data = bytearray(make_gani())
        node_offset = struct.unpack_from(">I", data, 4)[0]
        motion = node_offset + 0x70
        group = motion + 0x20
        descriptor = group + 8
        struct.pack_into(">I", data, descriptor, 0x7FFFFFFF)
        with self.assertRaises(GaniProbeError):
            parse_gani(bytes(data), "bad-offset.gani")

    def test_rejects_unsupported_channel_type(self):
        data = bytearray(make_gani())
        node_offset = struct.unpack_from(">I", data, 4)[0]
        descriptor = node_offset + 0x70 + 0x20 + 8
        data[descriptor + 6] = 0x0F
        with self.assertRaises(GaniProbeError):
            parse_gani(bytes(data), "bad-type.gani")

    def test_batch_report_requires_matching_extraction_provenance(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            sample = root / "demo.gani"
            payload = make_gani()
            sample.write_bytes(payload)
            provenance = root / "source.json"
            provenance.write_text(json.dumps({
                "release_tag": "unit-test",
                "selected_stfs_members": [{
                    "zip_member": "PATCH/dt80_100U_x36",
                    "inner_cpk_name": "dt80_100U_x36.cpk",
                    "inner_cpk_sha256": "a" * 64,
                    "selected_payloads": [{
                        "output_file": "demo.gani",
                        "payload_sha256": __import__("hashlib").sha256(payload).hexdigest(),
                        "cpk_entry": "common/demo/anime/sample.gani",
                    }],
                }],
            }), encoding="utf-8")
            report = build_report([sample], root / "out.json", provenance)
            self.assertEqual(report["status"], "complete")
            self.assertTrue(report["evidence_gate"]["x360_demo_gani_source_hashes_crosschecked"])
            self.assertFalse(report["evidence_gate"]["face_animation_clip_verified"])

    def test_batch_report_fails_closed_on_provenance_hash_mismatch(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            sample = root / "demo.gani"
            sample.write_bytes(make_gani())
            provenance = root / "source.json"
            provenance.write_text(json.dumps({
                "selected_stfs_members": [{
                    "selected_payloads": [{
                        "output_file": "demo.gani",
                        "payload_sha256": "0" * 64,
                    }],
                }],
            }), encoding="utf-8")
            report = build_report([sample], root / "out.json", provenance)
            self.assertEqual(report["status"], "partial")
            self.assertFalse(report["evidence_gate"]["x360_demo_gani_source_hashes_crosschecked"])



if __name__ == "__main__":
    unittest.main()
