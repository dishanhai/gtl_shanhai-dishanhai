package com.dishanhai.gt_shanhai.common.machine.asteria;

import com.dishanhai.gt_shanhai.common.machine.ParallelPowerBudget;
import com.gregtechceu.gtceu.api.GTValues;
import com.google.gson.JsonParser;
import net.minecraft.nbt.CompoundTag;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AsteriaResearchTest {
    private static int buy(int mask, int batches, int node) {
        assertTrue(AsteriaResearch.available(mask, batches, node));
        return mask | (1 << node);
    }

    @Test void legacyCountersFundLocalBranchesWithoutInventingNewBatches() {
        assertEquals(156, AsteriaResearch.points(156, 0));
        assertEquals(16, AsteriaResearch.capacity(AsteriaParallel.base(156,1),0,1));
        int mask = 0;
        assertFalse(AsteriaResearch.available(mask, 156, 4));
        mask = buy(mask, 156, 0);
        assertFalse(AsteriaResearch.available(mask, 156, 0));
        assertEquals(32, AsteriaResearch.capacity(16, mask, 0));
        assertEquals(16, AsteriaResearch.capacity(16, mask, 1));
        for (int i : new int[]{2,1,3,4}) mask = buy(mask,156,i);
        assertEquals(0, AsteriaResearch.points(156,mask));
        assertFalse(AsteriaResearch.available(mask,383,5));
        for (int mode : new int[]{0,1}) assertEquals(256, AsteriaResearch.capacity(16,mask,mode));
        int finalMask = buy(mask,384,5);
        for (int mode : new int[]{0,1}) assertEquals(1024, AsteriaResearch.capacity(16,finalMask,mode));
        assertEquals(0, AsteriaResearch.points(384,finalMask));
    }

    @Test void savedProgressRoundTripsWithoutRecreditingAnotherControllerOrMalformedFutureData() {
        var legacy = new net.minecraft.nbt.CompoundTag();
        assertEquals(0,AsteriaResearch.load(legacy));
        var first = new net.minecraft.nbt.CompoundTag();
        AsteriaResearch.save(first,31);
        assertEquals(0,AsteriaResearch.points(156,AsteriaResearch.load(first.copy())));
        assertEquals(156,AsteriaResearch.points(156,AsteriaResearch.load(legacy)));
        var malformed = new net.minecraft.nbt.CompoundTag();
        malformed.putString("AsteriaResearch","31");
        assertEquals(-1,AsteriaResearch.points(156,AsteriaResearch.load(malformed)));
        AsteriaResearch.save(first,0x4000);
        assertEquals(0x4000,AsteriaResearch.load(first.copy()));
        assertFalse(AsteriaResearch.available(AsteriaResearch.load(first),156,0));
    }

    @Test void opaqueResearchSurvivesResavesWithoutUnlockingOrSharingMutableTags() {
        String key = "AsteriaResearch";
        var state = new AsteriaResearch.State();
        var numeric = new CompoundTag();
        numeric.putLong(key, 31L);
        var text = new CompoundTag();
        text.putString(key, "31");
        var nested = new CompoundTag();
        nested.putInt("future", 31);
        var compound = new CompoundTag();
        compound.put(key, nested);
        for (var source : new CompoundTag[]{numeric, text, compound}) {
            var expected = source.copy();
            state.load(source);
            source.getCompound(key).putInt("future", 99);
            assertEquals(-1, state.mask());
            assertFalse(state.unlock(Long.MAX_VALUE, 0));
            var first = new CompoundTag();
            state.save(first);
            assertEquals(expected, first);
            first.getCompound(key).putInt("future", 100);
            var second = new CompoundTag();
            state.save(second);
            assertEquals(expected, second);
        }

        var future = new CompoundTag();
        future.putInt(key, 0x4000);
        state.load(future);
        assertFalse(state.unlock(Long.MAX_VALUE, 0));
        var saved = new CompoundTag();
        state.save(saved);
        assertEquals(future, saved);
        state.load(compound);
        state.load(new CompoundTag());
        assertEquals(0, state.mask());
        assertFalse(state.unlock(11, 0));
        assertTrue(state.unlock(12, 0));
        assertFalse(state.unlock(24, 0));
        state.save(saved);
        assertEquals(1, saved.getInt(key));
        state.load(saved);
        assertEquals(0, AsteriaResearch.points(12, state.mask()));
    }

    @Test void actualAdmissionStillFitsInputsPowerAndOutputsThenChargesOnlyExternalBoost() {
        long base = AsteriaResearch.capacity(AsteriaParallel.base(156,1),31,1);
        long capacity = AsteriaParallel.capacity(base,0);
        var recipe = "gtceu:miner_module/space_ore_1_252";
        var fit = AsteriaBatches.evaluate(recipe,AsteriaPlan.AUTO,capacity,512,Long.MAX_VALUE,Long.MAX_VALUE,
            capacity,capacity,capacity);
        assertEquals(256,fit.fit());
        assertEquals(0,AsteriaParallel.cost(base,fit.fit()));
        assertEquals(16,AsteriaBatches.evaluate(recipe,AsteriaPlan.AUTO,capacity,16,Long.MAX_VALUE,Long.MAX_VALUE,
            16,16,16).fit());
        assertEquals(39,AsteriaBatches.evaluate(recipe,AsteriaPlan.AUTO,capacity,512,Long.MAX_VALUE,Long.MAX_VALUE,
            capacity,39,39).fit());
        assertEquals(7,AsteriaBatches.evaluate(recipe,AsteriaPlan.AUTO,capacity,512,Long.MAX_VALUE,Long.MAX_VALUE,
            capacity,39,7).fit());
        long withOptics=AsteriaParallel.capacity(base,64);
        assertEquals(512,withOptics);
        assertEquals(64,AsteriaParallel.cost(base,withOptics));
        assertEquals(base,AsteriaParallel.capacity(base,63));
    }

    @Test void fourOrdinaryUevHatchesRunThirtyTwoLanesInThePackagedGoldSilverRecipe() throws Exception {
        var recipe = JsonParser.parseString(Files.readString(Path.of(
                "src/main/resources/data/gt_shanhai/recipes/asteria_mining/auriferous_asteroid.json"))).getAsJsonObject();
        long eut = recipe.getAsJsonObject("tickInputs").getAsJsonArray("eu").get(0).getAsJsonObject().get("content").getAsLong();
        var items = recipe.getAsJsonObject("inputs").getAsJsonArray("item").get(0).getAsJsonObject().getAsJsonObject("content");
        var fluid = recipe.getAsJsonObject("inputs").getAsJsonArray("fluid").get(0).getAsJsonObject().getAsJsonObject("content");
        var output = recipe.getAsJsonObject("outputs").getAsJsonArray("item");
        long gold = output.get(0).getAsJsonObject().getAsJsonObject("content").get("count").getAsLong();
        long silver = output.get(1).getAsJsonObject().getAsJsonObject("content").get("count").getAsLong();
        assertEquals("gtceu:titanium_drill_head",items.get("item").getAsString());
        assertEquals("gtceu:lubricant",fluid.getAsJsonArray("value").get(0).getAsJsonObject().get("fluid").getAsString());
        assertEquals(320,recipe.get("duration").getAsInt());
        long hatches = 0;
        for (int i=0;i<4;i++) hatches = ParallelPowerBudget.accumulate(hatches,ParallelPowerBudget.HatchKind.BUFFERED,GTValues.V[GTValues.UEV],2);
        assertEquals(67_108_864,hatches);
        long power = hatches / eut;
        assertEquals(32,power);
        long inputs = Math.min(32,32_000 / fluid.get("amount").getAsLong());
        for (int emptySlots : new int[]{40,20}) {
            long cap = AsteriaResearch.capacity(AsteriaParallel.base(156,1),buy(0,156,0),0);
            long limit = Math.min(cap,power);
            long outputFit = AsteriaParallel.fit(Math.min(limit,inputs), lanes ->
                    (lanes*gold+63)/64 + (lanes*silver+63)/64 <= emptySlots);
            var admission = AsteriaBatches.evaluate("gt_shanhai:asteria_mining/auriferous_asteroid",
                    AsteriaPlan.AUTO,cap,power,Long.MAX_VALUE,Long.MAX_VALUE,limit,inputs,outputFit);
            long fit = admission.fit();
            assertEquals(emptySlots==40?32:16,fit);
            assertEquals(0,AsteriaParallel.cost(cap,fit));
            if (emptySlots==40) { assertEquals(1_536,gold*fit); assertEquals(1_024,silver*fit); }
        }
    }

    @Test void lateSupplySaturatesInsteadOfWrappingAndChecksOnlyLogarithmicallyManyCandidates() {
        assertEquals(Long.MAX_VALUE,AsteriaParallel.capacity(1024,Long.MAX_VALUE));
        assertEquals(288_230_376_151_711_744L,AsteriaParallel.cost(1024,Long.MAX_VALUE));
        int[] calls = {0};
        assertEquals(137,AsteriaParallel.fit(Long.MAX_VALUE,n->{calls[0]++;return n<=137;}));
        assertTrue(calls[0]<=64);
    }

    @Test void postPipelineBranchesConvergeWithoutChangingLegacyNodeBits() {
        int mask = 63;
        assertEquals(0, AsteriaResearch.points(384, mask));
        assertFalse(AsteriaResearch.available(mask, 623, 6));
        mask = buy(mask, 1344, 6);
        mask = buy(mask, 1344, 7);
        assertTrue(AsteriaResearch.available(mask, 1344, 8));
        mask = buy(mask, 1344, 8);
        assertEquals(0, AsteriaResearch.points(1344, mask));
        assertEquals(4096, AsteriaResearch.capacity(16, mask, 0));
        assertEquals(4096, AsteriaResearch.capacity(16, mask, 1));
    }

    @Test void unrecognizedOrMissingParentsAreNotFreeResearchAndSaturationCannotWrap() {
        for (int mask : new int[]{-1,64,1<<2,1<<4,1<<5}) {
            assertFalse(AsteriaResearch.coherent(mask));
            assertEquals(-1,AsteriaResearch.points(Long.MAX_VALUE,mask));
            assertFalse(AsteriaResearch.available(mask,Long.MAX_VALUE,0));
        }
        assertEquals(-1,AsteriaResearch.points(11,1));
        assertFalse(AsteriaResearch.available(0,11,0));
        assertFalse(AsteriaResearch.available(0,Long.MAX_VALUE,-1));
        assertFalse(AsteriaResearch.available(0,Long.MAX_VALUE,6));
        assertEquals(Long.MAX_VALUE,AsteriaResearch.capacity(Long.MAX_VALUE,63,0));
        assertEquals(Long.MAX_VALUE - 384,AsteriaResearch.points(Long.MAX_VALUE,63));
    }
}
