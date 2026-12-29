"""Read-only check of the static Horizon Needle GLB in sphere-centred XYZ block units.

Run with Python 3.12 and NumPy. Tests exported triangle surfaces, including the
interiors of large faces. The optical shadow has no mechanical collision role.
Does not model in-game physics or shader displacement.
"""
import argparse
from hashlib import sha256
import json
from pathlib import Path
import struct
import sys

import numpy as np


ROOT = Path(__file__).resolve().parent.parent
BASE = "65de0b8336f783b54b5e52b38a651a4081240c1a11d2779e887a97649caa4b1a"
HULL = np.array([[-44.5, -49.5, -44.5], [206.5, 49.5, 44.5]])
EPS = 0.002
SHADOW = "Horizon.Shadow"
RADIUS = 26.25
# Inclusive endpoints are voxel centres. Test each union as one box so shared
# cell faces inside the passage are protected too.
OPENINGS = {
    "west": ((-7, -1, -39), (-5, 2, -9)),
    "east": ((5, -1, -39), (7, 2, -9)),
    "controls": ((-4, -1, -40), (4, 2, -37)),
}


def require(condition, reason):
    if not condition:
        raise ValueError(reason)


def ref(doc, key, index):
    items = doc[key]
    require(isinstance(items, list) and type(index) is int and 0 <= index < len(items),
            f"invalid reference {key}[{index}]")
    return items[index]


def read_glb(data):
    magic, version, length = struct.unpack_from("<4sII", data)
    require((magic, version, length) == (b"glTF", 2, len(data)), "invalid GLB header/length")
    pos, chunks = 12, []
    for tag in (b"JSON", b"BIN\0"):
        size, kind = struct.unpack_from("<I4s", data, pos)
        pos += 8
        require(kind == tag and size % 4 == 0 and 0 < size <= length - pos, f"bad {tag!r} chunk")
        chunks.append(memoryview(data)[pos:pos+size])
        pos += size
    require(pos == length, "unexpected trailing bytes or chunks")
    doc = json.loads(chunks[0].tobytes().decode("utf-8"))
    require(doc["asset"]["version"] == "2.0", "expected glTF 2.0")
    require(len(doc["buffers"]) == 1 and "uri" not in doc["buffers"][0], "expected one GLB buffer")
    n = doc["buffers"][0]["byteLength"]
    require(type(n) is int and 0 < n <= size < n+4 and not any(chunks[1][n:]), "bad BIN length/padding")
    for index, view in enumerate(doc["bufferViews"]):
        start, count = view.get("byteOffset", 0), view["byteLength"]
        require(view["buffer"] == 0 and type(start) is int and type(count) is int
                and start >= 0 and count > 0 and start+count <= n, f"invalid bufferView {index}")
    return doc, chunks[1][:n]


def accessor(doc, binary, index, role):
    a = ref(doc, "accessors", index)
    view = ref(doc, "bufferViews", a["bufferView"])
    index_data = role == "indices"
    kind, size = {"indices": ("SCALAR", 1), "POSITION": ("VEC3", 3),
                  "NORMAL": ("VEC3", 3), "TEXCOORD_0": ("VEC2", 2)}[role]
    allowed = {5123: "<u2", 5125: "<u4"} if index_data else {5126: "<f4"}
    msg = f"{role} accessor {index}"
    require(a["type"] == kind and a["componentType"] in allowed and not a.get("normalized")
            and "sparse" not in a, f"{msg}: wrong format")
    dtype = np.dtype(allowed[a["componentType"]])
    count, offset = a["count"], a.get("byteOffset", 0)
    require(type(count) is int and count > 0 and type(offset) is int and offset >= 0,
            f"{msg}: bad offset/count")
    start = view.get("byteOffset", 0) + offset
    stride = view.get("byteStride", size * dtype.itemsize)
    require(type(stride) is int and size*dtype.itemsize <= stride <= 252
            and ("byteStride" not in view or stride % 4 == 0)
            and start % dtype.itemsize == offset % dtype.itemsize == 0
            and offset + (count-1)*stride + size*dtype.itemsize <= view["byteLength"],
            f"{msg}: invalid stride, alignment or range")
    values = np.ndarray((count, size), dtype, binary, start, (stride, dtype.itemsize))
    require(np.isfinite(values).all(), f"{msg}: nonfinite component")
    for key, reduce in (("min", np.min), ("max", np.max)):
        if key in a or role == "POSITION":
            expected = np.asarray(a.get(key), dtype=float)
            actual = reduce(values, axis=0)
            require(expected.shape == (size,) and np.allclose(expected, actual, atol=1e-6, rtol=1e-7),
                    f"{msg}: {key} declared {expected}, measured {actual}")
    return values


def triangle_box(triangles, lo, hi):
    """Indices passing all 13 separating axes, in the original triangle array."""
    # The first three axes are the box normals. Vertex-only tests would miss
    # faces that cut all the way through a corridor without any vertex inside it.
    ids = np.flatnonzero(((triangles.max(1) > lo) & (triangles.min(1) < hi)).all(1))
    if not len(ids):
        return ids
    half = (hi-lo)*0.5
    p = triangles[ids] - (lo+hi)*0.5
    edges = np.roll(p, -1, axis=1) - p

    def separates(axis):
        radius = np.abs(axis) @ half
        projection = np.einsum("nij,nj->ni", p, axis)
        # A zero axis (parallel edges) cannot separate two objects.
        return (projection.min(1) > radius) | (projection.max(1) < -radius)

    outside = separates(np.cross(edges[:, 0], edges[:, 1]))
    for edge in edges.transpose(1, 0, 2):
        for axis in np.eye(3):
            outside |= separates(np.cross(edge, axis))
    return ids[~outside]


def nearest_to_origin(triangles, cross):
    """Closest point on every triangle. Include interiors, not just vertices."""
    def dot(a, b):
        return np.einsum("ij,ij->i", a, b)

    # Use the plane projection if it lies inside all three oriented half-spaces.
    # Otherwise the minimum lies on one of the clamped edge segments.
    nn = dot(cross, cross)
    inside = nn > 0
    scale = np.divide(dot(triangles[:, 0], cross), nn, where=inside, out=np.zeros_like(nn))
    projection = cross * scale[:, None]
    best = triangles[:, 0].copy()
    best2 = dot(best, best)
    for i in range(3):
        a = triangles[:, i]
        edge = triangles[:, (i+1) % 3] - a
        inside &= dot(np.cross(edge, projection-a), cross) >= 0
        length2 = dot(edge, edge)
        t = np.divide(-dot(a, edge), length2, where=length2 > 0, out=np.zeros_like(length2))
        point = a + edge * np.clip(t, 0, 1)[:, None]
        distance2 = dot(point, point)
        closer = distance2 < best2
        best[closer] = point[closer]
        best2[closer] = distance2[closer]
    best[inside] = projection[inside]
    return best


def check_shadow(doc, material, xyz, normals, indices):
    unlit = "KHR_materials_unlit"
    pbr = material.get("pbrMetallicRoughness", {})
    require(material.get("name") == "Horizon" and unlit in doc.get("extensionsUsed", [])
            and material.get("extensions", {}).get(unlit) == {}, "missing unlit Horizon material")
    require(pbr.get("baseColorFactor") == [0, 0, 0, 1] and "baseColorTexture" not in pbr
            and material.get("alphaMode", "OPAQUE") == "OPAQUE"
            and material.get("emissiveFactor", [0, 0, 0]) == [0, 0, 0]
            and "emissiveTexture" not in material, "shadow must be opaque black and nonemissive")
    points = xyz.astype(float)
    radius = np.linalg.norm(points, axis=1)
    # Fit the centre independently of the expected origin using |p-c|² = r².
    system = np.column_stack((2*points, np.ones(len(points))))
    fit, _, rank, _ = np.linalg.lstsq(system, radius**2, rcond=None)
    centre = fit[:3]
    require(rank == 4 and np.linalg.norm(centre) <= EPS, f"invalid shadow centre {centre}")
    error = float(np.max(np.abs(radius-RADIUS)))
    require(error <= EPS, f"shadow vertex radius error {error:.8g}, expected {RADIUS}")
    normal_error = np.linalg.norm(points/radius[:, None] - normals, axis=1)
    require(normal_error.max() <= 0.001, f"inconsistent shadow normal at vertex {normal_error.argmax()}")

    # UV seams and the two poles may have duplicate vertices. Weld coincident
    # positions for topology only, then require a single closed genus-zero shell.
    welded, ids = np.unique(points.round(5), axis=0, return_inverse=True)
    triangles = ids.reshape(-1)[indices.reshape(-1, 3)]
    edges = np.stack((triangles, np.roll(triangles, -1, axis=1)), axis=2).reshape(-1, 2)
    ordered = edges[:, 0] * len(welded) + edges[:, 1]
    reverse = edges[:, 1] * len(welded) + edges[:, 0]
    require(len(np.unique(ordered)) == len(edges)
            and np.array_equal(np.sort(ordered), np.sort(reverse))
            and len(welded) - len(edges)//2 + len(triangles) == 2,
            "shadow is not a closed, consistently wound sphere")

    # The same unaltered blueprint describes traversable decks. In the formed
    # view the shadow must cross only the inner part of each boarding corridor.
    tri = points[indices.reshape(-1, 3)]
    cross = np.cross(tri[:, 1]-tri[:, 0], tri[:, 2]-tri[:, 0])
    require(np.all(np.einsum("ij,ij->i", cross, tri[:, 0]) > 0), "inward-facing shadow triangle")
    optical = {}
    for name, (a, b) in OPENINGS.items():
        lo, hi = np.array(a)-0.5, np.array(b)+0.5
        if name == "controls":
            hits = len(triangle_box(tri, lo, hi))
            optical[name] = dict(hits=hits)
            require(hits == 0, "optical shadow reaches the controller approach")
        else:
            # Voxel -27 ends at -26.5. No contact allowance in the optical check.
            outer = len(triangle_box(tri, lo, np.array([*hi[:2], -26.5])))
            inner = len(triangle_box(tri, np.array([*lo[:2], -26.5]), hi))
            optical[name] = dict(entrance_hits=outer, inner_hits=inner)
            require(outer == 0 and inner > 0,
                    f"wrong {name} shadow overlap: entrance {outer}, inner {inner}")
    return dict(mesh=SHADOW, material=material["name"], unlit=True, triangles=len(tri),
                welded_vertices=len(welded), centre_xyz=centre.tolist(), radius=RADIUS,
                max_radius_error=error, max_radial_normal_error=float(normal_error.max()),
                optical_overlap=optical)


def check_scene(doc):
    scene = ref(doc, "scenes", doc.get("scene", 0))
    require(not doc.get("animations") and not doc.get("skins"), "expected static geometry")
    stack, nodes, meshes = list(scene["nodes"]), set(), set()
    while stack:
        i = stack.pop()
        node = ref(doc, "nodes", i)
        require(i not in nodes, f"duplicate or cyclic node {i}")
        nodes.add(i)
        stack.extend(node.get("children", []))
        for key, identity in (("translation", [0, 0, 0]), ("scale", [1, 1, 1]),
                              ("rotation", [0, 0, 0, 1]), ("matrix", np.eye(4).ravel().tolist())):
            require(node.get(key, identity) == identity, f"node {i} has nonidentity {key}")
        if "mesh" in node:
            ref(doc, "meshes", node["mesh"])
            meshes.add(node["mesh"])
    require(len(nodes) == len(doc["nodes"]) and len(meshes) == len(doc["meshes"]) > 0,
            "unreachable nodes or meshes in default scene")
    names = [mesh.get("name", "") for mesh in doc["meshes"]]
    require(names.count(SHADOW) == 1, f"expected exactly one {SHADOW} mesh")
    i = names.index(SHADOW)
    require(len(doc["meshes"][i]["primitives"]) == 1
            and sum(node.get("mesh") == i for node in doc["nodes"]) == 1,
            "expected one optical primitive and one shadow instance")
    require(not any(name.startswith("Habitat.") for name in names), "obsolete habitat mesh still present")


def audit(data):
    doc, binary = read_glb(data)
    check_scene(doc)
    zones = {name: np.array([np.array(a)-0.5+EPS, np.array(b)+0.5-EPS])
             for name, (a,b) in OPENINGS.items()}
    clearance = {k: dict(box_xyz=box.tolist(), hits=0, examples=[]) for k,box in zones.items()}
    # Unlike a passage, the tip may be contacted on the outer voxel face.
    tip_box = np.array([[205.5, -0.5, -0.5], [206.5, 0.5, 0.5]]) + np.array([[-EPS], [EPS]])
    bounds = np.array([[np.inf]*3, [-np.inf]*3])
    vertices = faces = primitives = tip_hits = 0
    shadow = closest = None
    max_norm_error = 0.0
    min_area = np.inf
    materials, issues, reversed_faces = {}, [], 0
    for mi,mesh in enumerate(doc["meshes"]):
        require(mesh["primitives"], f"mesh {mi} has no primitives")
        for pi,prim in enumerate(mesh["primitives"]):
            where = f"mesh {mi} ({mesh.get('name', '')}) primitive {pi}"
            require(prim.get("mode",4) == 4 and not prim.get("targets"), f"{where}: expected TRIANGLES")
            material = ref(doc, "materials", prim["material"])
            label = f"{prim['material']} {material.get('name','')}".strip()
            try:
                xyz, normals, uv = (accessor(doc, binary, prim["attributes"][role], role)
                                    for role in ("POSITION", "NORMAL", "TEXCOORD_0"))
                indices = accessor(doc, binary, prim["indices"], "indices").ravel()
            except (ValueError, KeyError) as e:
                raise ValueError(f"{where}: {e}") from e
            require(len(xyz) == len(normals) == len(uv), f"{where}: mismatched vertex counts")
            require(len(indices) % 3 == 0 and indices.max() < min(len(xyz), np.iinfo(indices.dtype).max),
                    f"{where}: invalid index count/range, max {indices.max()}, vertices {len(xyz)}")
            error = np.abs(np.linalg.norm(normals.astype(float),axis=1)-1)
            max_norm_error = max(max_norm_error,float(error.max()))
            if error.max() > 0.001:
                issues.append(f"{where}: vertex {error.argmax()} normal length error {error.max():.6g}")
            primitives += 1
            vertices += len(xyz)
            faces += len(indices)//3
            materials[label] = materials.get(label,0) + len(indices)//3
            optical = mesh.get("name") == SHADOW
            if optical:
                shadow = check_shadow(doc, material, xyz, normals, indices)
            else:
                require(material.get("name") != "Horizon", f"{where}: mechanical surface uses Horizon")
            # Limit temporary arrays independently of the exporter batch size.
            for start in range(0,len(indices)//3,65536):
                ix = indices.reshape(-1,3)[start:start+65536]
                tri = xyz[ix].astype(float)
                bounds[0] = np.minimum(bounds[0],tri.min((0,1)))
                bounds[1] = np.maximum(bounds[1],tri.max((0,1)))
                cross = np.cross(tri[:,1]-tri[:,0], tri[:,2]-tri[:,0])
                area = np.linalg.norm(cross,axis=1)*0.5
                min_area = min(min_area,float(area.min()))
                degenerate = np.flatnonzero(area <= 1e-12)
                if len(degenerate):
                    issues.append(f"{where}: {len(degenerate)} degenerate faces from triangle "
                                  f"{start+degenerate[0]} at {tri[degenerate[0]].tolist()}")
                reversed_faces += int((np.einsum("ij,ij->i", cross, normals[ix].sum(1)) < 0).sum())
                if optical:
                    continue
                points = nearest_to_origin(tri, cross)
                distances = np.linalg.norm(points, axis=1)
                i = int(distances.argmin())
                if closest is None or distances[i] < closest["distance"]:
                    closest = dict(part=where, material=label, triangle=start+i,
                                   point_xyz=points[i].tolist(), distance=float(distances[i]),
                                   gap=float(distances[i]-RADIUS))
                tip_hits += len(triangle_box(tri, *tip_box))
                for name,box in zones.items():
                    hits = triangle_box(tri, *box)
                    zone = clearance[name]
                    zone["hits"] += len(hits)
                    examples = zone["examples"]
                    for i in hits[:3-len(examples)]:
                        examples.append(dict(part=where, material=label, triangle=start+int(i),
                                             xyz=tri[i].round(6).tolist()))
    for name,zone in clearance.items():
        if zone["hits"]:
            issues.append(f"{name}: {zone['hits']} triangle(s) intrude into the access volume")
    if not tip_hits:
        issues.append("no indexed surface reaches the needle tip cell (206, 0, 0)")
    if closest is None or closest["gap"] <= 0:
        issues.append(f"mechanical surface reaches the ideal shadow sphere: {closest}")
    if not ((bounds[0] < 0).all() and (bounds[1] > 0).all()):
        issues.append("ship bounds do not span the sphere origin")
    inset = (bounds-HULL) * np.array([[1], [-1]])
    if np.any(inset < -EPS) or np.any(inset > 1+EPS):
        issues.append(f"bounds do not match the six outer voxel layers: {bounds.tolist()}")
    return dict(ok=not issues, issues=issues, sha256=sha256(data).hexdigest(),
                meshes=len(doc["meshes"]), primitives=primitives, vertices=vertices, triangles=faces,
                triangles_by_material=materials, max_normal_length_error=max_norm_error,
                min_triangle_area=min_area, faces_opposing_mean_normal=reversed_faces,
                bounds_xyz=bounds.tolist(), delta_from_block_envelope=(bounds-HULL).tolist(),
                tip_surface_hits=tip_hits, face_tolerance=EPS, clearance=clearance,
                shadow=shadow, closest_mechanical_surface=closest)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("model", nargs="?", type=Path, default=ROOT / "horizon_needle.glb")
    args = parser.parse_args()
    try:
        digest = sha256((ROOT / "horizon_needle.schem").read_bytes()).hexdigest()
        require(digest == BASE, f"schematic changed, recheck reference coordinates: {digest}")
        result = audit(args.model.read_bytes())
        result["schematic_sha256"] = digest
    except (OSError, ValueError, TypeError, KeyError, IndexError, struct.error, OverflowError) as e:
        result = dict(ok=False, issues=[str(e)])
    print(json.dumps(result, indent=2))
    return 0 if result["ok"] else 1


if __name__ == "__main__":
    sys.exit(main())
