"""Export standalone Astral Interface SVG design plates and reuse the registered brand artwork."""

import html
import json
import random
import re
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "src/main/resources/assets/gt_shanhai"
BRANDS = ASSETS / "branding/cosmos_union"
OUT = ROOT / "technical-docs/universe-united/astral-interface/design"
PALETTE_SOURCE = ROOT / "src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/AstralPalette.java"
COLORS = {
    name: f"#{value.upper()}"
    for name, value in re.findall(r"int (\w+) = 0xff([0-9a-f]{6});", PALETTE_SOURCE.read_text())
}
SCENES = json.loads((ASSETS / "astral/scenes.json").read_text())["scenes"]
INK = COLORS["PRIMARY_TEXT"]
SUB = COLORS["SECONDARY_TEXT"]
ALLOY = COLORS["SPACE_ALLOY"]
GOLD = COLORS["IMAGINARY_GOLD"]
BLUE = COLORS["KNOWLEDGE_BLUE"]
AMBER = COLORS["STELLAR_AMBER"]
WARM = COLORS["MEMORIAL_GOLD"]
DEEP = COLORS["DEEP_SPACE"]
FONT = 'Microsoft YaHei, Noto Sans SC, sans-serif'


def rect(x, y, w, h, fill, opacity=1, radius=0, edge="none"):
    return f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="{radius}" fill="{fill}" opacity="{opacity}" stroke="{edge}"/>'


def text(x, y, value, size=17, color=INK, weight=400):
    return (f'<text x="{x}" y="{y}" fill="{color}" font-family="{FONT}" font-size="{size}" '
            f'font-weight="{weight}">{html.escape(value)}</text>')


def circle(x, y, r, fill, opacity=1, edge="none"):
    return f'<circle cx="{x:.2f}" cy="{y:.2f}" r="{r:.2f}" fill="{fill}" opacity="{opacity:.3f}" stroke="{edge}"/>'


def line(x, y, x2, y2, color, opacity=1):
    return f'<path d="M{x} {y}L{x2} {y2}" stroke="{color}" opacity="{opacity}" fill="none"/>'


def ellipse(x, y, rx, ry, angle, color, opacity):
    return (f'<ellipse cx="{x}" cy="{y}" rx="{rx}" ry="{ry}" fill="none" stroke="{color}" '
            f'opacity="{opacity}" transform="rotate({angle} {x} {y})"/>')


def brand(name, x, y, size, variant="compact", ink=None):
    # The nested source and its viewBox are self-contained. Prefix internal IDs for multi-mark plates.
    asset = BRANDS / name / f"mark-{variant}.svg"
    if not asset.exists():
        asset = BRANDS / name / "mark.svg"
    svg = asset.read_text(encoding="utf-8")
    prefix = f"mark-{x}-{y}-"
    svg = re.sub(r'id="([^"]+)"', lambda match: f'id="{prefix}{match.group(1)}"', svg)
    svg = re.sub(r'url\(#([^)]+)\)', lambda match: f'url(#{prefix}{match.group(1)})', svg)
    if ink:
        svg = re.sub(r'((?:fill|stroke|data-ink)=")#[\dA-Fa-f]{6}"', lambda match: f'{match.group(1)}{ink}"', svg)
    return svg.replace("<svg ", f'<svg x="{x}" y="{y}" width="{size}" height="{size}" ', 1)


def sky(w, h, key, accent):
    scene = SCENES[key]
    rand = random.Random(scene["seed"])
    field = [
        f'<defs><radialGradient id="sky" cx="63%" cy="{scene["latitude"] * 100:.0f}%" r="60%">'
        f'<stop stop-color="{accent}" stop-opacity=".23"/><stop offset=".46" stop-color="{accent}" '
        'stop-opacity=".05"/><stop offset="1" stop-opacity="0"/></radialGradient>'
        '<linearGradient id="glass" x2="0" y2="1"><stop stop-color="#202e3d" stop-opacity=".93"/>'
        '<stop offset="1" stop-color="#101a28" stop-opacity=".91"/></linearGradient>'
        '<radialGradient id="sun"><stop stop-color="#fff7e1"/><stop offset=".29" stop-color="#f3c587"/>'
        '<stop offset=".56" stop-color="#a25732" stop-opacity=".77"/>'
        '<stop offset="1" stop-color="#a25732" stop-opacity="0"/></radialGradient>'
        '<radialGradient id="white"><stop stop-color="#fff"/><stop offset=".24" stop-color="#e5f1ff"/>'
        '<stop offset=".50" stop-color="#83acc9" stop-opacity=".50"/>'
        '<stop offset="1" stop-color="#83acc9" stop-opacity="0"/></radialGradient></defs>',
        rect(0, 0, w, h, DEEP),
        rect(0, 0, w, h, "url(#sky)"),
    ]
    for index in range(int(125 + scene["stars"] * 175)):
        x = rand.uniform(0, w)
        y = (h * (scene["latitude"] + (x / w - .5) * scene["axis"]) + rand.gauss(0, h * .15)
             if index % 3 else rand.uniform(0, h))
        field.append(circle(x, y, rand.choice((.44, .58, .75, 1.06)), rand.choice((INK, BLUE, WARM)),
                            rand.uniform(.13, .53)))
    return "".join(field)


def header(w, title, department, name):
    return (rect(24, 20, w - 48, 72, "url(#glass)", 1, 7, "#405365")
            + brand(name, 40, 32, 46)
            + line(98, 36, 98, 76, "#526576", .69)
            + text(115, 47, department, 13, SUB)
            + text(115, 76, title, 24, INK, 600))


def panel(x, y, w, h, label, rows, accent=BLUE):
    output = [rect(x, y, w, h, "url(#glass)", 1, 8, "#34495b"),
              line(x + 18, y + 18, x + 49, y + 18, accent), text(x + 18, y + 45, label, 18, INK, 600)]
    for index, row in enumerate(rows):
        color = accent if index == 0 else SUB
        output.append(text(x + 18, y + 74 + index * 29, row, 15, color))
    return "".join(output)


def button(x, y, width, label, state="default"):
    outline = {"default": "#536574", "hover": BLUE, "pressed": BLUE, "focus": INK,
               "selected": BLUE, "disabled": "#364455", "warning": COLORS["WARNING"],
               "critical": COLORS["CRITICAL"], "loading": "#536574"}[state]
    fill = {"hover": "#233e51", "pressed": "#0b1521", "selected": "#233e51",
            "disabled": "#101722"}.get(state, ALLOY)
    color = COLORS["MUTED_TEXT"] if state == "disabled" else INK
    return (rect(x, y, width, 42, fill, 1, 5, outline)
            + (rect(x + 1, y + 8, 3, 26, BLUE) if state == "selected" else "")
            + (rect(x - 4, y - 4, width + 8, 50, "none", 1, 7, INK) if state == "focus" else "")
            + text(x + 15, y + 27, label, 15, color, 500))


def footer(w, h, path, action=None):
    bar = rect(24, h - 70, w - 48, 50, "url(#glass)", 1, 6, "#34495b")
    bar += text(43, h - 39, path, 14, SUB)
    return bar + (button(w - 185, h - 66, 151, action) if action else "")


def node_graph(nodes, edges, accent=BLUE):
    result = []
    for source, target in edges:
        ax, ay, _ = nodes[source]
        bx, by, _ = nodes[target]
        result.append(f'<path d="M{ax} {ay}C{(ax + bx) / 2} {ay} {(ax + bx) / 2} {by} {bx} {by}" '
                      f'fill="none" stroke="{accent}" opacity=".61"/>')
    for index, (x, y, label) in enumerate(nodes):
        result.append(circle(x, y, 8 if index == 0 else 5, accent))
        result.append(circle(x, y, 14 if index == 0 else 10, "none", .64, accent))
        result.append(text(x + 17, y - 8, label, 15, INK if index == 0 else SUB))
    return "".join(result)


def sun(x, y):
    result = [circle(x, y, 192, "url(#sun)")]
    for index, radius in enumerate((119, 146, 175, 209)):
        result.append(ellipse(x, y, radius, int(radius * .36), -24 + index * 14, AMBER, .62 - index * .07))
    return "".join(result)


def horizons(x, y):
    return (circle(x - 134, y, 124, "url(#sun)", .65) + circle(x - 134, y, 57, "#05060a")
            + ellipse(x - 134, y, 107, 34, -19, AMBER, .72)
            + ellipse(x - 134, y, 81, 65, -19, AMBER, .53)
            + circle(x + 154, y - 15, 137, "url(#white)")
            + ellipse(x + 154, y - 15, 115, 49, 23, COLORS["HORIZON_WHITE"], .52)
            + line(x - 21, y + 7, x + 40, y - 5, BLUE, .35))


def export(name, label, w, h, body):
    OUT.mkdir(parents=True, exist_ok=True)
    (OUT / f"{name}.svg").write_text(
        f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {w} {h}" width="{w}" height="{h}" '
        f'role="img"><title>{html.escape(label)}</title>\n{body}\n</svg>\n', encoding="utf-8")


def module(name, title, department, brand_id, scene, accent, composition, trail, action, rail=None):
    w, h = 1280, 720
    body = sky(w, h, scene, accent) + header(w, title, department, brand_id)
    if rail:
        body += panel(24, 111, 199, 515, *rail[:2], rail[2] if len(rail) == 3 else accent)
    export(name, title, w, h, body + composition + footer(w, h, trail, action))


def core_modules():
    g_nodes = [(585, 338, "寰宇联合集团"), (360, 236, "全域知识中枢"), (741, 201, "恒星工程部"),
               (765, 469, "空想技术中心"), (385, 465, "寰宇联合重工")]
    module("corporate", "寰宇万象", "寰宇联合集团", "group", "united", GOLD,
           ellipse(585, 338, 252, 164, -17, BLUE, .29)
           + node_graph(g_nodes, [(0, 1), (0, 2), (0, 3), (0, 4)])
           + brand("group", 522, 275, 126, "ceremonial")
           + panel(946, 170, 310, 192, "集团标识", ["寰宇联合集团", "视觉谱系", "部门与工程资料"]),
           "集团 · 寰宇万象", "查看资料", ("空间导航", ["工程系统", "知识系统", "文明档案", "公共空间"]))

    knowledge = [(493, 344, "文明历史"), (344, 247, "正反宇宙"), (525, 204, "桥与门"),
                 (719, 313, "星火"), (589, 476, "对冲纪元"), (363, 452, "工程档案")]
    module("knowledge", "全域知识中枢", "集团 · 知识与技术", "knowledge_nexus", "knowledge", BLUE,
           button(262, 119, 305, "搜索知识与工程档案")
           + node_graph(knowledge, [(0, 1), (0, 2), (0, 5), (2, 3), (3, 4)])
           + panel(950, 185, 306, 244, "文明历史", ["文明档案", "世界线与来源", "相关条目", "档案正文"]),
           "知识中枢 · 文明历史", "专注阅读", ("资料分类", ["星图", "列表", "工程", "文明", "个人工作区"]))

    research = [(350, 322, "结构认证"), (516, 225, "恒星观测"), (518, 405, "磁耦合"), (718, 305, "星环工程"),
                (783, 480, "能量输运")]
    module("research-tree", "恒星工程研究", "寰宇联合重工 · 恒星工程部", "stellar_engineering", "harvester", AMBER,
           node_graph(research, [(0, 1), (0, 2), (1, 3), (2, 3), (3, 4)], BLUE)
           + panel(955, 151, 301, 247, "研究详情", ["前置技术", "研究点数", "试验与资料", "研究成果"]),
           "摘星工程 · 科技树", "定位节点", ("研究导航", ["搜索技术", "全部节点", "研究状态"]))

    module("star-harvester", "摘星工程", "寰宇联合重工 · 恒星工程部", "star_harvester", "harvester", AMBER,
           sun(563, 345) + panel(948, 159, 308, 246, "工程遥测", ["恒星光谱", "天然储量", "星环场强", "结构认证"], AMBER)
           + text(329, 561, "四重星环结构示意", 15, AMBER),
           "摘星工程 · 观测", "结构详情", ("控制台", ["观测", "采集", "认证", "工程档案"], AMBER))

    module("guixu-terminal", "归墟 · 双视界", "空想技术中心 · 归墟", "guixu_dual", "horizon", BLUE,
           horizons(535, 354) + text(338, 535, "克尔黑洞", 15, SUB)
           + text(663, 535, "白洞", 15, SUB)
           + panel(950, 169, 306, 238, "工程状态", ["双视界耦合", "结构状态", "运行约束", "配方"]),
           "归墟 · 工程运行", "查看配方", ("操作区", ["主界面", "结构", "配方", "归墟档案"]))

    cabin = ('<path d="M0 0H1280V168L1124 118H157L0 168Z" fill="#152333"/>'
             '<path d="M0 555L174 606H1094L1280 555V720H0Z" fill="#101820"/>'
             '<path d="M0 168L50 154L102 582L0 555ZM1280 168L1230 153L1178 582L1280 555Z" fill="#223140"/>'
             '<path d="M0 554L174 605H1094L1280 554" fill="none" stroke="#718294" opacity=".56"/>')
    body = sky(1280, 720, "observatory", BLUE) + cabin
    body += circle(945, 480, 214, "url(#white)", .32) + circle(945, 480, 134, "#101b27", 1, "#83acc9")
    body += circle(281, 271, 67, "url(#white)", .75)
    body += brand("deep_space_observatory", 616, 28, 48)
    body += text(104, 133, "深空观星台", 23, INK, 600)
    body += button(1018, 645, 115, "隐藏界面") + button(1145, 645, 107, "关闭")
    export("observatory", "深空观星台", 1280, 720, body)

    module("onboarding", "入职认证", "寰宇联合集团 · 员工终端", "group", "origin", BLUE,
           panel(267, 142, 620, 397, "身份确认", ["核对本地身份", "查阅集团说明", "领取员工凭据", "继续入职培训"])
           + brand("group", 712, 188, 135, "engineering")
           + button(286, 460, 167, "查看人文宣言", "focus"),
           "员工终端 · 入职认证", "继续", ("认证流程", ["身份确认", "凭据", "实训"]))

    module("civilization-archive", "文明历史档案", "全域知识中枢 · 文明档案", "knowledge_nexus", "memorial", WARM,
           panel(260, 127, 653, 482, "桥与门", ["蓝星文明", "正反宇宙间的有限通路",
                                                "宇宙中心与通行设施", "相关世界线证据"], WARM)
           + panel(936, 178, 320, 210, "来源与关联", ["桥与门世界线", "档案来源", "星火"], WARM),
           "文明历史 · 正反宇宙与旧秩序", "返回索引",
           ("章节", ["正反宇宙", "桥与门", "星火历史", "对冲纪元"], WARM))

    module("engineering-memorial", "归墟纪念档案", "集团档案 · 工程纪念", "guixu", "memorial", WARM,
           horizons(548, 333) + panel(943, 176, 313, 248, "归档凭据", ["事件来源", "工程阶段", "贡献记录", "档案状态"], WARM),
           "集团档案 · 归墟纪念", "打开档案", ("档案章节", ["工程概览", "编年档案", "档案凭据", "贡献致谢"], WARM))


def component_plates():
    body = sky(1280, 720, "knowledge", BLUE) + header(1280, "提示与详情", "Astral Interface System", "group")
    entries = [
        ("物品", ["摘星者", "恒星资源采集", "查看工程资料"]),
        ("工程状态", ["等待同步", "设备连接后更新", "现场状态"]),
        ("科技节点", ["结构认证", "前置条件", "查看研究关系"]),
        ("错误", ["连接超时", "可重新请求工程状态", "重试"]),
        ("档案详情", ["归墟纪念档案", "来源与记录", "固定详情"]),
        ("Jade 方块提示", ["归墟控制器", "归属与工程状态", "对象详情"]),
    ]
    for index, entry in enumerate(entries):
        body += panel(44 + index % 3 * 413, 138 + index // 3 * 230, 367, 186, *entry,
                      COLORS["CRITICAL"] if index == 3 else BLUE)
    export("tooltips", "提示与详情", 1280, 720, body)

    body = sky(1280, 720, "united", GOLD) + header(1280, "材质与控件状态", "Astral Interface System", "group")
    for index, (heading, accent) in enumerate([("深空磨砂玻璃", BLUE), ("精密合金", SUB), ("空想材质", GOLD)]):
        body += panel(44 + 412 * index, 131, 369, 153, heading, ["前景清晰度", "深空环境光"], accent)
    statuses = [("default", "默认"), ("hover", "悬停"), ("pressed", "按下"), ("focus", "键盘焦点"),
                ("selected", "选中"), ("disabled", "禁用"), ("warning", "警告"), ("critical", "严重"), ("loading", "加载中")]
    for index, (state, label) in enumerate(statuses):
        body += button(59 + 306 * (index % 4), 324 + 72 * (index // 4), 239, label, state)
    for index, color in enumerate(COLORS.values()):
        body += rect(56 + 68 * index, 586, 55, 48, color, 1, 3, "#546474")
    export("materials", "材质与控件状态", 1280, 720, body)

    body = sky(1280, 820, "united", GOLD) + header(1280, "文明序章关键帧", "寰宇联合集团 · 星火历史", "group")
    timing = json.loads((BRANDS / "opening.json").read_text())["acts"]
    labels = json.loads((ASSETS / "lang/zh_cn.json").read_text(encoding="utf-8"))
    marks = ["blue_star", "anonymous_starfire", "anonymous_starfire", "community", "community", "group", "group", "group"]
    for index, mark in enumerate(marks):
        title = labels[f"gt_shanhai.brand.opening.act.{index}"]
        x, y = 29 + index % 4 * 309, 115 + index // 4 * 339
        body += rect(x, y, 292, 314, "url(#glass)", 1, 7, "#34495b")
        body += text(x + 16, y + 33, title, 19, INK, 500)
        body += text(x + 16, y + 286, f"{timing[index] / 1000:g}–{timing[index + 1] / 1000:g} s", 15, SUB)
        body += ellipse(x + 146, y + 154, 111, 54, -27, GOLD if index >= 5 else BLUE, .39)
        body += brand(mark, x + 82, y + 90, 128, "ceremonial" if index >= 5 else "compact")
    export("civilization-opening", "文明序章关键帧", 1280, 820, body)

    body = sky(1280, 720, "knowledge", BLUE) + header(1280, "自适应布局", "全域知识中枢", "knowledge_nexus")
    for x, w, h, label in [(46, 585, 360, "宽屏 · 并列侧栏"), (660, 366, 310, "紧凑 · 详情抽屉"),
                            (1055, 176, 313, "窄窗 · 专注阅读")]:
        y = 197
        body += text(x, y - 18, label, 15, SUB)
        body += rect(x, y, w, h, DEEP, 1, 6, "#405365")
        body += rect(x + 8, y + 8, w - 16, 27, ALLOY, 1, 4)
        body += rect(x + 8, y + h - 32, w - 16, 23, ALLOY, 1, 4)
        if w > 500:
            body += rect(x + 8, y + 45, 111, h - 86, ALLOY, 1, 5)
            body += rect(x + w - 134, y + 45, 126, h - 86, ALLOY, 1, 5)
        elif w > 280:
            body += rect(x + w - 147, y + 87, 139, h - 128, ALLOY, 1, 5, BLUE)
        center = x + w * (.45 if w > 280 else .36)
        body += node_graph([(int(center), y + 171, ""), (int(center - 36), y + 130, ""),
                            (int(center + 45), y + 217, "")], [(0, 1), (0, 2)])
    export("responsive-layout", "自适应布局", 1280, 720, body)


def identity_plate():
    body = sky(1280, 720, "united", GOLD) + header(1280, "集团徽记与部门标识", "寰宇联合集团", "group")
    variants = [("完整", "ceremonial", ALLOY, None), ("标准", "standard", ALLOY, None),
                ("浅色背景 · 单色", "monochrome", INK, DEEP), ("深色背景 · 单色", "monochrome", ALLOY, INK),
                ("工程铭牌", "engineering", ALLOY, None), ("微型 · 16 / 24 / 32", "compact", ALLOY, None)]
    for index, (label, asset, surface, ink) in enumerate(variants):
        x = 34 + index * 205
        body += rect(x, 124, 187, 218, surface, 1, 6, "#405365")
        if index == len(variants) - 1:
            for i, size in enumerate((16, 24, 32)):
                body += brand("group", x + 29 + 43 * i, 217 - size // 2, size, asset)
        else:
            body += brand("group", x + 27, 142, 132, asset, ink)
        body += text(x + 13, 315, label, 14, DEEP if surface == INK else SUB)
    departments = [
        ("寰宇联合重工", "heavy_industries"), ("空想技术中心", "imagination_technology"),
        ("恒星工程部", "stellar_engineering"), ("摘星工程", "star_harvester"),
        ("归墟", "guixu"), ("全域知识中枢", "knowledge_nexus"), ("深空观星台", "deep_space_observatory"),
    ]
    for index, (label, name) in enumerate(departments):
        x = 34 + 175 * index
        body += rect(x, 409, 159, 190, "url(#glass)", 1, 6, "#34495b")
        body += brand(name, x + 39, 432, 81)
        body += text(x + 13, 569, label, 15, SUB)
    export("identity", "集团徽记与部门标识", 1280, 720, body)


if __name__ == "__main__":
    core_modules()
    component_plates()
    identity_plate()
