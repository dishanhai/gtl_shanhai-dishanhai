package com.dishanhai.gt_shanhai.api.structure;

import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.resources.ReloadableResourceManager;
import net.minecraft.util.Unit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class GTStructureTest {
    @TempDir Path temporary;

    @Test
    void bothProjectLayoutsPreserveEveryFieldAndCoordinate() throws IOException {
        var root = Path.of("src/main/resources/assets/gt_shanhai/multiblock");
        for (String name : new String[]{"star_lifter", "aetherophasic_engine"}) {
            byte[] source = Files.readAllBytes(root.resolve(name + ".json"));
            byte[] binary = GTStructureBinary.compile(source);
            assertArrayEquals(binary, GTStructureBinary.compile(source), name);
            var layout = GTStructureBinary.decode(binary, GTStructureBinary.fingerprint(source));
            var expected = JsonParser.parseString(new String(source, StandardCharsets.UTF_8)).getAsJsonObject();
            var aisles = expected.remove("aisles").getAsJsonArray();
            assertEquals(expected, layout.metadata(), name);
            assertEquals(aisles.size(), layout.depth(), name);
            for (int z = 0; z < layout.depth(); z++) {
                for (int y = 0; y < layout.height(); y++) {
                    assertEquals(aisles.get(z).getAsJsonArray().get(y).getAsString(), layout.row(z, y));
                }
            }
        }
    }

    @Test
    void bundledStructuresLoadWithoutSourceJson() throws IOException {
        var root = Path.of("src/main/resources/assets/gt_shanhai/multiblock");
        try (var files = Files.walk(root)) {
            var sources = files.filter(Files::isRegularFile)
                    .filter(path -> path.toString().endsWith(".json")).toList();
            assertFalse(sources.isEmpty());
            for (var source : sources) {
                String relative = root.relativize(source).toString().replace('\\', '/');
                String path = relative.substring(0, relative.length() - ".json".length());
                String resource = "/assets/gt_shanhai/multiblock/" + path;
                assertNull(GTStructureResources.class.getResource(resource + ".json"), resource);
                assertNotNull(GTStructureResources.class.getResource(resource + GTStructureBinary.EXTENSION), resource);
                var layout = GTStructureResources.load(new ResourceLocation("gt_shanhai", path));
                assertTrue(layout.positions() > 0, resource);
            }
        }
    }

    @Test
    void variablePaletteWidthsAndSparseRowsRoundTrip() throws IOException {
        var random = new Random(17);
        for (int symbols : new int[]{1, 2, 5, 17, 33, 65, 129, 257}) {
            var text = new StringBuilder();
            for (int x = 0; x < 1001; x++) {
                text.append((char) (0x400 + (x < symbols ? x : random.nextInt(symbols))));
            }
            String row = text.toString();
            String sparse = " ".repeat(500) + "." + " ".repeat(500);
            String json = """
                    {"format_version":1,"size":[1001,2,3],"aisles":[
                      ["%s","%s"],["%s","%s"],["%s","%s"]]}
                    """.formatted(row, sparse, row, row, row, sparse);
            byte[] source = json.getBytes(StandardCharsets.UTF_8);
            var parsed = GTStructureBinary.parse(source);
            var decoded = GTStructureBinary.decode(GTStructureBinary.compile(source), null);
            assertEquals(row, decoded.row(0, 0));
            assertEquals(sparse, decoded.row(2, 1));
            assertEquals(parsed.row(1, 1), decoded.row(1, 1));
        }
    }

    @Test
    void corruptVersionAndMismatchedSourceAreRejected() throws IOException {
        byte[] source = """
                {"format_version":1,"size":[3,1,1],"aisles":[[" .~"]]}
                """.getBytes(StandardCharsets.UTF_8);
        byte[] binary = GTStructureBinary.compile(source);
        assertThrows(IOException.class, () -> GTStructureBinary.decode(binary, new byte[32]));
        byte[] corrupt = binary.clone();
        corrupt[corrupt.length - 1] ^= 1;
        assertThrows(IOException.class, () -> GTStructureBinary.decode(corrupt, null));
        binary[4]++;
        assertThrows(IOException.class, () -> GTStructureBinary.decode(binary, null));
    }

    @Test
    void packagedCacheAndEffectiveSourceAreIsolatedAcrossConcurrentLoads() throws Exception {
        var executions = new AtomicInteger();
        var cache = new GTStructureCache(temporary, source -> {
            executions.incrementAndGet();
            return GTStructureBinary.compile(source);
        });
        var policy = new GTStructureCache.Policy(true, true, 10_000, 1 << 20, 1 << 20);
        byte[] source = json(" .~");
        byte[] override = json(". ~");
        byte[] packaged = GTStructureBinary.compile(source);
        assertEquals(" .~", cache.load(source, new ByteArrayInputStream(packaged), policy).row(0, 0));
        assertEquals(1, cache.statistics().packagedHits());
        try (var executor = Executors.newFixedThreadPool(4)) {
            var tasks = new java.util.ArrayList<java.util.concurrent.Future<GTStructure>>();
            for (int i = 0; i < 8; i++) {
                tasks.add(executor.submit(() -> cache.load(override, new ByteArrayInputStream(packaged), policy)));
            }
            var layout = tasks.getFirst().get();
            assertEquals(". ~", layout.row(0, 0));
            for (var task : tasks) assertSame(layout, task.get());
        }
        var statistics = cache.statistics();
        assertEquals(1, executions.get());
        assertEquals(1, statistics.invalidBinaries());
        assertEquals(7, statistics.memoryHits());
        var nextRun = new GTStructureCache(temporary, changed -> {
            throw new AssertionError("Persistent cache miss");
        });
        var diskOnly = new GTStructureCache.Policy(true, true, 0, 0, 1 << 20);
        assertEquals(". ~", nextRun.load(override, null, diskOnly).row(0, 0));
        assertEquals(1, nextRun.statistics().diskHits());
        assertEquals(0, nextRun.statistics().cachedLayouts());
        assertEquals(" .~", nextRun.load(null, new ByteArrayInputStream(packaged), diskOnly).row(0, 0));
    }

    @Test
    void gameResourceManagerResolvesPackPriorityAndPublishesTheNewSourceAfterReload() throws IOException {
        var lower = pack("lower", ".~ ");
        var higher = pack("higher", " .~");
        var id = new ResourceLocation("gt_shanhai", "aetherophasic_engine");
        var ready = CompletableFuture.completedFuture(Unit.INSTANCE);
        try (var resources = new ReloadableResourceManager(PackType.SERVER_DATA)) {
            resources.createReload(Runnable::run, Runnable::run, ready, List.of(lower, higher)).done().join();
            var earlier = GTStructureResources.load(id, resources);
            assertEquals(" .~", earlier.row(0, 0));
            resources.createReload(Runnable::run, Runnable::run, ready, List.of(pack("replacement", ".~ "))).done().join();
            assertEquals(".~ ", GTStructureResources.load(id, resources).row(0, 0));
            assertEquals(" .~", earlier.row(0, 0));
        }
    }

    @Test
    void reloadUsesPackPriorityAcrossFormatsAndChecksExternalBinary() throws IOException {
        var id = new ResourceLocation("gt_shanhai", "aetherophasic_engine");
        var ready = CompletableFuture.completedFuture(Unit.INSTANCE);
        var higherJson = pack("top-json", ". ~");
        byte[] binary = GTStructureBinary.compile(json(" .~"));
        var lowerBin = binaryPack("lower-bin", binary);
        try (var resources = new ReloadableResourceManager(PackType.SERVER_DATA)) {
            resources.createReload(Runnable::run, Runnable::run, ready, List.of(lowerBin, higherJson)).done().join();
            assertEquals(". ~", GTStructureResources.load(id, resources).row(0, 0));
            assertNull(GTStructureResources.readBinaryOverride(id, resources, binary.length));

            resources.createReload(Runnable::run, Runnable::run, ready,
                    List.of(pack("lower-json", ". ~"), binaryPack("top-bin", binary))).done().join();
            assertEquals(" .~", GTStructureResources.load(id, resources).row(0, 0));
            assertArrayEquals(binary, GTStructureResources.readBinaryOverride(id, resources, binary.length));
            assertThrows(IOException.class,
                    () -> GTStructureResources.readBinaryOverride(id, resources, binary.length - 1));

            byte[] corrupt = binary.clone();
            corrupt[corrupt.length - 1] ^= 1;
            resources.createReload(Runnable::run, Runnable::run, ready,
                    List.of(binaryPack("corrupt-bin", corrupt))).done().join();
            assertThrows(IOException.class, () -> GTStructureResources.load(id, resources));

            resources.createReload(Runnable::run, Runnable::run, ready, List.of()).done().join();
            assertNull(GTStructureResources.readBinaryOverride(id, resources, binary.length));
            assertEquals(87, GTStructureResources.load(id, resources).depth());
        }
    }

    private PathPackResources binaryPack(String name, byte[] data) throws IOException {
        Path root = temporary.resolve(name);
        Path file = root.resolve("data/gt_shanhai/multiblock/aetherophasic_engine" + GTStructureBinary.EXTENSION);
        Files.createDirectories(file.getParent());
        Files.write(file, data);
        return new PathPackResources(name, root, false);
    }

    private PathPackResources pack(String name, String row) throws IOException {
        Path root = temporary.resolve(name);
        Path structure = root.resolve("data/gt_shanhai/multiblock/aetherophasic_engine.json");
        Files.createDirectories(structure.getParent());
        Files.write(structure, json(row));
        return new PathPackResources(name, root, false);
    }

    private static byte[] json(String row) {
        return """
                {"format_version":1,"size":[3,1,1],"aisles":[["%s"]]}
                """.formatted(row).getBytes(StandardCharsets.UTF_8);
    }
}
