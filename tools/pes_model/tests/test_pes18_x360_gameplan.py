import unittest

from tools.pes_model.pes18_x360_gameplan import (
    GAME_PLAN_OFFSET,
    GAME_PLAN_RECORD_SIZE,
    UNUSED_TEAM_ID,
    GamePlanFormatError,
    parse_x360_gameplans,
)


def valid_preset():
    raw = bytearray(0xA0)
    raw[0:11] = bytes([0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10])
    raw[0x21:0x21 + 11] = bytes([0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10])
    raw[0x42:0x42 + 11] = bytes([0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10])
    raw[0x8C] = 5
    raw[0x8E] = 5
    raw[0x8F] = 5
    raw[0x91:0x91 + 11] = b"\xff" * 11
    return raw


def fixture():
    teams = [{
        "team_id_be_candidate": 1,
        "team_name": "KeeyX Test FC",
        "team_short_name": "KXFC",
    }]
    assignments = [{
        "team_id_be_candidate": 1,
        "slot_index": index,
        "player_id_be_candidate": 1000 + index,
    } for index in range(11)]
    data = bytearray(GAME_PLAN_OFFSET + 2 * GAME_PLAN_RECORD_SIZE)
    data[GAME_PLAN_OFFSET:GAME_PLAN_OFFSET + 4] = (1).to_bytes(4, "big")
    for offset in (0x004, 0x0A4, 0x144):
        data[GAME_PLAN_OFFSET + offset:GAME_PLAN_OFFSET + offset + 0xA0] = valid_preset()
    lineup = list(range(11)) + [0xFF] * 21
    data[GAME_PLAN_OFFSET + 0x1E4:GAME_PLAN_OFFSET + 0x204] = bytes(lineup)
    data[GAME_PLAN_OFFSET + 0x204:GAME_PLAN_OFFSET + 0x20E] = bytes([0, 1, 2, 3, 4, 5, 6, 7, 8, 9])
    data[GAME_PLAN_OFFSET + 0x20E] = 2
    data[GAME_PLAN_OFFSET + 0x20F] = 1
    data[GAME_PLAN_OFFSET + 0x210] = 1
    data[GAME_PLAN_OFFSET + 0x211] = 0
    data[GAME_PLAN_OFFSET + 0x212] = 2
    unused = GAME_PLAN_OFFSET + GAME_PLAN_RECORD_SIZE
    data[unused:unused + 4] = UNUSED_TEAM_ID.to_bytes(4, "big")
    return bytes(data), teams, assignments


class Pes18X360GamePlanTests(unittest.TestCase):
    def test_parses_team_plan_and_resolves_roster_indexes(self):
        raw, teams, assignments = fixture()
        report = parse_x360_gameplans(raw, teams, assignments)
        self.assertEqual(report["status"], "team_gameplans_decoded_and_cross_checked")
        self.assertEqual(report["section"]["record_count"], 2)
        self.assertEqual(report["section"]["team_record_count"], 1)
        self.assertEqual(report["counts"]["starting_player_count"], 11)
        plan = report["game_plans"][0]
        self.assertEqual(plan["team_name"], "KeeyX Test FC")
        self.assertEqual(plan["starting_player_ids"], list(range(1000, 1011)))
        self.assertEqual(plan["presets"]["main_offensive"]["tactics"]["support_range"], 5)
        self.assertEqual(plan["set_piece_takers"]["captain"]["player_id"], 1009)

    def test_rejects_gameplan_for_unknown_team(self):
        raw, teams, assignments = fixture()
        data = bytearray(raw)
        data[GAME_PLAN_OFFSET:GAME_PLAN_OFFSET + 4] = (999).to_bytes(4, "big")
        with self.assertRaisesRegex(GamePlanFormatError, "unknown Team ID"):
            parse_x360_gameplans(bytes(data), teams, assignments)

    def test_rejects_duplicate_lineup_index(self):
        raw, teams, assignments = fixture()
        data = bytearray(raw)
        data[GAME_PLAN_OFFSET + 0x1E5] = 0
        with self.assertRaisesRegex(GamePlanFormatError, "duplicate lineup indexes"):
            parse_x360_gameplans(bytes(data), teams, assignments)

    def test_rejects_starting_player_in_empty_roster_slot(self):
        raw, teams, assignments = fixture()
        data = bytearray(raw)
        data[GAME_PLAN_OFFSET + 0x1E4] = 11
        with self.assertRaisesRegex(GamePlanFormatError, "starting lineup references an empty"):
            parse_x360_gameplans(bytes(data), teams, assignments)

    def test_rejects_unrecognized_extra_gameplan_record(self):
        raw, teams, assignments = fixture()
        data = bytearray(raw)
        unused = GAME_PLAN_OFFSET + GAME_PLAN_RECORD_SIZE
        data[unused:unused + 4] = (2).to_bytes(4, "big")
        with self.assertRaisesRegex(GamePlanFormatError, "unknown Team ID"):
            parse_x360_gameplans(bytes(data), teams, assignments)

    def test_rejects_unknown_tactics_enum(self):
        raw, teams, assignments = fixture()
        data = bytearray(raw)
        data[GAME_PLAN_OFFSET + 4 + 0x63] = 9
        with self.assertRaisesRegex(GamePlanFormatError, "attacking_style"):
            parse_x360_gameplans(bytes(data), teams, assignments)

    def test_reports_nonzero_trailing_bytes_as_unclassified(self):
        raw, teams, assignments = fixture()
        report = parse_x360_gameplans(raw + b"\x01\x00", teams, assignments)
        self.assertEqual(report["section"]["trailing_bytes_count"], 2)
        self.assertFalse(report["section"]["trailing_all_zero"])
        self.assertEqual(len(report["section"]["trailing_sha256"]), 64)

    def test_rejects_tight_marking_in_edit_mode(self):
        raw, teams, assignments = fixture()
        data = bytearray(raw)
        data[GAME_PLAN_OFFSET + 4 + 0x7C] = 0x0D
        with self.assertRaisesRegex(GamePlanFormatError, "invalid instruction 0x0D"):
            parse_x360_gameplans(bytes(data), teams, assignments)

    def test_rejects_tactic_slider_outside_range(self):
        raw, teams, assignments = fixture()
        data = bytearray(raw)
        data[GAME_PLAN_OFFSET + 4 + 0x8C] = 0
        with self.assertRaisesRegex(GamePlanFormatError, "support_range"):
            parse_x360_gameplans(bytes(data), teams, assignments)

    def test_rejects_duplicate_team_in_gameplan_table(self):
        raw, teams, assignments = fixture()
        data = bytearray(raw)
        second = GAME_PLAN_OFFSET + GAME_PLAN_RECORD_SIZE
        data[second:second + 4] = (1).to_bytes(4, "big")
        with self.assertRaisesRegex(GamePlanFormatError, "duplicate Game Plan"):
            parse_x360_gameplans(bytes(data), teams, assignments)


if __name__ == "__main__":
    unittest.main()
