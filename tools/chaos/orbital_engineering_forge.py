"""Capture a fixed camera route in an isolated copy of the verified orbital Forge world."""

import argparse
import csv
from datetime import datetime, timedelta, timezone
import hashlib
import json
import math
from pathlib import Path
import re
import shutil
from statistics import fmean
import struct
import subprocess
import tomllib
import zipfile


VIEWS = ("front-day", "front-night", "interior", "far", "controller", "ring", "dyson", "dyson-shell")
FOREGROUND_VIEWS = ("foreground-reference", "foreground-block")
RELOAD_VIEWS = ("reload-before", "reload-after")
CROSSING_VIEWS = ("crossing",)
MECHANICAL_VIEWS = ("mechanical",)
LIFECYCLE_VIEWS = ("lifecycle",)
LIFECYCLE_SHOTS = ("lifecycle-idle", "lifecycle-accelerating", "lifecycle-computing")
RESTART_VIEWS = ("restart",)
ORBIT_VIEWS = ("orbit",)
ORBIT_COMPARISON = ("orbit-fixed-day", "orbit-fixed-day-enhanced")
ORBIT_ENHANCED_VIEWS = ORBIT_VIEWS + ORBIT_COMPARISON
ORBIT_ROUTES = (ORBIT_VIEWS, ORBIT_ENHANCED_VIEWS)
ORBIT_RADIUS = 245
ORBIT_HEIGHT = 100
ORBIT_SEGMENTS = 144
FABULOUS_VIEWS = ("compat-fabulous",)
OCULUS_VIEWS = ("compat-oculus",)
DEFAULT_SIZE = (1440, 900)
CROSSING_FRAME_COUNT = 241
CORE_CENTER = (5120.5, 128.5, 4096.5)
SOURCE_RADIUS = 22.25
MECHANICAL_EYE = (5187.94, 151, 4124.44)
MECHANICAL_AIM = (5120 + 65 * math.cos(math.radians(40)), 150.8, 4096 + 65 * math.sin(math.radians(40)))
MECHANICAL_DELTA = tuple(target - eye for target, eye in zip(MECHANICAL_AIM, MECHANICAL_EYE))
MECHANICAL_CAMERA = {
    "eye": MECHANICAL_EYE, "aim": MECHANICAL_AIM,
    "yaw": math.degrees(math.atan2(-MECHANICAL_DELTA[0], MECHANICAL_DELTA[2])),
    "pitch": math.degrees(math.atan2(-MECHANICAL_DELTA[1], math.hypot(MECHANICAL_DELTA[0], MECHANICAL_DELTA[2]))),
}
COMPUTATION_OUTER_RATIO = 1.05
DYSON_CAMERAS = {
    "dyson-node-0": {"eye": (5223.50, 146.90, 4089.50), "yaw": 59.74, "pitch": 12.19, "energy_fields": False},
    "dyson-shell-close": {"eye": (5251.24, 123.50, 4104.96), "yaw": 66.51, "pitch": 12.19, "energy_fields": False},
    "dyson-far": {"eye": (5272.5, 227.62, 4248.5), "yaw": 135, "pitch": 24.865, "energy_fields": True},
}
DYSON_VIEWS = tuple(DYSON_CAMERAS)
FLOW_VIEWS = ("flow",)
SEQUENCE_ROUTES = (CROSSING_VIEWS, MECHANICAL_VIEWS, FLOW_VIEWS, RESTART_VIEWS, *ORBIT_ROUTES)
FLOW_CAMERA = DYSON_CAMERAS["dyson-far"]
FLOW_TICKS = 480
PERFORMANCE_VIEWS = ("front-day-01", "front-day-02", "front-day-03")
QUALITY_SWEEP_MODES = {
    "front-day-very-low": "VERY_LOW", "front-day-low": "LOW", "front-day-medium": "MEDIUM",
    "front-day-high": "HIGH", "front-day-very-high": "VERY_HIGH", "front-day-ultra": "ULTRA",
    "front-day-custom": "CUSTOM",
}
QUALITY_SWEEP_VIEWS = tuple(QUALITY_SWEEP_MODES)
QUALITY_SWEEP_SECONDS = 8
QUALITY_AXES = (
    "universeDetail", "webDetail", "galaxyDensity", "galaxyInterior", "ringDetail", "shellDetail",
    "nodeDetail", "matterFlowDetail", "dataFlowDetail", "particleBudget", "lodBias",
)
CATEGORY_CONTROL = "front-day-category-control"
CATEGORY_SWEEP = {f"front-day-category-{axis}": {axis: 2 if axis == "lodBias" else 4} for axis in QUALITY_AXES}
CATEGORY_SWEEP_VIEWS = (CATEGORY_CONTROL, *CATEGORY_SWEEP)
CATEGORY_SWEEP_SECONDS = 5
ADAPTIVE_FRAME_CAPS = {"front-day-adaptive-30": 30, "front-day-adaptive-120": 120}
ADAPTIVE_VIEWS = tuple(ADAPTIVE_FRAME_CAPS)
ADAPTIVE_SECONDS = 30
ADAPTIVE_MARK_PREFIX = "Chaos.AdaptiveBudget."
HUD_LABEL = "QA HUD"
CUSTOM_AXIS_DEFAULTS = {"geometryLod": 1, "volumeQuality": "MEDIUM", "flowDetail": 2, "visibleDistance": 416}
VOLUME_MODES = ("VERY_LOW", "LOW", "MEDIUM", "HIGH", "VERY_HIGH", "ULTRA")
FRONT_POSE = (15, 11, 28, 151.821, 21.668)
FOREGROUND_POSE = (14, 3, 32, 156.371, 7)
COMPOSITION_FRONT = {"eye": (5135.5, 140.62, 4124.5), "yaw": FRONT_POSE[3], "pitch": FRONT_POSE[4]}
COMPOSITION_FAR = {"eye": (5008.973, 253.938, 4263.412), "yaw": -146.25, "pitch": 32}
ORBIT_START = math.atan2(COMPOSITION_FAR["eye"][2] - CORE_CENTER[2], COMPOSITION_FAR["eye"][0] - CORE_CENTER[0])
COMPOSITION_SCENES = {
    "front-day": (6000, COMPOSITION_FRONT),
    "front-night": (18000, COMPOSITION_FRONT),
    "composition-far-day": (6000, COMPOSITION_FAR),
    "composition-far-night": (18000, COMPOSITION_FAR),
}
COMPOSITION_VIEWS = tuple(COMPOSITION_SCENES)
COMPOSITION_ENHANCED = COMPOSITION_VIEWS + tuple(f"{name}-enhanced" for name in COMPOSITION_VIEWS)
UNIVERSE_SCENES = {
    "universe-front-day": (6000, COMPOSITION_FRONT),
    "universe-front-night": (18000, COMPOSITION_FRONT),
    "universe-side": (6000, {"eye": (5091.5, 138.5, 4120.5), "yaw": -129.61, "pitch": 14.88}),
    "universe-near": (6000, {"eye": (5130.5, 133.62, 4118.5), "yaw": 155.556, "pitch": 10.7}),
    "universe-interior": (6000, {"eye": (5127.5, 132.62, 4101.5), "yaw": 125.538, "pitch": 28.239}),
}
UNIVERSE_VIEWS = tuple(UNIVERSE_SCENES) + ("universe-front-day-enhanced", "universe-front-night-enhanced")
UNIVERSE_OCULUS_VIEWS = tuple(f"compat-{name}" for name in UNIVERSE_SCENES)
DEPTH_SCENES = {
    f"depth-{shape}-{mode}": (6000, {**COMPOSITION_FRONT, "occluder": shape, "energy_fields": mode == "on"})
    for shape in ("clear", "beam", "wall", "stairs") for mode in ("on", "off")
}
DEPTH_VIEWS = tuple(DEPTH_SCENES)
CELESTIAL_STRESS_SCENES = {
    "celestial-far": (6000, COMPOSITION_FAR),
    "celestial-near-core": (6000, {"eye": (5122.0, 130.2, 4100.5), "yaw": 159.44, "pitch": 21.7}),
    "celestial-cloud": (6000, {"eye": (5116.85, 126.35, 4113.6), "yaw": 176.54, "pitch": 24.39}),
    "celestial-interior": (6000, {"eye": (5124.5, 129.5, 4103.5), "yaw": 153.43, "pitch": -12.0}),
    "celestial-dual": (6000, {"eye": (5264.5, 220.5, 4350.5), "yaw": 180.0, "pitch": 19.9}),
    "celestial-unload": (6000, {"eye": (4912.5, 190.5, 4096.5), "yaw": -90.0, "pitch": 16.6}),
    "celestial-return": (6000, {"eye": (5264.5, 220.5, 4350.5), "yaw": 180.0, "pitch": 19.9}),
}
CELESTIAL_STRESS_VIEWS = tuple(CELESTIAL_STRESS_SCENES)
DEPTH_OCULUS_VIEWS = tuple("compat-" + name for name in DEPTH_SCENES)
COMPOSITION_ROUTES = (COMPOSITION_VIEWS, COMPOSITION_ENHANCED, UNIVERSE_VIEWS, DEPTH_VIEWS, CELESTIAL_STRESS_VIEWS)
COMPATIBILITY_ROUTES = (FABULOUS_VIEWS, OCULUS_VIEWS, UNIVERSE_OCULUS_VIEWS, DEPTH_OCULUS_VIEWS)
RESOLUTION_INTERIOR_CAMERA = {"eye": (5127.5, 132.62, 4101.5), "yaw": 125.538, "pitch": 28.239}
RESOLUTION_PRESSURE_SCENES = {
    "resolution-interior": (6000, RESOLUTION_INTERIOR_CAMERA),
    "resolution-interior-hdr": (6000, RESOLUTION_INTERIOR_CAMERA),
    "resolution-recovery": (6000, {**COMPOSITION_FRONT, "pitch": -88}),
}
RESOLUTION_PRESSURE_VIEWS = tuple(RESOLUTION_PRESSURE_SCENES)
CATEGORY_CAPTURE_CAMERA = {"eye": (5260.5, 146.5, 4122.5), "yaw": 158.9625, "pitch": 32.1376}
CATEGORY_RELAY_CAMERA = {"eye": (5118.5, 172, 4110.5), "yaw": -175.9144, "pitch": 31.1991}
CATEGORY_TARGETS = {
    "ring": (MECHANICAL_CAMERA, "ringDetail", {}),
    "matter": (CATEGORY_CAPTURE_CAMERA, "matterFlowDetail", {}),
    "data": (CATEGORY_RELAY_CAMERA, "dataFlowDetail", {}),
    "particles": (CATEGORY_CAPTURE_CAMERA, "particleBudget", {"matterFlowDetail": 0}),
}
CATEGORY_TARGET_CASES = {
    f"category-{label}-{tier}": (camera, {**fixed, axis: detail})
    for label, (camera, axis, fixed) in CATEGORY_TARGETS.items() for tier, detail in (("fine", 0), ("coarse", 4))
}
CATEGORY_TARGET_VIEWS = tuple(CATEGORY_TARGET_CASES)
HDR_PASSES = ("Chaos.Hdr.Composite", "Chaos.Hdr.Bloom")
POCKET_FALLBACK_PASSES = ("Chaos.PocketUniverse.Composite", "Chaos.Microcosm.Boundary")
AFTER_SHADER_PACK = "Chaos.AfterShaderPackComposite"
ORBIT_FRAME_MARK = "Chaos.Engineering.OrbitFrame."
WORLD_RESOLVE = "Chaos.WorldResolve"
POCKET_SNAPSHOT = "Chaos.PocketUniverse.SceneSnapshot"
COMMANDED_POSES = {
    **dict.fromkeys(("front-day", "front-night", *RELOAD_VIEWS), FRONT_POSE),
    **dict.fromkeys(FOREGROUND_VIEWS, FOREGROUND_POSE),
    "interior": (7, 3, 5, 125.538, 28.239),
    "far": (152, 98, 152, 135, 24.865),
    "controller": (2.5, 38, 0, 90, 23),
    "ring": (67, 35, 36, 111, 40),
    "dyson": (105.5, 4.88, 8.5, 175.9144, 19.6077),
    "dyson-shell": (120.5, -15.72, 15, 116.0754, -54.7356),
}
GALAXY_DRAW_BREAKDOWN = {"Chaos.Microcosm.ResolvedGalaxies", "Chaos.Microcosm.OtherGalaxies"}
QUALITY_MEASUREMENT_STAGES = {"Chaos." + name for name in (
    "Microcosm.CosmicWeb", "Microcosm.DistantBackground", "Microcosm.SecondaryStars",
    "Microcosm.NebulaVolume", "Microcosm.GalaxyInstances", "Kinetic.Opaque", "Kinetic.Fields",
    "DysonShell", "DysonNodes", "DataNetwork", "MatterNetwork", "MatterCaptureStages",
)}
MARKER = "[CHAOS-ENGINEERING] "
INITIAL_HEAP_OPTIONS = ("-Xms", "-XX:InitialHeapSize=")
MAX_HEAP_OPTIONS = ("-Xmx", "-XX:MaxHeapSize=")
UTC_EPOCH = datetime(1970, 1, 1, tzinfo=timezone.utc)


def performance_route(views):
    return views in (QUALITY_SWEEP_VIEWS, CATEGORY_SWEEP_VIEWS, ADAPTIVE_VIEWS) or (
        bool(views) and views == PERFORMANCE_VIEWS[:len(views)])


def orbit_pose(index):
    theta = ORBIT_START + index * math.tau / ORBIT_SEGMENTS
    dx, dz = ORBIT_RADIUS * math.cos(theta), ORBIT_RADIUS * math.sin(theta)
    return {"eye": (CORE_CENTER[0] + dx, CORE_CENTER[1] + ORBIT_HEIGHT, CORE_CENTER[2] + dz),
            "yaw": math.degrees(math.atan2(dx, -dz)), "pitch": math.degrees(math.atan2(ORBIT_HEIGHT, ORBIT_RADIUS))}


def angle_difference(a, b):
    return abs((a - b + 180) % 360 - 180)


def parse_custom_axes(values):
    geometry, volume, flow, distance = values
    try:
        axes = int(geometry), volume.upper(), int(flow), int(distance)
    except ValueError as error:
        raise ValueError("CUSTOM geometry, flow and distance must be integers") from error
    geometry, volume, flow, distance = axes
    if not (0 <= geometry <= 2 and volume in VOLUME_MODES and 0 <= flow <= 4 and 64 <= distance <= 416):
        raise ValueError("CUSTOM axes require geometry 0-2, a volume preset, flow 0-4 and distance 64-416")
    return dict(zip(CUSTOM_AXIS_DEFAULTS, axes))


def set_toml_section(path, name, settings):
    original = path.read_text(encoding="utf-8")
    old = tomllib.loads(original).get(name, {})
    section = re.search(rf"(?ms)^([ \t]*\[{re.escape(name)}\][^\n]*\n)(.*?)(?=^[ \t]*\[|\Z)", original)
    body = section[2] if section else ""
    for key, value in settings.items():
        encoded = json.dumps(value, allow_nan=False)
        body, count = re.subn(rf"(?m)^([ \t]*{re.escape(key)}[ \t]*=[ \t]*)[^#\n]*?([ \t]*(?:#.*)?)$",
                              lambda match: match[1] + encoded + match[2], body)
        if not count:
            body = body.rstrip() + f"\n{key} = {encoded}\n"
    updated = (original[:section.start(2)] + body + original[section.end(2):]
               if section else original.rstrip() + f"\n\n[{name}]" + body)
    written = tomllib.loads(updated).get(name, {})
    if any(written.get(key) != value for key, value in settings.items()):
        raise ValueError(f"The isolated TOML could not store the requested {name} settings")
    path.write_text(updated, encoding="utf-8")
    original_settings = {**CUSTOM_AXIS_DEFAULTS, **old} if name == "custom" else old
    return [key for key, value in settings.items() if original_settings.get(key) != value]


def sha256(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def configured_heap(args):
    heap = {}
    sizes = {"": 1, "k": 1024, "m": 1024**2, "g": 1024**3, "t": 1024**4}
    for line in args.splitlines():
        token = line.strip().strip('"')
        for kind, prefixes in (("initial", INITIAL_HEAP_OPTIONS), ("max", MAX_HEAP_OPTIONS)):
            prefix = next((prefix for prefix in prefixes if token.startswith(prefix)), None)
            if prefix is None:
                continue
            match = re.fullmatch(r"(\d+)([kmgt]?)", token[len(prefix):], re.IGNORECASE)
            if match:
                heap[kind + "_arg"] = token
                heap[kind + "_bytes"] = int(match[1]) * sizes[match[2].lower()]
    return heap


def launch_args(source, instance, heap_mib=None, size=DEFAULT_SIZE, profile_stride=4):
    lines = source.read_text(encoding="utf-8-sig").splitlines()
    overrides = {
        "--gameDir": instance.as_posix(), "--quickPlaySingleplayer": "OrbitalAccess",
        "--width": str(size[0]), "--height": str(size[1]), "--accessToken": "0",
        "--clientId": "0", "--xuid": "0", "--userType": "legacy",
        "--username": "OrbitalQA", "--uuid": "00000000000000000000000000000001",
    }
    for key, value in overrides.items():
        index = next((i for i, line in enumerate(lines) if line.strip('"') == key), None)
        if index is None:
            lines.extend((key, json.dumps(value, ensure_ascii=False)))
        else:
            lines[index + 1] = json.dumps(value, ensure_ascii=False)

    owned = ("-Dgt_shanhai.starLifter.profile", "-Dgt_shanhai.stellar.fixedExposure",
             "-Dgt_shanhai.chaosEngineering.", "-Djava.io.tmpdir=", "-Xlog:gc", "-Xlog:safepoint")
    lines = [line for line in lines if not line.lstrip('"').startswith(owned)]
    settings = [
        f"-Djava.io.tmpdir={(instance / 'runtime-tmp').as_posix()}",
        "-Dgt_shanhai.starLifter.profile=shdt.csv",
        "-Dgt_shanhai.starLifter.profileScene=engineering",
        f"-Dgt_shanhai.starLifter.profileStride={profile_stride}",
        "-Xlog:gc,safepoint:file=gc-safepoint.log:time,uptime,tags",
    ]
    if heap_mib is not None:
        initial = configured_heap("\n".join(lines)).get("initial_bytes", 0)
        if heap_mib * 1024**2 < initial:
            raise ValueError(f"--heap-mib is smaller than the template's initial heap ({initial} bytes)")
        lines = [line for line in lines if not line.strip().strip('"').startswith(MAX_HEAP_OPTIONS)]
        settings.append(f"-Xmx{heap_mib}m")
    return "\n".join([*(json.dumps(setting, ensure_ascii=False) for setting in settings), *lines]) + "\n"


def set_options(path, values):
    original = path.read_text(encoding="utf-8")
    lines = [line for line in original.splitlines() if line.partition(":")[0] not in values]
    lines.extend(f"{key}:{value}" for key, value in values.items())
    path.write_text("\n".join(lines) + "\n", encoding="utf-8")


def validate_shaderpack(path):
    with zipfile.ZipFile(path) as pack:
        if not any("shaders" in name.split("/") and name.endswith((".fsh", ".vsh")) for name in pack.namelist()):
            raise ValueError(f"Missing shader programs in the local pack: {path}")
        invalid = pack.testzip()
        if invalid:
            raise ValueError(f"Invalid shader pack member: {invalid}")


def stage_oculus_config(instance, shaderpack):
    path = instance / "config/oculus.properties"
    original = path.read_text(encoding="latin-1") if path.is_file() else ""
    lines = [line for line in original.splitlines()
             if not re.match(r"^[ \t]*(enableShaders|shaderPack)(?:[ \t:=]|$)", line)]
    lines.append(f"enableShaders={'true' if shaderpack else 'false'}")
    installed = None
    if shaderpack:
        target = instance / "shaderpacks" / shaderpack.name
        target.parent.mkdir(exist_ok=True)
        shutil.copy2(shaderpack, target)
        digest = sha256(target)
        if digest != sha256(shaderpack):
            raise RuntimeError("Copied Oculus pack did not match the local archive")
        encoded = json.dumps(shaderpack.name, ensure_ascii=True)[1:-1].replace(" ", "\\ ")
        lines.append(f"shaderPack={encoded}")
        installed = {"source": str(shaderpack), "name": target.name, "sha256": digest, "bytes": target.stat().st_size}
    path.write_text("\n".join(lines) + "\n", encoding="latin-1")
    return installed


def distribution(values, unit=""):
    ordered = sorted(values)
    return {"samples": len(ordered), f"mean{unit}": fmean(ordered), **{
        f"p{p}{unit}": ordered[math.ceil(p * len(ordered) / 100) - 1] for p in (50, 95, 99)
    }}


def frame_rate(intervals):
    slowest = sorted(intervals, reverse=True)[:math.ceil(len(intervals) / 100)]
    slow_mean = fmean(slowest)
    return {**distribution(intervals, "_ms"), "mean_fps": 1000 / fmean(intervals),
            "slowest_one_percent_ms": slow_mean, "one_percent_low_fps": 1000 / slow_mean}


def camera_observed(capture):
    position = capture.get("camera")
    return isinstance(position, list) and len(position) == 3 and all(
        isinstance(value, (int, float)) and math.isfinite(value) for value in position
    )


def read_screenshot(instance, name, capture, errors):
    path = instance / "screenshots" / f"chaos-engineering-{name}.png"
    if not path.is_file():
        errors.append(f"Missing screenshot: {name}")
        return
    with path.open("rb") as png:
        header = png.read(24)
    if len(header) != 24 or not header.startswith(b"\x89PNG\r\n\x1a\n"):
        errors.append(f"Invalid screenshot: {name}")
        return
    capture["png_size"] = list(struct.unpack(">II", header[16:24]))
    capture["png_sha256"] = sha256(path)
    if capture["png_size"] != [capture.get("width"), capture.get("height")]:
        errors.append(f"Screenshot has no matching framebuffer receipt: {name}")


def verify_crossing(instance, crossing_frames, errors):
    directions = []
    seeds = set()
    previous_inside = None
    for index, frame in sorted(crossing_frames.items()):
        name = f"crossing-{index:03d}"
        read_screenshot(instance, name, frame, errors)
        path_index = min(index, CROSSING_FRAME_COUNT - 1 - index)
        z = 32 - path_index * 0.235
        expected = (CORE_CENTER[0] + z * 0.39, 133.62, CORE_CENTER[2] + z)
        tag = frame.get("telemetry", {})
        seeds.add(tag.get("seed"))
        if (frame.get("path_index") != path_index or not tag.get("formed") or not tag.get("computing")
                or tag.get("state") != "limit" or tag.get("load") != 100):
            errors.append(f"Invalid orbital workload or route index: {name}")
        if not camera_observed(frame) or any(abs(actual - planned) >= 0.04
                                             for actual, planned in zip(frame["camera"], expected)):
            errors.append(f"Missing observed camera pose: {name}")
            continue
        if abs(frame.get("yaw", 0) - 158.694) >= 0.1 or abs(frame.get("pitch", 0) - 7) >= 0.1:
            errors.append(f"Invalid observed camera angles: {name}")
        inside = math.dist(frame["camera"], CORE_CENTER) < SOURCE_RADIUS
        frame["inside_source_radius"] = inside
        if previous_inside is not None and inside != previous_inside:
            directions.append({"index": index, "direction": "entering" if inside else "exiting"})
        previous_inside = inside
    missing = sorted(set(range(CROSSING_FRAME_COUNT)) - crossing_frames.keys())
    if missing:
        errors.append(f"Missing crossing frame receipts: {len(missing)} of {CROSSING_FRAME_COUNT}")
    elif (len(seeds) != 1 or None in seeds or [record["direction"] for record in directions] != ["entering", "exiting"]):
        errors.append("The observed round trip did not enter and exit the same orbital seed")
    return {"expected_frames": CROSSING_FRAME_COUNT, "frames": crossing_frames,
            "missing_frames": missing, "observed_boundary_crossings": directions}


def verify_mechanical(instance, frames, errors):
    result = {"frames": frames, "drive_stage": 6, "outer_rotor_ratio": COMPUTATION_OUTER_RATIO,
              "commanded_camera": MECHANICAL_CAMERA}
    times = []
    seeds = set()
    drive_samples = {"server_drive": [], "client_drive": []}
    for expected, (index, frame) in enumerate(sorted(frames.items())):
        name = f"mechanical-{index:03d}"
        read_screenshot(instance, name, frame, errors)
        tag = frame.get("telemetry", {})
        seeds.add(tag.get("seed"))
        if (index != expected or not tag.get("formed") or not tag.get("computing") or tag.get("state") != "limit"
                or tag.get("load") != 100 or not (int(tag.get("ring_mask") or 0) & 2)):
            errors.append(f"Invalid mechanical frame index or workload: {name}")
        if (frame.get("energy_fields") is not False or frame.get("kinetic_assemblies") is not True
                or frame.get("reduced_motion") is not False or frame.get("hdr") is not False or frame.get("bloom") is not False
                or frame.get("mechanical_view") != "NORMAL"):
            errors.append(f"Invalid isolated mechanical render settings: {name}")
        if (not camera_observed(frame) or any(abs(a - b) >= 0.04 for a, b in zip(frame["camera"], MECHANICAL_EYE))
                or abs(frame.get("yaw", 0) - MECHANICAL_CAMERA["yaw"]) >= 0.1
                or abs(frame.get("pitch", 0) - MECHANICAL_CAMERA["pitch"]) >= 0.1):
            errors.append(f"Missing fixed mechanical camera receipt: {name}")
        time = frame.get("captured_ms")
        if isinstance(time, (int, float)) and math.isfinite(time):
            times.append(time)
        for side, samples in drive_samples.items():
            drive = frame.get(side, {})
            try:
                tick, phase, turns, rpm = (drive[key] for key in ("game_tick", "phase_turns", "rotor_turns", "rpm"))
                if (not all(math.isfinite(value) for value in (tick, phase, turns, rpm))
                        or abs(turns - phase * COMPUTATION_OUTER_RATIO) > 1e-9
                        or abs(rpm - 1.35) >= 0.02 or drive["state"] != "HIGH_LOAD"):
                    raise ValueError
                samples.append((tick, turns))
            except (KeyError, TypeError, ValueError):
                errors.append(f"Invalid {side} motion receipt: {name}")

    if len(seeds) != 1 or None in seeds:
        errors.append("Mechanical frames must share an orbital seed")
    if len(times) != len(frames) or len(times) < 2 or any(a >= b for a, b in zip(times, times[1:])):
        errors.append("Mechanical image capture timestamps are incomplete or out of order")
    else:
        elapsed = (times[-1] - times[0]) / 1000
        result.update({"elapsed_seconds": elapsed, "mean_capture_fps": (len(times) - 1) / elapsed})
    for side, samples in drive_samples.items():
        if len(samples) != len(frames) or len(samples) < 2 or any(
                a[0] > b[0] or a[1] > b[1] for a, b in zip(samples, samples[1:])):
            errors.append(f"{side} mechanical phase receipts are incomplete or out of order")
            continue
        turns = samples[-1][1] - samples[0][1]
        result[side] = {"observed_turns": turns, "elapsed_game_seconds": (samples[-1][0] - samples[0][0]) / 20}
        if turns < 1:
            errors.append(f"{side} outer rotor did not complete one revolution")
    if 0 in frames:
        result["first_image"] = "screenshots/chaos-engineering-mechanical-000.png"
    return result


def verify_dyson_capture(name, capture, errors):
    expected = DYSON_CAMERAS[name]
    capture["commanded_camera"] = expected
    if (not camera_observed(capture) or any(abs(a - b) >= 0.04 for a, b in zip(capture["camera"], expected["eye"]))
            or abs(capture.get("yaw", 0) - expected["yaw"]) >= 0.1
            or abs(capture.get("pitch", 0) - expected["pitch"]) >= 0.1):
        errors.append(f"Missing matched Dyson camera receipt: {name}")
    if (capture.get("energy_fields") is not expected["energy_fields"] or capture.get("kinetic_assemblies") is not True
            or capture.get("hdr") is not False or capture.get("bloom") is not False or capture.get("mechanical_view") != "NORMAL"):
        errors.append(f"Invalid Dyson LDR render settings: {name}")
    tag = capture.get("telemetry", {})
    client = capture.get("client_dyson", {})
    if (not tag.get("formed") or tag.get("state") != "limit" or tag.get("load") != 100
            or tag.get("dyson_available") != 0xffffff or tag.get("dyson_active") != 0xffffff or tag.get("dyson_delivered") != 24
            or client.get("active_shell_mask") != 0xffffff or client.get("receiving_node_mask") != 0xff):
        errors.append(f"Missing full Dyson power receipt from server or client: {name}")


def verify_flow(instance, frames, errors):
    result = {"frames": frames, "commanded_camera": FLOW_CAMERA, "minimum_game_ticks": FLOW_TICKS}
    samples = []
    seeds = set()
    for expected_index, (index, frame) in enumerate(sorted(frames.items())):
        name = f"flow-{index:03d}"
        read_screenshot(instance, name, frame, errors)
        if index != expected_index:
            errors.append(f"Missing preceding flow frame: {name}")
        if (not camera_observed(frame)
                or any(abs(a - b) >= 0.04 for a, b in zip(frame["camera"], FLOW_CAMERA["eye"]))
                or abs(frame.get("yaw", 0) - FLOW_CAMERA["yaw"]) >= 0.1
                or abs(frame.get("pitch", 0) - FLOW_CAMERA["pitch"]) >= 0.1):
            errors.append(f"Invalid fixed flow camera: {name}")
        if (frame.get("energy_fields") is not True or frame.get("kinetic_assemblies") is not True
                or frame.get("reduced_motion") is not False or frame.get("hdr") is not False or frame.get("bloom") is not False
                or frame.get("mechanical_view") != "NORMAL"):
            errors.append(f"Invalid flow LDR render settings: {name}")
        tag = frame.get("telemetry", {})
        client = frame.get("client_flow", {})
        seeds.add(tag.get("seed"))
        if (not tag.get("formed") or not tag.get("computing") or not tag.get("energized")
                or tag.get("state") != "limit" or tag.get("load") != 100 or tag.get("pending", 0) <= 0
                or any((int(side.get("capture_working_mask") or 0) & 1) == 0
                       or (int(side.get("ring_mask") or 0) & 2) == 0 for side in (tag, client))):
            errors.append(f"Flow frame lacks the operating capture and computation receipt: {name}")
        sample = tuple(frame.get(key) for key in ("captured_ms", "server_game_tick", "client_game_tick"))
        sample += (tag.get("completed"),)
        if all(isinstance(value, (int, float)) and math.isfinite(value) for value in sample):
            samples.append(sample)
        else:
            errors.append(f"Missing clock or completion receipt: {name}")
    if len(seeds) != 1 or None in seeds:
        errors.append("Flow frames must share one orbital seed")
    if len(samples) != len(frames) or len(samples) < 2 or any(
            first[0] >= second[0] or any(a > b for a, b in zip(first[1:], second[1:]))
            for first, second in zip(samples, samples[1:])):
        errors.append("Flow clocks and computation receipts are incomplete or out of order")
        return result
    elapsed_ms, server_ticks, client_ticks, completed = (b - a for a, b in zip(samples[0], samples[-1]))
    result.update({"elapsed_seconds": elapsed_ms / 1000, "mean_capture_fps": (len(samples) - 1) * 1000 / elapsed_ms,
                   "server_game_ticks": server_ticks, "client_game_ticks": client_ticks,
                   "server_game_seconds": server_ticks / 20, "client_game_seconds": client_ticks / 20,
                   "completed_during_capture": completed, "last_paths": frames[max(frames)]["telemetry"].get("last_paths")})
    if min(server_ticks, client_ticks) < FLOW_TICKS:
        errors.append("Flow did not capture 480 continuous game ticks on both server and client")
    if completed <= 0:
        errors.append("Flow did not record a new computation receipt")
    return result


def verify_composition_shot(name, capture, passes, seed, errors):
    base = name.removesuffix("-enhanced")
    enhanced = name != base
    scenes = {**COMPOSITION_SCENES, **UNIVERSE_SCENES, **DEPTH_SCENES, **CELESTIAL_STRESS_SCENES}
    day_time, camera = (6000, orbit_pose(0)) if base == ORBIT_COMPARISON[0] else scenes[base]
    capture["commanded_camera"] = camera
    capture["commanded_day_time"] = day_time
    capture["gpu_draw_frames"] = {stage: sorted(passes.get(stage, ())) for stage in HDR_PASSES}
    hdr_frames, bloom_frames = capture["gpu_draw_frames"].values()
    paired_frames = set(hdr_frames).intersection(bloom_frames)
    capture["latest_paired_gpu_frame"] = max(paired_frames, default=None)
    issues = []
    if (not camera_observed(capture) or any(abs(a - b) >= .04 for a, b in zip(capture["camera"], camera["eye"]))
            or angle_difference(capture.get("yaw", 0), camera["yaw"]) >= .1
            or abs(capture.get("pitch", 0) - camera["pitch"]) >= .1):
        issues.append("missing matched camera")
    telemetry = capture.get("telemetry", {})
    if not (telemetry.get("formed") and telemetry.get("computing") and telemetry.get("energized")
            and telemetry.get("state") == "limit" and telemetry.get("load") == 100
            and seed and telemetry.get("seed") == seed):
        issues.append("missing full-load operating receipt")
    if telemetry.get("time", -1) % 24000 != day_time or capture.get("world_time") != day_time:
        issues.append("server or client time does not match")
    if (capture.get("fov") != 70 or capture.get("gui_scale") != 2
            or capture.get("gamma") != 1 or capture.get("quality") != "MEDIUM" or capture.get("graphics") != "fancy"
            or capture.get("energy_fields") is not camera.get("energy_fields", True) or capture.get("kinetic_assemblies") is not True
            or capture.get("mechanical_view") != "NORMAL"):
        issues.append("missing matching viewport, exposure or render settings")
    shader_pack = capture.get("shader_pack", {})
    if any(shader_pack.get(key) is not False for key in ("active", "enabled", "probe_failed")):
        issues.append("native shader pipeline was not confirmed")
    if capture.get("hdr") is not enhanced or capture.get("bloom") is not enhanced:
        issues.append("HDR/Bloom configuration did not match the shot")
    if enhanced and not paired_frames:
        issues.append("no frame with measured HDR composite and Bloom draws")
    elif not enhanced and any(capture["gpu_draw_frames"].values()):
        issues.append("an HDR/Bloom draw was measured in the LDR window")
    capture["hdr_bloom_status"] = "unverified" if issues else ("verified" if enhanced else "disabled")
    if issues:
        capture["composition_issues"] = issues
        if not enhanced:
            errors.extend(f"{name}: {issue}" for issue in issues)


def verify_composition(result, views, passes):
    seed = result.get("formed", {}).get("telemetry", {}).get("seed")
    for name in views:
        capture = result["captures"].setdefault(name, {})
        verify_composition_shot(name, capture, passes.get(name, {}), seed, result["errors"])
    basic = [name for name in views if not name.endswith("-enhanced")]
    enhanced = [name for name in views if name.endswith("-enhanced")]
    result["composition"] = {
        "ldr_verified": all(result["captures"][name]["hdr_bloom_status"] == "disabled" for name in basic),
        "enhanced_requested": bool(enhanced),
        "enhanced_verified": (all(result["captures"][name]["hdr_bloom_status"] == "verified"
                                  for name in enhanced) if enhanced else None),
    }


def verify_orbit(instance, frames, result, orbit_hdr, expected_pack=None):
    errors = result["errors"]
    summary = {"frames": frames, "center": CORE_CENTER, "radius": ORBIT_RADIUS,
               "eye_height_above_center": ORBIT_HEIGHT, "expected_frames": ORBIT_SEGMENTS + 1,
               "hdr_bloom": {"requested": orbit_hdr, "verified": False}}
    angles, timestamps = [], []
    requested_compat = {"mode": "oculus", "shaderpack": expected_pack}
    if expected_pack:
        summary["compatibility"] = {"mode": "oculus", "requested_pack": expected_pack, "verified": False}
        start = result.get("compatibility_start", {}).get("orbit", {})
        if not oculus_orbit_settings(start, expected_pack):
            errors.append("The orbital flight did not start with the requested active Oculus pack in LDR")
    seed = result.get("formed", {}).get("telemetry", {}).get("seed")
    clocks = {"server": [], "client": []}
    for index, frame in sorted(frames.items()):
        name = f"orbit-{index:03d}"
        read_screenshot(instance, name, frame, errors)
        camera = orbit_pose(index)
        if (not camera_observed(frame) or any(abs(a - b) >= .04 for a, b in zip(frame["camera"], camera["eye"]))
                or angle_difference(frame.get("yaw", 0), camera["yaw"]) >= .1
                or abs(frame.get("pitch", 0) - camera["pitch"]) >= .1):
            errors.append(f"Missing observed orbital flight pose: {name}")
        else:
            x, _, z = frame["camera"]
            angles.append(math.degrees(math.atan2(z - CORE_CENTER[2], x - CORE_CENTER[0])) % 360)
        server, client = frame.get("telemetry", {}), frame.get("client_orbit", {})
        if (not seed or server.get("seed") != seed or client.get("seed") != seed
                or not server.get("formed") or not server.get("computing") or not server.get("energized")
                or any(side.get("state") != "limit" or side.get("load") != 100
                       or not side.get("capture_working_mask") or side.get("dyson_active") != 0xffffff
                       for side in (server, client))):
            errors.append(f"Missing common seed and full-load orbital receipt: {name}")
        if (frame.get("fov") != 70 or frame.get("gamma") != 1
                or frame.get("quality") != "MEDIUM" or frame.get("world_time") != 6000
                or frame.get("energy_fields") is not True or frame.get("kinetic_assemblies") is not True
                or frame.get("hdr") is not orbit_hdr or frame.get("bloom") is not orbit_hdr
                or frame.get("mechanical_view") != "NORMAL"):
            errors.append(f"Missing requested render settings during orbital flight: {name}")
        if expected_pack:
            if server.get("expected_compatibility") != requested_compat or not oculus_orbit_settings(
                    frame.get("compatibility", {}), expected_pack):
                errors.append(f"Missing active Oculus pack and LDR receipt: {name}")
        elif any(frame.get("shader_pack", {}).get(key) is not False for key in ("enabled", "active", "probe_failed")):
            errors.append(f"Missing requested native render settings during orbital flight: {name}")
        for target, value in ((timestamps, frame.get("captured_ms")), (clocks["server"], frame.get("server_game_tick")),
                              (clocks["client"], client.get("game_tick"))):
            if isinstance(value, (int, float)) and math.isfinite(value):
                target.append(value)

    steps = [(b - a) % 360 for a, b in zip(angles, angles[1:])]
    summary["distinct_bearings"] = len({round(angle, 2) % 360 for angle in angles})
    if (len(frames) != ORBIT_SEGMENTS + 1 or len(steps) != ORBIT_SEGMENTS
            or any(abs(step - 360 / ORBIT_SEGMENTS) > .05 for step in steps)
            or summary["distinct_bearings"] < 120 or abs(sum(steps) - 360) >= .05):
        errors.append("The observed flight did not complete all distinct bearings and close one full turn")
    else:
        summary["observed_degrees"] = sum(steps)
    if len(timestamps) < 2 or len(timestamps) != len(frames) or any(a >= b for a, b in zip(timestamps, timestamps[1:])):
        errors.append("The orbital flight framebuffer timestamps are incomplete or out of order")
    else:
        summary["elapsed_seconds"] = (timestamps[-1] - timestamps[0]) / 1000
    for side, clock in clocks.items():
        if len(clock) != len(frames) or any(a > b for a, b in zip(clock, clock[1:])):
            errors.append(f"Missing or reversed {side} orbital flight game clock")
    window = result["windows"].get("orbit", {})
    if window.get("telemetry", {}).get("completed", 0) <= window.get("completed_before", 0):
        errors.append("No new computation receipts within the orbital flight")
    if expected_pack:
        workload = window.get("telemetry", {})
        if (window.get("expected_compatibility") != requested_compat or workload.get("seed") != seed
                or workload.get("state") != "limit" or workload.get("load") != 100
                or not all(workload.get(key) for key in ("formed", "computing", "energized", "capture_working_mask"))
                or workload.get("dyson_active") != 0xffffff):
            errors.append("Missing common seed, full workload, or requested Oculus pack in the orbital flight window")
    return summary


def oculus_orbit_settings(receipt, pack):
    required = {"pipeline_active": True, "shaders_enabled": True, "mod_loaded": True,
                "shader_transparency": False, "probe_failed": False, "hdr_requested": False, "bloom_requested": False}
    return receipt.get("active_pack") == pack and all(receipt.get(key) is value for key, value in required.items())


def verify_oculus_orbit_passes(result, passes, markers):
    orbit = result["orbit"]
    proof = orbit["compatibility"]
    composite, boundary = (passes.get(stage, {}).get("draw_frames", set()) for stage in POCKET_FALLBACK_PASSES)
    late = passes.get(AFTER_SHADER_PACK, {}).get("sample_frames", set())
    final_frames = composite & boundary & late
    missing = []
    for index, receipt in orbit["frames"].items():
        frame = markers.get(index)
        receipt["final_composite"] = {"shdt_frame": frame, "after_shader_pack": frame in final_frames}
        if frame not in final_frames:
            missing.append(index)
    proof.update(final_composite_frames=len(final_frames),
                 verified_framebuffers=len(orbit["frames"]) - len(missing),
                 missing_framebuffers=missing)
    if missing or not final_frames:
        result["errors"].append(f"No same-frame final Oculus composite proof for {len(missing)} orbital framebuffers")
    if passes.get(POCKET_SNAPSHOT, {}).get("rows"):
        result["errors"].append("The Oculus orbital flight attempted a main-scene pocket snapshot")
    if passes.get(WORLD_RESOLVE, {}).get("draw_frames"):
        result["errors"].append("A world-resolution resolve ran alongside the Oculus orbital flight")
    proof["verified"] = not result["errors"] and orbit["hdr_bloom"]["verified"]


def verify_orbit_passes(result, orbit_draws, timed_draws):
    orbit = result["orbit"]
    proof = orbit["hdr_bloom"]
    proof["world_draw_stages"] = sorted(orbit_draws)
    if not proof["requested"]:
        measured = result["windows"].get("orbit", {}).get("shdt_wall_seconds", 0) > 0
        proof["verified"] = measured and not orbit_draws
        if orbit_draws:
            result["errors"].append("An HDR/Bloom draw was submitted during the LDR flight")
        elif not measured:
            result["errors"].append("No measured SHDT window confirmed the LDR flight")
        return

    # Restrict proof to measured motion, excluding the hold at the initial and closing angles.
    start = orbit["frames"].get(1, {}).get("captured_ms")
    end = orbit["frames"].get(ORBIT_SEGMENTS, {}).get("captured_ms")
    composite, bloom = (timed_draws.get(stage, {}) for stage in HDR_PASSES)
    paired = []
    if all(isinstance(t, (int, float)) and math.isfinite(t) for t in (start, end)):
        start, end = int(start) * 1_000_000, int(end) * 1_000_000
        paired = [frame for frame in sorted(composite.keys() & bloom.keys())
                  if start <= composite[frame] < end and start <= bloom[frame] < end]
    proof["paired_gpu_frames_in_motion"] = paired
    proof["verified"] = bool(paired)
    if not paired:
        result["errors"].append("No frame with measured HDR Composite and Bloom draws during orbital flight motion")


def verify_orbit_comparison(result, passes):
    seed = result.get("formed", {}).get("telemetry", {}).get("seed")
    for name in ORBIT_COMPARISON:
        shot = result["captures"].setdefault(name, {})
        verify_composition_shot(name, shot, passes.get(name, {}), seed, result["errors"])
        if shot.get("client_orbit", {}).get("seed") != seed:
            shot.setdefault("composition_issues", []).append("missing synchronized client orbital seed")
            shot["hdr_bloom_status"] = "unverified"
            if name == ORBIT_COMPARISON[0]:
                result["errors"].append(f"Missing synchronized client seed in {name}")
    ldr, enhanced = (result["captures"][name]["hdr_bloom_status"] for name in ORBIT_COMPARISON)
    result["orbit"]["comparison"] = {"ldr_verified": ldr == "disabled", "enhanced_verified": enhanced == "verified"}


def verify_lifecycle_capture(name, capture, errors):
    capture["commanded_camera"] = MECHANICAL_CAMERA
    if (not camera_observed(capture)
            or any(abs(a - b) >= 0.04 for a, b in zip(capture["camera"], MECHANICAL_CAMERA["eye"]))
            or abs(capture.get("yaw", 0) - MECHANICAL_CAMERA["yaw"]) >= 0.1
            or abs(capture.get("pitch", 0) - MECHANICAL_CAMERA["pitch"]) >= 0.1):
        errors.append(f"Invalid lifecycle camera: {name}")
    if (capture.get("energy_fields") is not False or capture.get("kinetic_assemblies") is not True
            or capture.get("hdr") is not False or capture.get("bloom") is not False or capture.get("reduced_motion") is not False):
        errors.append(f"Invalid lifecycle render settings: {name}")
    for side, state in (("server", capture.get("telemetry", {})), ("client", capture.get("client_lifecycle", {}))):
        drive = capture.get(side + "_drive", {})
        rpm = drive.get("rpm", 0)
        if name == "lifecycle-idle":
            matched = (state.get("state") == "dormant" and state.get("pending") == 0
                       and drive.get("rpm") == 0 and drive.get("inner_rpm") == 0 and drive.get("latch") == 0
                       and drive.get("state") in ("LOCKED", "PARKED"))
        elif name == "lifecycle-accelerating":
            matched = (not state.get("computing") and state.get("pending") == 0 and state.get("energized")
                       and state.get("stage", 0) >= 6 and state.get("dyson_active") == 0xffffff and 0 < rpm < 1
                       and drive.get("state") in ("STARTING", "ACCELERATING", "SYNCHRONIZING"))
        else:
            matched = (state.get("computing") and state.get("state") == "limit" and state.get("load") == 100
                       and state.get("pending", 0) > 0 and rpm > 0)
        if not matched:
            errors.append(f"Missing {side} phase and RPM receipt: {name}")


def restart_milestone(interval, state, drive):
    name = state.get("state")
    rpm = drive["rpm"]
    mode = drive.get("state")
    latch = drive["latch"]
    powered = state.get("energized") is True
    computing = state.get("computing") is True
    operating = name == "limit" and powered and computing and state.get("load") == 100
    if interval == "before" and operating and mode == "HIGH_LOAD" and abs(rpm - 1.35) < .02 and latch == 1:
        return "running"
    if interval == "stopping" and not powered and not computing:
        if mode == "BRAKING" and rpm > 0:
            if name == "shutdown":
                return "power_off"
            if name == "dormant":
                return "braking"
        if name == "dormant" and mode == "LOCKED" and rpm == drive["inner_rpm"] == latch == 0 and state.get("pending", 0) > 0:
            return "locked"
    if interval == "restarting":
        if powered and not computing and state.get("stage", 0) >= 6 and 0 < rpm < 1 and latch > 0:
            if mode in ("STARTING", "ACCELERATING", "SYNCHRONIZING"):
                return "accelerating"
        if operating and rpm > 0 and latch == 1:
            return "resumed"
    return None


def verify_restart(instance, frames, actions, errors):
    milestones = {}
    result = {"frames": frames, "actions": actions, "milestones": milestones, "commanded_camera": MECHANICAL_CAMERA}
    timestamps = []
    seeds = set()
    clocks = {"server_drive": [], "client_drive": []}
    for expected, (index, frame) in enumerate(sorted(frames.items())):
        name = f"restart-{index:03d}"
        read_screenshot(instance, name, frame, errors)
        telemetry = frame.get("telemetry", {})
        seeds.add(telemetry.get("seed"))
        if index != expected or not telemetry.get("formed") or not (int(telemetry.get("ring_mask") or 0) & 2):
            errors.append(f"Invalid restart frame index or formed ring: {name}")
        if (not camera_observed(frame) or any(abs(a - b) >= .04 for a, b in zip(frame["camera"], MECHANICAL_EYE))
                or abs(frame.get("yaw", 0) - MECHANICAL_CAMERA["yaw"]) >= .1
                or abs(frame.get("pitch", 0) - MECHANICAL_CAMERA["pitch"]) >= .1):
            errors.append(f"Missing fixed restart camera: {name}")
        if (frame.get("energy_fields") is not False or frame.get("kinetic_assemblies") is not True
                or frame.get("reduced_motion") is not False or frame.get("hdr") is not False or frame.get("bloom") is not False
                or frame.get("mechanical_view") != "NORMAL"):
            errors.append(f"Invalid restart render settings: {name}")
        timestamp = frame.get("captured_ms")
        if isinstance(timestamp, (int, float)) and math.isfinite(timestamp):
            timestamps.append(timestamp)
        labels = []
        for side, state in (("server_drive", telemetry), ("client_drive", frame.get("client_lifecycle", {}))):
            drive = frame.get(side, {})
            try:
                tick, rpm, inner, latch = (drive[key] for key in ("game_tick", "rpm", "inner_rpm", "latch"))
                if not all(math.isfinite(value) for value in (tick, rpm, inner, latch)) or not 0 <= latch <= 1:
                    raise ValueError
                clocks[side].append(tick)
                labels.append(restart_milestone(frame.get("interval"), state, drive))
            except (KeyError, TypeError, ValueError):
                errors.append(f"Invalid {side} restart motion receipt: {name}")
        if len(labels) == 2 and labels[0] is not None and labels[0] == labels[1]:
            milestones.setdefault(labels[0], index)
    if len(seeds) != 1 or None in seeds:
        errors.append("Restart frames must share one formed orbital seed")
    if len(timestamps) != len(frames) or len(timestamps) < 2 or any(a >= b for a, b in zip(timestamps, timestamps[1:])):
        errors.append("Restart framebuffer timestamps are incomplete or out of order")
    else:
        elapsed = (timestamps[-1] - timestamps[0]) / 1000
        result.update(elapsed_seconds=elapsed, mean_capture_fps=(len(timestamps) - 1) / elapsed)
    for side, ticks in clocks.items():
        if any(a > b for a, b in zip(ticks, ticks[1:])):
            errors.append(f"{side} restart game clock ran backwards")

    expected_milestones = ("running", "power_off", "braking", "locked", "accelerating", "resumed")
    if tuple(milestones) != expected_milestones:
        errors.append(f"No complete paired restart timeline. Observed: {', '.join(milestones)}")
        return result
    running, off, braking, locked, accelerating, resumed = (frames[milestones[key]] for key in expected_milestones)
    if any(braking[side]["rpm"] >= off[side]["rpm"] for side in clocks):
        errors.append("Restart receipts do not show both sides slowing after power-off")
    result["completed_after_restart"] = resumed["telemetry"]["completed"] - locked["telemetry"]["completed"]
    if result["completed_after_restart"] <= 0:
        errors.append("Restart did not produce a new computation receipt")
    if [action.get("action") for action in actions] != ["stop", "start"]:
        errors.append("Missing actual controller stop and start actions")
    elif not (running["server_drive"]["game_tick"] <= actions[0]["game_tick"] <= off["server_drive"]["game_tick"]
              and locked["server_drive"]["game_tick"] <= actions[1]["game_tick"] <= accelerating["server_drive"]["game_tick"]
              and actions[1]["completed"] == locked["telemetry"]["completed"]):
        errors.append("Controller actions do not bracket the observed shutdown and restart")
    return result


def gpu_memory_windows(path, pid, intervals):
    counters = {"dedicated_bytes": [], "shared_bytes": []}
    with path.open(encoding="utf-8-sig", newline="") as stream:
        reader = csv.reader(stream)
        header = next(reader, [])
        if not header:
            return {}
        bias = re.search(r"\((-?\d+)\)$", header[0])
        if bias is None:
            return {}
        zone = timezone(timedelta(minutes=-int(bias[1])))
        for index, name in enumerate(header[1:], start=1):
            match = re.search(rf"\\GPU Process Memory\(pid_{pid}_[^)]*\)\\(Dedicated|Shared) Usage$",
                              name, re.IGNORECASE)
            if match:
                counters[f"{match[1].lower()}_bytes"].append(index)
        windows = {name: {kind: [] for kind in counters} for _, _, name in intervals}
        for row in reader:
            if len(row) != len(header):
                continue
            try:
                time = datetime.strptime(row[0], "%m/%d/%Y %H:%M:%S.%f").replace(tzinfo=zone)
            except ValueError:
                continue
            epoch_ns = epoch_nanoseconds(time)
            name = next((view for start, end, view in intervals if start <= epoch_ns < end), None)
            if name is None:
                continue
            for kind, indexes in counters.items():
                if indexes and all(row[index].isdigit() for index in indexes):
                    windows[name][kind].append(sum(int(row[index]) for index in indexes))
    return {
        name: {"pid": pid, **{
            kind: {**distribution(values), "max": max(values)} for kind, values in counters.items() if values
        }}
        for name, counters in windows.items() if any(counters.values())
    }


def epoch_nanoseconds(time):
    elapsed = time - UTC_EPOCH
    return ((elapsed.days * 86400 + elapsed.seconds) * 1_000_000 + elapsed.microseconds) * 1000


def java_pause_windows(path, intervals):
    events = {name: {"gc_pause": [], "full_gc": [], "safepoint": []} for _, _, name in intervals}
    first = last = None
    entry = re.compile(r"^\[([^\]]+)]\[[^\]]+]\[(gc|safepoint)[ \t]*]\s+(.*)$")
    with path.open(encoding="utf-8", errors="replace") as log:
        for line in log:
            match = entry.match(line)
            if not match:
                continue
            when, tag, message = match.groups()
            try:
                at = epoch_nanoseconds(datetime.fromisoformat(when))
            except (ValueError, TypeError):
                continue
            if first is None:
                first = at
            last = at
            name = next((view for start, end, view in intervals if start <= at < end), None)
            if name is None:
                continue
            if tag == "gc" and re.match(r"GC\(\d+\) Pause ", message):
                duration = re.search(r" ([\d.]+)ms$", message)
                if duration:
                    pause = float(duration[1])
                    events[name]["gc_pause"].append(pause)
                    if re.match(r"GC\(\d+\) Pause Full\b", message):
                        events[name]["full_gc"].append(pause)
            elif tag == "safepoint":
                duration = re.search(r"\bTotal: (\d+) ns$", message)
                if duration:
                    events[name][tag].append(int(duration[1]) / 1_000_000)
    windows = {}
    for start, end, name in intervals:
        complete_span = first is not None and first <= start < end <= last
        if complete_span or any(events[name].values()):
            sample = {"log_span_covers_window": complete_span, "assignment": "log event timestamp inside SHDT markers"}
            for kind, pauses in events[name].items():
                if pauses:
                    sample[kind] = {**distribution(pauses, "_ms"), "total_ms": sum(pauses), "max_ms": max(pauses)}
                elif complete_span:
                    sample[kind] = {"samples": 0}
            windows[name] = sample
    return windows


def verify_performance_shot(name, capture, errors):
    camera = COMPOSITION_FRONT
    capture["commanded_camera"] = camera
    if (not camera_observed(capture) or any(abs(a - b) >= .04 for a, b in zip(capture["camera"], camera["eye"]))
            or abs(capture.get("yaw", 0) - camera["yaw"]) >= .1 or abs(capture.get("pitch", 0) - camera["pitch"]) >= .1):
        errors.append(f"Missing matched performance camera: {name}")
    frame_cap = ADAPTIVE_FRAME_CAPS.get(name)
    expected_quality = ("ADAPTIVE" if frame_cap else "CUSTOM" if name in CATEGORY_SWEEP_VIEWS
                        else QUALITY_SWEEP_MODES.get(name, "MEDIUM"))
    if capture.get("quality") != expected_quality:
        errors.append(f"Expected {expected_quality}, observed {capture.get('quality')} in {name}")
    if frame_cap and capture.get("window_fps_cap") != frame_cap:
        errors.append(f"Wrong live window FPS cap: {name}")
    if (capture.get("fov") != 70 or capture.get("gui_scale") != 2
            or capture.get("gamma") != 1 or capture.get("graphics") != "fancy"
            or capture.get("fps_cap") != 120 or capture.get("vsync") is not False or capture.get("render_distance") != 21
            or capture.get("simulation_distance") != 5 or capture.get("world_time") != 6000
            or capture.get("hdr") is not False or capture.get("bloom") is not False
            or capture.get("energy_fields") is not True or capture.get("kinetic_assemblies") is not True
            or capture.get("mechanical_view") != "NORMAL"):
        errors.append(f"Missing matched performance render settings: {name}")
    shader_pack = capture.get("shader_pack", {})
    if any(shader_pack.get(key) is not False for key in ("active", "enabled", "probe_failed")):
        errors.append(f"Native performance shader pipeline was not confirmed: {name}")


def verify_performance_windows(result, views, intervals):
    errors = result["errors"]
    seed = result.get("formed", {}).get("telemetry", {}).get("seed")
    if any(a[1] > b[0] for a, b in zip(intervals, intervals[1:])):
        errors.append("Performance SHDT windows overlap or are out of order")
    for name in views:
        window = result["windows"].get(name, {})
        telemetry = window.get("telemetry", {})
        if (not seed or telemetry.get("seed") != seed or not telemetry.get("formed") or not telemetry.get("energized")
                or not telemetry.get("computing") or telemetry.get("state") != "limit" or telemetry.get("load") != 100
                or telemetry.get("time", -1) % 24000 != 6000 or window.get("loaded_samples", 0) <= 0
                or window.get("min_pending", 0) <= 0 or telemetry.get("completed", 0) <= window.get("completed_before", 0)):
            errors.append(f"Missing continuous full-load performance receipt: {name}")
        expected_quality = QUALITY_SWEEP_MODES.get(name)
        if expected_quality:
            ready = result.get("quality_ready", {}).get(name, {})
            captured = result["captures"].get(name, {})
            budget = captured.get("budget", {})
            if (ready.get("quality") != expected_quality or ready.get("budget") != budget
                    or set(budget) != {"geometry_detail", "volume_quality", "flow_detail", "visible_distance"}):
                errors.append(f"Missing matching live quality and budget receipts at both ends of {name}")
        frame_cap = ADAPTIVE_FRAME_CAPS.get(name)
        if frame_cap:
            ready = result.get("quality_ready", {}).get(name, {})
            if ready.get("quality") != "ADAPTIVE" or ready.get("window_fps_cap") != frame_cap:
                errors.append(f"Missing start receipt for the live adaptive FPS cap: {name}")


def verify_category_sweep(result):
    control = result["captures"].get(CATEGORY_CONTROL, {}).get("category_budget", {})
    received = result.get("quality_ready", {})
    errors = result["errors"]
    if set(control) != set(QUALITY_AXES):
        errors.append("The inherited category budget could not be read from the running client")
        return
    for name in CATEGORY_SWEEP_VIEWS:
        expected = {**control, **CATEGORY_SWEEP.get(name, {})}
        active = result["captures"].get(name, {}).get("category_budget")
        if active != expected or received.get(name, {}).get("category_budget") != expected:
            errors.append(f"The runtime category budget did not isolate the requested axis: {name}")


def verify_category_targets(result):
    errors = result["errors"]
    ready = result.get("quality_ready", {})
    defaults = dict.fromkeys(QUALITY_AXES, 2)
    defaults.update(galaxyDensity=0, particleBudget=0, lodBias=0)
    seed = result.get("formed", {}).get("telemetry", {}).get("seed")
    for name, (camera, overrides) in CATEGORY_TARGET_CASES.items():
        capture = result["captures"].get(name, {})
        telemetry = capture.get("telemetry", {})
        capture["commanded_camera"] = camera
        expected = {**defaults, **overrides}
        if (not camera_observed(capture) or math.dist(capture["camera"], camera["eye"]) >= .06
                or angle_difference(capture.get("yaw", 0), camera["yaw"]) >= .1
                or abs(capture.get("pitch", 0) - camera["pitch"]) >= .1 or capture.get("world_time") != 6000
                or capture.get("quality") != "CUSTOM" or capture.get("category_budget") != expected
                or ready.get(name, {}).get("category_budget") != expected or telemetry.get("seed") != seed
                or not telemetry.get("formed") or telemetry.get("state") != "limit" or telemetry.get("load") != 100):
            errors.append(f"Invalid live category camera, settings or workload: {name}")


def verify_compatibility_shot(result, name, passes, expected_pack, fabulous, enhanced, day_time, camera):
    capture = result["captures"].setdefault(name, {})
    capture["commanded_camera"] = camera
    capture["commanded_day_time"] = day_time
    start = result.get("compatibility_start", {}).get(name, {})
    observed = capture.get("compatibility", {})
    telemetry = capture.get("telemetry", {})
    pack = expected_pack or telemetry.get("expected_compatibility", {}).get("shaderpack")
    issues = []
    if (not camera_observed(capture)
            or any(abs(a - b) >= .04 for a, b in zip(capture["camera"], camera["eye"]))
            or angle_difference(capture.get("yaw", 0), camera["yaw"]) >= .1
            or abs(capture.get("pitch", 0) - camera["pitch"]) >= .1):
        issues.append("Fixed framebuffer position was not confirmed")
    if (not telemetry.get("formed") or not telemetry.get("energized") or not telemetry.get("computing")
            or telemetry.get("state") != "limit" or telemetry.get("load") != 100
            or telemetry.get("time", -1) % 24000 != day_time
            or telemetry.get("seed") != result.get("formed", {}).get("telemetry", {}).get("seed")):
        issues.append("The formed machine had no real limit/100 receipt")
    if (capture.get("fov") != 70 or capture.get("gamma") != 1 or capture.get("world_time") != day_time
            or capture.get("quality") != "MEDIUM" or capture.get("energy_fields") is not camera.get("energy_fields", True)
            or capture.get("kinetic_assemblies") is not True
            or capture.get("hdr") is not enhanced or capture.get("bloom") is not enhanced):
        issues.append("Viewport or render settings differ from the request")

    flags = {"shader_transparency": fabulous, "pipeline_active": not fabulous, "shaders_enabled": not fabulous,
             "probe_failed": False, "hdr_requested": enhanced, "bloom_requested": enhanced}
    for edge, settings in (("start", start), ("capture", observed)):
        mismatches = [key for key, value in flags.items() if settings.get(key) is not value]
        if mismatches:
            issues.append(f"Graphics path unconfirmed at {edge}: {', '.join(mismatches)}")
        if not fabulous and (settings.get("mod_loaded") is not True or not pack or settings.get("active_pack") != pack):
            issues.append(f"Active local Oculus shader pack unconfirmed at {edge}")

    composite, boundary = (passes.get(stage, {}).get("draw_frames", set()) for stage in POCKET_FALLBACK_PASSES)
    fallback = sorted(composite & boundary)
    fields = camera.get("energy_fields", True)
    if fields and not fallback:
        issues.append("No frame recorded both the production pocket composite and fallback boundary draws")
    if not fields and (composite or boundary):
        issues.append("A pocket or fallback boundary draw ran in the field-off control")
    after_shader_pack = passes.get(AFTER_SHADER_PACK, {}).get("sample_frames", set())
    if fields and not fabulous and not set(fallback).intersection(after_shader_pack):
        issues.append("The completed shader pack frame received no Chaos composite")
    if fabulous and after_shader_pack:
        issues.append("Fabulous unexpectedly used the shader pack composite stage")
    if passes.get(POCKET_SNAPSHOT, {}).get("rows"):
        issues.append("The production renderer attempted a main-scene pocket snapshot")
    world_hdr = any(passes.get(stage, {}).get("draw_frames") for stage in HDR_PASSES)
    if world_hdr:
        issues.append("World HDR Composite or Bloom submitted a draw in the compatibility window")
    result["errors"].extend(f"{name}: {issue}" for issue in issues)
    return {
        "mode": "fabulous" if fabulous else "oculus", "verified": not issues and not result["errors"],
        "requested_pack": pack, "fallback_draw_frames": fallback,
        "after_shader_pack_frames": len(set(fallback).intersection(after_shader_pack)),
        "stages": {name: {"rows": row["rows"], "draw_frames": len(row["draw_frames"]),
                           "gpu_timed_draw_frames": len(row["gpu_frames"])} for name, row in passes.items()},
        "world_hdr_or_bloom_draw": world_hdr if world_hdr or fallback else None,
        "pocket_inline_bloom": "not independently instrumented",
        "issues": issues,
    }


def verify_compatibility(result, views, passes, expected_pack):
    if views in (UNIVERSE_OCULUS_VIEWS, DEPTH_OCULUS_VIEWS):
        scenes = DEPTH_SCENES if views == DEPTH_OCULUS_VIEWS else UNIVERSE_SCENES
        result["compatibility_views"] = {
            name: verify_compatibility_shot(result, name, passes.get(name, {}), expected_pack, False, False,
                                            *scenes[name.removeprefix("compat-")])
            for name in views
        }
    else:
        name, = views
        result["compatibility"] = verify_compatibility_shot(result, name, passes.get(name, {}), expected_pack,
                                                             views == FABULOUS_VIEWS, True, 6000, COMPOSITION_FRONT)


def verify_framebuffer_size(result, views, size):
    observed = list(result["captures"].items())
    if views in SEQUENCE_ROUTES:
        route = views[0]
        observed.extend((f"{route}-{index:03d}", frame) for index, frame in result[route]["frames"].items())
    for name, capture in observed:
        actual = capture.get("png_size")
        if isinstance(actual, list) and tuple(actual) != tuple(size):
            result["errors"].append(f"{name}: requested framebuffer {size[0]}x{size[1]}, captured {actual[0]}x{actual[1]}")


def summarize(instance, views, size=DEFAULT_SIZE, expected_pack=None, orbit_hdr=False, adaptive_max_pressure=3):
    result = {"captures": {}, "windows": {}, "errors": []}
    errors = result["errors"]
    recorded_frames = {"CROSSING_FRAME": {}, "MECHANICAL_FRAME": {}, "FLOW_FRAME": {}, "RESTART_FRAME": {}, "ORBIT_FRAME": {}}
    restart_actions = []
    performance = performance_route(views)
    oculus_orbit = views in ORBIT_ROUTES and expected_pack is not None
    log_path = instance / "logs/latest.log"
    if log_path.is_file():
        with log_path.open(encoding="utf-8", errors="replace") as log:
            for line in log:
                if performance and "Star Lifter profile:" in line and "capacity reached: true" in line:
                    errors.append("SHDT sample capacity was reached during the Forge performance run")
                _, marker, event = line.partition(MARKER)
                if not marker:
                    continue
                label, _, value = event.strip().partition(" ")
                try:
                    if label == "FAIL":
                        errors.append(value)
                    elif label in ("FORMED", "FEED", "RELOADED", "COMPLETE"):
                        result[label.lower()] = json.loads(value)
                    elif label == "RESTART_ACTION":
                        record = json.loads(value)
                        restart_actions.append({key: record[key] for key in ("action", "game_tick", "completed")})
                    elif label == "QUALITY_READY":
                        record = json.loads(value)
                        result.setdefault("quality_ready", {})[record["name"]] = record
                    elif label == "COMPAT_READY":
                        record = json.loads(value)
                        result.setdefault("compatibility_start", {})[record["name"]] = record["compatibility"]
                    elif label == "WORLD_RESOLUTION":
                        record = json.loads(value)
                        result.setdefault("world_resolution_transitions", {}).setdefault(record["name"], []).append(record)
                    elif label == "WORLD_LIFECYCLE":
                        result["world_lifecycle"] = json.loads(value)
                    elif label in ("CAPTURE", "WINDOW"):
                        record = json.loads(value)
                        result[label.lower() + "s"][record["name"]] = record
                    elif label == "HEAP":
                        record = json.loads(value)
                        result["captures"].setdefault(record["name"], {})["heap_bytes"] = record["heap_bytes"]
                    elif label in recorded_frames:
                        frame = json.loads(value)
                        index = int(frame["index"])
                        frames = recorded_frames[label]
                        maximum = {"CROSSING_FRAME": CROSSING_FRAME_COUNT, "ORBIT_FRAME": ORBIT_SEGMENTS + 1}.get(label, 1000)
                        if not 0 <= index < maximum or index in frames:
                            errors.append(f"Unexpected {label} index: {index}")
                        else:
                            frames[index] = frame
                except (KeyError, TypeError, ValueError):
                    errors.append(f"Incomplete fixture receipt: {label}")
    if "complete" not in result:
        errors.append("Forge route did not produce a completion receipt")

    if views == CROSSING_VIEWS:
        result["crossing"] = verify_crossing(instance, recorded_frames["CROSSING_FRAME"], errors)
    elif views == MECHANICAL_VIEWS:
        result["mechanical"] = verify_mechanical(instance, recorded_frames["MECHANICAL_FRAME"], errors)
    elif views == FLOW_VIEWS:
        result["flow"] = verify_flow(instance, recorded_frames["FLOW_FRAME"], errors)
    elif views == RESTART_VIEWS:
        result["restart"] = verify_restart(instance, recorded_frames["RESTART_FRAME"], restart_actions, errors)
    else:
        still_views = LIFECYCLE_SHOTS if views == LIFECYCLE_VIEWS else views
        if views in ORBIT_ROUTES:
            result["orbit"] = verify_orbit(instance, recorded_frames["ORBIT_FRAME"], result, orbit_hdr, expected_pack)
            still_views = views[1:]
        for name in still_views:
            capture = result["captures"].get(name, {})
            read_screenshot(instance, name, capture, errors)
            if not capture:
                continue
            result["captures"][name] = capture
            observed = camera_observed(capture)
            if not observed:
                capture.pop("camera", None)
            capture["camera_observed"] = observed
            if views == DYSON_VIEWS:
                verify_dyson_capture(name, capture, errors)
                continue
            if views == LIFECYCLE_VIEWS:
                verify_lifecycle_capture(name, capture, errors)
                continue
            if performance:
                verify_performance_shot(name, capture, errors)
                continue
            if views in COMPOSITION_ROUTES or views in (ORBIT_ENHANCED_VIEWS, CATEGORY_TARGET_VIEWS) or views in COMPATIBILITY_ROUTES:
                continue
            if views == RESOLUTION_PRESSURE_VIEWS:
                day, camera = RESOLUTION_PRESSURE_SCENES[name]
                capture["commanded_camera"] = camera
                telemetry = capture.get("telemetry", {})
                enhanced = name.endswith("-hdr")
                if (not observed or math.dist(capture["camera"], camera["eye"]) >= .06
                        or angle_difference(capture.get("yaw", 0), camera["yaw"]) >= .1
                        or abs(capture.get("pitch", 0) - camera["pitch"]) >= .1 or capture.get("world_time") != day
                        or capture.get("hdr") is not enhanced or capture.get("bloom") is not enhanced
                        or not telemetry.get("formed") or telemetry.get("state") != "limit" or telemetry.get("load") != 100):
                    errors.append(f"Missing formed full-load camera receipt: {name}")
                continue
            x, y, z, yaw, pitch = COMMANDED_POSES[name]
            capture["commanded_camera"] = {"core_center": CORE_CENTER,
                                           "nominal_relative_eye": [x, round(y + 1.12, 3), z],
                                           "yaw": yaw, "pitch": pitch}
    if views == LIFECYCLE_VIEWS:
        idle = result["captures"].get("lifecycle-idle", {}).get("telemetry", {})
        computing = result["captures"].get("lifecycle-computing", {}).get("telemetry", {})
        completed = computing.get("completed", 0) - idle.get("completed", 0)
        if completed <= 0 or result.get("complete", {}).get("accepted", 0) <= 0:
            errors.append("Lifecycle fixture produced no new capture-port and computation receipts after the idle shot")
        result["lifecycle"] = {"inherited_pending": result.get("formed", {}).get("telemetry", {}).get("pending"),
                               "completed_after_idle": completed}

    verify_framebuffer_size(result, views, size)
    raw_profile = instance / "shdt.csv.stages.csv"
    if not raw_profile.is_file():
        errors.append("No SHDT stage CSV was flushed by the client")
        if views in COMPOSITION_ROUTES:
            verify_composition(result, views, {})
        if views == ORBIT_ENHANCED_VIEWS:
            verify_orbit_comparison(result, {})
        if views in COMPATIBILITY_ROUTES:
            verify_compatibility(result, views, {}, expected_pack)
        return result
    marker_stages = {f"Chaos.Engineering.{edge}.{view}": (view, edge)
                     for edge in ("Start", "End") for view in views}
    timestamps = {view: {} for view in views}
    with raw_profile.open(encoding="utf-8", newline="") as stream:
        for row in csv.DictReader(stream):
            marker = marker_stages.get(row["stage"])
            if marker and (row.get("epoch_ns") or "").isdigit():
                view, edge = marker
                if performance and edge in timestamps[view]:
                    errors.append(f"Duplicate SHDT {edge} marker: {view}")
                timestamps[view][edge] = int(row["epoch_ns"])
    intervals = []
    for view, edges in timestamps.items():
        if "Start" in edges and "End" in edges:
            intervals.append((edges["Start"], edges["End"], view))
            result["windows"].setdefault(view, {})["shdt_wall_seconds"] = (edges["End"] - edges["Start"]) / 1e9
        else:
            errors.append(f"Missing complete SHDT markers: {view}")
    stages = {}
    frames = {}
    hdr_passes = {}
    orbit_draws = set()
    orbit_timed_draws = {}
    orbit_markers = {}
    compatibility_passes = {}
    category_work = {}
    adaptive_marks = {name: [] for name in ADAPTIVE_VIEWS} if views == ADAPTIVE_VIEWS else {}
    with raw_profile.open(encoding="utf-8", newline="") as stream:
        for row in csv.DictReader(stream):
            if not (row.get("epoch_ns") or "").isdigit() or row.get("particles") is None:
                continue
            epoch, stage_name = int(row["epoch_ns"]), row["stage"]
            scene = next((view for start, end, view in intervals if start <= epoch < end), None)
            if scene is None:
                continue
            if oculus_orbit and scene == "orbit" and stage_name.startswith(ORBIT_FRAME_MARK):
                suffix = stage_name.removeprefix(ORBIT_FRAME_MARK)
                if suffix.isdecimal() and int(suffix) <= ORBIT_SEGMENTS and int(suffix) not in orbit_markers:
                    orbit_markers[int(suffix)] = int(row["frame"])
                else:
                    errors.append(f"Unexpected Oculus orbital framebuffer marker: {stage_name}")
            if scene in adaptive_marks and stage_name.startswith(ADAPTIVE_MARK_PREFIX):
                tier = stage_name.removeprefix(ADAPTIVE_MARK_PREFIX)
                if tier.isdecimal():
                    adaptive_marks[scene].append({"tier": int(tier), "frame": int(row["frame"]), "epoch_ns": epoch})
            stage = stages.setdefault(scene, {}).setdefault(stage_name, {"cpu": [], "gpu": []})
            for kind in ("cpu", "gpu"):
                duration = int(row[f"{kind}_ns"])
                if duration > 0:
                    stage[kind].append(duration / 1_000_000)
            if (views in COMPOSITION_ROUTES or views in ORBIT_ROUTES or views == RESOLUTION_PRESSURE_VIEWS) \
                    and stage_name in HDR_PASSES and int(row["draws"]) > 0:
                if scene == "orbit":
                    orbit_draws.add(stage_name)
                if int(row["gpu_ns"]) > 0:
                    frame = int(row["frame"])
                    hdr_passes.setdefault(scene, {}).setdefault(stage_name, set()).add(frame)
                    if scene == "orbit":
                        orbit_timed_draws.setdefault(stage_name, {})[frame] = epoch
            if views == RESOLUTION_PRESSURE_VIEWS and stage_name == "Chaos.WorldResolve" and int(row["gpu_ns"]) > 0:
                hdr_passes.setdefault(scene, {}).setdefault(stage_name, set()).add(int(row["frame"]))
            if (views in COMPATIBILITY_ROUTES or oculus_orbit) and stage_name in (
                    *POCKET_FALLBACK_PASSES, POCKET_SNAPSHOT, AFTER_SHADER_PACK, *HDR_PASSES, WORLD_RESOLVE):
                entry = compatibility_passes.setdefault(scene, {}).setdefault(stage_name, {
                    "rows": 0, "sample_frames": set(), "draw_frames": set(), "gpu_frames": set()})
                entry["rows"] += 1
                entry["sample_frames"].add(int(row["frame"]))
                if int(row["draws"]) > 0:
                    entry["draw_frames"].add(int(row["frame"]))
                    if int(row["gpu_ns"]) > 0:
                        entry["gpu_frames"].add(int(row["frame"]))
            if views in (CATEGORY_SWEEP_VIEWS, CATEGORY_TARGET_VIEWS) and stage_name in QUALITY_MEASUREMENT_STAGES:
                counts = category_work.setdefault(scene, {}).setdefault(stage_name, {})
                for key in ("draws", "vertices", "triangles", "instances", "particles"):
                    counts.setdefault(key, []).append(int(row[key]))
            if stage_name.startswith("Chaos.") and stage_name not in GALAXY_DRAW_BREAKDOWN and stage_name not in marker_stages:
                # GalaxyInstances counts all its draws and the two subpasses only break down timing.
                counts = frames.setdefault(scene, {}).setdefault(row["frame"], {"draws": 0, "particles": 0})
                for kind in counts:
                    counts[kind] += int(row[kind])
    for name in views:
        if name not in result["windows"] and name not in stages:
            continue
        window = result["windows"].setdefault(name, {})
        window["shdt"] = {
            name: {kind: distribution(values, "_ms") for kind, values in stats.items() if values}
            for name, stats in stages.get(name, {}).items()
            if any(stats.values())
        }
        frame_intervals = stages.get(name, {}).get("FrameStartInterval", {}).get("cpu")
        if frame_intervals:
            window["frame_rate"] = frame_rate(frame_intervals)
        counts = frames.get(name)
        if counts:
            window["instrumented_per_frame"] = {}
            for kind in ("draws", "particles"):
                values = [frame[kind] for frame in counts.values()]
                window["instrumented_per_frame"][kind] = {**distribution(values), "max": max(values)}
        if name in category_work:
            window["category_work_per_sample"] = {
                stage: {key: {**distribution(values), "max": max(values)} for key, values in counters.items()}
                for stage, counters in category_work[name].items()
            }
    if views in COMPOSITION_ROUTES:
        verify_composition(result, views, hdr_passes)
    if views == RESOLUTION_PRESSURE_VIEWS:
        enhanced = "resolution-interior-hdr"
        enhanced_passes = hdr_passes.get(enhanced, {})
        pairs = set.intersection(*(enhanced_passes.get(stage, set()) for stage in HDR_PASSES))
        result["dynamic_world_hdr"] = {"same_frame_passes": len(pairs),
                                       "scaled_same_frame_passes": len(pairs & enhanced_passes.get("Chaos.WorldResolve", set()))}
        if not pairs:
            errors.append("No same-frame world HDR/Bloom draws on the dynamic-resolution pressure route")
    if views == ORBIT_ENHANCED_VIEWS:
        verify_orbit_comparison(result, hdr_passes)
    if views in COMPATIBILITY_ROUTES:
        verify_compatibility(result, views, compatibility_passes, expected_pack)
    if views in ORBIT_ROUTES:
        verify_orbit_passes(result, orbit_draws, orbit_timed_draws)
    if oculus_orbit:
        verify_oculus_orbit_passes(result, compatibility_passes.get("orbit", {}), orbit_markers)
    if performance:
        verify_performance_windows(result, views, intervals)
        gc_log = instance / "gc-safepoint.log"
        if gc_log.is_file():
            for name, pauses in java_pause_windows(gc_log, intervals).items():
                result["windows"][name]["java_pauses"] = pauses
    if views == CATEGORY_SWEEP_VIEWS:
        verify_category_sweep(result)
    if views == CATEGORY_TARGET_VIEWS:
        verify_category_targets(result)
    if adaptive_marks:
        result["adaptive_transitions"] = adaptive_marks
        expected_transitions = (list(range(1, adaptive_max_pressure + 1)), list(range(adaptive_max_pressure - 1, -1, -1)))
        for name, expected in zip(ADAPTIVE_VIEWS, expected_transitions):
            actual = sorted(adaptive_marks[name], key=lambda marker: marker["epoch_ns"])
            if [marker["tier"] for marker in actual] != expected:
                errors.append(f"Missing ordered SHDT adaptive budget transitions in {name}: {expected}")
    gpu_path = instance / "gpu-memory.csv"
    pid_path = instance / "forge.pid"
    if gpu_path.is_file() and pid_path.is_file():
        pid = int(pid_path.read_text(encoding="ascii").strip())
        for name, gpu in gpu_memory_windows(gpu_path, pid, intervals).items():
            result["windows"][name]["gpu_memory"] = gpu
    return result


def encode_sequence(instance, route, sequence, ffmpeg, errors):
    video_route = "orbit-oculus" if route == "orbit" and sequence.get("compatibility") else route
    video = instance / f"chaos-engineering-{video_route}.mp4"
    if ffmpeg and not errors:
        if route == "crossing":
            inputs = ["-framerate", "20", "-start_number", "0", "-i", "screenshots/chaos-engineering-crossing-%03d.png",
                      "-frames:v", str(CROSSING_FRAME_COUNT)]
        else:
            timeline = instance / f"{route}-frames.ffconcat"
            frames = sorted(sequence["frames"].items())
            with timeline.open("x", encoding="utf-8") as manifest:
                manifest.write("ffconcat version 1.0\n")
                for (index, frame), (_, following) in zip(frames, frames[1:]):
                    duration = (following["captured_ms"] - frame["captured_ms"]) / 1000
                    manifest.write(f"file screenshots/chaos-engineering-{route}-{index:03d}.png\nduration {duration:.3f}\n")
                manifest.write(f"file screenshots/chaos-engineering-{route}-{frames[-1][0]:03d}.png\n")
            inputs = ["-f", "concat", "-i", timeline.name, "-fps_mode", "vfr"]
        try:
            subprocess.run([str(ffmpeg), "-hide_banner", "-loglevel", "error", "-n", *inputs,
                            "-c:v", "libx264", "-crf", "16", "-pix_fmt", "yuv420p", "-movflags", "+faststart", video.name],
                           cwd=instance, check=True)
        except subprocess.CalledProcessError as error:
            errors.append(f"FFmpeg exited with code {error.returncode}")
    if video.is_file() and not errors:
        sequence["video"] = {"file": video.name, "sha256": sha256(video), "sequence_frames": len(sequence["frames"])}
        if route == "crossing":
            sequence["video"]["encoding_fps"] = 20
        else:
            sequence["video"]["timeline"] = "framebuffer capture timestamps"


def verify_world_resolution(receipt, metrics, views):
    requested = receipt.get("world_resolution")
    hud = receipt.get("show_hud")
    for name in views:
        capture = metrics["captures"].get(name, {})
        if hud and capture.get("hud") != {"hidden": False, "probe": receipt.get("hud_probe", "GTSH QA HUD NATIVE")}:
            metrics["errors"].append(f"Missing native HUD test overlay: {name}")
        if requested is None:
            continue
        rendered = capture.get("world_resolution", {})
        native = rendered.get("native")
        world = rendered.get("world")
        mode = rendered.get("mode")
        if (rendered.get("config") != requested or native != capture.get("png_size") or not world
                or any(dimension <= 0 for dimension in world)):
            metrics["errors"].append(f"Missing configured world viewport and native screenshot dimensions: {name}")
            continue
        minimum, maximum = requested["minimumScale"], requested["maximumScale"]
        fallback = "FABULOUS" if views == FABULOUS_VIEWS else "SHADER_PACK" if views == OCULUS_VIEWS else None
        resolve = metrics["windows"].get(name, {}).get("shdt", {}).get("Chaos.WorldResolve", {})
        if fallback:
            if mode != fallback or world != native or rendered.get("target_allocated") is not False or resolve:
                metrics["errors"].append(f"Expected the {fallback} native-resolution world path: {name}")
        elif minimum == maximum:
            expected_mode = "NATIVE" if maximum == 1 else "SCALED"
            if mode != expected_mode or any(abs(size - limit * maximum) > 1 for size, limit in zip(world, native)):
                metrics["errors"].append(f"The configured fixed world scale did not take effect: {name}")
            elif maximum < 1 and (rendered.get("target_allocated") is not True or not resolve.get("cpu", {}).get("samples")):
                metrics["errors"].append(f"No live world target or resolve work in the fixed scale window: {name}")
        elif mode not in ("NATIVE", "SCALED") or any(size < limit * minimum - 1 or size > limit * maximum + 1
                                                     for size, limit in zip(world, native)):
            metrics["errors"].append(f"The world viewport was outside its requested dynamic range: {name}")
    if dimensions := receipt.get("resize_to"):
        trial = metrics.get("world_lifecycle", {})
        paused = trial.get("paused", {})
        if paused.get("seconds", 0) < 1 or paused.get("before") != paused.get("after"):
            metrics["errors"].append("The normal client pause did not freeze the world clock")
        for key, expected in (("resized", dimensions), ("restored", receipt["framebuffer_size"])):
            viewport = trial.get(key, {})
            actual = viewport.get("world", [])
            scale = requested["maximumScale"]
            if (viewport.get("native") != list(expected) or viewport.get("mode") != "SCALED" or len(actual) != 2
                    or any(abs(world - native * scale) > 1 for world, native in zip(actual, expected))):
                metrics["errors"].append(f"Missing scaled framebuffer after the native window was {key}")


def save_report(instance, input_receipt, views, long_views, seconds, exit_code=None,
                problem=None, recover=False, ffmpeg=None):
    metrics = summarize(instance, views, input_receipt.get("framebuffer_size", DEFAULT_SIZE),
                        input_receipt.get("shaderpack", {}).get("name"), input_receipt.get("orbit_hdr", False),
                        input_receipt.get("adaptive_max_pressure", 3))
    errors = metrics["errors"]
    if problem:
        errors.append(problem)
    if exit_code not in (None, 0):
        errors.append(f"Forge exited with code {exit_code}")
    if views == RELOAD_VIEWS and "reloaded" not in metrics:
        errors.append("Resource reload did not produce a completion receipt")
    for name in long_views:
        window = metrics["windows"].get(name, {})
        covered_seconds = min(window.get("seconds", 0), window.get("shdt_wall_seconds", 0))
        if covered_seconds < seconds or not window.get("frame_rate"):
            errors.append(f"Missing full performance window for {name}")
    if performance_route(views) and "freeze_cosmos" in input_receipt:
        for name in views:
            if metrics["captures"].get(name, {}).get("reduced_motion") is not input_receipt["freeze_cosmos"]:
                errors.append(f"Unexpected motion setting in performance capture: {name}")
    if views in (UNIVERSE_VIEWS, UNIVERSE_OCULUS_VIEWS, DEPTH_VIEWS, DEPTH_OCULUS_VIEWS):
        for name in views:
            if metrics["captures"].get(name, {}).get("reduced_motion") is not input_receipt["freeze_cosmos"]:
                errors.append(f"Unexpected motion setting in universe capture: {name}")
    if views == UNIVERSE_VIEWS and not metrics["composition"]["enhanced_verified"]:
        errors.append("Missing measured HDR/Bloom draws in the matched universe route")
    if views in ORBIT_ROUTES and "freeze_cosmos" in input_receipt:
        mismatches = sum(frame.get("reduced_motion") is not input_receipt["freeze_cosmos"]
                         for frame in metrics["orbit"]["frames"].values())
        if mismatches:
            errors.append(f"Unexpected motion setting in {mismatches} orbital framebuffer receipts")
    custom_axes = input_receipt.get("custom_axes")
    if views == QUALITY_SWEEP_VIEWS and custom_axes:
        expected = {"geometry_detail": custom_axes["geometryLod"] * 2, "volume_quality": custom_axes["volumeQuality"],
                    "flow_detail": custom_axes["flowDetail"], "visible_distance": custom_axes["visibleDistance"]}
        if metrics["captures"].get("front-day-custom", {}).get("budget") != expected:
            errors.append("The live CUSTOM budget did not match the requested TOML axes")
    if views in SEQUENCE_ROUTES:
        route = views[0]
        encode_sequence(instance, route, metrics[route], ffmpeg, errors)
    verify_world_resolution(input_receipt, metrics, views)
    filename = "capture-summary-recovered.json" if recover else "capture-summary.json"
    output = instance / filename
    with output.open("x", encoding="utf-8") as report:
        json.dump({**input_receipt, **metrics, "process_exit_code": exit_code}, report, indent=2)
        report.write("\n")
    print(f"{'Partial evidence' if errors else 'Verified evidence'}: {output}", flush=True)
    if views == COMPOSITION_ENHANCED and not metrics["composition"]["enhanced_verified"]:
        print("HDR/Bloom not verified for every enhanced shot; see composition_issues in the capture summary.", flush=True)
    if views == ORBIT_ENHANCED_VIEWS and not metrics["orbit"]["comparison"]["enhanced_verified"]:
        print("Fixed orbit HDR/Bloom comparison not verified; see composition_issues in the capture summary.", flush=True)
    if errors and not recover:
        raise RuntimeError(errors[0])


def set_motion_preference(config_root, reduced_motion):
    reduced = str(reduced_motion).lower()
    candidates = [(path, r"(?m)^([ \t]*reducedMotion[ \t]*=[ \t]*)(?:false|true)\b")
                  for path in config_root.glob("sh_better_ui*.toml")]
    module = config_root / "sh_better_ui/modules/sh_better_ui.properties"
    if module.is_file():
        candidates.append((module, r'(?m)^(sh_better_ui\\:client_settings\.value=[^\n]*?"reducedMotion"\\:)(?:false|true)\b'))
    found = 0
    for path, pattern in candidates:
        original = path.read_bytes()
        normalized, edits = re.subn(pattern.encode("ascii"), rb"\g<1>" + reduced.encode("ascii"), original)
        if path == module and edits != 1:
            raise RuntimeError("The SH-Better-UI module settings did not contain one reduced-motion field")
        found += edits
        if normalized != original:
            path.write_bytes(normalized)
    if not found:
        raise RuntimeError("The SH-Better-UI reduced-motion setting was not found in the fixture")


def run(template, instance, jar, java, views, long_views, seconds, freeze_cosmos, timeout, ffmpeg, heap_mib,
        custom_axes=None, shaderpack=None, size=DEFAULT_SIZE, orbit_hdr=False, profile_stride=4,
        world_resolution=None, show_hud=False, exercise_window=False):
    template = template.resolve(strict=True)
    instance = instance.resolve()
    jar = jar.resolve(strict=True)
    java = java.resolve(strict=True)
    if ffmpeg:
        ffmpeg = ffmpeg.resolve(strict=True)
    if shaderpack:
        shaderpack = shaderpack.resolve(strict=True)
        validate_shaderpack(shaderpack)
    if instance.is_relative_to(template) or instance.exists():
        raise ValueError("Choose a new isolated instance outside the source fixture")
    if not (template / "saves/OrbitalAccess/level.dat").is_file():
        raise ValueError("The verified OrbitalAccess fixture save is required")
    installed, = (template / "mods").glob("gt_shanhai-*.jar")
    args = launch_args(template / "forge.args", instance, heap_mib, size, profile_stride)
    shutil.copytree(template, instance, ignore=shutil.ignore_patterns(
        "session.lock", "screenshots", "backups", "logs", "crash-reports", "fixture.log",
        "forge.args", "forge.pid", "zz_orbital_access.js", "MuoniumPlayer", "gc-safepoint.log", "gc-safepoint.log.*",
        "shdt.csv", "shdt.csv.stages.csv", "gpu-memory.csv", "capture-summary*.json"))
    (instance / "runtime-tmp").mkdir(exist_ok=True)
    candidate = instance / "mods" / installed.name
    shutil.copy2(jar, candidate)
    digest = sha256(candidate)
    if digest != sha256(jar):
        raise RuntimeError("Installed candidate does not match the requested JAR")
    config = instance / "config/gt_shanhai/chaos-orbital-client.toml"
    oculus_orbit = views == ORBIT_VIEWS and shaderpack is not None
    category_sweep = views == CATEGORY_SWEEP_VIEWS
    category_targets = views == CATEGORY_TARGET_VIEWS
    if custom_axes is not None:
        axis_changes = set_toml_section(config, "custom", custom_axes)
    if category_sweep or category_targets:
        overrides = {axis: 0 if axis == "lodBias" else -1 for axis in QUALITY_AXES}
        set_toml_section(config, "custom", {**CUSTOM_AXIS_DEFAULTS, **overrides})
    if world_resolution is not None:
        set_toml_section(config, "dynamicResolution", world_resolution)
    elif oculus_orbit:
        set_toml_section(config, "dynamicResolution", {"enabled": False})
    resize_to = tuple(round(dimension * .8) for dimension in size) if exercise_window else None
    installed_pack = (stage_oculus_config(instance, shaderpack)
                      if views in COMPATIBILITY_ROUTES or views in (UNIVERSE_VIEWS, DEPTH_VIEWS, CELESTIAL_STRESS_VIEWS)
                      or oculus_orbit else None)

    tests = Path(__file__).resolve().parents[2] / "src/test/kubejs"
    for side in ("client", "server"):
        name = f"chaos_engineering_{side}.js"
        script = (tests / name).read_text(encoding="utf-8")
        if side == "server":
            runtime = {"longViews": long_views, "longSeconds": seconds,
                       "foregroundOnly": views == FOREGROUND_VIEWS, "reloadOnly": views == RELOAD_VIEWS,
                       "crossingOnly": views == CROSSING_VIEWS, "mechanicalOnly": views == MECHANICAL_VIEWS,
                       "dysonOnly": views == DYSON_VIEWS, "lifecycleOnly": views == LIFECYCLE_VIEWS,
                       "flowOnly": views == FLOW_VIEWS, "restartOnly": views == RESTART_VIEWS}
            if views in (MECHANICAL_VIEWS, LIFECYCLE_VIEWS, RESTART_VIEWS):
                runtime["mechanicalCamera"] = MECHANICAL_CAMERA
            elif views == DYSON_VIEWS:
                runtime["dysonScenes"] = [(name, 6000, camera) for name, camera in DYSON_CAMERAS.items()]
            elif views == FLOW_VIEWS:
                runtime["flowCamera"] = FLOW_CAMERA
            elif views in ORBIT_ROUTES:
                runtime["orbitPath"] = [orbit_pose(index) for index in range(ORBIT_SEGMENTS + 1)]
                runtime["orbitHdr"] = orbit_hdr
                if installed_pack:
                    runtime["orbitCompatibility"] = {"mode": "oculus", "shaderpack": installed_pack["name"]}
                if views == ORBIT_ENHANCED_VIEWS:
                    runtime["orbitScenes"] = [(name, 6000, {**orbit_pose(0), "energy_fields": True,
                                               "enhanced": name.endswith("-enhanced")}) for name in ORBIT_COMPARISON]
            elif views in COMPATIBILITY_ROUTES:
                mode = "fabulous" if views == FABULOUS_VIEWS else "oculus"
                runtime["compatibility"] = {"mode": mode, "shaderpack": installed_pack["name"] if installed_pack else None}
                scenes = DEPTH_SCENES if views == DEPTH_OCULUS_VIEWS else UNIVERSE_SCENES
                runtime["compatibilityScenes"] = ([(name, day_time, {"energy_fields": True, **camera})
                    for name, (day_time, camera) in zip(views, scenes.values())] if views in (UNIVERSE_OCULUS_VIEWS, DEPTH_OCULUS_VIEWS)
                    else [(views[0], 6000, {**COMPOSITION_FRONT, "energy_fields": True, "enhanced": True})])
            elif performance_route(views):
                runtime["performanceViews"] = views
                if views == QUALITY_SWEEP_VIEWS:
                    runtime["performanceQuality"] = QUALITY_SWEEP_MODES
                elif category_sweep:
                    runtime["performanceQuality"] = dict.fromkeys(views, "CUSTOM")
                elif views == ADAPTIVE_VIEWS:
                    runtime["performanceCaps"] = ADAPTIVE_FRAME_CAPS
            elif views in COMPOSITION_ROUTES:
                runtime["compositionScenes"] = []
                scene_map = {**COMPOSITION_SCENES, **UNIVERSE_SCENES, **DEPTH_SCENES, **CELESTIAL_STRESS_SCENES}
                if views == CELESTIAL_STRESS_VIEWS:
                    runtime["celestialStress"] = True
                for scene in views:
                    base = scene.removesuffix("-enhanced")
                    day_time, pose = scene_map[base]
                    runtime["compositionScenes"].append((scene, day_time, {
                        "energy_fields": True, **pose, "enhanced": scene != base}))
            elif views == RESOLUTION_PRESSURE_VIEWS:
                runtime["compositionScenes"] = [(name, day, {**camera, "energy_fields": True, "enhanced": name.endswith("-hdr")})
                                                for name, (day, camera) in RESOLUTION_PRESSURE_SCENES.items()]
            elif category_targets:
                runtime["compositionScenes"] = [(name, 6000, {**camera, "energy_fields": True, "quality": "CUSTOM"})
                                                for name, (camera, _) in CATEGORY_TARGET_CASES.items()]
            script = script.replace("/* orbital_engineering_forge.py inserts route options here */ {}",
                                    json.dumps(runtime, allow_nan=False))
        else:
            runtime = {"showHud": show_hud, "hudProbe": HUD_LABEL, "worldResolution": world_resolution}
            if views == DEPTH_OCULUS_VIEWS:
                with zipfile.ZipFile(jar) as archive:
                    runtime["depthTrace"] = "com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalDepthTrace.class" in archive.namelist()
            if resize_to:
                runtime["resizeTo"] = resize_to
            if views == RESOLUTION_PRESSURE_VIEWS:
                runtime["resolutionPressure"] = True
            if category_sweep or category_targets:
                cases = CATEGORY_SWEEP if category_sweep else {name: values for name, (_, values) in CATEGORY_TARGET_CASES.items()}
                runtime.update(categoryAxes=QUALITY_AXES, categorySweep=cases, categoryDefaults=overrides)
            script = script.replace("/* orbital_engineering_forge.py inserts client options here */ {}",
                                    json.dumps(runtime, allow_nan=False))
        (instance / "kubejs" / f"{side}_scripts" / f"zz_{name}").write_text(script, encoding="utf-8")
    options = {"fullscreen": "false", "guiScale": "2", "fov": "0.0", "fovEffectScale": "0.0", "bobView": "false",
               "graphicsMode": "2" if views == FABULOUS_VIEWS else "1", "lang": "zh_cn", "pauseOnLostFocus": "false",
               "overrideWidth": "0", "overrideHeight": "0"}
    if views in COMPOSITION_ROUTES or views in ORBIT_ROUTES or views in COMPATIBILITY_ROUTES:
        options["gamma"] = "1.0"
    if performance_route(views) or views in (UNIVERSE_VIEWS, UNIVERSE_OCULUS_VIEWS, DEPTH_VIEWS, DEPTH_OCULUS_VIEWS, CATEGORY_TARGET_VIEWS, CELESTIAL_STRESS_VIEWS):
        options.update(gamma="1.0", maxFps="120", enableVsync="false", renderDistance="21", simulationDistance="5")
    if views == RESOLUTION_PRESSURE_VIEWS:
        options.update(gamma="1.0", maxFps="260", enableVsync="false", renderDistance="21", simulationDistance="5")
    set_options(instance / "options.txt", options)
    if freeze_cosmos or performance_route(views) or views in (MECHANICAL_VIEWS, LIFECYCLE_VIEWS, FLOW_VIEWS,
            RESTART_VIEWS, UNIVERSE_VIEWS, UNIVERSE_OCULUS_VIEWS, DEPTH_VIEWS, DEPTH_OCULUS_VIEWS, CELESTIAL_STRESS_VIEWS, *ORBIT_ROUTES):
        set_motion_preference(instance / "config", freeze_cosmos)
    argfile = instance / "forge.args"
    argfile.write_text(args, encoding="utf-8")
    input_receipt = {"template": str(template), "jar": str(jar), "installed_sha256": digest,
                     "views": views, "long_views": long_views, "long_window_seconds": seconds,
                     "freeze_cosmos": freeze_cosmos, "options": options, "jvm_heap": configured_heap(args),
                     "framebuffer_size": size, "shdt_profile_stride": profile_stride}
    if views in ORBIT_ROUTES:
        input_receipt["orbit_hdr"] = orbit_hdr
        if installed_pack:
            input_receipt["orbit_clock"] = {"mode": "frozen" if freeze_cosmos else "live",
                                            "fixed_presentation_seconds": 0 if freeze_cosmos else None}
    if views == ADAPTIVE_VIEWS:
        input_receipt["adaptive_max_pressure"] = 6
    if world_resolution is not None:
        input_receipt["world_resolution"] = world_resolution
    if show_hud:
        input_receipt["show_hud"] = True
        input_receipt["hud_probe"] = HUD_LABEL
    if resize_to:
        input_receipt["resize_to"] = resize_to
    if custom_axes is not None:
        input_receipt.update(custom_axes=custom_axes, custom_axes_changed=axis_changes)
    if installed_pack:
        input_receipt["shaderpack"] = installed_pack
    (instance / "capture-inputs.json").write_text(json.dumps(input_receipt, indent=2) + "\n", encoding="utf-8")
    print(f"Forge fixture {instance}\nInstalled SHA-256 {digest}", flush=True)
    problem = None
    with (instance / "console.log").open("wb") as console:
        process = subprocess.Popen([str(java), "@" + str(argfile)], cwd=instance, stdout=console,
                                   stderr=subprocess.STDOUT, creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0))
        print(f"Forge PID {process.pid}", flush=True)
        (instance / "forge.pid").write_text(str(process.pid) + "\n", encoding="ascii")
        try:
            process.wait(timeout=timeout)
        except subprocess.TimeoutExpired:
            problem = f"Forge did not exit within {timeout} seconds"
        finally:
            if process.poll() is None:
                process.terminate()
                process.wait(timeout=20)
    save_report(instance, input_receipt, views, long_views, seconds, process.returncode, problem, ffmpeg=ffmpeg)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("instance", type=Path)
    parser.add_argument("jar", type=Path, nargs="?")
    parser.add_argument("--template", type=Path, default=Path("build/orbital-access/forge-fixture-route-verified"))
    parser.add_argument("--java", type=Path, default=Path("C:/Program Files/Java/jdk-21.0.11/bin/java.exe"))
    parser.add_argument("--heap-mib", type=int, help="override the isolated JVM maximum heap in MiB")
    parser.add_argument("--profile-stride", type=int,
                        help="sample one SHDT pass group every N render frames (default: 4, Oculus orbit: 1)")
    parser.add_argument("--size", nargs=2, type=int, metavar=("WIDTH", "HEIGHT"), help="requested framebuffer size (default: 1440 by 900)")
    parser.add_argument("--seconds", type=int, help="window duration (default: 60 seconds, 8 for quality, 5 for category, 30 for adaptive)")
    timing = parser.add_mutually_exclusive_group()
    timing.add_argument("--long-views", help="comma-separated views with long timing windows (default: front-day)")
    timing.add_argument("--no-long-window", action="store_true")
    route = parser.add_mutually_exclusive_group()
    route.add_argument("--foreground-only", action="store_true")
    route.add_argument("--reload-only", action="store_true")
    route.add_argument("--crossing-only", action="store_true")
    route.add_argument("--mechanical-only", action="store_true")
    route.add_argument("--dyson-only", action="store_true")
    route.add_argument("--lifecycle-only", action="store_true")
    route.add_argument("--restart-only", action="store_true", help="record a full controller stop and restart")
    route.add_argument("--flow-only", action="store_true")
    route.add_argument("--composition-only", action="store_true", help="capture matched near and far day/night shots")
    route.add_argument("--performance-only", action="store_true", help="measure repeated full-load windows at the same front-day camera")
    route.add_argument("--quality-sweep", action="store_true", help="compare VERY_LOW, MEDIUM, ULTRA and CUSTOM at the same front-day camera")
    route.add_argument("--category-sweep", action="store_true", help="vary each CUSTOM category independently at the same front-day camera")
    route.add_argument("--category-targets", action="store_true", help="compare selected ring, matter and data categories at their nearby cameras")
    route.add_argument("--adaptive-only", action="store_true", help="verify ADAPTIVE budget changes at a 30 then 120 FPS cap")
    route.add_argument("--orbit-only", action="store_true", help="capture a full 360-degree Forge flight")
    route.add_argument("--fabulous-only", action="store_true", help="verify the actual Fabulous pocket fallback")
    route.add_argument("--resolution-pressure", action="store_true", help="record dynamic world scale inside the core and facing the sky")
    route.add_argument("--oculus-shaderpack", type=Path, metavar="ZIP", help="verify the pocket fallback with this local Oculus pack")
    parser.add_argument("--universe-baseline", action="store_true", help="capture matched universe viewpoints in LDR and native HDR/Bloom, or active Oculus LDR")
    parser.add_argument("--depth-fixtures", action="store_true", help="capture solid beam, wall and stair field-on/off pairs in the copied world")
    parser.add_argument("--celestial-stress", action="store_true", help="build and load a second real orbital machine in the isolated fixture")
    parser.add_argument("--composition-enhanced", action="store_true", help="also request HDR and Bloom for those shots")
    parser.add_argument("--orbit-enhanced", action="store_true", help="also capture a fixed LDR/HDR-and-Bloom pair after the flight")
    parser.add_argument("--orbit-hdr", action="store_true", help="enable and verify HDR/Bloom along the flight itself")
    parser.add_argument("--orbit-oculus-shaderpack", type=Path, metavar="ZIP",
                        help="run --orbit-only in LDR with this active Oculus pack")
    parser.add_argument("--performance-repeats", type=int, choices=(1, 2, 3), help="number of performance windows (default: 3)")
    parser.add_argument("--custom-axes", nargs=4, metavar=("GEOMETRY", "VOLUME", "FLOW", "DISTANCE"),
                        help="set the four optional CUSTOM axes in the isolated client TOML")
    parser.add_argument("--world-resolution", nargs=3, metavar=("MIN_SCALE", "MAX_SCALE", "TARGET_FPS"),
                        help="enable 3D scale in the isolated client, with equal bounds for fixed scale")
    parser.add_argument("--show-hud", action="store_true", help="capture a native game HUD with a clearly labelled QA overlay")
    parser.add_argument("--exercise-window", action="store_true", help="pause and resize before reloading a fixed scaled view")
    parser.add_argument("--ffmpeg", type=Path, help="encode the selected motion sequence with this FFmpeg executable")
    parser.add_argument("--freeze-cosmos", action="store_true",
                        help="freeze the renderer's evolution clock at zero while the machine keeps running")
    parser.add_argument("--summarize-only", action="store_true")
    parser.add_argument("--timeout", type=int, default=900)
    arguments = parser.parse_args()
    if arguments.profile_stride is not None and arguments.profile_stride < 1:
        parser.error("--profile-stride must be positive")
    shaderpack = vars(arguments).pop("oculus_shaderpack")
    orbit_pack = vars(arguments).pop("orbit_oculus_shaderpack")
    universe_baseline = vars(arguments).pop("universe_baseline")
    depth_fixtures = vars(arguments).pop("depth_fixtures")
    celestial_stress = vars(arguments).pop("celestial_stress")
    views = OCULUS_VIEWS if shaderpack else VIEWS
    if arguments.size and any(dimension <= 0 for dimension in arguments.size):
        parser.error("--size requires two positive pixel dimensions")
    enhanced = vars(arguments).pop("composition_enhanced")
    orbit_enhanced = vars(arguments).pop("orbit_enhanced")
    repeats = vars(arguments).pop("performance_repeats")
    for flag, selection in (("foreground_only", FOREGROUND_VIEWS), ("reload_only", RELOAD_VIEWS),
                            ("crossing_only", CROSSING_VIEWS), ("mechanical_only", MECHANICAL_VIEWS),
                            ("dyson_only", DYSON_VIEWS), ("lifecycle_only", LIFECYCLE_VIEWS), ("flow_only", FLOW_VIEWS),
                            ("restart_only", RESTART_VIEWS),
                            ("composition_only", COMPOSITION_ENHANCED if enhanced else COMPOSITION_VIEWS),
                            ("performance_only", PERFORMANCE_VIEWS[:repeats]), ("quality_sweep", QUALITY_SWEEP_VIEWS),
                            ("category_sweep", CATEGORY_SWEEP_VIEWS),
                            ("category_targets", CATEGORY_TARGET_VIEWS),
                            ("adaptive_only", ADAPTIVE_VIEWS),
                            ("orbit_only", ORBIT_ENHANCED_VIEWS if orbit_enhanced else ORBIT_VIEWS),
                            ("fabulous_only", FABULOUS_VIEWS), ("resolution_pressure", RESOLUTION_PRESSURE_VIEWS)):
        if vars(arguments).pop(flag):
            views = selection
    if universe_baseline:
        if views not in (VIEWS, OCULUS_VIEWS) or arguments.summarize_only:
            parser.error("--universe-baseline combines only with the default route or --oculus-shaderpack")
        views = UNIVERSE_OCULUS_VIEWS if shaderpack else UNIVERSE_VIEWS
    if depth_fixtures:
        if views not in (VIEWS, OCULUS_VIEWS) or arguments.summarize_only:
            parser.error("--depth-fixtures requires a fresh default or active Oculus route")
        views = DEPTH_OCULUS_VIEWS if shaderpack else DEPTH_VIEWS
    if celestial_stress:
        if views != VIEWS or arguments.summarize_only:
            parser.error("--celestial-stress requires a fresh native Forge fixture")
        views = CELESTIAL_STRESS_VIEWS
    if enhanced and views != COMPOSITION_ENHANCED:
        parser.error("--composition-enhanced requires --composition-only")
    if orbit_enhanced and views != ORBIT_ENHANCED_VIEWS:
        parser.error("--orbit-enhanced requires --orbit-only")
    if arguments.orbit_hdr and views not in ORBIT_ROUTES:
        parser.error("--orbit-hdr requires --orbit-only")
    if orbit_pack is not None:
        if views != ORBIT_VIEWS or arguments.orbit_hdr or shaderpack is not None:
            parser.error("--orbit-oculus-shaderpack requires the LDR --orbit-only route")
        if arguments.profile_stride not in (None, 1):
            parser.error("Oculus orbital proofs require --profile-stride 1")
        if orbit_pack.suffix.lower() != ".zip" or not orbit_pack.is_file():
            parser.error("--orbit-oculus-shaderpack requires an existing local ZIP")
        shaderpack = orbit_pack
    if arguments.profile_stride is None:
        arguments.profile_stride = 1 if orbit_pack is not None else 4
    if shaderpack and arguments.summarize_only:
        parser.error("Omit shader-pack options when summarizing an existing capture")
    if shaderpack and (shaderpack.suffix.lower() != ".zip" or not shaderpack.is_file()):
        parser.error("--oculus-shaderpack requires an existing local ZIP")
    quality_sweep = views == QUALITY_SWEEP_VIEWS
    category_sweep = views == CATEGORY_SWEEP_VIEWS
    category_targets = views == CATEGORY_TARGET_VIEWS
    adaptive = views == ADAPTIVE_VIEWS
    if repeats is not None and views != PERFORMANCE_VIEWS[:repeats]:
        parser.error("--performance-repeats requires --performance-only")
    if arguments.custom_axes is not None:
        if not quality_sweep or arguments.summarize_only:
            parser.error("--custom-axes requires a new --quality-sweep capture")
        try:
            arguments.custom_axes = parse_custom_axes(arguments.custom_axes)
        except ValueError as error:
            parser.error(str(error))
    if arguments.world_resolution is not None:
        if views in SEQUENCE_ROUTES or views == LIFECYCLE_VIEWS or arguments.summarize_only:
            parser.error("--world-resolution requires a new still or performance capture")
        try:
            lo, hi = map(float, arguments.world_resolution[:2])
            fps = int(arguments.world_resolution[2])
        except ValueError:
            parser.error("--world-resolution requires two scales and an integer target FPS")
        if not .50 <= lo <= hi <= 1 or not 30 <= fps <= 240:
            parser.error("--world-resolution requires .50 <= min <= max <= 1 and target FPS 30-240")
        arguments.world_resolution = {"enabled": True, "minimumScale": lo, "maximumScale": hi, "targetFps": fps}
    if arguments.show_hud and (views in SEQUENCE_ROUTES or views == LIFECYCLE_VIEWS or arguments.summarize_only):
        parser.error("--show-hud requires a new still or performance capture")
    if arguments.exercise_window:
        scale = arguments.world_resolution or {}
        if (views != RELOAD_VIEWS or not scale or scale["minimumScale"] != scale["maximumScale"]
                or scale["maximumScale"] >= 1 or min(arguments.size or DEFAULT_SIZE) < 480):
            parser.error("--exercise-window requires --reload-only, a fixed sub-native scale and a framebuffer of at least 480 pixels per axis")
    if views == RESOLUTION_PRESSURE_VIEWS:
        scale = arguments.world_resolution or {}
        if not scale or scale["minimumScale"] == scale["maximumScale"]:
            parser.error("--resolution-pressure requires an adaptive --world-resolution range")
    if arguments.ffmpeg and (views not in SEQUENCE_ROUTES or arguments.summarize_only):
        parser.error("--ffmpeg requires a new crossing, mechanical, flow, restart or orbit capture")
    if arguments.freeze_cosmos and views in (MECHANICAL_VIEWS, LIFECYCLE_VIEWS, FLOW_VIEWS, RESTART_VIEWS):
        parser.error("--freeze-cosmos cannot be used for a live motion capture")
    if arguments.heap_mib is not None:
        if not 0 < arguments.heap_mib < 2**43:
            parser.error("--heap-mib must be a positive size that fits in a JVM heap flag")
        if arguments.summarize_only:
            parser.error("--heap-mib requires a new capture")
    if performance_route(views) or views in (RESOLUTION_PRESSURE_VIEWS, CATEGORY_TARGET_VIEWS):
        if arguments.long_views is not None or arguments.no_long_window:
            parser.error("Performance captures measure every selected window")
        arguments.long_views = views
    else:
        selected = arguments.long_views or ("front-day" if views == VIEWS and not arguments.no_long_window else "")
        arguments.long_views = tuple(selected.split(",")) if selected else ()
    del arguments.no_long_window
    if arguments.seconds is None:
        arguments.seconds = (QUALITY_SWEEP_SECONDS if quality_sweep else CATEGORY_SWEEP_SECONDS if category_sweep or category_targets
                             else ADAPTIVE_SECONDS if adaptive else 60)
    minimum = 1 if quality_sweep or category_sweep or category_targets or adaptive else 60
    if (arguments.long_views and arguments.seconds < minimum) or any(name not in views for name in arguments.long_views):
        parser.error(f"Timing windows require at least {minimum} seconds and named views from the selected route")
    if arguments.summarize_only:
        inputs = arguments.instance / "capture-inputs.json"
        if inputs.is_file():
            receipt = json.loads(inputs.read_text(encoding="utf-8"))
            views = tuple(receipt.get("views", views))
            arguments.long_views = tuple(receipt.get("long_views", arguments.long_views))
            arguments.seconds = receipt.get("long_window_seconds", arguments.seconds)
        else:
            installed, = (arguments.instance / "mods").glob("gt_shanhai-*.jar")
            receipt = {"installed_sha256": sha256(installed)}
        if arguments.size is not None:
            if arguments.size != receipt.get("framebuffer_size", arguments.size):
                parser.error("--size differs from the recorded capture request")
            receipt.setdefault("framebuffer_size", arguments.size)
        if arguments.orbit_hdr:
            if "orbit_hdr" in receipt and not receipt["orbit_hdr"]:
                parser.error("--orbit-hdr disagrees with the recorded flight mode")
            receipt["orbit_hdr"] = True
        argfile = arguments.instance / "forge.args"
        if "jvm_heap" not in receipt and argfile.is_file():
            receipt["jvm_heap"] = configured_heap(argfile.read_text(encoding="utf-8-sig"))
        save_report(arguments.instance, receipt, views, arguments.long_views, arguments.seconds, recover=True)
    else:
        if arguments.jar is None:
            parser.error("A candidate JAR is required to launch Forge")
        del arguments.summarize_only
        arguments.views = views
        arguments.shaderpack = shaderpack
        arguments.size = tuple(arguments.size) if arguments.size else DEFAULT_SIZE
        run(**vars(arguments))
