import unittest

from tools.pes_model.pes18_x360_player_data import (
    PLAYER_RECORD_SIZE,
    PLAYER_TABLE_OFFSET,
    PLAYER_COUNT_OFFSET,
    PlayerDataFormatError,
    get_bits,
    parse_x360_player_data,
)


def set_bits(data, byte, bit, width, value):
    if value < 0 or value >= (1 << width):
        raise ValueError("value does not fit bit field")
    start = byte * 8 + bit
    for offset in range(width):
        v = (value >> (width - 1 - offset)) & 1
        pos = start + offset
        mask = 1 << (7 - pos % 8)
        if v:
            data[pos // 8] |= mask
        else:
            data[pos // 8] &= ~mask


def player_record(player_id, name="Test Player", print_name="TEST"):
    record = bytearray(PLAYER_RECORD_SIZE)
    record[:4] = player_id.to_bytes(4, "big")
    record[0x04:0x08] = (12345).to_bytes(4, "big")
    record[0x08:0x0A] = b"\xff\xff"
    record[0x0A:0x0C] = (144).to_bytes(2, "big")
    record[0x0C] = 180
    record[0x0D] = 75
    record[0x34:0x34 + len(name)] = name.encode("utf-8")
    record[0x62:0x62 + len(print_name)] = print_name.encode("utf-8")
    # Realistic baseline values for every documented seven-bit player ability.
    for byte, bit, width in [
        (0x10, 0, 7), (0x10, 7, 7), (0x11, 6, 7), (0x12, 5, 7),
        (0x14, 0, 7), (0x14, 7, 7), (0x15, 6, 7), (0x16, 5, 7),
        (0x18, 0, 7), (0x18, 7, 7), (0x19, 6, 7), (0x1A, 5, 7),
        (0x1C, 0, 7), (0x1C, 7, 7), (0x1D, 6, 7), (0x1E, 5, 7),
        (0x22, 0, 7), (0x22, 7, 7), (0x24, 0, 7), (0x26, 0, 7),
        (0x2B, 0, 7), (0x2C, 0, 7), (0x2D, 1, 7),
    ]:
        set_bits(record, byte, bit, width, 80)
    set_bits(record, 0x20, 0, 6, 20)
    set_bits(record, 0x20, 6, 4, 0)
    set_bits(record, 0x21, 3, 5, 1)
    set_bits(record, 0x2E, 6, 1, 1)
    # One high-level CF rating, all other positions C.
    set_bits(record, 0x27, 1, 6, 0b100000)
    # Appearance entry ID, boots, and a few physique values.
    app = PLAYER_RECORD_SIZE - 0x48
    record[app:app + 4] = player_id.to_bytes(4, "big")
    set_bits(record, app + 0x04, 4, 14, 230)
    set_bits(record, app + 0x06, 2, 10, 12)
    set_bits(record, app + 0x0C, 0, 4, 7)
    set_bits(record, app + 0x0C, 4, 4, 8)
    return bytes(record)


def fixture(records):
    data = bytearray(PLAYER_TABLE_OFFSET + len(records) * PLAYER_RECORD_SIZE)
    data[PLAYER_COUNT_OFFSET:PLAYER_COUNT_OFFSET + 2] = len(records).to_bytes(2, "big")
    for index, record in enumerate(records):
        start = PLAYER_TABLE_OFFSET + index * PLAYER_RECORD_SIZE
        data[start:start + PLAYER_RECORD_SIZE] = record
    return bytes(data)


class Pes18X360PlayerDataTests(unittest.TestCase):
    def test_bit_reader_is_msb_first(self):
        self.assertEqual(get_bits(bytes([0b10110100]), 0, 0, 4), 0b1011)
        self.assertEqual(get_bits(bytes([0b10110100]), 0, 4, 4), 0b0100)

    def test_decodes_player_attributes_and_appearance(self):
        raw = fixture([player_record(0x100001, "Test Player", "TEST")])
        report = parse_x360_player_data(raw)
        player = report["players"][0]
        appearance = report["appearances"][0]
        self.assertEqual(player["name"], "Test Player")
        self.assertEqual(player["print_name"], "TEST")
        self.assertEqual(player["height_cm"], 180)
        self.assertEqual(player["weight_kg"], 75)
        self.assertEqual(player["abilities"]["attacking_prowess"], 80)
        self.assertEqual(player["registered_position_code"], "CF")
        self.assertEqual(player["playing_style"], "Goal Poacher")
        self.assertEqual(player["stronger_foot"], "left")
        self.assertEqual(player["playable_positions"]["CF"]["rating"], "A")
        self.assertEqual(appearance["appearance_player_id"], 0x100001)
        self.assertTrue(appearance["appearance_key_matches_player"])
        self.assertEqual(appearance["kit"]["boots_id"], 230)
        self.assertTrue(report["validation"]["player_ids_unique"])

    def test_decodes_documented_motion_fields_and_keeps_unknown_motion_raw(self):
        record = bytearray(player_record(0x100001))
        set_bits(record, 0x13, 4, 4, 4)
        set_bits(record, 0x1F, 4, 3, 5)
        set_bits(record, 0x24, 7, 3, 2)
        set_bits(record, 0x25, 2, 3, 3)
        set_bits(record, 0x25, 5, 3, 4)
        set_bits(record, 0x2A, 2, 2, 1)
        set_bits(record, 0x2A, 4, 2, 2)
        set_bits(record, 0x2A, 6, 2, 3)
        report = parse_x360_player_data(fixture([bytes(record)]))
        motions = report["players"][0]["motions"]
        self.assertEqual(motions["free_kick_encoded"], 4)
        self.assertEqual(motions["free_kick_in_game"], 5)
        self.assertEqual(motions["arm_movement_dribbling_in_game"], 3)
        self.assertEqual(motions["arm_movement_running_in_game"], 4)
        self.assertEqual(motions["corner_kick_in_game"], 5)
        self.assertEqual(motions["hunching_dribbling_in_game"], 2)
        self.assertEqual(motions["hunching_running_in_game"], 3)
        self.assertEqual(motions["penalty_kick_in_game"], 4)
        self.assertEqual(motions["unknown_motion_0x1F_bit4_hex"], "0x5")

    def test_zero_appearance_key_is_preserved_as_absent(self):
        record = bytearray(player_record(0x100001))
        app = PLAYER_RECORD_SIZE - 0x48
        record[app:app + 4] = b"\0\0\0\0"
        report = parse_x360_player_data(fixture([bytes(record)]))
        self.assertFalse(report["appearances"][0]["appearance_key_present"])
        self.assertEqual(report["validation"]["appearance_key_mismatches"], 0)

    def test_com_style_over_limit_is_warning_not_data_loss(self):
        record = bytearray(player_record(0x100001))
        set_bits(record, 0x2F, 0, 7, 0b0111111)
        report = parse_x360_player_data(fixture([bytes(record)]))
        self.assertEqual(len(report["players"][0]["com_play_styles"]), 6)
        self.assertEqual(report["summary"]["warning_types"]["more_than_5_com_styles"], 1)

    def test_rejects_duplicate_or_nonincreasing_player_ids(self):
        with self.assertRaisesRegex(PlayerDataFormatError, "duplicate Player IDs"):
            parse_x360_player_data(fixture([player_record(0x100001), player_record(0x100001)]))
        with self.assertRaisesRegex(PlayerDataFormatError, "not strictly increasing"):
            parse_x360_player_data(fixture([player_record(0x100002), player_record(0x100001)]))

    def test_rejects_invalid_utf8_name(self):
        record = bytearray(player_record(0x100001))
        record[0x34:0x36] = b"\xff\xfe"
        with self.assertRaisesRegex(PlayerDataFormatError, "invalid UTF-8"):
            parse_x360_player_data(fixture([bytes(record)]))

    def test_rejects_payload_with_truncated_player_table(self):
        data = bytearray(PLAYER_TABLE_OFFSET + PLAYER_RECORD_SIZE - 1)
        data[PLAYER_COUNT_OFFSET:PLAYER_COUNT_OFFSET + 2] = (1).to_bytes(2, "big")
        with self.assertRaisesRegex(PlayerDataFormatError, "outside input"):
            parse_x360_player_data(bytes(data))


if __name__ == "__main__":
    unittest.main()
