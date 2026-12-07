import json
import unittest
import xml.etree.ElementTree as ET
from pathlib import Path


RESOURCES = Path(__file__).resolve().parents[3] / "src/main/resources"


def unique_keys(pairs):
    result = {}
    for key, value in pairs:
        if key in result:
            raise ValueError(f"duplicate key {key!r}")
        result[key] = value
    return result


class RuntimeAssetTest(unittest.TestCase):
    def test_json_and_mcmeta_parse_without_duplicate_keys(self):
        for path in sorted(RESOURCES.rglob("*")):
            if path.suffix not in {".json", ".mcmeta"}:
                continue
            with self.subTest(path=path.relative_to(RESOURCES)):
                json.loads(path.read_text(encoding="utf-8-sig"), object_pairs_hook=unique_keys)

    def test_png_assets_are_not_mislabeled(self):
        for path in sorted(RESOURCES.rglob("*.png")):
            with self.subTest(path=path.relative_to(RESOURCES)), path.open("rb") as stream:
                self.assertEqual(bytes.fromhex("89504e470d0a1a0a"), stream.read(8))

    def test_svg_assets_are_well_formed(self):
        for path in sorted(RESOURCES.rglob("*.svg")):
            with self.subTest(path=path.relative_to(RESOURCES)):
                self.assertEqual("{http://www.w3.org/2000/svg}svg", ET.parse(path).getroot().tag)
