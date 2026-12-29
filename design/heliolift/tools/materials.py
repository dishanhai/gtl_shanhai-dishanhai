"""Original 16 px tile masters. One glyph is one texel. No resampling."""
from io import BytesIO
from pathlib import Path
from zipfile import ZIP_DEFLATED, ZipFile, ZipInfo
import json
from PIL import Image
from ctm import DIES, connected_sheet, sheet

OUT = Path(__file__).resolve().parents[1]
PACK = OUT / "Heliolift"
PREFIX = "gt_shanhai:heliolift_"

# This order is also the layer order of the preview shader.
BLOCKS = [
    ('frame', 'black_concrete', '龙骨'),
    ('armor', 'gray_concrete', '钛甲'),
    ('nickel', 'light_gray_concrete', '镍边'),
    ('fins', 'polished_blackstone', '冷凝鳍'),
    ('claret', 'nether_bricks', '赤铜护肩'),
    ('circuit', 'red_terracotta', '磁轨'),
    ('red', 'red_concrete', '标位灯'),
    ('jet', 'shroomlight', '离子束芯'),
    ('flare', 'ochre_froglight', '聚焦孔'),
    ('port', 'sea_lantern', '气闸'),
    ('night', 'blue_terracotta', '背光瓦'),
    ('indigo', 'blue_concrete', '向光瓦'),
    ('rim', 'purple_terracotta', '网格压条'),
    ('violet', 'light_blue_concrete', '紫外辉线'),
    ('ice', 'light_blue_concrete', '蓝白辉线'),
    ('amber', 'yellow_concrete', '日冕辉线'),
    ('node', 'pearlescent_froglight', '超导结'),
    ('graphite', 'deepslate_tiles', '换热栅'),
    ('alloy', 'waxed_exposed_copper', '热屏蔽'),
    ('plasma', 'red_nether_bricks', '等离子鞘'),
]


def master(key, vanilla, label):
    path = Path(__file__).with_name('tiles') / (key + '.px')
    size, palette, *rows = path.read_text(encoding='utf-8').splitlines()
    if size != '16x16' or len(rows) != 16 or any(len(row) != 16 for row in rows):
        raise ValueError(f'Invalid tile size in {path}')
    ink = dict(entry.split('=') for entry in palette.split())
    if any(len(k) != 1 or len(v) != 6 for k, v in ink.items()):
        raise ValueError(f'Expected single glyphs and opaque RGB in {path}')
    return key, ''.join(rows), ink, vanilla, label


M = [master(*block) for block in BLOCKS]
I = {row[0]: i for i, row in enumerate(M, 1)}

# A panel is a state of an existing block. Keep the first twenty texture
# indices stable so files without a panel property select the original face.
PANELS = {'frame': 3, 'armor': 3, 'nickel': 3, 'claret': 3, 'fins': 3,
          'graphite': 3, 'circuit': 3, 'red': 4, 'alloy': 4}
FACES = [(key, 0) for key, *_ in M]
FACES.extend((key, panel) for key, count in PANELS.items() for panel in range(1, count))
LAYER = {pair: i for i, pair in enumerate(FACES, 1)}
BASE = [0] + [I[key] for key, _ in FACES]


def tile_key(key, panel):
    return f'{key}_{panel}' if panel else key


def face_id(state):
    key = str(state['Name']).removeprefix(PREFIX)
    panel = str(state.get('Properties', {}).get('panel', '0'))
    if panel not in map(str, range(PANELS.get(key, 1))):
        raise ValueError(f'Invalid panel {key}/{panel}')
    return LAYER[key, int(panel)]


def tile(pattern, colors):
    palette = {k: bytes.fromhex(v) for k, v in colors.items()}
    return Image.frombytes('RGB', (16, 16), b''.join(palette[c] for c in pattern))


def builder_pack(path):
    """Builder chooses a tile at view time. No neighbour state goes into the model."""
    with ZipFile(path, 'x') as pack:
        for item in sorted(PACK.rglob('*')):
            if not item.is_file():
                continue
            name = item.relative_to(PACK).as_posix()
            if name == 'pack.mcmeta' or item.suffix == '.json':
                pack.writestr(ZipInfo(name), item.read_bytes(), ZIP_DEFLATED)
        for key, panel in FACES:
            stem = 'assets/gt_shanhai/textures/block/heliolift_' + tile_key(key, panel)
            path_png = PACK / (stem + '.png')
            pack.writestr(ZipInfo(stem + '.png'), path_png.read_bytes(), ZIP_DEFLATED)
            if key in DIES:
                base = Image.open(path_png).convert('RGB')
                atlas = Image.open(PACK / (stem + '_ctm.png')).convert('RGB')
                data = BytesIO()
                connected_sheet(base, atlas).save(data, 'PNG')
                pack.writestr(ZipInfo(stem + '_connected.png'), data.getvalue(), ZIP_DEFLATED)


def make():
    def write(name, obj):
        f = PACK / name
        f.parent.mkdir(parents=True, exist_ok=True)
        f.write_text(json.dumps(obj, indent=2, ensure_ascii=False)+'\n', encoding='utf-8')
    write('pack.mcmeta',{'pack':{'pack_format':15, 'description':'举星者  /  HELIOLIFT    •    Builder  1.20.1'}})
    assets = 'assets/gt_shanhai/'
    zh,en = {},{}
    for key,_,_,vanilla,cn in M:
        name = 'heliolift_'+key
        variants = {}
        for panel in range(PANELS.get(key, 1)):
            face = tile_key(key, panel)
            model = 'gt_shanhai:block/heliolift_'+face
            variants[f'panel={panel}' if key in PANELS else ''] = {'model':model}
            write(assets+'models/block/heliolift_'+face+'.json',
                  {'parent':'minecraft:block/cube_all','textures':{'all':model}})
            _,pattern,colors,_,_ = master(face,vanilla,cn)
            path = PACK/assets/'textures/block'/('heliolift_'+face+'.png')
            path.parent.mkdir(exist_ok=True,parents=True)
            tile(pattern,colors).save(path)
            if key in DIES:
                sheet(key,pattern,colors).save(path.with_name(path.stem+'_ctm.png'))
                write(assets+'textures/block/'+path.name+'.mcmeta',
                      {'ldlib':{'connection':model+'_ctm'}})
        write(assets+'blockstates/'+name+'.json',{'variants':variants})
        write(assets+'models/item/'+name+'.json',{'parent':'gt_shanhai:block/'+name})
        zh['block.gt_shanhai.'+name] = '举星者 · '+cn
        en['block.gt_shanhai.'+name] = 'Heliolift / '+key.title()
    write(assets+'lang/zh_cn.json',zh)
    write(assets+'lang/en_us.json',en)
    with ZipFile(OUT/'Heliolift-CTM.zip','w') as z:
        for f in sorted(PACK.rglob('*')):
            if f.is_file() and f.suffix in ('.mcmeta','.json','.png'):
                z.writestr(ZipInfo(f.relative_to(PACK).as_posix()),f.read_bytes(),ZIP_DEFLATED)
if __name__ == '__main__':
    make()
