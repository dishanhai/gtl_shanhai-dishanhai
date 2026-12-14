package com.dishanhai.gt_shanhai.common.machine.primordial.module.collector;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.electronwill.nightconfig.toml.TomlParser;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PrimordialSixfoldResourceDependencyTest {

    private static final Path MODS_TOML = Path.of("src", "main", "resources", "META-INF", "mods.toml");

    @Test
    void gtlExtendIsAnOptionalEarlierLoadingDependency() throws Exception {
        var matches = dependencies().stream()
                .filter(dependency -> "gtl_extend".equals(dependency.get("modId")))
                .toList();

        assertEquals(1, matches.size(), "gtl_extend 依赖必须且只能声明一次");
        UnmodifiableConfig dependency = matches.get(0);
        assertEquals(Boolean.FALSE, dependency.get("mandatory"));
        assertEquals("[0,)", dependency.get("versionRange"));
        assertEquals("AFTER", dependency.get("ordering"));
        assertEquals("BOTH", dependency.get("side"));
    }

    @Test
    void dependenciesUseTheForgeModIdPath() throws Exception {
        var ids = dependencies().stream().map(d -> d.<String>get("modId")).toList();
        assertEquals(ids.size(), ids.stream().distinct().count());
        assertTrue(ids.containsAll(List.of("forge", "minecraft", "gtceu", "gtlcore", "gtladditions",
                "kotlinforforge", "kubejs", "gtl_extend", "guideme", "ae2wtlib", "sh_better_ui", "sh_common_lib")));
    }

    private static List<UnmodifiableConfig> dependencies() throws Exception {
        try (var source = Files.newBufferedReader(MODS_TOML)) {
            var file = new TomlParser().parse(source);
            List<UnmodifiableConfig> mods = file.get("mods");
            for (var mod : mods) assertFalse(mod.contains("dependencies"), "Forge 不读取 [[mods.dependencies]]");
            return file.getOrElse(List.of("dependencies", "gt_shanhai"), List.of());
        }
    }
}
