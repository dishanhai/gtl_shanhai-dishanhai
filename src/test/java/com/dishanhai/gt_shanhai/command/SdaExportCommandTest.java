package com.dishanhai.gt_shanhai.command;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

class SdaExportCommandTest {

    @Test
    void singleExportReportsOnlyTheActualResult() {
        var uuid = UUID.randomUUID();
        var source = new RecordingSource();
        assertEquals(0, DShanhaiCommands.exportHeldSda(source, uuid, stock(), (id, amounts) -> false));
        assertNull(source.success);
        assertMessage(source.failure, "export_failed", uuid.toString());

        source = new RecordingSource();
        assertEquals(1, DShanhaiCommands.exportHeldSda(source, uuid, stock(), (id, amounts) -> true));
        assertNull(source.failure);
        assertMessage(source.success, "exported", uuid.toString(), 1);

        source = new RecordingSource();
        assertEquals(0, DShanhaiCommands.exportHeldSda(source, uuid, Map.of(), (id, amounts) -> fail("empty export tried to write")));
        assertNull(source.success);
        assertMessage(source.failure, "empty", uuid.toString());
    }

    @Test
    void batchReportsFailuresAndEmptiesAndContinuesWriting() {
        for (String scope : List.of("quests", "shop", "all")) {
            var first = UUID.randomUUID();
            var empty = UUID.randomUUID();
            var last = UUID.randomUUID();
            var writes = new ArrayList<UUID>();
            var source = new RecordingSource();
            assertEquals(1, DShanhaiCommands.exportSdaBatch(source, scope, List.of(first, empty, last),
                    id -> id.equals(empty) ? Map.of() : stock(), (id, amounts) -> {
                        writes.add(id);
                        return id.equals(last);
                    }));
            assertEquals(List.of(first, last), writes);
            assertNull(source.success);
            assertBatch(source.failure, scope, 3, 1, 1, 1);
        }
    }

    @Test
    void batchHasZeroCommandResultWhenEveryWriteFails() {
        var source = new RecordingSource();
        assertEquals(0, DShanhaiCommands.exportSdaBatch(source, "all", List.of(UUID.randomUUID(), UUID.randomUUID()),
                id -> stock(), (id, amounts) -> false));
        assertNull(source.success);
        assertBatch(source.failure, "all", 2, 0, 0, 2);
        assertEquals("Full SDA export processed 2 entries. Exported 0, skipped 0 empty entries, and failed to export 2.",
                source.failure.getString());
    }

    @Test
    void batchUsesSuccessChannelWhenAllWritesSucceed() {
        var source = new RecordingSource();
        assertEquals(1, DShanhaiCommands.exportSdaBatch(source, "all", List.of(UUID.randomUUID()),
                id -> stock(), (id, amounts) -> true));
        assertNull(source.failure);
        assertBatch(source.success, "all", 1, 1, 0, 0);
    }

    private static Map<AEKey, BigInteger> stock() {
        return Map.of(AEItemKey.of(Items.DIAMOND), BigInteger.ONE);
    }

    private static void assertMessage(Component message, String key, Object... args) {
        assertNotNull(message);
        var contents = assertInstanceOf(TranslatableContents.class, message.getContents());
        assertEquals("gt_shanhai.command.sda." + key, contents.getKey());
        assertArrayEquals(args, contents.getArgs());
    }

    private static void assertBatch(Component message, String scope, int total, int exported, int empty, int failed) {
        assertNotNull(message);
        var contents = assertInstanceOf(TranslatableContents.class, message.getContents());
        assertEquals("gt_shanhai.command.sda.batch", contents.getKey());
        var args = contents.getArgs();
        assertMessage(assertInstanceOf(Component.class, args[0]), "scope." + scope);
        assertArrayEquals(new Object[]{total, exported, empty, failed}, java.util.Arrays.copyOfRange(args, 1, args.length));
    }

    private static class RecordingSource extends CommandSourceStack {
        Component success;
        Component failure;

        RecordingSource() {
            super(CommandSource.NULL, Vec3.ZERO, Vec2.ZERO, null, 2, "test", Component.empty(), null, null);
        }

        @Override
        public void sendSuccess(Supplier<Component> message, boolean broadcastToAdmins) {
            success = message.get();
        }

        @Override
        public void sendFailure(Component message) {
            failure = message;
        }
    }
}
