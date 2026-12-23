#!/usr/bin/env python3
"""Find PES2018 CPK entries that may contain commentary, stadium, or match audio."""
from __future__ import annotations
import argparse
import json
from pathlib import Path

AUDIO_EXTENSIONS = {
    ".adx", ".hca", ".acb", ".awb", ".aix", ".at3", ".wav", ".ogg",
    ".mp3", ".flac", ".wem", ".afs2", ".usm", ".sdat", ".pck", ".bank",
}
CONTAINER_EXTENSIONS = {".bin", ".dat", ".str", ".sfl", ".sfv"}
AUDIO_TERMS = {
    "commentary": ("comment", "announcer", "narrat", "実況", "実況音声"),
    "voice": ("voice", "speech", "callname", "playername", "speaker", "chara_voice"),
    "stadium": ("stadium", "crowd", "chant", "supporter", "audience"),
    "effects": ("sound", "audio", "effect", "sfx", "se", "referee", "whistle", "goal"),
    "music": ("bgm", "music", "stream", "jukebox"),
}

def classify(path: str):
    normalized = path.replace("\\", "/").strip("/").lower()
    suffix = Path(normalized).suffix.lower()
    hits = []
    for category, terms in AUDIO_TERMS.items():
        matched = any(term in normalized for term in terms if term != "se")
        # "se" is common inside unrelated words (face, base, etc.); accept it
        # only as an explicit path segment.
        if category == "effects" and "se" in normalized.split("/"):
            matched = True
        if matched:
            hits.append(category)
    if suffix in AUDIO_EXTENSIONS:
        hits.append("audio_container_or_stream")
    elif suffix in CONTAINER_EXTENSIONS and any(
        token in normalized for token in ("sound", "audio", "voice", "comment", "stadium", "stream", "music")
    ):
        hits.append("sound_data_container")
    return sorted(set(hits))

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("report", type=Path)
    ap.add_argument("--output", required=True, type=Path)
    args = ap.parse_args()
    source = json.loads(args.report.read_text(encoding="utf-8"))
    candidates = []
    for entry in source.get("directory_entries", []):
        path = str(entry.get("path", ""))
        categories = classify(path)
        if not categories:
            continue
        candidates.append({
            "path": path,
            "categories": categories,
            "file_size": entry.get("file_size"),
            "extract_size": entry.get("extract_size"),
            "file_offset": entry.get("file_offset"),
            "id": entry.get("id"),
            "stored_uncompressed": entry.get("file_size") == entry.get("extract_size"),
        })
    candidates.sort(key=lambda item: (item["path"].lower(), item.get("id") or 0))
    result = {
        "cpk": source.get("file"),
        "size_bytes": source.get("size_bytes"),
        "sha256": source.get("sha256"),
        "header_values": source.get("header_values", {}),
        "directory_entry_count": source.get("directory_entry_count", 0),
        "candidate_count": len(candidates),
        "category_counts": {
            category: sum(category in item["categories"] for item in candidates)
            for category in AUDIO_TERMS
        },
        "candidates": candidates,
        "limitations": (
            "Path and extension inventory only. Candidate files are not confirmed audio until "
            "their bytes are extracted, their codec/container is identified, and playback is tested."
        ),
    }
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(result, indent=2, ensure_ascii=False), encoding="utf-8")
    print(json.dumps({
        "cpk": result["cpk"],
        "directory_entries": result["directory_entry_count"],
        "candidates": result["candidate_count"],
        "category_counts": result["category_counts"],
        "output": str(args.output),
    }))

if __name__ == "__main__":
    main()
