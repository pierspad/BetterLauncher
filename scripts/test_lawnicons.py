"""Validate the vendored icon snapshot without fetching external resources."""
import json
from pathlib import Path
import unittest
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parent.parent / 'app/src/main/assets/lawnicons'


class LawniconsSnapshotTest(unittest.TestCase):
    def test_all_mapped_svgs_are_present_and_parseable(self):
        names = {node.attrib['drawable'] for node in ET.parse(ROOT / 'appfilter.xml').iter('item')}
        self.assertEqual(names, {path.stem for path in (ROOT / 'svgs').glob('*.svg')})
        for name in sorted(names):
            with self.subTest(icon=name):
                self.assertEqual(Path(name).name, name)
                self.assertIn(ET.parse(ROOT / 'svgs' / f'{name}.svg').getroot().tag,
                              ('svg', '{http://www.w3.org/2000/svg}svg'))
        metadata = json.loads((ROOT / 'source.json').read_text())
        self.assertEqual(metadata['icons'], len(names))
        self.assertRegex(metadata['revision'], r'^[0-9a-f]{40}$')
        self.assertIn('Apache License', (ROOT / 'LICENSE').read_text())
