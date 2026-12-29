"""Build the reference-image chamber and its service dock using the existing Kuat maps.

Run with Python 3.10+ and NumPy. Only the material maps come from workshop item
2461014769. --output writes six generated files for overlay on the existing assets.
Keep foundry.mtl, cast_steel.png and the three model textures in the checkout.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import struct
import xml.etree.ElementTree as ET
from pathlib import Path

import numpy as np

if __package__:
    from .parts import Part, basis, dock
else:
    from parts import Part, basis, dock

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / 'src/main/resources/assets/gt_shanhai'
TEXTURES = Path('textures/model/stellar_foundry')
BLOCKS = Path('models/block/stellar_foundry')
OBJECTS = Path('models/obj/stellar_foundry')
# Multipliers for the shared diffuse map, then the four-bit emission written by Forge.
FINISHES = {
    'invar': ('657a94', 0), 'plate': ('e5eeff', 0), 'wall': ('a0b2cf', 0), 'rim': ('f9fcff', 0),
    'lip': ('c4d2eb', 0), 'recess': ('465470', 0), 'grille': ('97aed0', 0),
    'rail': ('c2daff', 7), 'lance': ('e2f4ff', 15), 'lamp': ('cfe5ff', 11),
}
# Pixel bounds use the PNG origin. Half-texel inset keeps sampling inside each panel.
PANEL = (424, 384, 640, 968)
# Different left and right seams, both with the same 1:5 aspect as the armour.
LEAVES = ((8, 380, 64, 660), (680, 316, 736, 596))
SIDE = (208, 408, 320, 948)
END = (468, 704, 612, 784)
DETAIL = (208, 216, 368, 308)
WINDOWS = {'grille': (669, 8, 733, 40), 'lance': (106, 168, 218, 176),
           'lamp': (420, 152, 468, 160), 'rail': (106, 168, 218, 176)}


# The local Starfall importer also reads Clausewitz mesh properties through this module.
def _string(data: bytes, offset: int, length: int) -> tuple[str, int]:
    value = data[offset:offset + length]
    if value.endswith(b"\x00"):
        value = value[:-1]
    return value.decode("latin-1"), offset + length


def _values(data: bytes, offset: int) -> tuple[list[object], int]:
    kind = data[offset:offset + 1]
    count = struct.unpack_from("<i", data, offset + 1)[0]
    offset += 5
    if kind == b"i":
        size = count * 4
        return list(struct.unpack_from(f"<{count}i", data, offset)), offset + size
    if kind == b"f":
        size = count * 4
        return list(struct.unpack_from(f"<{count}f", data, offset)), offset + size
    if kind == b"s":
        length = struct.unpack_from("<i", data, offset)[0]
        value, _ = _string(data, offset + 4, length)
        return [value], offset + 4 + length
    raise ValueError(f"unsupported Clausewitz property type {kind!r}")


def read_mesh(path: Path) -> ET.Element:
    data = path.read_bytes()
    if data[:4] != b"@@b@":
        raise ValueError(f"{path} is not a Clausewitz binary mesh")
    root = ET.Element("File")
    stack = [root]
    depth = 0
    offset = 4
    while offset < len(data):
        marker = data[offset:offset + 1]
        if marker == b"[":
            level = 0
            while data[offset:offset + 1] == b"[":
                level += 1
                offset += 1
            end = data.index(b"\x00", offset)
            name = data[offset:end].decode("latin-1")
            offset = end + 1
            if level <= depth:
                stack = stack[:level]
            node = ET.SubElement(stack[-1], name)
            stack.append(node)
            depth = level
        elif marker == b"!":
            offset += 1
            length = data[offset]
            offset += 1
            name, offset = _string(data, offset, length)
            values, offset = _values(data, offset)
            stack[-1].set(name, json.dumps(values, separators=(",", ":")))
        else:
            raise ValueError(f"unknown Clausewitz mesh marker at byte {offset}")
    return root


def array(node: ET.Element, name: str) -> list[object]:
    return json.loads(node.get(name, "[]"))


def chamber() -> Part:
    """One Y-up chamber. The face at -Z looks outwards, +Z collects stellar flux."""
    h = Part()
    h.cover(0, 0, 5.72, 15.74, .48, -1.35, 1.03, 'wall', 'lip', .19, 'wall')
    h.cover(0, 0, 5.94, 15.12, .55, 1.03, 1.27, 'recess', 'rim', .10, 'recess')
    # The bright part of the long axial slit stops at the waist. The lower end is recessed.
    h.cover(0, .13, .44, 14.50, .18, 1.27, 1.44, 'recess', 'wall', .047)
    h.cover(0, 3.12, .145, 6.05, .043, 1.44, 1.54, 'lance', 'rail', .019)
    h.box((0, -3.63, -1.452), (.066, 6.16, .024), 'wall')
    for sign in (-1, 1):
        x = sign * 1.441
        # Staggered armour panels and long, narrow retaining rails.
        h.cover(x, .13, 2.39, 14.51, .285, 1.27, 1.51, 'plate', 'lip', .081, 'wall')
        h.cover(x, 1.65, 2.25, 11.25, .23, 1.51, 1.615, 'plate', 'rim', .076)
        h.cover(x, -5.52, 2.25, 2.95, .177, 1.51, 1.59, 'wall', 'lip', .036)
        h.cover(2.832*sign, .08, .226, 13.94, .08, 1.27, 1.64, 'lip', 'rim', .043)
        h.box((2.832*sign, .12, -1.658), (.098, 13.25, .036), 'rail')
        # Two recessed exhaust grilles and a shallow cap over each upper shoulder.
        h.cover(x, -5.52, 1.49, 2.3, .148, 1.59, 1.676, 'recess', 'lip', .034)
        h.box((x, -5.52, -1.687), (1.276, 2.069, .022), 'grille')
        for slat in (-.465, -.155, .155, .465):
            h.cover(x + slat, -5.52, .108, 1.923, .041, 1.698, 1.784, 'lip', 'rim', .026, 'invar')
        h.box((x, 6.81, -1.635), (.574, .075, .04), 'lamp')
        flank = Part()
        flank.cover(0, -.15, 1.79, 13.98, .32, 2.86, 3., 'wall', 'lip', .045)
        flank.cover(0, 2.83, 1.48, 6.78, .26, 3., 3.075, 'plate', 'wall', .037)
        # A projecting heel and two circular couplings break up the long edge in profile.
        flank.cover(0, -3.84, 2.55, 5.94, .44, 3., 3.436, 'plate', 'lip', .118, 'wall')
        for y in (-4.98, -2.84):
            flank.shaft((0,y,-3.436),(0,y,-3.51),.57,'rim',12,cap='recess')
            flank.shaft((0,y,-3.51),(0,y,-3.565),.32,'rail',8,cap='grille')
        for y in (1.24, 4.7):
            flank.box((0, y, -3.107), (1.78, .18, .123), 'rim', fascia='lip')
        flank.box((0, 5.55, -3.092), (.92, .091, .188), 'lamp')
        h.attach(flank, basis(sign*90, 0).T)
        # End faces remain legible seen from the opposite hemisphere.
        cap = Part()
        cap.cover(0, 0, 4.86, 2.14, .35, 7.87, 8.04, 'recess', 'lip', .085)
        cap.box((0, 0, -8.07), (2.66, 1.04, .06), 'grille')
        for edge in (-1, 1):
            cap.box((edge*1.885, 0, -8.07), (.19, 1.255, .06), 'rail')
        h.attach(cap, basis(0, sign*90).T)
    collector = Part()
    collector.cover(0, 0, 5.22, 14.81, .73, 1.35, 1.61, 'recess', 'rim', .14)
    for x in (-1.68, 0, 1.68):
        collector.cover(x, 0, 1.4, 12.92, .49, 1.61, 1.76, 'wall', 'lip', .07)
        collector.box((x, 0, -1.78), (.345, 11.21, .04), 'rail')
    h.attach(collector, basis(180, 0).T)
    return h


def map_face(points, finish, is_dock):
    normal = np.cross(points[1]-points[0], points[2]-points[0])
    axis = int(np.argmax(np.abs(normal)))
    if abs(normal[axis]) < 1e-9:
        raise ValueError(f'degenerate {finish} face')
    # Project the complete polygon first, so the split of a cap introduces no UV seam.
    local = np.delete(points, axis, axis=1)
    span = np.ptp(local, axis=0)
    uv = (local - local.min(axis=0)) / span
    if is_dock:
        return .02 + .96*uv
    rect = WINDOWS.get(finish, (SIDE, END, PANEL if span[1] > span[0] else DETAIL)[axis])
    if finish == 'plate' and axis == 2 and span[1] > 8:
        rect = LEAVES[int(points[:, 0].mean() > 0)]
    x, y, right, bottom = rect
    if (right-x > bottom-y) != (span[0] > span[1]):
        uv = uv[:, ::-1]
    uv[:, 1] = 1. - uv[:, 1]
    mapped = (np.array([x, y])+.5 + uv*np.array([right-x-1, bottom-y-1])) / 1024
    mapped[:, 1] = 1. - mapped[:, 1]  # forge:obj flip_v
    return mapped


def write(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(data.rstrip()+'\n', encoding='utf8', newline='\n')


def export_obj(root: Path, name: str, part: Part):
    is_dock = name == 'starforge_dock'
    material = 'foundry' if is_dock else 'starforge'
    points = np.asarray(part.points)
    lines = [f'mtllib {material}.mtl', f'o {name}']
    lines.extend(f'v {x:.6f} {y:.6f} {z:.6f}' for x, y, z in points)
    indices, faces, active = {}, [], None
    count = 0
    for polygon, finish in zip(part.faces, part.finishes, strict=True):
        if finish != active:
            faces.append('usemtl '+finish)
            active = finish
        uv = map_face(points[list(polygon)], finish, is_dock)
        corners = []
        for vertex, coord in zip(polygon, uv, strict=True):
            key = f'{coord[0]:.8f} {coord[1]:.8f}'
            index = indices.setdefault(key, len(indices)+1)
            corners.append(f'{vertex+1}/{index}')
        if len(corners) < 4 or len(corners) % 2:
            raise ValueError('Expected a convex face with an even number of vertices')
        for i in range(1, len(corners)-2, 2):
            faces.append('f ' + ' '.join([corners[0], *corners[i:i+3]]))
            count += 1
    lines.extend('vt '+key for key in indices)
    write(root/OBJECTS/(name+'.obj'), '\n'.join(lines+faces))
    # The baked sprite only carries UVs. The shader loads all three maps at model resolution.
    definition = dict(parent='minecraft:block/block', ambientocclusion=False, loader='forge:obj',
                      model=f'gt_shanhai:{OBJECTS.as_posix()}/{name}.obj', flip_v=True, automatic_culling=False,
                      emissive_ambient=True, textures={'particle': '#steel', 'steel':
                                                      'gt_shanhai:block/multiblock/stellar_foundry/cast_steel'})
    write(root/BLOCKS/(name+'.json'), json.dumps(definition, indent=2))
    return dict(vertices=len(points), quads=count, bounds=np.round([points.min(0), points.max(0)], 6).tolist())


def export(output: Path):
    # Retain the three material files byte for byte and record exactly which PNGs were mapped.
    maps = {key: hashlib.sha256((ASSETS/TEXTURES/f'starforge_{key}.png').read_bytes()).hexdigest()
            for key in ('diffuse', 'normal', 'specular')}
    materials = []
    for name, (tint, emission) in FINISHES.items():
        # Forge truncates 15 * Ka. Six decimal places would demote the 11/15 lamps to level 10.
        ambient = ' '.join([f'{emission/15:.9f}']*3)
        diffuse = ' '.join(f'{v/255:.6f}' for v in bytes.fromhex(tint))
        materials.extend([f'newmtl {name}', 'Kd '+diffuse, 'Ka '+ambient,
                          'map_Kd #steel', 'forge_TintIndex -1', ''])
    hull = chamber()
    ports = Part()
    dock(ports)
    if not set(hull.finishes) <= FINISHES.keys():
        raise ValueError('Unknown chamber finish')
    write(output/OBJECTS/'starforge.mtl', '\n'.join(materials))
    record = {'material_source': 'Star Wars: Dawn of the Kuat', 'workshop_id': '2461014769',
              'png_sha256': maps, 'geometry': 'GTSH reference-image chamber and GT service dock',
              'chamber': export_obj(output, 'starforge', hull),
              'dock': export_obj(output, 'starforge_dock', ports)}
    write(output/OBJECTS/'starforge-source.json', json.dumps(record, indent=2))
    return record


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--output', type=Path, default=ASSETS)
    print(json.dumps(export(parser.parse_args().output), indent=2))
