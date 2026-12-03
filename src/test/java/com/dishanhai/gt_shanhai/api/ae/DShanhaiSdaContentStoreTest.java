package com.dishanhai.gt_shanhai.api.ae;

import appeng.api.stacks.AEKey;
import appeng.api.stacks.AEItemKey;
import com.google.gson.JsonParser;
import com.sun.nio.file.ExtendedOpenOption;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class DShanhaiSdaContentStoreTest {

    @TempDir Path root;

    @Test
    void createsAndReplacesExportWithFullAmount() throws Exception {
        var uuid = UUID.randomUUID();
        var dir = root.resolve("sda");
        var file = dir.resolve(uuid + ".json");
        var amount = new BigInteger("1000000000000000000000");

        assertTrue(DShanhaiSdaContentStore.tryPersist(dir, uuid, stock(BigInteger.ONE)));
        assertTrue(DShanhaiSdaContentStore.tryPersist(dir, uuid, stock(amount)));

        var export = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        assertEquals(uuid.toString(), export.get("uuid").getAsString());
        var entries = export.getAsJsonArray("entries");
        assertEquals(1, entries.size());
        assertEquals(amount.toString(), entries.get(0).getAsJsonObject().get("amount").getAsString());
        assertTrue(DShanhaiSdaContentStore.tryPersist(dir, uuid, Map.of()));
        assertFalse(Files.exists(file));
    }

    @Test
    void invalidDirectoryAndOccupiedTargetReportFailure() throws Exception {
        var uuid = UUID.randomUUID();
        var blocked = Files.createFile(root.resolve("blocked"));
        assertFalse(DShanhaiSdaContentStore.tryPersist(blocked, uuid, stock(BigInteger.ONE)));
        assertFalse(Files.exists(blocked.resolve(uuid + ".json")));

        var target = Files.createDirectory(root.resolve(uuid + ".json"));
        var marker = Files.writeString(target.resolve("original"), "keep");
        assertFalse(DShanhaiSdaContentStore.tryPersist(root, uuid, stock(BigInteger.ONE)));
        assertFalse(DShanhaiSdaContentStore.tryPersist(root, uuid, Map.of()));
        assertEquals("keep", Files.readString(marker));
        try (var siblings = Files.list(root)) {
            assertEquals(2, siblings.count());
        }
    }

    @Test
    @EnabledOnOs(OS.WINDOWS)
    void failedReplacementOfLockedExportPreservesOriginalBytes() throws Exception {
        var uuid = UUID.randomUUID();
        var file = root.resolve(uuid + ".json");
        assertTrue(DShanhaiSdaContentStore.tryPersist(root, uuid, stock(BigInteger.ONE)));
        var original = Files.readAllBytes(file);

        try (var locked = Files.newByteChannel(file, StandardOpenOption.READ, ExtendedOpenOption.NOSHARE_DELETE)) {
            assertFalse(DShanhaiSdaContentStore.tryPersist(root, uuid, stock(BigInteger.TWO)));
        }
        assertArrayEquals(original, Files.readAllBytes(file));
        try (var siblings = Files.list(root)) {
            assertEquals(1, siblings.count());
        }
        assertTrue(DShanhaiSdaContentStore.tryPersist(root, uuid, stock(BigInteger.TWO)));
    }

    private static Map<AEKey, BigInteger> stock(BigInteger amount) {
        return Map.of(AEItemKey.of(Items.DIAMOND), amount);
    }
}
