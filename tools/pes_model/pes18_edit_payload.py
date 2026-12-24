#!/usr/bin/env python3
"""Recognize a PES18 EDIT data block or a complete encrypted PESX file.

STFS EDIT00000000 containers may expose data.bin as the game-data block rather
than as the outer PESX envelope. Try the known raw EDIT table first; only fall
back to PESX decryption when the raw table parser rejects the payload.
"""
from __future__ import annotations

try:
    from .pes18_edit_data import EditDataError, parse_pes18_edit_data
    from .pesx_decryptor import PesxError, decrypt_edit_file
except ImportError:
    from pes18_edit_data import EditDataError, parse_pes18_edit_data
    from pesx_decryptor import PesxError, decrypt_edit_file


class EditPayloadError(ValueError):
    def __init__(
        self,
        *,
        raw_error: str,
        pesx_error: str | None = None,
        decrypted_edit_error: str | None = None,
    ):
        self.raw_error = raw_error
        self.pesx_error = pesx_error
        self.decrypted_edit_error = decrypted_edit_error
        parts = [f"raw EDIT-data parse rejected: {raw_error}"]
        if pesx_error:
            parts.append(f"full PESX parse rejected: {pesx_error}")
        if decrypted_edit_error:
            parts.append(f"decrypted PESX data parse rejected: {decrypted_edit_error}")
        super().__init__("; ".join(parts))

    def as_dict(self) -> dict[str, str | None]:
        return {
            "raw_edit_data_error": self.raw_error,
            "full_pesx_error": self.pesx_error,
            "decrypted_edit_data_error": self.decrypted_edit_error,
        }


def parse_pes18_edit_payload(payload: bytes) -> dict[str, object]:
    """Parse raw EDIT data first, then try a complete encrypted PESX envelope."""
    try:
        edit_data = parse_pes18_edit_data(payload)
        return {
            "payload_format": "raw_edit_data_block",
            "edit_data": edit_data,
            "pesx_metadata": None,
        }
    except EditDataError as raw_error:
        try:
            pesx = decrypt_edit_file(payload, require_edit_type=True)
        except PesxError as pesx_error:
            raise EditPayloadError(
                raw_error=str(raw_error),
                pesx_error=str(pesx_error),
            ) from pesx_error

        try:
            edit_data = parse_pes18_edit_data(pesx.data)
        except EditDataError as decrypted_error:
            raise EditPayloadError(
                raw_error=str(raw_error),
                decrypted_edit_error=str(decrypted_error),
            ) from decrypted_error

        return {
            "payload_format": "encrypted_pesx_file",
            "edit_data": edit_data,
            "pesx_metadata": {
                "file_type": pesx.file_type,
                "game_version": pesx.game_version,
                "description_bytes": pesx.description_size,
                "logo_bytes": pesx.logo_size,
                "data_bytes": pesx.data_size,
                "serial_utf16_units": pesx.serial_units,
            },
        }
