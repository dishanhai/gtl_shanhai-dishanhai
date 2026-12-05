"""Replay V5 GPU passes over the mechanical preview's full-resolution color/depth attachments."""
import argparse
import json
import os
import subprocess
from pathlib import Path

BASE = Path(os.environ.get("ORBITAL_KINETIC_WORK", "build/chaos-kinetic/preview"))
OUT = Path(os.environ.get("ORBITAL_KINETIC_EVIDENCE",
                          "technical-docs/universe-united/chaos-computation/orbital/evidence/kinetic"))
PROBE = Path("src/test/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalUniverseOffscreen.java")
ENTRY = "com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalUniverseOffscreen"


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

    private static void installPreviewMeshes(Path resourceRoot) throws Exception {
        var path=resourceRoot.resolve("assets/gt_shanhai/kinetic/meshes.json");
        var data=com.google.gson.JsonParser.parseString(Files.readString(path)).getAsJsonObject();
        var names=data.getAsJsonArray("materials");
        var textures=preview.resolve("models/textures/block/chaos");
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


def run(args):
    frame = json.loads((OUT/"manifest.json").read_bytes())["frames"]["12-building-and-kinetic"]
    eye = ",".join(str(x) for x in frame["eye"])
    at = ",".join(str(x) for x in frame["target"])
    stage = """
                    case "kinetic-perf" -> profileInstallation(target, universe, light);
                    case "kinetic", "kinetic-layout" -> {
                        var warm = new Matrix4f().lookAt(0,0,70,0,0,0,0,1,0);
                        for(int i=0; !universe.uploaded() && i<240; ++i) {
                            draw(universe,target,warm,55,0,0,false);
                            Thread.sleep(16);
                        }
                        if(!universe.uploaded()) throw new AssertionError("Universe upload");
                        installationFrame(output,stage.equals("kinetic-layout") ? "layout" : "14-full-field",target,universe,light,
                            new Vec3(EYE),new Vec3(AT),FOVf,1,
                            java.util.EnumSet.allOf(OrbitalInstallationEffects.Pass.class),
                            OrbitalUniverse.ALL_LAYERS,114,false);
                        if (stage.equals("kinetic") && hdr) for (int kernel : new int[]{-1,2,6}) {
                            kineticKernel=kernel;
                            installationFrame(output,"14-full-field",target,universe,light,
                                new Vec3(EYE),new Vec3(AT),FOVf,1,
                                java.util.EnumSet.allOf(OrbitalInstallationEffects.Pass.class),
                                OrbitalUniverse.ALL_LAYERS,114,false);
                        }
                        if (stage.equals("kinetic")) {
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
    """.replace("EYE",eye).replace("AT",at).replace("FOV",str(frame["fov"]))
    import_targets = """
        if (name.equals("14-full-field")) {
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
        if (site.kinetic != null) {
            OrbitalKineticRenderer.draw(site.kinetic, view, false, 1, mechanicalView, previewAtlas);
            if (name.equals("14-full-field")) {
                save(dir, "12-production-opaque.png", read());
            }
            RenderSystem.depthMask(false);
            RenderSystem.enableBlend();
            RenderSystem.blendFuncSeparate(GL_SRC_ALPHA, GL_ONE, GL_ZERO, GL_ONE);
        }
    """
    code = inject(PROBE.read_text(encoding="utf8"), 'case "single" ->',stage+'case "single" ->')
    code = inject(code, "OrbitalUniverse.registerShaders(event);",
                  "OrbitalUniverse.registerShaders(event); OrbitalKineticRenderer.register(event);")
    code = inject(code, "shaders.size() != expected","shaders.size() != expected + 1")
    code = inject(code, "OrbitalRingMesh.close();","OrbitalRingMesh.close(); OrbitalKineticRenderer.close(); glDeleteTextures(previewAtlas);")
    code = inject(code, "var target = new TextureTarget", "installPreviewMeshes(resourceRoot); var target = new TextureTarget")
    code = inject(code, "    private static void render(Path output", java_mesh_loader()+"\n    private static void render(Path output")
    clear = "prepareTarget(target, projection, occluder, false);"
    attached="""
        if (name.equals("profile") || name.equals("08-rotor-coupling")) {
            site.kinetic=OrbitalKineticRenderer.prepare(site.kinetic,camera,receipt,time*20,false);
        }
        if (name.equals("14-full-field") || name.equals("layout")) {
            double speed=receipt.drives().at(4).sample(0).getSpeed();
            site.kinetic=OrbitalKineticRenderer.prepare(null,camera,receipt,PHASE*1200/speed,false);
            if(site.kinetic==null || site.kinetic.groups.length!=233) throw new AssertionError("Frame layout");
            var groups=new com.google.gson.JsonArray();
            for(int group:site.kinetic.groups) groups.add(group<0 ? -1 : group%3);
            Files.writeString(preview.resolve("field-lod.json"),groups.toString());
            if(name.equals("layout")) return;
            try (var frames = new java.io.DataInputStream(Files.newInputStream(
                        preview.resolve("gyro.frames")))) {
                for(int index=0;index<8;index++) for(int orbit=0;orbit<3;orbit++) {
                    var columns=site.kinetic.gyro[index][orbit].get(new float[16]);
                    for(float expected : columns)
                        if(Math.abs(expected-frames.readFloat())>1e-4) throw new AssertionError("Gimbal pose mismatch");
                    if(Math.abs(site.kinetic.gyroRadius[index][orbit]-frames.readFloat())>1e-4)
                        throw new AssertionError("Gimbal radius mismatch");
                }
                if(frames.read()!=-1) throw new AssertionError("Unexpected gimbal count");
            }
        }
    """.replace("PHASE",str(frame["phase"]))
    code = inject(code, "var site = new OrbitalRenderer.Site(BlockPos.ZERO, SEED);",
                  'var site = name.equals("profile") ? profilingSite : new OrbitalRenderer.Site(BlockPos.ZERO, SEED);')
    code = inject(code, clear, attached+clear+import_targets)
    composite = """            if (hdr) OrbitalHdr.composite(target, bloomPreview);
            if (dir == null) return;"""
    code = inject(code, composite, """
            if (site.kinetic != null) {
                OrbitalKineticRenderer.draw(site.kinetic, view, true, 1, mechanicalView, previewAtlas);
            }
            if (name.equals("14-full-field") && hdr) {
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
                if (kineticKernel!=0) return;
            } else if (hdr) OrbitalHdr.composite(target, bloomPreview);
            if (dir == null) return;""")
    source=BASE / PROBE.name
    source.write_text(code,encoding="utf8")
    classes=BASE/"field-classes"
    classes.mkdir(exist_ok=True)
    cp=args.classpath.read_text().splitlines()[1].strip('"')
    resources = args.resources
    if not (resources/"assets/gt_shanhai/chaos/orbital-effects.json.gz").is_file():
        raise ValueError("Generate the orbital effect topology before the full-field probe")
    forge = args.build/"classes"
    if not (forge/"java/main/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalKineticRenderer.class").is_file():
        raise FileNotFoundError("Compile the kinetic Forge client and pass its build directory using --build")
    cp=os.pathsep.join((classes.as_posix(),(forge/"java/main").as_posix(),(forge/"kotlin/main").as_posix(),
                       resources.as_posix(),"libs/kotlinforforge-4.12.0-all.jar",cp))
    path=BASE/"field.args"
    sources = [source]
    if args.profile or args.acceptance:
        original = Path("src/main/java/com/dishanhai/gt_shanhai/client/renderer/preview/StarLifterProfile.java")
        bridge = BASE / original.name
        bridge.write_text(original.read_text(encoding="utf8").replace(
            "GTDishanhaiMod.LOGGER", "com.mojang.logging.LogUtils.getLogger()"),encoding="utf8")
        sources.append(bridge)
    path.write_text(f'-encoding\nUTF-8\n-cp\n"{cp}"\n-d\n"{classes.as_posix()}"\n' +
                    "".join(f'"{p.as_posix()}"\n' for p in sources),encoding="utf8")
    subprocess.run([args.jdk/"bin/javac","@"+str(path)],check=True)
    path.write_text(f'-cp\n"{cp}"\n{ENTRY}\n')
    java=[args.jdk/"bin/java","-Dgt_shanhai.kinetic.preview="+BASE.as_posix()]
    command=[*java,"@"+str(path),str(OUT),"bloom","src/main/resources"]
    if not args.reuse_attachments:
        subprocess.run([*command,"kinetic-layout"],check=True)
        import sys
        subprocess.run([sys.executable,"tools/chaos/kinetic_preview.py","--field-buffer"],check=True)
    subprocess.run([*command,"kinetic"],check=True)
    if args.acceptance:
        devices=OUT/"facilities"
        for stage in ("device", "single"):
            subprocess.run([*java,"@"+str(path),str(devices),"ldr","src/main/resources",stage],check=True)
    if args.profile or args.acceptance:
        profile=OUT/"offscreen-shdt.csv"
        subprocess.run([*java,"-Dgt_shanhai.starLifter.profile="+profile.as_posix(),
                        "-Dgt_shanhai.starLifter.profileStride=1","@"+str(path),str(OUT),"ldr",
                        "src/main/resources","kinetic-perf"],check=True)
    manifest = json.loads((OUT/"manifest.json").read_bytes())
    from collections import Counter
    from hashlib import sha256
    counts=Counter(json.loads((BASE/"field-lod.json").read_bytes()))
    frame["projectedLodCounts"]={str(lod):counts[lod] for lod in range(-1,3)}
    frame["lodMode"]="Forge Frame.prepare projected bounds"
    manifest["frames"]["12-building-and-kinetic"]=frame
    renderer=forge/"java/main/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalKineticRenderer.class"
    manifest["frames"]["14-full-field"] = dict(frame,light=1,bloom=True,mode="V5 HDR world composite",
        gimbalMatrices=24,rendererClassSha256=sha256(renderer.read_bytes()).hexdigest())
    (OUT/"manifest.json").write_text(json.dumps(manifest,indent=2),encoding="utf8")


if __name__=="__main__":
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument("--jdk",type=Path,default=Path("C:/Program Files/Java/jdk-21.0.11"))
    p.add_argument("--classpath",type=Path,default=Path("build/chaos-effects-v5/qa/v5-probe.args"))
    p.add_argument("--build",type=Path,default=Path("build/chaos-kinetic/forge-build"))
    p.add_argument("--resources",type=Path,default=Path("build/chaos-structure/resources"))
    p.add_argument("--reuse-attachments",action="store_true",help="reuse the pinned building color and depth")
    p.add_argument("--profile",action="store_true",help="run warmed SHDT without recapturing the individual devices")
    p.add_argument("--acceptance", action="store_true", help="also capture effects and SHDT timing")
    run(p.parse_args())

