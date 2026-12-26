import hashlib
import json
from pathlib import Path
import tempfile
import unittest

from validate import validate


class AssetRightsTest(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        root = Path(tmp.name)
        self.manifest = root / "manifest.json"
        self.payload = root / "payload"
        self.evidence = root / "evidence"
        self.evidence.mkdir()
        self.payload.mkdir()
        (self.evidence / "approval.txt").write_text("Fixture approval")
        (self.payload / "fixture.bin").write_bytes(b"fixture")
        self.asset = dict(path="fixture.bin", mapping="team/12/home/texture",
                          source="fixture", owner="fixture author", rights="original",
                          redistribution=True, evidence="approval.txt",
                          sha256=hashlib.sha256(b"fixture").hexdigest())

    def check(self, *assets):
        self.manifest.write_text(json.dumps(dict(version=1, assets=assets)))
        return validate(self.manifest, self.payload, self.evidence)

    def test_declared_assets(self):
        for rights in ("original", "licensed"):
            self.assertEqual(self.check(dict(self.asset, rights=rights)), 1)

    def test_bad_declarations(self):
        for field, value in (("rights", "unknown"), ("redistribution", 1),
                             ("source", " "), ("owner", None), ("mapping", "../x"),
                             ("evidence", "missing"), ("path", "/tmp/fixture"),
                             ("evidence", "../payload/fixture.bin"), ("sha256", "bad")):
            with self.subTest(field=field), self.assertRaises(ValueError):
                self.check(dict(self.asset, **{field: value}))

    def test_duplicates(self):
        with self.assertRaisesRegex(ValueError, "duplicate path"):
            self.check(self.asset, self.asset)
        with self.assertRaisesRegex(ValueError, "duplicate mapping"):
            self.check(self.asset, dict(self.asset, path="other.bin"))

    def test_missing_and_extra(self):
        (self.payload / "fixture.bin").rename(self.payload / "extra.bin")
        with self.assertRaises(ValueError) as caught:
            self.check(self.asset)
        self.assertIn("missing", str(caught.exception))
        self.assertIn("undeclared", str(caught.exception))

    def test_tampering(self):
        (self.payload / "fixture.bin").write_bytes(b"unexpected")
        with self.assertRaisesRegex(ValueError, "mismatch"):
            self.check(self.asset)

    def test_symlink_directory(self):
        (self.evidence / "redirect").symlink_to(self.payload, target_is_directory=True)
        with self.assertRaisesRegex(ValueError, "symlink"):
            self.check(dict(self.asset, evidence="redirect/fixture.bin"))

    def test_empty_or_ambiguous(self):
        with self.assertRaises(ValueError):
            self.check()
        self.manifest.write_text('{"version": 1, "version": 2}')
        with self.assertRaisesRegex(ValueError, "duplicate JSON"):
            validate(self.manifest, self.payload, self.evidence)
