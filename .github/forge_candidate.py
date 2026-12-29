"""Freeze, record and pack a GTSH Forge installation candidate."""

import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import uuid
from zipfile import BadZipFile, ZIP_DEFLATED, ZipFile


MOD_FOLDERS = ("gt_shanhai(jar-mods-必加项)必加模组不加报错", "模组依赖(必加or更新-直接丢入mods即可更新)")
KUBEJS = "kubejs(kjs主文件，加这里的)"
CONFIG = "config(ftb任务和gt_shanhai模组配置文件)"
# Only reviewed registration and gameplay scripts may prevent launch.
REQUIRED_SCRIPTS = {
    "kubejs/startup_scripts/山海的无限盘注册.js",
    "kubejs/startup_scripts/山海的物品注册.js",
    "kubejs/server_scripts/[server_scripts]shanhai_deconstruct_recipes.js",
    "kubejs/server_scripts/[server_scripts]shanhai_elevator_mining.js",
    "kubejs/server_scripts/[server_scripts]shanhai_primordial_bio.js",
    "kubejs/server_scripts/山海_配方规则管理.js",
    "kubejs/server_scripts/山海的big私货.js",
    "kubejs/server_scripts/山海的配方库.js",
}
INSTALLER = "一键安装山海私货.bat"
MANIFEST = "forge-candidate.json"
SIDES = ("client", "dedicated-server")
ROUND = "acceptance/check.json"
EVIDENCE = {f"acceptance/{side}.{extension}" for side in SIDES for extension in ("json", "log")} | {ROUND}
SEMVER = r"[0-9]+\.[0-9]+\.[0-9]+"
REQUIRED = {
    "gtsh": r"gt_shanhai-[0-9]+\.[0-9]+(?:\.[0-9]+)?(?:\.(?:Alpha|Beta|RC)\.[0-9]+)?\.jar",
    "kotlinforforge": rf"kotlinforforge-{SEMVER}-all\.jar",
    "shbui": rf"sh_better_ui-forge-1\.20\.1-{SEMVER}\.jar",
    "shclib": rf"sh-common-lib-forge-1\.20\.1-{SEMVER}\.jar",
    "shanhai_dev": r"shanhai_dev\.jar",
}


def digest(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def snapshot(stage):
    files = {}
    for path in sorted(stage.rglob("*")):
        if path.is_symlink():
            raise ValueError(f"Symlink in candidate: {path}")
        name = path.relative_to(stage).as_posix()
        if path.is_file() and name != MANIFEST and name not in EVIDENCE:
            files[name] = digest(path)
    return files


def build_provenance(path):
    properties, hashes = {}, {}
    for line in path.read_text(encoding="utf-8").splitlines():
        if match := re.fullmatch(r"([0-9a-f]{64}) [ *](.+)", line):
            sha, artifact_path = match.groups()
            artifact = Path(artifact_path).name
            if artifact in hashes:
                raise ValueError(f"Duplicate artifact in build manifest: {artifact}")
            hashes[artifact] = sha
        elif "=" in line:
            name, value = line.split("=", 1)
            if name in properties:
                raise ValueError(f"Duplicate build manifest entry: {name}")
            properties[name] = value
    if properties.get("loader") != "Forge 1.20.1" or properties.get("status") != "regression-passed":
        raise ValueError("Installation candidates need a regression-passed Forge build")
    refs = {key: properties.get(key, "") for key in ("gtsh_ref", "shbui_ref", "shclib_ref")}
    if not all(re.fullmatch(r"[0-9a-f]{40}", ref) for ref in refs.values()):
        raise ValueError("Build manifest must record all three source commits")
    return properties, hashes, refs


def write_json(path, payload):
    pending = path.with_suffix(".tmp")
    pending.write_text(json.dumps(payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    pending.replace(path)


def installation_list(stage, output):
    """List distributed paths for the in-game presence check without reading their contents."""
    stage = stage.resolve()
    if output.resolve().is_relative_to(stage):
        raise ValueError("Write the installation list outside the candidate directory")
    roots = {"config": stage / CONFIG, "kubejs": stage / KUBEJS}
    files = {"required": [], "optional": [], "client": []}

    def collect(pattern, names=None):
        root, relative = pattern.split("/", 1)
        base = roots[root]
        matches = []
        for path in base.glob(relative):
            if names and not re.fullmatch(names, path.name):
                continue
            if path.is_file():
                if path.is_symlink() or not path.resolve().is_relative_to(stage):
                    raise ValueError(f"Linked file in candidate: {path}")
                matches.append(f"{root}/{path.relative_to(base).as_posix()}")
        if not matches:
            raise ValueError(f"Missing installation files: {pattern}")
        return matches

    def include(group, pattern, names=None):
        files[group].extend(collect(pattern, names))

    include("required", "config/ftbquests/quests/chapters/dishanhai_ftb.snbt")
    include("required", "config/ftbquests/quests/reward_tables/*.snbt")
    scripts = set(collect("kubejs/startup_scripts/**/*.js") + collect("kubejs/server_scripts/**/*.js"))
    if missing := REQUIRED_SCRIPTS - scripts:
        raise ValueError(f"Missing required KubeJS scripts: {sorted(missing)}")
    files["required"].extend(REQUIRED_SCRIPTS)
    files["optional"].extend(scripts - REQUIRED_SCRIPTS)
    for name in ("shop", "shop_stage_requirements", "exchanges", "currency/currency_rates", "currency/currency_stages"):
        include("required", f"config/gt_shanhai/shop/{name}.json")

    include("optional", "kubejs/data/sda_uuid_store/*.json", r"[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}\.json")
    for name in ("active_presets", "delete_rules", "replace_rules", "strip_rules", "presets/*"):
        include("optional", f"config/gt_shanhai/recipe/{name}.json")
    for name in ("shop/shop_category_order", "shop/shop_quest_links", "machine/multiblock_registry"):
        include("optional", f"config/gt_shanhai/{name}.json")

    include("client", "kubejs/client_scripts/**/*.js")
    for namespace in ("dishanhai", "dishanhai_item"):
        include("client", f"kubejs/assets/{namespace}/**/*", r".+\.(?:png|png\.mcmeta|json)")
    include("client", "config/gt_shanhai/changelog/Update-*.md")
    write_json(output, {group: sorted(paths) for group, paths in files.items()})


def require_layout(stage):
    for directory in (*MOD_FOLDERS, KUBEJS, f"{CONFIG}/ftbquests", f"{CONFIG}/gt_shanhai", "resourcepacks(材质包)"):
        if not (stage / directory).is_dir():
            raise ValueError(f"Missing installer directory: {directory}")


def runtime_metadata(path):
    with ZipFile(path) as jar:
        metadata = jar.read("META-INF/MANIFEST.MF").decode("utf-8")
    protocol = re.findall(r"(?m)^GTSH-Network-Protocol: ([0-9]+)\r?$", metadata)
    version = re.findall(r"(?m)^Implementation-Version: ([^\r\n]+)\r?$", metadata)
    if len(protocol) != 1 or len(version) != 1 or path.name != f"gt_shanhai-{version[0]}.jar":
        raise ValueError("GTSH runtime JAR needs a matching version and a unique network protocol")
    return {"version": version[0], "protocol": protocol[0]}


def start_check(stage, candidate_sha):
    # A failed attempt retires both logs without changing the frozen installation.
    check_id = "GTSH-CHECK-" + uuid.uuid4().hex
    (stage / ROUND).parent.mkdir(exist_ok=True)
    write_json(stage / ROUND, {"candidate_sha256": candidate_sha, "check_id": check_id})
    return check_id


def prepare(stage, build_manifest, pack_base):
    if (stage / MANIFEST).exists() or (stage / "acceptance").exists():
        raise ValueError("Select a fresh staging directory for this candidate")
    require_layout(stage)
    files = snapshot(stage)
    if INSTALLER not in files or not any(name.startswith(KUBEJS + "/") for name in files):
        raise ValueError("Candidate needs the installer and matching KubeJS files")

    jars = {name for name in files if Path(name).parent.as_posix() in MOD_FOLDERS
            and name.endswith(".jar")}
    roles = {}
    for role, pattern in REQUIRED.items():
        matches = [name for name in jars if re.fullmatch(pattern, Path(name).name)]
        if len(matches) != 1:
            raise ValueError(f"Candidate needs exactly one {role} JAR")
        roles[role] = matches[0]

    build, hashes, refs = build_provenance(build_manifest)
    main_jar = Path(roles["gtsh"]).name
    if build.get("jar") != main_jar or build.get("sha256") != files[roles["gtsh"]]:
        raise ValueError("GTSH JAR does not match the regression-passed build")
    for role in ("gtsh", "shbui", "shclib", "kotlinforforge"):
        name = roles[role]
        if hashes.get(Path(name).name) != files[name]:
            raise ValueError(f"{role} JAR SHA-256 differs from the build manifest")
    write_json(stage / MANIFEST, {
        "loader": "Forge 1.20.1", "pack_base": pack_base,
        **runtime_metadata(stage / roles["gtsh"]),
        "source": refs, "build_manifest_sha256": digest(build_manifest), "mods": roles, "files": files,
    })
    return start_check(stage, digest(stage / MANIFEST))


def read_candidate(stage):
    require_layout(stage)
    path = stage / MANIFEST
    candidate = json.loads(path.read_text(encoding="utf-8"))
    if snapshot(stage) != candidate["files"]:
        raise ValueError("Staged installation files differ from the candidate manifest")
    main = candidate["mods"]["gtsh"]
    if main not in candidate["files"] or Path(main).parent.as_posix() not in MOD_FOLDERS:
        raise ValueError("Invalid GTSH candidate path")
    runtime = runtime_metadata(stage / main)
    candidate_sha = digest(path)
    check = json.loads((stage / ROUND).read_text(encoding="utf-8"))
    if (check.get("candidate_sha256") != candidate_sha
            or not re.fullmatch(r"GTSH-CHECK-[0-9a-f]{32}", check.get("check_id", ""))
            or any(candidate.get(k) != v for k, v in runtime.items())):
        raise ValueError("Prepare a fresh candidate with a valid runtime version, protocol and check ID")
    return {**candidate, "check_id": check["check_id"]}, candidate_sha


def verify_installation(candidate, instance):
    for name, expected in candidate["files"].items():
        relative = Path(name)
        if relative.parent.as_posix() in MOD_FOLDERS and relative.suffix == ".jar":
            installed = instance / "mods" / relative.name
        elif relative.parts[0] == KUBEJS:
            installed = instance / "kubejs" / Path(*relative.parts[1:])
        else:
            continue
        if not installed.is_file() or digest(installed) != expected:
            raise ValueError(f"Installed artifact does not match the candidate: {installed}")


def fingerprint(text):
    return hashlib.sha256(text.encode("utf-8")).hexdigest()


# Match Forge debug events by logger as well as message. A line quoted in chat
# must not count as a launch, a loaded mod or a successful network handshake.
EVENT = re.compile(r"^\[([^\]]+)\] \[([^/]+)/\w+\] \[([^/]+)/[^\]]*\]: (.*)$")


def inspect_run(candidate, side, log, instance=None):
    client = side == "client"
    target, peer = ("forgeclient", "server") if client else ("forgeserver", "client")
    jar = candidate["mods"]["gtsh"]
    name = Path(jar).name
    expected = f"Found valid mod file {name} with {{gt_shanhai}} mods - versions {{{candidate['version']}}}"
    channel = f"Channel 'gt_shanhai:main' : Version test of '{candidate['protocol']}' from {peer} : ACCEPTED"
    token = candidate["check_id"]
    launch = loaded = None
    found = accepted = connected = paired = False
    with log.open(encoding="utf-8-sig", errors="replace") as lines:
        for line in lines:
            event = EVENT.match(line)
            if not event:
                continue
            stamp, thread, logger, message = event.groups()
            if logger == "net.minecraftforge.fml.loading.moddiscovery.ModFileInfo" and "with {gt_shanhai}" in message:
                if message != expected:
                    raise ValueError(f"Wrong loaded GTSH version for {side}")
                found = True
            elif logger == "net.minecraftforge.fml.loading.moddiscovery.ModFile" and message.startswith("Loading mod file "):
                path = Path(message.removeprefix("Loading mod file ").partition(" with languages ")[0])
                if path.name == name:
                    if not path.is_absolute() or path.parent.name != "mods" or (loaded and path != loaded):
                        raise ValueError(f"Ambiguous GTSH load path for {side}")
                    loaded = path
            elif logger == "cpw.mods.modlauncher.LaunchServiceHandler" and message.startswith("Launching target "):
                if launch or not message.startswith(f"Launching target '{target}' "):
                    raise ValueError(f"Expected a single {target} run for {side}")
                launch = stamp
            elif logger == "net.minecraftforge.network.NetworkRegistry" and message.startswith("Channel 'gt_shanhai:main'"):
                # The multiplayer list tests advertised versions before the player joins.
                if re.fullmatch(r"Channel 'gt_shanhai:main' : Version test of '[^']*' during listping : (ACCEPTED|REJECTED)", message):
                    continue
                if not (launch and found and loaded) or "Local" in thread or message != channel:
                    raise ValueError(f"Missing, local or incompatible GTSH handshake for {side}")
                accepted = True
            elif accepted and not connected:
                if client:
                    connected = (logger == "net.minecraftforge.network.NetworkHooks" and "Local" not in thread
                                 and message == "Connected to a modded server.")
                else:
                    connected = (logger == "net.minecraftforge.network.HandshakeHandler"
                                 and message == "Handshake complete!")
            elif connected and message.endswith(f"[Server] {token}"):
                if client:
                    paired |= (logger == "net.minecraft.client.gui.components.ChatComponent"
                               and message == f"[System] [CHAT] [Server] {token}")
                else:
                    # PlayerList marks unsigned console announcements as Not Secure in 1.20.1.
                    paired |= (thread == "Server thread" and logger == "net.minecraft.server.MinecraftServer"
                               and message.removeprefix("[Not Secure] ") == f"[Server] {token}")

    if not paired:
        raise ValueError(f"Missing {side} startup, GTSH load, completed handshake or server check ID in debug.log")
    if instance is not None and Path(os.path.normpath(loaded)) != instance.resolve() / "mods" / name:
        raise ValueError(f"Loaded GTSH path does not match the checked instance for {side}")
    # Retain raw paths and launch arguments only in the local evidence.
    location = os.path.normcase(os.path.normpath(loaded.parent.parent))
    return {
        "instance_id": fingerprint(location), "run_id": fingerprint(f"{location}\n{launch}\n{target}"),
        "loaded_jar": f"mods/{name}", "gtsh_sha256": candidate["files"][jar],
        "version": candidate["version"], "protocol": candidate["protocol"], "check_id": token,
    }


def require_distinct(first, second):
    if any(first[key] == second[key] for key in ("instance_id", "run_id", "log_sha256")):
        raise ValueError("Client and dedicated server require independent instances, runs and logs")


def record(stage, side, instance, log, result, scenario):
    if side not in SIDES or result not in ("passed", "failed") or not scenario.strip():
        raise ValueError("Specify an acceptance side, result and scenario")
    candidate, candidate_sha = read_candidate(stage)
    if result == "passed":
        verify_installation(candidate, instance)
    if not log.is_file() or not log.stat().st_size:
        raise ValueError("A nonempty game log is required")
    evidence = stage / "acceptance"
    captured = evidence / f"{side}.log"
    if log.resolve() != captured.resolve():
        shutil.copyfile(log, captured)
    report = {
        "side": side, "candidate_sha256": candidate_sha, "result": result,
        "scenario": scenario, "log_sha256": digest(captured),
    }
    if result == "passed":
        report.update(inspect_run(candidate, side, captured, instance))
        other = evidence / ("dedicated-server.json" if side == "client" else "client.json")
        if other.is_file():
            peer = json.loads(other.read_text(encoding="utf-8"))
            if peer.get("result") == "passed" and peer.get("check_id") == candidate["check_id"]:
                require_distinct(report, peer)
    write_json(evidence / f"{side}.json", report)
    if result == "failed":
        return start_check(stage, candidate_sha)


def pack(stage, output):
    candidate, candidate_sha = read_candidate(stage)
    reports = []
    for side in SIDES:
        report_path = stage / "acceptance" / f"{side}.json"
        if not report_path.is_file():
            raise ValueError(f"Missing acceptance evidence: {side}")
        report = json.loads(report_path.read_text(encoding="utf-8"))
        if (report.get("side") != side or report.get("candidate_sha256") != candidate_sha
                or report.get("result") != "passed" or not report.get("scenario", "").strip()
                or report.get("log_sha256") != digest(report_path.with_suffix(".log"))):
            raise ValueError(f"Acceptance evidence does not pass for this candidate: {side}")
        run = inspect_run(candidate, side, report_path.with_suffix(".log"))
        if any(report.get(k) != value for k, value in run.items()):
            raise ValueError(f"Acceptance report does not match the captured run: {side}")
        reports.append(report)
    require_distinct(*reports)
    if output.resolve().is_relative_to(stage.resolve()):
        raise ValueError("Write the ZIP outside the candidate directory")
    destination = output.open("xb")
    try:
        with destination, ZipFile(destination, "w", ZIP_DEFLATED) as archive:
            for directory in sorted(path for path in stage.rglob("*") if path.is_dir()):
                archive.write(directory, directory.relative_to(stage).as_posix())
            summaries = {f"acceptance/{side}.json" for side in SIDES}
            for name in sorted({*candidate["files"], MANIFEST, *summaries}):
                archive.write(stage / name, name)
    except Exception:
        output.unlink()
        raise


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest="command", required=True)
    listing = commands.add_parser("installation-list", help="Generate the in-game file presence checklist")
    listing.add_argument("stage", type=Path)
    listing.add_argument("output", type=Path)
    freeze = commands.add_parser("prepare")
    freeze.add_argument("stage", type=Path)
    freeze.add_argument("--build-manifest", required=True, type=Path)
    freeze.add_argument("--pack-base", required=True)
    accept = commands.add_parser("record")
    accept.add_argument("stage", type=Path)
    accept.add_argument("--side", required=True, choices=SIDES)
    accept.add_argument("--instance", required=True, type=Path)
    accept.add_argument("--log", required=True, type=Path)
    accept.add_argument("--result", required=True, choices=("passed", "failed"))
    accept.add_argument("--scenario", required=True)
    release = commands.add_parser("pack")
    release.add_argument("stage", type=Path)
    release.add_argument("output", type=Path)
    args = parser.parse_args()
    try:
        if args.command == "installation-list":
            installation_list(args.stage, args.output)
        elif args.command == "prepare":
            check_id = prepare(args.stage, args.build_manifest, args.pack_base)
            print(f"After the isolated client joins, run on the dedicated server console: say {check_id}")
        elif args.command == "record":
            retry = record(args.stage, args.side, args.instance, args.log, args.result, args.scenario)
            if retry:
                print(f"Repeat both sides. After the isolated client joins, run on the server console: say {retry}")
        else:
            pack(args.stage, args.output)
    except (BadZipFile, KeyError, OSError, ValueError) as error:
        parser.exit(1, f"{error}\n")


if __name__ == "__main__":
    main()
