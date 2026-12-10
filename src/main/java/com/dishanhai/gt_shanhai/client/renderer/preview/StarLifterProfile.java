package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarResearchOverlay;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterTerminalDisplay;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

import static org.lwjgl.opengl.GL15.*;
import static org.lwjgl.opengl.GL33.*;

/** Opt-in capture for SHDT. GPU timestamps can span nested stages and other mods' elapsed queries. */
public final class StarLifterProfile implements AutoCloseable {
    // GPU probes flush these same samples without bootstrapping the game's block registries.
    private static final org.apache.logging.log4j.Logger LOGGER =
            org.apache.logging.log4j.LogManager.getLogger(GTDishanhaiMod.MOD_ID);
    private static final String OUTPUT = System.getProperty("gt_shanhai.starLifter.profile", "");
    private static final int MAX_SAMPLES = 300_000;
    private static final int MAX_PENDING = 512;
    private static final int QUERY_DELAY = 3;
    private static final int STAGE_STRIDE = Math.max(1, Integer.getInteger("gt_shanhai.starLifter.profileStride", 4));
    private static final boolean WORKSPACE_ONLY = Boolean.getBoolean("gt_shanhai.starLifter.profileWorkspaceOnly");
    private static final boolean TERMINAL_ONLY = Boolean.getBoolean("gt_shanhai.starLifter.profileTerminalOnly");
    private static final long EPOCH_OFFSET_NS = System.currentTimeMillis() * 1_000_000L - System.nanoTime();
    private static final List<StarLifterProfile> SAMPLES = new ArrayList<>();
    private static final ArrayDeque<StarLifterProfile> PENDING = new ArrayDeque<>();
    private static final ArrayDeque<Integer> QUERIES = new ArrayDeque<>();
    private static long frame, previousFrame, frameStart;
    private static int missedGpu;
    private static boolean full;
    private static boolean preview;
    private static boolean wroteOutput;
    private static String scene;

    /** Last completed SHDT result in this terminal only; recording is opt-in, never creates a second GPU probe. */
    public enum TerminalMetric {
        SCENE("UIPreview", true), RINGS("UIPreview.DynamicRings", true), STAR("UIPreview.StellarSurface", true),
        COMPOSITE("StarLifterUI.Composite", true), HUD("StarLifterUI.TelemetryHUD", false),
        WORKBENCH("StarLifterUI.ShellCPU", false);
        private final String stage;
        public final boolean gpu;
        TerminalMetric(String stage, boolean gpu) { this.stage = stage; this.gpu = gpu; }
    }
    private static final TerminalMetric[] TERMINAL_METRICS = TerminalMetric.values();
    private static final StarLifterProfile[] readings = new StarLifterProfile[TERMINAL_METRICS.length];
    private static Object terminalOwner;
    private static long terminalGeneration;
    private static boolean insideTerminal;

    public static boolean enterTerminal(Object owner) {
        if (scene == null) return false;
        if (terminalOwner != owner) {
            java.util.Arrays.fill(readings, null);
            terminalOwner = owner;
            terminalGeneration++;
        }
        insideTerminal = true;
        return true;
    }
    public static void exitTerminal() { insideTerminal = false; }
    public static void releaseTerminal(Object owner) {
        if (terminalOwner != owner) return;
        insideTerminal = false;
        terminalOwner = null;
        terminalGeneration++;
        java.util.Arrays.fill(readings, null);
    }
    public static long terminalNanoseconds(Object owner, TerminalMetric metric) {
        StarLifterProfile last = readings[metric.ordinal()];
        if (owner != terminalOwner || last == null || System.nanoTime() - last.start > 2_000_000_000L) return -1;
        return metric.gpu ? last.gpu : last.cpu;
    }
    private void publishTerminal(boolean gpuReady) {
        if (terminalScope == 0 || terminalScope != terminalGeneration || terminalOwner == null) return;
        for (var metric : TERMINAL_METRICS) {
            if (metric.gpu == gpuReady && metric.stage.equals(stage)) {
                readings[metric.ordinal()] = this;
                break;
            }
        }
    }

    private final String stage;
    private final String sampleScene;
    private final long sampleFrame;
    private final long terminalScope;
    private final long start;
    private long cpu, gpu = -1;
    private int beginQuery, endQuery;
    private int draws, vertices, uploadBytes, framebuffers, cacheHits, cacheMisses;
    private int instances, particles;
    private long attachmentBytes;
    private long meshBytes;
    private boolean triangleList;

    private StarLifterProfile(String stage, long start) {
        this.stage = stage;
        this.sampleScene = scene;
        this.sampleFrame = frame;
        this.terminalScope = insideTerminal ? terminalGeneration : 0;
        this.start = start;
    }

    public static StarLifterProfile begin(String stage, boolean gpu) { return begin(stage,gpu,false); }
    /** A one-time allocation is not repeatable on another sampled frame. Keep such samples if profiling is enabled. */
    public static StarLifterProfile beginCritical(String stage, boolean gpu) { return begin(stage,gpu,true); }
    private static StarLifterProfile begin(String stage,boolean gpu,boolean critical) {
        if (scene == null || !hasCapacity()) return null;
        if (!critical && frame % STAGE_STRIDE != 0 && !stage.equals("ResourceUpdate")
                && !stage.startsWith("Observatory.Target") && !stage.startsWith("Repose.Target")) return null;
        String name = preview && !stage.equals("ResourceUpdate") ? "UIPreview." + stage : stage;
        var sample = new StarLifterProfile(name, System.nanoTime());
        if (gpu && PENDING.size() < MAX_PENDING && (GL.getCapabilities().OpenGL33 || GL.getCapabilities().GL_ARB_timer_query)) {
            sample.beginQuery = query();
            sample.endQuery = query();
            glQueryCounter(sample.beginQuery, GL_TIMESTAMP);
        } else if (gpu) {
            missedGpu++;
        }
        if (stage.equals("UIPreview")) preview = true;
        return sample;
    }

    public static void draw(StarLifterProfile sample, int draws, int vertices, int uploadBytes) {
        if (sample != null) {
            sample.draws += draws;
            sample.vertices += vertices;
            sample.uploadBytes += uploadBytes;
        }
    }

    public static void effectCounts(StarLifterProfile sample, int instances, int particles) {
        if (sample != null) {
            sample.instances += instances;
            sample.particles += particles;
        }
    }

    /** Shared resident vertex storage, independent of per-frame instance uploads. */
    public static void triangleMesh(StarLifterProfile sample, long bytes) {
        if (sample != null) {
            sample.meshBytes = bytes;
            sample.triangleList = true;
        }
    }

    static void observatoryCache(int hits, int misses) {
        try (var sample = begin("Observatory.SurfaceCache", false)) {
            if (sample == null) return;
            sample.cacheHits = hits;
            sample.cacheMisses = misses;
        }
    }

    public static void mark(String stage) {
        if (scene != null && hasCapacity()) SAMPLES.add(new StarLifterProfile(stage, System.nanoTime()));
    }

    /** Publishes completed worker time with the render frame that consumed its result. */
    public static void workerDuration(String stage, long nanos) {
        if (scene == null || !hasCapacity()) return;
        var sample = new StarLifterProfile(stage, System.nanoTime());
        sample.cpu = nanos;
        SAMPLES.add(sample);
    }

    static void framebuffer(StarLifterProfile sample) {
        if (sample != null) sample.framebuffers++;
    }

    static void backgroundStorage(StarLifterProfile sample, long bytes) {
        if (sample != null) sample.attachmentBytes = bytes;
    }

    static void previewStorage(int width, int height, int storageWidth, int storageHeight,
                               int samples, int mips, long pixels, long attachmentBytes) {
        if (OUTPUT.isEmpty()) return;
        LOGGER.info("Star Lifter preview viewport={}x{}, storage={}x{}, MSAA={}, atlasMip={}, pixels={}, attachmentBytes={}",
                width, height, storageWidth, storageHeight, samples, mips, pixels, attachmentBytes);
        // Allocation is infrequent and may fall outside the sampled stage stride.
        if (scene != null && hasCapacity()) {
            var sample = new StarLifterProfile("StarLifterUI.TargetAllocation", System.nanoTime());
            sample.framebuffers = 1;
            sample.attachmentBytes = attachmentBytes;
            SAMPLES.add(sample);
        }
    }

    @Override
    public void close() {
        if (stage.equals("UIPreview")) preview = false;
        if (endQuery != 0) {
            glQueryCounter(endQuery, GL_TIMESTAMP);
            PENDING.addLast(this);
        }
        cpu = System.nanoTime() - start;
        publishTerminal(false);
        if (hasCapacity()) SAMPLES.add(this);
    }

    static void startFrame() {
        if (OUTPUT.isEmpty()) return;
        frame++;
        long pollStarted = PENDING.isEmpty() ? 0 : System.nanoTime();
        poll();
        long pollElapsed = pollStarted == 0 ? 0 : System.nanoTime() - pollStarted;
        frameStart = System.nanoTime();
        String current;
        if (TERMINAL_ONLY) {
            current = StarLifterTerminalDisplay.measuredScene(Minecraft.getInstance().screen);
        } else {
            current = WORKSPACE_ONLY && !StellarResearchOverlay.isActive(Minecraft.getInstance().screen)
                    ? "" : System.getProperty("gt_shanhai.starLifter.profileScene", "live").replace(',', '_');
        }
        if (!current.equals(scene)) previousFrame = 0;
        scene = current.isEmpty() ? null : current;
        if (scene != null && previousFrame != 0) recordFrame("FrameStartInterval", frameStart - previousFrame);
        if (scene != null && pollStarted != 0 && hasCapacity()) {
            var sample = new StarLifterProfile("stellar.research.motion.gpu_query_poll", pollStarted);
            sample.cpu = pollElapsed;
            SAMPLES.add(sample);
        }
        previousFrame = frameStart;
    }

    static void endFrame() {
        if (scene != null) recordFrame("RenderTick", System.nanoTime() - frameStart);
    }

    private static void recordFrame(String stage, long duration) {
        if (!hasCapacity()) return;
        var sample = new StarLifterProfile(stage, frameStart);
        sample.cpu = duration;
        SAMPLES.add(sample);
    }

    private static boolean hasCapacity() {
        if (SAMPLES.size() < MAX_SAMPLES) return true;
        full = true;
        return false;
    }

    private static int query() {
        return QUERIES.isEmpty() ? glGenQueries() : QUERIES.removeFirst();
    }

    private static void poll() {
        while (!PENDING.isEmpty()) {
            var sample = PENDING.getFirst();
            if (frame - sample.sampleFrame < QUERY_DELAY || glGetQueryObjecti(sample.endQuery, GL_QUERY_RESULT_AVAILABLE) == 0) return;
            sample.gpu = glGetQueryObjectui64(sample.endQuery, GL_QUERY_RESULT)
                    - glGetQueryObjectui64(sample.beginQuery, GL_QUERY_RESULT);
            sample.publishTerminal(true);
            QUERIES.addLast(sample.beginQuery);
            QUERIES.addLast(sample.endQuery);
            PENDING.removeFirst();
        }
    }

    static void finish() {
        if (OUTPUT.isEmpty()) return;
        poll();
        missedGpu += PENDING.size();
        for (var sample : PENDING) {
            glDeleteQueries(sample.beginQuery);
            glDeleteQueries(sample.endQuery);
        }
        PENDING.clear();
        while (!QUERIES.isEmpty()) glDeleteQueries(QUERIES.removeFirst());
        if (SAMPLES.isEmpty()) return;
        try {
            var path = Path.of(OUTPUT).toAbsolutePath();
            Files.createDirectories(path.getParent());
            var mode = wroteOutput ? StandardOpenOption.APPEND : StandardOpenOption.TRUNCATE_EXISTING;
            try (var gpu = Files.newBufferedWriter(path, StandardOpenOption.CREATE, StandardOpenOption.WRITE, mode);
                 var raw = Files.newBufferedWriter(path.resolveSibling(path.getFileName() + ".stages.csv"),
                         StandardOpenOption.CREATE, StandardOpenOption.WRITE, mode)) {
                if (!wroteOutput) {
                    gpu.write("scene,metric,kind,ms\n");
                    raw.write("scene,frame,stage,cpu_ns,gpu_ns,draws,vertices,triangles,upload_bytes,framebuffer_binds,epoch_ns,attachment_bytes,cache_hits,cache_misses,instances,particles,mesh_bytes\n");
                }
                for (var s : SAMPLES) {
                    if (s.gpu >= 0) gpu.write(s.sampleScene + ",StarLifter." + s.stage + ",pass," + s.gpu / 1_000_000.0 + "\n");
                    raw.write(s.sampleScene + "," + s.sampleFrame + "," + s.stage + "," + s.cpu + "," + s.gpu + ","
                            + s.draws + "," + s.vertices + "," + s.vertices / (s.triangleList ? 3 : 2) + "," + s.uploadBytes + "," + s.framebuffers
                            + "," + (s.start + EPOCH_OFFSET_NS) + "," + s.attachmentBytes
                            + "," + s.cacheHits + "," + s.cacheMisses + "," + s.instances + "," + s.particles + "," + s.meshBytes + "\n");
                }
            }
            wroteOutput = true;
            LOGGER.info("Star Lifter profile: {} samples, {} unavailable GPU results, capacity reached: {}, {}",
                    SAMPLES.size(), missedGpu, full, path);
        } catch (IOException error) {
            LOGGER.warn("Could not write Star Lifter profile", error);
        } finally {
            SAMPLES.clear();
            missedGpu = 0;
            full = false;
            releaseTerminal(terminalOwner);
            scene = null;
        }
    }
}
