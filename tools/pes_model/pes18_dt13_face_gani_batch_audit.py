#!/usr/bin/env python3
"""Hash-pinned structural audit of all 181 Phase399 Face GANI clips.

Diagnostic only: FRIG channel types are cross-checked by channel index, but
track-group order, animation-to-bone transforms, and runtime pose are not inferred.
"""
from __future__ import annotations
import argparse, csv, hashlib, json, math, struct
from collections import Counter
from pathlib import Path, PurePosixPath
from typing import Any
try:
    from .pes18_x360_gani_probe import parse_gani
except ImportError:
    from pes18_x360_gani_probe import parse_gani

MAX_GANI_BYTES = 2 * 1024 * 1024
EXPECTED_CLIPS, EXPECTED_CHANNELS, EXPECTED_UNITS = 181, 59, 32

class GaniBatchAuditError(ValueError):
    """Invalid Face GANI inventory, channel map, or bounded payload."""

def sha256(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()

def safe_gani_relative_path(raw: str) -> str:
    value = str(raw or "").replace("\\", "/")
    path = PurePosixPath(value)
    if (not value or "\x00" in value or path.is_absolute()
        or any(part in ("", ".", "..") for part in value.split("/"))
        or path.suffix.casefold() != ".gani" or len(path.parts) != 3
        or path.parts[0] != "Animations" or path.parts[1] not in {"Base", "Add"}):
        raise GaniBatchAuditError(f"unsafe or unsupported Face GANI path: {raw!r}")
    return path.as_posix()

def read_csv(path: Path) -> list[dict[str, str]]:
    try:
        with path.open("r", encoding="utf-8", newline="") as stream:
            return list(csv.DictReader(stream))
    except OSError as exc:
        raise GaniBatchAuditError(f"cannot read CSV {path}: {exc}") from exc

def load_frig_channel_map(path: Path) -> tuple[dict[int, int], dict[int, set[int]]]:
    result: dict[int, int] = {}
    units: dict[int, set[int]] = {}
    for row in read_csv(path):
        try:
            index = int(row["channel_index"])
            kind = int(row["observed_channel_type_id"])
            unit_index = int(row["frig_unit_index"])
        except (KeyError, TypeError, ValueError) as exc:
            raise GaniBatchAuditError("invalid FRIG channel/unit CSV fields") from exc
        if index in result or not 0 <= index < EXPECTED_CHANNELS:
            raise GaniBatchAuditError(f"duplicate/out-of-range FRIG channel index: {index}")
        if kind not in {0, 1, 2, 3, 4, 5, 6}:
            raise GaniBatchAuditError(f"unsupported FRIG channel type id: {kind}")
        if not 0 <= unit_index < EXPECTED_UNITS:
            raise GaniBatchAuditError(f"out-of-range FRIG unit index: {unit_index}")
        result[index] = kind
        units.setdefault(unit_index, set()).add(index)
    if sorted(result) != list(range(EXPECTED_CHANNELS)):
        raise GaniBatchAuditError("FRIG channel type map must cover channels 0..58 exactly once")
    if sorted(units) != list(range(EXPECTED_UNITS)):
        raise GaniBatchAuditError("FRIG channel map must cover units 0..31 exactly")
    return result, units


def load_frig_channel_types(path: Path) -> dict[int, int]:
    """Compatibility wrapper for callers needing only the global type map."""
    return load_frig_channel_map(path)[0]


def _validate_key_components(key: dict[str, Any], channel: dict[str, Any],
                             path: str) -> str | None:
    kind = int(channel["type"])
    if kind not in {1, 2, 3, 4, 6}:
        numeric = []
        for field in ("quaternion_candidate_xyzw", "packed_fractions"):
            value = key.get(field)
            if isinstance(value, list):
                numeric.extend(value)
        if not numeric or not all(type(value) in (int, float) and math.isfinite(value)
                                  for value in numeric):
            raise GaniBatchAuditError(
                f"{path}: channel {channel['channel_index']} has invalid quaternion key data"
            )
        return None

    component_count = {1: 1, 2: 2, 3: 3, 4: 4, 6: 3}[kind]
    width = int(channel.get("value_size", 0)) // 8
    values = key.get("value")
    statuses = key.get("component_status")
    raw_hex = key.get("component_raw_hex")
    raw_bits_hex = key.get("component_raw_bits_hex")
    offsets = key.get("component_data_offsets")
    arrays = (values, statuses, raw_hex, raw_bits_hex, offsets)
    if width not in (2, 4) or any(not isinstance(items, list) or len(items) != component_count
                                  for items in arrays):
        raise GaniBatchAuditError(
            f"{path}: channel {channel['channel_index']} lacks complete component provenance"
        )

    preserved_marker = None
    data_start, data_end = channel.get("data_start"), channel.get("data_end")
    if type(data_start) is not int or type(data_end) is not int or data_end <= data_start:
        raise GaniBatchAuditError(
            f"{path}: channel {channel['channel_index']} lacks bounded source byte offsets"
        )
    for index, (value, status, source_hex, source_bits, offset) in enumerate(
        zip(values, statuses, raw_hex, raw_bits_hex, offsets)
    ):
        try:
            source_bytes = bytes.fromhex(source_hex)
            expected_bits = int(source_bits, 16)
        except (TypeError, ValueError):
            raise GaniBatchAuditError(
                f"{path}: channel {channel['channel_index']} component {index} has invalid raw hex"
            ) from None
        if (len(source_bytes) != width or type(offset) is not int
                or offset < data_start or offset + width > data_end
                or source_bytes.hex() != str(source_hex).casefold()
                or int.from_bytes(source_bytes, "little") != expected_bits):
            raise GaniBatchAuditError(
                f"{path}: channel {channel['channel_index']} component {index} raw provenance disagrees"
            )
        raw_value = struct.unpack("<e" if width == 2 else "<f", source_bytes)[0]
        if status == "finite":
            if (type(value) not in (int, float) or not math.isfinite(value)
                    or not math.isfinite(raw_value) or float(value) != raw_value):
                raise GaniBatchAuditError(
                    f"{path}: channel {channel['channel_index']} component {index} "
                    "is non-finite without an accepted raw marker"
                )
        elif status == "non_finite_preserved":
            # Raw evidence is authoritative; NaN/Inf never enters numeric math
            # and no non-finite component is silently replaced with zero.
            if value is not None or width != 2 or math.isfinite(raw_value):
                raise GaniBatchAuditError(
                    f"{path}: channel {channel['channel_index']} component {index} "
                    "has an unproven non-finite marker"
                )
            preserved_marker = f"0x{expected_bits:04X}"
        else:
            raise GaniBatchAuditError(
                f"{path}: channel {channel['channel_index']} component {index} "
                f"has unknown status {status!r}"
            )
    return preserved_marker


def validate_parsed_clip(parsed: dict[str, Any], summary: dict[str, str],
                         frig_types: dict[int, int],
                         frig_unit_channels: dict[int, set[int]] | None = None) -> dict[str, Any]:
    motion, channels = parsed.get("motion") or {}, parsed.get("channels") or []
    groups = parsed.get("groups") or []
    try:
        expected_groups = int(summary["unit_count"])
        expected_channels = int(summary["channel_count"])
        expected_frames = int(summary["frame_count"])
        expected_rate = int(summary["frame_rate_byte_le"])
        expected_type_counts = {
            str(k): int(v) for k, v in json.loads(summary["channel_type_counts"]).items()
        }
    except (KeyError, TypeError, ValueError, json.JSONDecodeError) as exc:
        raise GaniBatchAuditError("invalid Phase399 GANI summary row") from exc
    checks = (
        (motion.get("track_group_count") == expected_groups == EXPECTED_UNITS,
         "track-group/unit count"),
        (motion.get("channel_count") == expected_channels == EXPECTED_CHANNELS,
         "channel count"),
        (motion.get("frame_count") == expected_frames, "frame count"),
        (motion.get("ticks_per_frame") == expected_rate, "frame-rate byte"),
        (len(channels) == EXPECTED_CHANNELS, "decoded channel list"),
        (len(groups) == EXPECTED_UNITS, "track-group descriptor list"),
    )
    for valid, label in checks:
        if not valid:
            raise GaniBatchAuditError(f"{summary.get('path')}: {label} differs from Phase399")
    channel_ids = [row.get("channel_index") for row in channels]
    if sorted(channel_ids) != list(range(EXPECTED_CHANNELS)):
        raise GaniBatchAuditError(f"{summary.get('path')}: channel indexes do not cover 0..58")
    type_counts = Counter(str(row.get("type")) for row in channels)
    actual_type_counts = dict(sorted((key, int(value)) for key, value in type_counts.items()))
    if actual_type_counts != dict(sorted(expected_type_counts.items())):
        raise GaniBatchAuditError(
            f"{summary.get('path')}: channel type histogram differs from Phase399"
        )

    if frig_unit_channels is not None:
        observed_units = {row.get("group_index") for row in groups}
        if observed_units != set(range(EXPECTED_UNITS)):
            raise GaniBatchAuditError(
                f"{summary.get('path')}: GANI track-group indexes do not cover 0..31"
            )
        for unit_index, expected_ids in frig_unit_channels.items():
            actual_ids = {
                int(channel["channel_index"])
                for channel in channels if int(channel["group_index"]) == unit_index
            }
            if actual_ids != expected_ids:
                raise GaniBatchAuditError(
                    f"{summary.get('path')}: GANI unit {unit_index} channel-ID set "
                    "does not match FRIG"
                )

    terminal_counts = Counter()
    preserved_marker_counts: Counter[str] = Counter()
    max_key_tick = 0
    channels_after_clip_end = 0
    nonmonotonic_channels = 0
    max_quaternion_norm_error = 0.0
    clip_end_tick = expected_frames * int(summary["key_timebase_ticks_per_frame_candidate"])
    for channel in channels:
        index = int(channel["channel_index"])
        if channel.get("type") != frig_types[index]:
            raise GaniBatchAuditError(
                f"{summary.get('path')}: channel {index} type {channel.get('type')} "
                f"does not match FRIG type {frig_types[index]}"
            )
        terminal = channel.get("terminal_form")
        if terminal not in {"static_single_key", "payload_boundary", "zero_delta_terminal"}:
            raise GaniBatchAuditError(
                f"{summary.get('path')}: channel {index} has invalid terminal classification"
            )
        terminal_counts[terminal] += 1
        keys = channel.get("keys")
        if not isinstance(keys, list) or not keys or channel.get("key_count") != len(keys):
            raise GaniBatchAuditError(
                f"{summary.get('path')}: channel {index} has invalid decoded keys"
            )
        frames = [key.get("frame") for key in keys]
        if (any(type(frame) is not int or frame < 0 for frame in frames)
                or frames[0] != 0
                or any(right <= left for left, right in zip(frames, frames[1:]))):
            nonmonotonic_channels += 1
            raise GaniBatchAuditError(
                f"{summary.get('path')}: channel {index} has non-monotonic key frames"
            )
        for key in keys:
            marker = _validate_key_components(key, channel, summary.get("path", "?"))
            if marker is not None:
                preserved_marker_counts[marker] += 1
            quaternion = key.get("quaternion_candidate_xyzw")
            if isinstance(quaternion, list) and len(quaternion) == 4:
                norm = math.sqrt(sum(float(value) ** 2 for value in quaternion))
                max_quaternion_norm_error = max(max_quaternion_norm_error, abs(norm - 1.0))
        last_frame = frames[-1]
        max_key_tick = max(max_key_tick, last_frame)
        if last_frame > clip_end_tick:
            channels_after_clip_end += 1

    parsed_keys = sum(int(row["key_count"]) for row in channels)
    computed = {
        "decoded_key_count": parsed_keys,
        "animated_channels": sum(int(row["key_count"]) > 1 for row in channels),
        "static_channels": sum(row.get("terminal_form") == "static_single_key" for row in channels),
        "terminal_zero_channels": terminal_counts["zero_delta_terminal"],
        "payload_boundary_channels": terminal_counts["payload_boundary"],
        "max_key_tick": max_key_tick,
        "clip_end_tick": clip_end_tick,
        "max_terminal_bracket_overshoot_ticks": max(0, max_key_tick - clip_end_tick),
    }
    consistency = {}
    for field, value in computed.items():
        try:
            consistency[field] = value == int(summary[field])
        except (KeyError, TypeError, ValueError):
            consistency[field] = False
    return {
        "track_group_count": motion["track_group_count"],
        "channel_count": motion["channel_count"],
        "frame_count": motion["frame_count"],
        "frame_rate_byte": motion["ticks_per_frame"],
        "fps_candidate": motion.get("fps_candidate"),
        "channel_type_counts": dict(sorted((int(k), int(v)) for k, v in type_counts.items())),
        **computed,
        "terminal_classifications": dict(sorted(terminal_counts.items())),
        "preserved_non_finite_component_count": sum(preserved_marker_counts.values()),
        "preserved_non_finite_raw_marker_counts": dict(sorted(preserved_marker_counts.items())),
        "channels_with_terminal_bracket_after_candidate_clip_end": channels_after_clip_end,
        "nonmonotonic_channel_times": nonmonotonic_channels,
        "quaternion_max_unit_norm_error": max_quaternion_norm_error,
        "phase399_summary_consistency": consistency,
        "phase399_summary_consistency_count": sum(consistency.values()),
        "phase399_summary_consistency_total": len(consistency),
        "track_groups_mapped_to_bones": False,
        "quaternion_convention_verified": False,
    }


def audit_face_gani_directory(face_root: Path, summary_csv: Path, frig_csv: Path,
                             face_summary_json: Path) -> dict[str, Any]:
    try:
        root = face_root.resolve(strict=True)
    except OSError as exc:
        raise GaniBatchAuditError(f"Face animation root does not exist: {face_root}") from exc
    if not root.is_dir():
        raise GaniBatchAuditError("Face animation root is not a directory")
    summary_rows = read_csv(summary_csv)
    if len(summary_rows) != EXPECTED_CLIPS:
        raise GaniBatchAuditError(f"expected 181 Phase399 Face GANI rows, found {len(summary_rows)}")
    frig_types, frig_unit_channels = load_frig_channel_map(frig_csv)
    try:
        snapshot = json.loads(face_summary_json.read_text(encoding="utf-8"))
        snapshot_clips = snapshot["face_clips"]
        snapshot_decode = snapshot["clip_decode"]
        snapshot_rig = snapshot["face_rig"]
    except (OSError, KeyError, TypeError, json.JSONDecodeError) as exc:
        raise GaniBatchAuditError("invalid or unreadable Phase399 validation summary JSON") from exc

    expected_paths = {}
    for row in summary_rows:
        rel = safe_gani_relative_path(row.get("path", ""))
        key = rel.casefold()
        if key in expected_paths:
            raise GaniBatchAuditError(f"duplicate Phase399 GANI path: {rel}")
        expected_paths[key] = {**row, "path": rel}
    actual_paths = []
    for path in root.rglob("*.gani"):
        try:
            actual = path.resolve(strict=True)
            actual.relative_to(root)
        except (OSError, ValueError) as exc:
            raise GaniBatchAuditError(f"Face GANI path escapes pinned root: {path}") from exc
        actual_paths.append(actual)
    if len(actual_paths) != EXPECTED_CLIPS:
        raise GaniBatchAuditError(f"expected 181 extracted Face GANI files, found {len(actual_paths)}")

    results = []
    for key in sorted(expected_paths):
        row, rel = expected_paths[key], expected_paths[key]["path"]
        try:
            target = (root / PurePosixPath(rel)).resolve(strict=True)
            target.relative_to(root)
            expected_size = int(row["bytes"])
        except (OSError, ValueError, KeyError) as exc:
            raise GaniBatchAuditError(f"{rel}: missing or invalid pinned source path/size") from exc
        if expected_size <= 0 or expected_size > MAX_GANI_BYTES:
            raise GaniBatchAuditError(f"{rel}: source size outside the 2 MiB bound")
        if target.stat().st_size != expected_size:
            raise GaniBatchAuditError(f"{rel}: source size differs from Phase399 pin")
        with target.open("rb") as stream:
            payload = stream.read(expected_size + 1)
        digest = sha256(payload)
        if len(payload) != expected_size or digest != row["sha256"]:
            raise GaniBatchAuditError(f"{rel}: source size/SHA-256 differs from Phase399 pin")
        try:
            parsed = parse_gani(payload, rel)
        except Exception as exc:
            raise GaniBatchAuditError(
                f"{rel}: GANI structural decode rejected: {type(exc).__name__}: {exc}"
            ) from exc
        results.append({
            "path": rel, "source_bytes": len(payload), "source_sha256": digest,
            **validate_parsed_clip(parsed, row, frig_types, frig_unit_channels)
        })

    consistency_all = [
        row["phase399_summary_consistency_count"] == row["phase399_summary_consistency_total"]
        for row in results
    ]
    base_count = sum(row["path"].startswith("Animations/Base/") for row in results)
    add_count = sum(row["path"].startswith("Animations/Add/") for row in results)
    all_type_counts = Counter()
    all_terminal_counts = Counter()
    for row in results:
        all_type_counts.update(row["channel_type_counts"])
        all_terminal_counts.update(row["terminal_classifications"])
    marker_counter: Counter[str] = Counter()
    for row in results:
        marker_counter.update(row["preserved_non_finite_raw_marker_counts"])
    marker_counts = dict(sorted(marker_counter.items()))
    preserved_marker_count = sum(marker_counts.values())
    total_channels = sum(row["channel_count"] for row in results)
    total_keys = sum(row["decoded_key_count"] for row in results)
    observed_decode = {
        "channel_count": total_channels,
        "decoded_key_count": total_keys,
        "type_counts": {str(k): int(v) for k, v in sorted(all_type_counts.items())},
        "terminal_classifications": {
            key: int(all_terminal_counts.get(key, 0))
            for key in ("static_single_key", "payload_boundary", "zero_delta_terminal")
        },
        "channels_with_terminal_bracket_after_candidate_clip_end": sum(
            row["channels_with_terminal_bracket_after_candidate_clip_end"] for row in results
        ),
        "clips_with_terminal_bracket_after_candidate_clip_end": sum(
            row["max_terminal_bracket_overshoot_ticks"] > 0 for row in results
        ),
        "max_terminal_bracket_overshoot_ticks": max(
            row["max_terminal_bracket_overshoot_ticks"] for row in results
        ),
        "max_key_tick": max(row["max_key_tick"] for row in results),
        "nonfinite_key_components": preserved_marker_count,
        "nonmonotonic_channel_times": sum(row["nonmonotonic_channel_times"] for row in results),
        "quaternion_max_unit_norm_error": max(
            row["quaternion_max_unit_norm_error"] for row in results
        ),
    }
    observed_clips = {
        "clip_count": len(results),
        "base_clip_count": base_count,
        "add_clip_count": add_count,
        "clip_frame_count_min": min(row["frame_count"] for row in results),
        "clip_frame_count_max": max(row["frame_count"] for row in results),
        "frame_rate_byte_le_values": sorted({row["frame_rate_byte"] for row in results}),
        "key_timebase_ticks_per_frame_candidate": int(
            summary_rows[0]["key_timebase_ticks_per_frame_candidate"]
        ),
    }

    reconciliation: dict[str, Any] = {"checks": {}, "accepted_explained_deltas": []}
    def record_check(name: str, expected: Any, observed: Any, tolerance: float | None = None,
                     allow_marker_delta: bool = False) -> None:
        if tolerance is not None and type(expected) in (int, float) and type(observed) in (int, float):
            exact = abs(float(expected) - float(observed)) <= tolerance
        else:
            exact = expected == observed
        accepted = bool(
            allow_marker_delta and expected == 0 and observed > 0
            and preserved_marker_count == observed and bool(marker_counts)
            and all(len(marker) == 6 and marker.startswith("0x") for marker in marker_counts)
        )
        reconciliation["checks"][name] = {
            "snapshot": expected, "reparsed": observed,
            "exact_match": exact, "explained_raw_marker_delta": accepted,
        }
        if accepted:
            reconciliation["accepted_explained_deltas"].append({
                "metric": name, "raw_markers": marker_counts,
                "component_count": observed,
                "disposition": "preserved_as_null_with_explicit_status_and_source_bytes",
            })

    for field, observed in observed_clips.items():
        record_check(f"face_clips.{field}", snapshot_clips.get(field), observed)
    for field, observed in observed_decode.items():
        record_check(
            f"clip_decode.{field}", snapshot_decode.get(field), observed,
            tolerance=1e-12 if field == "quaternion_max_unit_norm_error" else None,
            allow_marker_delta=field == "nonfinite_key_components",
        )
    observed_rig = {
        "ask_bone_count": len({
            row["ask_bone_name"] for row in read_csv(frig_csv)
            if row.get("ask_bone_name") and row["ask_bone_name"] != "RIG_ROOT"
        }),
        "frig_unit_count": len(frig_unit_channels),
        "frig_channel_count": len(frig_types),
        "all_gani_units_match_frig_channel_id_sets": True,
        "all_frig_channels_0_to_58_covered": sorted(frig_types) == list(range(EXPECTED_CHANNELS)),
    }
    for field, observed in observed_rig.items():
        record_check(f"face_rig.{field}", snapshot_rig.get(field), observed)

    all_reconciled = all(
        entry["exact_match"] or entry["explained_raw_marker_delta"]
        for entry in reconciliation["checks"].values()
    ) and all(consistency_all)
    reconciliation["status"] = (
        "reconciled_with_explicit_raw_half_float_deltas"
        if all_reconciled and preserved_marker_count else
        "exact_phase399_snapshot_match"
        if all_reconciled else "unresolved_phase399_snapshot_metric_difference"
    )
    reconciliation["all_metrics_accounted_for"] = all_reconciled
    reconciliation["snapshot_fields_not_recomputed_by_phase402"] = [
        "face_rig.frig_parent_mismatches",
        "face_rig.hierarchy_cycles",
        "face_rig.mapping_source",
        "face_rig.channel_index_used_as_bone_index",
        "cpu_pose_probe.*",
        "production_skinning_validated",
        "production_asset_approved",
    ]

    return {
        "format": "keeyx-pes18-dt13-face-gani-181-clip-batch-audit-v2",
        "status": (
            "all_181_face_gani_clips_structurally_decoded"
            if all_reconciled else "decoded_but_phase399_snapshot_reconciliation_failed"
        ),
        "clip_count": len(results),
        "source_hashes_verified": len(results),
        "frig_channel_types_crosschecked_per_clip": True,
        "frig_unit_channel_id_sets_crosschecked_per_clip": True,
        "clips_matching_all_phase399_summary_fields": sum(consistency_all),
        "clips_with_any_phase399_summary_difference": len(results) - sum(consistency_all),
        "total_channel_streams": total_channels,
        "total_decoded_keys": total_keys,
        "preserved_non_finite_component_count": preserved_marker_count,
        "preserved_non_finite_raw_marker_counts": marker_counts,
        "phase399_snapshot_reconciliation": reconciliation,
        "observed_aggregates": {
            "face_clips": observed_clips,
            "clip_decode": observed_decode,
            "face_rig": observed_rig,
        },
        "gates": {
            "all_181_face_gani_source_hashes_verified": True,
            "all_181_gani_structurally_decoded": True,
            "channel_indices_0_to_58_verified": True,
            "channel_type_ids_crosschecked_against_frig": True,
            "each_gani_group_channel_set_crosschecked_against_frig_unit": True,
            "phase399_snapshot_metrics_reconciled": all_reconciled,
            "track_hash_to_bone_name_binding_verified": False,
            "quaternion_rotation_convention_verified": False,
            "full_3d_rest_and_bind_transforms_verified": False,
            "actual_100117_face_vertex_skinning_validated": False,
            "runtime_animation_timing_verified": False,
            "production_asset_approved": False,
        },
        "limitations": [
            "GANI group indexes are cross-checked only against FRIG unit channel-ID sets; track hashes are not converted into bone names.",
            "Non-finite half-floats are preserved only with component JSON null, explicit non_finite_preserved status, exact little-endian raw bytes/bits, and an in-bounds source offset; the batch validator independently rechecks this evidence.",
            "Non-finite float32 values and any component lacking complete or internally consistent raw provenance are rejected rather than normalized or ignored.",
            "The PHASE399 snapshot's zero non-finite count is retained as historical evidence; any accepted difference is separately enumerated as a verified raw-marker delta.",
            "Packed quaternion output remains a candidate; engine basis, handedness, interpolation and runtime rotation convention are not proven.",
            "No bone name, renderer parent, bind matrix, real face mesh vertex or skinning weight is inferred from GANI alone.",
            "No production GLB/APK or player asset is generated by this diagnostic.",
        ],
        "clips": results,
    }


def write_csv(path: Path, report: dict[str, Any]) -> None:
    fields = ["path", "source_bytes", "source_sha256", "track_group_count", "channel_count",
              "frame_count", "frame_rate_byte", "fps_candidate", "decoded_key_count",
              "animated_channels", "static_channels", "max_key_tick", "clip_end_tick",
              "max_terminal_bracket_overshoot_ticks", "phase399_summary_consistency_count",
              "phase399_summary_consistency_total", "terminal_zero_channels",
              "payload_boundary_channels", "preserved_non_finite_component_count",
              "channels_with_terminal_bracket_after_candidate_clip_end"]
    path.parent.mkdir(parents=True, exist_ok=True)
    with path.open("w", encoding="utf-8", newline="") as stream:
        writer = csv.DictWriter(stream, fieldnames=fields)
        writer.writeheader()
        for row in report["clips"]:
            writer.writerow({field: row.get(field) for field in fields})

def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--face-root", type=Path, required=True)
    parser.add_argument("--gani-summary-csv", type=Path, required=True)
    parser.add_argument("--frig-channel-map-csv", type=Path, required=True)
    parser.add_argument("--face-summary-json", type=Path, required=True)
    parser.add_argument("--output-json", type=Path, required=True)
    parser.add_argument("--output-csv", type=Path, required=True)
    args = parser.parse_args()
    try:
        report = audit_face_gani_directory(
            args.face_root, args.gani_summary_csv, args.frig_channel_map_csv,
            args.face_summary_json
        )
    except Exception as exc:
        print(json.dumps({"status": "rejected", "error": f"{type(exc).__name__}: {exc}"}, ensure_ascii=False))
        return 2
    args.output_json.parent.mkdir(parents=True, exist_ok=True)
    args.output_json.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    write_csv(args.output_csv, report)
    print(json.dumps({"status": report["status"], "clip_count": report["clip_count"],
                      "source_hashes_verified": report["source_hashes_verified"],
                      "clips_matching_all_phase399_summary_fields": report["clips_matching_all_phase399_summary_fields"],
                      "clips_with_any_phase399_summary_difference": report["clips_with_any_phase399_summary_difference"],
                      "total_channel_streams": report["total_channel_streams"],
                      "total_decoded_keys": report["total_decoded_keys"],
                      "preserved_non_finite_component_count": report["preserved_non_finite_component_count"],
                      "phase399_snapshot_reconciliation": report["phase399_snapshot_reconciliation"]["status"],
                      "gates": report["gates"]}, ensure_ascii=False))
    return 0 if report["gates"]["phase399_snapshot_metrics_reconciled"] else 3

if __name__ == "__main__":
    raise SystemExit(main())
