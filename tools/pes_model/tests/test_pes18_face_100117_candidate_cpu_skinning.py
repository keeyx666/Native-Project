import struct
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from dt_cpk_face_v19_hybrid_cpu_skinning_audit import (
    decode_face, select_candidate_subgraph, inverse_affine, mat4,
    multiply, identity, max_matrix_delta, candidate_globals,
)


def identity_3x4():
    return (1.0, 0.0, 0.0, 0.0,
            0.0, 1.0, 0.0, 0.0,
            0.0, 0.0, 1.0, 0.0)


def make_dynamic_model(palette):
    payload = bytearray(0x200)
    payload[:8] = b"MODEL\0\0\0"
    struct.pack_into(">I", payload, 8, 0x10)
    struct.pack_into(">I", payload, 12, 19)
    root = 0x18
    struct.pack_into(">3I", payload, root, 12, 11, 4)
    pointers = [0x38, 0, 0, 0, 0x58, 0x128, 0, 0, 0, 0, 0]
    struct.pack_into(">11I", payload, root + 12, *pointers)

    section0 = 0x50
    struct.pack_into(">3I", payload, section0, 12, 5, 4)
    struct.pack_into(">5I", payload, section0 + 12, 0x40, 0, 0, 0, 0)
    matrix_array = 0x90
    struct.pack_into(">3I", payload, matrix_array, 16, len(palette), 12)
    records = matrix_array + 16
    matrix_data = records + len(palette) * 12
    for index, name in enumerate(palette):
        rel = matrix_data + index * 48 - matrix_array
        struct.pack_into(">3I", payload, records + index * 12, rel, 7, 1)
        struct.pack_into(">12f", payload, matrix_array + rel, *identity_3x4())

    section5 = 0x140
    struct.pack_into(">3I", payload, section5, 12, len(palette), 4)
    name_records = section5 + 12
    name_start = section5 + 0x40
    for index, name in enumerate(palette):
        encoded = name.encode("ascii") + b"\0"
        rel = 0x40 + index * 0x20
        struct.pack_into(">I", payload, name_records + index * 4, rel)
        payload[name_start + index * 0x20:name_start + index * 0x20 + len(encoded)] = encoded
    return bytes(payload)


class Player100117CandidateCpuSkinningTests(unittest.TestCase):
    def test_affine_inverse_handles_scale_and_shear_without_transpose_assumption(self):
        matrix = mat4((
            2.0, 0.25, 0.0, 4.0,
            0.0, 3.0, 0.5, 5.0,
            0.0, 0.0, 4.0, 6.0,
        ))
        inverse = inverse_affine(matrix)
        self.assertLess(max_matrix_delta(multiply(matrix, inverse), identity()), 1e-10)
        self.assertLess(max_matrix_delta(multiply(inverse, matrix), identity()), 1e-10)

    def test_decode_face_palette_and_matrices_are_count_driven(self):
        names, inverse_binds, mesh_base = decode_face(
            make_dynamic_model(["sk_chest", "skf_jaw"])
        )
        self.assertEqual(names, ["sk_chest", "skf_jaw"])
        self.assertEqual(set(inverse_binds), set(names))
        self.assertEqual(len(inverse_binds), 2)
        self.assertEqual(inverse_binds["sk_chest"][0], [1.0, 0.0, 0.0, 0.0])
        self.assertEqual(mesh_base, 0x70)

    def test_shared_body_skl_raw_matrix_is_used_as_cross_file_candidate_input(self):
        body = (
            0.0, -1.0, 0.0, 1.0,
            1.0, 0.0, 0.0, 2.0,
            0.0, 0.0, 1.0, 3.0,
        )
        face_inverse = (
            0.0, 1.0, 0.0, -2.0,
            -1.0, 0.0, 0.0, 1.0,
            0.0, 0.0, 1.0, -3.0,
        )
        candidate = {"nodes": [
            {"name": "sk_head", "render_parent": None,
             "render_parent_source": "test-only-explicit-root"}
        ]}
        nodes, globals_, locals_ = candidate_globals(
            candidate,
            {"sk_head": mat4(face_inverse)},
            {"sk_head": {"raw_float_payload_12": list(body), "parent_index": -1}},
        )
        self.assertEqual(globals_["sk_head"], mat4(body))
        skin = multiply(globals_["sk_head"], mat4(face_inverse))
        self.assertLess(max_matrix_delta(skin, identity()), 1e-12)
        self.assertEqual(nodes["sk_head"]["render_parent"], None)

    def test_candidate_subgraph_retains_only_palette_and_ancestor_helpers(self):
        candidate = {
            "nodes": [
                {"name": "sk_belly", "render_parent": None},
                {"name": "sk_chest", "render_parent": "sk_belly"},
                {"name": "sk_head", "render_parent": "sk_chest"},
                {"name": "skf_jaw", "render_parent": "sk_head"},
                {"name": "skf_eye_l", "render_parent": "sk_head"},
                {"name": "skf_eyelid_t_l", "render_parent": "skf_eye_l"},
                {"name": "dsk_collar_l", "render_parent": "sk_head"},
            ]
        }
        subset = select_candidate_subgraph(
            candidate,
            {name: identity_3x4() for name in (
                "sk_chest", "sk_head", "skf_jaw", "skf_eyelid_t_l"
            )},
        )
        names = [node["name"] for node in subset["nodes"]]
        self.assertEqual(
            names,
            ["sk_belly", "sk_chest", "sk_head", "skf_jaw",
             "skf_eye_l", "skf_eyelid_t_l"],
        )
        self.assertNotIn("dsk_collar_l", names)

    def test_rejects_missing_candidate_palette_bone(self):
        with self.assertRaisesRegex(ValueError, "no parent node for MODEL bone"):
            select_candidate_subgraph(
                {"nodes": [{"name": "sk_head", "render_parent": None}]},
                {"skf_jaw": identity_3x4()},
            )

    def test_rejects_unresolved_candidate_ancestor(self):
        with self.assertRaisesRegex(ValueError, "unresolved parent"):
            select_candidate_subgraph(
                {"nodes": [{"name": "skf_jaw", "render_parent": "missing_parent"}]},
                {"skf_jaw": identity_3x4()},
            )

    def test_rejects_candidate_parent_cycle(self):
        with self.assertRaisesRegex(ValueError, "cycle"):
            select_candidate_subgraph(
                {"nodes": [
                    {"name": "skf_jaw", "render_parent": "skf_glabella"},
                    {"name": "skf_glabella", "render_parent": "skf_jaw"},
                ]},
                {"skf_jaw": identity_3x4()},
            )


if __name__ == "__main__":
    unittest.main()
