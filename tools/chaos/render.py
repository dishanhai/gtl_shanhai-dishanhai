"""Render views of generated voxels, including the files too large for Builder MCP."""

import argparse
from pathlib import Path

from PIL import Image, ImageDraw, ImageColor

from geometry import Structure
from orbital import OrbitalStructure


def draw(model, target, view, stage=None):
    coords = {point: material for point, (_, material, part, _) in model.cells.items()
              if stage is None or model.parts[part] == stage}
    palette = {key: ImageColor.getrgb(item[1]) for key, item in model.palette.items()}
    width, height = 1500, 1250
    image = Image.new("RGB", (width, height), "#161e28")
    brush = ImageDraw.Draw(image)
    if view == "isometric":
        sx, sy = (1, 0, -1), (-0.49, 1, -0.49)
        faces = [(0, 0.81, ((1,0,0),(1,1,0),(1,1,1),(1,0,1))),
                 (2, 0.67, ((0,0,1),(1,0,1),(1,1,1),(0,1,1))),
                 (1, 1.10, ((0,1,0),(0,1,1),(1,1,1),(1,1,0)))]
    else:
        basis = {"front": (2, 0, 1), "right": (0, 2, 1), "top": (1, 0, 2)}
        depth, horizontal, vertical = basis[view]
        sx = tuple(int(i==horizontal) for i in range(3))
        sy = tuple(int(i==vertical) * (-1 if view == "top" else 1) for i in range(3))
        plane = ((0,0),(1,0),(1,1),(0,1))
        faces = [(depth, 1, tuple(tuple(1 if i == depth else u if i == horizontal else v
                                       for i in range(3)) for u,v in plane))]

    def project(p):
        x,y,z = p
        return (sx[0]*x+sx[1]*y+sx[2]*z, sy[0]*x+sy[1]*y+sy[2]*z)

    px, py = zip(*(project(p) for p in coords))
    le, ri, lo, hi = min(px), max(px)+2, min(py), max(py)+2
    factor = min((width-108)/(ri-le), (height-144)/(hi-lo))
    cx, cy = (width-factor*(le+ri))/2, (height+22+factor*(lo+hi))/2
    styled = {(material, shade): tuple(min(255, int(c*shade)) for c in rgb)
              for material, rgb in palette.items() for _, shade, _ in faces}
    projected_faces = [(axis,shade,tuple(project(corner) for corner in corners)) for axis,shade,corners in faces]
    if view == "isometric":
        positions = sorted(coords, key=lambda p: p[0]+p[1]+p[2])
    else:
        positions = sorted(coords, key=lambda p: p[depth])
    for p in positions:
        x,y,z = p
        u,v = project(p)
        neighbors = ((x+1,y,z), (x,y+1,z), (x,y,z+1))
        for axis,shade,corners in projected_faces:
            if neighbors[axis] not in coords:
                brush.polygon([(cx+(u+du)*factor, cy-(v+dv)*factor) for du,dv in corners],
                              fill=styled[coords[p],shade])
    annotation = "COMPLETE" if stage is None else f"STAGE S{stage:02}"
    brush.text((24,24), f"CHAOS COMPUTATION  /  {model.name.upper()}  /  {annotation}  /  {view.upper()}",
               fill="#c6d0da")
    target.parent.mkdir(parents=True, exist_ok=True)
    image.save(target)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("folder", type=Path)
    parser.add_argument("--preset", default="standard")
    args = parser.parse_args()
    model = (OrbitalStructure() if args.preset == "orbital" else Structure(args.preset)).generate()
    model.verify()
    for view in ("front", "right", "top", "isometric"):
        draw(model, args.folder / f"{view}.png", view)
    for stage in range(1, 9):
        draw(model, args.folder / f"stage-s{stage:02}.png", "isometric", stage)


if __name__ == "__main__":
    main()
