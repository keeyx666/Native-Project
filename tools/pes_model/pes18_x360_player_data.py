#!/usr/bin/env python3
"""Decode documented PES18 X360 EDIT player-data and appearance records.

Each 0xBC-byte X360 record contains a 0x74-byte player entry followed by
its 0x48-byte appearance entry. Bitfields are read MSB-first as documented
for PES18 EDIT. Unknown fields remain raw and are never guessed.
"""
from __future__ import annotations

import argparse
import csv
import hashlib
import json
from collections import Counter
from pathlib import Path

HEADER_SIZE = 0x7C
PLAYER_TABLE_OFFSET = 0x7C
PLAYER_DATA_SIZE = 0x74
PLAYER_APPEARANCE_SIZE = 0x48
PLAYER_RECORD_SIZE = PLAYER_DATA_SIZE + PLAYER_APPEARANCE_SIZE
PLAYER_COUNT_OFFSET = 0x60
TEAM_TABLE_OFFSET = 0x3C3E5C
PLAYER_CAPACITY = (TEAM_TABLE_OFFSET - PLAYER_TABLE_OFFSET) // PLAYER_RECORD_SIZE
MAX_INPUT_BYTES = 64 * 1024 * 1024

POSITION_CODES = ["CF", "SS", "LWF", "RWF", "AMF", "DMF", "CMF", "LMF", "RMF", "CB", "LB", "RB", "GK"]
POSITION_LEVELS = {0: "C", 1: "B", 2: "A"}
PLAYING_STYLES = [
    "None", "Goal Poacher", "Dummy Runner", "Fox in the Box", "Prolific Winger",
    "Classic No. 10", "Hole Player", "Box to Box", "Anchor Man", "The Destroyer",
    "Extra Frontman", "Offensive Fullback", "Defensive Fullback", "Target Man",
    "Creative Playmaker", "Build Up", "Offensive Goalkeeper", "Defensive Goalkeeper",
]
PLAYER_SKILLS = [
    "Scissors Feint", "Flip Flap", "Marseille Turn", "Sombrero", "Cut Behind & Turn",
    "Scotch Move", "Heading", "Long Range Drive", "Knuckle Shot", "Acrobatic Finishing",
    "Heel Trick", "First-time Shot", "One-touch Pass", "Weighted Pass", "Pinpoint Crossing",
    "Outside Curler", "Rabona", "Low Lofted Pass", "Low Punt Trajectory", "Long Throw",
    "GK Long Throw", "Malicia", "Man Marking", "Track Back", "Acrobatic Clear",
    "Captaincy", "Super-sub", "Fighting Spirit",
]
COM_STYLES = ["Trickster", "Mazing Run", "Speeding Bullet", "Incisive Run", "Long Ball Expert", "Early Cross", "Long Ranger"]
ABILITY_FIELDS = {
    "attacking_prowess": (0x10, 0, 7), "defensive_prowess": (0x10, 7, 7),
    "goalkeeping": (0x11, 6, 7), "dribbling": (0x12, 5, 7),
    "finishing": (0x14, 0, 7), "low_pass": (0x14, 7, 7),
    "lofted_pass": (0x15, 6, 7), "heading": (0x16, 5, 7),
    "swerve": (0x18, 0, 7), "catching": (0x18, 7, 7),
    "clearing": (0x19, 6, 7), "reflexes": (0x1A, 5, 7),
    "strength_on_ball": (0x1C, 0, 7), "physical_contact": (0x1C, 7, 7),
    "kicking_power": (0x1D, 6, 7), "explosive_power": (0x1E, 5, 7),
    "ball_control": (0x22, 0, 7), "ball_winning": (0x22, 7, 7),
    "jump": (0x24, 0, 7), "coverage": (0x26, 0, 7),
    "place_kicking": (0x2B, 0, 7), "stamina": (0x2C, 0, 7),
    "speed": (0x2D, 1, 7),
}
# Appearance fields documented as encoded value plus seven (game value = encoded - 7).
PHYSIQUE_FIELDS = {
    "neck_length": (0x0C, 0), "neck_size": (0x0C, 4),
    "shoulder_height": (0x0D, 0), "shoulder_width": (0x0D, 4),
    "chest_measurement": (0x0E, 0), "waist_size": (0x0E, 4),
    "arm_size": (0x0F, 0), "arm_length": (0x0F, 4),
    "thigh_size": (0x10, 0), "calf_size": (0x10, 4),
    "leg_length": (0x11, 0), "head_length": (0x11, 4),
    "head_width": (0x12, 0), "head_depth": (0x12, 4),
}
FACE_MEASURE_FIELDS = {
    "jawline": (0x16, 4), "jaw_height": (0x17, 0), "jawline_duplicate": (0x17, 4),
    "cheekbones": (0x18, 0), "cheekbones_duplicate": (0x19, 0),
    "brow_width": (0x1A, 4), "inner_eyebrow_height": (0x1B, 0),
    "eyebrow_depth": (0x1B, 4), "temple_width": (0x1C, 0),
    "outer_eyebrow_height": (0x1C, 4), "pupil_size": (0x1D, 4),
    "eye_depth": (0x1E, 0), "inner_eye_position": (0x1E, 4),
    "inner_eye_height": (0x1F, 0), "outer_eye_position": (0x1F, 4),
    "eye_corner_height": (0x20, 0), "upper_eyelid_width_inner": (0x20, 4),
    "upper_eyelid_height_inner": (0x21, 0), "upper_eyelid_width_outer": (0x21, 4),
    "upper_eyelid_height_outer": (0x22, 0), "bottom_eyelid_height": (0x23, 0),
    "horizontal_eye_position": (0x23, 4), "eye_height": (0x24, 0),
    "nose_height": (0x24, 4), "nose_tip_depth": (0x25, 0),
    "nostril_width": (0x25, 4), "nose_depth": (0x26, 4),
    "nose_width": (0x27, 0), "mouth_height": (0x28, 0),
    "mouth_depth": (0x28, 4), "lip_size": (0x29, 0),
    "mouth_corner_height": (0x2A, 0), "lip_width": (0x2A, 4),
    "mouth_depth_duplicate": (0x2B, 0), "chin_width": (0x2B, 4),
    "chin_height": (0x2C, 0), "chin_depth": (0x2C, 4),
    "ear_length": (0x30, 4), "ear_width": (0x31, 0), "ear_angle": (0x31, 4),
    "face_size": (0x33, 0), "face_height": (0x33, 4),
}

class PlayerDataFormatError(ValueError):
    pass


def get_bits(data: bytes, byte_offset: int, bit_offset: int, width: int) -> int:
    """Read a bit field MSB-first; bit_offset 0 is the high bit of the byte."""
    if byte_offset < 0 or bit_offset < 0 or width <= 0:
        raise PlayerDataFormatError("invalid bit-field location")
    start = byte_offset * 8 + bit_offset
    end = start + width
    if end > len(data) * 8:
        raise PlayerDataFormatError("bit field exceeds record bounds")
    value = 0
    for bit in range(start, end):
        value = (value << 1) | ((data[bit // 8] >> (7 - bit % 8)) & 1)
    return value


def _text(raw: bytes, label: str, index: int) -> str:
    value = raw.split(b"\0", 1)[0]
    try:
        return value.decode("utf-8", "strict").strip()
    except UnicodeDecodeError as exc:
        raise PlayerDataFormatError(f"invalid UTF-8 in {label} at player row {index}: {exc}") from exc


def _bitmask_names(mask: int, names: list[str]) -> list[str]:
    return [name for bit, name in enumerate(names) if mask & (1 << bit)]


def _parse_player_entry(entry: bytes, index: int) -> tuple[dict, dict, list[str]]:
    if len(entry) != PLAYER_RECORD_SIZE:
        raise PlayerDataFormatError(f"player record {index} is not 0xBC bytes")
    player = entry[:PLAYER_DATA_SIZE]
    appearance = entry[PLAYER_DATA_SIZE:]
    raw_id = player[0:4]
    player_id = int.from_bytes(raw_id, "big")
    appearance_raw_id = appearance[0:4]
    appearance_id = int.from_bytes(appearance_raw_id, "big")
    name = _text(player[0x34:0x34 + 46], "player name", index)
    print_name = _text(player[0x62:0x62 + 18], "print name", index)
    abilities = {name: get_bits(player, *spec) for name, spec in ABILITY_FIELDS.items()}

    skills_mask = get_bits(player, 0x2F, 7, 28)
    com_mask = get_bits(player, 0x2F, 0, 7)
    skills = _bitmask_names(skills_mask, PLAYER_SKILLS)
    com_styles = _bitmask_names(com_mask, COM_STYLES)

    first_three = get_bits(player, 0x27, 1, 6)
    middle_nine = get_bits(player, 0x28, 0, 18)
    right_wing_forward = get_bits(player, 0x2C, 7, 2)
    position_levels = [
        (first_three >> 4) & 3, (first_three >> 2) & 3, first_three & 3,
        right_wing_forward,
    ] + [(middle_nine >> (16 - 2 * i)) & 3 for i in range(9)]
    playable_positions = {
        code: {"level": level, "rating": POSITION_LEVELS.get(level, "invalid")}
        for code, level in zip(POSITION_CODES, position_levels)
    }

    form_raw = get_bits(player, 0x17, 4, 3)
    injury_raw = get_bits(player, 0x1B, 4, 2)
    weak_accuracy_raw = get_bits(player, 0x23, 6, 2)
    weak_usage_raw = get_bits(player, 0x26, 7, 2)
    position = get_bits(player, 0x20, 6, 4)
    style = get_bits(player, 0x21, 3, 5)
    motion_specs = {
        "free_kick": (0x13, 4, 4),
        "arm_movement_dribbling": (0x24, 7, 3),
        "arm_movement_running": (0x25, 2, 3),
        "corner_kick": (0x25, 5, 3),
        "hunching_dribbling": (0x2A, 2, 2),
        "hunching_running": (0x2A, 4, 2),
        "penalty_kick": (0x2A, 6, 2),
    }
    motions = {}
    for motion_name, (motion_byte, motion_bit, motion_width) in motion_specs.items():
        encoded = get_bits(player, motion_byte, motion_bit, motion_width)
        motions[motion_name + "_encoded"] = encoded
        motions[motion_name + "_in_game"] = encoded + 1
    motions["unknown_motion_0x1F_bit4_hex"] = f"0x{get_bits(player, 0x1F, 4, 3):X}"
    player_row = {
        "record_index": index,
        "record_offset": PLAYER_TABLE_OFFSET + index * PLAYER_RECORD_SIZE,
        "player_id": player_id,
        "player_id_hex": raw_id.hex(),
        "name": name,
        "print_name": print_name,
        "commentary_name_id": int.from_bytes(player[0x04:0x08], "big"),
        "unknown_a_hex": player[0x08:0x0A].hex(),
        "nationality_region_id": int.from_bytes(player[0x0A:0x0C], "big"),
        "height_cm": player[0x0C],
        "weight_kg": player[0x0D],
        "goal_celebration_1": player[0x0E],
        "goal_celebration_2": player[0x0F],
        "motions": motions,
        "age": get_bits(player, 0x20, 0, 6),
        "registered_position": position,
        "registered_position_code": POSITION_CODES[position] if position < len(POSITION_CODES) else "UNKNOWN",
        "playing_style_id": style,
        "playing_style": PLAYING_STYLES[style] if style < len(PLAYING_STYLES) else "UNKNOWN",
        "stronger_foot": "left" if get_bits(player, 0x2E, 6, 1) else "right",
        "form_encoded": form_raw,
        "form_in_game": form_raw + 1,
        "injury_resistance_encoded": injury_raw,
        "injury_resistance_in_game": injury_raw + 1,
        "weak_foot_accuracy_encoded": weak_accuracy_raw,
        "weak_foot_accuracy_in_game": weak_accuracy_raw + 1,
        "weak_foot_usage_encoded": weak_usage_raw,
        "weak_foot_usage_in_game": weak_usage_raw + 1,
        "edited_created_player": bool(get_bits(player, 0x17, 7, 1)),
        "basic_settings_changed": bool(get_bits(player, 0x1B, 7, 1)),
        "registered_position_changed": bool(get_bits(player, 0x1F, 7, 1)),
        "playing_style_changed": bool(get_bits(player, 0x2E, 1, 1)),
        "com_playing_styles_changed": bool(get_bits(player, 0x2E, 2, 1)),
        "player_skills_changed": bool(get_bits(player, 0x2E, 0, 1)),
        "motions_changed": bool(get_bits(player, 0x2E, 3, 1)),
        "base_copy_flag": bool(get_bits(player, 0x2E, 4, 1)),
        "abilities_changed": bool(get_bits(player, 0x2B, 7, 1)),
        "abilities": abilities,
        "playable_positions": playable_positions,
        "player_skills": skills,
        "player_skills_mask_hex": f"0x{skills_mask:07X}",
        "com_play_styles": com_styles,
        "com_play_styles_mask_hex": f"0x{com_mask:02X}",
        "raw_player_data_hex": player.hex(),
    }

    # The 0x48-byte appearance entry immediately follows each 0x74-byte player entry.
    # Its leading ID is an appearance-table key (not a second player attribute ID).
    appearance_measures = {
        name: {"encoded": get_bits(appearance, byte, bit, 4),
               "game_value": get_bits(appearance, byte, bit, 4) - 7}
        for name, (byte, bit) in {**PHYSIQUE_FIELDS, **FACE_MEASURE_FIELDS}.items()
    }
    kit = {
        "boots_id": get_bits(appearance, 0x04, 4, 14),
        "goalkeeper_gloves_id": get_bits(appearance, 0x06, 2, 10),
        "wrist_tape_left_color": get_bits(appearance, 0x13, 0, 3),
        "wrist_tape_right_color": get_bits(appearance, 0x13, 3, 3),
        "wrist_taping": get_bits(appearance, 0x13, 6, 2),
        "spectacles_frame_color": get_bits(appearance, 0x14, 0, 3),
        "spectacles_id": get_bits(appearance, 0x14, 3, 3),
        "sleeves": get_bits(appearance, 0x14, 6, 2),
        "long_sleeved_inner": get_bits(appearance, 0x15, 0, 2),
        "sock_length": get_bits(appearance, 0x15, 2, 2),
        "undershorts": get_bits(appearance, 0x15, 4, 2),
        "shirttail_untucked": bool(get_bits(appearance, 0x15, 6, 1)),
        "ankle_taping": bool(get_bits(appearance, 0x15, 7, 1)),
        "player_gloves": bool(get_bits(appearance, 0x16, 0, 1)),
        "player_gloves_color": get_bits(appearance, 0x16, 1, 3),
    }
    face_style = {
        "skin_color": get_bits(appearance, 0x2D, 0, 3),
        "cheek_type_encoded": get_bits(appearance, 0x2D, 3, 5),
        "cheek_type_in_game": get_bits(appearance, 0x2D, 3, 5) + 1,
        "forehead_type_encoded": get_bits(appearance, 0x2E, 0, 3),
        "forehead_type_in_game": get_bits(appearance, 0x2E, 0, 3) + 1,
        "facial_hair_type": get_bits(appearance, 0x2E, 3, 5),
        "laughter_lines_encoded": get_bits(appearance, 0x2F, 0, 3),
        "laughter_lines_in_game": get_bits(appearance, 0x2F, 0, 3) + 1,
        "upper_eyelid_type_encoded": get_bits(appearance, 0x2F, 3, 3),
        "upper_eyelid_type_in_game": get_bits(appearance, 0x2F, 3, 3) + 1,
        "bottom_eyelid_type_encoded": get_bits(appearance, 0x30, 0, 3),
        "bottom_eyelid_type_in_game": get_bits(appearance, 0x30, 0, 3) + 1,
        "eyebrow_type_encoded": get_bits(appearance, 0x32, 0, 3),
        "eyebrow_type_in_game": get_bits(appearance, 0x32, 0, 3) + 1,
        "neck_line_type_encoded": get_bits(appearance, 0x32, 5, 2),
        "neck_line_type_in_game": get_bits(appearance, 0x32, 5, 2) + 1,
        "nose_type_encoded": get_bits(appearance, 0x34, 0, 3),
        "nose_type_in_game": get_bits(appearance, 0x34, 0, 3) + 1,
        "upper_lip_type_encoded": get_bits(appearance, 0x35, 0, 3),
        "upper_lip_type_in_game": get_bits(appearance, 0x35, 0, 3) + 1,
        "lower_lip_type_encoded": get_bits(appearance, 0x35, 3, 3),
        "lower_lip_type_in_game": get_bits(appearance, 0x35, 3, 3) + 1,
        "hair_red_6bit": get_bits(appearance, 0x35, 6, 6),
        "hair_green_6bit": get_bits(appearance, 0x36, 4, 6),
        "hair_blue_6bit": get_bits(appearance, 0x37, 2, 6),
        "hairstyle_id": get_bits(appearance, 0x38, 0, 3),
        "cropped_hairstyle_id": get_bits(appearance, 0x38, 4, 3),
        "eyebrow_red_6bit": get_bits(appearance, 0x39, 0, 6),
        "eyebrow_style": get_bits(appearance, 0x39, 6, 2),
        "eyebrow_green_6bit": get_bits(appearance, 0x3A, 0, 6),
        "eyebrow_density": get_bits(appearance, 0x3A, 6, 2),
        "eyebrow_blue_6bit": get_bits(appearance, 0x3B, 0, 6),
        "eyebrow_thickness": get_bits(appearance, 0x3B, 6, 2),
        "hair_length": get_bits(appearance, 0x3C, 0, 3),
        "wave_level_encoded": get_bits(appearance, 0x3C, 3, 3),
        "wave_level_in_game": get_bits(appearance, 0x3C, 3, 3) + 1,
        "hair_accessories": bool(get_bits(appearance, 0x3D, 0, 1)),
        "hair_accessory_color": get_bits(appearance, 0x3D, 1, 3),
        "facial_hair_red_6bit": get_bits(appearance, 0x3D, 4, 6),
        "facial_hair_green_6bit": get_bits(appearance, 0x3E, 2, 6),
        "facial_hair_blue_6bit": get_bits(appearance, 0x3F, 0, 6),
        "facial_hair_thickness": get_bits(appearance, 0x3F, 6, 2),
        "iris_color": get_bits(appearance, 0x40, 0, 4),
        "hair_variation": get_bits(appearance, 0x40, 4, 5),
        "hair_style_front": get_bits(appearance, 0x42, 0, 2),
        "hair_combed_back": get_bits(appearance, 0x42, 3, 3),
        "hair_cropped": get_bits(appearance, 0x42, 6, 3),
        "hairline_type": get_bits(appearance, 0x43, 1, 2),
        "forehead_width": get_bits(appearance, 0x43, 4, 2),
    }
    appearance_key_match = appearance_id == player_id
    appearance_row = {
        "record_index": index,
        "player_id": player_id,
        "appearance_player_id": appearance_id,
        "appearance_player_id_raw_hex": appearance_raw_id.hex(),
        "appearance_key_present": appearance_id != 0,
        "appearance_key_matches_player": appearance_key_match,
        "edited_face_settings": bool(get_bits(appearance, 0x04, 0, 1)),
        "edited_hairstyle_settings": bool(get_bits(appearance, 0x04, 1, 1)),
        "edited_physique_settings": bool(get_bits(appearance, 0x04, 2, 1)),
        "edited_strip_style_settings": bool(get_bits(appearance, 0x04, 3, 1)),
        "base_copy_player_id_candidate": int.from_bytes(appearance[0x08:0x0C], "big"),
        "physique": appearance_measures,
        "kit": kit,
        "face_and_hair": face_style,
        "unknown_appearance_a": get_bits(appearance, 0x07, 4, 4),
        "unknown_appearance_bytes_0x45_0x47_hex": appearance[0x45:0x48].hex(),
        "raw_appearance_hex": appearance.hex(),
    }
    warnings = []
    if not name:
        warnings.append("empty_player_name")
    if any(not 40 <= value <= 99 for value in abilities.values()):
        warnings.append("ability_outside_documented_40_99_range")
    if get_bits(player, 0x20, 0, 6) not in range(15, 51):
        warnings.append("age_outside_documented_15_50_range")
    if position > 12:
        warnings.append("registered_position_outside_0_12")
    if style > 17:
        warnings.append("playing_style_outside_0_17")
    if any(value > 2 for value in position_levels):
        warnings.append("playable_position_rating_outside_0_2")
    if len(skills) > 10:
        warnings.append("more_than_10_player_skills")
    if len(com_styles) > 5:
        warnings.append("more_than_5_com_styles")
    if appearance_id not in (0, player_id):
        warnings.append("appearance_key_does_not_match_player_id")
    return player_row, appearance_row, warnings


def parse_x360_player_data(data: bytes) -> dict:
    if not isinstance(data, (bytes, bytearray)):
        raise TypeError("input must be bytes")
    if len(data) < HEADER_SIZE:
        raise PlayerDataFormatError("EDIT payload shorter than header")
    if len(data) > MAX_INPUT_BYTES:
        raise PlayerDataFormatError(f"EDIT payload exceeds {MAX_INPUT_BYTES} byte safety limit")
    count = int.from_bytes(data[PLAYER_COUNT_OFFSET:PLAYER_COUNT_OFFSET + 2], "big")
    if not 1 <= count <= PLAYER_CAPACITY:
        raise PlayerDataFormatError(f"player count {count} outside capacity {PLAYER_CAPACITY}")
    table_end = PLAYER_TABLE_OFFSET + count * PLAYER_RECORD_SIZE
    if table_end > TEAM_TABLE_OFFSET or table_end > len(data):
        raise PlayerDataFormatError(f"player data section ends at 0x{table_end:X}, outside input/table boundary")
    players, appearances, warnings = [], [], []
    ids = []
    total_skills = Counter()
    total_com = Counter()
    appearance_keys = 0
    appearance_key_mismatches = 0
    for index in range(count):
        off = PLAYER_TABLE_OFFSET + index * PLAYER_RECORD_SIZE
        entry = data[off:off + PLAYER_RECORD_SIZE]
        player, appearance, row_warnings = _parse_player_entry(entry, index)
        if player["player_id"] == 0:
            raise PlayerDataFormatError(f"zero Player ID at row {index}")
        ids.append(player["player_id"])
        players.append(player)
        appearances.append(appearance)
        warnings.extend({"record_index": index, "player_id": player["player_id"], "warning": item} for item in row_warnings)
        total_skills[len(player["player_skills"])] += 1
        total_com[len(player["com_play_styles"])] += 1
        appearance_keys += int(appearance["appearance_key_present"])
        appearance_key_mismatches += int(appearance["appearance_key_present"] and not appearance["appearance_key_matches_player"])
    if len(set(ids)) != count:
        raise PlayerDataFormatError("duplicate Player IDs")
    if not all(left < right for left, right in zip(ids, ids[1:])):
        raise PlayerDataFormatError("big-endian Player IDs are not strictly increasing")
    digest = hashlib.sha256(data).hexdigest()
    return {
        "status": "player_attributes_and_appearance_decoded_with_documented_layout",
        "format": "PES18_X360_EDIT_PLAYER_DATA_AND_APPEARANCE",
        "input_size_bytes": len(data),
        "input_sha256": digest,
        "player_table": {"offset": PLAYER_TABLE_OFFSET, "player_data_bytes": PLAYER_DATA_SIZE,
                         "appearance_bytes": PLAYER_APPEARANCE_SIZE, "record_stride": PLAYER_RECORD_SIZE,
                         "record_count": count, "end_offset_exclusive": table_end,
                         "record_geometry_valid": True},
        "validation": {
            "player_ids_unique": True, "player_ids_big_endian_strictly_increasing": True,
            "all_player_records_have_expected_geometry": True,
            "ability_values_in_documented_range": not any(x["warning"] == "ability_outside_documented_40_99_range" for x in warnings),
            "age_values_in_documented_range": not any(x["warning"] == "age_outside_documented_15_50_range" for x in warnings),
            "playable_position_values_in_documented_range": not any(x["warning"] == "playable_position_rating_outside_0_2" for x in warnings),
            "appearance_keys_present": appearance_keys,
            "appearance_key_mismatches": appearance_key_mismatches,
        },
        "summary": {
            "player_count": count,
            "appearance_keys_present": appearance_keys,
            "appearance_keys_zero": count - appearance_keys,
            "player_skill_count_distribution": {str(k): v for k, v in sorted(total_skills.items())},
            "com_style_count_distribution": {str(k): v for k, v in sorted(total_com.items())},
            "warning_count": len(warnings),
            "warning_types": dict(Counter(item["warning"] for item in warnings)),
            "warning_samples": warnings[:50],
        },
        "players": players,
        "appearances": appearances,
    }


def write_outputs(report: dict, output_dir: Path) -> None:
    output_dir.mkdir(parents=True, exist_ok=True)
    players = report["players"]
    appearances = report["appearances"]
    summary = {k: v for k, v in report.items() if k not in ("players", "appearances")}
    (output_dir / "pes18-x360-player-data-audit.json").write_text(
        json.dumps(summary, indent=2, ensure_ascii=False) + "\n", encoding="utf-8"
    )
    player_fields = [
        "record_index", "record_offset", "player_id", "player_id_hex", "commentary_name_id",
        "unknown_a_hex", "nationality_region_id", "height_cm", "weight_kg", "goal_celebration_1",
        "goal_celebration_2", "age", "registered_position", "registered_position_code",
        "playing_style_id", "playing_style", "stronger_foot", "form_encoded", "form_in_game",
        "injury_resistance_encoded", "injury_resistance_in_game", "weak_foot_accuracy_encoded",
        "weak_foot_accuracy_in_game", "weak_foot_usage_encoded", "weak_foot_usage_in_game",
        "edited_created_player", "basic_settings_changed", "registered_position_changed",
        "playing_style_changed", "com_playing_styles_changed", "player_skills_changed", "motions_changed",
        "base_copy_flag", "abilities_changed", "name", "print_name", "player_skills", "player_skills_mask_hex",
        "com_play_styles", "com_play_styles_mask_hex", "playable_positions", "abilities", "motions", "raw_player_data_hex",
    ]
    with (output_dir / "pes18-x360-player-details.csv").open("w", newline="", encoding="utf-8-sig") as stream:
        writer = csv.DictWriter(stream, fieldnames=player_fields)
        writer.writeheader()
        for row in players:
            flat = dict(row)
            for key in ("player_skills", "com_play_styles", "playable_positions", "abilities", "motions"):
                flat[key] = json.dumps(flat[key], ensure_ascii=False, separators=(",", ":"))
            writer.writerow({key: flat.get(key) for key in player_fields})
    appearance_fields = [
        "record_index", "player_id", "appearance_player_id", "appearance_player_id_raw_hex",
        "appearance_key_present", "appearance_key_matches_player", "edited_face_settings",
        "edited_hairstyle_settings", "edited_physique_settings", "edited_strip_style_settings",
        "base_copy_player_id_candidate", "physique", "kit", "face_and_hair", "unknown_appearance_a",
        "unknown_appearance_bytes_0x45_0x47_hex", "raw_appearance_hex",
    ]
    with (output_dir / "pes18-x360-player-appearance.csv").open("w", newline="", encoding="utf-8-sig") as stream:
        writer = csv.DictWriter(stream, fieldnames=appearance_fields)
        writer.writeheader()
        for row in appearances:
            flat = dict(row)
            for key in ("physique", "kit", "face_and_hair"):
                flat[key] = json.dumps(flat[key], ensure_ascii=False, separators=(",", ":"))
            writer.writerow({key: flat.get(key) for key in appearance_fields})
    (output_dir / "README.txt").write_text(
        "KeeyX PES18 X360 EDIT Player Data Pack\n\n"
        "Source: verified PES18 X360 EDIT data.bin.\n"
        "Player record = 0x74-byte player data + 0x48-byte appearance entry (0xBC stride).\n"
        "Player ID is read big-endian and cross-checked by the Phase 369/372 PlayerAppearance evidence.\n"
        "CSV 1: player identities, attributes, positions, playing style, weak foot, skill and COM bitmasks.\n"
        "CSV 2: appearance key, kit/accessory IDs, physique, face/hair values, and raw appearance bytes.\n"
        "The JSON audit contains source SHA-256, geometry, counts, and anomalies.\n"
        "Values documented as encoded offsets are exported with both encoded and converted values where applicable.\n"
        "Unknown fields and appearance bytes are retained as hex; undocumented semantics are not inferred.\n"
        "This is EDIT-save data, not a full DT10 database export.\n",
        encoding="utf-8"
    )
    print(json.dumps({"status": summary["status"], "players": summary["player_table"]["record_count"],
                      "appearance_keys": summary["validation"]["appearance_keys_present"],
                      "warnings": summary["summary"]["warning_count"],
                      "files": ["pes18-x360-player-details.csv", "pes18-x360-player-appearance.csv", "pes18-x360-player-data-audit.json"]}))


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--input", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    try:
        report = parse_x360_player_data(args.input.read_bytes())
        write_outputs(report, args.output)
    except (OSError, PlayerDataFormatError) as exc:
        args.output.mkdir(parents=True, exist_ok=True)
        (args.output / "pes18-x360-player-data-audit.json").write_text(
            json.dumps({"status": "rejected", "error": str(exc)}, indent=2) + "\n", encoding="utf-8"
        )
        print(json.dumps({"status": "rejected", "error": str(exc)}))
        return 2
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
