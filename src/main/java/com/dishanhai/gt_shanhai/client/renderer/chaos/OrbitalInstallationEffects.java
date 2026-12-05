// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalControllerBlockEntity.VisualState;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalEffectTopology;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalDysonNetwork;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalEffectTopology.Anchor;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalEffectTopology.Kind;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalEffectTopology.Path;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalEffectTopology.Surface;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;

import static com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalEffectState.Layer.*;
import static com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalEffectTopology.Kind.*;

final class OrbitalInstallationEffects {
    private static final double TURN = 2 * Math.PI;
    private static final int DATA_COLOR = 0x78d4ff, ENERGY_COLOR = 0xe7c992;
    private static final int CORE_COLOR = 0xfff1cc, MATTER_COLOR = 0xa998db, BOUNDARY_COLOR = 0xb2c5f0;
    private static final BufferBuilder BUFFER = new BufferBuilder(256 * 1024);
    private static final Vector3f FROM = new Vector3f(), TO = new Vector3f(), SIDE = new Vector3f();
    private static final Vector3f AXIS = new Vector3f(), NORMAL = new Vector3f();
    private static int instances, particles;
    enum Pass { CONFINEMENT, EXTRACTION, ENERGY_DUCT, DYSON_TRANSFER, NODE, CAUSAL_RING, DATA_RING, EXPANSION_RING,
                DATA_DUCT, SHELL, COMPUTE, CAPTURE, MATTER_DUCT, ALERT }
    private static final Set<Pass> ALL = Set.of(Pass.values());

    private record Region(AABB bounds, List<Surface> surfaces, int[] counts) {}

    static void prepare() {
        SurfaceRegions.COMPUTE.size();
    }

    static int sampleRank(Surface surface) {
        var p = surface.position();
        int hash = (int) Math.round(32 * p.x) * 73856093 ^ (int) Math.round(32 * p.y) * 19349663
                ^ (int) Math.round(32 * p.z) * 83492791 ^ surface.normal().ordinal() * 0x9e3779b9;
        hash = (hash ^ (hash >>> 16)) * 0x7feb352d;
        return (hash ^ (hash >>> 15)) & 31;
    }

    private static final class SurfaceRegions {
        private static final List<Region> COMPUTE = partition(COMPUTE_CLUSTER);
        private static List<Region> partition(Kind kind) {
            var sectors = new LinkedHashMap<String, List<Surface>>();
            for (Surface surface : OrbitalEffectTopology.get().surfaces(kind)) {
                Vec3 p = surface.position();
                String key = Math.floor(p.x / 16) + "/" + Math.floor(p.y / 16) + "/" + Math.floor(p.z / 16);
                sectors.computeIfAbsent(key, ignored -> new ArrayList<>()).add(surface);
            }
            var regions = new ArrayList<Region>(sectors.size());
            for (var surfaces : sectors.values()) {
                AABB bounds = null;
                int[] counts = new int[5];
                for (var surface : surfaces) {
                    var p = surface.position();
                    bounds = bounds == null ? new AABB(p, p) : bounds.minmax(new AABB(p, p));
                    int rank = sampleRank(surface);
                    for (int detail = 0; detail < counts.length; detail++) if (rank < (16 >> detail)) counts[detail]++;
                }
                surfaces.sort(java.util.Comparator.comparingInt(OrbitalInstallationEffects::sampleRank));
                regions.add(new Region(bounds.inflate(.24), List.copyOf(surfaces.subList(0, counts[0])), counts));
            }
            return List.copyOf(regions);
        }
    }

    static void draw(Matrix4f pose, ShaderInstance shader, OrbitalRenderer.Site site, OrbitalRenderer.View camera,
                     VisualState receipt, double time) {
        draw(pose, shader, site, camera, receipt, time, ALL);
    }

    static void draw(Matrix4f pose, ShaderInstance shader, OrbitalRenderer.Site site, OrbitalRenderer.View camera,
                     VisualState receipt, double time, Set<Pass> passes) {
        var topology = OrbitalEffectTopology.get();
        var state = site.state;
        var model = RenderSystem.getModelViewStack();
        var priorShader = RenderSystem.getShader();
        model.pushPose();
        model.last().pose().set(pose);
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setShader(() -> shader);
        shader.safeGetUniform("LinearTarget").set(OrbitalHdr.active() ? 1 : 0);
        try {
            float strength = state.get(CONFINEMENT);
            if (strength > .015f && passes.contains(Pass.CONFINEMENT)) {
                batch("Confinement", () -> confinement(topology, camera, receipt, time, strength));
            }
            float power = state.get(ENERGY);
            if (power > .015f) {
                if (passes.contains(Pass.EXTRACTION)) batch("EnergyExtraction", () -> extraction(topology, camera, receipt, time, power));
                if (passes.contains(Pass.ENERGY_DUCT)) batch("EnergyNetwork", () -> ducts(topology, camera, ENERGY_DUCT_SEGMENT, receipt.extractorMask(), 0,
                        time, ENERGY_COLOR, power, 4.5f));
            }
            if (receipt.dysonActive() != 0 && passes.contains(Pass.DYSON_TRANSFER)) {
                batch("DysonTransfer", () -> dysonTransfer(camera, receipt.dysonActive(), time));
            }
            float nodes = state.get(NODES);
            if (nodes > .015f && passes.contains(Pass.NODE)) batch("DysonNodes", () -> nodes(topology, camera, receipt, time, nodes));
            if (site.kinetic != null && (passes.contains(Pass.CAUSAL_RING) || passes.contains(Pass.DATA_RING)
                    || passes.contains(Pass.EXPANSION_RING))) {
                batch("RotorCoupling", () -> couplings(camera, receipt, passes, time));
            }
            if (site.kinetic == null && passes.contains(Pass.CAUSAL_RING) && enabled(receipt.ringMask(), 0)) OrbitalRingMesh.draw(0, pose, camera, state.get(CAUSAL),
                    (float) (time % 18000), power);
            if (site.kinetic == null && passes.contains(Pass.DATA_RING) && enabled(receipt.ringMask(), 1)) OrbitalRingMesh.draw(1, pose, camera, state.get(DATA),
                    (float) (time % 18000), receipt.load() / 100f);
            if (site.kinetic == null && passes.contains(Pass.EXPANSION_RING) && enabled(receipt.ringMask(), 2)) OrbitalRingMesh.draw(2, pose, camera, state.get(EXPANSION),
                    (float) (time % 18000), nodes);
            float data = state.get(DATA);
            if (data > .015f && passes.contains(Pass.DATA_DUCT)) batch("DataNetwork", () -> ducts(topology, camera, DATA_BUS_SEGMENT, receipt.clusterMask(), receipt.ringMask(),
                    time, DATA_COLOR, data, 10));
            float shell = state.get(SHELL);
            if (shell > .015f && passes.contains(Pass.SHELL)) OrbitalRingMesh.drawShell(pose, camera, shell, (float) (time % 18000), receipt.shellMask());
            float compute = state.get(COMPUTE);
            if (compute > .015f && passes.contains(Pass.COMPUTE)) batch("ComputationArrays", () -> compute(camera, receipt, time, compute));
            float matter = state.get(MATTER);
            if (matter > .015f) {
                if (passes.contains(Pass.CAPTURE)) batch("MatterCaptureStages", () -> capture(topology, camera, receipt, time, matter));
                if (passes.contains(Pass.MATTER_DUCT)) batch("MatterNetwork", () -> ducts(topology, camera, MATTER_DUCT_SEGMENT, receipt.captureWorkingMask(), 0,
                        time, MATTER_COLOR, matter, 5));
            }
            float alert = state.get(ALERT);
            if (alert > .015f && receipt.faultPos() != null && passes.contains(Pass.ALERT)) batch("LocalFault", () -> {
                var at = Vec3.atCenterOf(receipt.faultPos()).subtract(site.origin);
                beacon(at, .65, 0xc87575, alert * (.38f + .1f * (float) Math.sin(time * 2.3)));
            });
        } finally {
            model.popPose();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setShader(() -> priorShader);
        }
    }

    private static void dysonTransfer(OrbitalRenderer.View view, int routes, double time) {
        for (var link : OrbitalDysonNetwork.links()) {
            int quanta = OrbitalDysonNetwork.quanta(routes, link.shell());
            if (quanta == 0 || view.detail(link.bounds(), 430, 8) > 4) continue;
            Vec3 start = link.start(), end = link.end();
            Vec3 axis = end.subtract(start).normalize();
            Vec3 tangent = (Math.abs(axis.y) > .9 ? new Vec3(1,0,0) : new Vec3(0,1,0)).cross(axis).normalize();
            Vec3 bitangent = axis.cross(tangent);
            float strength = .48f + .11f * quanta;
            tube(start, end, tangent, bitangent, .078, .061, 8, ENERGY_COLOR, strength, strength);
            double pulse = cycle(time * .68 + link.shell() * .127);
            tube(start.lerp(end,pulse), start.lerp(end,Math.min(1,pulse+.095)), tangent, bitangent,
                    .079, .065, 8, CORE_COLOR, strength*.8f, strength);
            arc(start, tangent, bitangent, .12, .026, 0, TURN, 10, ENERGY_COLOR, strength);
            arc(end, tangent, bitangent, .12, .026, 0, TURN, 10, CORE_COLOR, strength);
            instances++;
        }
    }

    private static void couplings(OrbitalRenderer.View view, VisualState receipt, Set<Pass> passes, double time) {
        Vec3 u = new Vec3(1, 0, 0), v = new Vec3(0, 0, 1);
        for (var socket : OrbitalKineticRenderer.couplings()) {
            int ring = socket.ring();
            Pass pass = switch (ring) {
                case 0 -> Pass.CAUSAL_RING;
                case 1 -> Pass.DATA_RING;
                default -> Pass.EXPANSION_RING;
            };
            if (!passes.contains(pass) || !enabled(receipt.ringMask(), ring)) continue;
            int detail = view.detail(socket.bounds(), 330, 1.1);
            float power = (float) view.site().kinetic.states[ring+1].getGlow();
            if (detail > 4 || power < .015f) continue;
            int color = ring == 0 ? BOUNDARY_COLOR : ring == 1 ? DATA_COLOR : ENERGY_COLOR;
            Vec3 terminal = socket.face().add(socket.axis().scale(.012));
            Vec3 rotor = socket.face().add(socket.axis().scale(.24));
            int sides = detail <= 2 ? 16 : 10;
            float pulse = .72f + .28f * (float) Math.cos(TURN * (time*.43 + terminal.x*.09 + terminal.z*.13));
            tube(terminal, rotor, u, v, .31, .26, sides, color, power*.48f, power*.26f);
            arc(terminal, u, v, .32, .055, 0, TURN, sides, color, power*pulse*.56f);
            instances++;
        }
    }

    private static void confinement(OrbitalEffectTopology topology, OrbitalRenderer.View view, VisualState receipt,
                                    double time, float strength) {
        for (Anchor anchor : topology.anchors(CONFINEMENT_AXIS)) {
            if (view.detail(anchor.bounds(), 152, 6) > 4 || !enabled(receipt.extractorMask(), anchor.index())) continue;
            double pulse = cycle(time * .18 + anchor.index() * .137);
            double radius = .30 + pulse * Math.max(.4, anchor.aperture());
            arc(anchor.position(), anchor.tangent(), anchor.bitangent(), radius, .045, pulse * TURN,
                    TURN * .63, 15, BOUNDARY_COLOR, (float) ((1 - pulse) * strength * .48));
        }
    }

    private static void extraction(OrbitalEffectTopology topology, OrbitalRenderer.View view, VisualState receipt,
                                   double time, float strength) {
        var core = topology.anchors(MICROCOSM_CENTER).getFirst();
        // Visibility includes the inside of the source sphere as well as all six stabilizer lips.
        int detail = view.detail(core.bounds(), 420, core.aperture());
        if (detail > 4) return;
        for (Path path : topology.paths(ENERGY_EXTRACTION_PORT)) {
            if (!enabled(receipt.extractorMask(), path.index())) continue;
            Vec3 normal = path.normal();
            Vec3 u = (Math.abs(normal.y) > .9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).cross(normal);
            Vec3 v = normal.cross(u);
            Vec3 lip = path.points().getLast();
            Vec3 boundary = path.points().getFirst();
            Vec3 source = core.position().lerp(boundary, .59);
            Vec3 throat = source.lerp(boundary, .70);
            int sides = detail < 2 ? 16 : 10;
            // The low-density gathering field opens inside the source; its solids terminate on the first real face.
            tube(source, throat, u, v, 1.92, .96, sides, 0xc59865, strength * .012f, strength * .080f);
            tube(throat, boundary, u, v, .96, .74, sides, ENERGY_COLOR, strength * .080f, strength * .17f);
            tube(boundary, lip, u, v, .74, .96, sides, ENERGY_COLOR, strength * .17f, strength * .14f);
            tube(source, throat, u, v, .55, .40, sides, ENERGY_COLOR, strength * .034f, strength * .35f);
            tube(throat, boundary, u, v, .40, .28, sides, CORE_COLOR, strength * .35f, strength * .52f);
            tube(boundary, lip, u, v, .28, .38, sides, CORE_COLOR, strength * .52f, strength * .39f);
            double wave = cycle(time * .27 + path.index() * .163);
            arc(lip, u, v, .89, .13, 0, TURN, sides, ENERGY_COLOR, strength * .39f);
            arc(lip, u, v, 1.30, .074, wave * TURN, TURN * .72, sides, CORE_COLOR, strength * .31f);
            int strands = detail < 2 ? 6 : 4;
            int steps = detail < 2 ? 18 : 10;
            for (int lane = 0; lane < strands; lane++) {
                double angle = TURN * (lane / (double) strands + path.index() * .137 - time * .07);
                Vec3 last = source.add(radial(u, v, angle).scale(1.66));
                for (int j = 1; j <= steps; j++) {
                    double t = j / (double) steps;
                    double r = .43 + 1.23 * (1 - t) * (1 - t);
                    Vec3 next = source.lerp(lip, t).add(radial(u, v, angle + t * TURN * .80).scale(r));
                    double peak = pulse(t * 1.43 - time * .48 - lane * .18, .32);
                    streak(last, next, normal, .061 + .045 * t, lane % 3 == 0 ? CORE_COLOR : ENERGY_COLOR,
                            strength * (float) (.08 + t * .13 + peak * .42));
                    last = next;
                }
            }
            for (int i = 0; i < 3; i++) {
                double t = cycle(wave + i / 3d);
                double r = .42 + .60 * (1 - t);
                tube(source.lerp(lip, t), source.lerp(lip, Math.min(1, t + .058)), u, v,
                        r, r * .91, sides, CORE_COLOR, strength * .08f, strength * (float) (.19 + .28 * t));
            }
            instances++;
        }
    }

    private static void nodes(OrbitalEffectTopology topology, OrbitalRenderer.View view, VisualState receipt,
                              double time, float strength) {
        for (Anchor node : topology.anchors(DYSON_NODE_CENTER)) {
            var kinetic = view.site().kinetic;
            int detail = view.detail(node.bounds(), 430, 14);
            if (kinetic != null) {
                if (!enabled(receipt.dysonNodeMask(), node.index())) continue;
                for (int orbit = 0; orbit < 3; orbit++) {
                    int group = kinetic.groups[kinetic.gyroIndex[node.index()][orbit]];
                    if (group < 0 || group % 3 == 2) continue;
                    var joint = kinetic.gyro[node.index()][orbit];
                    var center = new Vec3(joint.m30(), joint.m31(), joint.m32());
                    var a = new Vec3(joint.m00(), joint.m01(), joint.m02());
                    var b = new Vec3(joint.m20(), joint.m21(), joint.m22());
                    double r = kinetic.gyroRadius[node.index()][orbit];
                    if (center.add(view.site().origin).distanceToSqr(view.eye()) > 300 * 300) continue;
                    var sample = kinetic.states[0];
                    float signal = (float)(strength * sample.getGlow());
                    double phase = time == 0 ? 0 : TURN * (sample.getInnerPhase() % 1);
                    arc(center, a, b, r * .88, .025, phase, TURN * .23, 14, BOUNDARY_COLOR, signal * .46f);
                    beacon(center.add(radial(a, b, phase).scale(r * .88)), .08, CORE_COLOR, signal);

                }
                continue;
            }
            if (detail > 4 || !enabled(receipt.nodeMask(), node.index())) continue;
            Vec3 center = node.position(), u = node.tangent(), v = node.bitangent(), n = node.normal();
            double radius = Math.min(node.bounds().getYsize(), node.bounds().getXsize()) * .32;
            double phase = TURN * (time * .033 + node.index() * .137);
            boolean transfer = enabled(receipt.dysonNodeMask(), node.index());
            int color = transfer ? ENERGY_COLOR : BOUNDARY_COLOR;
            float load = Math.clamp(receipt.load() / 100f, 0, 1);
            int steps = detail < 2 ? 40 : 22;
            // The supported converter core occupies the central plane and a vertical shaft. Its field
            // sits around that actual core, within the real open frame. The local oscillator can run isolated.
            double coreRadius = radius * (.40 + .025 * Math.sin(phase * 2));
            Vec3 eyeOffset = view.eye().subtract(view.site().origin).subtract(center);
            double projectedRadius = coreRadius * view.projection() / Math.max(1, eyeOffset.length());
            int sectors = Math.clamp((int) Math.ceil(3.8 * Math.sqrt(projectedRadius)), 8, 24);
            nodeCore(center, u, v, n, eyeOffset.normalize(), coreRadius, phase, color, strength, sectors);
            for (int orbit = 0; orbit < 3; orbit++) {
                double azimuth = phase * (orbit % 2 == 0 ? .61 : -.83) + orbit * TURN / 3;
                Vec3 a = radial(u, n, azimuth);
                double tilt = .32 + .33 * orbit;
                Vec3 b = radial(u, n, azimuth + Math.PI / 2).scale(Math.cos(tilt)).add(v.scale(Math.sin(tilt)));
                double size = radius * (.64 + orbit * .15);
                double angle = phase * (orbit == 1 ? -1.42 : 1.65) + orbit * 1.73;
                arc(center, a, b, size, radius * .012, 0, TURN, steps, color, strength * .16f);
                arc(center, a, b, size, radius * .020, angle, TURN * (.19 + orbit * .045), steps / 2,
                        orbit == 1 ? CORE_COLOR : color, strength * (.48f + .10f * load));
                beacon(center.add(radial(a, b, angle).scale(size)), radius * .034, color, strength * .51f);
            }
            instances++;
        }
        for (Anchor port : topology.anchors(DYSON_NODE_PORT)) {
            if (!enabled(receipt.nodeMask(), port.sector()) || view.detail(port.bounds(), 330, 10) > 4) continue;
            // Physical adapters are exposed, while an unconnected node has no certified outbound path.
            // Use a two-stroke local interrogation at the socket without extending into a disconnected duct.
            Vec3 u = port.tangent(), v = port.bitangent();
            Vec3 at = port.position();
            double phase = cycle(time * .31 + port.sector() * .137 + at.x * .19 + at.y * .13 + at.z * .11);
            double response = .5 - .5 * Math.cos(TURN * phase);
            arc(port.position(), u, v, .16 + .24 * response, .055, phase * TURN, TURN * .81, 12,
                    phase < .5 ? BOUNDARY_COLOR : DATA_COLOR, strength * (float) (.18 + .24 * response));
        }
    }

    private static void nodeCore(Vec3 center, Vec3 u, Vec3 v, Vec3 n, Vec3 eye, double r, double phase,
                                 int color, float strength, int steps) {
        Vec3 horizontal = (Math.abs(eye.y) > .95 ? u : v).cross(eye).normalize();
        Vec3 vertical = eye.cross(horizontal);
        // Non-overlapping annuli integrate one radial emission lobe around the converter.
        // The outer cage remains open in every direction, including the equatorial view.
        int bands = Math.max(4, steps / 3);
        Vec3[] rim = new Vec3[steps + 1];
        for (int i = 0; i < steps; i++) rim[i] = radial(horizontal, vertical, i * TURN / steps).scale(r);
        rim[steps] = rim[0];
        for (int band = 0; band < bands; band++) {
            double a = (double) band / bands, b = (double) (band + 1) / bands;
            float lo = strength * (float) (Math.exp(-11 * a * a) * Math.pow(1 - a, 3));
            float hi = strength * (float) (Math.exp(-11 * b * b) * Math.pow(1 - b, 3));
            for (int i = 0; i < steps; i++) {
                Vec3 p = rim[i], q = rim[i + 1];
                Vec3 pa = center.add(p.scale(a)), qa = center.add(q.scale(a));
                Vec3 pb = center.add(p.scale(b)), qb = center.add(q.scale(b));
                vertex(pa, color, lo); vertex(pb, color, hi); vertex(qb, color, hi);
                vertex(pa, color, lo); vertex(qb, color, hi); vertex(qa, color, lo);
            }
        }
        for (int band = -1; band <= 1; band++) {
            Vec3 station = center.add(v.scale(.57 * band * r));
            double ring = r * (band == 0 ? 1 : .82);
            for (int segment = 0; segment < 3; segment++) {
                double start = segment * TURN / 3 + phase * .59 + band * .71;
                arc(station, u, n, ring, r * .018, start, TURN * .22, Math.max(3, steps / 2), color, strength * .27f);
            }
        }
        for (int meridian = 0; meridian < 3; meridian++) {
            Vec3 around = radial(u, n, phase * .59 + meridian * TURN / 3);
            arc(center, around, v, r, r * .017, -.89, 1.83, Math.max(4, steps * 3 / 5), color, strength * .21f);
        }
    }

    private static void ducts(OrbitalEffectTopology topology, OrbitalRenderer.View view, Kind kind, int mask, int ringMask,
                              double time, int color, float strength, double speed) {
        double limit = kind == DATA_BUS_SEGMENT ? 205 : 390;
        for (Path path : topology.paths(kind)) {
            int sourceMask = kind == DATA_BUS_SEGMENT && path.source().equals("ring_1") ? ringMask : mask;
            if (!path.powered() || !enabled(sourceMask, path.index())) continue;
            int detail = view.detail(path.bounds(), limit, 3);
            if (detail > 4) continue;
            double phase = time * speed;
            double width = kind == DATA_BUS_SEGMENT ? .075 : .14;
            if (kind != DATA_BUS_SEGMENT || detail <= 2) packet(path, 0, path.length(), width, color,
                    strength * (kind == DATA_BUS_SEGMENT ? .16f : .26f), 1, 0);
            if (detail >= 3 && (path.lane() & 1) != 0) continue;
            stream(path, phase, 5, .91, width * .76, color, strength * .75f, 1,
                    kind == DATA_BUS_SEGMENT && detail < 3 ? .032 : 0, true);
            if (kind == DATA_BUS_SEGMENT && detail < 3) {
                stream(path, -phase * .76 + 2.5, 5, .53, .020, 0xc0ecf8, strength * .46f, -1, .032, true);
            }
        }
    }

    private static void compute(OrbitalRenderer.View view, VisualState receipt, double time, float strength) {
        float load = receipt.computing() ? Math.clamp(receipt.load() / 100f, 0, 1) : 0;
        for (var region : SurfaceRegions.COMPUTE) {
            int detail = view.detail(region.bounds(), 118, 3);
            if (detail > 4) continue;
            for (int i = 0; i < region.counts()[detail]; i++) {
                var tile = region.surfaces().get(i);
                if (!enabled(receipt.clusterMask(), tile.index())) continue;
                computeTile(tile, time, strength, load, detail);
            }
        }
    }

    private static void computeTile(Surface tile, double time, float strength, float load, int detail) {
        Vec3 at = tile.position();
        double phase = tile.phase(), sector = tile.sector() * .137;
        double vertical = at.y * .106, column = (tile.normal().getAxis().isHorizontal()
                ? (tile.normal().getAxis() == net.minecraft.core.Direction.Axis.X ? at.z : at.x) : at.x + at.z) * .112;
        // Boards in the same four-block bank share a transaction envelope. Individual columns still
        // scan at their device cadence. The coherent envelope is gated by the actual compute receipt.
        double bank = Math.floor(at.x / 4) * .23 + Math.floor(at.z / 4) * .39 + Math.floor(at.y / 4) * .17;
        double cycle = time * (.21 + (tile.index() % 5) * .013) + tile.index() * .38197 - bank;
        double submit = pulse(cycle, .36), execute = pulse(cycle - .21, .48), reply = pulse(cycle - .62, .34);
        double width = .14 + .23 * load;
        double flow;
        int color = DATA_COLOR;
        switch (tile.material()) {
            case "matrix" -> flow = execute * (.44 + .56 * pulse(time * 1.28 - column - phase * .11, width));
            case "parallel" -> flow = execute * (.34 + .66 * pulse(time * 1.7 - column * 1.9 + phase * .18, width));
            case "logic" -> flow = submit * .44 + execute * pulse(time * .93 + column - vertical - phase * .23, width);
            case "storage" -> {
                double write = reply * (.68 + .32 * pulse(time * .81 - column, width));
                double read = submit * (.68 + .32 * pulse(time * .83 + column, width));
                color = write > read ? 0xccb2ec : 0x99e7e8;
                flow = Math.max(write, read);
            }
            case "sync" -> flow = reply + .22 * pulse(time * .52 - vertical - sector - .21 * column, width);
            case "switch" -> flow = submit * pulse(time * .95 + column, width) + reply * pulse(time * .95 - column, width);
            case "heat_sink" -> flow = .14 * load * pulse(time * .24 - vertical + phase, .71);
            default -> flow = .43 * pulse(time * .68 - phase, width);
        }
        boolean warm = tile.material().equals("heat_sink");
        double synchronization = pulse(time * .24 - sector - at.y * .037, .18 + load * .13);
        float alpha = strength * (float) (flow * load * .83 + (warm ? 0 : .033 + synchronization * .14));
        if (alpha < .034f) return;
        if (!warm && detail <= 2 && load > 0 && flow > .16) {
            OrbitalComputeIndicators.draw(tile, color, alpha);
            return;
        }
        // Each lit position is exported from the existing 16×16 face masks by the topology generator.
        face(at, Vec3.atLowerCornerOf(tile.normal().getNormal()), warm ? .14 : .031,
                warm ? .024 : .031, warm ? ENERGY_COLOR : color, alpha);
    }

    private static double pulse(double phase, double width) {
        double position = cycle(phase);
        return position < width ? Math.pow(Math.sin(Math.PI * position / width), 2) : 0;
    }

    private static void capture(OrbitalEffectTopology topology, OrbitalRenderer.View view, VisualState receipt,
                                double time, float strength) {
        for (Path path : topology.paths(MATTER_CAPTURE_INTAKE)) {
            int detail = view.detail(path.bounds(), 440, 42);
            if (detail > 4 || !enabled(receipt.captureWorkingMask(), path.index())) continue;
            Vec3 axis = path.normal();
            double width = path.length();
            Vec3 u = new Vec3(axis.z, 0, -axis.x), v = new Vec3(0, 1, 0);
            int count = Math.max(3, (45 + receipt.load() / 3) >> detail);
            for (int i = 0; i < count; i++) {
                double phase = cycle(time * .09 + i * .61803398875 + path.index() * .163);
                double station = (Math.pow(4, phase) - 1) / 3;
                double distance = width * station;
                double lane = i % 3 / 3d;
                double angle = TURN * (.055 * time + station * (.68 + .91 * station) + lane + path.index() * .071);
                double clearance = path.clearance(distance);
                if (clearance < .4) continue;
                double radius = clearance * (.58 - .34 * station) * (1 + .13 * Math.sin(TURN * (station * 1.55 + lane)));
                radius += clearance * .075 * Math.sin(i * 5.13);
                Vec3 center = path.sample(distance).add(radial(u, v, angle + .08 * Math.sin(i * 1.71)).scale(radius));
                int color = i % 5 == 0 ? 0xddd8f4 : i % 3 == 0 ? 0x8273ad : MATTER_COLOR;
                float opacity = (float) Math.sin(phase * Math.PI) * strength;
                double size = Math.min(clearance * .10, .085 + .16 * station);
                if (i % 5 == 0) {
                    Vec3 longSide = radial(u, v, angle * 2 + i).scale(size * 1.7);
                    Vec3 shortSide = radial(u, v, angle * 2 + i + Math.PI * .5).scale(size * .69);
                    triangle(center.add(longSide), center.subtract(longSide), center.add(shortSide), color, opacity * .65f);
                } else {
                    beacon(center, size, color, opacity * .52f);
                }
                particles++;
            }
            for (Anchor stage : topology.anchors(MATTER_CAPTURE_STAGE)) {
                if (stage.sector() != path.sector() || stage.aperture() < .3) continue;
                double station = stage.position().distanceTo(path.points().getFirst());
                if (station >= width || path.clearance(station) < .3) continue;
                double radius = Math.min(stage.aperture(), path.clearance(station)) * .76;
                Vec3 position = path.sample(station);
                double index = stage.index() * .83;
                float pulse = (float) Math.pow(.5 + .5 * Math.sin(time * 1.8 + index), 2);
                arc(position, u, v, radius, Math.min(.19, radius * .11), time * .81 + index, TURN * .55,
                        16, 0xd2c7e2, strength * (.13f + .18f * pulse));
                if (detail < 2) arc(position, u, v, radius * .68, .072, -time * 1.19 + index, TURN * .39,
                        12, ENERGY_COLOR, strength * .17f * pulse);
            }
            instances++;
        }
    }

    private static Vec3 radial(Vec3 u, Vec3 v, double angle) {
        return u.scale(Math.cos(angle)).add(v.scale(Math.sin(angle)));
    }

    private static void tube(Vec3 from, Vec3 to, Vec3 u, Vec3 v, double startRadius, double endRadius,
                             int sides, int color, float startAlpha, float endAlpha) {
        for (int j = 0; j < sides; j++) {
            Vec3 a = radial(u, v, TURN * j / sides);
            Vec3 b = radial(u, v, TURN * (j + 1) / sides);
            Vec3 p = from.add(a.scale(startRadius)), q = from.add(b.scale(startRadius));
            Vec3 r = to.add(b.scale(endRadius)), s = to.add(a.scale(endRadius));
            vertex(p, color, startAlpha); vertex(q, color, startAlpha); vertex(r, color, endAlpha);
            vertex(p, color, startAlpha); vertex(r, color, endAlpha); vertex(s, color, endAlpha);
        }
    }

    private static void stream(Path path, double phase, double spacing, double dash, double width, int color,
                               float alpha, double direction, double lane, boolean unitEdge) {
        // BFS and ring stations share an origin across all visible path fragments.
        double length = path.length();
        double span = unitEdge ? 1 : length;
        double first = cycle((phase - path.offset()) / spacing) * spacing - spacing;
        for (double at = first; at < span; at += spacing) {
            double start = Math.max(0, at) * length / span;
            double end = Math.min(span, at + dash) * length / span;
            if (end - start <= .001) continue;
            packet(path, direction > 0 ? start : end, end - start, width, color, alpha, direction, lane);
        }
    }

    private static void packet(Path path, double distance, double length, double thickness, int color,
                               float alpha, double direction, double lane) {
        double end = Math.min(path.length(), Math.max(0, distance + direction * length));
        if (Math.abs(end - distance) <= .001) return;
        instances++;
        boolean forward = direction > 0;
        while (Math.abs(end - distance) > .001) {
            double split = path.nextSampleDistance(distance, forward);
            double next = forward ? Math.min(end, split) : Math.max(end, split);
            if (next == distance) break;
            packetSegment(path, distance, next, thickness, color, alpha, lane);
            distance = next;
        }
    }

    private static void packetSegment(Path path, double start, double end, double thickness, int color,
                                      float alpha, double lane) {
        path.sample(start, FROM);
        path.sample(end, TO);
        TO.sub(FROM, AXIS);
        Vec3 normal = path.normal();
        NORMAL.set((float) normal.x, (float) normal.y, (float) normal.z).cross(AXIS, SIDE);
        if (SIDE.lengthSquared() < 1e-8) NORMAL.set(0, 1, 0).cross(AXIS, SIDE);
        if (SIDE.lengthSquared() < 1e-8) NORMAL.set(1, 0, 0).cross(AXIS, SIDE);
        if (SIDE.lengthSquared() < 1e-8) return;
        SIDE.normalize();
        FROM.fma((float) lane, SIDE);
        TO.fma((float) lane, SIDE);
        SIDE.mul((float) thickness);
        vertex(FROM.x - SIDE.x, FROM.y - SIDE.y, FROM.z - SIDE.z, color, alpha);
        vertex(FROM.x + SIDE.x, FROM.y + SIDE.y, FROM.z + SIDE.z, color, alpha);
        vertex(TO.x + SIDE.x, TO.y + SIDE.y, TO.z + SIDE.z, color, alpha);
        vertex(FROM.x - SIDE.x, FROM.y - SIDE.y, FROM.z - SIDE.z, color, alpha);
        vertex(TO.x + SIDE.x, TO.y + SIDE.y, TO.z + SIDE.z, color, alpha);
        vertex(TO.x - SIDE.x, TO.y - SIDE.y, TO.z - SIDE.z, color, alpha);
    }

    private static boolean enabled(int mask, int index) {
        return index < 0 ? mask != 0 : (mask & (1 << index)) != 0;
    }

    private static double cycle(double value) { return value - Math.floor(value); }

    private static void batch(String name, Runnable geometry) {
        try (var profile = StarLifterProfile.begin("Chaos." + name, true)) {
            instances = particles = 0;
            BUFFER.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
            geometry.run();
            var data = BUFFER.endOrDiscardIfEmpty();
            if (data == null) return;
            StarLifterProfile.draw(profile, 1, data.drawState().vertexCount(), data.vertexBuffer().remaining());
            StarLifterProfile.effectCounts(profile, instances, particles);
            BufferUploader.drawWithShader(data);
        }
    }

    private static void arc(Vec3 center, Vec3 u, Vec3 v, double radius, double width, double start, double sweep,
                            int steps, int color, float alpha) {
        double angle = sweep / steps;
        double turnCos = Math.cos(angle), turnSin = Math.sin(angle);
        double x = Math.cos(start), y = Math.sin(start);
        Vec3 radial = u.scale(x).add(v.scale(y));
        Vec3 inner = center.add(radial.scale(radius - width));
        Vec3 outer = center.add(radial.scale(radius + width));
        for (int i = 0; i < steps; i++) {
            double nextX = turnCos * x - turnSin * y;
            y = turnSin * x + turnCos * y;
            x = nextX;
            radial = u.scale(x).add(v.scale(y));
            Vec3 nextInner = center.add(radial.scale(radius - width));
            Vec3 nextOuter = center.add(radial.scale(radius + width));
            quad(inner, outer, nextOuter, nextInner, color, alpha);
            inner = nextInner;
            outer = nextOuter;
        }
    }

    private static void streak(Vec3 from, Vec3 to, Vec3 normal, double width, int color, float alpha) {
        Vec3 axis = to.subtract(from);
        Vec3 cross = normal.cross(axis);
        if (cross.lengthSqr() < 1e-8) cross = (Math.abs(axis.y) > .01 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).cross(axis);
        Vec3 offset = cross.normalize().scale(width);
        quad(from.subtract(offset), from.add(offset), to.add(offset), to.subtract(offset), color, alpha);
    }

    static void face(Vec3 center, Vec3 normal, double halfWidth, double halfHeight, int color, float alpha) {
        var u = new Vec3(normal.z, 0, -normal.x);
        if (Math.abs(normal.y) > .9) u = new Vec3(1, 0, 0);
        var v = normal.cross(u).scale(halfHeight);
        u = u.scale(halfWidth);
        quad(center.subtract(u).subtract(v), center.add(u).subtract(v),
                center.add(u).add(v), center.subtract(u).add(v), color, alpha);
        instances++;
    }

    private static void beacon(Vec3 center, double radius, int color, float alpha) {
        var x = center.add(radius, 0, 0);
        var y = center.add(0, radius, 0);
        var z = center.add(0, 0, radius);
        var nx = center.add(-radius, 0, 0);
        var ny = center.add(0, -radius, 0);
        var nz = center.add(0, 0, -radius);
        triangle(x, y, nx, color, alpha); triangle(nx, ny, x, color, alpha);
        triangle(z, y, nz, color, alpha); triangle(nz, ny, z, color, alpha);
    }

    private static void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color, float alpha) {
        triangle(a, b, c, color, alpha);
        triangle(a, c, d, color, alpha);
    }

    private static void triangle(Vec3 a, Vec3 b, Vec3 c, int color, float alpha) {
        vertex(a, color, alpha); vertex(b, color, alpha); vertex(c, color, alpha);
    }

    private static void vertex(Vec3 pos, int color, float alpha) {
        vertex(pos.x, pos.y, pos.z, color, alpha);
    }

    private static void vertex(double x, double y, double z, int color, float alpha) {
        BUFFER.vertex(x, y, z).color((color >>> 16 & 255) / 255f, (color >>> 8 & 255) / 255f,
                (color & 255) / 255f, Math.clamp(alpha, 0, 1)).endVertex();
    }
}
