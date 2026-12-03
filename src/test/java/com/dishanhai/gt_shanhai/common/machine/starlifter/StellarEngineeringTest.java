package com.dishanhai.gt_shanhai.common.machine.starlifter;

import com.dishanhai.gt_shanhai.common.engineering.EngineeringCatalog;
import com.dishanhai.gt_shanhai.integration.jei.RecipeButtonSvgMesh;
import com.google.gson.JsonParser;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Collectors;

import static com.dishanhai.gt_shanhai.common.engineering.EngineeringCatalog.Certification.*;
import static com.dishanhai.gt_shanhai.common.engineering.EngineeringCatalog.TEXT;
import static org.junit.jupiter.api.Assertions.*;

class StellarEngineeringTest {
    @Test
    void archiveButtonUsesACompatibleTerminalGlyph() {
        var mesh = RecipeButtonSvgMesh.loadResource("/assets/gt_shanhai/textures/gui/star_lifter/archive.svg");
        assertFalse(mesh.quads().isEmpty());
    }

    @Test
    void catalogCoversInstalledControllersAndParts() {
        var actual = EngineeringCatalog.products().stream()
                .map(EngineeringCatalog.Product::getItemKey).collect(Collectors.toSet());
        var paths = Arrays.stream(StarLifterGeometry.Surface.values()).map(surface ->
                        "star_lifter_" + surface.name().toLowerCase(java.util.Locale.ROOT))
                .collect(Collectors.toSet());
        paths.addAll(Set.of("star_lifter", "star_lifter_terminal", "star_lifter_interface",
                "star_lifter_manifold", "star_lifter_inner_latch"));
        assertEquals(paths.stream().map(path -> new ResourceLocation("gt_shanhai", path)).collect(Collectors.toSet()), actual);
        var flagship = EngineeringCatalog.product(new ResourceLocation("gt_shanhai", "star_lifter"));
        assertNotNull(flagship);
        assertEquals("UUHI-STC-001", flagship.getModel());
        assertEquals("R01", flagship.getRevisionCode());
        assertEquals(actual.size() - 1, EngineeringCatalog.related(flagship).size());
        assertNull(EngineeringCatalog.product(new ResourceLocation("minecraft", "stone")));
        assertEquals(7, EngineeringCatalog.organizations().size());
        assertEquals("UUG", EngineeringCatalog.organization("UUHI").getParent());
    }

    @Test
    void certificationsRequireMatchingEvidence() {
        assertEquals(-1, StellarEngineering.readStage(new CompoundTag(), "stage"));
        assertTrue(StellarEngineering.certifications(false, 0, -1, -1, "unloaded", false).isEmpty());
        assertEquals(EnumSet.of(STRUCTURE_CERTIFIED, STELLAR_AUTHORIZED),
                StellarEngineering.certifications(true, 0, 13, 2, "online", false));
        assertEquals(EnumSet.of(ENGINEERING_VERIFIED, STRUCTURE_CERTIFIED, STELLAR_AUTHORIZED,
                        SPATIAL_CONTROL, SINGULARITY_CLASS),
                StellarEngineering.certifications(true, Long.MAX_VALUE, 13, 12, "working", false));
        assertEquals(EnumSet.of(OMEGA_CLASS),
                StellarEngineering.certifications(false, 0, -1, -1, "offline", true));
    }

    @Test
    void logOnlyRecordsObservedTransitionsAndKeepsRecentEntries() {
        var history = new StellarOperatingHistory();
        var status = new CompoundTag();
        var empty = new CompoundTag();
        var progress = new CompoundTag();
        history.observe(10, status, empty, empty, empty, progress);
        long initial = history.getRevision();
        history.observe(11, status, empty, empty, empty, progress);
        assertEquals(initial, history.getRevision());
        for (int i = 1; i <= 520; i++) {
            progress.putLong("completed", i);
            history.observe(11 + i, status, empty, empty, empty, progress);
        }
        assertEquals(initial + 521, history.getRevision());
        var entries = history.newestFirst();
        assertEquals(512, entries.size());
        assertEquals(531, entries.getFirst().getWorldTick());
        assertEquals(20, entries.getLast().getWorldTick());
        assertEquals(history.getRevision(), entries.getFirst().getSequence());
    }

    @Test
    void simultaneousObservedTransitionsHaveDistinctStableIdentities() {
        var history = new StellarOperatingHistory();
        var empty = new CompoundTag();
        var evolution = new CompoundTag();
        history.observe(1, empty, empty, empty, evolution, empty);
        var before = history.newestFirst().getFirst();
        evolution.putInt("stage", 0);
        evolution.putBoolean("legacy", true);
        history.observe(2, empty, empty, empty, evolution, empty);
        var events = history.newestFirst();
        assertEquals(3, events.stream().filter(event -> event.getWorldTick() == 2).count());
        assertEquals(3, events.stream().filter(event -> event.getWorldTick() == 2)
                .map(StellarOperatingHistory.Entry::getSequence).distinct().count());
        assertTrue(events.contains(before));
        history.observe(3, empty, empty, empty, evolution, empty);
        assertEquals(events, history.newestFirst());
    }

    @Test
    void researchSnapshotOnlyReportsNewlyObservedTechnologyLevels() {
        var history = new StellarOperatingHistory();
        var empty = new CompoundTag();
        var research = new CompoundTag();
        var levels = new CompoundTag();
        levels.putInt("stage_1", 1);
        research.put("levels", levels);
        history.observe(1, empty, empty, empty, empty, empty, research);
        long initial = history.getRevision();
        assertTrue(history.newestFirst().stream().noneMatch(e -> e.getKind() == StellarOperatingHistory.Kind.UNLOCK));

        history.observe(2, empty, empty, empty, empty, empty);
        levels.putInt("stage_2", 1);
        history.observe(3, empty, empty, empty, empty, empty, research);
        history.observe(4, empty, empty, empty, empty, empty, research);
        assertEquals(initial + 1, history.getRevision());
        assertEquals(3, history.newestFirst().getFirst().getWorldTick());
        assertEquals(StellarOperatingHistory.Kind.UNLOCK, history.newestFirst().getFirst().getKind());
    }

    @Test
    void bothLanguagesCoverCatalogAndCertifications() throws Exception {
        for (var locale : Set.of("en_us", "zh_cn")) {
            try (var stream = com.dishanhai.gt_shanhai.api.pack.TextAssetPack.openBuiltin("lang/" + locale + ".json")) {
                assertNotNull(stream);
                var lang = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
                for (var organization : EngineeringCatalog.organizations()) assertTrue(lang.has(organization.getTextKey()));
                for (var product : EngineeringCatalog.products()) {
                    assertTrue(lang.has(product.getTextKey()));
                    assertTrue(lang.has(EngineeringCatalog.series(product.getSeries()).getTextKey()));
                    assertTrue(lang.has(TEXT + "category." + product.getCategory()));
                    assertTrue(lang.has(TEXT + "license." + product.getLicense()));
                }
                for (var certification : EngineeringCatalog.Certification.values()) assertTrue(lang.has(certification.getTextKey()));
            }
        }
    }
}
