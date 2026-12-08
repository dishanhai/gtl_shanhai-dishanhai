"""Offscreen geometry acceptance for the Forge kinetic resources (Python, numpy, Pillow, ModernGL)."""
import argparse
import json
import math
import os
from collections import defaultdict
from functools import lru_cache
from pathlib import Path
from hashlib import sha256
from zipfile import ZipFile

import moderngl as gl
import numpy as np
from PIL import Image, ImageDraw
from scipy.spatial.transform import Rotation

from verify import read_runtime
from orbital_assets import VECTORS, axis_of, assets, face_rect
from orbital_material_review import NON_OCCLUDING, Review, surface_point, transform

ROOT = Path(__file__).resolve().parents[2]
WORK = Path(os.environ.get("ORBITAL_KINETIC_WORK", ROOT / "build/chaos-kinetic/preview"))
EVIDENCE = Path(os.environ.get("ORBITAL_KINETIC_EVIDENCE",
                              ROOT / "technical-docs/universe-united/chaos-computation/orbital/evidence/kinetic"))
KINETIC = ROOT / "src/main/resources/assets/gt_shanhai/kinetic"
SIZE = (800, 600)
EYE = (191, 129, 216)
TARGET = (0, 0, 0)
FOV = 55
FACES = [(0,1,3,2), (4,6,7,5), (0,4,5,1), (2,3,7,6), (0,2,6,4), (1,5,7,3)]

TRI = [0,1,2,0,2,3]
ARCHIVE = Path(os.environ.get("ORBITAL_KINETIC_CTS",
    ROOT/"build/chaos-structure/resources/assets/gt_shanhai/chaos/orbital.cts"))
ACCESS = {"industrial_stairs", "service_ladder"}
QUARTER_TURN = ("north", "east", "south", "west")


def access_transform(point, facing, invert, vector=False):
    if invert:
        x, y, z = point
        diameter = 0 if vector else 16
        point = x, diameter - y, diameter - z
    return transform(point, facing, vector)


def camera(eye, target, fov, up=(0,1,0), clip=(.1,900)):
    forward = np.subtract(target, eye, dtype=float)
    forward /= np.linalg.norm(forward)
    right = np.cross(forward, up)
    right /= np.linalg.norm(right)
    view = np.eye(4)
    view[:3,:3] = np.array([right, np.cross(right,forward), -forward])
    view[:3,3] = -view[:3,:3] @ eye
    near, far = clip
    f = 1 / math.tan(math.radians(fov) / 2)
    projection = np.array([[f * SIZE[1]/SIZE[0],0,0,0], [0,f,0,0],
                           [0,0,-(far+near)/(far-near),-2*far*near/(far-near)], [0,0,-1,0]])
    return projection, view


def quad(points, normal, uv, tex, light):
    return np.column_stack((points, np.tile(normal,(4,1)), uv, [tex]*4, [light]*4))[TRI].astype("f4")


class Preview:
    def __init__(self):
        WORK.mkdir(parents=True, exist_ok=True)
        EVIDENCE.mkdir(parents=True, exist_ok=True)
        self.ctx = gl.create_standalone_context(require=330)
        self.color = self.ctx.texture(SIZE, 4)
        self.depth = self.ctx.depth_texture(SIZE)
        self.target = self.ctx.framebuffer([self.color], self.depth)
        self.target.use()
        self.ctx.enable(gl.DEPTH_TEST)
        self.program = self.ctx.program(vertex_shader="""#version 330
            uniform mat4 viewProj, model;
            in vec3 position, normal;
            in vec2 uv;
            in float layer, light;
            out vec2 st;
            flat out float tex, emissive;
            out vec3 n;
            void main(){
                gl_Position=viewProj*model*vec4(position,1);
                n=normalize(transpose(inverse(mat3(model)))*normal);
                st=uv; tex=layer; emissive=light;
            }""", fragment_shader="""#version 330
            uniform sampler2DArray atlas;
            uniform float power;
            uniform float daylight;
            in vec2 st; in vec3 n;
            flat in float tex, emissive;
            out vec4 color;
            void main(){
                vec4 c=texture(atlas,vec3(st,tex));
                if(c.a < .3) discard;
                float sun=max(dot(normalize(n), normalize(vec3(-.5,.9,.3))),0.);
                float sky=.58+.22*max(n.y,0.)+.5*sun;
                color=vec4(c.rgb*(sky*daylight+power*emissive),1);
            }""")
        model_root = WORK / "models"
        assets(model_root)
        art = model_root / "assets/gt_shanhai"
        if not art.exists():
            art = model_root
        self.art = art
        sprites = sorted((art / "textures/block/chaos").glob("*.png"))
        self.sprites = {s.stem:i for i,s in enumerate(sprites)}
        pixels = b"".join(Image.open(s).convert("RGBA").crop((0,0,16,16)).tobytes() for s in sprites)
        self.atlas = self.ctx.texture_array((16,16,len(sprites)),4,pixels)
        self.atlas.build_mipmaps()
        self.atlas.filter = (gl.NEAREST_MIPMAP_LINEAR, gl.NEAREST)
        self.atlas.use()
        grid = math.ceil(math.sqrt(len(sprites)))
        self.atlas_side = grid*16
        atlas_image = Image.new("RGBA",(self.atlas_side,self.atlas_side))
        for i,s in enumerate(sprites):
            with Image.open(s) as im:
                atlas_image.paste(im.convert("RGBA").crop((0,0,16,16)), (i%grid*16,i//grid*16))
        atlas_image.save(WORK/"atlas.png")
        self.mechanical_atlas = self.ctx.texture(atlas_image.size,4,atlas_image.tobytes())
        self.mechanical_atlas.filter = (gl.NEAREST,gl.NEAREST)
        source = KINETIC.parent / "shaders/core"
        fragment = (source/"chaos_kinetic.fsh").read_text(encoding="utf-8")
        for include in ("chaos_color.glsl", "chaos_pocket_ray.glsl"):
            directive = f"#moj_import <gt_shanhai:{include}>"
            if directive in fragment:
                source_text = (source.parent/"include"/include).read_text(encoding="utf-8")
                fragment = fragment.replace(directive, source_text)
        self.mechanical_shader = self.ctx.program(
            vertex_shader=(source/"chaos_kinetic.vsh").read_text(encoding="utf-8"),
            fragment_shader=fragment)
        self.mechanical_shader["ModelViewMat"].write(np.eye(4,dtype="f4").tobytes())
        self.mechanical_shader["Daylight"] = 1
        if "LinearTarget" in self.mechanical_shader:
            self.mechanical_shader["LinearTarget"] = 0
        self.mechanical_atlas.use(location=1)
        self.mechanical_shader["Atlas"] = 1
        self.palette_grid = grid
        self.review = Review({}, {"assets/gt_shanhai/"+x.relative_to(art).as_posix():x.read_bytes()
                                  for x in (art/"models/block").rglob("*.json")})
        self.solid = {}
        self.nodes = []
        self.worlds = {}
        self.manifest = {"renderer":self.ctx.info["GL_RENDERER"], "size":SIZE,"frames":{}}

    def upload(self, data):
        buf = self.ctx.buffer(np.ascontiguousarray(data, dtype="f4"))
        return self.ctx.vertex_array(self.program, [(buf,"3f 3f 2f 1f 1f","position","normal","uv","layer","light")])

    def building(self):
        cells = {pos:(block.removeprefix("gt_shanhai:chaos_").partition("["),part)
                 for pos,(stage,block,part) in read_runtime(ARCHIVE).items() if stage != 9}
        self.manifest["nonAir"] = len(cells)
        self.manifest["ctsSha256"] = sha256(ARCHIVE.read_bytes()).hexdigest()
        world = {pos:(material,dict(item.split("=") for item in state.rstrip("]").split(",")).get("facing", "north")
                      if state else "north") for pos,((material,_,state),_) in cells.items()}
        variants = self.access_variants() if any(key in ACCESS for key, _ in world.values()) else {}
        partial = NON_OCCLUDING | ACCESS
        groups = defaultdict(list)
        # Bake external block faces in batches. Multipart data buses and matrix panels use their actual neighbor state.
        for pos, ((key,_,state),part) in cells.items():
            mask = tuple(normal for normal in VECTORS.values()
                         if world.get(tuple(a+b for a,b in zip(pos,normal)),("air",))[0] not in partial
                         and tuple(a+b for a,b in zip(pos,normal)) in world)
            if len(mask)==6 and key not in partial:
                continue
            invert = False
            if key in ACCESS:
                properties = set(state.rstrip("]").split(","))
                variant = next(v for requirements, v in variants[key] if requirements <= properties)
                models = (variant["model"].removeprefix("gt_shanhai:block/chaos_"),)
                orientation = QUARTER_TURN[variant.get("y", 0) // 90]
                invert = variant.get("x") == 180
            else:
                models, orientation = self.review.block_pieces(world,pos)
            group = part if part in ("causal_ring","computation_ring","expansion_ring") else "structure"
            for m in models:
                groups[group,m,orientation,invert,mask].append(pos)
        chunks = defaultdict(list)
        for (group, m, orientation, invert, mask), positions in groups.items():
            verts = self.block_mesh(m,orientation,invert,mask)
            if verts is None:
                continue
            batch = np.tile(verts,(len(positions),1,1))
            batch[:,:,:3] += np.array(positions, dtype="f4")[:,None,:]
            chunks[group].append(batch.reshape(-1,10))
        for group, data in chunks.items():
            self.worlds[group] = self.upload(np.concatenate(data))
        print("Building", len(world), "blocks", flush=True)

    def access_variants(self):
        gradle_cache = Path(os.environ.get("GRADLE_USER_HOME", Path.home() / ".gradle"))
        default = gradle_cache / "caches/forge_gradle/minecraft_repo/versions/1.20.1/client.jar"
        client = Path(os.environ.get("ORBITAL_KINETIC_MINECRAFT_JAR", default))
        if not client.is_file():
            raise FileNotFoundError(f"Set ORBITAL_KINETIC_MINECRAFT_JAR to the Minecraft 1.20.1 client JAR: {client}")
        with ZipFile(client) as jar:
            for name in ("industrial_stairs", "industrial_stairs_inner", "industrial_stairs_outer"):
                model = self.review.models[name]
                parent = model["parent"].removeprefix("minecraft:")
                model["elements"] = json.loads(jar.read(f"assets/minecraft/models/{parent}.json"))["elements"]
        return {key: [(set(state.split(",")), variant) for state, variant in json.loads(
            (self.art / f"blockstates/chaos_{key}.json").read_bytes())["variants"].items()] for key in ACCESS}

    @lru_cache(None)
    def block_mesh(self, name, orientation, invert, mask):
        model = self.review.models[name]
        faces = []
        for el in model["elements"]:
            if el.get("forge_data"):
                continue
            for face, desc in el["faces"].items():
                normal = access_transform(VECTORS[face],orientation,invert,True)
                if desc.get("cullface") and normal in mask:
                    continue
                a = axis_of(face)
                d = el["to" if sum(VECTORS[face])>0 else "from"][a]
                u,v,U,V = desc["uv"]
                uv = np.array([(u,v),(U,v),(U,V),(u,V)])
                x, y, X, Y = face_rect(face, el["from"], el["to"])
                bounds = ((x,y),(X,y),(X,Y),(x,Y))
                xyz = [access_transform(surface_point(face,d,x,y),orientation,invert) for x,y in bounds]
                tex = self.sprites[self.review.resolve(model,desc["texture"])]
                faces.append(quad(np.array(xyz)/16-.5,normal,uv/16,tex,0))
        return np.concatenate(faces) if faces else None

    def load_kinetic(self):
        mesh = json.loads((KINETIC/"meshes.json").read_bytes())
        self.nodes = json.loads((KINETIC/"layout.json").read_bytes())["nodes"]
        self.manifest["kineticInstances"]=len(self.nodes)
        self.manifest["inputs"]={p.name:sha256(p.read_bytes()).hexdigest() for p in
                                  [KINETIC/"layout.json",KINETIC/"meshes.json",
                                   *(KINETIC.parent/"shaders/core").glob("chaos_kinetic.*")]}
        self.manifest["baselineCommit"]="2381f5772b8ac1f406366d01052bf8c823758fc2"
        for name, levels in mesh["meshes"].items():
            for lod, solids in enumerate(levels):
                faces = []
                for obj in solids:
                    corners = np.array(obj["corners"])
                    tex = self.sprites[mesh["materials"][obj["material"]].split("/")[-1]]
                    for face, indices in enumerate(FACES):
                        if not (obj.get("faces",63) >> face & 1):
                            continue
                        p = corners[list(indices)]
                        sprite=mesh["materials"][obj["material"]]
                        mask=self.sprites.get(sprite+"_emissive",tex)
                        st=np.array([[.02,.02],[15.98,.02],[15.98,15.98],[.02,15.98]])
                        def atlas_uv(layer):
                            return (st+np.array([layer%self.palette_grid,layer//self.palette_grid])*16)/self.atlas_side
                        color=(round(obj["light"]*255)/255,1,1,1)
                        for tri in (TRI[:3],TRI[3:]):
                            points=p[tri]
                            normal=np.cross(points[1]-points[0],points[2]-points[0])
                            if np.linalg.norm(normal)<1e-9:
                                continue
                            normal /= np.linalg.norm(normal)
                            faces.append(np.column_stack((points,np.tile(color,(3,1)),atlas_uv(tex)[tri],
                                         np.tile(normal,(3,1)),np.rint(atlas_uv(mask)[tri]*32767))))
                verts=np.concatenate(faces).astype("f4")
                buf=self.ctx.buffer(verts[:,:12].copy())
                maskbuf=self.ctx.buffer(verts[:,12:].astype("i4"))
                self.solid[name,lod] = self.ctx.vertex_array(self.mechanical_shader,[
                    (buf,"3f 4f 2f 3f","Position","Color","UV0","Normal"),(maskbuf,"2i","UV2")])

    def draw(self, eye, target, fov, phase, deploy, light, lod, choose, world=(), inner=None, projected=None,
             debug=0, drives=None, up=(0,1,0), clip=(.1,900), background=(.033,.047,.070,1), world_daylight=1):
        self.target.clear(*background,depth=1)
        projection, view = camera(eye,target,fov,up,clip)
        self.program["viewProj"].write((projection @ view).T.astype("f4").tobytes())
        self.program["model"].write(np.eye(4,dtype="f4").tobytes())
        self.program["power"] = light
        self.program["daylight"] = world_daylight
        for key in world:
            self.worlds[key].render()
        shader=self.mechanical_shader
        shader["ProjMat"].write(projection.T.astype("f4").tobytes())
        shader["ModelViewMat"].write(view.T.astype("f4").tobytes())
        shader["DebugView"] = debug
        batches=defaultdict(list)
        poses = []
        for node in self.nodes:
            position = np.eye(4)
            position[:3,3] = node["position"]
            axis = np.array(node["axis"], dtype=float)
            stage = 4 if node["kind"]=="node" else 7 if node["kind"]=="panel" else 5+node["index"]
            at = drives[stage] if drives is not None else None
            node_phase, node_inner = (float(at["phase"]),float(at["innerPhase"])) if at is not None else (phase,inner)
            node_deploy = float(at["deployment"]) if at is not None else deploy
            node_light = min(light,float(at["glow"])) if at is not None else light
            delay = (node["index"] % 8)*.022 + (.16 if node["mesh"]=="wing" else 0)
            span = 1 - .154 - (.16 if node["mesh"]=="wing" else 0)
            travel = np.clip((node_deploy-delay)/span,0,1)
            turns = node_inner if node_inner is not None and node["kind"]=="node" and node["parent"]>=0 else node_phase
            angle = 2*math.pi * turns * node["rpm"] + math.radians(node["travel"])*travel
            joint = Rotation.from_rotvec(axis*angle)
            rest = Rotation.from_quat(node["orientation"])
            if node.get("slide"):
                opening = float(at["latchOpening"]) if at is not None else float(node_deploy > 0)
                position[:3,3] += rest.apply(axis * node["slide"] * opening)
            position[:3,:3] = (rest*joint).as_matrix()
            if node["parent"] >= 0:
                position = poses[node["parent"]] @ position
            poses.append(position)
            detail=lod if projected is None else projected[len(poses)-1]
            if detail>=0 and choose(node):
                matrix = position @ np.diag([*node["scale"],1])
                matrix[3,0]=node_light*(.83+.17*math.cos(2*math.pi*(turns*node["rpm"]+node["index"]*.137)))
                matrix[3,1]=math.fmod(turns,1)
                matrix[3,2]=node["mesh"]=="core"
                batches[node["mesh"],detail].append(matrix.T)
        self.ctx.wireframe = debug==5
        for field in range(2 if light>0 and debug==0 else 1):
            shader["Field"] = field
            if field:
                self.ctx.enable(gl.BLEND)
                self.ctx.blend_func = gl.SRC_ALPHA,gl.ONE,gl.ZERO,gl.ONE
                self.target.depth_mask = False
            for key,matrices in batches.items():
                for i in range(0,len(matrices),32):
                    active=matrices[i:i+32]
                    packed=np.zeros((32,4,4),dtype="f4")
                    packed[:len(active)]=active
                    shader["Parts"].write(packed.tobytes())
                    self.solid[key].render(instances=len(active))
        self.poses=poses
        self.ctx.wireframe=False
        self.target.depth_mask=True
        self.ctx.disable(gl.BLEND)
        return Image.frombytes("RGB",SIZE,self.target.read(components=3)).transpose(Image.Transpose.FLIP_TOP_BOTTOM)

    def still(self, name, args):
        im = self.draw(**args)
        im.save(EVIDENCE/(name+".png"))
        self.manifest["frames"][name] = {k:v for k,v in args.items() if k!="choose"}
        return im

    def movie(self, name, samples, render, description, duration=100):
        frames = [render(sample) for sample in samples]
        frames[0].save(EVIDENCE/(name+".webp"), save_all=True, append_images=frames[1:], duration=duration,loop=0,
                       lossless=False,quality=90,method=4)
        with Image.open(EVIDENCE/(name+".webp")) as check:
            if not check.is_animated or check.n_frames<3:
                raise ValueError(f"Missing motion in {name}")
            self.manifest["frames"][name] = dict(samples=len(samples),encodedFrames=check.n_frames,
                                                  durationMs=duration*len(samples),description=description)

    def capture(self, trace=None):
        def family(kind,index=None):
            return lambda n:n["kind"]==kind and (index is None or n["index"]==index)
        def view(eye, focus, selection, fov=42):
            return dict(eye=list(map(float,eye)),target=list(map(float,focus)),fov=fov,phase=.095,deploy=1,light=0,
                        lod=0,choose=selection,world=[])
        def locus(mesh, index):
            return next(n for n in self.nodes if n["mesh"]==mesh and n["index"]==index)
        rings = view((82,107,154), (0,6,0), family("ring"), 47)
        self.still("01-three-rotors",rings)
        causal = view((54,-45,66), (0,-4,0),family("ring",0),48)
        causal["world"] = ["causal_ring"]
        self.still("02-stator-and-rotors",causal)
        focus = (41,22.8,45)
        armor = view(np.add(focus,(7,6,10)),focus,family("ring",1),49)
        self.still("03-compute-armor",armor)
        self.movie("04-rotor-motion", np.linspace(0,8,48),
                   lambda t:self.draw(**(armor | {"phase":t/60})), "8 simulated seconds; fixed hardware inspection camera.")

        def panel(index):
            n=locus("panel",index)
            q=Rotation.from_quat(n["orientation"])
            focus=np.array(n["position"])+q.apply([2.6,.1,0])
            return view(focus+q.apply([5,8,8]),focus,family("panel",index),43)
        p=panel(0)
        self.still("05-panel-parked", p | {"deploy":0})
        self.still("06-panel-deployed",p)
        panels=[panel(i) for i in (0,3,7)]
        def sequence(t):
            sheet=Image.new("RGB",(900,225))
            for i, vp in enumerate(panels):
                im=self.draw(**(vp | {"deploy":t}))
                sheet.paste(im.resize((300,225), Image.Resampling.LANCZOS),(300*i,0))
            return sheet
        self.movie("07-panel-sectors",np.linspace(0,1,32),sequence,
                   "Sectors 0,3,7; simultaneous views, same deployment input and staggered hinge thresholds.")

        n=locus("gyro",0)
        focus=n["position"]
        node=view(np.add(focus,(6,3,7)),focus,family("node",0),46)
        node["phase"]=0
        self.still("08-dyson-gimbal",node)
        self.movie("09-triaxial-motion",np.linspace(0,12,48),lambda t:self.draw(**(node | {"phase":t/60})),
                   "12 simulated seconds; shared outer phase and locally parented inner rotation axes.")
        import csv
        path=ROOT/"build/kinetic-motion-preview.csv"
        if not path.exists():
            path=EVIDENCE/"motion.csv"
        if not path.is_file():
            raise FileNotFoundError("Generate the server sample trace or restore evidence/kinetic/motion.csv")
        with path.open() as source:
            trajectory=list(csv.DictReader(source))[::5]
        self.movie("10-node-power-cycle",trajectory,lambda r:self.draw(**(node | {
            "phase":float(r["phase"]),"inner":float(r["innerPhase"]),"light":float(r["glow"]),
            "deploy":float(r["deployment"])})), "Authoritative motion evaluator; sample tick and state in motion.csv.")
        if path != EVIDENCE/"motion.csv":
            (EVIDENCE/"motion.csv").write_bytes(path.read_bytes())

        scene = view(EYE,TARGET,lambda n:True,FOV)
        self.still("11-far-kinetic",scene | {"lod":2})
        self.movie("11-far-running",np.linspace(0,50,35),lambda t:self.draw(**(scene | {
            "phase":t/60,"lod":2,"world":list(self.worlds)})), "50 simulated seconds, fixed far camera, LOD 2.")
        self.still("12-building-and-kinetic",scene | {"world":list(self.worlds)})
        self.still("13-geometry-only",scene)
        if trace is not None:
            self.capture_diagnostics(scene, armor, panels, node, causal, Path(trace))
        self.draw(**(scene | {"world":list(self.worlds),"light":1}))
        # The V5 facility pass uses the same nested gyro axes as the rigid pass.
        gyro=[[*pose.T.flatten(),node["scale"][0]] for node,pose in zip(self.nodes,self.poses) if node["mesh"]=="gyro"]
        np.asarray(gyro,dtype=">f4").tofile(WORK/"gyro.frames")
        (WORK/"opaque.rgba").write_bytes(self.color.read())
        (WORK/"opaque.depth").write_bytes(self.depth.read())
        # Preserve camera, phase, power and parents across LOD.
        lod_views=[]
        for lod in range(3):
            im=self.draw(**(node | {"lod":lod})).resize((360,270),Image.Resampling.LANCZOS)
            d=ImageDraw.Draw(im);d.text((8,8),f"LOD {lod}",fill="white")
            lod_views.append(im)
        sheet=Image.new("RGB",(1080,270))
        for i,im in enumerate(lod_views):
            sheet.paste(im,(360*i,0))
        sheet.save(EVIDENCE/"15-lod.png")
        self.manifest["frames"]["15-lod"]={"lod":[0,1,2],"phase":node["phase"],"camera":node["eye"]}
        (EVIDENCE/"manifest.json").write_text(json.dumps(self.manifest,indent=2),encoding="utf8")
        print("Preview ready:", EVIDENCE, flush=True)

    @staticmethod
    def read_trace(trace):
        import csv
        samples=defaultdict(dict)
        with trace.open() as source:
            for row in csv.DictReader(source):
                samples[int(row["tick"])][int(row["stage"])]=row
        return samples

    def gyro_revolution(self, trace):
        samples=self.read_trace(trace)
        primary=[row[4] for row in samples.values()]
        phase=max(float(row["phase"]) for row in primary)
        inner=max(float(row["innerPhase"]) for row in primary)
        speed={"outer":1.25*phase,"middle":2.4*inner,"inner":3.5*inner}
        if min(speed.values())<1:
            raise ValueError("Trace must cover a complete revolution about each local axis")
        n=next(n for n in self.nodes if n["mesh"]=="gyro" and n["index"]==0)
        pivot=n["position"]
        self.movie("07-gyro-full-revolution",sorted(samples)[::4],lambda tick:self.draw(
            eye=np.add(pivot,(6,3,7)),target=pivot,fov=47,phase=0,deploy=0,light=1,lod=0,
            choose=lambda x:x["kind"]=="node" and x["index"]==0,drives=samples[tick]),
            "Full production drive trace, with at least one revolution around each joint axis.",200)
        (EVIDENCE/"motion-gyro.csv").write_bytes(trace.read_bytes())
        (EVIDENCE/"gyro-revolutions.json").write_text(json.dumps(speed,indent=2))
        manifest=json.loads((EVIDENCE/"manifest.json").read_bytes())
        manifest["frames"].update(self.manifest["frames"])
        (EVIDENCE/"manifest.json").write_text(json.dumps(manifest,indent=2))

    def capture_diagnostics(self, scene, armor, panels, node, causal, trace):
        samples=self.read_trace(trace)
        ticks=sorted(samples)[::4]
        self.still("02-stator-only",causal | {"choose":lambda n:n["rpm"]==0})
        self.still("02-rotor-only",causal | {"world":[],"choose":lambda n:n["kind"]=="ring" and n["index"]==0 and n["rpm"]!=0})
        for debug,name in enumerate(("solid","albedo","normals","depth","wireframe"),1):
            self.still("debug-"+name,scene | {"debug":debug})
            self.still("debug-node-"+name,node | {"debug":debug})
        self.draw(**scene)
        depth=np.frombuffer(self.depth.read(),dtype="f4").reshape(SIZE[1],SIZE[0])[::-1]
        ndc=2*depth-1
        linear=180/(900.1-899.9*ndc)
        visible=depth < 1
        encoded=np.where(visible,1/(1+linear*.022),0)
        Image.fromarray(np.rint(encoded*255).astype("u1")).save(EVIDENCE/"debug-depth-attachment.png")
        self.manifest["opaqueDepthPixels"]=int(visible.sum())

        def compose(views, tick):
            sheet=Image.new("RGB",(400*len(views),300))
            for i,view in enumerate(views):
                frame=self.draw(**(view | {"drives":samples[tick]}))
                sheet.paste(frame.resize((400,300),Image.Resampling.LANCZOS),(400*i,0))
            return sheet

        rings=scene | {"choose":lambda n:n["kind"]=="ring","eye":[82,107,154],"target":[0,6,0],"fov":47}
        self.movie("03-rings-authoritative",ticks,lambda t:compose([rings,armor],t),
                   "Three rings and a fixed armor closeup, all driven by the four-stage production trace.",200)
        self.movie("05-shell-authoritative",ticks,lambda t:compose(panels,t),
                   "Three hinged panels across independent sectors, including interruption and protection.",200)
        self.movie("07-gyro-authoritative",ticks,lambda t:compose([node,node | {"light":1}],t),
                   "Matched opaque and powered views of the three nested rotors and core.",200)
        self.movie("14-lod-authoritative",ticks[::2],lambda t:compose([node | {"lod":i} for i in range(3)],t),
                   "Same camera and timestamp at all three mesh levels.",400)
        (EVIDENCE/"motion-v52.csv").write_bytes(trace.read_bytes())

    def field_buffer(self, frame=None):
        if frame is None:
            self.manifest=json.loads((EVIDENCE/"manifest.json").read_bytes())
            frame=self.manifest["frames"]["12-building-and-kinetic"]
        detail=json.loads((WORK/"field-lod.json").read_bytes())
        if len(detail)!=len(self.nodes):
            raise ValueError("Production Frame does not match the preview layout")
        args={k:frame[k] for k in ("eye","target","fov","phase","deploy","light","lod","world")}
        args.update({k:frame[k] for k in ("up","clip","background") if k in frame})
        args["world_daylight"] = frame.get("daylight", 1)
        args.update(choose=lambda n:True,projected=detail)
        self.draw(**args).save(EVIDENCE/"12-building-and-kinetic.png")
        self.draw(**(args | {"choose":lambda _:False,"light":0}))
        gyro=[[*pose.T.flatten(),node["scale"][0]] for node,pose in zip(self.nodes,self.poses) if node["mesh"]=="gyro"]
        np.asarray(gyro,dtype=">f4").tofile(WORK/"gyro.frames")
        (WORK/"opaque.rgba").write_bytes(self.color.read())
        (WORK/"opaque.depth").write_bytes(self.depth.read())

    def baseline(self):
        args = dict(eye=EYE,target=TARGET,fov=FOV,phase=0,deploy=0,light=0,lod=0,
                    choose=lambda _:False,world=list(self.worlds))
        self.still("00-static-baseline",args)
        (EVIDENCE/"manifest.json").write_text(json.dumps(self.manifest,indent=2),encoding="utf8")

if __name__=="__main__":
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--baseline", action="store_true")
    p.add_argument("--field-buffer", action="store_true")
    p.add_argument("--motion-trace", type=Path)
    p.add_argument("--gyro-revolution", type=Path)
    args = p.parse_args()
    renderer = Preview()
    if args.gyro_revolution:
        renderer.load_kinetic()
        renderer.gyro_revolution(args.gyro_revolution)
        raise SystemExit(0)
    renderer.building()
    if args.field_buffer:
        renderer.load_kinetic()
        renderer.field_buffer()
    else:
        renderer.baseline()
        if not args.baseline:
            renderer.load_kinetic()
            renderer.capture(args.motion_trace)
