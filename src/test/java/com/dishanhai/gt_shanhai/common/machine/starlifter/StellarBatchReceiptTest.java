package com.dishanhai.gt_shanhai.common.machine.starlifter;

import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.List;
import java.util.Map;

import static java.math.BigInteger.ONE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

class StellarBatchReceiptTest {
    @Test
    void previousSettlementSurvivesZeroAdmissionAndDoesNotInventMissingReceipts() {
        var settled = new StellarBatchReceipt(StellarHarvestRecipe.ID, 1, 2800,
                new BigInteger("1409286144000"), Map.of(), Map.of()).save();
        var summary = new CompoundTag();
        StellarBatchReceipt.writeParallelTelemetry(summary, 0, settled);
        assertEquals(0, summary.getLong("parallel"));
        assertEquals(1, summary.getLong("lastSettledParallel"));

        StellarBatchReceipt.writeParallelTelemetry(summary, 2, new CompoundTag());
        assertEquals(2, summary.getLong("parallel"));
        assertFalse(summary.contains("lastSettledParallel"));
        for (var key : List.of("Recipe", "Duration", "Parallel")) {
            var incomplete = settled.copy();
            incomplete.remove(key);
            StellarBatchReceipt.writeParallelTelemetry(summary, 0, incomplete);
            assertFalse(summary.contains("lastSettledParallel"), key);
        }
    }

    @Test
    void recordsActualParallelAndExactCommittedQuantities() {
        var water = AEFluidKey.of(Fluids.WATER);
        var coal = AEItemKey.of(Items.COAL);
        var oneOutput = BigInteger.valueOf(16_777_216);
        var oneInput = BigInteger.valueOf(992_000);
        var oneEnergy = BigInteger.valueOf(503_316_480L).multiply(BigInteger.valueOf(2800));
        var job = new StellarBatchLedger.Recipe<AEKey>(Map.of(water, oneInput), Map.of(coal, oneOutput),
                oneEnergy, ONE, ONE);
        long available = 2_621_440L;
        var count = BigInteger.valueOf(available);
        var input = oneInput.multiply(count);
        var energy = oneEnergy.multiply(count);
        var ledger = new StellarBatchLedger<AEKey>(Map.of(water, input), Map.of(), energy, 0);
        var capacity = oneOutput.multiply(count).multiply(BigInteger.TWO);
        var reserveDebit = BigInteger.valueOf(2_883_584L);
        var targets = List.of(new StellarBatchLedger.Target(new StellarReserve(reserveDebit.multiply(BigInteger.TEN)), 1));
        var result = ledger.execute(1, job, available * 2, capacity, targets, new StellarResearchLedger());
        var receipt = StellarBatchReceipt.settled(StellarHarvestRecipe.ID, job, 2800, result.parallel());

        assertEquals(available, receipt.parallel());
        assertEquals(reserveDebit, result.extracted());
        assertEquals(Map.of(water, input), receipt.inputs());
        assertEquals(new BigInteger("43980465111040"), receipt.outputs().get(coal));
        assertEquals(ledger.outputs(), receipt.outputs());
        assertEquals(energy.subtract(ledger.energy()), receipt.energy());
        var wide = StellarBatchReceipt.settled(StellarHarvestRecipe.ID, job, 2800, Long.MAX_VALUE);
        var payload = wide.save();
        assertEquals("154742504910672534345613312",
                payload.getList("Outputs", Tag.TAG_COMPOUND).getCompound(0).getString("Amount"));
        assertNull(StellarBatchReceipt.read(new CompoundTag()));
    }
}
