"""Parametric surface patches → indexed, self-contained glTF 2.0. One unit = one block."""
from collections import defaultdict
import json
from math import cos, sin, pi
import struct

import numpy as np


def linear(rgb):
    f = np.array(list(bytes.fromhex(rgb))) / 255
    return np.where(f < .04045, f / 12.92, ((f + .055) / 1.055)**2.4).round(7).tolist()


def finish(name, color, metallic, roughness, light="000000"):
    return dict(name=name, pbrMetallicRoughness=dict(
        baseColorFactor=linear(color)+[1.], metallicFactor=metallic, roughnessFactor=roughness),
        emissiveFactor=linear(light))


# Common to Blender, the portable GLB and the offline renderer. WebGL adds detail in UV space.
FINISHES = (
    finish("Porcelain", "ebeee9", .28, .30),
    finish("Titanium", "abb9c5", .61, .30),
    finish("Petrol", "264454", .58, .35),
    finish("Graphite", "252c35", .54, .41),
    dict(finish("Horizon", "000000", 0., 1.), extensions={"KHR_materials_unlit": {}}),
    finish("Champagne", "f0bd70", .78, .26),
    finish("Copper", "ae5729", .72, .34),
    finish("Bronze", "745035", .64, .38),
    finish("Steel", "627383", .77, .37),
    finish("Amber", "d57726", .41, .23, "ff7828"),
    finish("Frost", "96d3ea", .35, .24, "a2e8ff"),
    finish("Pearl", "ffeecc", .26, .20, "fff4dc"),
    finish("Glass", "102b36", .56, .12),
    finish("Beacon", "39adae", .42, .19, "47eae1"),
)
(WHITE, SILVER, TEAL, BLACK, HORIZON, GOLD, COPPER, BRONZE, STEEL, FIRE, ICE, PEARL,
 WINDOW, CYAN) = range(len(FINISHES))


def norm(v):
    return v / np.maximum(np.linalg.norm(v, axis=-1, keepdims=True), 1e-14)


def oriented(x, r, s, angle):
    """Coordinates in a longitudinal frame. The outer normal at angle zero is +Y."""
    return (x, r*cos(angle) - s*sin(angle), r*sin(angle) + s*cos(angle))


def stations(a, b, step=2.):
    return np.linspace(a, b, 1 + max(1, int(np.ceil(abs(b-a) / step))))


class Part:
    def __init__(self):
        self.surfaces = defaultdict(list)

    def patch(self, mat, vertices, uv=None, reverse=False, normals=None):
        """U×V grid with optional explicit normals to maintain smooth material boundaries."""
        p = np.asarray(vertices, dtype=float)
        m, n, _ = p.shape
        if min(m,n) < 2:
            raise ValueError("A surface needs at least two rows and columns")
        if normals is None:
            normals = norm(np.cross(np.gradient(p, axis=0), np.gradient(p, axis=1)))
            if reverse:
                normals = -normals
        if uv is None:
            # Coordinates track actual distance along the part, independent of view.
            u, v = (np.linalg.norm(np.diff(p, axis=i, prepend=np.take(p,[0],axis=i)),
                                    axis=2).cumsum(axis=i) for i in (0,1))
            uv = np.stack((u,v),axis=2)
        corners = np.arange(m*n, dtype=np.uint32).reshape(m,n)[:-1,:-1].reshape(-1,1)
        faces = (corners + np.array([[0,n,n+1, 0,n+1,1]], dtype=np.uint32)).reshape(-1,3)
        if reverse:
            faces = faces[:,::-1]
        data = np.concatenate((p,normals,uv),axis=-1).reshape(-1,8)
        self.surfaces[mat].append((data,faces))

    def quad(self, mat, a,b,c,d):
        self.patch(mat, [[a,d],[b,c]])

    def box(self, mat, low, high):
        """An axis-aligned box. Only used in the rectangular boarding complex."""
        lo, hi = np.asarray(low), np.asarray(high)
        if not np.all(hi > lo):
            raise ValueError((low,high))
        ext = np.diag(hi-lo)
        for i in range(3):
            a,b = ext[(i+1)%3], ext[(i+2)%3]
            self.quad(mat, lo, lo+b, lo+a+b, lo+a)
            self.quad(mat, hi, hi-a, hi-a-b, hi-b)

    def turned(self, contour, materials, segments=96, start=0., end=2*pi):
        """Revolve an open meridian. Trace from aft to fore for outward-facing surfaces."""
        angles = np.linspace(start,end,segments+1)
        circular = np.column_stack((np.zeros_like(angles), np.cos(angles), np.sin(angles)))
        rings = [np.array([x,0,0])+r*circular for x,r in contour]
        for j, mat in enumerate(materials):
            if mat is None:
                continue
            x,r = contour[j]
            dx,dr = np.subtract(contour[j+1], (x,r))
            normal = norm(circular*dx - np.array([dr,0,0]))
            uv = np.zeros((2,len(angles),2))
            uv[0,:,0], uv[1,:,0] = x, x+np.hypot(dx,dr)
            uv[:,:,1] = angles*(r+dr*.5)
            self.patch(mat, rings[j:j+2], uv, reverse=True, normals=[normal,normal])

    def rail(self, xs, profile, materials, angle, caps=None):
        """Sweep a CCW polygon in the (radial, lateral) plane along +X."""
        rings = np.array([[oriented(x,r,s,angle) for r,s in profile(x)] for x in xs])
        if len(materials) != rings.shape[1]:
            raise ValueError("One material per longitudinal facet required")
        for j,mat in enumerate(materials):
            if mat is None:
                continue
            edge = rings[:,[j,(j+1)%len(materials)]]
            uv = np.zeros((*edge.shape[:2],2))
            uv[:,:,0] = np.asarray(xs)[:,None]
            uv[:,1,1] = np.linalg.norm(edge[:,1]-edge[:,0],axis=1)
            self.patch(mat,edge,uv,reverse=True)
        if caps is not None:
            for idx,sgn in ((0,-1),(-1,1)):
                if isinstance(caps,tuple):
                    mat = caps[0 if idx==0 else 1]
                    if mat is None:
                        continue
                else:
                    mat = caps
                self.cap(mat,rings[idx],sgn)

    def cap(self,mat,points,sign):
        """End plate of a convex longitudinal extrusion."""
        p = np.asarray(points)
        count = len(p)
        data = np.empty((count+1,8))
        data[0,:3] = p.mean(axis=0)
        data[1:,:3] = p
        data[:,3:6] = [sign,0,0]
        data[:,6:8] = data[:,1:3]
        ix = np.arange(1,count+1,dtype=np.uint32)
        faces = np.stack((np.zeros_like(ix),ix,np.roll(ix,-1)),axis=1)
        self.surfaces[mat].append((data,faces if sign>0 else faces[:,::-1]))


class Model:
    """One mesh per assembly for editing. One primitive per finish for interoperability."""
    def __init__(self):
        self.parts = defaultdict(Part)

    def glb(self):
        binary = bytearray()
        views, accessors, meshes, nodes = [], [], [], []

        def view(data, target):
            binary.extend(bytes(-len(binary) % 4))
            spec = dict(buffer=0, byteOffset=len(binary), byteLength=data.nbytes, target=target)
            if target == 34962:
                spec["byteStride"] = 32
            views.append(spec)
            binary.extend(data.tobytes())
            return len(views)-1

        def accessor(vi, offset, data, kind, typ):
            obj = dict(bufferView=vi, byteOffset=offset, count=len(data), type=kind, componentType=typ)
            if kind == "VEC3" and not offset:
                obj.update(min=data.min(0).tolist(), max=data.max(0).tolist())
            accessors.append(obj)
            return len(accessors)-1

        for name,part in self.parts.items():
            primitives = []
            for mat, batches in sorted(part.surfaces.items()):
                starts = np.cumsum([0]+[len(v) for v,_ in batches[:-1]],dtype=np.uint32)
                vertices = np.concatenate([v for v,_ in batches]).astype("<f4")
                indices = np.concatenate([f+i for (_,f),i in zip(batches,starts)]).ravel()
                # Avoid the forbidden primitive-restart index at the top of each integer range.
                indices = indices.astype("<u2" if len(vertices)<65536 else "<u4")
                vi = view(vertices,34962)
                attrs = dict(POSITION=accessor(vi,0,vertices[:,:3],"VEC3",5126),
                             NORMAL=accessor(vi,12,vertices[:,3:6],"VEC3",5126),
                             TEXCOORD_0=accessor(vi,24,vertices[:,6:8],"VEC2",5126))
                ix = accessor(view(indices,34963),0,indices,"SCALAR",5123 if indices.itemsize==2 else 5125)
                primitives.append(dict(material=mat,attributes=attrs,indices=ix))
            nodes.append(dict(name=name,mesh=len(meshes)))
            meshes.append(dict(name=name,primitives=primitives))
        doc = dict(asset=dict(version="2.0",generator="Horizon Needle / parametric hull"),
                   scene=0, scenes=[dict(name="Horizon Needle",nodes=list(range(len(nodes))))],
                   nodes=nodes, meshes=meshes, buffers=[dict(byteLength=len(binary))],
                   bufferViews=views, accessors=accessors, materials=FINISHES,
                   extensionsUsed=["KHR_materials_unlit"])
        meta = json.dumps(doc, separators=(",",":"), allow_nan=False).encode()
        meta += b" " * (-len(meta)%4)
        binary.extend(bytes(-len(binary)%4))
        return (struct.pack("<4sIII4s",b"glTF",2,28+len(meta)+len(binary),len(meta),b"JSON") +
                meta + struct.pack("<I4s",len(binary),b"BIN\0") + binary)
