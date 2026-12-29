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
import com.dishanhai.gt_shanhai.config.OrbitalClientConfig.Budget;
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

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;

import static com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalEffectState.Layer.*;
import static com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalEffectTopology.Kind.*;

final class OrbitalInstallationEffects {
    private static final double TURN = 2 * Math.PI;
    static final int DATA_COLOR = 0x78d4ff, RESULT_COLOR = 0xc0ecf8;
    private static final int ENERGY_COLOR = 0xe7c992;
    private static final int CORE_COLOR = 0xfff1cc, MATTER_COLOR = 0xa998db, BOUNDARY_COLOR = 0xb2c5f0;
    private static final BufferBuilder BUFFER = new BufferBuilder(256 * 1024);
    private static final int SEGMENT_BYTES = 6 * DefaultVertexFormat.POSITION_COLOR.getVertexSize();
    private static final ByteBuffer STAGING = ByteBuffer.allocateDirect(64 * SEGMENT_BYTES).order(ByteOrder.nativeOrder());
    private static final Vector3f FROM = new Vector3f(), TO = new Vector3f(), SIDE = new Vector3f();
    private static final Vector3f AXIS = new Vector3f(), NORMAL = new Vector3f();
    private static final int MAX_PARTICLES_PER_INTAKE = 45 + 100 / 3;
    private static final int[] CAPTURE_PARTICLE_CAPS = {Integer.SIZE * MAX_PARTICLES_PER_INTAKE, 128, 64, 32, 12};
    private static final int[] INTAKE_DETAILS = new int[Integer.SIZE];
    private static int instances, particles;
    enum Pass { CONFINEMENT, EXTRACTION, ENERGY_DUCT, DYSON_TRANSFER, NODE, CAUSAL_RING, DATA_RING, EXPANSION_RING,
                DATA_DUCT, SHELL, COMPUTE, CAPTURE, MATTER_DUCT, ALERT }
    private static final Set<Pass> ALL = Set.of(Pass.values());

    private record Region(AABB bounds, List<Surface> surfaces, int[] counts) {}

    static void prepare() {
        SurfaceRegions.COMPUTE.size();
        DuctPaths.DATA.size();
    }

    // Legacy duct effects are based on the legacy GTBSS topology, not on the redesigned hall.
    private static final AABB RIFT_CORE_EDIT = new AABB(-23,31,-21,24,55,22);

    private static final class DuctPaths {
        private static final List<Path> ENERGY = powered(ENERGY_DUCT_SEGMENT);
        private static final List<Path> MATTER = powered(MATTER_DUCT_SEGMENT);
        private static final List<Path> DATA = powered(DATA_BUS_SEGMENT);
        private static final Path RING_TERMINAL = terminal("ring_1");
        private static final Path CONTROLLER_TERMINAL = terminal("controller");

        private static List<Path> powered(Kind kind) {
            return OrbitalEffectTopology.get().paths(kind).stream().filter(Path::powered).toList();
        }

        private static Path terminal(String target) {
            return DATA.stream().filter(path -> path.source().equals("facility_relay") && path.target().equals(target))
                    .min(Comparator.comparingDouble(Path::offset)).orElse(null);
        }
    }

    record Reply(double strength, double feedback, int clusters) {
        static final Reply NONE = new Reply(0, 0, 0);
    }

    /** Remembers at most the latest observed completion; older notices never accumulate. */
    static final class CompletionPlayback {
        private static final double DURATION = .8;
        private static final double ACCENT_INTERVAL = 1.5;
        private long completed = -1;
        private long observedAt = -1;
        private long lastWork = -1;
        private double workStarted = Double.NEGATIVE_INFINITY;
        private long stateSince = Long.MIN_VALUE;
        private double started = Double.NEGATIVE_INFINITY;
        private int settledClusters;
        private double lastAccent = Double.NEGATIVE_INFINITY;
        private boolean accent;
        private boolean reduced;

        void observe(VisualState receipt, long worldTick, double now, boolean reducedMotion, boolean recentWork) {
            if (reduced && !reducedMotion) started = Double.NEGATIVE_INFINITY;
            reduced = reducedMotion;
            long count = receipt.completed();
            if (count < completed || (count == completed && receipt.stateSince() < stateSince)) return;
            stateSince = receipt.stateSince();
            // Adjacent render frames can occupy the same game tick. A gap or a rewind is a new baseline.
            long interval = worldTick == observedAt ? 1 : worldTick - observedAt;
            boolean gap = interval < 0 || interval > 10;
            if (reducedMotion || gap || !recentWork) {
                workStarted = Double.NEGATIVE_INFINITY;
            } else if (completed >= 0 && receipt.workSampleTick() > lastWork) {
                workStarted = now;
            }
            if (gap || !(recentWork || waiting(receipt))) {
                started = Double.NEGATIVE_INFINITY;
            } else if (count != completed && recentWork
                    && OrbitalReceiptEdge.isSingleStep(completed, count, interval, lastWork, receipt.workSampleTick(),
                    worldTick, receipt.throughput())) {
                started = now;
                settledClusters = receipt.clusterWorkingMask();
                accent = !reduced && now - lastAccent >= ACCENT_INTERVAL;
                if (accent) lastAccent = now;
            }
            completed = count;
            observedAt = worldTick;
            lastWork = Math.max(lastWork, receipt.workSampleTick());
        }

        Reply at(double now) {
            return envelope(now - started, reduced, accent, settledClusters);
        }

        double workAge(double now) { return now - workStarted; }

        private static Reply envelope(double age, boolean reduced, boolean accent, int clusters) {
            if (age < 0 || age >= DURATION) return Reply.NONE;
            if (reduced) return new Reply(.28, 0, clusters);
            double strength = (.26 + .74 * Math.min(age / .12, 1)) * (1 - Math.max(0, (age - .4) / .4));
            // Peak when the two strokes meet, keeping the transport response immediate.
            double echo = Math.max(0, age < .5 ? (age - .38) / .12 : (.74 - age) / .24);
            return new Reply(strength, accent ? echo * echo * (3 - 2 * echo) : 0, clusters);
        }
    }

    private static boolean canTransport(VisualState receipt) {
        return receipt.formed() && receipt.energized() && receipt.computing() && receipt.stage() >= 6;
    }

    private static boolean waiting(VisualState receipt) {
        return receipt.formed() && receipt.energized() && !receipt.computing() && receipt.stage() == 8
                && receipt.state().equals("stable") && receipt.load() == 0 && receipt.pending() == 0
                && receipt.throughput() == 0 && enabled(receipt.ringMask(), 1);
    }

    /** A shared client animation envelope sampled from one server receipt. */
    record Transport(float load, int selectedClusters, float clusterOpacity,
                     double dispatch, double execution, double reply, double feedback, float heartbeat) {
        private static final double CYCLE_SECONDS = 8;
        private static final double HANDOVER_SECONDS = .40;
        private static final Transport STOPPED = new Transport(0, 0, 0, 0, 0, 0, 0, 0);

        static Transport at(VisualState receipt, int detail, double time) {
            return at(receipt, detail, time, Reply.NONE);
        }

        static Transport at(VisualState receipt, int detail, double time, Reply output) {
            double clock = time / CYCLE_SECONDS;
            double reply = output.strength();
            if (!canTransport(receipt)) {
                if (!waiting(receipt)) return STOPPED;
                if (reply == 0) {
                    float heartbeat = time == 0 ? .28f : .14f + .58f * (float) pulse(clock, .42);
                    return new Transport(0, 0, 0, 0, 0, 0, 0, heartbeat);
                }
            }
            // A completion can outlive its sample. Route the return only through its original clusters.
            int working = reply > 0 ? output.clusters() & receipt.clusterMask() : receipt.clusterWorkingMask();
            if (receipt.load() < 0 || working == 0) return STOPPED;
            float load = Math.clamp(receipt.load() / 100f, 0, 1);
            int maximum = detail <= 1 ? 4 : detail == 2 ? 2 : 1;
            int count = Math.max(reply > 0 ? 1 : 0, (int) Math.ceil(maximum * load));
            int turn = (int) (receipt.seed() + (long) Math.floor(clock)) & 31;
            int candidates = Integer.rotateRight(working, turn);
            int selected = 0;
            for (int i = 0; i < count && candidates != 0; i++) {
                int bit = Integer.lowestOneBit(candidates);
                selected |= bit;
                candidates ^= bit;
            }
            int clusters = Integer.rotateLeft(selected, turn);
            if (time == 0) return new Transport(load, clusters, 1, load > 0 ? .24 : 0,
                    load > 0 ? .52 : 0, reply, 0, 0);

            // Fade every selected-cluster layer to zero at rotation without drawing both selections.
            double phase = cycle(clock);
            double edge = Math.clamp(Math.min(phase, 1 - phase) * CYCLE_SECONDS / HANDOVER_SECONDS, 0, 1);
            float clusterOpacity = (float) (edge * edge * (3 - 2 * edge));
            // Give the existing path packet budget to the return while it is visible.
            double dispatch = load > 0 && reply <= .015 ? pulse(clock, .28) : 0;
            double execution = load > 0 ? pulse(clock - .18, .52) : 0;
            return new Transport(load, clusters, clusterOpacity, dispatch, execution, reply, output.feedback(), 0);
        }

        float opacityForCluster(int index) {
            return index >= 0 && enabled(selectedClusters, index) ? clusterOpacity : 0;
        }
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
        draw(pose, shader, site, camera, receipt, time, ALL, site.state.completion(), null);
    }

    static void draw(Matrix4f pose, ShaderInstance shader, OrbitalRenderer.Site site, OrbitalRenderer.View camera,
                     VisualState receipt, double time, Budget budget) {
        draw(pose, shader, site, camera, receipt, time, ALL, site.state.completion(), budget);
    }

    // The explicit-pass entry also lets the offscreen fixture replay its scripted transaction phases.
    static void draw(Matrix4f pose, ShaderInstance shader, OrbitalRenderer.Site site, OrbitalRenderer.View camera,
                     VisualState simulated, double time, Set<Pass> passes) {
        draw(pose, shader, site, camera, simulated, time, passes, null);
    }

    static void draw(Matrix4f pose, ShaderInstance shader, OrbitalRenderer.Site site, OrbitalRenderer.View camera,
                     VisualState simulated, double time, Set<Pass> passes, Budget budget) {
        double clock = time / Transport.CYCLE_SECONDS;
        double age = time == 0 ? 0 : cycle(clock) * Transport.CYCLE_SECONDS - 5;
        var reply = simulated.throughput() > 0
                ? CompletionPlayback.envelope(age, time == 0, (long) Math.floor(clock) % 3 == 2,
                        simulated.clusterWorkingMask()) : Reply.NONE;
        draw(pose, shader, site, camera, simulated, time, passes, reply, budget);
    }

    private static void draw(Matrix4f pose, ShaderInstance shader, OrbitalRenderer.Site site, OrbitalRenderer.View camera,
                             VisualState receipt, double time, Set<Pass> passes, Reply output, Budget budget) {
        var topology = OrbitalEffectTopology.get();
        var state = site.state;
        var matterCamera = budget == null ? camera : camera.withFloor(budget.matterFlowDetail());
        var dataCamera = budget == null ? camera : camera.withFloor(budget.dataFlowDetail());
        var ringCamera = budget == null ? camera : camera.withFloor(budget.ringDetail());
        var nodeCamera = budget == null || budget.nodeDetail() == budget.geometryDetail()
                ? camera : camera.withFloor(budget.nodeDetail());
        int shellDetail = budget == null ? 0 : Math.max(0, budget.shellDetail() - budget.geometryDetail());
        int nodeDetail = budget == null ? 0 : Math.max(0, budget.nodeDetail() - budget.geometryDetail());
        int particleCap = CAPTURE_PARTICLE_CAPS[budget == null ? 0 : budget.particleBudget()];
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
            if (power > .015f && receipt.extractorWorkingMask() != 0) {
                if (passes.contains(Pass.EXTRACTION)) batch("EnergyExtraction", () -> extraction(topology, camera, receipt, time, power));
                if (passes.contains(Pass.ENERGY_DUCT)) batch("EnergyNetwork", () -> ducts(DuctPaths.ENERGY, camera,
                        receipt.extractorWorkingMask(), time, ENERGY_COLOR, power, 4.5f));
            }
            if (!receipt.rift() && receipt.dysonActive() != 0 && passes.contains(Pass.DYSON_TRANSFER)) {
                batch("DysonTransfer", () -> dysonTransfer(camera, receipt.dysonActive(), time));
            }
            float nodes = state.get(NODES);
            if (!receipt.rift() && nodes > .015f && passes.contains(Pass.NODE)) batch("DysonNodes", () -> nodes(topology, nodeCamera, receipt, time, nodes, nodeDetail));
            var transport = receipt.computing() && state.work() == 0
                    ? Transport.STOPPED : Transport.at(receipt, dataCamera.floor(), time, output);
            if (site.kinetic != null && (passes.contains(Pass.CAUSAL_RING) || passes.contains(Pass.DATA_RING)
                    || passes.contains(Pass.EXPANSION_RING))) {
                batch("RotorCoupling", () -> couplings(ringCamera, receipt, passes, time, transport));
            }
            if (site.kinetic == null && passes.contains(Pass.CAUSAL_RING) && enabled(receipt.ringMask(), 0)) OrbitalRingMesh.draw(0, pose, ringCamera, state.get(CAUSAL),
                    (float) (time % 18000), power);
            if (site.kinetic == null && passes.contains(Pass.DATA_RING) && enabled(receipt.ringMask(), 1)) OrbitalRingMesh.draw(1, pose, ringCamera,
                    state.get(DATA) * (float) (.76 + .24 * transport.execution()), (float) (time % 18000), transport.load());
            if (site.kinetic == null && passes.contains(Pass.EXPANSION_RING) && enabled(receipt.ringMask(), 2)) OrbitalRingMesh.draw(2, pose, ringCamera, state.get(EXPANSION),
                    (float) (time % 18000), nodes);
            float data = state.get(DATA);
            boolean ducts = data > .015f && (transport.selectedClusters() != 0 || transport.heartbeat() > 0);
            if (passes.contains(Pass.DATA_DUCT) && (ducts || site.controllerFront != null)) {
                batch("DataNetwork", () -> {
                    if (ducts) dataDucts(dataCamera, receipt, time, data, transport);
                    if (site.controllerFront != null) OrbitalComputationSignals.controller(dataCamera, receipt, transport);
                });
            }
            float shell = state.get(SHELL);
            if (!receipt.rift() && shell > .015f && passes.contains(Pass.SHELL)) OrbitalRingMesh.drawShell(pose, camera, shell,
                    (float) (time % 18000), receipt.shellMask(), receipt.dysonActive(), shellDetail);
            float compute = state.get(COMPUTE);
            if (compute > .015f && transport.load() > 0 && transport.clusterOpacity() > 0 && passes.contains(Pass.COMPUTE))
                batch("ComputationArrays", () -> compute(dataCamera, time, compute, transport));
            float matter = state.get(MATTER);
            if (matter > .015f) {
                if (passes.contains(Pass.CAPTURE)) batch("MatterCaptureStages", () -> capture(topology, matterCamera, receipt,
                        time, matter * (float) (.62 + .38 * transport.dispatch()), particleCap));
                if (passes.contains(Pass.MATTER_DUCT)) batch("MatterNetwork", () -> ducts(DuctPaths.MATTER, matterCamera,
                        receipt.captureWorkingMask(), time, MATTER_COLOR, matter * (float) (.58 + .42 * transport.execution()), 5));
            }
            float alert = state.get(ALERT);
            if (alert > .015f && receipt.faultPos() != null && passes.contains(Pass.ALERT)) {
                batch("LocalFault", () -> OrbitalComputationSignals.fault(camera, receipt, alert));
            }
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

    private static void couplings(OrbitalRenderer.View view, VisualState receipt, Set<Pass> passes, double time,
                                  Transport transport) {
        Vec3 u = new Vec3(1, 0, 0), v = new Vec3(0, 0, 1);
        boolean locked = receipt.state().equals("protected");
        boolean signal = locked || view.site().state.work() > 0 || transport.heartbeat() > 0;
        for (var socket : OrbitalKineticRenderer.couplings()) {
            int ring = socket.ring();
            Pass pass = switch (ring) {
                case 0 -> Pass.CAUSAL_RING;
                case 1 -> Pass.DATA_RING;
                default -> Pass.EXPANSION_RING;
            };
            if (!passes.contains(pass) || !enabled(receipt.ringMask(), ring)) continue;
            var track = socket.track();
            if (signal && track != null && view.site().kinetic.groups[track.rotorIndex()] >= 0) {
                float visibility = track.visibility(view.localEye().y);
                int lod = view.detail(track.bounds(), 220, 3);
                if (lod <= 4 && visibility > 0) {
                    OrbitalComputationSignals.track(view, track, transport, locked, lod, visibility);
                    instances++;
                }
            }
            int detail = view.detail(socket.bounds(), 330, 1.1);
            float power = (float) view.site().kinetic.states[ring+1].getGlow();
            if (detail > 4 || power < .015f) continue;
            int color = ring == 0 ? BOUNDARY_COLOR : ring == 1 ? DATA_COLOR : ENERGY_COLOR;
            Vec3 terminal = socket.face().add(socket.axis().scale(.012));
            Vec3 rotor = socket.face().add(socket.axis().scale(.24));
            int sides = detail <= 2 ? 16 : 10;
            float pulse = .72f + .28f * (float) Math.cos(TURN * (time*.43 + terminal.x*.09 + terminal.z*.13));
            if (ring == 1) pulse *= (float) (.62 + .38 * Math.max(transport.execution(), transport.reply()));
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
            if (!enabled(receipt.extractorWorkingMask(), path.index())) continue;
            Vec3 normal = path.normal();
            Vec3 u = (Math.abs(normal.y) > .9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).cross(normal);
            Vec3 v = normal.cross(u);
            Vec3 lip = path.points().getLast();
            Vec3 boundary = path.points().getFirst();
            Vec3 node = view.site().universe == null ? null : view.site().universe.collectionSource(path.index());
            Vec3 source = node == null ? core.position().lerp(boundary, .72) : node;
            double load = Math.clamp(receipt.load() / 100d, 0, 1);
            double clock = time * (.19 + .16 * load);
            double wave = cycle(clock + path.index() * .163);
            int sides = detail < 2 ? 28 : 14;
            arc(lip, u, v, .56, .028, wave * TURN, TURN * .64, sides, ENERGY_COLOR, strength * .18f);
            arc(lip, u, v, .72, .018, -wave * TURN, TURN * .37, sides, CORE_COLOR, strength * .11f);
            int strands = detail <= 2 ? 2 + (int) Math.round(2 * load) : 2;
            int steps = detail < 2 ? 26 : 14;
            Vec3 eye = view.localEye();
            for (int lane = 0; lane < strands; lane++) {
                double phase = TURN * (lane * .381966 + path.index() * .137 - time * .023);
                Vec3 last = source;
                for (int j = 1; j <= steps; ++j) {
                    double t = (double) j / steps;
                    double drift = (1 - t) * (1 - t);
                    // Follow the real curved pickup to the boundary, then the certified port axis to its lip.
                    Vec3 station = t < .78 ? boundary.lerp(source, Math.pow(1 - t / .78, 1.35))
                            : boundary.lerp(lip, (t - .78) / .22);
                    double r = (.10 + .55 * drift) * Math.min(1, 6 * t);
                    Vec3 next = station.add(radial(u, v, phase + t * TURN * 1.47).scale(r));
                    double packet = pulse(t * 2.1 - clock - lane * .21, .24);
                    float fade = (float) Math.min(1, t * 6);
                    float alpha = strength * fade * (float) (.009 + .013 * t + .115 * packet);
                    streak(last, next, eye.subtract(next), .018 + .010 * packet, lane == 0 ? CORE_COLOR : ENERGY_COLOR, alpha);
                    if (lane == 0 && detail < 3 && packet > .2)
                        streak(last, next, eye.subtract(next), .072, ENERGY_COLOR, strength * fade * (float) (.009 * packet));
                    last = next;
                }
            }
            instances++;
        }
    }

    private static void nodes(OrbitalEffectTopology topology, OrbitalRenderer.View view, VisualState receipt,
                              double time, float strength, int dynamicDetail) {
        int highlights = Math.max(1, 3 - dynamicDetail);
        for (Anchor node : topology.anchors(DYSON_NODE_CENTER)) {
            var kinetic = view.site().kinetic;
            int detail = view.detail(node.bounds(), 430, 14);
            if (kinetic != null) {
                if (!enabled(receipt.dysonNodeMask(), node.index())) continue;
                for (int orbit = 0; orbit < highlights; orbit++) {
                    int group = kinetic.groups[kinetic.gyroIndex[node.index()][orbit]];
                    if (group < 0 || group % 3 == 2) continue;
                    var joint = kinetic.gyro[node.index()][orbit];
                    var center = new Vec3(joint.m30(), joint.m31(), joint.m32());
                    var a = new Vec3(joint.m00(), joint.m01(), joint.m02());
                    var b = new Vec3(joint.m20(), joint.m21(), joint.m22());
                    double r = kinetic.gyroRadius[node.index()][orbit];
                    if (center.distanceToSqr(view.localEye()) > 300 * 300) continue;
                    var sample = kinetic.states[0];
                    float signal = (float)(strength * sample.getGlow());
                    double phase = time == 0 ? 0 : TURN * (sample.getInnerPhase() % 1);
                    arc(center, a, b, r * .88, .025, phase, TURN * .23,
                            Math.max(6, 14 - 2 * dynamicDetail), BOUNDARY_COLOR, signal * .46f);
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
            Vec3 eyeOffset = view.localEye().subtract(center);
            double projectedRadius = coreRadius * view.projection() / Math.max(1, eyeOffset.length());
            int sectors = Math.clamp((int) Math.ceil(3.8 * Math.sqrt(projectedRadius)), 8, 24);
            nodeCore(center, u, v, n, eyeOffset.normalize(), coreRadius, phase, color, strength, sectors);
            for (int orbit = 0; orbit < highlights; orbit++) {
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

    private static void ducts(List<Path> paths, OrbitalRenderer.View view, int mask,
                              double time, int color, float strength, double speed) {
        if (mask == 0) return;
        double phase = time * speed;
        double width = .14;
        for (Path path : paths) {
            if (!enabled(mask, path.index())) continue;
            int detail = view.detail(path.bounds(), 390, 3);
            if (detail > 4) continue;
            packet(path, 0, path.length(), width, color, strength * .26f, 1, 0);
            if (detail >= 3 && (path.lane() & 1) != 0) continue;
            stream(path, phase, 5, .91, width * .76, color, strength * .75f, 1, 0, true);
        }
    }

    private static void dataDucts(OrbitalRenderer.View view, VisualState receipt, double time, float strength,
                                  Transport transport) {
        if (transport.heartbeat() > 0) {
            float alpha = strength * transport.heartbeat();
            if (!receipt.rift()) {
                heartbeat(DuctPaths.CONTROLLER_TERMINAL, view, alpha);
                heartbeat(DuctPaths.RING_TERMINAL, view, alpha);
            }
            return;
        }
        boolean ring = enabled(receipt.ringMask(), 1);
        float activity = strength * (.48f + .52f * transport.load());
        double clock = time * 10;
        for (Path path : DuctPaths.DATA) {
            // Never paint a path to the previous controller/relay or through rooms rebuilt in this layout.
            if (receipt.rift() && (path.bounds().intersects(RIFT_CORE_EDIT)
                    || path.source().equals("facility_relay") || path.target().equals("controller"))) continue;
            boolean relay = path.source().equals("facility_relay");
            float pathActivity = activity;
            if (relay || path.source().equals("ring_1")) {
                if (!ring) continue;
            } else {
                pathActivity *= transport.opacityForCluster(path.index());
                if (pathActivity == 0) continue;
            }
            int detail = view.detail(path.bounds(), 205, 3);
            if (detail > 4) continue;
            boolean destination = relay && (path.target().equals("controller") || path.target().equals("facility_data"));
            if (detail <= 2) packet(path, 0, path.length(), .051, DATA_COLOR, pathActivity * .13f, 1, 0);
            if (transport.dispatch() > .015) {
                stream(path, clock, 5, .89, .058, DATA_COLOR, pathActivity * (float) transport.dispatch(), 1, .028, true);
            }
            if (transport.reply() > .015) {
                // The visible return follows each section toward its exported source.
                // The controller and storage adapters signal local receipt at their real faces.
                int direction = destination ? 1 : -1;
                stream(path, direction * clock * .76 + 2.5, 5, .60, .040, RESULT_COLOR,
                        pathActivity * (float) transport.reply(), direction, -.028, true);
                if (detail <= 2 && transport.feedback() > .05 && (destination || path == DuctPaths.RING_TERMINAL)) {
                    beacon(path.points().getLast(), .052, RESULT_COLOR, pathActivity * (float) transport.feedback());
                }
            }
        }
    }

    private static void heartbeat(Path terminal, OrbitalRenderer.View view, float alpha) {
        if (terminal != null && heartbeatVisible(view, terminal.bounds(), terminal.points().getLast())) {
            beacon(terminal.points().getLast(), .065, DATA_COLOR, alpha);
        }
    }

    static boolean heartbeatVisible(OrbitalRenderer.View view, AABB bounds, Vec3 terminal) {
        return view.detail(bounds, 64, 3) <= 4 && view.localEye().distanceToSqr(terminal) <= 64 * 64;
    }

    private static void compute(OrbitalRenderer.View view, double time, float strength, Transport transport) {
        for (var region : SurfaceRegions.COMPUTE) {
            int detail = view.detail(region.bounds(), 118, 3);
            if (detail > 4) continue;
            for (int i = 0; i < region.counts()[detail]; i++) {
                var tile = region.surfaces().get(i);
                float opacity = transport.opacityForCluster(tile.index());
                if (opacity > 0) computeTile(tile, time, strength, opacity, detail, transport);
            }
        }
    }

    private static void computeTile(Surface tile, double time, float strength, float opacity, int detail,
                                    Transport transport) {
        Vec3 at = tile.position();
        float load = transport.load();
        double phase = tile.phase(), sector = tile.sector() * .137;
        double vertical = at.y * .106, column = (tile.normal().getAxis().isHorizontal()
                ? (tile.normal().getAxis() == net.minecraft.core.Direction.Axis.X ? at.z : at.x) : at.x + at.z) * .112;
        // Boards in the same four-block bank share a transaction envelope. Individual columns still
        // scan at their device cadence. The coherent envelope is gated by the actual compute receipt.
        double bank = Math.floor(at.x / 4) * .23 + Math.floor(at.z / 4) * .39 + Math.floor(at.y / 4) * .17;
        double cycle = time * (.21 + (tile.index() % 5) * .013) + tile.index() * .38197 - bank;
        double submit = transport.dispatch() * pulse(cycle, .36);
        double execute = transport.execution() * pulse(cycle - .21, .48);
        double reply = transport.reply() * pulse(cycle - .62, .34);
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
            case "sync" -> flow = reply * (1 + .22 * pulse(time * .52 - vertical - sector - .21 * column, width));
            case "switch" -> flow = submit * pulse(time * .95 + column, width) + reply * pulse(time * .95 - column, width);
            case "heat_sink" -> flow = .14 * load * pulse(time * .24 - vertical + phase, .71);
            default -> flow = .43 * pulse(time * .68 - phase, width);
        }
        boolean warm = tile.material().equals("heat_sink");
        double synchronization = pulse(time * .24 - sector - at.y * .037, .18 + load * .13);
        float alpha = strength * (float) (flow * load * .83 + (warm ? 0 : .033 + synchronization * .14));
        if (alpha < .034f) return;
        alpha *= opacity;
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
                                double time, float strength, int cap) {
        var intakes = topology.paths(MATTER_CAPTURE_INTAKE);
        int potential = 45 + Math.clamp(receipt.load(), 0, 100) / 3;
        int requested = 0;
        for (Path path : intakes) {
            int detail = enabled(receipt.captureWorkingMask(), path.index()) ? view.detail(path.bounds(), 440, 42) : 5;
            INTAKE_DETAILS[path.index()] = detail;
            if (detail <= 4) requested += intakeCount(potential, detail);
        }
        int accepted = Math.min(cap, requested);
        int before = 0;
        for (Path path : intakes) {
            int detail = INTAKE_DETAILS[path.index()];
            if (detail > 4) continue;
            Vec3 axis = path.normal();
            double width = path.length();
            Vec3 u = new Vec3(axis.z, 0, -axis.x), v = new Vec3(0, 1, 0);
            int desired = intakeCount(potential, detail);
            // Prioritize nearer, finer routes in proportion to their visible samples.
            // Use a prefix of each route's existing tracks so phases survive count changes.
            int count = (before + desired) * accepted / requested - before * accepted / requested;
            before += desired;
            for (int i = 0; i < count; i++) {
                double phase = cycle(time * (.065 + .051 * Math.clamp(receipt.load() / 100d, 0, 1))
                        + i * .61803398875 + path.index() * .163);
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

    private static int intakeCount(int potential, int detail) {
        return Math.max(3, potential >> detail);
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
        int rgba = packedColor(color, alpha);
        // Continuous rails already have exact polyline endpoints. Only moving dashes need distance searches.
        if (distance == 0 && end == path.length() && lane == 0) {
            var points = path.points();
            Vec3 from = points.getFirst();
            for (int i = 1; i < points.size(); i++) {
                Vec3 to = points.get(i);
                FROM.set((float) from.x, (float) from.y, (float) from.z);
                TO.set((float) to.x, (float) to.y, (float) to.z);
                packetSegment(path, thickness, rgba, 0);
                from = to;
            }
        } else {
            boolean forward = direction > 0;
            while (Math.abs(end - distance) > .001) {
                double split = path.nextSampleDistance(distance, forward);
                double next = forward ? Math.min(end, split) : Math.max(end, split);
                if (next == distance) break;
                path.sample(distance, FROM);
                path.sample(next, TO);
                packetSegment(path, thickness, rgba, lane);
                distance = next;
            }
        }
    }

    private static void packetSegment(Path path, double thickness, int rgba, double lane) {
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
        vertex(FROM.x - SIDE.x, FROM.y - SIDE.y, FROM.z - SIDE.z, rgba);
        vertex(FROM.x + SIDE.x, FROM.y + SIDE.y, FROM.z + SIDE.z, rgba);
        vertex(TO.x + SIDE.x, TO.y + SIDE.y, TO.z + SIDE.z, rgba);
        vertex(FROM.x - SIDE.x, FROM.y - SIDE.y, FROM.z - SIDE.z, rgba);
        vertex(TO.x + SIDE.x, TO.y + SIDE.y, TO.z + SIDE.z, rgba);
        vertex(TO.x - SIDE.x, TO.y - SIDE.y, TO.z - SIDE.z, rgba);
    }

    // POSITION_COLOR stores three native floats followed by four bytes in RGBA order.
    static int packedColor(int color, float alpha) {
        int rgba = (color << 8) | (int) (Math.clamp(alpha, 0, 1) * 255);
        return ByteOrder.nativeOrder() == ByteOrder.LITTLE_ENDIAN ? Integer.reverseBytes(rgba) : rgba;
    }

    static void vertex(double x, double y, double z, int rgba) {
        if (!STAGING.hasRemaining()) flushVertices();
        STAGING.putFloat((float) x).putFloat((float) y).putFloat((float) z).putInt(rgba);
    }

    private static void flushVertices() {
        BUFFER.putBulkData(STAGING.flip());
        STAGING.clear();
    }

    private static boolean enabled(int mask, int index) {
        return index < 0 ? mask != 0 : (mask & (1 << index)) != 0;
    }

    private static double cycle(double value) { return value - Math.floor(value); }

    private static void batch(String name, Runnable geometry) {
        try (var profile = StarLifterProfile.begin("Chaos." + name, true)) {
            var data = buildGeometry(geometry);
            if (data == null) return;
            StarLifterProfile.draw(profile, 1, data.drawState().vertexCount(), data.vertexBuffer().remaining());
            StarLifterProfile.effectCounts(profile, instances, particles);
            BufferUploader.drawWithShader(data);
        }
    }

    // All rails, ribbons and faces share one ordered vertex stream, including the partial final block.
    static BufferBuilder.RenderedBuffer buildGeometry(Runnable geometry) {
        instances = particles = 0;
        BUFFER.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        geometry.run();
        if (STAGING.position() != 0) flushVertices();
        return BUFFER.endOrDiscardIfEmpty();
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
        vertex(pos.x, pos.y, pos.z, packedColor(color, alpha));
    }
}
