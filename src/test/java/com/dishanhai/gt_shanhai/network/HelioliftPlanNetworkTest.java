package com.dishanhai.gt_shanhai.network;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftMachineState.Target;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftMachineStateTest;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.Action;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.Offer;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.Reply;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.View;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanServiceTest;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Group;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Order;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Plan;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Policy;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftRecipe;
import com.dishanhai.gt_shanhai.network.HelioliftPlanNetwork.Request;
import io.netty.buffer.Unpooled;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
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
        assertFalse(HelioliftPlanNetwork.machineNegotiated(Map.of(machine, "4")));
        for (String version : List.of("0", "1", "2", "3", "4", "5", "ABSENT", "01", "04")) {
            var pair = Map.of(legacy, "1", machine, version);
            assertEquals("4".equals(version), HelioliftPlanNetwork.negotiated(pair));
            assertEquals("4".equals(version), HelioliftPlanNetwork.machineNegotiated(pair));
            assertEquals("1".equals(version), HelioliftPlanNetwork.machineNegotiated(Map.of(legacy, version, machine, "4")));
        }
    }

    @Test void branchMasksPreserveEveryOldByteAndAllTwentyOneBits() {
        var data = new FriendlyByteBuf(Unpooled.buffer(4, 4));
        try {
            for (int mask = -1; mask <= 127; mask++) {
                data.clear();
                HelioliftMachineCodec.writeBranches(data, mask);
                assertEquals(1, data.readableBytes());
                assertEquals(mask + 1, data.getUnsignedByte(0));
                assertEquals(mask, HelioliftMachineCodec.readBranches(data));
            }
            for (int bit = 7; bit < 21; bit++) {
                for (int mask : List.of(1 << bit, (2 << bit) - 1)) {
                    data.clear();
                    HelioliftMachineCodec.writeBranches(data, mask);
                    assertEquals(4, data.readableBytes());
                    assertEquals(0xff, data.getUnsignedByte(0));
                    assertEquals(mask, data.getUnsignedMedium(1));
                    assertEquals(mask, HelioliftMachineCodec.readBranches(data));
                    assertFalse(data.isReadable());
                }
            }
        } finally {
            data.release();
        }
    }

    @Test void invalidBranchTagsAliasesTruncationAndOverflowAreRejected() {
        var data = new FriendlyByteBuf(Unpooled.buffer(4, 4));
        try {
            for (int mask : List.of(-2, 1 << 21, Integer.MAX_VALUE))
                assertThrows(IllegalArgumentException.class, () -> HelioliftMachineCodec.writeBranches(data, mask));
            for (int tag = 129; tag < 255; tag++) {
                data.clear().writeByte(tag).writeMedium(128);
                assertThrows(IllegalArgumentException.class, () -> HelioliftMachineCodec.readBranches(data));
            }
            for (int mask : List.of(0, 127, 1 << 21, 0xffffff)) {
                data.clear().writeByte(0xff).writeMedium(mask);
                assertThrows(IllegalArgumentException.class, () -> HelioliftMachineCodec.readBranches(data));
            }
            for (int size = 0; size < 3; size++) {
                data.clear().writeByte(0xff).writeZero(size);
                assertThrows(IllegalArgumentException.class, () -> HelioliftMachineCodec.readBranches(data));
            }
        } finally {
            data.release();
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
            long revision = read ? -1 : action == Action.COMMISSION ? 0 : Long.MAX_VALUE;
            var request = new Request(ID, ANCHOR, revision, action, value,
                    action == Action.SAVE ? largest() : null, read ? null : SITE);
            assertTrue(request.permitted(true));
            assertEquals(read, request.permitted(false));
            if (!read) assertThrows(IllegalArgumentException.class, () -> encode(request));
            var data = encode(request, true);
            try {
                assertTrue(header(data, COMMAND, true));
                assertEquals(5, data.getUnsignedByte(0));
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

    @Test void commissionUsesOnlyTheOfferedTargetWithRevisionZeroOnFrameFour() {
        for (long revision : List.of(-1L, 1L, Long.MAX_VALUE))
            assertThrows(IllegalArgumentException.class, () ->
                    new Request(ID, ANCHOR, revision, Action.COMMISSION, -1, null, SITE));
        var data = encode(new Request(ID, ANCHOR, 0, Action.COMMISSION, -1, null, SITE), true);
        try {
            data.setLong(18, 1);
            assertThrows(IllegalArgumentException.class, () -> decodeRequest(new FriendlyByteBuf(data.duplicate()), true));
            data.setLong(18, 0).setByte(0, 2);
            assertFalse(header(data, COMMAND, true));
            data.setByte(0, 3);
            assertThrows(IllegalArgumentException.class, () -> decodeRequest(new FriendlyByteBuf(data.duplicate()), true));
            data.setByte(0, 1);
            assertThrows(IllegalArgumentException.class, () -> decodeRequest(data));
        } finally {
            data.release();
        }
    }

    @Test void offerIsPrivateBoundedAndExclusiveWithAnyOtherDecision() {
        for (int quota : List.of(-1, 0, 691201, Integer.MAX_VALUE))
            assertThrows(IllegalArgumentException.class, () -> new Offer(SITE, quota));
        assertThrows(IllegalArgumentException.class, () -> new Offer(null, 1));
        var offer = new Offer(SITE, 1);
        var view = HelioliftMachineStateTest.classic(SITE, 5, ID, 42, ID);
        assertThrows(IllegalArgumentException.class, () -> new Reply(false, null, true, offer));
        assertThrows(IllegalArgumentException.class, () -> new Reply(false, view, false, offer));
        assertThrows(IllegalArgumentException.class, () -> new Reply(true, view, false, offer));
        for (int quota : List.of(1, 691200)) {
            var reply = new Reply(false, null, false, new Offer(SITE, quota));
            assertThrows(IllegalArgumentException.class, () -> encode(ID, reply));
            var data = encode(ID, reply, true);
            try {
                assertEquals(5, data.getUnsignedByte(0));
                assertEquals(2, data.getUnsignedByte(11));
                assertEquals(reply, decodeReply(new FriendlyByteBuf(data.duplicate()), ID, true));
                for (int size = 0; size < data.readableBytes(); size++) {
                    var fragment = new FriendlyByteBuf(data.slice(0, size));
                    assertThrows(RuntimeException.class, () -> decodeReply(fragment, ID, true));
                }
                data.writeByte(0);
                assertThrows(IllegalArgumentException.class, () -> decodeReply(data, ID, true));
            } finally {
                data.release();
            }
        }
    }

    @Test void forgedOfferFlagsIdentityAndQuotaCannotBecomeAnInvitation() {
        for (int change = 0; change < 9; change++) {
            var data = encode(ID, new Reply(false, null, false, new Offer(SITE, 25)), true);
            try {
                switch (change) {
                    case 0 -> data.setByte(0, 2);
                    case 1 -> data.setByte(10, 1);
                    case 2 -> data.setByte(11, 3);
                    case 3 -> data.setByte(12, 1);
                    case 4 -> data.setZero(13 + 16, 16);
                    case 5 -> data.setLong(13 + 32, 0);
                    case 6 -> data.setInt(data.writerIndex() - 4, 0);
                    case 7 -> data.setInt(data.writerIndex() - 4, 691201);
                    case 8 -> data.setByte(0, 3);
                }
                assertThrows(IllegalArgumentException.class, () -> decodeReply(data, ID, true), "change " + change);
            } finally {
                data.release();
            }
        }
    }

    @Test void commissionedStationKeepsItsNewProjectAndZeroBranchMaskOnTheMachineChannelOnly() {
        var station = new Target(SITE.serverSession(), UUID.randomUUID(), SITE.generation(), SITE.dimension(), ANCHOR);
        var receipt = new Reply(true, HelioliftPlanServiceTest.initial(station, ID, true));
        var data = encode(ID, receipt, true);
        try {
            assertThrows(IllegalArgumentException.class, () -> encode(ID, receipt));
            var decoded = decodeReply(data, ID, true);
            assertEquals(receipt, decoded);
            assertTrue(decoded.view().machine().unified());
            assertNotEquals(SITE.project(), decoded.view().machine().target().project());
        } finally {
            data.release();
        }
    }

    @Test void anUnbuiltMachineCannotClaimAnyFinishedNode() {
        var receipt = new Reply(true, HelioliftPlanServiceTest.initial(SITE, ID, true));
        var data = encode(ID, receipt, true);
        try {
            // Branch tag and absent industrial payload are the last two fields.
            int tag = data.writerIndex() - 2;
            assertEquals(1, data.getUnsignedByte(tag));
            assertEquals(0, data.getUnsignedByte(tag + 1));
            data.setByte(tag, 2);
            assertThrows(IllegalArgumentException.class, () -> decodeReply(data, ID, true));
        } finally {
            data.release();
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
            assertEquals(action == Action.VIEW, command.permitted(false));
            assertEquals(action == Action.VIEW, command.permitted(true));
            var packet = encode(command);
            try {
                assertTrue(packet.readableBytes() < 32767);
                assertEquals(1, packet.getUnsignedByte(0));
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

    @Test void legacyViewsDenyTheWholeResponseForAnUnsupportedSavedPlanOrCalibration() {
        var original = HelioliftRecipe.all().stream().limit(23).map(HelioliftRecipe::id).toList();
        assertEquals("cosmic_torrent", original.getLast());
        var plan = new Plan("branch", List.of(new Order("foundry_metals", List.of(new Group(1, 1)),
                Policy.LOOP, 0, 0)));
        for (int change = 0; change < 5; change++) {
            var known = switch (change) {
                case 1 -> Collections.nCopies(24, "armor");
                case 2 -> List.of("foundry_metals");
                case 3 -> List.of("unknown");
                default -> original;
            };
            var view = new View("sol", ID, Tier.O, 96, 96, 691200, false, "PAUSED", -1,
                    change == 4 ? Map.of(7, plan) : Map.of(), List.of(), Collections.nCopies(96, 0), known, "", 0L);
            var packet = encode(ID, new Reply(true, view));
            try {
                assertEquals(change == 0 ? new Reply(true, view) : new Reply(false, null), decodeReply(packet, ID));
                assertFalse(packet.isReadable());
            } finally {
                packet.release();
            }
        }
    }

    @Test void aForgedNewRecipeInAWellFormedLegacyCalibrationListFailsClosed() {
        var view = new View("sol", ID, Tier.O, 96, 96, 691200, false, "PAUSED", -1,
                Map.of(), List.of(), Collections.nCopies(96, 0), List.of("cosmic_torrent"), "", 0L);
        var data = encode(ID, new Reply(true, view));
        try {
            // The final recipe ID is followed by the empty limit and the pending count.
            var replacement = "foundry_metals".getBytes(StandardCharsets.UTF_8);
            int position = data.writerIndex() - 1 - Long.BYTES - replacement.length;
            assertEquals("cosmic_torrent", data.toString(position, replacement.length, StandardCharsets.UTF_8));
            data.setBytes(position, replacement);
            assertThrows(IllegalArgumentException.class, () -> decodeReply(data, ID));
        } finally {
            data.release();
        }
    }

    @Test void allCatalogueOrdersNeedTheNegotiatedMachineForDispatchAndOnlyTheOriginalPrefixParsesOnV1() {
        var catalogue = HelioliftRecipe.all();
        assertEquals(64, catalogue.size());
        for (int i = 0; i < catalogue.size(); i++) {
            var recipe = catalogue.get(i);
            var group = HelioliftProgram.groups(Tier.O, 96, recipe.beams()).getFirst();
            var plan = new Plan("test", List.of(new Order(recipe.id(), List.of(group), Policy.LOOP, 0, 0)));
            var write = new Request(ID, ANCHOR, 0, Action.SAVE, 1, plan, SITE);
            var bound = encode(write, true);
            var unbound = encode(new Request(ID, ANCHOR, 0, Action.SAVE, 1, plan));
            try {
                assertEquals(write, decodeRequest(bound, true));
                if (i < 23) assertFalse(decodeRequest(unbound).permitted(false));
                else assertThrows(IllegalArgumentException.class, () -> decodeRequest(unbound), recipe.id());
            } finally {
                bound.release();
                unbound.release();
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
            for (boolean machine : List.of(false, true)) {
                for (int kind : List.of(COMMAND, RESULT)) {
                    int bound = (kind == COMMAND ? 12 : 96) * 1024;
                    tooLong.clear().writeByte(machine ? 5 : 1).writeByte(kind).writeZero(bound - 2);
                    assertTrue(header(tooLong, kind, machine));
                    if (machine) {
                        tooLong.setByte(0, 4);
                        assertFalse(header(tooLong, kind, true));
                        tooLong.setByte(0, 5);
                    }
                    tooLong.writeByte(0);
                    assertFalse(header(tooLong, kind, machine));
                }
            }
        } finally {
            tooLong.release();
        }
    }
}
