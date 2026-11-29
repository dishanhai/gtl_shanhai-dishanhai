package com.dishanhai.gt_shanhai.common.machine.starlifter;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class StellarPortJournalTest {
    @TempDir Path world;

    @Test
    void repeatedRecoveryWritesTheSamePlayerAndPreservesOtherWorldData() throws Exception {
        var id = UUID.randomUUID();
        var level = new CompoundTag();
        var data = new CompoundTag();
        data.putString("LevelName", "Star Lifter");
        data.put("Player", new CompoundTag());
        level.put("Data", data);
        NbtIo.writeCompressed(level, world.resolve("level.dat").toFile());
        var player = new CompoundTag();
        player.putInt("XpLevel", 11);
        var pending = new CompoundTag();
        pending.putUUID("Player", id);
        pending.put("PlayerData", player);
        pending.putBoolean("SingleplayerOwner", true);

        for (int attempt = 0; attempt < 2; attempt++) {
            StellarEvolutionSavedData.writePlayerAfterImage(world, pending);
            assertEquals(player, NbtIo.readCompressed(world.resolve("playerdata").resolve(id + ".dat").toFile()));
            var restoredLevel = NbtIo.readCompressed(world.resolve("level.dat").toFile()).getCompound("Data");
            assertEquals(player, restoredLevel.getCompound("Player"));
            assertEquals("Star Lifter", restoredLevel.getString("LevelName"));
        }
    }

    @Test
    void dedicatedPlayerRecoveryDoesNotRequireLevelDat() throws Exception {
        var id = UUID.randomUUID();
        var pending = new CompoundTag();
        pending.putUUID("Player", id);
        pending.put("PlayerData", new CompoundTag());
        StellarEvolutionSavedData.writePlayerAfterImage(world, pending);
        assertTrue(java.nio.file.Files.exists(world.resolve("playerdata").resolve(id + ".dat")));
        assertFalse(java.nio.file.Files.exists(world.resolve("level.dat")));
    }

    @Test
    void transferAndSettlementUseOneCheckpointFlag() {
        try (var journal = new StellarPortJournal()) {
            assertFalse(journal.requiresCheckpoint());
            journal.portReceipt();
            journal.portReceipt();
            journal.checkpoint();
            assertTrue(journal.requiresCheckpoint());
            assertTrue(journal.hasPortReceipt());
        }
    }
}
