package com.dishanhai.gt_shanhai.common.machine.millennium;

import com.dishanhai.gt_shanhai.common.time.replay.ReplaySaveGuard;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import static com.dishanhai.gt_shanhai.common.machine.millennium.PulseLedger.*;
import static org.junit.jupiter.api.Assertions.*;

class PulseLedgerTest {
    private final UUID owner = UUID.randomUUID();
    private final UUID other = UUID.randomUUID();
    private final PulseMining work = new PulseMining();
    private PulseLedger ledger = new PulseLedger();

    private static PulseMining.Result mine(PulseMining work, int chart) {
        PulseMining.Result result = null;
        for (int i = 0; i < 84; i++) {
            int source = switch (work.cell()) {
                case 3 -> chart / 9;
                case 7 -> chart / 3 % 3;
                default -> chart % 3;
            };
            result = work.advance(work.quote(PulseMining.TRACE, 2, 4, Long.MAX_VALUE, Long.MAX_VALUE), source);
        }
        assertNotNull(result);
        assertEquals(chart, result.chart());
        assertEquals(15, result.coins());
        return result;
    }

    private void earn(int count, int chart) {
        for (int i = 0; i < count; i++) assertTrue(ledger.credit(owner, work, mine(work, chart)));
    }

    private void reload() {
        var state = ledger.save(new CompoundTag());
        ledger = load(state);
        assertTrue(ledger.valid());
        assertEquals(state, ledger.save(new CompoundTag()));
    }

    @Test
    void oldCursorsForgedReceiptsAndCrossOwnerReplaysCannotMint() {
        assertFalse(ledger.canMine(null, work));
        assertTrue(ledger.canMine(owner, work));
        var clone = PulseMining.load(work.save());
        var result = mine(work, 0);
        assertFalse(ledger.credit(owner, work, new PulseMining.Result(15, 0, 1)));
        assertFalse(ledger.credit(owner, clone, result));
        assertFalse(ledger.credit(null, work, result));
        assertFalse(ledger.isDirty());
        assertTrue(ledger.credit(owner, work, result));
        assertTrue(ledger.isDirty());
        assertFalse(ledger.credit(owner, work, result));
        reload();
        assertFalse(ledger.canMine(other, work));
        assertFalse(ledger.canMine(owner, clone));
        assertFalse(ledger.credit(owner, work, result));
        assertFalse(ledger.credit(other, work, result));
        var replayed = mine(clone, 26);
        assertFalse(ledger.credit(owner, clone, replayed));
        assertFalse(ledger.credit(other, clone, replayed));
        assertEquals(BigInteger.ZERO, ledger.account(other).balance());
        var next = PulseMining.load(work.save());
        assertTrue(ledger.canMine(owner, next));
        assertTrue(ledger.credit(owner, next, mine(next, 26)));
        assertFalse(ledger.canMine(owner, work));
        var second = new PulseMining();
        assertTrue(ledger.credit(owner, second, mine(second, 26)));
        var separate = new PulseMining();
        assertTrue(ledger.credit(other, separate, mine(separate, 2)));
        reload();
        assertEquals(BigInteger.valueOf(45), ledger.account(owner).balance());
        assertEquals(1 | (1 << 26), ledger.account(owner).charts());
        assertEquals(BigInteger.valueOf(15), ledger.account(other).balance());
        assertEquals(4, ledger.account(other).charts());
    }

    @Test
    void autoPurchasesSurviveReloadAndRequireAllSixteenAdmissionsBeforeRenewal() {
        earn(1, 0);
        assertFalse(ledger.purchase(owner, AUTO, -1, 0));
        earn(1, 1);
        assertTrue(ledger.purchase(owner, AUTO, -1, 0));
        assertEquals(BigInteger.valueOf(6), ledger.account(owner).balance());
        earn(2, 2);
        assertEquals(1, ledger.account(owner).revision());
        assertFalse(ledger.purchase(owner, AUTO, -1, 1));
        assertFalse(ledger.useAuto(other));
        for (int i = 0; i < 16; i++) {
            if (i == 8) reload();
            assertEquals(16 - i, ledger.account(owner).autoBatches());
            assertTrue(ledger.useAuto(owner));
        }
        assertFalse(ledger.useAuto(owner));
        reload();
        assertFalse(ledger.purchase(owner, AUTO, -1, 0));
        assertTrue(ledger.purchase(owner, AUTO, -1, 1));
        assertEquals(BigInteger.valueOf(12), ledger.account(owner).balance());
        assertEquals(16, ledger.account(owner).autoBatches());
    }

    @Test
    void renewalAfterReloadKeepsCompetingQuotesFromChargingTwice() {
        earn(6, 0); // Enough funds for both requests, even after the first 16 admissions.
        assertTrue(ledger.purchase(owner, AUTO, -1, 0));
        var manual = MillenniumTech.before("x").research("x").tune("c");
        long regular = manual.fuel("chaos"), tuned = manual.tune("g").fuel("chaos");
        for (int i = 1; i < AUTO_BATCHES; i++) assertTrue(ledger.useAuto(owner));
        reload();
        assertEquals(1, MillenniumStock.jobsLeft(2944, tuned, regular, ledger.account(owner).autoBatches()));
        assertTrue(ledger.useAuto(owner));
        assertEquals(0, MillenniumStock.jobsLeft(1472, tuned, regular, ledger.account(owner).autoBatches()));
        var quote = ledger.account(owner);
        assertTrue(ledger.purchase(owner, AUTO, -1, quote.revision()));
        assertFalse(ledger.purchase(owner, AUTO, -1, quote.revision()));
        assertEquals(1, MillenniumStock.jobsLeft(1472, tuned, regular, ledger.account(owner).autoBatches()));
        assertTrue(ledger.useAuto(owner));
        reload();
        assertEquals(quote.balance().subtract(BigInteger.valueOf(price(AUTO))), ledger.account(owner).balance());
        assertEquals(15, ledger.account(owner).autoBatches());
        assertEquals(0, ledger.account(other).autoBatches());
    }

    @Test
    void immutableUnlocksRequireRealCollectionsAndValidRevisions() {
        earn(1320, 26);
        assertFalse(ledger.purchase(owner, -1, -1, 0));
        assertFalse(ledger.purchase(owner, 5, -1, 0));
        assertFalse(ledger.purchase(owner, PROJECTION, 0, 0));
        assertFalse(ledger.purchase(owner, PROJECTION, 27, 0));
        assertFalse(ledger.purchase(owner, PROJECTION, -1, 0));
        assertFalse(ledger.purchase(owner, CORE, 0, 0));
        assertTrue(ledger.purchase(owner, PROJECTION, 26, 0));
        assertFalse(ledger.purchase(owner, PROJECTION, 26, 1));
        assertFalse(ledger.purchase(owner, GALLERY, -1, 1));
        earn(1, 0);
        assertFalse(ledger.purchase(owner, GALLERY, -1, 1));
        assertTrue(ledger.purchase(owner, PROJECTION, 0, 1));
        assertFalse(ledger.purchase(owner, SPECTRUM, -1, 1));
        int revision = 2;
        for (int product : List.of(SPECTRUM, CORE, GALLERY)) {
            assertTrue(ledger.purchase(owner, product, -1, revision++));
            reload();
            assertFalse(ledger.purchase(owner, product, -1, revision));
        }
        var account = ledger.account(owner);
        assertEquals(5, account.revision());
        assertEquals(BigInteger.valueOf(15), account.balance());
        assertEquals(1 | (1 << 26), account.projections());
        assertTrue(account.spectrum() && account.core() && account.gallery());
        assertEquals(0, ledger.account(other).projections());
    }

    @Test
    void allTwentySevenOrderedChartsFitInOneAccountAndSurviveCheckpoint() {
        for (int chart = 0; chart < CHARTS; chart++) earn(1, chart);
        reload();
        assertEquals((1 << 27) - 1, ledger.account(owner).charts());
        assertEquals(0, ledger.account(owner).projections());
    }

    @Test
    void replayAndIncompatibleDataNeverCreateAnEmptyWritableLedger() {
        earn(5, 1);
        assertTrue(ledger.purchase(owner, AUTO, -1, 0));
        var before = ledger.save(new CompoundTag());
        ReplaySaveGuard.beginReplay();
        try {
            assertFalse(ledger.canMine(owner, work));
            assertFalse(ledger.useAuto(owner));
            assertFalse(ledger.purchase(owner, AUTO, -1, 1));
            assertFalse(ledger.credit(owner, work, mine(work, 2)));
            assertEquals(before, ledger.save(new CompoundTag()));
        } finally {
            ReplaySaveGuard.reset();
        }
        for (var change : List.<Consumer<CompoundTag>>of(t -> t.putInt("Schema", 2),
                t -> t.remove("Settlements"), t -> row(t).putString("Balance", "-1"),
                t -> row(t).putString("Balance", "1".repeat(49)), t -> row(t).putString("Balance", "900"),
                t -> row(t).putInt("Charts", -1), t -> row(t).putInt("Projections", 1),
                t -> row(t).putInt("Auto", 17), t -> row(t).putByte("Core", (byte) -1),
                t -> row(t).putLong("Revision", 0), t -> t.getList("Accounts", Tag.TAG_COMPOUND).add(row(t).copy()),
                t -> t.getList("Settlements", Tag.TAG_COMPOUND).getCompound(0).putLong("Block", 0))) {
            var broken = before.copy();
            change.accept(broken);
            var invalid = load(broken);
            assertFalse(invalid.valid());
            assertFalse(invalid.canMine(owner, new PulseMining()));
            assertFalse(invalid.purchase(owner, AUTO, -1, 0));
            assertFalse(invalid.useAuto(owner));
            assertEquals(broken, invalid.save(new CompoundTag()));
        }
    }

    private static CompoundTag row(CompoundTag tag) {
        return tag.getList("Accounts", Tag.TAG_COMPOUND).getCompound(0);
    }
}
