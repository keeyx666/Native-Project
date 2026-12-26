from __future__ import annotations

import unittest
from tools.pes_model.pes18_dt32_body_candidate_pack import (
    BodyCandidatePackError, select_allowlisted_entries, CANDIDATES, COMPANION_FILES
)


class Dt32BodyCandidatePackTests(unittest.TestCase):
    def test_exactly_three_full_body_candidates_and_companions_are_allowlisted(self):
        rows = []
        for candidate, spec in CANDIDATES.items():
            rows.append({"path": spec["model_path"]})
            for relative in COMPANION_FILES[candidate]:
                rows.append({"path": spec["directory"] + relative.split("/", 1)[1]})
        chosen = select_allowlisted_entries(rows)
        self.assertEqual(len(chosen), 21)
        self.assertEqual(len(set(chosen)), 21)

    def test_missing_allowlisted_companion_is_rejected(self):
        rows = []
        for candidate, spec in CANDIDATES.items():
            rows.append({"path": spec["model_path"]})
            for relative in COMPANION_FILES[candidate]:
                rows.append({"path": spec["directory"] + relative.split("/", 1)[1]})
        rows.pop()
        with self.assertRaises(BodyCandidatePackError):
            select_allowlisted_entries(rows)

    def test_no_unrelated_model_or_unsafe_paths_are_selected(self):
        rows = [
            {"path": "common/character1/model/character/parts/playersuit/playersuit.model"},
            {"path": "common/character1/model/character/parts/formal_suit/../outside.model"},
        ]
        with self.assertRaises(BodyCandidatePackError):
            select_allowlisted_entries(rows)


if __name__ == "__main__":
    unittest.main()
