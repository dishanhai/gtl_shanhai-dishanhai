import json
from pathlib import Path
from tempfile import TemporaryDirectory
from unittest import TestCase

import forge_candidate as release


class InstallationListTests(TestCase):
    def setUp(self):
        temp = TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.stage = Path(temp.name) / "stage"
        self.output = Path(temp.name) / "installation.json"
        self.expected = {
            "required": [
                "config/ftbquests/quests/chapters/dishanhai_ftb.snbt",
                "config/ftbquests/quests/reward_tables/奖励.snbt",
                *release.REQUIRED_SCRIPTS,
                "config/gt_shanhai/shop/shop.json",
                "config/gt_shanhai/shop/shop_stage_requirements.json",
                "config/gt_shanhai/shop/exchanges.json",
                "config/gt_shanhai/shop/currency/currency_rates.json",
                "config/gt_shanhai/shop/currency/currency_stages.json",
            ],
            "optional": [
                "kubejs/server_scripts/山海_配方验证API.js",
                "kubejs/server_scripts/[server_scripts]test.js",
                "kubejs/startup_scripts/新脚本.js",
                "kubejs/data/sda_uuid_store/00000000-0000-0000-0000-000000000001.json",
                "config/gt_shanhai/recipe/presets/预设.json",
                "config/gt_shanhai/recipe/active_presets.json",
                "config/gt_shanhai/recipe/delete_rules.json",
                "config/gt_shanhai/recipe/replace_rules.json",
                "config/gt_shanhai/recipe/strip_rules.json",
                "config/gt_shanhai/shop/shop_category_order.json",
                "config/gt_shanhai/shop/shop_quest_links.json",
                "config/gt_shanhai/machine/multiblock_registry.json",
            ],
            "client": [
                "kubejs/client_scripts/山海的jei++.js",
                "kubejs/assets/dishanhai/models/item/model.json",
                "kubejs/assets/dishanhai_item/block/fluid/test.png",
                "kubejs/assets/dishanhai_item/block/fluid/test.png.mcmeta",
                "config/gt_shanhai/changelog/Update-5.0.0.md",
            ],
        }
        for group in self.expected.values():
            for name in group:
                self.add_file(name)

    def staged(self, name):
        root, relative = name.split("/", 1)
        return self.stage / {"config": release.CONFIG, "kubejs": release.KUBEJS}[root] / relative

    def add_file(self, name):
        path = self.staged(name)
        path.parent.mkdir(parents=True, exist_ok=True)
        path.touch()

    def test_only_distributed_runtime_paths_sorted_by_group(self):
        for name in ("config/ftbquests/quests/chapters/other.snbt", "config/gt_shanhai/gt_shanhai-common.toml",
                     "config/gt_shanhai/shop/shop_client_ui.json", "config/gt_shanhai/client/loading_animation.json",
                     "config/gt_shanhai/changelog/README.md", "kubejs/server_scripts/test.js.bak",
                     "kubejs/assets/dishanhai/model.json.bak", "kubejs/assets/dishanhai/boara.zip",
                     "kubejs/assets/other/item.png", "kubejs/data/sda_uuid_store/notes.json"):
            self.add_file(name)
        self.staged("kubejs/client_scripts/not-a-file.js").mkdir()
        release.installation_list(self.stage, self.output)
        actual = json.loads(self.output.read_text(encoding="utf-8"))
        self.assertEqual({k: sorted(v) for k, v in self.expected.items()}, actual)

    def test_missing_chapter_or_empty_category_preserves_existing_list(self):
        self.output.write_bytes(b"previous")
        for name in (self.expected["required"][0], self.expected["required"][1],
                     "kubejs/server_scripts/山海的配方库.js", self.expected["client"][0],
                     "kubejs/data/sda_uuid_store/00000000-0000-0000-0000-000000000001.json"):
            with self.subTest(name=name):
                self.staged(name).unlink()
                with self.assertRaises(ValueError):
                    release.installation_list(self.stage, self.output)
                self.assertEqual(b"previous", self.output.read_bytes())
                self.add_file(name)
