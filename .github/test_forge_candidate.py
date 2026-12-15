import json
from pathlib import Path
from shutil import copyfile
from tempfile import TemporaryDirectory
from unittest import TestCase
from zipfile import ZipFile

import forge_candidate as release


class CandidateTests(TestCase):
    def setUp(self):
        temp = TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        root = Path(temp.name)
        self.stage = root / "stage"
        for folder in (*release.MOD_FOLDERS, release.KUBEJS, f"{release.CONFIG}/ftbquests",
                       f"{release.CONFIG}/gt_shanhai", "resourcepacks(材质包)"):
            (self.stage / folder).mkdir(parents=True)
        (self.stage / release.INSTALLER).write_bytes(b"installer")
        self.kubejs = self.stage / release.KUBEJS / "startup.js"
        self.kubejs.write_bytes(b"scripts")
        self.mods = self.stage / release.MOD_FOLDERS[0]
        self.main = self.mods / "gt_shanhai-5.0.Alpha.1.jar"
        with ZipFile(self.main, "w") as archive:
            archive.writestr("META-INF/MANIFEST.MF", "Manifest-Version: 1.0\r\nGTSH-Network-Protocol: 33\r\n\r\n")
        self.ui = self.mods / "sh_better_ui-forge-1.20.1-1.0.18.jar"
        self.common = self.mods / "sh-common-lib-forge-1.20.1-0.4.1.jar"
        self.kotlin = self.mods / "kotlinforforge-4.12.0-all.jar"
        for path in (self.ui, self.common, self.kotlin, self.mods / "shanhai_dev.jar"):
            path.write_bytes(path.name.encode())
        self.build = root / "build-manifest.txt"
        self.build.write_text(
            "loader=Forge 1.20.1\nstatus=regression-passed\n"
            f"jar={self.main.name}\nsha256={release.digest(self.main)}\n"
            f"gtsh_ref={'0' * 40}\nshbui_ref={'1' * 40}\nshclib_ref={'2' * 40}\n"
            + "".join(f"{release.digest(path)} {'*' if path == self.ui else ' '}build/libs/{path.name}\n"
                      for path in (self.main, self.ui, self.common, self.kotlin)), encoding="utf-8",
        )
        self.output = root / "delivery.zip"
        self.instance = root / "instance"
        (self.instance / "mods").mkdir(parents=True)
        (self.instance / "kubejs").mkdir()
        for jar in self.mods.iterdir():
            copyfile(jar, self.instance / "mods" / jar.name)
        copyfile(self.kubejs, self.instance / "kubejs" / self.kubejs.name)
        self.log = root / "latest.log"
        self.log.write_bytes(b"fixture game evidence")

    def prepare(self):
        release.prepare(self.stage, self.build, "Test GTL")

    def record(self, side, result="passed"):
        release.record(self.stage, side, self.instance, self.log, result, "pack installation smoke")

    def test_complete_candidate_requires_both_reports_and_preserves_installer_layout(self):
        self.prepare()
        self.record("client")
        with self.assertRaisesRegex(ValueError, "dedicated-server"):
            release.pack(self.stage, self.output)
        self.assertFalse(self.output.exists())
        self.record("dedicated-server", result="failed")
        with self.assertRaisesRegex(ValueError, "dedicated-server"):
            release.pack(self.stage, self.output)
        self.record("dedicated-server")
        release.pack(self.stage, self.output)
        with ZipFile(self.output) as archive:
            self.assertIn(release.INSTALLER, archive.namelist())
            self.assertIn(self.kotlin.relative_to(self.stage).as_posix(), archive.namelist())
            self.assertIn(f"{release.CONFIG}/ftbquests/", archive.namelist())
            self.assertIn("acceptance/dedicated-server.json", archive.namelist())
            self.assertNotIn("acceptance/dedicated-server.log", archive.namelist())
            self.assertEqual("33", json.loads(archive.read(release.MANIFEST))["protocol"])

    def test_prepare_requires_standalone_kotlin_for_forge(self):
        self.kotlin.unlink()
        with self.assertRaisesRegex(ValueError, "exactly one kotlinforforge"):
            self.prepare()

    def test_prepare_rejects_another_kotlin_for_forge_build(self):
        self.kotlin.rename(self.mods / "kotlinforforge-4.11.0-all.jar")
        with self.assertRaisesRegex(ValueError, "kotlinforforge JAR SHA-256"):
            self.prepare()

    def test_prepare_rejects_runtime_dependency_outside_the_build(self):
        self.ui.write_bytes(b"different UI build")
        with self.assertRaisesRegex(ValueError, "shbui JAR SHA-256"):
            self.prepare()

    def test_record_and_pack_reject_changed_installation_bytes(self):
        self.prepare()
        (self.instance / "kubejs" / self.kubejs.name).write_bytes(b"stale overrides")
        with self.assertRaisesRegex(ValueError, "Installed artifact"):
            self.record("client")
        self.kubejs.write_bytes(b"unrecorded staged change")
        with self.assertRaisesRegex(ValueError, "Staged installation files"):
            release.pack(self.stage, self.output)
