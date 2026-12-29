"""Run the bundled installer's real PowerShell functions on disposable instances."""

import base64
from io import BytesIO
import json
import os
from pathlib import Path
import shutil
import subprocess
from tempfile import TemporaryDirectory
import unittest
from zipfile import ZipFile

from forge_candidate import INSTALLER, MOD_FOLDERS


SHELL = shutil.which("powershell.exe") or shutil.which("pwsh")
SCRIPT = Path(__file__).resolve().parents[1] / "installer" / INSTALLER
HARNESS = r"""
$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [Text.UTF8Encoding]::new($false)
Add-Type -AssemblyName System.IO.Compression.FileSystem
$body = [IO.File]::ReadAllText($env:INSTALL_SCRIPT).Split([string[]]@('# POWERSHELL-BEGIN'), 'None')[-1]
$ast = [scriptblock]::Create($body).Ast
foreach ($statement in $ast.EndBlock.Statements) {
    if ($statement -is [System.Management.Automation.Language.FunctionDefinitionAst]) {
        . ([scriptblock]::Create($statement.Extent.Text))
    }
}
$source = Join-Path $pwd 'stage'
$target = Join-Path $pwd 'game'
$backup = Join-Path $pwd 'backup'
$installStats = @{Count=0}
$optional = $false
$answers = $env:ANSWERS | ConvertFrom-Json
function Read-Host { return [string]([array]::IndexOf($files.Name, $env:KEEP_DUPLICATE) + 1) }
$plan = Get-InstallationPlan { param($choice) $answers.($choice.File) }
if (-not $plan) { return }
if ($plan.Check.Warnings.Count) { throw 'version warning' }
Install-ModFiles (Get-InstallModFolders) $plan.Removals $plan.ExcludedIncoming
"""


def mod(name, version):
    return f'[[mods]]\nmodId="{name}"\nversion="{version}"\n'


def jar(path, content):
    with ZipFile(path, "w") as archive:
        archive.writestr("META-INF/mods.toml", content)


def kotlin(path, version):
    # Standalone KotlinForForge exposes its mod ID via a nested kffmod.
    nested = BytesIO()
    jar(nested, mod("kotlinforforge", version))
    with ZipFile(path, "w") as archive:
        archive.writestr("META-INF/MANIFEST.MF", "Automatic-Module-Name: thedarkcolour.kotlinforforge\n")
        archive.writestr("META-INF/jarjar/metadata.json", json.dumps({"jars": [{
            "path": "META-INF/jarjar/kffmod.jar", "identifier": {"artifact": "kffmod"},
            "version": {"artifactVersion": version, "range": "[4.12,5)"},
        }]}))
        archive.writestr("META-INF/jarjar/kffmod.jar", nested.getvalue())


@unittest.skipUnless(SHELL, "Installer requires PowerShell")
class InstallerTests(unittest.TestCase):
    def setUp(self):
        temp = TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.mods = self.root / "game" / "mods"
        self.main, self.deps = (self.root / "stage" / folder for folder in MOD_FOLDERS)
        for directory in (self.mods, self.main, self.deps):
            directory.mkdir(parents=True)
        jar(self.mods / "old.jar", mod("gt_shanhai", "5.0.0"))
        jar(self.main / "new.jar", mod("gt_shanhai", "5.0.1.Alpha.1") +
            '[[dependencies.gt_shanhai]]\nmodId="kotlinforforge"\nmandatory=true\nversionRange="[4.12,5)"\n')
        kotlin(self.mods / "4.13.jar", "4.13.0")
        kotlin(self.deps / "4.12.jar", "4.12.0")
        self.answers = {"new.jar": "Yes", "4.12.jar": "No"}

    def install(self, error=None, keep_duplicate=""):
        command = base64.b64encode(HARNESS.encode("utf-16le")).decode()
        env = dict(os.environ, INSTALL_SCRIPT=str(SCRIPT), ANSWERS=json.dumps(self.answers), KEEP_DUPLICATE=keep_duplicate)
        result = subprocess.run(
            [SHELL, "-NoProfile", "-NonInteractive", "-OutputFormat", "Text", "-EncodedCommand", command],
            cwd=self.root, env=env, capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=60,
        )
        if error:
            self.assertNotEqual(result.returncode, 0)
            self.assertIn(error, result.stderr)
        else:
            self.assertEqual(result.returncode, 0, result.stderr)

    def test_upgrade_main_keep_nested_kotlin_replace_another_dependency(self):
        jar(self.mods / "ui.jar", mod("sh_better_ui", "1.0.17"))
        jar(self.deps / "ui.jar", mod("sh_better_ui", "1.0.18"))
        self.answers["ui.jar"] = "Yes"
        kept = (self.mods / "4.13.jar").read_bytes()
        self.install()
        self.assertEqual({"new.jar", "4.13.jar", "ui.jar"}, {p.name for p in self.mods.iterdir()})
        self.assertEqual(kept, (self.mods / "4.13.jar").read_bytes())
        self.assertEqual((self.deps / "ui.jar").read_bytes(), (self.mods / "ui.jar").read_bytes())
        self.assertEqual({"old.jar", "ui.jar"}, {p.name for p in (self.root / "backup/mods").iterdir()})

    def test_cancel_or_declining_main_writes_nothing(self):
        for key, answer in (("new.jar", "No"), ("4.12.jar", "Cancel")):
            with self.subTest(key=key):
                self.answers[key] = answer
                self.install()
                self.assertFalse((self.root / "backup").exists())
                self.assertEqual({"old.jar", "4.13.jar"}, {p.name for p in self.mods.iterdir()})
                self.answers[key] = "Yes"

    def test_recheck_kept_dependency_before_writing(self):
        kotlin(self.mods / "4.13.jar", "4.11.0")
        self.install(error="version warning")
        self.assertFalse((self.root / "backup").exists())

    def test_custom_fix_numbers_and_keep_same_filename(self):
        jar(self.mods / "add.jar", mod("gtladditions", "3.6.10Custom-fix3"))
        jar(self.deps / "add.jar", mod("gtladditions", "3.6.10Custom-fix1"))
        jar(self.mods / "eh.jar", mod("eh", "6.9.5") +
            '[[dependencies.eh]]\nmodId="gtladditions"\nmandatory=true\nversionRange="[3.6.10Custom,3.6.10Custom-fix10)"\n')
        self.answers["add.jar"] = "No"
        kept = (self.mods / "add.jar").read_bytes()
        self.install()
        self.assertEqual(kept, (self.mods / "add.jar").read_bytes())
        self.assertFalse((self.root / "backup/mods/add.jar").exists())

    def test_conflicting_choices_for_one_existing_archive_stop_before_writing(self):
        jar(self.mods / "old.jar", mod("gt_shanhai", "5.0.0") + mod("sh_better_ui", "1.0.17"))
        jar(self.deps / "ui.jar", mod("sh_better_ui", "1.0.18"))
        self.answers["ui.jar"] = "No"
        self.install(error="old.jar")
        self.assertFalse((self.root / "backup").exists())

    def test_nested_kotlin_duplicate_uses_outer_filenames(self):
        kotlin(self.mods / "4.11.jar", "4.11.0")
        self.install(keep_duplicate="4.13.jar")
        self.assertEqual({"new.jar", "4.13.jar"}, {p.name for p in self.mods.iterdir()})
        self.assertTrue((self.root / "backup/mods/4.11.jar").is_file())

    def test_duplicate_cannot_remove_another_kept_mod(self):
        jar(self.mods / "bundle.jar", mod("keep_ui", "3") + mod("duplicate", "1"))
        jar(self.mods / "other.jar", mod("duplicate", "2"))
        jar(self.deps / "ui.jar", mod("keep_ui", "2"))
        self.answers["ui.jar"] = "No"
        self.install(error="keep_ui", keep_duplicate="other.jar")
        self.assertFalse((self.root / "backup").exists())

    def test_hidden_sources_are_checked_before_copy(self):
        hidden = self.deps / ".hidden.jar"
        jar(hidden, mod("gt_shanhai", "5.0.0"))
        if os.name == "nt":
            import ctypes
            self.assertTrue(ctypes.windll.kernel32.SetFileAttributesW(str(hidden), 2))
        self.install(error="gt_shanhai")
        self.assertFalse((self.root / "backup").exists())
