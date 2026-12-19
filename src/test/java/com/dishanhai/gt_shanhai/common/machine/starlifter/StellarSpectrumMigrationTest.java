package com.dishanhai.gt_shanhai.common.machine.starlifter;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class StellarSpectrumMigrationTest {
    private static final GlobalPos POSITION = GlobalPos.of(Level.OVERWORLD, BlockPos.ZERO);
    private static final String ARGON = "gt_shanhai:stellar_deconstruction/plasma/argon";
    private static final String HEAVY = "gt_shanhai:stellar_deconstruction/plasma/heavy_quark_degenerate_matter";

    private static CompoundTag legacy(String active, String pending) throws Exception {
        var data = new StellarEvolutionSavedData();
        var site = data.claim(POSITION, POSITION, UUID.randomUUID(), 7, 0, StellarEvolutionTest.defaults());
        site.advanceProgress(8);
        site.stock.depositEnergy(1024);
        site.lastHarvest = new StellarBatchReceipt(ResourceLocation.tryParse(active), 12, 480,
                BigInteger.valueOf(9000), Map.of(), Map.of()).save();
        site.lastParallel = 12;
        var saved = data.save(new CompoundTag());
        var tag = saved.getList("Sites", Tag.TAG_COMPOUND).getCompound(0);
        tag.putString("HarvestRecipe", active);
        tag.putString("PendingHarvestRecipe", pending);
        tag.putLong("Sequence", 19);
        return saved;
    }

    @Test
    void oldSingleOutputWorkIsDiscardedOnceEvenForTheReusedId() throws Exception {
        for (String active : new String[] { ARGON, HEAVY }) {
            var data = StellarEvolutionSavedData.load(legacy(active, active.equals(ARGON) ? HEAVY : ARGON));
            assertTrue(data.isDirty());
            var site = data.site(POSITION);
            assertEquals(HEAVY, site.harvestRecipe.toString());
            assertNull(site.pendingHarvestRecipe);
            assertEquals(0, site.progress);
            assertEquals(BigInteger.valueOf(1024), site.stock.energy());
            assertEquals(19, site.stock.sequence());
            assertEquals(12, site.lastParallel);
            assertEquals(active, StellarBatchReceipt.read(site.lastHarvest).recipe().toString());
            site.advanceProgress(14);
            var restarted = StellarEvolutionSavedData.load(data.save(new CompoundTag()));
            assertFalse(restarted.isDirty());
            assertEquals(site.lastHarvest, restarted.site(POSITION).lastHarvest);
            assertEquals(1, restarted.site(POSITION).progress);
            assertEquals(80, restarted.site(POSITION).millenniumBonus(14));
        }
    }

    @Test
    void onlyQueuedSpectrumChangesWhileNormalHarvestIsInFlight() throws Exception {
        var data = StellarEvolutionSavedData.load(legacy(StellarHarvestRecipe.ID.toString(), ARGON));
        assertTrue(data.isDirty());
        var site = StellarEvolutionSavedData.load(data.save(new CompoundTag())).site(POSITION);
        assertEquals(StellarHarvestRecipe.ID, site.harvestRecipe);
        assertEquals(StellarPlasmaSpectrum.ID, site.pendingHarvestRecipe);
        assertEquals(1, site.progress);
        assertEquals(20, site.millenniumBonus(14));
    }

    @Test
    void distinctPendingRecipeAndExternalIdsRemainIntact() throws Exception {
        String custom = "pack:stellar_deconstruction/plasma/argon";
        var site = StellarEvolutionSavedData.load(legacy(ARGON, custom)).site(POSITION);
        assertEquals(StellarPlasmaSpectrum.ID, site.harvestRecipe);
        assertEquals(ResourceLocation.tryParse(custom), site.pendingHarvestRecipe);
        var other = StellarEvolutionSavedData.load(legacy(custom, HEAVY));
        assertFalse(other.isDirty());
        assertEquals(custom, other.site(POSITION).harvestRecipe.toString());
        assertEquals(1, other.site(POSITION).progress);
    }

    @Test
    void migrationDoesNotMaskInvalidProgressOrGuessFutureVersions() throws Exception {
        var saved = legacy(HEAVY, ARGON);
        var tag = saved.getList("Sites", Tag.TAG_COMPOUND).getCompound(0);
        tag.putInt("Progress", -1);
        assertThrows(IllegalArgumentException.class, () -> StellarEvolutionSavedData.load(saved));
        tag.putInt("Progress", 1);
        tag.putInt("SpectrumBatchVersion", 2);
        assertThrows(IllegalArgumentException.class, () -> StellarEvolutionSavedData.load(saved));
    }
}
