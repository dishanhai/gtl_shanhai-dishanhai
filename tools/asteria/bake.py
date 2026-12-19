"""Bake ASTERIA from the R5 design data. Run with Python 3.11+, NumPy and Pillow."""
import argparse
import gzip
import io
import json
from pathlib import Path
import struct
import zipfile
import zlib

import numpy as np
from PIL import Image, PngImagePlugin

from erosion import excavation


ROOT = Path(__file__).resolve().parents[2]
DESIGN = ROOT / "design/asteria/R5"
ASSETS = ROOT / "src/main/resources/assets/gt_shanhai/asteria"
MATERIALS = (
    "alloy argent atrium aurum baffle basalt carbon cell chevron coil conduit fin foil gravity helm "
    "iris lode melt optic plating port quartz rivet shell silica skin slate spar spinel stone strip vent"
).split()
GLASS = MATERIALS.index("quartz")
PANEL_Z = 142
# Normal, image-right and image-up for each face in shader order.
FRAMES = np.array([
    ((0, 0, 1), (1, 0, 0), (0, 1, 0)),
    ((1, 0, 0), (0, 0, -1), (0, 1, 0)),
    ((0, 0, -1), (-1, 0, 0), (0, 1, 0)),
    ((-1, 0, 0), (0, 0, 1), (0, 1, 0)),
    ((0, 1, 0), (1, 0, 0), (0, 0, -1)),
    ((0, -1, 0), (1, 0, 0), (0, 0, 1)),
], dtype=np.int32)
FACE = np.dtype([("xyz", ">i2", 3), ("face", "u1"), ("material", "u1"),
                 ("base", ">u2"), ("speed", "u1"), ("ao", "u1"),
                 ("start", ">u2"), ("end", ">u2")])
CELL = np.dtype([("xyz", "i1", 3), ("material", "u1"), ("end", ">u2")])
BLOCK = np.dtype([("xyz", ">i2", 3), ("material", "u1")])
REACH = 12


def layout(mask):
    """Eight adjacency bits to TL, TR, BR, BL corner tile selectors."""
    corners = []
    for i in range(4):
        a, b = (mask >> i) & 1, (mask >> ((i+1) % 4)) & 1
        horizontal, vertical = (a, b) if i % 2 == 0 else (b, a)
        diagonal = (mask >> (4+i)) & 1
        corners.append(1 if horizontal and vertical and diagonal else
                       4 if horizontal and vertical else 2 if vertical else 3 if horizontal else 0)
    return tuple(corners)


STATES = sorted(set(map(layout, range(256))))
STATE_MAP = np.array([STATES.index(layout(i)) for i in range(256)])


def sprites(textures, key, count):
    with Image.open(textures / f"{key}.png") as image:
        if image.size != (16, count*16):
            raise ValueError(f"Bad sprite dimensions for {key}")
        base = np.asarray(image.convert("RGBA")).reshape(count, 16, 16, 4)
    path = textures / f"{key}_ctm.png"
    if not path.is_file():
        return base, False
    with Image.open(path) as image:
        if image.size != (32, count*32):
            raise ValueError(f"Bad corner dimensions for {key}")
        source = np.asarray(image.convert("RGBA")).reshape(count, 32, 32, 4)
    images = np.tile(base, (len(STATES), 1, 1, 1, 1))
    for n, corners in enumerate(STATES):
        for tile, (x, y) in zip(corners, ((0, 0), (8, 0), (8, 8), (0, 8))):
            if tile:
                u, v = x+16*((tile-1) % 2), y+16*((tile-1)//2)
                images[n, :, y:y+8, x:x+8] = source[:, v:v+8, u:u+8]
    return images.reshape(-1, 16, 16, 4), True


def atlas(motion):
    textures = DESIGN / "Asteria-Motion/assets/asteria_draft/textures/block"
    tiles = np.zeros((128*128, 16, 16, 4), dtype=np.uint8)
    index = []
    offset = 0
    for key in MATERIALS:
        speed = motion["ticksPerSpriteFrame"].get(key, 0)
        frames = 16 if speed else 1
        batch, connected = sprites(textures, key, frames)
        tiles[offset:offset+len(batch)] = batch
        index.append((offset, speed, frames if connected else 0))
        offset += len(batch)
    raster = tiles.reshape(128, 128, 16, 16, 4).transpose(0, 2, 1, 3, 4)
    # PNG filter 0 keeps repeated CTM corners byte-identical across neighboring tiles.
    rows = np.pad(raster.reshape(2048, -1), ((0, 0), (1, 0)))
    image = io.BytesIO()
    image.write(b"\x89PNG\r\n\x1a\n")
    PngImagePlugin.putchunk(image, b"IHDR", struct.pack(">IIBBBBB", 2048, 2048, 8, 6, 0, 0, 0))
    PngImagePlugin.putchunk(image, b"IDAT", zlib.compress(rows, 9))
    PngImagePlugin.putchunk(image, b"IEND")
    return image.getvalue(), np.array(index, dtype=np.int32)


def rays(count):
    """First-hit samples on a cosine-weighted hemisphere, one octant here."""
    steps = np.arange(1, REACH+1)
    for i in range(count):
        phi = ((.5 + .6180339887498949*i) % 1.) * np.pi/4
        r = np.sqrt((i+.5)/count)
        direction = np.array([np.sqrt(1-r*r), r*np.cos(phi), r*np.sin(phi)])
        distance = np.sort((steps[:, None]/direction).ravel())
        distance = distance[distance < REACH]
        offsets = np.floor(distance[:, None]*direction + 1.e-9).astype(np.int32)
        fade = (1-(distance/REACH)**2)**2 * (.74 + .26*np.exp(-(distance/3)**2))
        weight = np.rint(255*fade).astype(np.uint8)
        yield offsets[weight > 0], weight[weight > 0]


RAYS = list(rays(24))


def ambient(solid, outside, normal, u, v):
    """Average the original R5 corner occlusion into one unsigned byte per face."""
    corners = outside[:, None] + np.array([-u, 0, -v, -u-v], dtype=np.int32)
    unique, inverse = np.unique(corners.ravel(), return_inverse=True)
    shade = np.zeros(len(unique), dtype=np.uint16)
    for du in (-u, u):
        for dv in (-v, v):
            q = unique + (u if du == u else 0) + (v if dv == v else 0)
            blocked = solid[q]
            shade[blocked] += len(RAYS)*2*255
            q = q[~blocked]
            total = np.zeros(len(q), dtype=np.uint16)
            hit = np.empty(len(q), dtype=np.uint8)
            for basis in ([normal, du, dv], [normal, dv, du]):
                for offsets, opacity in RAYS:
                    hit.fill(0)
                    for step, weight in zip(offsets @ basis, opacity):
                        np.maximum(hit, solid[q+step]*weight, out=hit)
                    total += hit
            shade[~blocked] += total
    visibility = 1. - (.75/(len(RAYS)*8*255))*shade.astype(np.float32)
    return np.rint(255*visibility[inverse].reshape(-1, 4).mean(1))


def cut_ambient(life, outside, normal, u, v, phase):
    """Probe neighboring ledges at the midpoint of a newly exposed face's life."""
    shade = np.zeros(len(outside), dtype=np.float32)
    for step in (-u, u, -v, v):
        shade += .092*(life[outside+step] > phase)
        shade += .046*(life[outside+normal+step] > phase)
    for depth, weight in ((1, .085), (3, .055), (6, .045)):
        shade += weight*(life[outside+depth*normal] > phase)
    return np.rint(255*(1-shade))


def mesh(xyz, ids, end, tiles, dynamic):
    margin = REACH+3
    low = xyz.min(0) - margin
    grid = np.full(xyz.max(0)-low+margin+1, -1, dtype=np.int8)
    strides = np.array(grid.strides, dtype=np.int32)
    pos = (xyz-low) @ strides
    flat = grid.ravel()
    flat[pos] = ids
    if np.count_nonzero(flat >= 0) != len(pos):
        raise ValueError("Duplicate voxel")
    solid = (flat >= 0) & (flat != GLASS)
    if dynamic:
        life = np.zeros(len(flat), dtype=np.uint16)
        life[pos] = end
    layers = []
    for face, (normal, u, v) in enumerate(FRAMES @ strides):
        neighbor = flat[pos+normal]
        if dynamic:
            # The later of two neighbors owns their separating face. Its lifetime
            # is exactly the interval between those two voxels disappearing.
            start = life[pos+normal]
            keep = start < end
        else:
            keep = (neighbor < 0) | ((neighbor == GLASS) & (ids != GLASS))
        index = pos[keep]
        mat = ids[keep]
        records = np.zeros(len(index), dtype=FACE)
        records["xyz"] = xyz[keep]
        records["face"] = face
        records["material"] = mat
        base, speed, span = tiles[mat].T
        if span.any():
            flags = np.zeros(len(index), dtype=np.uint8)
            for bit, step in enumerate((-u, v, u, -v, v-u, v+u, u-v, -v-u)):
                flags |= (flat[index+step] == mat).astype(np.uint8) << bit
            base += span*STATE_MAP[flags]
        records["base"] = base
        records["speed"] = speed
        records["end"] = end[keep]
        if dynamic:
            records["start"] = start[keep]
        exterior = records["start"] == 0
        records["ao"][exterior] = ambient(solid, index[exterior]+normal, normal, u, v)
        if dynamic:
            hidden = ~exterior
            mid = (records["start"][hidden].astype(int) + records["end"][hidden])//2
            records["ao"][hidden] = cut_ambient(life, index[hidden]+normal, normal, u, v, mid)
        layers.append(records)
    # concatenate() otherwise normalizes the wire fields to host byte order.
    faces = np.concatenate(layers, dtype=FACE)
    if dynamic:
        faces = faces[np.lexsort((faces["end"], faces["start"]))]
    return faces


def packed(magic, records):
    if records.dtype != {b"ASR1": FACE, b"ASD1": CELL, b"ASB1": BLOCK}[magic]:
        raise ValueError("Incorrect on-disk byte order")
    raw = struct.pack(">4sI", magic, len(records)) + records.tobytes()
    stream = io.BytesIO()
    with gzip.GzipFile(fileobj=stream, mode="wb", mtime=0, compresslevel=6) as out:
        out.write(raw)
    return stream.getvalue()


def service_panel(xyz):
    """Match AsteriaLayout's frontmost projection in both the blueprint and terminal."""
    x, y, z = xyz.T
    panel = {}
    for i in np.flatnonzero((abs(x) <= 4) & (abs(y+11) <= 1) & (z >= PANEL_Z)):
        cell = x[i], y[i]
        if cell not in panel or z[i] > z[panel[cell]]:
            panel[cell] = i
    if len(panel) != 27 or z[panel[0, -11]] != PANEL_Z:
        raise ValueError("Incomplete bridge front")
    return panel.pop((0, -11)), list(panel.values())


def bridge(tiles):
    rows = json.loads(gzip.decompress((DESIGN.parent/"GTSH/bridge-v3/field.json.gz").read_bytes()))
    xyz = np.array([r[:3] for r in rows], dtype=np.int32)
    ids = np.array([MATERIALS.index(r[3]) for r in rows], dtype=np.uint8)
    _, sockets = service_panel(xyz)
    ids[sockets] = MATERIALS.index("plating")
    faces = mesh(xyz, ids, np.full(len(rows), 65535, dtype=np.uint16), tiles, False)
    # Standalone views need the complete bridge. The world pass omits the ASB1 service panel.
    glass = faces["material"] == GLASS
    yield "bridge.bin.gz", packed(b"ASR1", faces[~glass])
    yield "windows.bin.gz", packed(b"ASR1", faces[glass])


def bake():
    motion = json.loads((DESIGN/"motion.json").read_bytes())
    image, tiles = atlas(motion)
    yield "atlas.png", image
    yield from bridge(tiles)
    with zipfile.ZipFile(DESIGN/"parts.zip") as archive:
        for key in ("asteroid", "capture", "equator", "oblique"):
            rows = json.loads(archive.read(key+".json"))
            if len(rows) != motion["parts"][key]:
                raise ValueError(f"Unexpected block count in {key}")
            xyz = np.asarray([r[:3] for r in rows], dtype=np.int32)
            ids = np.asarray([MATERIALS.index(r[3]) for r in rows], dtype=np.uint8)
            del rows
            dynamic = key == "asteroid"
            if dynamic:
                if xyz.min() < -48 or xyz.max() >= 48 or np.any(tiles[ids, 2]):
                    raise ValueError("Expected unconnected asteroid materials inside the 96-cell targeting grid")
                end = excavation(xyz, ids, MATERIALS, motion)
                cells = np.empty(len(xyz), dtype=CELL)
                cells["xyz"], cells["material"], cells["end"] = xyz, ids, end
                yield "depletion.bin.gz", packed(b"ASD1", cells)
            else:
                end = np.full(len(xyz), 65535, dtype=np.uint16)
            faces = mesh(xyz, ids, end, tiles, dynamic)
            if key == "equator":
                glass = faces["material"] == GLASS
                yield "equator_glass.bin.gz", packed(b"ASR1", faces[glass])
                faces = faces[~glass]
            yield key+".bin.gz", packed(b"ASR1", faces)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="Regenerate in memory and compare every file")
    args = parser.parse_args()
    if not args.check:
        ASSETS.mkdir(parents=True, exist_ok=True)
    for filename, data in bake():
        dest = ASSETS/filename
        if args.check:
            if dest.read_bytes() != data:
                raise ValueError(f"Stale asset {filename}")
        else:
            dest.write_bytes(data)
        print(filename, len(data), flush=True)


if __name__ == "__main__":
    main()
