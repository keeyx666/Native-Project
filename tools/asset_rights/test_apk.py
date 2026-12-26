import hashlib
import json
from pathlib import Path
import tempfile
import unittest
import warnings
from zipfile import ZipFile

from check_apk import check_apk


class PackageTest(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        root = Path(folder.name)
        self.args = (root/'manifest.json', root/'content', root/'rights', root/'fixture.apk')
        manifest, payload, evidence, _ = self.args
        payload.mkdir()
        evidence.mkdir()
        (payload/'sample').write_bytes(b'abc')
        (evidence/'proof').write_text('synthetic fixture')
        manifest.write_text(json.dumps(dict(version=1, assets=[dict(
            path='sample', owner='fixture', source='generated', mapping='theme/sample',
            rights='original', redistribution=True, evidence='proof',
            sha256=hashlib.sha256(b'abc').hexdigest())])))

    def package(self, entries):
        with ZipFile(self.args[-1], 'w') as package:
            package.writestr('classes.dex', b'out of scope')
            for name, data in entries:
                package.writestr('assets/' + name, data)
        return check_apk(*self.args)

    def test_exact_content(self):
        self.assertEqual(self.package([('sample', b'abc')]), 1)

    def test_invalid_package(self):
        original = [('sample', b'abc')]
        for entries in [[], [('sample', b'xyz')], [('sample', b'a')],
                        original * 2, original + [('extra', b'abc')],
                        original + [('../sample', b'abc')]]:
            with self.subTest(entries=entries), warnings.catch_warnings(), self.assertRaises(ValueError):
                warnings.filterwarnings('ignore', message='Duplicate name:')
                self.package(entries)
