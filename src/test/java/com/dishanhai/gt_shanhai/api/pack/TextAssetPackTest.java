package com.dishanhai.gt_shanhai.api.pack;

import net.minecraft.SharedConstants;
import net.minecraft.locale.Language;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.RepositorySource;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraftforge.event.AddPackFindersEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TextAssetPackTest {
    @TempDir Path temporary;

    @Test
    void oldServerPackIsNotExposedAsPlainJson() throws IOException {
        SharedConstants.tryDetectVersion();
        var sources = new ArrayList<RepositorySource>();
        TextAssetPack.addPack(new AddPackFindersEvent(PackType.SERVER_DATA, sources::add));
        assertEquals(1, sources.size());
        var markers = new ArrayList<Pack>();
        sources.getFirst().loadPacks(markers::add);
        try (var resources = new MultiPackResourceManager(PackType.SERVER_DATA, List.of(markers.getFirst().open()))) {
            assertTrue(resources.listResources("culture/events", id -> true).isEmpty());
        }
        assertNull(TextAssetPack.class.getResource("/data/gt_shanhai/culture_binary/events.bin"));
        assertNotNull(TextAssetPack.class.getResource("/data/gt_shanhai/easter_eggs.bin"));
    }

    @Test
    void nativeReadersSeeArchivesAndHigherPriorityResourcesWin() throws IOException {
        SharedConstants.tryDetectVersion();
        var sources = new ArrayList<RepositorySource>();
        TextAssetPack.addPack(new AddPackFindersEvent(PackType.CLIENT_RESOURCES, sources::add));
        var packs = new ArrayList<Pack>();
        sources.getFirst().loadPacks(packs::add);
        assertTrue(packs.getFirst().isRequired());
        assertEquals(Pack.Position.BOTTOM, packs.getFirst().getDefaultPosition());

        var lang = new ResourceLocation("gt_shanhai", "lang/en_us.json");
        var guide = new ResourceLocation("gt_shanhai", "guide/documents/zh_cn/star_lifter.md");
        var guideMe = new ResourceLocation("gt_shanhai", "guides/gt_shanhai/guide/index.md");
        var localeDir = temporary.resolve("assets/gt_shanhai/lang");
        Files.createDirectories(localeDir);
        Files.writeString(localeDir.resolve("en_us.json"), "{\"runtime.override\":\"external\"}");
        var guidePath = temporary.resolve("assets/gt_shanhai").resolve(guide.getPath());
        Files.createDirectories(guidePath.getParent());
        Files.writeString(guidePath, "# External");
        assertNull(TextAssetPack.class.getResource("/assets/gt_shanhai/" + lang.getPath()));
        assertNull(TextAssetPack.class.getResource("/assets/gt_shanhai/" + guide.getPath()));

        try (var manager = new MultiPackResourceManager(PackType.CLIENT_RESOURCES,
                List.of(packs.getFirst().open(), new PathPackResources("external-text-test", temporary, false)))) {
            var translations = new HashMap<String, String>();
            for (var resource : manager.getResourceStack(lang))
                try (var input = resource.open()) { Language.loadFromJson(input, translations::put); }
            assertEquals("external", translations.get("runtime.override"));
            assertTrue(translations.size() > 8000);

            var docs = manager.listResourceStacks("guide", id -> id.getPath().endsWith(".md"));
            var stack = docs.get(guide);
            assertEquals(2, stack.size());
            assertEquals("external-text-test", stack.getLast().sourcePackId());
            try (var reader = manager.openAsReader(guide)) { assertEquals("# External", reader.readLine()); }
            assertTrue(manager.getResource(guideMe).isPresent(), guideMe.toString());
        }
    }
}
