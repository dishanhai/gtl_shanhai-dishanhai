import json
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

from check_guidance_text import (
    LOCALES,
    RECOGNITION,
    check_humanistic_documents,
    check_lang,
    check_references,
    format_signature,
    load,
)


class GuidanceChecksTest(unittest.TestCase):
    def test_indexed_arguments_may_move_or_repeat(self):
        base = format_signature("%s · %s · 60%%")
        self.assertEqual(base, format_signature("%2$s · %1$s · %2$s · 60%%"))
        self.assertNotEqual(base, format_signature("%2$s · %2$s"))

    def test_malformed_arguments_are_detected(self):
        for template in ("%0$s", "%2$", "%1$s 60%"):
            with self.subTest(template=template), self.assertRaises(ValueError):
                format_signature(template)

    def test_duplicate_keys_are_rejected(self):
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder) / "source.json"
            path.write_text('{"same":"before","same":"after"}', encoding="utf-8")
            with self.assertRaisesRegex(ValueError, "duplicate JSON key same"):
                load(path)

    @patch("check_guidance_text.TERMS", {})
    @patch("check_guidance_text.referenced_keys", return_value={})
    @patch("check_guidance_text.HUMANISTIC_TOPICS", ())
    def test_ui_actions_require_localized_labels_and_matching_arguments(self, _):
        keys = ("gt_shanhai.saveedit.status.staged", "gt_shanhai.shop.toolbar.notice.ae_off",
                "gt_shanhai.shop.operation_guide.next", "gt_shanhai.shop.hint.cart_sent")
        with tempfile.TemporaryDirectory() as folder:
            root = Path(folder)
            (root / "lang").mkdir()
            for locale in LOCALES:
                values = dict.fromkeys(keys, "Action")
                values[keys[-1]] = "Submitted %1$s"
                if locale == "zh_tw":
                    values = {keys[-1]: "已送出"}
                (root / "lang" / f"{locale}.json").write_text(json.dumps(values), encoding="utf-8")
            errors = []
            check_lang(root, root, errors, [])
        self.assertEqual(len(errors), len(keys))
        for key in keys:
            self.assertTrue(any(f"zh_tw.json {key}:" in error for error in errors))

    @patch("check_guidance_text.TERMS", {})
    @patch("check_guidance_text.referenced_keys", return_value={})
    @patch("check_guidance_text.HUMANISTIC_TOPICS", ())
    def test_required_locale_and_argument_checks(self, _):
        state = RECOGNITION + "training_complete.state"
        with tempfile.TemporaryDirectory() as folder:
            root = Path(folder)
            (root / "lang").mkdir()
            variants = ({state: "%1$s"}, {state: "%2$s"}, {})
            for locale, content in zip(LOCALES, variants):
                (root / "lang" / f"{locale}.json").write_text(json.dumps(content), encoding="utf-8")
            errors = []
            check_lang(root, root, errors, [])
        self.assertEqual(len(errors), 2)
        self.assertTrue(any("zh_tw" in error and "missing translation" in error for error in errors))
        self.assertTrue(any("zh_cn" in error and "arguments" in error for error in errors))

    def test_target_link_uses_localized_anchor(self):
        with tempfile.TemporaryDirectory() as folder:
            root = Path(folder)
            catalog = root / "engineering/catalog.json"
            catalog.parent.mkdir()
            catalog.write_text("{}", encoding="utf-8")
            base = root / "guide/documents/en_us"
            base.mkdir(parents=True)
            (base / "target.md").write_text("## Available {#available}", encoding="utf-8")
            (base / "source.md").write_text("[target](doc:gt_shanhai:target#available)", encoding="utf-8")
            errors = []
            check_references(root, errors, [])
            self.assertEqual(errors, [])
            localized = root / "guide/documents/zh_cn"
            localized.mkdir()
            (localized / "target.md").write_text("## Changed {#changed}", encoding="utf-8")
            (localized / "source.md").write_text("[target](doc:gt_shanhai:target#available)", encoding="utf-8")
            check_references(root, errors, [])
        self.assertEqual(len(errors), 1)
        self.assertIn("unresolved built-in anchor doc:gt_shanhai:target#available (zh_cn)", errors[0])

    @patch("check_guidance_text.HUMANISTIC_DOCUMENTS", {"declaration": ("ARCHIVE", ("first", "second"))})
    def test_declaration_chapter_order_and_revision_parity(self):
        with tempfile.TemporaryDirectory() as folder:
            root = Path(folder)
            for locale in LOCALES:
                path = root / "guide/documents" / locale / "declaration.md"
                path.parent.mkdir(parents=True)
                revision = "R02" if locale == "zh_tw" else "R01"
                headings = "## First {#first}\n## Second {#second}" if locale == "en_us" else "## First {#first}"
                path.write_text(
                    f"---\narchive: ARCHIVE\nclassification: public\nrevision: {revision}\n"
                    f"status: candidate\ntags: [archive]\n---\n{headings}", encoding="utf-8",
                )
            errors = []
            check_humanistic_documents(root, errors)
        self.assertEqual(sum("chapter anchors" in error for error in errors), 2)
        self.assertEqual(sum("revisions or statuses differ" in error for error in errors), 1)


if __name__ == "__main__":
    unittest.main()
