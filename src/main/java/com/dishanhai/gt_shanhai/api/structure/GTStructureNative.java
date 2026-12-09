package com.dishanhai.gt_shanhai.api.structure;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.HexFormat;
import java.util.Locale;
import java.util.concurrent.atomic.LongAdder;

/** Optional, lazy native compiler. Java owns the input and output arrays. */
public final class GTStructureNative {
    public static final int ABI = 1;
    private static final System.Logger LOG = System.getLogger(GTStructureNative.class.getName());
    private static final LongAdder CALLS = new LongAdder(), COPIED_BYTES = new LongAdder(), NANOS = new LongAdder();
    private static Boolean available;
    private static volatile boolean skyPlanUnavailable;

    private GTStructureNative() {}

    private static synchronized boolean available(Path directory) {
        if (available == null) available = load(directory);
        return available;
    }

    static byte[] tryCompile(byte[] json, Path directory) {
        if (!available(directory)) return null;
        CALLS.increment();
        COPIED_BYTES.add(json.length);
        long start = System.nanoTime();
        try {
            byte[] binary = compileNative(json);
            COPIED_BYTES.add(binary.length);
            GTStructureBinary.decode(binary, GTStructureBinary.fingerprint(json));
            return binary;
        } catch (IOException | RuntimeException | LinkageError error) {
            LOG.log(System.Logger.Level.DEBUG, "GTBSS native compile failed; using JVM", error);
            return null;
        } finally {
            NANOS.add(System.nanoTime() - start);
        }
    }

    public record Statistics(long calls, long transferredBytes, long nanos, int abi, String architecture) {}

    public static Statistics statistics() {
        return new Statistics(CALLS.sum(), COPIED_BYTES.sum(), NANOS.sum(), ABI, System.getProperty("os.arch"));
    }

    /** Native document geometry, with one owned result array per batch. */
    public static float[] guideEllipsePaths(Path directory, double[] profiles, int segments) {
        if (!available(directory)) return null;
        try {
            return guideEllipsePathsNative(profiles, segments);
        } catch (UnsatisfiedLinkError error) {
            LOG.log(System.Logger.Level.DEBUG, "Guide geometry export unavailable", error);
            return null;
        }
    }

    /** Computes a complete graph layout in one call. The caller owns the returned positions. */
    public static float[] guideGraphLayout(Path directory, int nodes, int[] edges, boolean radial) {
        if (!available(directory)) return null;
        try {
            return guideGraphLayoutNative(nodes, edges, radial);
        } catch (UnsatisfiedLinkError error) {
            LOG.log(System.Logger.Level.DEBUG, "Guide graph export unavailable", error);
            return null;
        }
    }

    private static boolean load(Path directory) {
        try {
            String external = System.getProperty("gtbss.native.path");
            if (external != null) {
                System.load(Path.of(external).toAbsolutePath().toString());
            } else {
                String platform = platform();
                if (platform == null) return false;
                String name = System.mapLibraryName("gtbss_native");
                String resource = "/META-INF/gtbss/native/" + platform + "/" + name;
                try (var binary = GTStructureNative.class.getResourceAsStream(resource)) {
                    if (binary == null) return false;
                    try (var checksum = GTStructureNative.class.getResourceAsStream(resource + ".sha256")) {
                        if (checksum == null) throw new IOException("Missing native checksum");
                        String expected = new String(GTStructureCache.read(checksum, 80), StandardCharsets.US_ASCII).strip();
                        byte[] bytes = GTStructureCache.read(binary, 16 * 1024 * 1024);
                        String hash = hash(bytes);
                        if (!hash.equals(expected)) throw new IOException("Native checksum mismatch");
                        Path target = directory.resolve(platform).resolve("abi" + ABI + "-" + hash).resolve(name);
                        extract(target, bytes, hash);
                        System.load(target.toAbsolutePath().toString());
                    }
                }
            }
            if (nativeAbi() != ABI) throw new IOException("Native ABI mismatch");
            LOG.log(System.Logger.Level.DEBUG, "GTBSS native compiler available, ABI " + ABI);
            return true;
        } catch (IOException | RuntimeException | LinkageError error) {
            LOG.log(System.Logger.Level.DEBUG, "GTBSS native compiler unavailable; using JVM", error);
            return false;
        }
    }

    /** Optional synchronous native batch. The caller uses a background thread and validates the v1 result. */
    public static int[] chaosSkyPlan(Path directory, long universe, long origin, long dimensionHash, long epoch, long first) {
        if (skyPlanUnavailable || !available(directory)) return null;
        try {
            return chaosSkyPlanNative(universe, origin, dimensionHash, epoch, first);
        } catch (LinkageError error) {
            // Older ABI-1 libraries do not have this additive export; other uses remain available.
            skyPlanUnavailable = true;
            return null;
        }
    }

    /** Optional bulk GTRB framing validation and CRC. A negative result lets the JVM validate independently. */
    public static long recipeArchiveChecksum(Path directory, byte[] input, int end, Runnable onCall) {
        if (!available(directory)) return -1;
        try {
            long result = recipeArchiveChecksumNative(input, end);
            onCall.run();
            return result;
        } catch (LinkageError error) {
            return -1;
        }
    }

    private static void extract(Path target, byte[] bytes, String sha256) throws IOException {
        if (matches(target, sha256)) return;
        Files.createDirectories(target.getParent());
        Path temporary = Files.createTempFile(target.getParent(), "gtbss-", ".tmp");
        try {
            Files.write(temporary, bytes);
            try {
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException error) {
                if (!matches(target, sha256)) throw error;
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static boolean matches(Path file, String sha256) throws IOException {
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) return false;
        try (var input = Files.newInputStream(file)) {
            return sha256.equals(hash(GTStructureCache.read(input, 16 * 1024 * 1024)));
        }
    }

    private static String hash(byte[] bytes) {
        return HexFormat.of().formatHex(GTStructureBinary.fingerprint(bytes));
    }

    private static String platform() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        String cpu = switch (System.getProperty("os.arch", "").toLowerCase(Locale.ROOT)) {
            case "amd64", "x86_64" -> "x86_64";
            case "aarch64", "arm64" -> "aarch64";
            default -> null;
        };
        if (cpu == null) return null;
        if (os.startsWith("windows")) return "windows-" + cpu;
        if (os.startsWith("linux")) return "linux-" + cpu;
        if (os.startsWith("mac") || os.startsWith("darwin")) return "macos-" + cpu;
        return null;
    }

    private static native int nativeAbi();
    private static native int[] chaosSkyPlanNative(long universe, long origin, long dimensionHash, long epoch, long first);
    private static native long recipeArchiveChecksumNative(byte[] input, int end);
    private static native byte[] compileNative(byte[] source) throws IOException;
    private static native float[] guideEllipsePathsNative(double[] profiles, int segments);
    private static native float[] guideGraphLayoutNative(int nodes, int[] edges, boolean radial);
}
