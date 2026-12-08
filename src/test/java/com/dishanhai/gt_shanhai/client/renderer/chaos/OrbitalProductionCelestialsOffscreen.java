package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalEffectTopology;
import com.dishanhai.gt_shanhai.config.OrbitalClientConfig.Budget;
import com.dishanhai.gt_shanhai.config.OrbitalClientConfig.VolumeQuality;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;

import static org.lwjgl.opengl.GL33.*;

/** A hidden native GL context runs the same staged drawPocket used by a Forge world. No simulated draw receipts. */
final class OrbitalProductionCelestialsOffscreen {
    private record Shot(String name, String stage, Vector3f center, float radius, float time) {}

    static void run(Path output, TextureTarget target, OrbitalUniverse universe, long seed) throws Exception {
        for (int i = 0; !universe.ready() && i < 600; i++) Thread.sleep(20);
        if (!universe.uploaded()) throw new AssertionError("Catalogue not uploaded");
        var scene = new OrbitalCosmicScene(seed);
        var stars = OrbitalStellarBody.select(seed, scene);
        var systems = OrbitalPlanetarySystems.create(seed, scene, stars);
        var star = stars.stream().filter(s -> systems.binary() == null || s != systems.binary().host()).findFirst().orElseThrow();
        var hole = OrbitalCompactBody.select(seed, scene).stream().filter(s -> s.kind() == OrbitalCompactBody.Kind.KERR)
                .findFirst().orElseThrow();
        var planet = systems.planets().getFirst();
        var cloud = scene.nebulae.getFirst();
        var event = systems.events().stream().filter(e -> e.kind() != OrbitalPlanetarySystems.Phenomenon.CLUSTER_LENS)
                .findFirst().orElseThrow();
        float time = event.timeAt(.08f);
        var shots = java.util.List.of(new Shot("star", "StellarSurface", star.position(0, new Vector3f()), star.radius(), 0),
                new Shot("kerr", "KerrBlackHole", hole.center(), hole.radius(), 0),
                new Shot("planet", "PlanetSurface", planet.position(0), planet.radius(), 0),
                new Shot("cloud", "NebulaVolume", cloud.center(), cloud.radius(), 0),
                new Shot("event", "Transient", event.center(), event.radius(), time));
        var core = OrbitalEffectTopology.get().anchors(OrbitalEffectTopology.Kind.MICROCOSM_BOUNDARY).getFirst().position();
        var projection = new Matrix4f().perspective((float) Math.toRadians(65),
                target.viewWidth / (float)target.viewHeight, .005f, 700f);
        var budget = new Budget(2, 2, VolumeQuality.MEDIUM, 416);
        var start = profileMethod("startFrame"); var end = profileMethod("endFrame");
        var results = new ArrayList<String>();
        int repeats = Integer.getInteger("chaos.probe.dispatchRepeats", 2);
        int query = glGenQueries();
        boolean allChanged = true;
        var times = new ArrayList<String>();
        times.add("shot,slots,repeat,whole_pocket_gpu_ns");
        try {
            for (var shot : shots) {
                var eye = new Vector3f(.34f, .29f, .89f).normalize().mul(shot.radius * 2.4f).add(shot.center);
                var view = new Matrix4f().lookAt(eye, shot.center, new Vector3f(0,1,0))
                        .translate((float)-core.x, (float)-core.y, (float)-core.z);
                int[][] images = new int[2][];
                for (int repeat = 0; repeat < repeats; repeat++) for (int pair = 0; pair < 2; pair++) {
                    int detailed = (repeat + pair) % 2; // Alternate A/B order.
                    System.setProperty("gt_shanhai.starLifter.profileScene", shot.name + (detailed == 0 ? "-proxy" : "-detail"));
                    start.invoke(null);
                    OrbitalUniverseOffscreen.prepareTarget(target, projection, false, false);
                    RenderSystem.depthMask(true);
                    OrbitalUniverseOffscreen.paintForeground(0);
                    RenderSystem.depthMask(false);
                    glBeginQuery(GL_TIME_ELAPSED, query);
                    universe.drawPocket(target, view, 2, shot.time, .92f, .9f, .71f, 0x3f, true, false, budget, detailed * 4);
                    glEndQuery(GL_TIME_ELAPSED);
                    long ns = glGetQueryObjectui64(query, GL_QUERY_RESULT);
                    end.invoke(null);
                    if (glGetError() != GL_NO_ERROR || ns <= 0) throw new AssertionError("GL draw failed: " + shot.name);
                    times.add(shot.name + "," + detailed*4 + "," + repeat + "," + ns);
                    if (repeat == repeats-1) {
                        glBindFramebuffer(GL_READ_FRAMEBUFFER, target.frameBufferId);
                        images[detailed] = OrbitalUniverseOffscreen.read();
                        OrbitalUniverseOffscreen.save(output, shot.name + (detailed == 0 ? "-proxy.png" : "-detail.png"), images[detailed]);
                    }
                    if (universe.detailSelection().count() > detailed * 4) throw new AssertionError("Body budget overflow");
                }
                int changed = 0;
                for (int y = 0; y < target.viewHeight; y++) for (int x = 0; x < target.viewWidth; x++) {
                    int i = y*target.viewWidth+x;
                    boolean covered = x >= target.viewWidth/3 && x < target.viewWidth/3+target.viewWidth/6
                            && y >= target.viewHeight/3 && y < target.viewHeight/3+target.viewHeight/3;
                    if (covered && ((images[0][i] & 0xffffff) != 0x2c333b || (images[1][i] & 0xffffff) != 0x2c333b))
                        throw new AssertionError("Foreground wall was overwritten: " + shot.name);
                    if (images[0][i] != images[1][i]) changed++;
                }
                allChanged &= changed > 0;
                results.add(shot.name + "," + changed + ",true");
                if (shot.name.equals("star") || shot.name.equals("planet")) {
                    for (int share : new int[]{0, 4}) {
                        System.setProperty("gt_shanhai.starLifter.profileScene", "clean-" + shot.name + "-" + share);
                        start.invoke(null);
                        OrbitalUniverseOffscreen.prepareTarget(target, projection, false, false);
                        universe.drawPocket(target, view, 2, shot.time, .92f, .9f, .71f, 0x3f, true, false, budget, share);
                        end.invoke(null);
                        glBindFramebuffer(GL_READ_FRAMEBUFFER, target.frameBufferId);
                        OrbitalUniverseOffscreen.save(output, "clean-" + shot.name + "-" + share + ".png", OrbitalUniverseOffscreen.read());
                    }
                }
            }
            glFinish();
            for (int i = 0; i < 4; i++) { start.invoke(null); end.invoke(null); }
        } finally {
            glDeleteQueries(query);
            profileMethod("finish").invoke(null);
        }
        Files.write(output.resolve("image-differences.csv"), results);
        Files.write(output.resolve("timings.csv"), times);
        if (!allChanged) throw new AssertionError("Identical proxy/detail pair: " + results);
        var stages = Files.readAllLines(output.resolve("dispatch.csv.stages.csv"));
        for (var shot : shots) {
            boolean actual = false;
            for (var line : stages) {
                String[] v = line.split(",");
                if (v.length < 6 || !v[2].equals("Chaos.Celestial." + shot.stage)) continue;
                if (v[0].equals(shot.name + "-proxy")) throw new AssertionError("Zero-budget draw: " + shot.name);
                if (v[0].equals(shot.name + "-detail") && Integer.parseInt(v[5]) > 0 && Long.parseLong(v[4]) > 0) actual = true;
            }
            if (!actual) throw new AssertionError("No real GPU pass for " + shot.name);
        }
        System.out.println("Production pocket: 5 shader families, zero-budget fallback, colour/depth wall and real GL timer queries passed.");
    }

    private static Method profileMethod(String name) throws ReflectiveOperationException {
        var m = StarLifterProfile.class.getDeclaredMethod(name);
        m.setAccessible(true);
        return m;
    }
}
