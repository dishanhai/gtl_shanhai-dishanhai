package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftExchange.Flow;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftStatus.Receipt;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftStatus.ReceiptState;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.UUID;

import static com.dishanhai.gt_shanhai.common.machine.heliolift.LiftSupply.*;
import static org.junit.jupiter.api.Assertions.*;

/** Frozen v1 wire types, ordinals, STANDARD layout and charges, independent of the live writers. */
class HelioliftLegacySaveTest {
    private static final UUID PROJECT = new UUID(0, 3);
    private static final UUID OWNER = new UUID(0, 4);

    @BeforeAll static void detectVersion() { SharedConstants.tryDetectVersion(); }

    private static CompoundTag registry() throws CommandSyntaxException {
        // First project completed one job and retired another after 7 ticks. The replacement
        // installed one slot, shipped a mixed partial batch and reached tick 239 of job 2.
        var registry = TagParser.parseTag("""
                {Version:1,World:[I;0,0,0,1],Enabled:1b,SingleStars:[{
                  System:"sol",Star:"sun",Spectrum:"G",Issued:43200,External:"",Revision:15L,
                  Completed:1,Discarded:1,VoidCredit:58L,LastGeneration:1L,LastProject:[I;0,0,0,2],
                  History:{Count:1L,Ticks:247L,LostTicks:7L,Computation:0L,
                           Builds:[L;0L,0L,1L,0L,0L,0L,0L,0L],Ranks:[L;247L]},
                  Station:{
                    Project:[I;0,0,0,3],Owner:[I;0,0,0,4],Generation:8L,Connection:8L,
                    Export:1b,Refund:0b,Dimension:"minecraft:overworld",Center:120L,Anchor:60L,
                    Layout:"3ca8b811f3df16cbfb7a2bf0cb36d83302d306b5d83d4adfb99dc3ffd6251b5b",
                    Account:{
                      Mode:"RUN",Control:[L;43198L,1L,1L,607440076800L,100000L,2L,0L,1L],
                      Received:[L;29130L,4194720L,5958L,1971L,4L,2L,16L,32L,17L,0L,0L,0L,2410L,608700989440L],
                      Returned:[L;0L,0L,0L,0L,0L,0L,0L,0L,0L,0L,0L,0L,5L,0L],
                      Delivered:[L;64L,17L,16L],Slots:[I;239,0,0,0,0,0],JobNumbers:[I;2,0,0,0,0,0],
                      Paid:[L;479L],Finished:[I;1],Abandoned:[I;0],Sunk:[L;0L]
                    },
                    Exchange:{
                      Last:{Project:[I;0,0,0,3],Connection:8L,Number:4002L,Flow:"SUPPLY",Key:12,Quantity:10L},
                      Accepted:10L,Conflict:0b
                    }
                  }
                }]}
                """);
        // v1 archived BigIntegers use signed byte arrays, including a single byte for zero.
        var history = star(registry).getCompound("History");
        String[] fields = {"Construction", "TITANIUM", "POLYETHYLENE", "COPPER", "GLASS", "SENSOR", "FIELD",
                "PUMP", "PIPE", "PLATINUM", "MONAZITE", "BASTNASITE", "SCHEELITE", "WATER", "EU"};
        long[] amounts = {607_440_076_800L, 29_130, 4_194_720, 5_958, 1_971, 4, 2,
                16, 32, 17, 0, 0, 0, 1_235, 608_087_572_480L};
        for (int i = 0; i < fields.length; i++) {
            history.putByteArray(fields[i], BigInteger.valueOf(amounts[i]).toByteArray());
        }
        return registry;
    }

    private static CompoundTag star(CompoundTag registry) {
        return registry.getList("SingleStars", Tag.TAG_COMPOUND).getCompound(0);
    }

    private static CompoundTag writeCheckpoint(Path directory, CompoundTag registry, boolean open) throws Exception {
        var root = TagParser.parseTag("{DataVersion:3465,data:{Sequence:100001L}}");
        var data = root.getCompound("data");
        data.put("Registry", registry);
        var file = directory.resolve("gt_shanhai_heliolift.dat");
        NbtIo.writeCompressed(root, file.toFile());
        var hash = MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file));
        var wal = open ? ByteBuffer.allocate(40).put(hash).putLong(0x484c4c314f50454eL).array() : hash;
        Files.write(directory.resolve("gt_shanhai_heliolift.wal"), wal);
        return data;
    }

    @Test void sealedV1RestoresExactBalancesAndContinuesWithoutOptingIntoIndustry(@TempDir Path dir) throws Exception {
        var registry = registry();
        var data = writeCheckpoint(dir, registry, false);
        try (var store = HelioliftStore.open(dir)) {
            assertEquals(data, store.save(new CompoundTag()));
            var star = store.ledger.project(PROJECT);
            var s = star.station;
            var a = s.account;
            assertEquals(OWNER, s.owner);
            assertEquals(2, star.done());
            assertEquals(1, star.lost());
            assertEquals(58L, star.voided());
            assertEquals(43_196, star.free());
            assertEquals(7L, star.history.getLostTicks());
            assertEquals(BigInteger.valueOf(608_087_572_480L), star.history.spent(EU));
            assertEquals(239, a.progress(0));
            assertEquals(2, a.jobNumber(0));
            assertEquals(58, a.getCredit());
            assertEquals(64L, a.exported(LiftProduct.IRON));
            assertEquals(17L, a.exported(LiftProduct.NICKEL));
            assertEquals(31L, a.pending(LiftProduct.NICKEL));
            assertEquals(2_410L, a.imported(WATER));
            assertEquals(5L, a.refunded(WATER));
            assertEquals(10L, a.balance(WATER));
            assertEquals(5_242_880L, a.balance(EU));
            assertEquals(new Receipt(4_002, "SUPPLY", "gtceu:distilled_water", 10, 10L, ReceiptState.CONFIRMED),
                    s.exchange.receipt(8));

            store.finish(s, new HelioliftExchange.Ticket(PROJECT, 8, 4_002, Flow.SUPPLY, 12, 10), 10);
            assertEquals(0L, HelioliftWork.advance(store, s, 100_000, 63, null));
            assertFalse(store.inSession());
            assertFalse(store.isDirty());
            assertEquals(data, store.save(new CompoundTag()));

            assertEquals(2_621_440L, HelioliftWork.advance(store, s, store.sequence() + 1, 63, null));
            assertEquals(2, a.getDone());
            assertEquals(0, a.getActive());
            assertEquals(43_196, star.free());
            assertEquals(64L, a.pending(LiftProduct.IRON));
            assertEquals(79L, a.pending(LiftProduct.NICKEL));
            assertEquals(16L, a.pending(LiftProduct.COPPER));
            assertEquals(2_621_440L, HelioliftWork.advance(store, s, store.sequence() + 1, 63, null));
            store.checkpoint();
            store.seal();
        }
        try (var store = HelioliftStore.open(dir)) {
            var star = store.ledger.project(PROJECT);
            var a = star.station.account;
            assertEquals(3, a.jobNumber(0));
            assertEquals(1, a.progress(0));
            assertEquals(43_195, star.free());
            assertEquals(57, a.getCredit());
            assertEquals(0L, a.balance(WATER));
            assertEquals(0L, a.balance(EU));
            assertEquals(17L, a.spent(PLATINUM));
            assertEquals(79L, a.pending(LiftProduct.NICKEL));
            assertEquals(star(registry).getCompound("History"), star.history.save());
        }
    }

    @Test void partiallyImportedUpgradeKeepsOriginalSupplyOrdinalsAndExactRemainder() throws Exception {
        var registry = registry();
        var station = star(registry).getCompound("Station");
        station.put("Account", TagParser.parseTag("""
                {Mode:"UPGRADE",Control:[L;43198L,1L,6L,0L,0L,0L,0L,0L],
                 Received:[L;23L,0L,0L,0L,0L,0L,0L,0L,0L,0L,0L,0L,0L,0L],
                 Returned:[L;0L,0L,0L,0L,0L,0L,0L,0L,0L,0L,0L,0L,0L,0L],
                 Delivered:[L;0L,0L,0L],Slots:[I;0,0,0,0,0,0],JobNumbers:[I;0,0,0,0,0,0],
                 Paid:[L;0L],Finished:[I;0],Abandoned:[I;0],Sunk:[L;0L]}
                """));
        station.put("Exchange", TagParser.parseTag("""
                {Last:{Project:[I;0,0,0,3],Connection:8L,Number:1L,Flow:"SUPPLY",Key:0,Quantity:64L},
                 Accepted:23L,Conflict:0b}
                """));
        var ledger = HelioliftLedger.load(registry.copy());
        assertEquals(registry, ledger.save());
        var s = ledger.project(PROJECT).station;
        assertEquals(HelioliftAccount.Mode.UPGRADE, s.account.getMode());
        assertEquals(23L, s.account.balance(TITANIUM));
        assertEquals(29_107L, s.account.room(TITANIUM));
        assertTrue(s.exchange.finish(s, new HelioliftExchange.Ticket(PROJECT, 8, 1, Flow.SUPPLY, 0, 64), 23));
        assertEquals(registry, ledger.save());
        var next = s.exchange.begin(s, Flow.SUPPLY, 0, 64);
        assertEquals(2, next.number());
        assertTrue(s.exchange.finish(s, next, 64));
        assertEquals(87L, s.account.balance(TITANIUM));
    }

    @Test void outstandingExportStaysFencedAndUnsealedCheckpointCannotResume(@TempDir Path dir) throws Exception {
        var registry = registry();
        star(registry).getCompound("Station").getCompound("Exchange").put("Pending", TagParser.parseTag("""
                {Project:[I;0,0,0,3],Connection:8L,Number:4003L,Flow:"PRODUCT",Key:1,Quantity:31L}
                """));
        // A live v1 writer could checkpoint but could never seal while waiting for the endpoint.
        writeCheckpoint(dir, registry, true);
        assertThrows(IOException.class, () -> HelioliftStore.open(dir));
        var ledger = HelioliftLedger.load(registry.copy());
        assertEquals(registry, ledger.save());
        var star = ledger.project(PROJECT);
        var s = star.station;
        assertTrue(s.exchange.busy());
        assertEquals(new Receipt(4_003, "PRODUCT", "gtceu:raw_nickel", 31, null, ReceiptState.PENDING),
                s.exchange.receipt(8));
        assertEquals(31L, s.exchange.inFlight(LiftProduct.NICKEL));
        assertFalse(ledger.control(star, OWNER, 15, HelioliftLedger.Control.PAUSE, 0));
        assertThrows(IllegalStateException.class, () -> s.exchange.begin(s, Flow.PRODUCT, 1, 31));
        var old = new HelioliftExchange.Ticket(PROJECT, 8, 4_003, Flow.PRODUCT, 1, 31);
        assertTrue(s.exchange.finish(s, old, 11));
        assertTrue(s.exchange.finish(s, old, 11));
        assertFalse(s.exchange.busy());
        assertEquals(28L, s.account.exported(LiftProduct.NICKEL));
        assertEquals(20L, s.account.pending(LiftProduct.NICKEL));
    }
}
