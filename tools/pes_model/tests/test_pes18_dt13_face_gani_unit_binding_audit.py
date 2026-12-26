from __future__ import annotations
import unittest
from tools.pes_model.pes18_dt13_face_gani_unit_binding_audit import AuditError, GROUPS, verify_binding

BONES = [
    "RIG_ROOT","skf_head","skf_jaw","skf_brow_o_l","skf_brow_o_r","skf_brow_i_l",
    "skf_brow_i_r","skf_nasolabialfold_t_l","skf_nasolabialfold_t_r",
    "skf_orbicularisoculi_b_r","skf_orbicularisoculi_b_l","skf_lip_b_l","skf_lip_b_r",
    "skf_lip_b_c","skf_glabella","skf_eyelid_t_r","skf_eyelid_t_l","skf_eyelid_b_r",
    "skf_eyelid_b_l","skf_nose","skf_nosewing_l","skf_nosewing_r","skf_cheek_l",
    "skf_cheek_r","skf_cheek_s_l","skf_cheek_s_r","skf_lip_t_l","skf_lip_t_c",
    "skf_lip_t_r","skf_lip_s_l","skf_lip_s_r","NMdriverB",
]
CHANNELS = [
    (0,1),(2,3),(4,),(5,6),(7,8),(9,10),(11,12),(13,14),(15,16),(17,18),
    (19,20),(21,22),(23,24),(25,26),(27,28),(29,),(30,),(31,),(32,),
    (33,34),(35,36),(37,38),(39,40),(41,42),(43,44),(45,46),(47,48),
    (49,50),(51,52),(53,54),(55,56),(57,58),
]

def fixtures():
    units = {}
    groups = []
    for i, channels in enumerate(CHANNELS):
        types = {c:(5 if c == 0 else 6 if c == 1 else (0 if c == min(channels) else 3)) for c in channels}
        units[i] = {
            "unit_type":1 if i==0 else 5,
            "bone_index":None if i==0 else i-1,
            "bone_name":BONES[i],
            "channels":list(channels),
            "types":types,
        }
        groups.append({
            "group_index":i,
            "track_hash":0xD3C3FF90 if i==0 else 0xA0000000+i,
            "channels":list(channels),
            "types":types,
        })
    return units, groups

class FaceGaniUnitBindingTests(unittest.TestCase):
    def test_all_181_clips_bind_groups_through_frig_to_ask_bones(self):
        units, groups = fixtures()
        report = verify_binding([(f"clip-{i}",groups) for i in range(181)],units)
        self.assertEqual(report["verified_clip_count"],181)
        self.assertEqual(report["gani_group_to_ask_bone_name_mapping_verified"],True)
        self.assertEqual(report["group_0_hash_matches_known_strcode32_rig_root"],True)
        self.assertFalse(report["track_hash_to_bone_name_hash_semantics_verified"])
        self.assertEqual(report["bindings"][22]["ask_bone_name"],"skf_cheek_l")
        self.assertEqual(report["bindings"][31]["ask_bone_name"],"NMdriverB")

    def test_group_channels_must_match_same_index_frig_unit(self):
        units, groups = fixtures()
        altered = [dict(g,channels=list(g["channels"]),types=dict(g["types"])) for g in groups]
        altered[7]["channels"] = [15,16]
        with self.assertRaisesRegex(AuditError,"does not match FRIG unit"):
            verify_binding([("bad-clip",altered)]*181,units)

    def test_track_hash_must_be_stable_across_all_clips(self):
        units, groups = fixtures()
        changed = [dict(g,channels=list(g["channels"]),types=dict(g["types"])) for g in groups]
        changed[12]["track_hash"] ^= 0x100
        clips = [("same",groups)]*180 + [("changed",changed)]
        with self.assertRaisesRegex(AuditError,"track hash changes"):
            verify_binding(clips,units)

    def test_track_hashes_must_be_unique_across_groups(self):
        units, groups = fixtures()
        changed = [dict(g,channels=list(g["channels"]),types=dict(g["types"])) for g in groups]
        changed[4]["track_hash"] = changed[3]["track_hash"]
        with self.assertRaisesRegex(AuditError,"track hash collision"):
            verify_binding([("same",changed)]*181,units)

    def test_group_order_cannot_be_rearranged(self):
        units, groups = fixtures()
        changed = list(groups)
        changed[0],changed[1] = changed[1],changed[0]
        with self.assertRaisesRegex(AuditError,"incomplete or reordered"):
            verify_binding([("swapped",changed)]*181,units)

if __name__ == "__main__":
    unittest.main()