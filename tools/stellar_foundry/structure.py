"""Build the GT structure from an actual Builder MCP round trip (Java 1.20.1)."""
import argparse
from collections import Counter, deque
import gzip
import json
import math
from pathlib import Path
import re
import sys

import nbtlib as nbt
import numpy as np

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / 'tools'))
from chaos.builder import Builder

NAME = 'stellar_foundry'
# Builder's controller / hatch markers use real casings from its GTCEu catalog.
MATERIAL = {
    'X': 'gtceu:uev_machine_casing', 'H': 'gtceu:uv_hermetic_casing',
    'N': 'gt_shanhai:stellar_foundry_armor', 'R': 'gtceu:robust_machine_casing',
    'G': 'gt_shanhai:stellar_foundry_grating', 'P': 'gtceu:tungstensteel_pipe_casing',
    'K': 'gtceu:tungstensteel_gearbox', 'C': 'gtceu:fusion_coil',
    'W': 'gt_shanhai:stellar_foundry_emitter', 'T': 'gt_shanhai:stellar_foundry_exchanger',
    'S': 'gt_shanhai:stellar_foundry_collector', 'F': 'gtceu:fusion_glass',
    'D': 'gt_shanhai:stellar_foundry_die', 'B': 'gt_shanhai:stellar_foundry_bed',
}
RADIUS = 34
POLAR_Y = -45
CONTROLLER = (0, POLAR_Y, -13)
# Latitude, distance to centre, width, length. Local -Z faces away from the star.
BANKS = [(13, 39, 8.4, 22), (-34, 39, 7.2, 16)]


def workshop(mod):
    """Read only attachment positions. No Paradox meshes or textures go into the pack."""
    definition = (mod / 'common/megastructures/zz_e_neutronium_gigaforge.txt').read_text('utf-8-sig')
    asset = (mod / 'gfx/models/ships/megastructures/neutronium_gigaforge/giga_neutronium_forge.asset').read_text('utf-8-sig')
    entity = re.search(r'(?m)^neutronium_gigaforge_3\s*=\s*\{\s*entity\s*=\s*"([^"]+)"', definition)[1]
    bodies = {re.search(r'name\s*=\s*"([^"]+)"', body)[1]: body
              for body in re.split(r'(?m)^entity\s*=\s*\{', asset)[1:]}

    def locators(name):
        body = bodies[name]
        positions = dict(re.findall(r'locator\s*=\s*\{\s*name\s*=\s*"(\w+)"\s*position\s*=\s*\{([^}]+)', body))
        for key, child in re.findall(r'attach\s*=\s*\{\s*(\w+)\s*=\s*"(\w+)"', body):
            yield child, tuple(map(float, positions[key].split()))

    main = list(locators(entity))
    pole = next(y for child, (_, y, _) in main if child == 'neutronium_gigaforge_core_entity')
    scale = POLAR_Y / pole
    drill = next(round(y * scale) for child, (_, y, _) in main if child == 'neutronium_drill_entity')
    rings = sorted(round(y * scale) for child, (_, y, _) in main if child == 'neutronium_ring_entity')
    ring = 'neutronium_ring_entity'
    multiplier = float(re.search(r'(?m)^\s*scale\s*=\s*([\d.]+)', bodies[ring])[1])
    mounts = [(x, z) for child, (x, _, z) in locators(ring) if child == 'ringworld_sphere_tech_entity']
    angles = [round(math.degrees(math.atan2(x, z))) % 360 for x, z in mounts]
    radius = round(math.hypot(*mounts[0]) * multiplier * abs(scale), 2)
    if sorted(angles) != list(range(0, 360, 30)) or (rings, drill, radius) != ([-46, -45, -44], -36, 11.25):
        raise ValueError('Workshop layout changed. Review the die, collars and clearances first.')
    return sorted(angles), rings, drill, radius


def chamber(grid, clearance, angle, bank):
    latitude, distance, width, length = bank
    yaw, pitch = map(math.radians, (angle, latitude))
    s, c = math.sin(yaw), math.cos(yaw)
    u, v = math.sin(pitch), math.cos(pitch)
    h = length / 2
    center = (s * distance * v, distance * u, -c * distance * v)
    for x in range(round(center[0]) - 13, round(center[0]) + 14):
        for z in range(round(center[2]) - 13, round(center[2]) + 14):
            across, radial = x*c + z*s, x*s - z*c
            a = abs(across)
            if a > width/2 + 1: continue
            for y in range(round(center[1]) - 13, round(center[1]) + 14):
                along = y*v - radial*u
                face = radial*v + y*u - distance
                end = h - abs(along)
                if end < -1 or abs(face) > 4.5: continue
                pos = (x, y, z)
                if face > 1.8:
                    clearance.add(pos)
                    continue
                # Shoulder chamfers, recessed exhaust throats and paired edge spars.
                edge = width/2 - a
                if min(end, edge) < 0 or end+edge < 1.5 or face < -2.2: continue
                if edge < .8 and (abs(face) > 1.35 or 1 < end < 2.3): continue
                if end < 1.1 and abs(face) > 1.25: continue
                if face < -1.2 and edge < 1.4: continue
                if face < -1.2:
                    symbol = 'C' if a < .7 and abs(along) < h*.55 else 'G'
                    if end < 2.5: symbol = 'K'
                elif edge < 1:
                    symbol = 'R' if end > 2 else 'K'
                elif face > .7:
                    symbol = 'N'
                    if a < .62: symbol = 'W' if along > -.5 else 'G'
                    if a > 2.25 and end < 3: symbol = 'R'
                    if end < 1.8 and a < 1.7: symbol = 'T'
                elif end < 1.2:
                    symbol = 'P' if a > 1.4 else 'G'
                elif edge < 1.8:
                    symbol = 'P' if end > 3 and abs(face) < .52 else 'N'
                elif abs(face) < .66 and a < 1.5:
                    symbol = 'P' if a < .54 else 'G'
                else:
                    symbol = 'N' if face >= 0 else 'R'
                if pos in grid: raise ValueError(('overlap', pos))
                grid[pos] = symbol


def pole(grid, clearance, rings, drill, radius):
    # The source's 250:200 hub / extractor axis points down to put all ports on one fascia.
    for x in range(-13, 14):
        for z in range(-13, 14):
            r = math.hypot(x, z)
            sector = abs((math.degrees(math.atan2(x, -z))+15) % 30 - 15)
            if abs(r-radius) <= (1.5 if sector < 8 else .86):
                for y in rings:
                    grid[x,y,z] = ('K' if sector < 4 else 'P') if y == POLAR_Y else ('R' if sector < 8 else 'N')
            if 3 < r < radius and sector < 4.6:
                grid[x,POLAR_Y,z] = 'P'
                grid[x,POLAR_Y-1,z] = 'R'
            if r < 4.6:
                for y in range(POLAR_Y-3, POLAR_Y+3):
                    if (y == POLAR_Y-3 or y == POLAR_Y+2) and r > 3.3: continue
                    grid[x,y,z] = 'N' if r > 3.2 else ('K' if y == POLAR_Y else 'R')
                for y in range(POLAR_Y+3,drill+1):
                    if r <= (2.6 if y in (drill,drill-2) else 1.7):
                        grid[x,y,z] = 'S' if y == drill else ('C' if y == drill-2 else 'P')
            if abs(x) <= 8 and -10 <= z <= -4:
                for y in range(POLAR_Y-1,POLAR_Y+1):
                    grid[x,y,z] = 'N' if y < POLAR_Y else 'R'
                if z == -7:
                    grid[x,POLAR_Y,z] = 'B' if abs(x) <= 6 else 'G'
                elif z in (-8, -6):
                    grid[x,POLAR_Y,z] = 'P'
                if abs(x) >= 7:
                    grid[x,POLAR_Y+1,z] = 'D' if z in (-9,-5) else 'N'
                    if z in (-9,-5): grid[x,POLAR_Y+2,z] = 'W'
                if abs(x) <= 6 and -9 <= z <= -5:
                    # Recess the top collar under the transfer bed.
                    grid.pop((x,POLAR_Y+1,z), None)
                    for y in range(POLAR_Y+1, POLAR_Y+6):
                        clearance.add((x,y,z))
            if abs(x) <= 6 and -13 <= z <= -10:
                for y in range(POLAR_Y-1,POLAR_Y+2):
                    grid[x,y,z] = 'N' if y == POLAR_Y else 'R'
                if abs(x) < 6: grid[x,POLAR_Y+1,z] = 'F'
    for x in range(-5,6):
        grid[x, POLAR_Y, -13] = 'X' if x == 0 else 'H'
    # Keep the controller accessible. Pipes, buses and cables need the cells in front of H.
    clearance.add((0, POLAR_Y, -14))


def design(layout):
    angles, rings, drill, radius = layout
    grid, clearance = {}, set()
    for angle in angles:
        for bank in BANKS: chamber(grid, clearance, angle, bank)
    pole(grid, clearance, rings, drill, radius)
    if clearance.intersection(grid): raise ValueError('Obstructed casting path')
    return grid, clearance


def solid_parts(grid):
    unseen = set(grid)
    parts = []
    while unseen:
        queue = deque([unseen.pop()])
        size = 0
        while queue:
            x,y,z = queue.popleft()
            size += 1
            for cell in ((x+1,y,z),(x-1,y,z),(x,y+1,z),(x,y-1,z),(x,y,z+1),(x,y,z-1)):
                if cell in unseen:
                    unseen.remove(cell)
                    queue.append(cell)
        parts.append(size)
    return sorted(parts)


def builder(grid, folder, url):
    client = Builder(url)
    created = client.rpc('tools/call', {'name': 'new_project', 'arguments': {
        'name': '恒星铸造厂 · Stellar Foundry', 'minecraft_version': '1.20.1'}})
    if created.get('isError'):
        raise RuntimeError(created['content'])
    scene = client.call('get_scene')['structuredContent']
    assert scene['dataVersion'] == 3465 and scene['blockCount'] == 0
    blocks = [{'pos': list(pos), 'state': MATERIAL[key]} for pos,key in sorted(grid.items())]
    for start in range(0,len(blocks),8000):
        client.call('set_blocks', blocks=blocks[start:start+8000])
    placed = client.call('get_scene')['structuredContent']
    assert placed['projectId'] == scene['projectId'] and placed['blockCount'] == len(grid)
    for ext in ('nbt','litematic'):
        path = folder / (NAME+'.'+ext)
        client.call('save_project',path=str(path.resolve()))
        assert path.is_file()
    client.view(folder,'blocks', projection='orthographic', position=[56,27,-158], target=[0,-4,0])
    client.view(folder,'polar', projection='perspective', position=[8,-39,-40], target=[0,-44,-9])
    client.call('release_project')


def read_builder(path):
    data = nbt.load(path)
    assert int(data['DataVersion']) == 3465
    palette = {key: symbol for symbol,key in MATERIAL.items()}
    names = [str(v['Name']) for v in data['palette']]
    cells = {}
    for block in data['blocks']:
        key = names[int(block['state'])]
        if key == 'minecraft:air': continue
        xyz = tuple(map(int,block['pos']))
        if xyz in cells: raise ValueError(('repeated Builder cell', xyz))
        cells[xyz] = palette[key]
    anchor, = (p for p,v in cells.items() if v == 'X')
    offset = tuple(a-b for a,b in zip(anchor,CONTROLLER))
    return {tuple(x-o for x,o in zip(pos,offset)): key for pos,key in cells.items()}


def output(grid, clearance, angles, folder):
    pad = RADIUS + 1
    xz = max(max(abs(x),abs(z)) for x,_,z in grid.keys() | clearance)
    bottom = min(y for _,y,_ in grid)
    origin = np.array([xz,-bottom,xz])
    size = [2*xz+1,pad-bottom+1,2*xz+1]
    width,height,depth = size
    # [z][y][x] is shared by GTBSS and the RIGHT, UP, BACK pattern.
    cells = np.full((depth,height,width),' ',dtype='U1')
    z,y,x = np.ogrid[-xz:xz+1,bottom:pad+1,-xz:xz+1]
    cells[x*x+y*y+z*z <= pad*pad] = '.'
    for pos in clearance:
        ix,iy,iz = origin+pos
        cells[iz,iy,ix] = '.'
    for pos,symbol in grid.items():
        ix,iy,iz = origin+pos
        if cells[iz,iy,ix] != ' ': raise ValueError(('collision',pos))
        cells[iz,iy,ix] = symbol
    rows = [[''.join(row) for row in layer] for layer in cells]
    metadata = dict(format_version=1,id='gt_shanhai:stellar_foundry',size=size,
                    direction=['right','up','back'],front='north',center=origin.tolist(),
                    controller=(origin+CONTROLLER).tolist(),radius=RADIUS,azimuth=angles,banks=BANKS,
                    palette={k:{'Name': v} for k,v in MATERIAL.items() if k != 'X'})
    data = json.dumps(metadata,indent=2)[:-2]+',\n  "aisles": [\n'
    data += ',\n'.join('    '+json.dumps(layer,separators=(',',':')) for layer in rows)+'\n  ]\n}\n'
    (folder/'stellar_foundry.json').write_text(data, encoding='utf8', newline='\n')
    # Sponge v2 uses x + z*width + y*width*length. Air is index 0, all indices fit one byte.
    names = ['minecraft:air','minecraft:diamond_block','minecraft:diamond_ore',*list(MATERIAL.values())[2:]]
    raw = np.zeros((height,depth,width),dtype='uint8')
    for i,symbol in enumerate(MATERIAL,1):raw[cells.transpose(1,0,2)==symbol]=i
    tags = dict(Version=nbt.Int(2),DataVersion=nbt.Int(3465),Width=nbt.Short(width),
                Height=nbt.Short(height),Length=nbt.Short(depth),Offset=nbt.IntArray(-origin-CONTROLLER),
                PaletteMax=nbt.Int(len(names)),Palette=nbt.Compound({n:nbt.Int(i) for i,n in enumerate(names)}),
                BlockData=nbt.ByteArray(raw.flatten()),BlockEntities=nbt.List[nbt.Compound]())
    with gzip.GzipFile(str(folder/'stellar_foundry.schem'), 'wb', mtime=0) as out:
        nbt.File(tags,root_name='Schematic').write(out)
    print('GTBSS',size,'center',origin.tolist(),'air',np.sum(cells=='.'), 'solids',len(grid),Counter(grid.values()))


def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('workshop', type=Path, help='Gigastructural Engineering & More workshop folder')
    parser.add_argument('output', type=Path, help='New empty output folder')
    parser.add_argument('--url', default='http://127.0.0.1:38741/mcp')
    args=parser.parse_args()
    layout=workshop(args.workshop)
    grid, clearance = design(layout)
    parts=solid_parts(grid)
    print('connected parts',parts,flush=True)
    assert len(parts)==25 and min(parts)>150
    args.output.mkdir(parents=True,exist_ok=False)
    builder(grid,args.output,args.url)
    placed = read_builder(args.output/'stellar_foundry.nbt')
    assert placed==grid
    output(placed,clearance,layout[0],args.output)


if __name__=='__main__':main()
