"""Independent real-FBO alpha coverage check for a visible terminal SVG."""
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
        tile=raw.crop(rect).convert('RGB')
        pixels=Counter(tile.getdata())
    # The old selected rail provided an opaque swatch. The floating identity mark is
    # drawn over deep space; sample a two-pixel rim *outside* its glyph instead.
    # Known foreground and on-axis blending keep unrelated colors out of the gate.
    studio=' moduleRect=' in frame
    if studio:
        inset=2;ww,hh=tile.size
        backing=[tile.getpixel((xx,yy)) for xx in range(ww) for yy in range(hh)
                 if xx<inset or yy<inset or xx>=ww-inset or yy>=hh-inset]
        bg=Counter(backing).most_common(1)[0][0]
        fg=(0xed,0xed,0xf1) if ' glass=' in frame else (0xdc,0xe7,0xf6)
    else:
        bg=(0x16,0x37,0x39);fg=(0x86,0xdf,0xd0)
    axis=[a-b for a,b in zip(fg,bg)];length=sum(v*v for v in axis)
    partial={}
    for rgb,count in pixels.items():
        t=sum((c-b)*d for c,b,d in zip(rgb,bg,axis))/length
        if .06<t<.94 and dist(rgb,[b+d*t for b,d in zip(bg,axis)])<=8:
            level=round(t*64);partial[level]=partial.get(level,0)+count
    atlas=' navPath=coverage ' in frame
    foreground=sum(n for rgb,n in pixels.items() if dist(rgb,fg)<=8) if studio else pixels[fg]
    background=sum(n for rgb,n in pixels.items() if dist(rgb,bg)<=8) if studio else pixels[bg]
    return {'rectangle_px':rect,'foreground_px':foreground,'background_px':background,
            'intermediate_pixels':sum(partial.values()),'coverage_levels':sorted(partial),
            'unique_colors':len(pixels),'atlas_was_used':atlas,
            'passed':atlas and background>=8 and (foreground>=4 or not studio) and len(partial)>=4 and sum(partial.values())>=6}
