import unittest
from tools.pes_model.pes18_content_rar_nested_face_cpk_audit import classify_source_path


class FaceCpkSourcePathTests(unittest.TestCase):
    def test_face_skeleton_and_animation_paths_are_candidates(self):
        for path in (
            "face_skel.frig",
            "common/anime/FoxAnim/Face/Animations/Base/test.gani",
            "common/character0/model/face/body_anim_skel.ask",
        ):
            self.assertTrue(classify_source_path(path), path)

    def test_unrelated_face_mesh_is_not_a_skeleton_or_animation_candidate(self):
        self.assertEqual(
            classify_source_path("common/character0/model/character/face/real/100013/face.model"),
            [],
        )

    def test_body_skeleton_path_is_a_candidate(self):
        self.assertIn(
            "source_extension",
            classify_source_path("common/character0/model/character/body/body.skl"),
        )


if __name__ == "__main__":
    unittest.main()
