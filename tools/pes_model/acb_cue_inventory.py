#!/usr/bin/env python3
"""Inventory PES2018 CRI ACB cue names and match them to AFS2/HCA streams.

The ACB parser is supplied by the pinned, MIT-licensed acbtoolkit checkout in CI.
This script only reads extracted files and writes reports / selected HCA previews.
"""
from __future__ import annotations
import argparse
import json
import re
import struct
from pathlib import Path

from acbtoolkit import AcbFile

def parse_afs2(path: Path):
    data = path.read_bytes()
    if len(data) < 16 or data[:4] != b"AFS2":
        raise ValueError(f"{path.name}: missing AFS2 header")
    version, offset_size, id_size, flags = data[4:8]
    if offset_size not in (2, 3, 4, 8) or id_size not in (1, 2, 4, 8):
        raise ValueError(f"{path.name}: unsupported AFS2 entry widths")
    # PES18's AFS2 v1 banks use little-endian count/alignment. Validate the
    # resulting table bounds instead of trusting a byte-order assumption.
    count = struct.unpack_from("<I", data, 8)[0]
    alignment = struct.unpack_from("<H", data, 12)[0]
    subkey = struct.unpack_from("<H", data, 14)[0]
    if count <= 0 or count > 2_000_000:
        raise ValueError(f"{path.name}: implausible AFS2 stream count {count}")
    ids_start = 16
    ids_end = ids_start + count * id_size
    offsets_start = ids_end
    # AFS2 stores N+1 offsets; the final value is the end sentinel for stream N-1.
    offsets_end = offsets_start + (count + 1) * offset_size
    if offsets_end > len(data):
        raise ValueError(f"{path.name}: AFS2 index table exceeds file bounds")

    def read_ints(start, size, endian, n):
        return [int.from_bytes(data[start+i*size:start+(i+1)*size], endian)
                for i in range(n)]

    ids_le = read_ints(ids_start, id_size, "little", count)
    ids_be = read_ints(ids_start, id_size, "big", count)
    offsets_le = read_ints(offsets_start, offset_size, "little", count + 1)
    offsets_be = read_ints(offsets_start, offset_size, "big", count + 1)

    def valid_offsets(values):
        return (
            bool(values)
            and values[0] >= offsets_end
            and all(a < b for a, b in zip(values, values[1:]))
            and values[-1] <= len(data)
        )
    if not valid_offsets(offsets_le) and not valid_offsets(offsets_be):
        raise ValueError(f"{path.name}: no plausible monotonic AFS2 offset table")
    offsets = offsets_le if valid_offsets(offsets_le) else offsets_be
    return {
        "path": path,
        "data": data,
        "version": version,
        "offset_size": offset_size,
        "id_size": id_size,
        "flags": flags,
        "count": count,
        "alignment": alignment,
        "subkey": subkey,
        "ids_le": ids_le,
        "ids_be": ids_be,
        "offsets": offsets,
        "offsets_end": offsets_end,
        "offset_endian": "little" if offsets is offsets_le else "big",
    }

def safe_name(value: str) -> str:
    clean = re.sub(r"[^A-Za-z0-9_.-]+", "_", value or "unnamed")
    return clean[:80] or "unnamed"

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("acb_dir", type=Path)
    ap.add_argument("awb_dir", type=Path)
    ap.add_argument("--output", type=Path, required=True)
    ap.add_argument("--samples-per-bank", type=int, default=2)
    args = ap.parse_args()
    args.output.mkdir(parents=True, exist_ok=True)
    preview_dir = args.output / "hca-preview"
    preview_dir.mkdir(parents=True, exist_ok=True)

    banks = []
    for acb_path in sorted(args.acb_dir.glob("*.acb")):
        acb = AcbFile(acb_path)
        cue_table = acb.table("Cue")
        waveform_table = acb.table("Waveform")
        if cue_table is None or waveform_table is None:
            raise SystemExit(f"{acb_path.name}: missing Cue or Waveform table")
        awb_path = args.awb_dir / f"{acb_path.stem}.awb"
        awb = parse_afs2(awb_path) if awb_path.is_file() else None

        waveform_count = waveform_table.row_count
        waveform_rows = []
        for i in range(waveform_count):
            columns = waveform_table.column_names()
            legacy_id = waveform_table.u32(i, "Id", 0xFFFFFFFF)
            streaming = waveform_table.u16(i, "Streaming", 0)
            if waveform_table.has("StreamAwbId"):
                stream_id = waveform_table.u16(i, "StreamAwbId", 0xFFFF)
            elif streaming == 1 and legacy_id != 0xFFFFFFFF:
                # PES18 ACB 1.16 uses Id + Streaming instead of StreamAwbId.
                stream_id = legacy_id
            else:
                stream_id = 0xFFFF
            waveform_rows.append({
                "index": i,
                "id": legacy_id,
                "streaming": streaming,
                "stream_id": None if stream_id == 0xFFFF else stream_id,
                "encode_type": waveform_table.u16(i, "EncodeType", 0),
                "channels": waveform_table.u16(i, "NumChannels", 0),
                "sample_rate": waveform_table.u32(i, "SamplingRate", 0),
                "samples": waveform_table.u32(i, "NumSamples", 0),
                "loop_flag": waveform_table.u16(i, "LoopFlag", 0),
            })

        cues = []
        sample_candidates = []
        for cue in acb.cues():
            ref_type = cue_table.u16(cue.index, "ReferenceType", cue.reference_type)
            ref_index = cue_table.u16(cue.index, "ReferenceIndex", 0xFFFF)
            waveform_indices = acb.cue_waveforms(cue)
            cue_waveforms = []
            for wf_index in waveform_indices:
                if not 0 <= wf_index < len(waveform_rows):
                    continue
                wf = waveform_rows[wf_index]
                duration = wf["samples"] / wf["sample_rate"] if wf["sample_rate"] else 0
                cue_waveforms.append({
                    "waveform_index": wf_index,
                    "stream_id": wf["stream_id"],
                    "streaming": wf["streaming"],
                    "duration_seconds": round(duration, 3),
                    "sample_rate": wf["sample_rate"],
                    "channels": wf["channels"],
                    "encode_type": wf["encode_type"],
                    "loop_flag": wf["loop_flag"],
                })
            cues.append({
                "cue_index": cue.index,
                "cue_name": cue.name,
                "reference_type": ref_type,
                "reference_index": ref_index,
                "waveforms": cue_waveforms,
            })
            if cue_waveforms and cue_waveforms[0]["stream_id"] is not None:
                sample_candidates.append((cue, cue_waveforms[0]))

        awb_report = None
        # ACBs can exist without a companion AWB in partial or size-bounded extracts.
        # Keep these defaults defined so the cue inventory can still report unresolved streams.
        stream_map = {}
        preview_count = 0
        if awb:
            # Select ID byte order by matching the ACB's declared legacy stream IDs.
            acb_ids = {w["stream_id"] for w in waveform_rows if w["stream_id"] is not None}
            overlap_le = len(acb_ids.intersection(awb["ids_le"]))
            overlap_be = len(acb_ids.intersection(awb["ids_be"]))
            stream_ids = awb["ids_le"] if overlap_le >= overlap_be else awb["ids_be"]
            id_endian = "little" if overlap_le >= overlap_be else "big"
            stream_map = {sid: i for i, sid in enumerate(stream_ids)}
            matched = sum(1 for sid in acb_ids if sid in stream_map)
            awb_report = {
                "file": awb_path.name,
                "bytes": len(awb["data"]),
                "version": awb["version"],
                "stream_count": awb["count"],
                "offset_size": awb["offset_size"],
                "id_size": awb["id_size"],
                "id_endian_selected": id_endian,
                "offset_endian_selected": awb["offset_endian"],
                "alignment": awb["alignment"],
                "hca_subkey": awb["subkey"],
                "acb_stream_ids": len(acb_ids),
                "acb_stream_ids_matched": matched,
                "all_acb_stream_ids_mapped": matched == len(acb_ids),
            }

            preview_count = 0
        preview_by_cue_index = {}
        for cue, wf in sample_candidates:
            if preview_count >= args.samples_per_bank:
                break
            sid = wf["stream_id"]
            if sid not in stream_map:
                continue
            pos = stream_map[sid]
            start_offset = awb["offsets"][pos]
            end_offset = awb["offsets"][pos+1] if pos+1 < len(awb["offsets"]) else len(awb["data"])
            payload = awb["data"][start_offset:end_offset]
            magic_at = payload.find(b"HCA\x00", 0, min(32, len(payload)))
            if magic_at < 0:
                continue
            hca = payload[magic_at:]
            out_name = f"{acb_path.stem}_cue{cue.index:05d}_{safe_name(cue.name)}.hca"
            out_path = preview_dir / out_name
            out_path.write_bytes(hca)
            preview_by_cue_index[cue.index] = {
                "file": out_name,
                "stream_id": sid,
                "stream_index": pos,
                "offset": start_offset,
                "prefix_bytes_before_hca": magic_at,
                "hca_bytes": len(hca),
                "duration_seconds": wf["duration_seconds"],
                "sample_rate": wf["sample_rate"],
            }
            preview_count += 1

        # Attach previews by cue index; AcbFile Cue objects are dataclasses.
        cue_lookup = {item["cue_index"]: item for item in cues}
        for cue_index, marker in preview_by_cue_index.items():
            if cue_index in cue_lookup:
                cue_lookup[cue_index]["preview"] = marker

        banks.append({
            "acb": acb_path.name,
            "cue_sheet_name": acb.name,
            "acb_version": acb.version,
            "cue_count": len(cues),
            "cue_reference_type_counts": {
                str(value): sum(c["reference_type"] == value for c in cues)
                for value in sorted({c["reference_type"] for c in cues})
            },
            "waveform_count": waveform_count,
            "streaming_waveform_count": sum(w["streaming"] == 1 for w in waveform_rows),
            "awb": awb_report,
            "cues": cues,
        })

    result = {
        "banks": banks,
        "total_cues": sum(b["cue_count"] for b in banks),
        "total_waveforms": sum(b["waveform_count"] for b in banks),
        "preview_files": [p.name for p in sorted(preview_dir.glob("*.hca"))],
        "limitations": (
            "Cue names are internal identifiers, not verified spoken transcripts. "
            "HCA samples are decoded only in the separate FFmpeg probe step; semantic "
            "classification still requires listening to the clips."
        ),
    }
    out = args.output / "acb-cue-inventory.json"
    out.write_text(json.dumps(result, indent=2, ensure_ascii=False), encoding="utf-8")
    print(json.dumps({
        "banks": len(banks),
        "cues": result["total_cues"],
        "waveforms": result["total_waveforms"],
        "previews": len(result["preview_files"]),
        "output": str(out),
    }))

if __name__ == "__main__":
    main()
