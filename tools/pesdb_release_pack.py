#!/usr/bin/env python3
"""Validate curated PESDB identities and build a versioned KeeyX release data pack."""
from __future__ import annotations

import argparse
import csv
import datetime as dt
import hashlib
import json
import os
import re
import struct
import sys
import unicodedata
import zipfile
from pathlib import Path
from urllib.parse import urlparse

SCHEMA_VERSION = 1
PACK_ROOT = "pesdb"
ASSET_NAME = "KeeyX-PESDB-Release-Data-Pack.zip"
MAX_PHOTO_BYTES = 8 * 1024 * 1024
MAX_MAPPINGS = 100_000
VERSION_RE = re.compile(r"^(0|[1-9]\d*)\.(0|[1-9]\d*)\.(0|[1-9]\d*)$")
GAME_ID_RE = re.compile(r"^\d{1,20}$")
PESDB_ID_RE = re.compile(r"^\d{4,18}$")
REQUIRED_COLUMNS = (
    "game_player_id",
    "game_player_serial",
    "pesdb_card_id",
    "player_name",
    "source_url",
    "evidence",
    "verification_status",
    "verified_at",
)


class PackError(ValueError):
    pass


def sha256_bytes(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def _normalized_name(value: str) -> str:
    """Normalize Unicode and whitespace before comparing roster display names."""
    return " ".join(unicodedata.normalize("NFC", value or "").split()).casefold()


def validate_roster_crosswalk(rows: list[dict], roster_json: Path, player_names_tsv: Path) -> None:
    """Require every mapping to identify one exact game-player ID + serial and matching name."""
    try:
        roster_obj = json.loads(roster_json.read_text(encoding="utf-8-sig"))
    except (OSError, json.JSONDecodeError) as exc:
        raise PackError(f"Roster JSON tidak dapat dibaca: {exc}") from exc
    players = roster_obj.get("players") if isinstance(roster_obj, dict) else None
    if not isinstance(players, list) or not players:
        raise PackError("Roster JSON tidak memiliki daftar players yang valid")

    roster_by_pair: dict[tuple[str, int], dict] = {}
    for index, player in enumerate(players, start=1):
        if not isinstance(player, dict):
            raise PackError(f"Record roster ke-{index} bukan objek")
        game_id = str(player.get("player_id", "")).strip()
        raw_serial = player.get("serial")
        if (not GAME_ID_RE.fullmatch(game_id) or isinstance(raw_serial, bool)
                or not re.fullmatch(r"\d+", str(raw_serial).strip())):
            raise PackError(f"Identitas roster ke-{index} tidak valid")
        try:
            serial = int(raw_serial)
        except (TypeError, ValueError) as exc:
            raise PackError(f"Serial roster ke-{index} tidak valid") from exc
        if serial < 0 or serial > 9_223_372_036_854_775_807:
            raise PackError(f"Serial roster ke-{index} di luar rentang")
        key = (game_id, serial)
        if key in roster_by_pair:
            raise PackError(f"Pasangan ID + serial duplikat di roster: {game_id}:{serial}")
        roster_by_pair[key] = player

    names_by_id: dict[str, str] = {}
    try:
        with player_names_tsv.open("r", encoding="utf-8-sig", newline="") as handle:
            for line_no, line in enumerate(handle, start=1):
                line = line.rstrip("\r\n")
                if "\t" not in line:
                    continue
                game_id, name = (part.strip() for part in line.split("\t", 1))
                if not GAME_ID_RE.fullmatch(game_id) or not name:
                    continue
                previous = names_by_id.get(game_id)
                if previous is not None and _normalized_name(previous) != _normalized_name(name):
                    raise PackError(f"Nama roster ambigu di player_names.tsv untuk ID {game_id} (baris {line_no})")
                names_by_id[game_id] = name
    except OSError as exc:
        raise PackError(f"player_names.tsv tidak dapat dibaca: {exc}") from exc
    if not names_by_id:
        raise PackError("player_names.tsv tidak memiliki nama pemain valid")

    for row in rows:
        game_id = row["game_player_id"]
        key = (game_id, row["game_player_serial"])
        roster_player = roster_by_pair.get(key)
        if roster_player is None:
            raise PackError(f"Mapping tidak ditemukan pada roster untuk ID + serial {game_id}:{key[1]}")
        expected_name = names_by_id.get(game_id)
        if expected_name is None:
            raise PackError(f"Nama ID {game_id} tidak tersedia di player_names.tsv")
        if _normalized_name(row["player_name"]) != _normalized_name(expected_name):
            raise PackError(f"Nama mapping tidak cocok dengan player_names.tsv untuk ID {game_id}")
        roster_name = str(roster_player.get("name") or "").strip()
        if roster_name and _normalized_name(row["player_name"]) != _normalized_name(roster_name):
            raise PackError(f"Nama mapping tidak cocok dengan nama roster untuk ID {game_id}")


def read_mappings(csv_path: Path, roster_json: Path | None = None,
                  player_names_tsv: Path | None = None) -> list[dict]:
    try:
        with csv_path.open("r", encoding="utf-8-sig", newline="") as handle:
            reader = csv.DictReader(handle)
            missing = [name for name in REQUIRED_COLUMNS if name not in (reader.fieldnames or [])]
            if missing:
                raise PackError("Kolom CSV kurang: " + ", ".join(missing))
            rows = []
            game_keys: set[tuple[str, int]] = set()
            provider_ids: set[str] = set()
            for line_no, raw in enumerate(reader, start=2):
                row = {k: (raw.get(k) or "").strip() for k in REQUIRED_COLUMNS}
                if not any(row.values()):
                    continue
                if not GAME_ID_RE.fullmatch(row["game_player_id"]):
                    raise PackError(f"Baris {line_no}: game_player_id harus angka 1–20 digit")
                try:
                    serial = int(row["game_player_serial"], 10)
                except ValueError as exc:
                    raise PackError(f"Baris {line_no}: game_player_serial harus bilangan bulat") from exc
                if serial < 0 or serial > 9_223_372_036_854_775_807:
                    raise PackError(f"Baris {line_no}: game_player_serial di luar rentang")
                if not PESDB_ID_RE.fullmatch(row["pesdb_card_id"]):
                    raise PackError(f"Baris {line_no}: pesdb_card_id harus angka 4–18 digit")
                if not row["player_name"] or len(row["player_name"]) > 120:
                    raise PackError(f"Baris {line_no}: player_name wajib (maks. 120 karakter)")
                if row["verification_status"] != "verified":
                    raise PackError(f"Baris {line_no}: mapping belum berstatus verified")
                if len(row["evidence"]) < 12:
                    raise PackError(f"Baris {line_no}: evidence wajib menjelaskan dasar pencocokan (min. 12 karakter)")
                try:
                    verified = dt.date.fromisoformat(row["verified_at"])
                except ValueError as exc:
                    raise PackError(f"Baris {line_no}: verified_at harus YYYY-MM-DD") from exc
                parsed = urlparse(row["source_url"])
                try:
                    valid_port = parsed.port in (None, 443)
                except ValueError:
                    valid_port = False
                if (parsed.scheme != "https" or parsed.hostname not in {"pesdb.net", "www.pesdb.net"}
                        or not parsed.path.startswith("/efootball/players/")
                        or parsed.username is not None or parsed.password is not None or not valid_port
                        or parsed.query or parsed.fragment):
                    raise PackError(f"Baris {line_no}: source_url harus URL HTTPS kanonis dari pesdb.net")
                final_segment = parsed.path.rstrip("/").rsplit("/", 1)[-1]
                if not final_segment.endswith("-" + row["pesdb_card_id"]):
                    raise PackError(f"Baris {line_no}: source_url tidak mengandung PESDB ID yang sama di slug pemain")
                game_key = (row["game_player_id"], serial)
                if game_key in game_keys:
                    raise PackError(f"Baris {line_no}: game_player_id + serial terduplikat")
                if row["pesdb_card_id"] in provider_ids:
                    raise PackError(f"Baris {line_no}: pesdb_card_id dipakai lebih dari satu pemain")
                game_keys.add(game_key)
                provider_ids.add(row["pesdb_card_id"])
                rows.append({
                    "game_player_id": row["game_player_id"],
                    "game_player_serial": serial,
                    "pesdb_card_id": row["pesdb_card_id"],
                    "player_name": row["player_name"],
                    "source_url": row["source_url"],
                    "evidence": row["evidence"],
                    "verification_status": "verified",
                    "verified_at": verified.isoformat(),
                })
    except OSError as exc:
        raise PackError(f"CSV tidak dapat dibaca: {exc}") from exc
    if not rows:
        raise PackError("Tidak ada mapping terverifikasi; Release Data Pack kosong tidak boleh diterbitkan")
    if len(rows) > MAX_MAPPINGS:
        raise PackError(f"Jumlah mapping melebihi batas {MAX_MAPPINGS}")
    if (roster_json is None) != (player_names_tsv is None):
        raise PackError("Validasi crosswalk membutuhkan roster JSON dan player_names.tsv sekaligus")
    if roster_json is not None and player_names_tsv is not None:
        validate_roster_crosswalk(rows, roster_json, player_names_tsv)
    rows.sort(key=lambda r: (int(r["game_player_id"]), r["game_player_serial"]))
    return rows


def photo_signature(path: Path) -> bytes:
    try:
        with path.open("rb") as f:
            return f.read(16)
    except OSError as exc:
        raise PackError(f"Foto tidak dapat dibaca: {path.name}: {exc}") from exc


def collect_photos(photo_dir: Path | None, provider_ids: set[str]) -> list[tuple[Path, str, int, str]]:
    if photo_dir is None:
        return []
    if not photo_dir.exists():
        return []
    if not photo_dir.is_dir():
        raise PackError("--photos-dir harus berupa folder")
    result = []
    seen: set[str] = set()
    for path in sorted(photo_dir.iterdir(), key=lambda p: p.name.lower()):
        if not path.is_file():
            continue
        match = re.fullmatch(r"(\d{4,18})\.(png|jpe?g|webp)", path.name, re.IGNORECASE)
        if not match:
            raise PackError(f"Nama foto harus berupa PESDB_ID.png/jpg/jpeg/webp: {path.name}")
        card_id, ext = match.group(1), match.group(2).lower()
        if card_id not in provider_ids:
            raise PackError(f"Foto {path.name} tidak memiliki mapping PESDB terverifikasi")
        if card_id in seen:
            raise PackError(f"Foto untuk PESDB ID {card_id} duplikat")
        size = path.stat().st_size
        if size <= 0 or size > MAX_PHOTO_BYTES:
            raise PackError(f"Ukuran foto {path.name} harus 1 byte–8 MiB")
        sig = photo_signature(path)
        valid = (
            ext == "png" and sig.startswith(b"\x89PNG\r\n\x1a\n")
            or ext in {"jpg", "jpeg"} and sig.startswith(b"\xff\xd8\xff")
            or ext == "webp" and len(sig) >= 12 and sig[:4] == b"RIFF" and sig[8:12] == b"WEBP"
        )
        if not valid:
            raise PackError(f"Konten foto tidak cocok dengan ekstensi: {path.name}")
        digest = sha256_bytes(path.read_bytes())
        result.append((path, f"photos/{card_id}.{ext}", size, digest))
        seen.add(card_id)
    return result


def zip_write_bytes(zf: zipfile.ZipFile, name: str, data: bytes) -> None:
    info = zipfile.ZipInfo(name, date_time=(1980, 1, 1, 0, 0, 0))
    info.compress_type = zipfile.ZIP_DEFLATED
    info.external_attr = 0o100644 << 16
    zf.writestr(info, data, compress_type=zipfile.ZIP_DEFLATED, compresslevel=9)


def build_pack(csv_path: Path, output: Path, version: str, photos_dir: Path | None = None,
               generated_at: str | None = None, roster_json: Path | None = None,
               player_names_tsv: Path | None = None) -> dict:
    if not VERSION_RE.fullmatch(version):
        raise PackError("Versi harus SemVer stabil X.Y.Z, contoh 1.0.0")
    rows = read_mappings(csv_path, roster_json, player_names_tsv)
    mappings_obj = {"schema_version": SCHEMA_VERSION, "dataset_version": version, "mappings": rows}
    mappings_bytes = (json.dumps(mappings_obj, ensure_ascii=False, indent=2, sort_keys=True) + "\n").encode("utf-8")
    photos = collect_photos(photos_dir, {r["pesdb_card_id"] for r in rows})
    if generated_at is None:
        epoch = int(os.environ.get("SOURCE_DATE_EPOCH", str(int(dt.datetime.now(dt.timezone.utc).timestamp()))))
        generated_at = dt.datetime.fromtimestamp(epoch, dt.timezone.utc).replace(microsecond=0).isoformat().replace("+00:00", "Z")
    manifest = {
        "schema_version": SCHEMA_VERSION,
        "dataset_version": version,
        "generated_at": generated_at,
        "mapping_count": len(rows),
        "mappings_file": "mappings.json",
        "mappings_sha256": sha256_bytes(mappings_bytes),
        "photos_count": len(photos),
        "photos": [
            {"path": rel, "size": size, "sha256": digest}
            for _, rel, size, digest in photos
        ],
    }
    manifest_bytes = (json.dumps(manifest, ensure_ascii=False, indent=2, sort_keys=True) + "\n").encode("utf-8")
    output.parent.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(output, "w", allowZip64=True) as zf:
        zip_write_bytes(zf, f"{PACK_ROOT}/manifest.json", manifest_bytes)
        zip_write_bytes(zf, f"{PACK_ROOT}/mappings.json", mappings_bytes)
        for path, rel, _, _ in photos:
            info = zipfile.ZipInfo(f"{PACK_ROOT}/{rel}", date_time=(1980, 1, 1, 0, 0, 0))
            info.compress_type = zipfile.ZIP_STORED
            info.external_attr = 0o100644 << 16
            zf.writestr(info, path.read_bytes())
    digest = sha256_bytes(output.read_bytes())
    checksum = output.with_suffix(output.suffix + ".sha256")
    checksum.write_text(f"{digest}  {output.name}\n", encoding="ascii")
    return {"version": version, "mapping_count": len(rows), "photos_count": len(photos),
            "zip": str(output), "sha256": digest, "checksum": str(checksum)}


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--csv", type=Path, default=Path("data/pesdb/mappings.csv"))
    parser.add_argument("--photos-dir", type=Path, default=Path("data/pesdb/photos"))
    parser.add_argument("--roster-json", type=Path, default=Path("app/src/main/assets/players/squad_registry.json"),
                        help="Roster sumber untuk memverifikasi pasangan game_player_id + serial")
    parser.add_argument("--player-names-tsv", type=Path, default=Path("app/src/main/assets/player_names.tsv"),
                        help="Nama pemain sumber untuk validasi silang identitas")
    parser.add_argument("--version", required=True)
    parser.add_argument("--output", type=Path, default=Path(f"dist/{ASSET_NAME}"))
    args = parser.parse_args(argv)
    try:
        result = build_pack(args.csv, args.output, args.version, args.photos_dir,
                            roster_json=args.roster_json, player_names_tsv=args.player_names_tsv)
    except PackError as exc:
        print(f"ERROR: {exc}", file=sys.stderr)
        return 2
    print(json.dumps(result, ensure_ascii=False, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
