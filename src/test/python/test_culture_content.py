import hashlib
import json
import re
import unittest
import xml.etree.ElementTree as ET
from pathlib import Path


ROOT = Path(__file__).resolve().parents[3] / "src/main/resources"
ASSETS = ROOT / "assets/gt_shanhai"
EECC_ROOT = ROOT.parent / "eastereggs"
EVENT_ROOT = EECC_ROOT / "server"
LOCALES = ("zh_cn", "zh_tw", "en_us")


def read(path):
    return json.loads(path.read_text(encoding="utf-8-sig"))


def keys(value):
    if isinstance(value, str) and value.startswith(("gt_shanhai.", "eecc.")) and ":" not in value:
        yield value
    if isinstance(value, dict):
        for item in value.values():
            yield from keys(item)
    if isinstance(value, list):
        for item in value:
            yield from keys(item)


class CultureContentTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.catalog = read(ASSETS / "culture/catalog.json")
        cls.events = []
        for path in sorted(EVENT_ROOT.rglob("*.json")):
            event = read(path)
            event.setdefault("id", "gt_shanhai:" + path.relative_to(EVENT_ROOT).with_suffix("").as_posix())
            cls.events.append(event)
        definitions = {}
        translations = {}
        for path in sorted(EECC_ROOT.rglob("*.json")):
            if path.is_relative_to(EVENT_ROOT):
                continue
            document = read(path)
            for field, merged in (("definitions", definitions), ("translations", translations)):
                entries = document.get(field, {})
                if overlap := merged.keys() & entries.keys():
                    raise AssertionError(f"{path}: duplicate {field}: {sorted(overlap)}")
                merged.update(entries)
        cls.definitions = definitions
        cls.languages = {lang: read(ASSETS / f"lang/{lang}.json") for lang in LOCALES}
        for key, localized in translations.items():
            alias = "eecc." + hashlib.sha256(key.encode()).hexdigest()[:16]
            for locale, language in cls.languages.items():
                language[key] = language[alias] = localized[locale]

    def test_every_installed_culture_key_is_translated(self):
        sounds = read(ASSETS / "sounds.json")
        referenced = set(keys(self.catalog)) | set(keys(self.events))
        referenced.update(entry["subtitle"] for name, entry in sounds.items() if name.startswith("culture.") and "subtitle" in entry)
        domains = set()
        for locale, language in self.languages.items():
            domains.add(frozenset(key for key in language if key.startswith("gt_shanhai.culture.")))
            self.assertEqual([], sorted(key for key in referenced if not language.get(key)), locale)
        self.assertEqual(1, len(domains), "culture language key sets must match across all three locales")

    def test_awards_and_narrative_dependencies_reference_installed_records(self):
        archives = {entry["id"] for entry in self.catalog["archives"]} | self.definitions.keys()
        achievements = {entry["id"] for entry in self.catalog["achievements"]}
        ids = {event["id"] for event in self.events}
        self.assertEqual(len(self.events), len(ids), "duplicate event ids")
        self.assertNotEqual(set(), archives)
        self.assertNotEqual(set(), achievements)
        for event in self.events:
            for action in event.get("actions", ()):
                declared = archives if action["type"] == "unlock_archive" else achievements
                self.assertIn(action["id"], declared, event["id"])
            for condition in event.get("conditions", ()):
                if condition["type"] in {"event_triggered", "event_missing"}:
                    self.assertIn(condition["id"], ids, event["id"])
        archived = self.definitions.keys()
        responses = [row for path in EECC_ROOT.rglob("*.json") if not path.is_relative_to(EVENT_ROOT)
                     for pool in read(path).get("responses", {}).values() for row in pool]
        for local in responses:
            for field, declared in (("archive", archives), ("achievement", achievements)):
                if field in local:
                    item = local[field]
                    self.assertTrue(item.startswith("gt_shanhai:culture/local/"), item)
                    self.assertIn(item, archived)
        for section in ("hidden_research", "care", "civilization"):
            for article in self.catalog.get(section, ()):
                if "requires_archive" in article:
                    self.assertIn(article["requires_archive"], archives, article["id"])

    def test_loading_scenes_and_presentation_assets_exist(self):
        loading = self.catalog["loading"]
        self.assertEqual({"forge", "world", "update", "terminal", "research", "knowledge", "first_join"}, set(loading))
        for lines in loading.values():
            self.assertTrue(lines)
        self.assertEqual(sum(map(len, loading.values())), len({line for values in loading.values() for line in values}))
        row_lists = [rows for rows in self.catalog.values() if isinstance(rows, list)]
        icons = {row.get("icon", "") for rows in row_lists for row in rows}
        icons.update(row["presentation"].get("icon", "") for row in self.events)
        for icon in icons:
            if icon.endswith(".svg") and ":" in icon:
                namespace, path = icon.split(":", 1)
                ET.parse(ROOT / "assets" / namespace / path)
        for blueprint in ("culture_orbit.svg", "culture_archive.svg"):
            svg = ET.parse(ASSETS / "guide/shared/blueprints" / blueprint)
            self.assertTrue(list(svg.iter("{http://www.w3.org/2000/svg}animate")), blueprint)
        for name, cue in read(ASSETS / "sounds.json").items():
            if name.startswith("culture."):
                for clip in cue["sounds"]:
                    namespace, path = (clip["name"] if isinstance(clip, dict) else clip).split(":", 1)
                    self.assertEqual(b"OggS", (ROOT / "assets" / namespace / "sounds" / (path + ".ogg")).read_bytes()[:4])

    def test_all_event_ids_use_valid_format(self):
        for event in self.events:
            self.assertIsNotNone(re.fullmatch(r"[a-z0-9_.-]+:[a-z0-9_./-]+", event["id"]), event["id"])

    def test_repeatable_dialogue_groups_do_not_suppress_one_time_awards(self):
        for event in self.events:
            if event.get("once") and event.get("actions") and event.get("probability") == 1:
                self.assertFalse(event.get("group"), event["id"])


if __name__ == "__main__":
    unittest.main()
