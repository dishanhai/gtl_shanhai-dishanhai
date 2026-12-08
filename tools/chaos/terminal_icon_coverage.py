"""Independent real-FBO alpha coverage check for the selected overview SVG."""
from collections import Counter
import re


def measure(path, frame):
    from PIL import Image
    from math import dist
    gui=re.search(r'\bgui=(\d+)x(\d+)',frame)
    tile=re.search(r'\bnavIcon=(\d+),(\d+),(\d+)',frame)
    if not gui or not tile:raise ValueError('missing drawn navigation glyph bounds')
    with Image.open(path) as raw:
        x,y,side=map(int,tile.groups());gw,gh=map(int,gui.groups())
        sx,sy=raw.width/gw,raw.height/gh
        rect=(round(x*sx),round(y*sy),round((x+side)*sx),round((y+side)*sy))
        pixels=Counter(raw.crop(rect).convert('RGB').getdata())
    # Selected rail draws a flat opaque background and foreground. A genuine
    # covered pixel lies between them; unrelated colors cannot satisfy the gate.
    bg=(0x16,0x37,0x39);fg=(0x86,0xdf,0xd0)
    axis=[a-b for a,b in zip(fg,bg)];length=sum(v*v for v in axis)
    partial={}
    for rgb,count in pixels.items():
        t=sum((c-b)*d for c,b,d in zip(rgb,bg,axis))/length
        if .06<t<.94 and dist(rgb,[b+d*t for b,d in zip(bg,axis)])<=8:
            level=round(t*64);partial[level]=partial.get(level,0)+count
    atlas=' navPath=coverage ' in frame
    return {'rectangle_px':rect,'foreground_px':pixels[fg],'background_px':pixels[bg],
            'intermediate_pixels':sum(partial.values()),'coverage_levels':sorted(partial),
            'unique_colors':len(pixels),'atlas_was_used':atlas,
            'passed':atlas and pixels[bg]>=8 and len(partial)>=4 and sum(partial.values())>=6}
