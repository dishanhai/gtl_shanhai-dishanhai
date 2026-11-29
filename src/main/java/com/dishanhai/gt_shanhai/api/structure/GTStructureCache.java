package com.dishanhai.gt_shanhai.api.structure;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.*;
import java.util.*;

/** Content-addressed storage of portable binaries and bounded immutable decoded layouts. */
public final class GTStructureCache {
    public record Policy(boolean preferBinary, boolean compile, long maxPositions, long memoryBytes, long diskBytes) {}
    public record Statistics(long packagedHits, long diskHits, long memoryHits, long compilations,
                             long invalidBinaries, long compileNanos, long decodeNanos,
                             int cachedLayouts, long estimatedBytes) {}

    @FunctionalInterface
    public interface Compiler {
        byte[] compile(byte[] json) throws IOException;
    }

    private final Path directory;
    private final Compiler compiler;
    private final Map<String, GTStructure> memory = new LinkedHashMap<>(16, .75f, true);
    private long memoryBytes, packagedHits, diskHits, memoryHits, compilations, invalidBinaries, compileNanos, decodeNanos;

    public GTStructureCache(Path directory, Compiler compiler) {
        this.directory = directory;
        this.compiler = compiler;
    }

    /** Effective JSON is selected by the caller. Matching fingerprints prevent a packaged BIN masking an override. */
    public synchronized GTStructure load(byte[] json, InputStream packaged, Policy policy) throws IOException {
        trimMemory(policy);
        byte[] fingerprint = json == null ? null : GTStructureBinary.fingerprint(json);
        String key = fingerprint == null ? null : HexFormat.of().formatHex(fingerprint);
        if (json != null && !policy.preferBinary()) return GTStructureBinary.parse(json);
        if (key != null && memory.containsKey(key)) {
            memoryHits++;
            return memory.get(key);
        }
        GTStructure layout = null;
        if (packaged != null) {
            try {
                layout = decode(read(packaged, GTStructureBinary.MAX_BINARY_BYTES), fingerprint);
                packagedHits++;
            } catch (IOException error) {
                invalidBinaries++;
                if (json == null) throw error;
            }
        }
        if (layout == null && json == null) throw new IOException("Missing GTBSS JSON and packaged BIN");
        if (layout == null) {
            Path file = directory.resolve(key + GTStructureBinary.EXTENSION);
            if (policy.diskBytes() > 0 && Files.isRegularFile(file)) {
                try (InputStream input = Files.newInputStream(file)) {
                    layout = decode(read(input, GTStructureBinary.MAX_BINARY_BYTES), fingerprint);
                    diskHits++;
                    touch(file);
                } catch (IOException error) {
                    invalidBinaries++;
                }
            }
            if (layout == null) {
                if (!policy.compile()) return GTStructureBinary.parse(json);
                long start = System.nanoTime();
                byte[] binary = compiler.compile(json);
                compileNanos += System.nanoTime() - start;
                compilations++;
                layout = decode(binary, fingerprint);
                if (binary.length <= policy.diskBytes()) store(file, binary, policy.diskBytes());
            }
        }
        if (key != null && layout.positions() <= policy.maxPositions()
                && layout.estimatedBytes() <= policy.memoryBytes()) {
            memory.put(key, layout);
            memoryBytes += layout.estimatedBytes();
            trimMemory(policy);
        }
        return layout;
    }

    public synchronized Statistics statistics() {
        return new Statistics(packagedHits, diskHits, memoryHits, compilations, invalidBinaries,
                compileNanos, decodeNanos, memory.size(), memoryBytes);
    }

    static byte[] read(InputStream input, int max) throws IOException {
        byte[] bytes = input.readNBytes(max + 1);
        if (bytes.length > max) throw new IOException("GTBSS input exceeds byte budget");
        return bytes;
    }

    private GTStructure decode(byte[] binary, byte[] fingerprint) throws IOException {
        long start = System.nanoTime();
        try {
            return GTStructureBinary.decode(binary, fingerprint);
        } finally {
            decodeNanos += System.nanoTime() - start;
        }
    }

    private void trimMemory(Policy policy) {
        var entries = memory.values().iterator();
        while (entries.hasNext()) {
            GTStructure entry = entries.next();
            if (memoryBytes > policy.memoryBytes() || entry.positions() > policy.maxPositions()) {
                memoryBytes -= entry.estimatedBytes();
                entries.remove();
            }
        }
    }

    private static void touch(Path file) {
        try {
            Files.setLastModifiedTime(file, java.nio.file.attribute.FileTime.fromMillis(System.currentTimeMillis()));
        } catch (IOException ignored) {
            // Cache reads remain valid on read-only copies.
        }
    }

    private void store(Path file, byte[] binary, long budget) {
        try {
            Files.createDirectories(directory);
            Path temp = Files.createTempFile(directory, "gtbss-", ".tmp");
            try {
                Files.write(temp, binary);
                Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                trimDisk(budget);
            } finally {
                Files.deleteIfExists(temp);
            }
        } catch (IOException ignored) {
            // The verified layout can still be linked in a read-only or full game directory.
        }
    }

    private void trimDisk(long budget) throws IOException {
        record Entry(Path path, long bytes, long lastUsed) {}
        var entries = new ArrayList<Entry>();
        long total = 0;
        try (var files = Files.newDirectoryStream(directory, "*" + GTStructureBinary.EXTENSION)) {
            for (Path file : files) {
                var attributes = Files.readAttributes(file, java.nio.file.attribute.BasicFileAttributes.class,
                        LinkOption.NOFOLLOW_LINKS);
                if (!attributes.isRegularFile()) continue;
                total += attributes.size();
                entries.add(new Entry(file, attributes.size(), attributes.lastModifiedTime().toMillis()));
            }
        }
        if (total <= budget) return;
        entries.sort(Comparator.comparingLong(Entry::lastUsed).thenComparing(Entry::path));
        for (var entry : entries) {
            if (total <= budget) break;
            if (Files.deleteIfExists(entry.path())) total -= entry.bytes();
        }
    }
}
