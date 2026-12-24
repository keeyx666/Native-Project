#!/usr/bin/env python3
"""Decode PES18 X360 EDIT Team Game Plan records against Team/roster tables."""
from __future__ import annotations
import argparse, csv, hashlib, json
from pathlib import Path

GAME_PLAN_OFFSET = 0x488B74
GAME_PLAN_RECORD_SIZE = 0x274
PRESETS = {"main_offensive": 0x004, "defensive": 0x0A4, "custom": 0x144}
UNUSED_TEAM_ID = 0x03FFFF
POSITION_CODES = set(range(13))
ATTACK_IDS = set(range(10))
DEFENCE_IDS = {0, 10, 11, 12, 14, 15}  # 0x0D Tight Marking is not editable in EDIT mode

class GamePlanFormatError(ValueError):
    pass

def _binary(label, value):
    if value not in (0, 1):
        raise GamePlanFormatError(f"{label} must be 0/1, got {value}")

def _preset(raw, label):
    if len(raw) != 0xA0:
        raise GamePlanFormatError(f"{label} preset must be 0xA0 bytes")
    positions = {}
    for name, offset in (("kick_off", 0x00), ("in_possession", 0x21), ("out_of_possession", 0x42)):
        values = list(raw[offset:offset + 11])
        if any(v not in POSITION_CODES for v in values):
            raise GamePlanFormatError(f"{label} has invalid position code in {name}")
        positions[name] = values
    coordinates = {name: [list(raw[o+i*2:o+i*2+2]) for i in range(11)]
                   for name, o in (("kick_off", 0x0B), ("in_possession", 0x2C), ("out_of_possession", 0x4D))}
    enums = {"attacking_style": (0x63, {0,1}), "build_up": (0x64, {0,1}),
             "attacking_area": (0x65, {0,1}), "positioning": (0x66, {0,1}),
             "defensive_style": (0x67, {0,1}), "containment_area": (0x68, {0,1}),
             "pressuring": (0x69, {0,1})}
    tactics = {}
    for name, (offset, allowed) in enums.items():
        value = raw[offset]
        if value not in allowed:
            raise GamePlanFormatError(f"{label} {name} invalid: {value}")
        tactics[name] = value
    for name, offset in (("support_range",0x8C), ("defensive_line",0x8E), ("compactness",0x8F)):
        value = raw[offset]
        if not 1 <= value <= 10:
            raise GamePlanFormatError(f"{label} {name} outside 1..10: {value}")
        tactics[name] = value
    def instructions(specs, allowed):
        out = []
        for name, offset in specs:
            value, target = raw[offset], raw[offset+4]
            if value not in allowed:
                raise GamePlanFormatError(f"{label} {name} invalid instruction 0x{value:02X}")
            if target != 0xFF and target > 31:
                raise GamePlanFormatError(f"{label} {name} target index outside 0..31/FF")
            out.append({"slot": name, "instruction_id": value, "target_player_index": target,
                        "unknown_before_target_hex": raw[offset+1:offset+4].hex(),
                        "unknown_after_target_hex": raw[offset+5:offset+8].hex()})
        return out
    attack = instructions((("attack_1",0x6C),("attack_2",0x74)), ATTACK_IDS)
    defence = instructions((("defence_1",0x7C),("defence_2",0x84)), DEFENCE_IDS)
    marking = list(raw[0x91:0x9C])
    if any(v != 0xFF and v > 31 for v in marking):
        raise GamePlanFormatError(f"{label} man-marking index outside 0..31/FF")
    _binary(f"{label} fluid_formation", raw[0x9C])
    return {"player_positions": positions, "player_coordinates": coordinates, "tactics": tactics,
            "attacking_instructions": attack, "defensive_instructions": defence,
            "man_marking_opponent_indexes": marking, "fluid_formation": bool(raw[0x9C]),
            "unknown_regions_hex": {"0x06A_0x06B": raw[0x6A:0x6C].hex(), "0x09D_0x09F": raw[0x9D:0xA0].hex()},
            "raw_preset_hex": raw.hex()}

def parse_x360_gameplans(data, teams, team_assignments):
    """Parse one Game Plan per Team plus the final unused reserved record."""
    if not isinstance(data, (bytes, bytearray)):
        raise TypeError("input must be bytes")
    if not 1 <= len(teams) <= 750:
        raise GamePlanFormatError(f"invalid verified Team count: {len(teams)}")
    team_by_id = {}
    for team in teams:
        tid = int(team["team_id_be_candidate"])
        if tid in team_by_id:
            raise GamePlanFormatError(f"duplicate Team ID in supplied Team table: {tid}")
        team_by_id[tid] = team
    rosters = {tid: {} for tid in team_by_id}
    for row in team_assignments:
        tid, slot, pid = int(row["team_id_be_candidate"]), int(row["slot_index"]), int(row["player_id_be_candidate"])
        if tid not in rosters or not 0 <= slot < 32 or pid <= 0:
            raise GamePlanFormatError(f"invalid Team-Player assignment: Team={tid}, slot={slot}, player={pid}")
        if slot in rosters[tid]:
            raise GamePlanFormatError(f"duplicate roster slot {slot} for Team {tid}")
        rosters[tid][slot] = pid
    count = len(teams) + 1
    end = GAME_PLAN_OFFSET + count * GAME_PLAN_RECORD_SIZE
    if end > len(data):
        raise GamePlanFormatError(f"Game Plan section ends at 0x{end:X}, beyond input 0x{len(data):X}")
    seen, plans, unused = set(), [], 0
    totals = {"team_records_matched":0, "lineup_index_count":0, "starting_player_count":0,
              "empty_reserve_index_references":0, "taker_references":0}
    takers = {"long_free_kick":0x204, "short_free_kick":0x205, "backup_free_kick":0x206,
              "left_corner":0x207, "right_corner":0x208, "penalty":0x209,
              "join_attack_1":0x20A, "join_attack_2":0x20B, "join_attack_3":0x20C, "captain":0x20D}
    for i in range(count):
        off = GAME_PLAN_OFFSET + i * GAME_PLAN_RECORD_SIZE
        rec = data[off:off+GAME_PLAN_RECORD_SIZE]
        if len(rec) != GAME_PLAN_RECORD_SIZE:
            raise GamePlanFormatError(f"truncated Game Plan record {i}")
        tid = int.from_bytes(rec[:4], "big")
        if tid == UNUSED_TEAM_ID:
            unused += 1
            if i != count-1:
                raise GamePlanFormatError("unused Game Plan record must be the final reserved slot")
            if any(rec[0x1E4:0x214]):
                raise GamePlanFormatError("unused Game Plan record unexpectedly contains lineup roles")
            continue
        if tid not in team_by_id:
            raise GamePlanFormatError(f"Game Plan record {i} references unknown Team ID {tid}")
        if tid in seen:
            raise GamePlanFormatError(f"duplicate Game Plan for Team ID {tid}")
        seen.add(tid); totals["team_records_matched"] += 1
        lineup = list(rec[0x1E4:0x204]); active = [v for v in lineup if v != 0xFF]
        if any(v > 31 and v != 0xFF for v in lineup) or len(active) != len(set(active)):
            raise GamePlanFormatError(f"Team {tid} has invalid or duplicate lineup indexes")
        roster = rosters[tid]
        empty_refs = [v for v in active if v not in roster]
        if any(v not in roster for v in lineup[:11]):
            raise GamePlanFormatError(f"Team {tid} starting lineup references an empty Team-Player slot")
        missing = sorted(set(roster) - set(active))
        if missing:
            raise GamePlanFormatError(f"Team {tid} Game Plan omits populated roster slots {missing[:8]}")
        player_ids = [roster.get(v) if v != 0xFF else None for v in lineup]
        if any(v is None for v in player_ids[:11]):
            raise GamePlanFormatError(f"Team {tid} has unresolved starting player IDs")
        preset_rows = {name: _preset(rec[o:o+0xA0], f"Team {tid} {name}") for name,o in PRESETS.items()}
        roles = {}
        for name, pos in takers.items():
            index = rec[pos]
            if index != 0xFF and index > 31:
                raise GamePlanFormatError(f"Team {tid} {name} index outside 0..31/FF")
            pid = roster.get(index) if index != 0xFF else None
            if index != 0xFF and pid is None:
                raise GamePlanFormatError(f"Team {tid} {name} points to empty roster slot {index}")
            roles[name] = {"roster_index": None if index == 0xFF else index, "player_id": pid}
            totals["taker_references"] += int(index != 0xFF)
        auto_sub, auto_lineup = rec[0x20E], rec[0x212]
        if auto_sub not in (0,1,2,3) or auto_lineup not in (0,2,3,4):
            raise GamePlanFormatError(f"Team {tid} has invalid auto-substitution/lineup setting")
        for name, pos in (("auto_offside_trap",0x20F),("auto_change_preset_tactics",0x210),("auto_change_attack_defence_level",0x211)):
            _binary(f"Team {tid} {name}", rec[pos])
        plans.append({"record_index":i,"record_offset":off,"team_id":tid,
            "team_name":str(team_by_id[tid].get("team_name","")),
            "team_short_name":str(team_by_id[tid].get("team_short_name","")),
            "lineup_roster_indexes":lineup,"lineup_player_ids":player_ids,
            "starting_player_ids":player_ids[:11],"bench_player_ids":player_ids[11:],
            "empty_reserve_index_references":empty_refs,"presets":preset_rows,"set_piece_takers":roles,
            "players_to_join_attack_indexes":list(rec[0x20A:0x20D]),"captain_roster_index":rec[0x20D],
            "auto_settings":{"substitution":auto_sub,"offside_trap":bool(rec[0x20F]),
                "change_preset_tactics":bool(rec[0x210]),"change_attack_defence_level":bool(rec[0x211]),
                "lineup_select":auto_lineup,"unknown_byte_0x213":rec[0x213]},
            "unknown_padding_hex":rec[0x214:0x274].hex()})
        totals["lineup_index_count"] += len(active)
        totals["starting_player_count"] += 11
        totals["empty_reserve_index_references"] += len(empty_refs)
    if unused != 1:
        raise GamePlanFormatError(f"expected one unused Game Plan slot, found {unused}")
    if seen != set(team_by_id):
        raise GamePlanFormatError(f"missing Game Plan rows for Team IDs {sorted(set(team_by_id)-seen)[:8]}")
    trailing = bytes(data[end:])
    trailing_all_zero = not any(trailing)
    trailing_sha256 = hashlib.sha256(trailing).hexdigest()
    return {"status":"team_gameplans_decoded_and_cross_checked","format":"PES18_X360_EDIT_TEAM_GAME_PLAN",
        "source_size_bytes":len(data),"source_sha256":hashlib.sha256(data).hexdigest(),
        "section":{"offset":GAME_PLAN_OFFSET,"record_size":GAME_PLAN_RECORD_SIZE,"record_count":count,
            "team_record_count":len(teams),"unused_record_count":unused,"end_offset_exclusive":end,"presets_per_team":3,
            "trailing_bytes_count":len(trailing),"trailing_all_zero":trailing_all_zero,"trailing_sha256":trailing_sha256},
        "validation":{"team_ids_unique_and_matched":True,"every_team_has_one_gameplan":True,
            "all_11_starters_resolve_to_roster_players":True,"all_populated_roster_slots_appear_in_lineup":True,
            "lineup_indexes_unique_per_team":True,"tactic_enums_and_sliders_in_documented_ranges":True,
            "set_piece_takers_resolve_to_roster_players":True},
        "counts":totals,"limitations":[
            "This decodes the X360 EDIT Game Plan snapshot, not external DT10 Tactics.bin/TacticsFormation.bin.",
            "Player role/coordinate values remain documented raw values; no formation-name inference is made.",
            "Unknown and padding bytes are preserved as hex and are not assigned undocumented meanings.",
            "Player attributes, skills, transfer history and database-only players outside this EDIT save are not decoded."],
        "game_plans":plans}

def write_outputs(report, output_dir):
    output_dir.mkdir(parents=True,exist_ok=True); plans=report["game_plans"]
    summary={k:v for k,v in report.items() if k!="game_plans"}
    (output_dir/"pes18-x360-gameplan-audit.json").write_text(json.dumps(summary,indent=2,ensure_ascii=False)+"\n",encoding="utf-8")
    fields=["record_index","record_offset","team_id","team_name","team_short_name","lineup_roster_indexes",
            "lineup_player_ids","starting_player_ids","bench_player_ids","empty_reserve_index_references",
            "set_piece_takers","players_to_join_attack_indexes","captain_roster_index","auto_settings"]
    with (output_dir/"pes18-x360-gameplans.csv").open("w",newline="",encoding="utf-8-sig") as f:
        w=csv.DictWriter(f,fieldnames=fields); w.writeheader()
        for plan in plans:
            row=dict(plan)
            for key in ("lineup_roster_indexes","lineup_player_ids","starting_player_ids","bench_player_ids",
                        "empty_reserve_index_references","set_piece_takers","players_to_join_attack_indexes","auto_settings"):
                row[key]=json.dumps(row[key],ensure_ascii=False,separators=(",",":"))
            w.writerow({k:row.get(k) for k in fields})
    fields=["team_id","team_name","preset","player_positions","player_coordinates","tactics",
            "attacking_instructions","defensive_instructions","man_marking_opponent_indexes","fluid_formation",
            "unknown_regions_hex","raw_preset_hex"]
    with (output_dir/"pes18-x360-gameplan-presets.csv").open("w",newline="",encoding="utf-8-sig") as f:
        w=csv.DictWriter(f,fieldnames=fields); w.writeheader()
        for plan in plans:
            for name,preset in plan["presets"].items():
                row={"team_id":plan["team_id"],"team_name":plan["team_name"],"preset":name,**preset}
                for key in fields[3:]:
                    if isinstance(row.get(key),(dict,list)):
                        row[key]=json.dumps(row[key],ensure_ascii=False,separators=(",",":"))
                w.writerow({k:row.get(k) for k in fields})
    print(json.dumps({"status":summary["status"],"team_count":summary["section"]["team_record_count"],
        "gameplan_count":summary["section"]["record_count"],"starting_players":summary["counts"]["starting_player_count"],
        "empty_reserve_index_references":summary["counts"]["empty_reserve_index_references"]}))

def main():
    ap=argparse.ArgumentParser()
    ap.add_argument("--input",type=Path,required=True)
    ap.add_argument("--teams-csv",type=Path,required=True)
    ap.add_argument("--assignments-csv",type=Path,required=True)
    ap.add_argument("--output",type=Path,required=True)
    args=ap.parse_args()
    try:
        data=args.input.read_bytes()
        with args.teams_csv.open("r",encoding="utf-8-sig",newline="") as f: teams=list(csv.DictReader(f))
        with args.assignments_csv.open("r",encoding="utf-8-sig",newline="") as f: assignments=list(csv.DictReader(f))
        if not teams: raise GamePlanFormatError("Team identity CSV is empty")
        write_outputs(parse_x360_gameplans(data,teams,assignments),args.output)
    except (OSError,KeyError,TypeError,ValueError) as exc:
        args.output.mkdir(parents=True,exist_ok=True)
        (args.output/"pes18-x360-gameplan-audit.json").write_text(json.dumps({"status":"rejected","error":str(exc)},indent=2)+"\n",encoding="utf-8")
        print(json.dumps({"status":"rejected","error":str(exc)})); return 2
    return 0

if __name__ == "__main__": raise SystemExit(main())
