"""Reopen the standalone impact project and optionally render selected scenes.

blender -b --factory-startup --disable-autoexec project.blend --python-exit-code 3 \
    -P impact_check.py -- --out previews --frames system:11 planet:37
"""
import argparse
from math import isclose, isfinite
from pathlib import Path
import sys

import bpy


def smooth(value):
    x = max(0,min(1,value))
    return x*x*(3-2*x)


def require(condition, label):
    if not condition:
        raise AssertionError(label)


def driver_check(scene):
    owners = set(scene.objects)
    for o in scene.objects:
        if o.type == "LIGHT":
            owners.add(o.data)
        elif o.type in ("CURVE","MESH"):
            for m in o.data.materials:
                owners.add(m.node_tree)
    total = 0
    for owner in owners:
        if not owner.animation_data:
            continue
        for fc in owner.animation_data.drivers:
            total += 1
            require(fc.driver.is_simple_expression and fc.driver.is_valid,
                    (owner.name,fc.driver.expression))
    return total


def check(scene):
    bpy.context.window.scene = scene
    mode = scene["impact_mode"]
    system = mode == "system"
    hit, fire = (11,1) if system else (21,21)
    require(scene.render.engine == "BLENDER_EEVEE" and scene.render.fps == 20 and
            scene.render.fps_base == 1 and (scene.frame_start,scene.frame_end) == (0,121),mode)
    require(scene["contact"] == hit and scene["onset"] == fire and
            scene["fade"] == 81 and scene["reset"] == 101, mode)
    require(scene.camera and scene.camera.name in scene.objects and scene.world,mode)
    markers = {m.frame for m in scene.timeline_markers}
    require({0,1,hit,81,101} <= markers,markers)
    roles = {o["impact_role"]:o for o in scene.objects if o.get("impact_role")}
    for key in ("body","atmosphere","vortex_0","vortex_1","vortex_2","arc_0","arc_1",
                "point","beam","flare","rays_0","rays_1","gate"):
        require(key in roles,key)
    if not system:
        require("cloud" in roles and "core" in roles,mode)
    require(scene.compositing_node_group and any(n.type == "R_LAYERS" and n.scene == scene
            for n in scene.compositing_node_group.nodes),mode)
    initial = scene.frame_current
    def scalar(key, name):
        tree = roles[key].data.materials[0].node_tree
        return next(n for n in tree.nodes if n.label == name).outputs[0].default_value
    beam, body = roles["beam"], roles["body"]
    span = body.location.x - body.scale.x - beam.location.x
    count = 0
    for index in range(-2,245):
        frame = index * .5
        scene.frame_set(index//2,subframe=.5*(index%2))
        decay = smooth((101-frame)/20)
        arrival = smooth(frame-hit+1)*decay
        flash = arrival*smooth((hit+12-frame)/12)
        gate = (smooth(frame/5) if system else smooth((frame-1)/20))*decay
        transit = min(max(frame/11,0),1) if system else smooth(frame-20)
        strength = smooth((frame-fire+1)/2)*decay
        for label, actual, expect in (
                ("beam",scalar("beam","出束"),strength),
                ("length",beam.scale.x,span*transit),
                ("gate",scalar("vortex_0","虫洞"),gate),
                ("hit",scalar("flare","相位"),arrival),
                ("flash",scalar("flare","抵达"),flash),
                ("light",roles["point"].data.energy,535*arrival+1820*flash)):
            require(isclose(actual,expect,rel_tol=2e-5,abs_tol=.00005),
                    (mode,frame,label,actual,expect))
        require(all(isfinite(f) for o in roles.values() for f in o.scale),(mode,frame))
        if frame == 40:
            require(roles["vortex_0"].rotation_euler.x > 0 > roles["vortex_1"].rotation_euler.x,
                    "vortex directions")
            if not system:
                require(roles["core"].scale.x > .25, "missing dark core")
        if not system and (frame <= 20 or frame >= 101):
            require(roles["core"].scale.x == 0, "residual dark core")
        count += 1
    scene.frame_set(initial)
    print("PASS",mode,"samples",count,"objects",len(scene.objects),
          "drivers",driver_check(scene),"contact",hit,flush=True)


def main(args):
    require(bpy.app.background and bpy.data.filepath, "Open the .blend in background mode")
    require(not bpy.data.libraries and not bpy.utils.blend_paths(), "External dependencies found")
    scenes = {s["impact_mode"]:s for s in bpy.data.scenes}
    require(len(bpy.data.scenes) == 2 and set(scenes) == {"system","planet"},tuple(scenes))
    require(not set(scenes["system"].objects).intersection(scenes["planet"].objects),"shared objects")
    for scene in scenes.values():
        check(scene)
    if args.frames:
        require(args.out and 1 <= args.samples <= 256 and 1 <= args.percent <= 100,"render options")
        args.out.mkdir(exist_ok=True,parents=True)
    for request in args.frames:
        key, num = request.split(":")
        frame = int(num)
        require(0 <= frame <= 121,frame)
        scene = scenes[key]
        bpy.context.window.scene = scene
        scene.frame_set(frame)
        path = args.out / f"{key}-{frame:03d}.png"
        require(not path.exists(),path)
        scene.render.resolution_percentage = args.percent
        scene.eevee.taa_render_samples = args.samples
        scene.render.filepath = str(path)
        bpy.ops.render.render(write_still=True,scene=scene.name)
        require(path.is_file() and path.stat().st_size > 0,path)
        print("RENDER",path.name,flush=True)


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--frames",nargs="*",default=[])
    ap.add_argument("--out",type=Path)
    ap.add_argument("--samples",type=int,default=8)
    ap.add_argument("--percent",type=int,default=50)
    main(ap.parse_args(sys.argv[sys.argv.index("--")+1:] if "--" in sys.argv else []))
