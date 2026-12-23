import struct
import unittest

import tools.pes_model.pesx_decryptor as PESX_MODULE

from tools.pes_model.pesx_decryptor import (
    PES18_FILE_HEADER_SIZE,
    PES18_MASTER_KEY,
    PesxError,
    crypt_stream,
    decrypt_edit_file,
    encrypt_fixture,
)


class PesxStreamTests(unittest.TestCase):
    def test_crypt_stream_is_symmetric_for_word_and_tail_lengths(self):
        key = bytes((i * 7 + 11) & 0xFF for i in range(64))
        for length in (0, 1, 2, 3, 4, 5, 7, 8, 9, 127, 128, 129, 1025):
            source = bytes((i * 19 + 5) & 0xFF for i in range(length))
            encrypted = crypt_stream(source, key)
            self.assertEqual(crypt_stream(encrypted, key), source)

    def test_decrypts_all_synthetic_pesx_segments(self):
        data = bytes((i * 3 + 17) & 0xFF for i in range(2049))
        description = b"synthetic EDIT save"
        logo = bytes((255 - i) & 0xFF for i in range(71))
        serial = "PES18-TEST".encode("utf-16le")
        encrypted = encrypt_fixture(
            data,
            description=description,
            logo=logo,
            serial=serial,
            file_type=b"EDIT",
            game_version=b"PES 2018",
        )

        decrypted = decrypt_edit_file(encrypted, require_edit_type=True)
        self.assertEqual(decrypted.data, data)
        self.assertEqual(decrypted.description, description)
        self.assertEqual(decrypted.logo, logo)
        self.assertEqual(decrypted.serial, serial)
        self.assertEqual(decrypted.file_type, "EDIT")
        self.assertEqual(decrypted.game_version, "PES 2018")
        self.assertEqual(decrypted.data_size, len(data))
        self.assertEqual(decrypted.serial_units, len(serial) // 2)

    def test_rejects_truncated_input(self):
        with self.assertRaisesRegex(PesxError, "truncated"):
            decrypt_edit_file(bytes(200))

    def test_rejects_segment_size_mismatch(self):
        encrypted = encrypt_fixture(b"data")
        with self.assertRaisesRegex(PesxError, "segment lengths"):
            decrypt_edit_file(encrypted[:-1])

    def test_rejects_non_edit_type_when_required(self):
        encrypted = encrypt_fixture(b"data", file_type=b"SYSTEM")
        with self.assertRaisesRegex(PesxError, "not EDIT"):
            decrypt_edit_file(encrypted, require_edit_type=True)

    def test_oversized_segment_error_includes_header_diagnostics(self):
        encrypted = encrypt_fixture(
            b"tiny",
            file_type=b"EDIT",
            game_version=b"PES 2018",
        )
        original_limit = PESX_MODULE.MAX_DATA_BYTES
        try:
            PESX_MODULE.MAX_DATA_BYTES = 1
            with self.assertRaisesRegex(PesxError, "PESX data segment too large") as caught:
                decrypt_edit_file(encrypted, require_edit_type=True)
        finally:
            PESX_MODULE.MAX_DATA_BYTES = original_limit

        message = str(caught.exception)
        self.assertIn(f"input={len(encrypted)} bytes", message)
        self.assertIn("file_type='EDIT'", message)
        self.assertIn("version='PES 2018'", message)

    def test_file_header_size_contract(self):
        self.assertEqual(PES18_FILE_HEADER_SIZE, 208)


if __name__ == "__main__":
    unittest.main()
