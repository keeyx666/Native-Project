import struct
import unittest

try:
    from tools.pes_model.pes18_x360_face_bind_skinning_proof import (
        ASK_NAME_START, ASK_RECORD_START, ASK_STRIDE, DATA_END, NAMES, PARENTS,
        ProofError, inv_affine, mul, parse_ask_bytes, compare_anchors, ANCHORS,
    )
except ImportError:
    from pes18_x360_face_bind_skinning_proof import (
        ASK_NAME_START, ASK_RECORD_START, ASK_STRIDE, DATA_END, NAMES, PARENTS,
        ProofError, inv_affine, mul, parse_ask_bytes, compare_anchors, ANCHORS,
    )

# The test exercises the parser contract with a fixture whose record pointers
# reproduce the pinned X360 ASK pointer-span histogram.
POINTERS = (
    0x549, 0x535, 0x526, 0x517, 0x508, 0x4F9, 0x4F4, 0x4EF, 0x4EC, 0x4E9,
    0x4D9, 0x4C9, 0x4B9, 0x4AA, 0x49D, 0x490, 0x483, 0x476, 0x463, 0x456,
    0x449, 0x439, 0x429, 0x41B, 0x40D, 0x3FD, 0x3ED, 0x3DD, 0x3CD, 0x3BD,
)


def fixture():
    data = bytearray(1827)
    struct.pack_into(">12I", data, 0, 2, 31, 0, 0, 0, DATA_END, 0xFFFFFFFF, 0, 0, 0, 0, 0)
    for i, name in enumerate(NAMES[1:]):
        struct.pack_into(">II3fII", data, ASK_RECORD_START + i * ASK_STRIDE,
                         POINTERS[i], PARENTS[name], i * 0.001, -i * 0.002, i * 0.003, 0, 0)
    struct.pack_into(">II3fII", data, ASK_RECORD_START + 30 * ASK_STRIDE,
                     0, 0, 0.0, 0.0, 0.0, 0x3F800000, 0)
    data[ASK_NAME_START:ASK_NAME_START + sum(len(n) + 1 for n in NAMES)] = b"".join(n.encode() + b"\0" for n in NAMES)
    return bytes(data)


class Phase402ProofTests(unittest.TestCase):
    def test_affine_inverse_round_trip(self):
        m = [0., -1., 0., .25, 1., 0., 0., -.5, 0., 0., 1., 1.25]
        product = mul(m, inv_affine(m))
        ident = [1., 0., 0., 0., 0., 1., 0., 0., 0., 0., 1., 0.]
        self.assertLess(max(abs(a-b) for a,b in zip(product, ident)), 1e-12)

    def test_body_anchor_inverse_crosscheck_passes_all_seven(self):
        body = {name: [1.,0.,0.,i*.01,0.,1.,0.,-i*.02,0.,0.,1.,i*.03]
                for i, name in enumerate(sorted(ANCHORS))}
        model = {name: inv_affine(values) for name, values in body.items()}
        result = compare_anchors(model, body)
        self.assertEqual(result["compared_bones"], 7)
        self.assertEqual(result["within_1e-4"], 7)
        self.assertLess(result["max_abs_matrix_error"], 1e-12)

    def test_body_anchor_crosscheck_rejects_wrong_matrix(self):
        body = {name: [1.,0.,0.,i*.01,0.,1.,0.,0.,0.,0.,1.,0.]
                for i, name in enumerate(sorted(ANCHORS))}
        model = {name: inv_affine(values) for name, values in body.items()}
        model["sk_head"] = [1.,0.,0.,.1,0.,1.,0.,0.,0.,0.,1.,0.]
        with self.assertRaises(ProofError):
            compare_anchors(model, body)

    def test_ask_name_parent_and_pointer_layout(self):
        parsed = parse_ask_bytes(fixture(), "face_anim_skel.ask", verify_source=False)
        self.assertEqual(len(parsed["bones"]), 31)
        self.assertEqual(parsed["bones"][0]["name"], "skf_jaw")
        self.assertEqual(parsed["bones"][0]["parent_name"], "skf_head")
        self.assertEqual(parsed["bones"][9]["name"], "skf_lip_b_l")
        self.assertEqual(parsed["bones"][9]["parent_name"], "skf_jaw")
        self.assertEqual(parsed["bones"][-1]["name"], "skf_head")

    def test_ask_wrong_parent_rejected(self):
        data = bytearray(fixture())
        struct.pack_into(">I", data, ASK_RECORD_START + 4, 2)
        with self.assertRaises(ProofError):
            parse_ask_bytes(bytes(data), "face_anim_skel.ask", verify_source=False)

    def test_ask_non_descending_pointer_rejected(self):
        data = bytearray(fixture())
        struct.pack_into(">I", data, ASK_RECORD_START + ASK_STRIDE, 0x54F)
        with self.assertRaises(ProofError):
            parse_ask_bytes(bytes(data), "face_anim_skel.ask", verify_source=False)

    def test_ask_nonfinite_position_rejected(self):
        data = bytearray(fixture())
        struct.pack_into(">f", data, ASK_RECORD_START + 8, float("nan"))
        with self.assertRaises(ProofError):
            parse_ask_bytes(bytes(data), "face_anim_skel.ask", verify_source=False)

    def test_ask_wrong_physical_length_rejected(self):
        with self.assertRaises(ProofError):
            parse_ask_bytes(fixture()[:-1], "face_anim_skel.ask", verify_source=False)

    def test_ask_wrong_name_table_rejected(self):
        data = bytearray(fixture())
        data[ASK_NAME_START:ASK_NAME_START + 7] = b"skf_no!"
        with self.assertRaises(ProofError):
            parse_ask_bytes(bytes(data), "face_anim_skel.ask", verify_source=False)

    def test_singular_matrix_rejected(self):
        with self.assertRaises(ProofError):
            inv_affine([1,2,3,0,2,4,6,0,3,6,9,0])


if __name__ == "__main__":
    unittest.main()
