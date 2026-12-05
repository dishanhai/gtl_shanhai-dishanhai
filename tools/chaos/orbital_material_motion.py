"""Hard-pixel motion for the emissive surfaces in the orbital block atlas."""

from orbital_materials import ACCENTS, DEVICES, DUCTS, SIZE, SOCKETS, WHITE, rgb


def protected_pixel(key, face, x, y):
    if x in (0, 15) or y in (0, 15):
        return True
    if key == "matrix":
        return x in (7, 8) and y in (7, 8)
    for sockets in SOCKETS.values():
        sides = sockets.get(key, ())
        if sides == "*" or face in sides:
            return 5 <= x < 11 and 5 <= y < 11
    return False


def rect(x, y, w=1, h=1):
    return [(u, v) for v in range(y, y + h) for u in range(x, x + w)]


def dial(points, size=2):
    return [rect(x, y, size, size) for x, y in points]


def choreography(key, face):
    """Return ticks per step, idle ticks, and the moving highlights in face UVs."""
    if key == "logic":
        return 3, 7, [rect(x, y, 1, 2) + rect(15-x, 14-y, 1, 2)
                       for x, y in ((3, 2), (6, 3), (9, 3), (12, 2))]
    if key == "switch":
        return 4, 8, [rect(7, 3, 2, 1), rect(12, 7, 1, 2), rect(7, 12, 2, 1), rect(3, 7, 1, 2)]
    if key == "sync":
        return 4, 6, dial(((7, 2), (10, 3), (12, 7), (10, 10), (7, 12), (3, 10), (2, 7), (3, 3)))
    if key == "parallel":
        crystals = dial(((4, 3), (11, 3), (5, 10), (12, 10)))
        return 3, 8, [crystals[i] + crystals[(i + 2) % 4][:1] for i in (0, 2, 1, 3)]
    if key == "storage":
        return 4, 10, [rect(x, y, 2) + rect(12, y) for y in (3, 8, 13) for x in (4, 7, 10)]
    if key == "converter":
        if face in ("north", "south"):
            source, sign = (2, 1) if face == "north" else (13, -1)
            return 3, 8, [[(source + k*sign, 4+k), (source + k*sign, 11-k)]
                           for k in (0, 1, 2)] + [rect(6, 3, 4)] + [
                               [(15-source - k*sign, 4+k), (15-source - k*sign, 11-k)] for k in (2, 1, 0)]
        if face in ("east", "west"):
            return 3, 8, [rect(2 if face == "west" else 10, y, 3) for y in range(3, 14, 2)]
        return 4, 8, [rect(x, 3 if face == "up" else 11, 1, 3) for x in (3, 6, 9, 12)]
    if key == "extractor":
        if face == "north":
            return 3, 11, [rect(6, d, 4) + rect(6, 15-d, 4) + rect(d, 6, 1, 4) + rect(15-d, 6, 1, 4)
                           for d in (2, 3, 4)]
        if face == "south":
            return 3, 11, [rect(x, y, 2) for y in (3, 12) for x in (5, 7, 9)]
        steps = []
        for index in range(6):
            offset = 2 + index * 2 if face in ("up", "east") else 13 - index * 2
            start = 2 + index // 2
            steps.append(rect(offset, start, 1, 12-index) if face in ("east", "west") else
                         rect(start, offset, 12-index))
        return 3, 11, steps
    if key == "capture":
        return 4, 10, [[(x, y) for y in rows for x in (3 + abs(y-8)//2, 4 + abs(y-8)//2,
                                                       11 - abs(y-8)//2, 12 - abs(y-8)//2)]
                       for rows in ((3, 13), (5, 11), (7, 9))]
    if key == "decomposer":
        return 5, 10, [[(x, 14 - 3*i if face == "south" else 3 + 3*i)
                         for x in range(3+i, 14-i, 2)] for i in range(4)]
    if key == "confinement":
        return 5, 10, [rect(7, n, 2) + rect(7, 15-n, 2) + rect(n, 7, 1, 2) + rect(15-n, 7, 1, 2)
                       for n in (1, 3, 5, 3)]
    if key == "stabilizer":
        return 5, 10, [rect(x, y, 2) + rect(x, r, 3) for x, y, r in ((3, 13, 11), (4, 6, 3), (8, 10, 11), (11, 2, 7))]
    if key == "phase_crystal":
        return 4, 10, [rect(4+y if face in ("south", "east", "down") else 10-y, y, 2)
                       for y in range(2, 8)]
    if key == "controller":
        if face == "north":
            return 5, 14, [rect(x, 12, 2, 1) for x in (4, 5, 6, 7)]
        if face == "south":
            return 4, 10, [rect(x, 3, 2, 1) for x in (5, 7, 9)]
        return 5, 10, [rect(x, 5, 2, 1) for x in (3, 5, 7, 9)]
    if key == "exchange":
        return 6, 18, [rect(x, 4, 2, 1) + rect(x+1, 9, 2, 1) for x in (1, 6, 11)]
    if key in DUCTS and face in ("rail_u", "rail_v"):
        steps = {
            "data_bus": (2, 6, [[(1, 7), (13, 7)], [(2, 7), (14, 7)], [(2, 8), (14, 8)]]),
            "vacuum_duct": (4, 7, [rect(x, 7, 1, 2) + rect(x+12, 7, 1, 2) for x in (1, 2)]),
            "matter_duct": (5, 9, [[(2, 7), (13, 8)], [(1, 8), (14, 8)], [(1, 7), (14, 7)]]),
        }[key]
        step, idle, points = steps
        return step, idle, ([[(15-y, x) for x, y in frame] for frame in points] if face == "rail_v" else points)
    return 0, 0, []


def animation(key, face, mask):
    """Keep frame zero equivalent to the previous static mask, then play local work cycles."""
    if key == "matrix":
        step, idle, frames = 3, 7, []
        for d in (4, 3, 2, 1, 2, 3):
            traces = [(d, 7), (15-d, 8), (7, d), (8, 15-d)]
            points = [(x, y) for x, y in traces if mask[y * SIZE + x][3]]
            if not points:
                points = [(6+d, 4), (9-d, 11)]
            frames.append(points)
    else:
        step, idle, frames = choreography(key, face)
    if not frames:
        return [mask], None
    accent = rgb(ACCENTS[DEVICES[key][0]])
    highlight = tuple((2*a + b) // 3 for a, b in zip(accent, WHITE))
    images, timeline = [mask], [{"index": 0, "time": idle}]
    for points in frames:
        frame = list(mask)
        for x, y in points:
            if not protected_pixel(key, face, x, y):
                frame[y * SIZE + x] = (*highlight, 255)
        frame = tuple(frame)
        if frame not in images:
            images.append(frame)
        index = images.index(frame)
        if timeline[-1]["index"] == index:
            timeline[-1]["time"] += step
        else:
            timeline.append({"index": index, "time": step})
    return images, {"width": SIZE, "height": SIZE, "interpolate": False, "frames": timeline}
