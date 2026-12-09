"""Check two native, same-camera screenshot pairs for local glass transmission."""

import re
import statistics

from PIL import Image


def measure_glass(screenshots, log):
    frames = dict(re.findall(r"\[CHAOS-TERMINAL\] FRAME (workspace-glass-[\w-]+) ([^\r\n]+)", log))

    def field(frame, key):
        match = re.search(rf"\b{key}=([^ ]+)", frame)
        if not match:
            raise ValueError(f"missing {key} in glass fixture frame")
        return match[1]

    result = {}
    for label in ("dark", "bright"):
        shot = f"workspace-glass-{label}"
        if shot not in frames or shot + "-scene" not in frames:
            raise ValueError(f"missing {label} glass frame pair")
        panel_frame, scene_frame = frames[shot], frames[shot + "-scene"]
        if field(panel_frame, "glass") != "sampled" or any(
            field(panel_frame, key) != field(scene_frame, key)
            for key in ("page", "camera", "work", "scene", "gui", "state", "formed", "energized", "computing")
        ):
            raise ValueError(f"{label} glass pair changed its camera or used a fallback")
        gui_w, gui_h = map(int, field(panel_frame, "gui").split("x"))
        x, y, w, h = map(int, field(panel_frame, "moduleRect").split(","))
        with Image.open(screenshots / f"chaos-terminal-{shot}.png") as png:
            panel = png.convert("L")
        with Image.open(screenshots / f"chaos-terminal-{shot}-scene.png") as png:
            scene = png.convert("L")
        if panel.size != scene.size or w <= 18 or h <= 10:
            raise ValueError(f"invalid {label} glass image or menu bounds")
        sx, sy = panel.width / gui_w, panel.height / gui_h
        stride = (h - 10) // 4
        xs = range(round((x + 9) * sx), round((x + w - 9) * sx))
        ys = [round((y + 5 + row * stride - 1) * sy) for row in (1, 2, 3)]
        raw = [scene.getpixel((px, py)) for py in ys for px in xs]
        glass = [panel.getpixel((px, py)) for py in ys for px in xs]
        result[label] = {
            "pixels": len(raw),
            "scene_p90_luma": round(statistics.quantiles(raw, n=10, method="inclusive")[-1], 2),
            "glass_p90_luma": round(statistics.quantiles(glass, n=10, method="inclusive")[-1], 2),
        }
    dark, bright = result["dark"], result["bright"]
    result["passed"] = (
        bright["scene_p90_luma"] >= dark["scene_p90_luma"] + 8
        and bright["glass_p90_luma"] >= dark["glass_p90_luma"] + 4
        and bright["glass_p90_luma"] < bright["scene_p90_luma"]
    )
    return result
