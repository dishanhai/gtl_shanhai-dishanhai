import com.dishanhai.gt_shanhai.api.easteregg.EasterEggBinary;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Locale;

import static com.dishanhai.gt_shanhai.api.easteregg.EasterEggFormat.*;

public final class TestEasterEggCompiler {
    private static final String ENTRY = """
            {"id":"gt_shanhai:test/check","category":"meta","events":["key"],
             "actions":[{"type":"note","value":"gt_shanhai.eecc.test"}],
             "condition":{"all":[{"target":"test"},{"any":[{"number_is":5},{"not":{"number_is":1}}]}]}}
            """;
    private static final String TEXTS = """
            "translations":{"gt_shanhai.eecc.test":{"en_us":"English","zh_cn":"简体","zh_tw":"繁體"}}
            """;

    public static void main(String[] args) throws Exception {
        Path temporary = Files.createTempDirectory(Path.of(args[0]), "cases-");
        try {
            test(temporary);
        } finally {
            Files.deleteIfExists(temporary.resolve("example.json"));
            Files.delete(temporary);
        }
        benchmark(Path.of(args[1]));
    }

    private static void test(Path temporary) throws Exception {
        Path source = temporary.resolve("example.json");
        String normal = document(ENTRY);
        Files.writeString(source, normal);
        byte[] binary = new CompileEasterEggs().compile(temporary);
        check(Arrays.equals(binary, new CompileEasterEggs().compile(temporary)), "deterministic output");
        var snapshot = EasterEggBinary.read(new ByteArrayInputStream(binary));
        var entry = snapshot.index().get(Event.KEY).getFirst();
        check(entry.id() == stableId("gt_shanhai:test/check") && entry.condition().test() == Test.ALL, "compiled condition");
        check(entry.actions().getFirst().effect() == Effect.NOTE, "compiled action");
        check(snapshot.cultureEvents().isEmpty(), "empty legacy table");
        var locales = snapshot.catalog().translations().get(stableId("gt_shanhai.eecc.test"));
        check(snapshot.strings().get(locales.get(stableId("zh_tw"))).equals("繁體"), "localized string");
        reject(() -> new CompileEasterEggs(any -> 42L).compile(temporary), "stable ID collision");

        invalid(source, "{", "example.json");
        invalid(source, normal.replace("\"schema_version\":1", "\"schema_version\":1,\"schema_version\":1"), "duplicate JSON key");
        invalid(source, document(ENTRY + "," + ENTRY), "$.entries[1].id: duplicate ID");
        invalid(source, normal.replace("\"key\"", "\"unregistered_event\""), "unregistered opcode");
        invalid(source, normal.replace("\"note\"", "\"unregistered_effect\""), "unregistered opcode");
        invalid(source, normal.replace("\"key\"", "\"player_join\""), "event unavailable");
        invalid(source, normal.replace("\"category\"", "\"unsupported\""), "unknown field");
        invalid(source, normal.replace("\"schema_version\":1", "\"schema_version\":2"), "$.schema_version");
        invalid(source, normal + " {}", "example.json");
        invalid(source, normal.replace("\"target\":\"test\"", "\"number_is\":1e-2147483647"), "number scale");
        invalid(source, normal.replace("\"actions\"", "\"requires\":[\"gt_shanhai:test/check\"],\"actions\""), "prerequisite");

        broken(Arrays.copyOf(binary, binary.length - 1), "section bounds");
        byte[] corrupt = binary.clone();
        corrupt[corrupt.length - 1] ^= 1;
        broken(corrupt, "integrity");
        byte[] version = binary.clone();
        ByteBuffer.wrap(version).putInt(4, 77);
        broken(version, "version");
        byte[] bounds = binary.clone();
        ByteBuffer.wrap(bounds).putInt(32, MAX_SECTION + 1);
        broken(bounds, "bounds");
        byte[] offset = binary.clone();
        ByteBuffer.wrap(offset).putInt(24, Integer.MAX_VALUE);
        broken(offset, "directory");
        byte[] oversized = new byte[MAX_FILE + 1];
        broken(oversized, "file length");

        System.out.println("EECC compiler tests passed: valid model, localization, deterministic bytes, JSON rejection, "
                + "duplicate IDs, simulated stable hash collision, unknown opcodes, side checks, and binary integrity/bounds/version.");
    }

    private static void benchmark(Path archive) throws Exception {
        byte[] bytes = Files.readAllBytes(archive);
        long start = System.nanoTime();
        var first = EasterEggBinary.read(new ByteArrayInputStream(bytes));
        double cold = (System.nanoTime() - start) / 1e6;
        for (int n = 0; n < 20; n++) EasterEggBinary.read(new ByteArrayInputStream(bytes));
        int samples = 48;
        var retained = new ArrayList<EasterEggBinary.Snapshot>(samples);
        long before = heap();
        start = System.nanoTime();
        for (int n = 0; n < samples; n++) retained.add(EasterEggBinary.read(new ByteArrayInputStream(bytes)));
        double mean = (System.nanoTime() - start) / 1e6 / samples;
        long after = heap();
        long legacy = System.nanoTime();
        int serverRows = first.cultureEvents().size();
        double legacyMs = (System.nanoTime() - legacy) / 1e6;
        java.lang.ref.Reference.reachabilityFence(retained);
        System.out.printf(Locale.ROOT, "EECC load benchmark: first read %.2f ms; warm mean %.2f ms (%d loads); "
                        + "retained heap estimate %d bytes/snapshot; deferred server decode %.2f ms (%d rows).%n",
                cold, mean, samples, (after - before) / samples, legacyMs, serverRows);
    }

    private static long heap() {
        System.gc();
        return java.lang.management.ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed();
    }

    private static String document(String entries) {
        return "{\"schema_version\":1,\"entries\":[" + entries + "]," + TEXTS + "}";
    }

    private static void invalid(Path source, String value, String reason) throws Exception {
        Files.writeString(source, value);
        reject(() -> new CompileEasterEggs().compile(source.getParent()), reason);
    }

    private static void broken(byte[] bytes, String reason) throws Exception {
        reject(() -> EasterEggBinary.read(new ByteArrayInputStream(bytes)), reason);
    }

    private static void reject(Checked operation, String reason) throws Exception {
        try {
            operation.run();
        } catch (IOException | IllegalArgumentException rejected) {
            check(rejected.getMessage().contains(reason), "expected diagnostic " + reason + ", got " + rejected.getMessage());
            return;
        }
        throw new AssertionError("accepted invalid input " + reason);
    }

    private static void check(boolean passed, String purpose) {
        if (!passed) throw new AssertionError(purpose);
    }

    @FunctionalInterface
    private interface Checked { void run() throws Exception; }
}
