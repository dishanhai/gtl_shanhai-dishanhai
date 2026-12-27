package com.dishanhai.gt_shanhai.network;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftMachineState.Target;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftMachineStateTest;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.Action;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.Reply;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.View;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Group;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Order;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Plan;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Policy;
import com.dishanhai.gt_shanhai.network.HelioliftPlanNetwork.Request;
import io.netty.buffer.Unpooled;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static com.dishanhai.gt_shanhai.network.HelioliftPlanCodec.*;
import static org.junit.jupiter.api.Assertions.*;

class HelioliftPlanNetworkTest {
    private static final BlockPos ANCHOR = new BlockPos(115, -16, -349);
    private static final long ID = 9007199254740993L;
    private static final Target SITE = new Target(UUID.randomUUID(), UUID.randomUUID(), 5,
            ResourceLocation.fromNamespaceAndPath("minecraft", "overworld"), ANCHOR);

    @BeforeAll static void version() { SharedConstants.tryDetectVersion(); }

    private static Plan largest() {
        return new Plan("编".repeat(24), IntStream.range(0, 96).mapToObj(i -> new Order(
                "refractory_metals", List.of(new Group(i / 8 + 1, 1 << (i % 8))),
                Policy.PRIORITY, 0, Long.MAX_VALUE)).toList());
    }

    @Test void acceptsOnlyTheIndependentPlanChannelVersion() {
        assertFalse(HelioliftPlanNetwork.negotiated(null));
        assertFalse(HelioliftPlanNetwork.negotiated(Map.of(HelioliftStatusNetwork.ID, "1")));
        for (String version : List.of("0", "1", "01", "2", "ABSENT"))
            assertEquals("1".equals(version), HelioliftPlanNetwork.negotiated(Map.of(HelioliftPlanNetwork.ID, version)));
    }

    @Test void machineRequiresBothMatchingCapabilities() {
        var legacy = HelioliftPlanNetwork.ID;
        var machine = HelioliftPlanNetwork.MACHINE;
        assertFalse(HelioliftPlanNetwork.machineNegotiated(null));
        assertFalse(HelioliftPlanNetwork.machineNegotiated(Map.of(legacy, "1")));
        assertFalse(HelioliftPlanNetwork.machineNegotiated(Map.of(machine, "1")));
        for (String version : List.of("0", "1", "2", "ABSENT", "01")) {
            assertEquals("1".equals(version), HelioliftPlanNetwork.machineNegotiated(Map.of(legacy, "1", machine, version)));
            assertEquals("1".equals(version), HelioliftPlanNetwork.machineNegotiated(Map.of(legacy, version, machine, "1")));
        }
    }

    @Test void extendedWritesIncludeTheVerifiedTargetEvenForOriginalActions() {
        for (var action : Action.values()) {
            boolean read = action == Action.VIEW;
            int value = switch (action) {
                case CAP, UPGRADE -> 96;
                case SAVE, SELECT -> 7;
                default -> -1;
            };
            var request = new Request(ID, ANCHOR, read ? -1 : Long.MAX_VALUE, action, value,
                    action == Action.SAVE ? largest() : null, read ? null : SITE);
            if (!read) assertThrows(IllegalArgumentException.class, () -> encode(request));
            var data = encode(request, true);
            try {
                assertTrue(header(data, COMMAND, true));
                assertFalse(header(data, COMMAND));
                assertThrows(IllegalArgumentException.class, () -> decodeRequest(new FriendlyByteBuf(data.duplicate())));
                var shortFrame = new FriendlyByteBuf(data.slice(0, data.readableBytes() - 1));
                assertThrows(RuntimeException.class, () -> decodeRequest(shortFrame, true));
                assertEquals(request, decodeRequest(data, true));
                assertFalse(data.isReadable());
            } finally {
                data.release();
            }
        }
    }

    @Test void settingShapeAndIdentityAreCheckedBeforeSending() {
        for (var action : Action.values()) {
            if (!action.extended()) continue;
            for (int value : List.of(-2, -1, 0, 1, 8, 96, 97, Integer.MAX_VALUE)) {
                boolean valid = switch (action) {
                    case CAP -> value >= 0 && value <= 96;
                    case UPGRADE -> value > 0 && value <= 96;
                    default -> value == -1;
                };
                assertThrows(IllegalArgumentException.class, () -> new Request(ID, ANCHOR, 0, action, value, null));
                assertThrows(IllegalArgumentException.class, () -> new Request(ID, ANCHOR, 0, action, value, largest(), SITE));
                if (valid) assertDoesNotThrow(() -> new Request(ID, ANCHOR, 0, action, value, null, SITE));
                else assertThrows(IllegalArgumentException.class, () -> new Request(ID, ANCHOR, 0, action, value, null, SITE));
            }
        }
        assertThrows(IllegalArgumentException.class, () -> new Request(ID, ANCHOR, -1, Action.VIEW, -1, null, SITE));
        assertThrows(IllegalArgumentException.class, () -> new Request(ID, ANCHOR.east(), 0, Action.PAUSE, -1, null, SITE));
        assertThrows(IllegalArgumentException.class, () -> encode(new Request(ID, ANCHOR, 0, Action.RUN, -1, null), true));
        var forged = encode(new Request(ID, ANCHOR, 3, Action.CAP, 2, null, SITE), true);
        try {
            forged.setLong(forged.writerIndex() - 8, ANCHOR.west().asLong());
            assertThrows(IllegalArgumentException.class, () -> decodeRequest(forged, true));
        } finally {
            forged.release();
        }
    }

    @Test void classicReceiptsArePrivateAndUncertainWritesAreNeverReportedAsAccepted() {
        var view = HelioliftMachineStateTest.classic(SITE, 5, ID, 42, ID);
        for (var reply : List.of(new Reply(true, view), new Reply(false, view), new Reply(false, null),
                new Reply(false, null, true))) {
            var data = encode(ID, reply, true);
            try {
                if (reply.view() != null || reply.uncertain())
                    assertThrows(IllegalArgumentException.class, () -> encode(ID, reply));
                assertFalse(header(data, RESULT));
                assertTrue(header(data, RESULT, true));
                if (reply.view() == null) assertEquals(13, data.readableBytes());
                assertThrows(IllegalArgumentException.class, () -> decodeReply(new FriendlyByteBuf(data.duplicate()), ID + 1, true));
                for (int size = 0; size < data.readableBytes(); size += 7) {
                    var partial = new FriendlyByteBuf(data.slice(0, size));
                    assertThrows(RuntimeException.class, () -> decodeReply(partial, ID, true));
                }
                assertEquals(reply, decodeReply(new FriendlyByteBuf(data.duplicate()), ID, true));
                data.writeByte(0);
                assertThrows(IllegalArgumentException.class, () -> decodeReply(data, ID, true));
            } finally {
                data.release();
            }
        }
        assertThrows(IllegalArgumentException.class, () -> new Reply(true, view, true));
        assertThrows(IllegalArgumentException.class, () -> new Reply(false, view, true));
        assertThrows(IllegalArgumentException.class, () -> new Reply(true, null));
    }

    @Test void eachLegacyActionCarriesOnlyItsOwnArguments() {
        for (var action : Action.values()) {
            if (action.extended()) continue;
            int slot = action == Action.SELECT || action == Action.SAVE ? 7 : -1;
            var command = new Request(ID, ANCHOR, action == Action.VIEW ? -1 : Long.MAX_VALUE,
                    action, slot, action == Action.SAVE ? largest() : null);
            var packet = encode(command);
            try {
                assertTrue(packet.readableBytes() < 32767);
                assertTrue(header(packet, COMMAND));
                assertFalse(header(packet, RESULT));
                assertEquals(command, decodeRequest(packet));
                assertFalse(packet.isReadable());
            } finally {
                packet.release();
            }
        }
        assertThrows(IllegalArgumentException.class, () -> new Request(0, ANCHOR, -1, Action.VIEW, -1, null));
        assertThrows(IllegalArgumentException.class, () -> new Request(ID, ANCHOR, -1, Action.RUN, -1, null));
        assertThrows(IllegalArgumentException.class, () -> new Request(ID, ANCHOR, 1, Action.SAVE, 0, null));
        assertThrows(IllegalArgumentException.class, () -> new Request(ID, ANCHOR, 1, Action.SELECT, 8, null));
        assertThrows(IllegalArgumentException.class, () -> new Request(ID, ANCHOR, 1, Action.RUN, -1, largest()));
    }

    @Test void eightPlansWithNinetySixGroupsRetainExactCountsAndUnsignedProgress() {
        var plans = IntStream.range(0, 8).boxed().collect(Collectors.toMap(i -> i, i -> largest()));
        var view = new View("sol", Long.MAX_VALUE, Tier.O, 96, 96, 691200, true, "RUN", 7, plans,
                Collections.nCopies(96, Long.MAX_VALUE), Collections.nCopies(96, 239),
                List.of("chaos", "dense_matter"), "", Long.MAX_VALUE);
        for (var reply : List.of(new Reply(true, view), new Reply(false, view), new Reply(false, null))) {
            var packet = encode(ID, reply);
            try {
                assertTrue(header(packet, RESULT));
                assertFalse(header(packet, COMMAND));
                assertThrows(IllegalArgumentException.class, () -> decodeReply(new FriendlyByteBuf(packet.duplicate()), ID - 1));
                assertEquals(reply, decodeReply(packet, ID));
                assertFalse(packet.isReadable());
                if (reply.view() == null) assertEquals(12, packet.writerIndex());
            } finally {
                packet.release();
            }
        }
    }

    @Test void invalidMasksOverlapAndOverflowAreRejectedBeforeDispatch() {
        for (var bad : List.of(List.of(new Group(0, 0x1b)), List.of(new Group(13, 0x1b)), List.of(new Group(1, 0)),
                List.of(new Group(1, 0x1b), new Group(1, 0x2d)), Collections.nCopies(97, new Group(1, 0x1b)))) {
            var plan = new Plan("test", List.of(new Order("chaos", bad, Policy.LOOP, 0, 0)));
            var data = encode(new Request(ID, ANCHOR, 0, Action.SAVE, 1, plan));
            try {
                assertThrows(IllegalArgumentException.class, () -> decodeRequest(data));
            } finally {
                data.release();
            }
        }
    }

    @Test void invalidProductCannotReachTheOutputPicker() {
        for (String recipe : List.of("chaos", "unknown_recipe")) {
            var order = new Order(recipe, List.of(new Group(1, 0x1b)), Policy.STOCK, 255, 1);
            var plan = new Plan("test", List.of(order));
            var data = encode(new Request(ID, ANCHOR, 0, Action.SAVE, 1, plan));
            try {
                assertThrows(IllegalArgumentException.class, () -> decodeRequest(data));
            } finally {
                data.release();
            }
        }
    }

    @Test void malformedOrTruncatedFramesFailClosed() {
        var packet = encode(new Request(ID, ANCHOR, 0, Action.SAVE, 3, largest()));
        try {
            for (int length = 0; length < packet.readableBytes(); length += 53) {
                var partial = new FriendlyByteBuf(packet.slice(0, length));
                assertThrows(RuntimeException.class, () -> decodeRequest(partial));
            }
            packet.setByte(0, 2);
            assertFalse(header(packet, COMMAND));
            packet.setByte(0, 1).writeByte(0);
            assertThrows(IllegalArgumentException.class, () -> decodeRequest(packet));
        } finally {
            packet.release();
        }
        var tooLong = new FriendlyByteBuf(Unpooled.buffer());
        try {
            tooLong.writeByte(1).writeByte(COMMAND).writeZero(12 * 1024);
            assertFalse(header(tooLong, COMMAND));
        } finally {
            tooLong.release();
        }
    }
}
