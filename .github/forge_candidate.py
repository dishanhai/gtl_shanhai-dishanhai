"""Freeze, record and pack a GTSH Forge installation candidate."""

import argparse
import hashlib
import json
from pathlib import Path
import re
import shutil
from zipfile import BadZipFile, ZIP_DEFLATED, ZipFile


MOD_FOLDERS = ("gt_shanhai(jar-mods-必加项)必加模组不加报错", "模组依赖(必加or更新-直接丢入mods即可更新)")
KUBEJS = "kubejs(kjs主文件，加这里的)"
CONFIG = "config(ftb任务和gt_shanhai模组配置文件)"
INSTALLER = "一键安装山海私货.bat"
MANIFEST = "forge-candidate.json"
SIDES = ("client", "dedicated-server")
EVIDENCE = {f"acceptance/{side}.{extension}" for side in SIDES for extension in ("json", "log")}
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


def require_layout(stage):
    for directory in (*MOD_FOLDERS, KUBEJS, f"{CONFIG}/ftbquests", f"{CONFIG}/gt_shanhai", "resourcepacks(材质包)"):
        if not (stage / directory).is_dir():
            raise ValueError(f"Missing installer directory: {directory}")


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
    with ZipFile(stage / roles["gtsh"]) as jar:
        metadata = jar.read("META-INF/MANIFEST.MF").decode("utf-8")
    protocol = re.search(r"(?m)^GTSH-Network-Protocol: ([0-9]+)\r?$", metadata)
    if protocol is None:
        raise ValueError("GTSH runtime JAR does not declare its network protocol")
    write_json(stage / MANIFEST, {
        "loader": "Forge 1.20.1", "pack_base": pack_base, "protocol": protocol[1],
        "source": refs, "build_manifest_sha256": digest(build_manifest), "mods": roles, "files": files,
    })


def read_candidate(stage):
    require_layout(stage)
    path = stage / MANIFEST
    candidate = json.loads(path.read_text(encoding="utf-8"))
    if snapshot(stage) != candidate["files"]:
        raise ValueError("Staged installation files differ from the candidate manifest")
    return candidate, digest(path)


def record(stage, side, instance, log, result, scenario):
    candidate, candidate_sha = read_candidate(stage)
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
    if not log.is_file() or not log.stat().st_size:
        raise ValueError("A nonempty game log is required")
    evidence = stage / "acceptance"
    evidence.mkdir(exist_ok=True)
    captured = evidence / f"{side}.log"
    if log.resolve() != captured.resolve():
        shutil.copyfile(log, captured)
    write_json(evidence / f"{side}.json", {
        "side": side, "candidate_sha256": candidate_sha, "result": result,
        "scenario": scenario, "log_sha256": digest(captured),
    })


def pack(stage, output):
    candidate, candidate_sha = read_candidate(stage)
    for side in SIDES:
        report_path = stage / "acceptance" / f"{side}.json"
        if not report_path.is_file():
            raise ValueError(f"Missing acceptance evidence: {side}")
        report = json.loads(report_path.read_text(encoding="utf-8"))
        if (report.get("side") != side or report.get("candidate_sha256") != candidate_sha
                or report.get("result") != "passed"
                or report.get("log_sha256") != digest(report_path.with_suffix(".log"))):
            raise ValueError(f"Acceptance evidence does not pass for this candidate: {side}")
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
        if args.command == "prepare":
            prepare(args.stage, args.build_manifest, args.pack_base)
        elif args.command == "record":
            record(args.stage, args.side, args.instance, args.log, args.result, args.scenario)
        else:
            pack(args.stage, args.output)
    except (BadZipFile, KeyError, OSError, ValueError) as error:
        parser.exit(1, f"{error}\n")


if __name__ == "__main__":
    main()
