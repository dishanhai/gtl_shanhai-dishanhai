import json
from pathlib import Path
from shutil import copyfile, copytree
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
        self.main = self.mods / "gt_shanhai-5.0.1.Alpha.1.jar"
        with ZipFile(self.main, "w") as archive:
            archive.writestr("META-INF/MANIFEST.MF", "Manifest-Version: 1.0\r\n"
                             "Implementation-Version: 5.0.1.Alpha.1\r\nGTSH-Network-Protocol: 55\r\n\r\n")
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
        self.server = copytree(self.instance, root / "dedicated")
        self.log = root / "debug.log"

    def prepare(self):
        release.prepare(self.stage, self.build, "Test GTL")

    def run_log(self, side, instance):
        client = side == "client"
        token = json.loads((self.stage / release.ROUND).read_text(encoding="utf-8"))["check_id"]
        thread = "Netty Client IO #0" if client else "Netty Server IO #1"
        events = [
            "[main/DEBUG] [net.minecraftforge.fml.loading.moddiscovery.ModFileInfo/LOADING]: "
            f"Found valid mod file {self.main.name} with {{gt_shanhai}} mods - versions {{5.0.1.Alpha.1}}",
            "[main/DEBUG] [net.minecraftforge.fml.loading.moddiscovery.ModFile/LOADING]: "
            f"Loading mod file {instance.resolve() / 'mods' / self.main.name} with languages [LanguageSpec]",
            "[main/INFO] [cpw.mods.modlauncher.LaunchServiceHandler/MODLAUNCHER]: "
            f"Launching target 'forge{'client' if client else 'server'}' with arguments [private]",
            f"[{thread}/DEBUG] [net.minecraftforge.network.NetworkRegistry/NETREGISTRY]: "
            f"Channel 'gt_shanhai:main' : Version test of '55' from {'server' if client else 'client'} : ACCEPTED",
        ]
        if client:
            events += [
                f"[{thread}/INFO] [net.minecraftforge.network.NetworkHooks/]: Connected to a modded server.",
                f"[Render thread/INFO] [net.minecraft.client.gui.components.ChatComponent/]: [System] [CHAT] [Server] {token}",
            ]
        else:
            events += [
                "[Server thread/DEBUG] [net.minecraftforge.network.HandshakeHandler/FMLHANDSHAKE]: Handshake complete!",
                f"[Server thread/INFO] [net.minecraft.server.MinecraftServer/]: [Not Secure] [Server] {token}",
            ]
        return "".join(f"[2512月2026 10:45:25.{n:03}] {line}\n" for n, line in enumerate(events))

    def record(self, side, result="passed", content=None, instance=None):
        instance = instance or (self.instance if side == "client" else self.server)
        self.log.write_text(content if content is not None else self.run_log(side, instance), encoding="utf-8")
        release.record(self.stage, side, instance, self.log, result, "pack installation smoke")

    def test_complete_candidate_requires_both_reports_and_preserves_installer_layout(self):
        self.prepare()
        self.record("client")
        with self.assertRaisesRegex(ValueError, "dedicated-server"):
            release.pack(self.stage, self.output)
        self.assertFalse(self.output.exists())
        self.record("dedicated-server")
        release.pack(self.stage, self.output)
        with ZipFile(self.output) as archive:
            self.assertIn(release.INSTALLER, archive.namelist())
            self.assertIn(self.kotlin.relative_to(self.stage).as_posix(), archive.namelist())
            self.assertIn(f"{release.CONFIG}/ftbquests/", archive.namelist())
            self.assertIn("acceptance/dedicated-server.json", archive.namelist())
            self.assertNotIn("acceptance/dedicated-server.log", archive.namelist())
            self.assertEqual("55", json.loads(archive.read(release.MANIFEST))["protocol"])
            summaries = [archive.read(f"acceptance/{s}.json").decode() for s in release.SIDES]
            for summary in summaries:
                self.assertNotIn("private", summary)
                self.assertNotIn(self.stage.parent.name, summary)
                self.assertEqual(release.digest(self.main), json.loads(summary)["gtsh_sha256"])
            self.assertNotEqual(*(json.loads(s)["run_id"] for s in summaries))

    def test_refuse_arbitrary_reused_or_incomplete_logs(self):
        self.prepare()
        client = self.run_log("client", self.instance)
        server = self.run_log("dedicated-server", self.server)
        for bad in ("fixture game evidence", server, client + server, client * 2,
                    client.replace("5.0.1.Alpha.1}", "5.0.0}"), client.replace("55", "54"),
                    client.replace("ACCEPTED", "REJECTED"), client.replace("from server", "from client"),
                    client.replace("Netty Client", "Netty Local Client"), client.replace("Loading mod", "Skipping mod"),
                    client.replace("Connected to", "Connecting to"), client.replace("GTSH-CHECK-", "OLD-"),
                    client.replace("[CHAT] [Server]", "[CHAT] <player> [Server]"),
                    self.run_log("client", self.server)):
            with self.subTest(bad=bad[:50]), self.assertRaises(ValueError):
                self.record("client", content=bad)
        self.record("client")
        for bad in (client, server.replace("Handshake complete!", "Waiting..."),
                    server.replace("from client", "from server"), server.replace("GTSH-CHECK-", "OLD-")):
            with self.assertRaises(ValueError):
                self.record("dedicated-server", content=bad)

    def test_list_ping_neither_blocks_nor_replaces_the_handshake(self):
        self.prepare()
        client = self.run_log("client", self.instance)
        ping = client.splitlines(keepends=True)[3].replace("from server", "during listping")
        with self.assertRaises(ValueError):
            self.record("client", content=client.replace("from server", "during listping"))
        lines = client.splitlines(keepends=True)
        lines[3:3] = [ping.replace("55", "54").replace("ACCEPTED", "REJECTED"), ping]
        self.record("client", content="".join(lines))

    def test_same_instance_cannot_provide_both_runs(self):
        self.prepare()
        self.record("client")
        with self.assertRaises(ValueError):
            self.record("dedicated-server", instance=self.instance)

    def test_pack_reparses_even_if_the_log_hash_was_updated(self):
        self.prepare()
        for side in release.SIDES:
            self.record(side)
        report = self.stage / "acceptance/dedicated-server.json"
        captured = report.with_suffix(".log")
        captured.write_bytes((self.stage / "acceptance/client.log").read_bytes())
        data = json.loads(report.read_text(encoding="utf-8"))
        data["log_sha256"] = release.digest(captured)
        release.write_json(report, data)
        with self.assertRaises(ValueError):
            release.pack(self.stage, self.output)
        self.assertFalse(self.output.exists())

    def test_failed_diagnostic_replaces_a_previous_success(self):
        self.prepare()
        for side in release.SIDES:
            self.record(side)
        previous = self.run_log("dedicated-server", self.server)
        self.record("client", "failed", "startup aborted")
        with self.assertRaisesRegex(ValueError, "client"):
            release.pack(self.stage, self.output)
        self.record("client")
        with self.assertRaisesRegex(ValueError, "dedicated-server"):
            release.pack(self.stage, self.output)
        with self.assertRaises(ValueError):
            self.record("dedicated-server", content=previous)
        self.record("dedicated-server")
        release.pack(self.stage, self.output)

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
