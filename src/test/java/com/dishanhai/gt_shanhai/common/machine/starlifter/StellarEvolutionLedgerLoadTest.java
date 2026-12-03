package com.dishanhai.gt_shanhai.common.machine.starlifter;

import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

class StellarEvolutionLedgerLoadTest {
    @TempDir
    Path directory;

    @Test
    void accumulatedResearchBeyondTheInputLimitSurvivesRestart() throws IOException {
        String input = "9".repeat(4096);
        var research = new StellarResearchLedger();
        var scaled = StellarEvolutionSavedData.parseAmount(input).multiply(StellarResearchLedger.SCALE);
        research.credit(scaled);
        research.credit(scaled);

        var account = UUID.randomUUID();
        var accountTag = new CompoundTag();
        accountTag.putUUID("Id", account);
        accountTag.putString("Earned", research.earned().toString());
        accountTag.putString("Spent", BigInteger.ZERO.toString());
        accountTag.putString("Remainder", research.remainder().toString());
        var owners = new ListTag();
        owners.add(accountTag);
        var saved = new StellarEvolutionSavedData().save(new CompoundTag());
        saved.put("Owners", owners);
        Path file = writeLedger(saved);

        var reopened = StellarEvolutionSavedData.loadLedger(storage(), file);
        assertEquals(research.earned(), reopened.progress(account).ledger().earned());
        assertThrows(IllegalArgumentException.class, () -> StellarEvolutionSavedData.parseAmount(research.earned().toString()));
    }

    @Test
    void unsupportedExistingLedgerIsNeverReplacedDuringAutosave() throws IOException {
        var saved = new CompoundTag();
        saved.putInt("Schema", Integer.MAX_VALUE);
        Path file = writeLedger(saved);
        byte[] contents = Files.readAllBytes(file);
        var storage = storage();

        assertThrows(IllegalStateException.class, () -> StellarEvolutionSavedData.loadLedger(storage, file));
        storage.save();
        assertArrayEquals(contents, Files.readAllBytes(file));
        assertThrows(IllegalStateException.class, () -> StellarEvolutionSavedData.loadLedger(storage, file));
    }

    @Test
    void genuinelyMissingLedgerCanBeCreated() {
        Path file = directory.resolve("gt_shanhai_stellar_evolution.dat");
        var ledger = StellarEvolutionSavedData.loadLedger(storage(), file);

        assertEquals(0, ledger.save(new CompoundTag()).getList("Owners", Tag.TAG_COMPOUND).size());
        assertFalse(Files.exists(file));
    }

    private Path writeLedger(CompoundTag saved) throws IOException {
        SharedConstants.tryDetectVersion();
        var root = new CompoundTag();
        root.putInt("DataVersion", SharedConstants.getCurrentVersion().getDataVersion().getVersion());
        root.put("data", saved);
        Path file = directory.resolve("gt_shanhai_stellar_evolution.dat");
        NbtIo.writeCompressed(root, file.toFile());
        return file;
    }

    private DimensionDataStorage storage() {
        return new DimensionDataStorage(directory.toFile(), DataFixers.getDataFixer());
    }
}
