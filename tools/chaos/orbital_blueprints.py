"""Export SVG views from the registered voxel palette and generated 16 px textures."""

import argparse
from base64 import b64encode
from collections import defaultdict
from itertools import groupby
from pathlib import Path
from xml.sax.saxutils import escape

from orbital import OrbitalStructure
from orbital_assets import ACCENTS, DIRECTIONS, SIX_FACE, draw, png
from geometry import definition


def svg(path, title, width, height, content):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(
        f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {width} {height}">\n'
        f'<title>{escape(title)}</title><rect width="100%" height="100%" fill="#121c29"/>\n'
        f'<g font-family="sans-serif" fill="#d5deea">{content}</g>\n</svg>\n', encoding="utf-8")


def project(model, axes, filter_cell, displacement):
    screen = {}
    for p, (_, material, part, _) in model.cells.items():
        if not filter_cell(p, part):
            continue
        x,y,z = p
        oriented = displacement(p,part)
        h,v,depth = (sum(a*b for a,b in zip(axis, oriented)) for axis in axes)
        key = round(h), -round(v)
        if key not in screen or depth > screen[key][0]:
            screen[key] = depth, material
    bounds = [(min(p[i] for p in screen), max(p[i] for p in screen)) for i in (0,1)]
    left,top = bounds[0][0], bounds[1][0]
    width,height = (hi-lo+1 for lo,hi in bounds)
    factor = max(1, 580//max(width,height))
    rows = defaultdict(list)
    for (u,v), (_,m) in screen.items():
        rows[v,m].append(u)
    by_material = defaultdict(list)
    for (v,material), columns in sorted(rows.items()):
        for _, group in groupby(enumerate(sorted(columns)), lambda offset: offset[1]-offset[0]):
            cells = tuple(group)
            x,y = (cells[0][1]-left)*factor, (v-top)*factor
            run = len(cells)*factor
            by_material[material].append(f"M{x} {y}h{run}v{factor}h-{run}z")
    content = "\n".join(f'<path fill="{model.palette[m][1]}" d="{"".join(paths)}"/>'
                         for m,paths in by_material.items())
    return width*factor, height*factor, content


def architecture(root, model):
    top = ((1,0,0),(0,0,-1),(0,1,0))
    front = ((1,0,0),(0,1,0),(0,0,1))
    side = ((0,0,-1),(0,1,0),(1,0,0))
    iso = ((1,0,-1),(-0.5,1,-0.5),(1,1,1))
    all_cells = lambda p, part: True
    ordinary = lambda p, part: p
    exploded = lambda p, part: (p[0], p[1]+(26 if part.startswith("dyson_shell_2_") else
                                            -26 if part.startswith("dyson_shell_0_") else 0), p[2])
    views = {
        "overview_isometric": (iso, all_cells, ordinary),
        "top_view": (top, all_cells, ordinary), "front_view": (front, all_cells, ordinary),
        "side_view": (side, all_cells, ordinary), "cross_section": (front, lambda p,_: p[2]==0, ordinary),
        "exploded_view": (iso, all_cells, exploded),
        "star_ring_layout": (top, lambda _, part: part.endswith("_ring"), ordinary),
        "compute_cluster": (iso, lambda _, part: part == "compute_1_+1_0", ordinary),
        "dyson_node": (iso, lambda _, part: part == "dyson_node_0", ordinary),
        "dyson_shell": (iso, lambda _, part: part == "dyson_shell_2_0", ordinary),
        "matter_capture": (iso, lambda _, part: part == "matter_capture_0", ordinary),
        "microcosm_confinement": (iso, lambda _, part: part.startswith(("microcosm_","extraction_")), ordinary),
    }
    for name, (axis, predicate, transform) in views.items():
        width,height,paths = project(model,axis,predicate,transform)
        label = name.replace("_"," ").title()
        content = (f'<text x="16" y="27" font-size="16">Chaos Computation · {label}</text>\n'
                   f'<g shape-rendering="crispEdges" transform="translate(16 44)">{paths}</g>')
        svg(root / "architecture" / (name+".svg"), label,max(340,width+32),height+60,content)


def material_views(root):
    def tile(x,y,size,pixels):
        encoded = b64encode(png(pixels)).decode("ascii")
        return (f'<image x="{x}" y="{y}" width="{size}" height="{size}" '
                f'style="image-rendering:pixelated" href="data:image/png;base64,{encoded}"/>')

    rows = definition("orbital-devices")
    content = []
    for i,(device,(family,color,_,*names)) in enumerate(rows.items()):
        x,y = 20+(i%7)*132,48+(i//7)*104
        img = draw(device,family,color,"north" if device in SIX_FACE else "all")
        content.append(tile(x,y,64,img.image))
        content.append(f'<text x="{x}" y="{y+82}" font-size="11">{escape(names[0])}</text>')
    svg(root / "materials/texture_atlas_16px.svg","All 28 equipment surfaces",960,480,"\n".join(content))
    content = []
    for y,key in enumerate(("matrix","controller","converter","capture","decomposer")):
        family,color,*_ = rows[key]
        for x,face in enumerate(DIRECTIONS):
            position = 108+72*x
            content.append(tile(position,26+y*68,48,draw(key,family,color,face).image))
            if y == 0:
                content.append(f'<text x="{position}" y="18" font-size="12">{face}</text>')
        content.append(f'<text x="12" y="{54+y*68}" font-size="12">{key}</text>')
    svg(root / "materials/block_face_designs.svg","Directional faces",565,382,"\n".join(content))
    content = []
    for y,key in enumerate(("armor","deck","data_bus","vacuum_duct","matter_duct","exchange")):
        family,color,*_ = rows[key]
        for x in range(6):
            content.append(tile(138+x*48,18+y*49,48,draw(key,family,color,"all").image))
        content.append(f'<text x="12" y="{45+y*49}" font-size="12">{key}</text>')
    svg(root / "materials/connected_textures.svg","Continuous 16 px device bands",450,322,"\n".join(content))
    content = []
    for y,key in enumerate(("matrix","extractor","phase_crystal","capture")):
        family,color,*_ = rows[key]
        image = draw(key,family,color,"north")
        content.append(tile(124,22+y*65,48,image.image))
        content.append(tile(202,22+y*65,48,image.mask))
        content.append(f'<text x="12" y="{51+y*65}" font-size="12">{key}</text>'
                       f'<rect x="265" y="{43+y*65}" width="28" height="4" fill="{ACCENTS[family]}"/>')
    svg(root / "materials/emissive_states.svg","Base pixels and corresponding emissive masks",312,290,"\n".join(content))


def microcosm_views(root):
    layers = (
        (28,"Mechanical confinement","#9ea9bc"), (22,"Spacetime boundary","#b5a2e5"),
        (20.5,"Energy exchange","#d9bc86"), (20,"Deep-space background","#53647e"),
        (15,"Cosmic structures","#80d4ff"),
    )
    diagrams = {
        "microcosm_overview": ("Microcosm · Origin Core", True, True),
        "internal_cosmic_structure": ("Spatial distribution and filaments", False, False),
        "layer_cross_section": ("Functional layers and physical radii", True, False),
        "energy_extraction": ("Three-axis, six-port extraction", True, True),
    }
    for slug,(title,show_layers,show_axes) in diagrams.items():
        body = [f'<text x="20" y="32" font-size="17">{title}</text>']
        if show_layers:
            for i,(radius,label,color) in enumerate(layers):
                body.append(f'<circle cx="166" cy="176" r="{radius*4}" fill="none" stroke="{color}"/>')
                body.append(f'<text x="323" y="{113+i*33}" fill="{color}" font-size="14">{radius:g} m · {label}</text>')
        if not show_layers or slug == "microcosm_overview":
            body.append('<path d="M110 195Q150 110 205 139Q228 168 197 207M130 223Q173 160 210 185" fill="none" stroke="#6088b2" stroke-dasharray="3 2"/>')
            for x,y,r in ((110,195,4),(150,147,5),(205,139,6),(197,207,5),(130,223,4),(210,185,4)):
                body.append(f'<circle cx="{x}" cy="{y}" r="{r}" fill="#b5a2e5"/>')
        if show_axes:
            body.append('<path d="M166 70V45M272 176h26M166 282v25M60 176H34M95 246l-22 22M237 106l22-22" stroke="#d9bc86" stroke-width="4"/>')
            body.append('<text x="323" y="287" fill="#d9bc86" font-size="14">±X / ±Y / ±Z</text>')
        body.append('<text x="20" y="330" font-size="11" fill="#8a9ab1">Engineering schematic · the source is volumetric in game</text>')
        svg(root / "microcosm" / (slug+".svg"),title,570,354,"\n".join(body))
    rows = ["Unformed", "Dormant", "Confinement checks", "Calibrate boundary", "Connect extraction",
            "Synchronize Dyson nodes", "Establish causal reference", "Connect Computation Ring",
            "Synchronize Expansion Ring", "Synchronize clusters", "Stable · High · Limit",
            "Protected · Fault"]
    body = [f'<text x="24" y="{32+i*27}" font-size="15" fill="{("#b5a2e5" if i<6 else "#80d4ff" if i<11 else "#d9bc86")}">{text}</text>'
            for i,text in enumerate(rows)]
    svg(root / "microcosm/operating_states.svg","Facility state order",370,355,"\n".join(body))


def tooltip_views(root):
    cards = {
        "item_tooltip": ("Chaos Computation Matrix", "#80d4ff", ("Engineering purpose", "Shift · Engineering details", "Ctrl · Structural affiliation")),
        "jade_tooltip": ("Chaos Computation Controller", "#80d4ff", ("Operating state · {server state}", "Structure · {verification}", "Clusters / nodes · {online counts}")),
        "microcosm_tooltip": ("Microcosm · Origin Core", "#b5a2e5", ("Boundary · {facility state}", "An engineered universe", "with its own internal spacetime scale.")),
        "expanded_tooltip": ("Designated Matter Inlet", "#b5a2e5", ("Sample enters the decomposition stage.", "A connected decomposer is required.", "The controller reports the queue.")),
        "warning_tooltip": ("Facility protection", "#d9bc86", ("{diagnostic reason}", "{required device} · {world coordinates}", "Resume after structure verification.")),
    }
    for slug,(title,accent,rows) in cards.items():
        body = ['<text x="18" y="24" fill="#8a9ab1" font-size="12">TOOLTIP LAYOUT</text>',
                '<path d="M27 40H384L394 50V192H17V50Z" fill="#0b1220" stroke="#53647e"/>',
                f'<path d="M24 50l6-5h350l7 6" fill="none" stroke="{accent}"/>',
                f'<text x="33" y="72" fill="{accent}" font-size="17">{title}</text>']
        for i,row in enumerate(rows):
            body.append(f'<text x="33" y="{104+i*24}" font-size="14">{escape(row)}</text>')
        body.append('<text x="33" y="178" fill="#8a9ab1" font-size="11">Universe United Group · Imagination Technology Center</text>')
        svg(root / "tooltip" / (slug+".svg"),title,410,210,"\n".join(body))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path)
    output = parser.parse_args().output
    structure = OrbitalStructure().generate()
    structure.verify()
    architecture(output,structure)
    material_views(output)
    microcosm_views(output)
    tooltip_views(output)
