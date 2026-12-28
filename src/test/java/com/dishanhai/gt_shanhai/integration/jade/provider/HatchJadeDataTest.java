package com.dishanhai.gt_shanhai.integration.jade.provider;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class HatchJadeDataTest {
    private static final String DIMENSION = "minecraft:overworld";
    private static final BlockPos TARGET = new BlockPos(-12, 64, 57);

    private static ResourceLocation id(String path) {
        return new ResourceLocation("gt_shanhai", path);
    }

    private static CompoundTag sample(String path) {
        var tag = new CompoundTag();
        tag.putString("dimension", DIMENSION);
        tag.putString("id", id(path).toString());
        tag.putLong("pos", TARGET.asLong());
        tag.putBoolean("installed", false);
        return tag;
    }

    private static CompoundTag packet(CompoundTag tag) {
        var root = new CompoundTag();
        root.put(HatchJadeData.DATA, tag);
        return root;
    }

    private static CompoundTag read(CompoundTag tag) {
        return HatchJadeData.read(packet(tag), DIMENSION, new ResourceLocation(tag.getString("id")), TARGET);
    }

    @Test
    void requiresTheCurrentWorldBlockAndRegisteredHatch() {
        assertEquals(id("hatch"), HatchJadeData.INSTANCE.getUid());
        var tag = sample("recipe_thread_hatch");
        var root = packet(tag);
        var hatch = id("recipe_thread_hatch");
        assertEquals(tag, HatchJadeData.read(root, DIMENSION, hatch, TARGET));
        assertNull(HatchJadeData.read(new CompoundTag(), DIMENSION, hatch, TARGET));
        assertNull(HatchJadeData.read(root, "minecraft:the_nether", hatch, TARGET));
        assertNull(HatchJadeData.read(root, DIMENSION, hatch, TARGET.above()));
        assertNull(HatchJadeData.read(root, DIMENSION, id("me_requestable_input_bus"), TARGET));
        tag.putString("id", "other:recipe_thread_hatch");
        assertNull(read(tag));
        tag.putString("id", "gt_shanhai:star_lifter");
        assertNull(read(tag));
        tag.putString("id", hatch.toString());
        tag.putInt("pos", 0);
        assertNull(HatchJadeData.read(root, DIMENSION, hatch, BlockPos.ZERO));
        tag.remove("pos");
        assertNull(HatchJadeData.read(root, DIMENSION, hatch, BlockPos.ZERO));
    }

    @Test
    void distinguishesFalseFromMissingAndDoesNotMixPayloads() {
        var tag = sample("logical_compute_hatch");
        assertNull(read(tag));
        tag.putBoolean("compute", false);
        assertFalse(read(tag).getBoolean("compute"));
        tag.putByte("compute", (byte) 2);
        assertNull(read(tag));
        tag.putInt("compute", 1);
        assertNull(read(tag));
        tag.putBoolean("compute", true);
        tag.remove("installed");
        assertNull(read(tag));
        tag.putBoolean("installed", true);
        assertTrue(read(tag).getBoolean("compute"));
        tag.putBoolean("active", false);
        assertNull(read(tag));
        var clean = sample("cosmic_clean_gravity_maintenance_hatch");
        clean.putBoolean("batch", false);
        assertNotNull(read(clean));
        clean.putByte("installed", (byte) -1);
        assertNull(read(clean));
    }

    @Test
    void verifiesOverclockLimitsAgainstEachTierWithoutNumberCoercion() {
        var tag = sample("lv_overclock_hatch");
        tag.putLong("divisor", 2L);
        assertNotNull(read(tag));
        tag.putLong("divisor", 3L);
        assertNull(read(tag));
        tag.putString("id", id("overclock_hatch").toString());
        tag.putLong("divisor", 8L);
        assertNotNull(read(tag));
        tag.putLong("divisor", 9L);
        assertNull(read(tag));
        tag.putLong("divisor", 1L);
        assertNull(read(tag));
        tag.putInt("divisor", 2);
        assertNull(read(tag));
    }

    @Test
    void distinguishesFollowModeFromAnUnavailableOrMalformedRecipeType() {
        var tag = sample("ulv_programmable_hatch");
        tag.putBoolean("follow", true);
        assertNotNull(read(tag));
        tag.putString("type", "gtceu:assembler");
        assertNull(read(tag));
        tag.putBoolean("follow", false);
        assertEquals("gtceu:assembler", read(tag).getString("type"));
        for (String invalid : List.of("", "assembler", ":path", "gtceu:", "gtceu:bad type", "gtceu:CAPS",
                "gt_shanhai:hatch_combined", "test:" + "a".repeat(256))) {
            tag.putString("type", invalid);
            assertNull(read(tag), invalid);
        }
        tag.remove("type");
        assertFalse(read(tag).getBoolean("follow"));
        tag.putInt("type", 1);
        assertNull(read(tag));
    }

    @Test
    void standaloneAndCloudPartsDoNotFabricateNetworkReadings() {
        var synthesis = sample("self_synthesis_chamber");
        synthesis.remove("installed");
        assertNotNull(read(synthesis));
        synthesis.putBoolean("active", true);
        assertNull(read(synthesis));
        var disk = sample("me_disk_hatch");
        assertFalse(read(disk).getBoolean("installed"));
        disk.putBoolean("installed", true);
        assertTrue(read(disk).getBoolean("installed"));
        disk.remove("installed");
        assertNull(read(disk));
        var cloud = sample("cloud_pattern_library_ae_core");
        assertFalse(read(cloud).contains("active"));
        cloud.putBoolean("active", false);
        assertFalse(read(cloud).getBoolean("active"));
        cloud.putBoolean("active", true);
        assertTrue(read(cloud).getBoolean("active"));
        cloud.putString("owner", "irrelevant");
        assertNull(read(cloud));
    }

    @Test
    void checksInstalledBoardsAndHubCapacity() {
        var miner = sample("millennium_miner_hatch");
        miner.putInt("boards", 0);
        assertNotNull(read(miner));
        miner.putInt("boards", 4);
        assertNotNull(read(miner));
        miner.putInt("boards", 5);
        assertNull(read(miner));
        var hub = sample("maintenance_hatch");
        hub.putLong("hubCapacity", Long.MAX_VALUE);
        assertEquals(Long.MAX_VALUE, read(hub).getLong("hubCapacity"));
        hub.putLong("hubCapacity", 0);
        assertNull(read(hub));
    }

    @Test
    void divergenceRequiresRealSlotLimitsAndContributionsConsistentWithTheSwitches() {
        var engine = sample("divergence_engine");
        engine.putInt("parallel", 1);
        engine.putInt("threads", 0);
        assertNull(read(engine));
        engine.putInt("parallelLimit", 0);
        engine.putInt("threadLimit", 0);
        engine.putBoolean("parallelOn", false);
        engine.putBoolean("threadOn", false);
        assertNotNull(read(engine));
        engine.putInt("parallelLimit", 2048);
        engine.putInt("threadLimit", 512);
        assertNotNull(read(engine));
        engine.putInt("parallel", 2048);
        assertNull(read(engine));
        engine.putBoolean("parallelOn", true);
        engine.putBoolean("threadOn", true);
        engine.putInt("threads", 512);
        assertNotNull(read(engine));
        engine.putInt("threads", 513);
        assertNull(read(engine));
        engine.putInt("threads", 1);
        engine.putInt("parallel", 0);
        assertNull(read(engine));
        engine.putInt("parallel", 32);
        engine.putInt("threadLimit", 8);
        assertNotNull(read(engine));
        engine.putInt("threadLimit", 9);
        assertNull(read(engine));
        engine.putInt("threadLimit", 0);
        assertNull(read(engine));
        engine.putInt("threads", 0);
        assertNotNull(read(engine));
        engine.putLong("threadLimit", 8L);
        assertNull(read(engine));
    }

    @Test
    void anUnsampledControllerIsDifferentFromAnIdleController() {
        var data = new CompoundTag();
        data.putInt("owners", 2);
        data.putInt("sampled", 0);
        assertFalse(RecipeThreadHatchInfoProvider.hasSamples(data));
        for (String key : List.of("running", "waiting", "reserved", "parallel")) data.putLong(key, 0L);
        assertFalse(RecipeThreadHatchInfoProvider.hasSamples(data));
        data.putInt("sampled", 1);
        assertTrue(RecipeThreadHatchInfoProvider.hasSamples(data));
        data.putInt("sampled", 3);
        assertFalse(RecipeThreadHatchInfoProvider.hasSamples(data));
        data.remove("sampled");
        assertFalse(RecipeThreadHatchInfoProvider.hasSamples(data));
        data.putLong("parallel", 2048L);
        assertTrue(RecipeThreadHatchInfoProvider.hasSamples(data));
        data.remove("reserved");
        assertFalse(RecipeThreadHatchInfoProvider.hasSamples(data));
    }
}
