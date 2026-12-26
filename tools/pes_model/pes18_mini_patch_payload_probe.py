#!/usr/bin/env python3
"""Extract and inspect a bounded set of PES18 payloads from verified MINI patch STFS/CPK layers.

This is a read-only research probe. Every outer ZIP member is CRC-checked by zipfile,
every STFS read checks block SHA-1, and inner CPK containers are pinned by SHA-256.
No payload is copied into Android production assets.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import os
from pathlib import Path, PurePosixPath
import shutil
import struct
import tempfile
import zipfile

try:
    from .cpk_sparse_utf_inventory import has_usable_cpk_directory, inventory_cpk_reader
    from .crilayla import CrilaylaError, extract_cpk_payload
    from .pes18_release_zip_metadata_inventory import HttpRangeReader, fetch_release_manifest
    from .stfs_cpk_audit import CONTENT_DLC, TITLE_ID, StfsPackage
    from .pes18_x360_database_extract import cpk_content_base
    from .pes2018_wesys_asset_decoder import decode_wesys_payload
    from .pes2018_model_structarray_probe import inspect as inspect_model
    from .pes18_x360_database_extract import cpk_entry_absolute_range
except ImportError:
    from cpk_sparse_utf_inventory import has_usable_cpk_directory, inventory_cpk_reader
    from crilayla import CrilaylaError, extract_cpk_payload
    from pes18_release_zip_metadata_inventory import HttpRangeReader, fetch_release_manifest
    from stfs_cpk_audit import CONTENT_DLC, TITLE_ID, StfsPackage
    from pes18_x360_database_extract import cpk_content_base
    from pes2018_wesys_asset_decoder import decode_wesys_payload
    from pes2018_model_structarray_probe import inspect as inspect_model
    from pes18_x360_database_extract import cpk_entry_absolute_range


RELEASE_ASSET = "MINI.PATCH.PES18.V1.zip"
MIB = 1024 * 1024
MAX_OUTER_STFS_BYTES = 600 * MIB
MAX_EXTRACTED_ENTRY_BYTES = 16 * MIB
MAX_SINGLE_NESTED_CPK_BYTES = 64 * MIB
MAX_TOTAL_NESTED_CPK_BYTES = 384 * MIB

TARGETS = [
    {
        "zip_member": "PATCH/etc",
        "cpk_entry": "common/character1/model/character/body/body.skl",
        "output_name": "etc-body.skl",
        "role": "body-skeleton-candidate",
    },
    {
        "zip_member": "PATCH/kit",
        "cpk_entry": "common/character1/model/character/body/body.skl",
        "output_name": "kit-body.skl",
        "role": "body-skeleton-candidate",
    },
    {
        "zip_member": "PATCH/face",
        "cpk_entry": "common/character0/model/character/face/real/105029/face.xml",
        "output_name": "face-105029.xml",
        "role": "face-model-metadata",
    },
    {
        "zip_member": "PATCH/face",
        "cpk_entry": "common/character0/model/character/face/real/105029/face_high_x360.model",
        "output_name": "face-105029.model",
        "role": "face-mesh-model",
    },
    {
        "zip_member": "PATCH/face",
        "cpk_entry": "common/character0/model/character/face/real/105029/hair_d_x360.model",
        "output_name": "face-105029-hair-d.model",
        "role": "face-hair-model",
    },
    {
        "zip_member": "PATCH/face",
        "cpk_entry": "common/character0/model/character/face/real/105029/hair_high_x360.model",
        "output_name": "face-105029-hair-high.model",
        "role": "face-hair-model",
    },
    {
        "zip_member": "PATCH/face",
        "cpk_entry": "common/character0/model/character/face/real/105029/oral_x360.model",
        "output_name": "face-105029-oral.model",
        "role": "face-oral-model",
    },
    {
        "zip_member": "PATCH/dt80_100U_x36",
        "cpk_entry": "common/demo/anime/FoxAnim/FixDemo/Animations/dml_mobH_audi_yell_fence_03.gani",
        "output_name": "demo-dml_mobH_audi_yell_fence_03.gani",
        "role": "demo-animation-clip",
    },
    {
        "zip_member": "PATCH/dt80_100U_x36",
        "cpk_entry": "common/demo/anime/FoxAnim/FixDemo/Animations/dml_mobH_audi_yell_southAmerica_08.gani",
        "output_name": "demo-dml_mobH_audi_yell_southAmerica_08.gani",
        "role": "demo-animation-clip",
    },
    {
        "zip_member": "PATCH/dt80_100U_x36",
        "cpk_entry": "common/demo/anime/FoxAnim/FixDemo/Animations/dml_mobH_audi_yell_southAmerica_09.gani",
        "output_name": "demo-dml_mobH_audi_yell_southAmerica_09.gani",
        "role": "demo-animation-clip",
    },
    {
        "zip_member": "PATCH/etc",
        "cpk_entry": "common/etc/pesdb/Player.Bin",
        "output_name": "etc-Player.Bin",
        "role": "pesdb-player-candidate",
        "database_logical_key": "Player.bin",
        "record_stride_candidate": 192
    },
    {
        "zip_member": "PATCH/etc",
        "cpk_entry": "common/etc/pesdb/PlayerAssignment.bin",
        "output_name": "etc-PlayerAssignment.bin",
        "role": "pesdb-player-assignment-candidate",
        "database_logical_key": "PlayerAssignment.bin",
        "record_stride_candidate": 16
    },
    {
        "zip_member": "PATCH/etc",
        "cpk_entry": "common/etc/pesdb/SpecialPlayerAssignment.bin",
        "output_name": "etc-SpecialPlayerAssignment.bin",
        "role": "pesdb-special-player-assignment-candidate",
        "database_logical_key": "SpecialPlayerAssignment.bin",
        "record_stride_candidate": 16
    },
    {
        "zip_member": "PATCH/etc",
        "cpk_entry": "common/etc/pesdb/Stadium.bin",
        "output_name": "etc-Stadium.bin",
        "role": "pesdb-stadium-candidate",
        "database_logical_key": "Stadium.bin"
    },
    {
        "zip_member": "PATCH/etc",
        "cpk_entry": "common/etc/pesdb/StadiumOrder.bin",
        "output_name": "etc-StadiumOrder.bin",
        "role": "pesdb-stadium-order-candidate",
        "database_logical_key": "StadiumOrder.bin"
    },
    {
        "zip_member": "PATCH/etc",
        "cpk_entry": "common/etc/pesdb/Team.bin",
        "output_name": "etc-Team.bin",
        "role": "pesdb-team-candidate",
        "database_logical_key": "Team.bin",
        "record_stride_candidate": 1400
    },
    {
        "zip_member": "PATCH/dt80_100U_x36",
        "cpk_entry": "common/etc/pesdb/Player.bin",
        "output_name": "dt80-Player.bin",
        "role": "pesdb-player-candidate",
        "database_logical_key": "Player.bin",
        "record_stride_candidate": 192
    },
    {
        "zip_member": "PATCH/dt80_100U_x36",
        "cpk_entry": "common/etc/pesdb/PlayerAssignment.bin",
        "output_name": "dt80-PlayerAssignment.bin",
        "role": "pesdb-player-assignment-candidate",
        "database_logical_key": "PlayerAssignment.bin",
        "record_stride_candidate": 16
    },
    {
        "zip_member": "PATCH/dt80_100U_x36",
        "cpk_entry": "common/etc/pesdb/SpecialPlayerAssignment.bin",
        "output_name": "dt80-SpecialPlayerAssignment.bin",
        "role": "pesdb-special-player-assignment-candidate",
        "database_logical_key": "SpecialPlayerAssignment.bin",
        "record_stride_candidate": 16
    },
    {
        "zip_member": "PATCH/dt80_100U_x36",
        "cpk_entry": "common/etc/pesdb/Stadium.bin",
        "output_name": "dt80-Stadium.bin",
        "role": "pesdb-stadium-candidate",
        "database_logical_key": "Stadium.bin"
    },
    {
        "zip_member": "PATCH/dt80_100U_x36",
        "cpk_entry": "common/etc/pesdb/StadiumOrder.bin",
        "output_name": "dt80-StadiumOrder.bin",
        "role": "pesdb-stadium-order-candidate",
        "database_logical_key": "StadiumOrder.bin"
    },
    {
        "zip_member": "PATCH/dt80_100U_x36",
        "cpk_entry": "common/etc/pesdb/Team.bin",
        "output_name": "dt80-Team.bin",
        "role": "pesdb-team-candidate",
        "database_logical_key": "Team.bin",
        "record_stride_candidate": 1400
    },
    {
        "zip_member": "PATCH/nicho_fix",
        "cpk_entry": "common/etc/pesdb/Player.bin",
        "output_name": "nicho-fix-Player.bin",
        "role": "pesdb-player-candidate",
        "database_logical_key": "Player.bin",
        "record_stride_candidate": 192
    },
    {
        "zip_member": "PATCH/nicho_fix",
        "cpk_entry": "common/etc/pesdb/Team.bin",
        "output_name": "nicho-fix-Team.bin",
        "role": "pesdb-team-candidate",
        "database_logical_key": "Team.bin",
        "record_stride_candidate": 1400
    },
 ensure_ascii=False))
    return 0 if report.get("execution_status") == "complete" else 2


if __name__ == "__main__":
    raise SystemExit(main())
