"""Replay the production pocket and installation passes over matched mechanical preview attachments."""
import argparse
import json
import math
import os
import shutil
import subprocess
from pathlib import Path
from hashlib import sha256

BASE = Path(os.environ.get("ORBITAL_KINETIC_WORK", "build/chaos-kinetic/preview"))
OUT = Path(os.environ.get("ORBITAL_KINETIC_EVIDENCE",
                          "technical-docs/universe-united/chaos-computation/orbital/evidence/kinetic"))
PROBE = Path("src/test/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalUniverseOffscreen.java")
ENTRY = "com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalUniverseOffscreen"
ATTACHMENT_FRAME = "12-building-and-kinetic"
DEFAULT_FRAME = dict(eye=(191,129,216),target=(0,0,0),fov=55,phase=.095,deploy=1,light=0,lod=0,
                     world=("structure","causal_ring","computation_ring","expansion_ring"))


def replay_frame(args, manifest):
    frame = dict(DEFAULT_FRAME)
    pinned = manifest.get("frames", {}).get(ATTACHMENT_FRAME, {})
    if "capture_view" not in pinned:
        frame.update(pinned)
    frame.update(size=(800,600), daytime=False, reduced_motion=False, up=(0,1,0),
                 clip=(.1,900), background=(.033,.047,.070,1), daylight=1)
    if bool(args.capture_summary) != bool(args.view):
        raise ValueError("Supply --capture-summary and --view together")
    if not args.capture_summary:
        if args.clip:
            frame["clip"] = tuple(args.clip)
        return frame, args.mode or "bloom", 439661 if args.seed is None else args.seed

    capture = json.loads(args.capture_summary.read_bytes())["captures"][args.view]
    if capture.get("camera_observed") is not True:
        raise ValueError(f"{args.view} has no observed camera")
    viewport = tuple(capture[key] for key in ("width", "height"))
    size = tuple(int(value) for value in viewport)
    if viewport != size or any(value <= 0 for value in size) or tuple(capture["png_size"]) != size:
        raise ValueError(f"{args.view} framebuffer and screenshot sizes differ")
    eye = tuple(float(a)-b for a,b in zip(capture["camera"], args.site_origin, strict=True))
    yaw, pitch = (math.radians(capture[key]) for key in ("yaw","pitch"))
    sin_yaw, cos_yaw = math.sin(yaw), math.cos(yaw)
    sin_pitch, cos_pitch = math.sin(pitch), math.cos(pitch)
    forward = (-sin_yaw*cos_pitch, -sin_pitch, cos_yaw*cos_pitch)
    up = (-sin_yaw*sin_pitch, cos_pitch, cos_yaw*sin_pitch)
    target = tuple(a+b for a,b in zip(eye, forward))
    fov = float(capture["fov"])
    if not all(math.isfinite(x) for x in eye) or not 0 < fov < 180:
        raise ValueError(f"{args.view} has an invalid camera pose or FOV")
    seed = int(capture["telemetry"]["seed"])
    if args.seed is not None and args.seed != seed:
        raise ValueError("The requested seed does not match the capture receipt")
    world_time = float(capture["world_time"]) % 24000
    if not math.isfinite(world_time):
        raise ValueError(f"{args.view} has no finite world time")
    daytime = world_time < 12000
    reduced = capture.get("reduced_motion") is True
    mode = ("bloom" if capture["bloom"] else "hdr") if capture["hdr"] else "ldr"
    frame.update(eye=eye,target=target,up=up,fov=fov,size=size,daytime=daytime,
                 clip=tuple(args.clip or (.05,700)),daylight=1 if daytime else .65,
                 background=(.52,.65,.84,1) if daytime else (.019,.026,.044,1),
                 phase=0 if reduced else DEFAULT_FRAME["phase"],deploy=0 if reduced else 1,
                 reduced_motion=reduced,capture_view=args.view,capture_png_sha256=capture["png_sha256"],
                 source_eye=capture["camera"],source_origin=args.site_origin,yaw=capture["yaw"],pitch=capture["pitch"],
                 world_time=world_time,capture_mode=mode,capture_quality=capture["quality"],
                 clock="frozen" if reduced else "synthetic steady-state fixture",
                 projection_source="observed viewport and FOV option; shared offscreen clipping")
    return frame, args.mode or mode, seed


def inject(text, marker, replacement):
    if text.count(marker) != 1:
        raise ValueError("Update the offscreen harness adapter for "+marker)
    return text.replace(marker, replacement)


def java_mesh_loader():
    # The headless harness has no Minecraft singleton. Supply the exported orbital atlas sprites to
    # the production bake method; registration, hierarchy, motion, projected LOD and culling run unchanged.
    return """
    private static int previewAtlas;
    private static int kineticKernel;
    private static final OrbitalRenderer.Site profilingSite = new OrbitalRenderer.Site(BlockPos.ZERO, SEED);
    private static final Path preview = Path.of(System.getProperty("gt_shanhai.kinetic.preview"));

    private static VisualState previewReceipt() {
        return new VisualState(BlockPos.ZERO, SEED, "limit", true, 8, 100, 64, 12, 0, 0, -1,
                0x3f, 0xff, 0xffffff, -1, 0x55, 0x55, 7, 1, true, true, true, true, null,
                OrbitalDrives.legacy(0, true, 8, 100), 0xffffff);
    }

    private static float[] readHostDepth(TextureTarget target) {
        int previous = glGetInteger(GL_READ_FRAMEBUFFER_BINDING);
        var pixels = MemoryUtil.memAllocFloat(WIDTH * HEIGHT);
        try {
            glBindFramebuffer(GL_READ_FRAMEBUFFER, target.frameBufferId);
            glReadPixels(0, 0, WIDTH, HEIGHT, GL_DEPTH_COMPONENT, GL_FLOAT, pixels);
            var depth = new float[pixels.remaining()];
            pixels.get(depth);
            return depth;
        } finally {
            glBindFramebuffer(GL_READ_FRAMEBUFFER, previous);
            MemoryUtil.memFree(pixels);
        }
    }

    private static void verifyPocketDepth(float[] opaque, float[] resolved, boolean occluder) {
        int writes = 0;
        for (int i = 0; i < resolved.length; i++) {
            if (!Float.isFinite(resolved[i]) || resolved[i] < 0 || resolved[i] > opaque[i]) {
                throw new AssertionError("Pocket depth exceeded the opaque scene at pixel " + i);
            }
            if (resolved[i] == opaque[i]) continue;
            int x = i % WIDTH, y = i / WIDTH;
            if (occluder && x >= WIDTH / 3 && x < WIDTH / 3 + WIDTH / 6
                    && y >= HEIGHT / 3 && y < HEIGHT / 3 + HEIGHT / 3) {
                throw new AssertionError("Pocket overwrote foreground depth");
            }
            writes++;
        }
        if (!occluder && writes == 0) throw new AssertionError("Pocket did not resolve into the scene depth");
        System.out.println("POCKET DEPTH PASSED: " + writes + " nearer pixels, foreground=" + occluder);
    }

    private static void installPreviewMeshes(Path resourceRoot) throws Exception {
        var path=resourceRoot.resolve("assets/gt_shanhai/kinetic/meshes.json");
        var data=com.google.gson.JsonParser.parseString(Files.readString(path)).getAsJsonObject();
        var names=data.getAsJsonArray("materials");
        var modelRoot=preview.resolve("models");
        var packaged=modelRoot.resolve("assets/gt_shanhai");
        var textures=(Files.isDirectory(packaged) ? packaged : modelRoot).resolve("textures/block/chaos");
        java.util.List<String> sprites;
        try(var stream=Files.list(textures)){
            sprites=stream.map(p->p.getFileName().toString()).filter(s->s.endsWith(".png")).sorted().toList();
        }
        int grid=(int)Math.ceil(Math.sqrt(sprites.size()));
        var coats=new net.minecraft.client.renderer.texture.TextureAtlasSprite[names.size()];
        var masks=coats.clone();
        var ctor=net.minecraft.client.renderer.texture.TextureAtlasSprite.class.getDeclaredConstructor(
            ResourceLocation.class,net.minecraft.client.renderer.texture.SpriteContents.class,
            int.class,int.class,int.class,int.class);
        ctor.setAccessible(true);
        for(int i=0;i<names.size();i++) for(int mask=0;mask<=1;mask++){
            String base=names.get(i).getAsString(), name=base+(mask==0?"":"_emissive")+".png";
            int slot=sprites.indexOf(name);
            if(slot<0 && mask!=0){masks[i]=coats[i];continue;}
            if(slot<0) throw new AssertionError(name);
            var id=new ResourceLocation("gt_shanhai","block/chaos/"+base);
            try(var in=Files.newInputStream(textures.resolve(name));
                var contents=new net.minecraft.client.renderer.texture.SpriteContents(id,
                    new net.minecraft.client.resources.metadata.animation.FrameSize(16,16),
                    com.mojang.blaze3d.platform.NativeImage.read(in),
                    net.minecraft.client.resources.metadata.animation.AnimationMetadataSection.EMPTY)){
                (mask==0?coats:masks)[i]=ctor.newInstance(id,contents,grid*16,grid*16,slot%grid*16,slot/grid*16);
            }
        }
        var renderer=OrbitalKineticRenderer.class;
        var keys=renderer.getDeclaredField("meshNames"); keys.setAccessible(true);
        var meshes=renderer.getDeclaredField("meshes"); meshes.setAccessible(true);
        var bake=renderer.getDeclaredMethod("bake",com.google.gson.JsonArray.class,coats.getClass(),masks.getClass());
        bake.setAccessible(true);
        var ordered=(java.util.List<?>)keys.get(null);
        var cache=java.lang.reflect.Array.newInstance(meshes.getType().getComponentType(),ordered.size()*3);
        int i=0;
        for(Object key:ordered) for(var level:data.getAsJsonObject("meshes").getAsJsonArray(key.toString()))
            java.lang.reflect.Array.set(cache,i++,bake.invoke(null,level.getAsJsonArray(),coats,masks));
        meshes.set(null,cache);
        var image = javax.imageio.ImageIO.read(preview.resolve("atlas.png").toFile());
        int side = image.getWidth();
        var pixels = MemoryUtil.memAlloc(side*side*4);
        try {
            for (int y=0; y<side; y++) for (int x=0; x<side; x++) {
                int argb=image.getRGB(x,y);
                pixels.put((byte)(argb>>16)).put((byte)(argb>>8)).put((byte)argb).put((byte)(argb>>24));
            }
            pixels.flip();
            previewAtlas=glGenTextures();
            glBindTexture(GL_TEXTURE_2D,previewAtlas);
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_NEAREST);
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_NEAREST);
            glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA8,side,side,0,GL_RGBA,GL_UNSIGNED_BYTE,pixels);
        } finally { MemoryUtil.memFree(pixels); }
    }
    """


def replay_attachments(command, resources, frame):
    from unittest.mock import patch
    import kinetic_preview as mechanical

    assets = resources / "assets/gt_shanhai"
    packaged = BASE / "models/assets/gt_shanhai"
    for directory, pattern, prefix in (("textures/block/chaos", "*.png", ""),
                                       ("models/block", "*.json", "chaos_"), ("blockstates", "*.json", "chaos_")):
        source = assets / directory
        files = sorted(file.relative_to(source) for file in source.rglob(pattern)
                       if file.relative_to(source).as_posix().startswith(prefix))
        if not files:
            raise FileNotFoundError(f"No preview assets in {source}")
        for file in files:
            dest = packaged / directory / file
            dest.parent.mkdir(parents=True, exist_ok=True)
            shutil.copy2(source / file, dest)

    mechanical.WORK = BASE
    mechanical.EVIDENCE = OUT
    mechanical.KINETIC = assets / "kinetic"
    mechanical.SIZE = frame["size"]
    with patch.object(mechanical, "assets", lambda _: None):
        renderer = mechanical.Preview()
    try:
        subprocess.run([*command, "kinetic-layout"], check=True)
        renderer.building()
        renderer.load_kinetic()
        renderer.mechanical_shader["Daylight"] = frame["daylight"]
        renderer.field_buffer(frame)
    finally:
        renderer.ctx.release()


def run(args):
    BASE.mkdir(parents=True, exist_ok=True)
    OUT.mkdir(parents=True, exist_ok=True)
    manifest_path = OUT/"manifest.json"
    manifest = json.loads(manifest_path.read_bytes()) if manifest_path.is_file() else {}
    frame, mode, seed = replay_frame(args, manifest)
    near, far = frame["clip"]
    if not 0 < near < far or not math.isfinite(far):
        raise ValueError("--clip requires a positive near distance below a finite far distance")
    resources = args.resources
    assets = resources/"assets/gt_shanhai"
    topology = assets/"chaos"
    if not any((topology/name).is_file() for name in ("runtime.bin", "orbital-effects.json.gz")):
        raise FileNotFoundError("Supply packaged or generated orbital topology in --resources")
    if not (assets/"shaders/core/chaos_pocket.fsh").is_file():
        raise FileNotFoundError("Supply the production pocket shader and its includes in --resources")
    layout_path = assets/"kinetic/layout.json"
    nodes = json.loads(layout_path.read_bytes())["nodes"]
    gimbals = sum(node["mesh"] == "gyro" for node in nodes)
    width, height = frame["size"]
    camera_keys = ("eye","target","up","size","fov","clip","phase","deploy","reduced_motion","background","daylight","world")
    attachment_id = sha256(json.dumps([assets.resolve().as_posix(), *(frame[key] for key in camera_keys),
                sha256(layout_path.read_bytes()).hexdigest(),
                sha256((assets/"kinetic/meshes.json").read_bytes()).hexdigest()]).encode()).hexdigest()
    attached_id_path = BASE/"field-attachments.sha256"
    if args.reuse_attachments and (args.capture_summary or attached_id_path.is_file()):
        if not attached_id_path.is_file() or attached_id_path.read_text().strip() != attachment_id:
            raise ValueError("Existing attachments were baked for another camera or layout. Bake this view first.")

    code = PROBE.read_text(encoding="utf8")
    daylight = ","+str(frame["daytime"]).lower() if "boolean pocket, boolean daylight)" in code else ""
    reduced = str(frame["reduced_motion"]).lower()
    eye = ",".join(str(x) for x in frame["eye"])
    at = ",".join(str(x) for x in frame["target"])
    up = ",".join(f"{float(x)}f" for x in frame["up"])
    stage = """
                    case "kinetic-perf" -> profileInstallation(target, universe, light);
                    case "kinetic", "kinetic-layout" -> {
                        var receipt = previewReceipt();
                        var eye = new Vec3(__EYE__);
                        var aim = new Vec3(__TARGET__);
                        var passes = java.util.EnumSet.allOf(OrbitalInstallationEffects.Pass.class);
                        float time = (float) (__PHASE__ * 60 / receipt.drives().at(4).sample(0).getSpeed());
                        if (stage.equals("kinetic")) {
                            var warm = new Matrix4f().lookAt(0,0,70,0,0,0,0,1,0);
                            var projection = new Matrix4f().perspective((float)Math.toRadians(55),
                                    WIDTH / (float) HEIGHT, .1f, 900);
                            for (int i=0; !universe.uploaded() && i<240; ++i) {
                                prepareTarget(target, projection, false, false);
                                universe.drawPocket(target, warm, 2, time, .92f, .90f, .71f, 0x3f, true, false);
                                Thread.sleep(16);
                            }
                            if (!universe.uploaded()) throw new AssertionError("Pocket universe upload");
                        }
                        installationFrame(output,stage.equals("kinetic-layout") ? "layout" : "14-full-field",target,universe,light,
                            eye,aim,__FOV__f,1,passes,OrbitalUniverse.ALL_LAYERS,time,false,receipt,true__DAYLIGHT__);
                        if (stage.equals("kinetic")) {
                            installationFrame(output,"14-full-field-occluded",target,universe,light,
                                eye,aim,__FOV__f,1,passes,OrbitalUniverse.ALL_LAYERS,time,true,receipt,true__DAYLIGHT__);
                            if (bloomPreview) {
                                for (int kernel : new int[]{-1,2,6}) {
                                    kineticKernel=kernel;
                                    bloomPreview=kernel!=-1;
                                    installationFrame(output,"14-full-field",target,universe,light,
                                        eye,aim,__FOV__f,1,passes,OrbitalUniverse.ALL_LAYERS,time,false,receipt,true__DAYLIGHT__);
                                }
                                bloomPreview=true;
                                kineticKernel=0;
                            }
                            var at=OrbitalKineticRenderer.couplings().getFirst().face();
                            hdr=false;
                            Vec3 side=new Vec3(at.x,0,at.z).normalize();
                            Vec3 station=at.add(side.scale(5)).add(side.cross(new Vec3(0,1,0)).scale(3)).add(0,-.12,0);
                            installationFrame(output,"08-rotor-coupling",target,universe,light,station,at,54,0,
                                Set.of(CAUSAL_RING),0,114,false);
                            installationFrame(output,"08-six-way-extraction",target,universe,light,new Vec3(53,40,52),
                                Vec3.ZERO,54,0,Set.of(EXTRACTION,ENERGY_DUCT),0,114,false);
                        }
                        if(glGetError()!=GL_NO_ERROR) throw new AssertionError("Kinetic full-field GL error");
                    }
    """.replace("__EYE__",eye).replace("__TARGET__",at).replace("__FOV__",str(frame["fov"])).replace(
        "__PHASE__",str(frame["phase"])).replace("__DAYLIGHT__",daylight)
    import_targets = """
        if (fullPreview) {
            int tex = glGetInteger(GL_TEXTURE_BINDING_2D);
            for (boolean depth : new boolean[]{false,true}) {
                var file = preview.resolve(depth ? "opaque.depth" : "opaque.rgba");
                byte[] data = Files.readAllBytes(file);
                if(data.length != WIDTH*HEIGHT*4) throw new AssertionError("Framebuffer size");
                var buf = MemoryUtil.memAlloc(data.length);
                try {
                    buf.put(data).flip();
                    glBindTexture(GL_TEXTURE_2D,depth ? target.getDepthTextureId() : target.getColorTextureId());
                    glTexSubImage2D(GL_TEXTURE_2D,0,0,0,WIDTH,HEIGHT,depth ? GL_DEPTH_COMPONENT : GL_RGBA,
                                    depth ? GL_FLOAT : GL_UNSIGNED_BYTE,buf);
                } finally {
                    MemoryUtil.memFree(buf);
                }
            }
            glBindTexture(GL_TEXTURE_2D,tex);
        }
        var mechanicalView = com.dishanhai.gt_shanhai.config.OrbitalClientConfig.MechanicalView.NORMAL;
        float assemblyLight = fullPreview ? __LIGHT__f : 1;
        if (site.kinetic != null) {
            OrbitalKineticRenderer.draw(site.kinetic, view, false, assemblyLight, mechanicalView, previewAtlas);
            if (name.equals("14-full-field")) {
                save(dir, "12-production-opaque.png", read());
            }
            RenderSystem.depthMask(false);
            RenderSystem.enableBlend();
            RenderSystem.blendFuncSeparate(GL_SRC_ALPHA, GL_ONE, GL_ZERO, GL_ONE);
        }
        if (fullPreview && occluder) {
            RenderSystem.depthMask(true);
            paintForeground(.5f);
            RenderSystem.depthMask(false);
        }
        float[] opaqueDepth = fullPreview ? readHostDepth(target) : null;
    """.replace("__LIGHT__", str(float(frame["daylight"])))
    code = inject(code, 'case "single" ->',stage+'case "single" ->')
    code = inject(code, "OrbitalUniverse.registerShaders(event);",
                  "OrbitalUniverse.registerShaders(event); OrbitalKineticRenderer.register(event);")
    code = inject(code, "shaders.size() != expected","shaders.size() != expected + 1")
    code = inject(code, "OrbitalRingMesh.close();","OrbitalRingMesh.close(); OrbitalKineticRenderer.close(); glDeleteTextures(previewAtlas);")
    code = inject(code, "var target = new TextureTarget", "installPreviewMeshes(resourceRoot); var target = new TextureTarget")
    code = inject(code, "    private static void render(Path output", java_mesh_loader()+"\n    private static void render(Path output")
    pocket_branch = "\n        if (pocket) {"
    clear = "prepareTarget(target, projection, occluder, daylight);"+pocket_branch
    if clear not in code:
        clear = "prepareTarget(target, projection, occluder, false);"+pocket_branch
    attached="""
        if (name.equals("profile") || name.equals("warmup")) pocket = true;
        if (name.equals("profile") || name.equals("warmup") || name.equals("08-rotor-coupling")) {
            site.kinetic=OrbitalKineticRenderer.prepare(site.kinetic,camera,receipt,time*20,false);
        }
        if (fullPreview || name.equals("layout")) {
            site.kinetic=OrbitalKineticRenderer.prepare(null,camera,receipt,time*20,__REDUCED__);
            if(site.kinetic==null || site.kinetic.groups.length!=__NODES__) throw new AssertionError("Frame layout");
            var groups=new com.google.gson.JsonArray();
            for(int group:site.kinetic.groups) groups.add(group<0 ? -1 : group%3);
            Files.writeString(preview.resolve("field-lod.json"),groups.toString());
            if(name.equals("layout")) { site.close(); return; }
            try (var frames = new java.io.DataInputStream(Files.newInputStream(
                        preview.resolve("gyro.frames")))) {
                int count=0;
                for(int index=0;index<site.kinetic.gyro.length;index++) {
                    for(int orbit=0;orbit<site.kinetic.gyro[index].length;orbit++) {
                        if (site.kinetic.gyro[index][orbit]==null) continue;
                        var columns=site.kinetic.gyro[index][orbit].get(new float[16]);
                        for(float expected : columns)
                            if(Math.abs(expected-frames.readFloat())>1e-4) throw new AssertionError("Gimbal pose mismatch");
                        if(Math.abs(site.kinetic.gyroRadius[index][orbit]-frames.readFloat())>1e-4)
                            throw new AssertionError("Gimbal radius mismatch");
                        count++;
                    }
                }
                if(count!=__GIMBALS__ || frames.read()!=-1) throw new AssertionError("Unexpected gimbal count");
            }
            System.out.println("KINETIC MATRICES PASSED: __GIMBALS__ gimbals at the pocket clock");
        }
    """.replace("__REDUCED__",reduced).replace("__NODES__",str(len(nodes))).replace("__GIMBALS__",str(gimbals))
    view = "var view = new Matrix4f().lookAt(eye.toVector3f(), at.toVector3f(), new org.joml.Vector3f(0, 1, 0));"
    code = inject(code, view, f"""boolean fullPreview = name.startsWith("14-full-field");
        boolean useReplayCamera = fullPreview || name.equals("layout");
        var view = new Matrix4f().lookAt(eye.toVector3f(), at.toVector3f(),
                useReplayCamera ? new org.joml.Vector3f({up}) : new org.joml.Vector3f(0, 1, 0));""")
    projection = "WIDTH / (float) HEIGHT, .1f, 900);\n        var rotation"
    code = inject(code, projection, f"""WIDTH / (float) HEIGHT,
                useReplayCamera ? {near}f : .1f, useReplayCamera ? {far}f : 900);\n        var rotation""")
    code = inject(code, "        var site = new OrbitalRenderer.Site(BlockPos.ZERO, SEED);",
                  '''        if (name.equals("profile") || name.equals("warmup")) receipt = previewReceipt();
        var site = name.equals("profile") ? profilingSite : new OrbitalRenderer.Site(BlockPos.ZERO, SEED);''')
    target_setup = clear.removesuffix(pocket_branch).replace("occluder,", "occluder && !fullPreview,")
    code = inject(code, clear, attached+target_setup+import_targets+pocket_branch)
    hdr_begin = 'if (hdr && !OrbitalHdr.begin(target)) throw new AssertionError("RGBA16F target unavailable");'
    code = inject(code, hdr_begin, """float[] pocketDepth = fullPreview ? readHostDepth(target) : null;
        if (fullPreview) verifyPocketDepth(opaqueDepth, pocketDepth, occluder);
        """+hdr_begin)
    composite = """            if (hdr) OrbitalHdr.composite(target, bloomPreview);
            if (dir == null) return;"""
    code = inject(code, composite, """
            if (site.kinetic != null) {
                OrbitalKineticRenderer.draw(site.kinetic, view, true, assemblyLight, mechanicalView, previewAtlas);
            }
            if (fullPreview && !Arrays.equals(pocketDepth, readHostDepth(target))) {
                throw new AssertionError("Installation fields changed the resolved pocket depth");
            }
            if (name.equals("14-full-field") && hdr && (bloomPreview || kineticKernel != 0)) {
                var glow = Files.createDirectories(dir.resolve("bloom"));
                if (kineticKernel==-1) dumpHdr(glow);
                OrbitalHdr.composite(target,kineticKernel!=-1, Math.max(0,kineticKernel));
                String file=switch(kineticKernel){case -1 -> "off"; case 2 -> "extracted";
                    case 6 -> "sum"; default -> "on";};
                if (kineticKernel>=2) {
                    int previous=glGetInteger(GL_READ_FRAMEBUFFER_BINDING);
                    glBindFramebuffer(GL_READ_FRAMEBUFFER,OrbitalHdr.glowTarget());
                    var buffer=MemoryUtil.memAlloc(WIDTH*HEIGHT*4*Float.BYTES);
                    try {
                        glReadPixels(0,0,WIDTH,HEIGHT,GL_RGBA,GL_FLOAT,buffer);
                        var pixels = new byte[buffer.remaining()];
                        buffer.get(pixels);
                        Files.write(glow.resolve(file+".rgba32f"),pixels);
                    } finally {
                        MemoryUtil.memFree(buffer);
                        glBindFramebuffer(GL_READ_FRAMEBUFFER,previous);
                    }
                } else save(glow,file+".png",read());
                if (!Arrays.equals(pocketDepth, readHostDepth(target))) {
                    throw new AssertionError("HDR kernel changed the resolved pocket depth");
                }
                if (kineticKernel!=0) return;
            } else if (hdr) OrbitalHdr.composite(target, bloomPreview);
            if (fullPreview && !Arrays.equals(pocketDepth, readHostDepth(target))) {
                throw new AssertionError("Compositing changed the resolved pocket depth");
            }
            if (dir == null) return;""")
    source=BASE / PROBE.name
    source.write_text(code,encoding="utf8")
    classes=BASE/"field-classes"
    classes.mkdir(exist_ok=True)
    options = [line.strip().strip('"') for line in args.classpath.read_text(encoding="utf-8-sig").splitlines()]
    cp = next(options[i+1] for i, option in enumerate(options) if option in ("-cp", "-classpath", "--class-path"))
    forge = args.build/"classes"
    if not (forge/"java/main/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalKineticRenderer.class").is_file():
        raise FileNotFoundError("Compile the kinetic Forge client and pass its build directory using --build")
    cp=os.pathsep.join((classes.as_posix(),(forge/"java/main").as_posix(),(forge/"kotlin/main").as_posix(),
                       (forge/"java/test").as_posix(),
                       resources.as_posix(),"libs/kotlinforforge-4.12.0-all.jar",cp))
    path=BASE/"field.args"
    sources = [source]
    if args.profile or args.acceptance:
        original = Path("src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StarLifterProfile.java")
        bridge = BASE / original.name
        bridge.write_text(original.read_text(encoding="utf8").replace(
            "GTDishanhaiMod.LOGGER", "com.mojang.logging.LogUtils.getLogger()"),encoding="utf8")
        sources.append(bridge)
    path.write_text(f'-encoding\nUTF-8\n-proc:none\n-cp\n"{cp}"\n-d\n"{classes.as_posix()}"\n' +
                    "".join(f'"{p.as_posix()}"\n' for p in sources),encoding="utf8")
    subprocess.run([args.jdk/"bin/javac","@"+str(path)],check=True)
    path.write_text(f'-cp\n"{cp}"\n{ENTRY}\n')
    java=[args.jdk/"bin/java","-Dgt_shanhai.kinetic.preview="+BASE.as_posix(),
          f"-Dchaos.probe.seed={seed}",f"-Dchaos.probe.width={width}",f"-Dchaos.probe.height={height}"]
    command=[*java,"@"+str(path),str(OUT),mode,str(resources)]
    if args.compile_only:
        print(f"Compiled {width}x{height} {mode} replay at {frame['fov']} degrees using {len(nodes)} layout nodes")
        return
    if not args.reuse_attachments:
        replay_attachments(command, resources, frame)
        attached_id_path.write_text(attachment_id,encoding="utf8")
    subprocess.run([*command,"kinetic"],check=True)
    if args.acceptance:
        devices=OUT/"facilities"
        for stage in ("device", "single"):
            subprocess.run([*java,"@"+str(path),str(devices),"ldr",str(resources),stage],check=True)
    if args.profile or args.acceptance:
        profile=OUT/"offscreen-shdt.csv"
        subprocess.run([*java,"-Dgt_shanhai.starLifter.profile="+profile.as_posix(),
                        "-Dgt_shanhai.starLifter.profileStride=1","@"+str(path),str(OUT),"ldr",
                        str(resources),"kinetic-perf"],check=True)
    from collections import Counter
    manifest.setdefault("frames", {})
    counts=Counter(json.loads((BASE/"field-lod.json").read_bytes()))
    frame["projectedLodCounts"]={str(lod):counts[lod] for lod in range(-1,3)}
    frame["lodMode"]="Forge Frame.prepare projected bounds"
    manifest["frames"][ATTACHMENT_FRAME]=frame
    renderer=forge/"java/main/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalKineticRenderer.class"
    checked_resources = ("kinetic/layout.json", "kinetic/meshes.json", "shaders/core/chaos_pocket.fsh",
                         "shaders/core/chaos_kinetic.fsh", "shaders/core/chaos_primordial.fsh",
                         "shaders/core/chaos_stellar_surface.fsh", "shaders/core/chaos_capture.fsh",
                         "shaders/core/chaos_genesis.fsh")
    field_inputs = {name:sha256((assets/name).read_bytes()).hexdigest() for name in checked_resources}
    field_inputs.update({name:sha256((BASE/name).read_bytes()).hexdigest()
                         for name in ("opaque.rgba","opaque.depth","gyro.frames")})
    manifest["frames"]["14-full-field"] = dict(frame,light=1,bloom=mode=="bloom",mode=mode,
        corePass="OrbitalUniverse.drawPocket", seed=seed, receipt="simulated limit / 100",
        assemblyNodes=len(nodes), gimbalMatrices=gimbals, nearDepthCheck="opaque foreground preserved; only pocket resolves depth",
        rendererClassSha256=sha256(renderer.read_bytes()).hexdigest(), inputSha256=field_inputs)
    manifest_path.write_text(json.dumps(manifest,indent=2),encoding="utf8")


if __name__=="__main__":
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument("--jdk",type=Path,default=Path("C:/Program Files/Java/jdk-21.0.11"))
    p.add_argument("--classpath",type=Path,default=Path("build/chaos-effects-v5/qa/v5-probe.args"))
    p.add_argument("--build",type=Path,default=Path("build/chaos-kinetic/forge-build"))
    p.add_argument("--resources",type=Path,default=Path("build/chaos-kinetic/forge-build/resources/main"))
    p.add_argument("--mode", choices=("ldr","hdr","bloom"), help="otherwise use the captured setting or Bloom")
    p.add_argument("--seed", type=int, help="otherwise use the captured seed or 439661")
    p.add_argument("--capture-summary", type=Path, help="actual Forge capture-summary.json")
    p.add_argument("--view", help="named view in --capture-summary")
    p.add_argument("--site-origin", type=float, nargs=3, metavar=("X","Y","Z"), default=(5120.5,128.5,4096.5))
    p.add_argument("--clip", type=float, nargs=2, metavar=("NEAR","FAR"), help="shared offline projection planes")
    p.add_argument("--compile-only", action="store_true", help="prepare the Java driver without opening a GL context")
    p.add_argument("--reuse-attachments",action="store_true",help="reuse the pinned building color and depth")
    p.add_argument("--profile",action="store_true",help="run warmed SHDT without recapturing the individual devices")
    p.add_argument("--acceptance", action="store_true", help="also capture effects and SHDT timing")
    run(p.parse_args())
