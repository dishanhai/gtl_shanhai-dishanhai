package com.dishanhai.gt_shanhai.common.machine.starlifter;

import com.google.gson.JsonParser;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import static com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterTerminalSync.Command.*;
import static org.junit.jupiter.api.Assertions.*;

class StarLifterTerminalFeedbackTest {
    @Test
    void millenniumHintsDistinguishAnInterlockFromTheCurrentAndNextBatchBonuses() {
        var state = new CompoundTag();
        assertNull(StellarCaptureSupply.millenniumHint(state));
        state.putBoolean("millenniumRequired", true);
        assertTrue(StellarCaptureSupply.millenniumBlocked(state));
        var blocked = (TranslatableContents) StellarCaptureSupply.millenniumHint(state).getContents();
        assertEquals("gt_shanhai.star_lifter.evolution.limit.millennium", blocked.getKey());
        state.putBoolean("millenniumConnected", true);
        assertFalse(StellarCaptureSupply.millenniumBlocked(state));
        assertNull(StellarCaptureSupply.millenniumHint(state), "A plasma batch must not advertise research");
        state.putBoolean("millenniumPartial", true);
        state.putInt("millenniumNextBonus", 50);
        var next = (TranslatableContents) StellarCaptureSupply.millenniumHint(state).getContents();
        assertEquals(StarLifterTerminal.TEXT + "recipe.millennium_partial", next.getKey());
        assertArrayEquals(new Object[]{50}, next.getArgs());
        state.remove("millenniumPartial");
        state.putInt("millenniumBonus", 80);
        var current = (TranslatableContents) StellarCaptureSupply.millenniumHint(state).getContents();
        assertEquals(StarLifterTerminal.TEXT + "recipe.millennium_bonus", current.getKey());
        assertArrayEquals(new Object[]{80}, current.getArgs());
    }

    @Test
    void newStateDoesNotPresentHistoricalSettlementAsACurrentBlocker() {
        var status = new CompoundTag();
        var evolution = new CompoundTag();
        evolution.putString("limit", "energy");
        evolution.putLong("parallel", 0);
        evolution.putInt("harvestDuration", 2_800);
        evolution.putInt("progress", 2_800);
        var legacy = (TranslatableContents) StarLifterTerminalView.legacySettlementHint(status, evolution).getContents();
        assertEquals(StarLifterTerminal.TEXT + "recipe.last_settlement_limit", legacy.getKey());

        status.putString("captureBlocker", "");
        assertNull(StarLifterTerminalView.legacySettlementHint(status, evolution), "Normal settlement is not a blocker");
    }

    @Test
    void networkReserveExplainsWhenOnlyDeeperLayersRemain() {
        var reserve = new StellarReserve(BigInteger.valueOf(5_751_231));
        reserve.extract(2, BigInteger.valueOf(2_012_930));
        var star = new CompoundTag();
        star.putBoolean("available", true);
        star.putString("remaining", reserve.remaining().toString());
        star.putString("accessible", reserve.accessible(2).toString());
        String prefix = StarLifterTerminal.TEXT + "evolution.network.";

        var label = (TranslatableContents) StellarTerminalPresentation.networkAccessible(star, "0").getContents();
        assertEquals(prefix + "open_layers_exhausted", label.getKey());
        var detail = (TranslatableContents) StellarTerminalPresentation.networkAccessibleDetail(star).getContents();
        assertEquals(prefix + "accessible_detail", detail.getKey());
        assertArrayEquals(new Object[]{"0", "3738301"}, detail.getArgs());

        star.putString("accessible", reserve.accessible(3).toString());
        label = (TranslatableContents) StellarTerminalPresentation.networkAccessible(star, "2012930").getContents();
        assertEquals(prefix + "accessible", label.getKey());
        detail = (TranslatableContents) StellarTerminalPresentation.networkAccessibleDetail(star).getContents();
        assertArrayEquals(new Object[]{"2012930", "1725371"}, detail.getArgs());

        star.putString("remaining", "0");
        star.putString("accessible", "0");
        detail = (TranslatableContents) StellarTerminalPresentation.networkAccessibleDetail(star).getContents();
        assertEquals(prefix + "accessible", detail.getKey());

        star.putBoolean("available", false);
        star.putString("remaining", reserve.remaining().toString());
        detail = (TranslatableContents) StellarTerminalPresentation.networkAccessibleDetail(star).getContents();
        assertEquals(prefix + "unavailable_target", detail.getKey());
    }

    @Test
    void captureSupplyDistinguishesEvolutionFromClassicPayment() {
        assertEquals("sync", StellarCaptureSupply.blocker(false, false, "", true, true, false, false, true, false));
        assertEquals("capture.evolution", StellarCaptureSupply.blocker(true, true, "", true, true, false, false, true, false));
        assertEquals("action.ledger_unavailable", StellarCaptureSupply.blocker(true, false, "action.ledger_unavailable",
                true, true, false, false, true, false));
        assertEquals("action.read_only", StellarCaptureSupply.blocker(true, false, "", false, true, false, false, true, false));
        assertEquals("diagnostic.unloaded", StellarCaptureSupply.blocker(true, false, "", true, false, true, false, true, false));
        assertEquals("capture.invalid", StellarCaptureSupply.blocker(true, false, "", true, false, false, true, true, false));
        assertEquals("capture.no_rules", StellarCaptureSupply.blocker(true, false, "", true, true, false, true, false, false));
        assertEquals("capture.ready", StellarCaptureSupply.blocker(true, false, "", true, true, false, false, true, false));
        assertEquals("", StellarCaptureSupply.blocker(true, false, "", true, true, false, true, true, false));
        assertEquals("capture.missing", StellarCaptureSupply.blocker(true, false, "", true, true, false, true, true, true));
    }

    @Test
    void projectQuoteSurvivesConstructionButRejectsStateChangesAndReplacement() {
        var active = StellarModernizationProject.State.ACTIVE;
        var paused = StellarModernizationProject.State.PAUSED;
        var original = new StellarModernizationProject(8, 3, 75, null, 0, active);
        var id = original.save().getUUID("Id");
        assertTrue(StarLifterTerminalSync.matchesProjectQuote(original.advance(16), id, active.name()));
        assertFalse(StarLifterTerminalSync.matchesProjectQuote(original.withState(paused), id, active.name()));
        assertFalse(StarLifterTerminalSync.matchesProjectQuote(
                new StellarModernizationProject(8, 3, 75, null, 0, active), id, active.name()));
        assertFalse(StarLifterTerminalSync.matchesProjectQuote(null, id, active.name()));
        assertTrue(StarLifterTerminalSync.matchesProjectQuote(null, null, ""));
    }

    @Test
    void oldProjectGetsAnIdentityWithoutLosingItsProgress() {
        var project = new StellarModernizationProject(8, 3, 75, StellarStructureTiers.Role.NETWORK,
                32, StellarModernizationProject.State.PAUSED, true);
        var legacy = project.save();
        legacy.remove("Id");
        var migrated = StellarModernizationProject.load(legacy);
        assertTrue(migrated.save().hasUUID("Id"));
        assertEquals(project.getSteps(), migrated.getSteps());
        assertEquals(project.getState(), migrated.getState());
        assertEquals(project.getRole(), migrated.getRole());
        assertTrue(migrated.getUseAe());
        assertEquals(migrated, StellarModernizationProject.load(migrated.save()));
    }

    @Test
    void recipeCycleRecoversWhenOnlyOneValidRecipeRemains() {
        var network = new CompoundTag();
        assertEquals("", StarLifterTerminalSync.nextHarvestRecipe(network));
        network.putString("recipe", "test:missing");
        var valid = new ListTag();
        valid.add(StringTag.valueOf("test:valid"));
        network.put("recipes", valid);
        assertEquals("test:valid", StarLifterTerminalSync.nextHarvestRecipe(network));
        network.putString("recipe", "test:valid");
        assertEquals("", StarLifterTerminalSync.nextHarvestRecipe(network));
        valid.add(StringTag.valueOf("test:other"));
        assertEquals("test:other", StarLifterTerminalSync.nextHarvestRecipe(network));
        network.putString("recipe", "test:other");
        assertEquals("test:valid", StarLifterTerminalSync.nextHarvestRecipe(network));
    }

    @Test
    void networkShowsTheSameConnectionLimitAndHomeFallbackAsSettlement() throws Exception {
        StellarEvolutionRules rules;
        try (var input = new InputStreamReader(Objects.requireNonNull(getClass().getResourceAsStream(
                "/data/gt_shanhai/star_lifter/evolution.json")), StandardCharsets.UTF_8)) {
            var config = JsonParser.parseReader(input).getAsJsonObject();
            config.add("reserve_cost_bands", JsonParser.parseString("""
                    [{"min_parallel":"50","multiplier_percent":135},{"min_parallel":"500","multiplier_percent":160}]
                    """));
            rules = StellarEvolutionConfig.parse(config);
        }
        var dimension = ResourceKey.create(Registries.DIMENSION, new ResourceLocation("minecraft", "overworld"));
        var controller = GlobalPos.of(dimension, BlockPos.ZERO);
        var data = new StellarEvolutionSavedData();
        var owner = UUID.randomUUID();
        var site = data.claim(controller, controller, owner, 1, 0, rules);
        var progress = data.progress(owner);
        var other = data.discover(site, 0, 0, 1, rules);
        site.targets.add(other);
        var valid = List.of(StellarHarvestRecipe.ID);
        var network = StellarEvolutionTerminalData.network(data, site, rules, progress, 0, 64, valid);
        var stars = network.getList("stars", Tag.TAG_COMPOUND);
        assertEquals(1, network.getInt("connections"));
        assertEquals(2, network.getInt("connected"));
        assertTrue(stars.getCompound(0).getBoolean("available"));
        assertFalse(stars.getCompound(1).getBoolean("available"));
        assertEquals("0", stars.getCompound(1).getString("accessible"));
        var bands = network.getList("reserveCostBands", Tag.TAG_COMPOUND);
        assertEquals(3, bands.size());
        assertEquals(50, bands.getCompound(1).getLong("minimum"));
        assertEquals(135, network.getInt("theoreticalReserveCostPercent"));
        var hint = StellarTerminalPresentation.reserveCostDetail(network);
        var lastTier = (TranslatableContents) hint.getSiblings().getLast().getContents();
        assertEquals(StarLifterTerminal.TEXT + "evolution.network.reserve_cost_band", lastTier.getKey());
        assertArrayEquals(new Object[]{"500", "1.6"}, lastTier.getArgs());

        site.targets.clear();
        network = StellarEvolutionTerminalData.network(data, site, rules, progress, 0, 0, valid);
        var fallback = network.getList("stars", Tag.TAG_COMPOUND).getCompound(0);
        assertEquals(0, network.getInt("connected"));
        assertEquals(site.home, fallback.getUUID("id"));
        assertTrue(fallback.getBoolean("available"));
        assertFalse(network.contains("theoreticalReserveCostPercent"));
    }

    @Test
    void onlyMatchingServerAcknowledgementsMakeAResultSound() {
        var sync = new StarLifterTerminalSync(null);
        var replies = new ArrayList<StarLifterTerminalSync.Response>();
        sync.onFeedback(replies::add);
        assertFalse(sync.submit(WORK, true));

        var state = new CompoundTag();
        state.put("status", new CompoundTag());
        var input = new FriendlyByteBuf(Unpooled.buffer());
        try {
            sync.readInitialData(input.writeNbt(state));
        } finally {
            input.release();
        }

        assertTrue(sync.submit(WORK, true));
        assertFalse(sync.submit(WORK, false));
        int work = sync.response(WORK).request();
        acknowledge(sync, WORK, work - 1, "action.rejected");
        assertTrue(replies.isEmpty());
        acknowledge(sync, WORK, work, "action.applied");
        acknowledge(sync, WORK, work, "action.applied");
        assertTrue(sync.response(WORK).successful());

        assertTrue(sync.reactivate(sync.group("cost")));
        int refill = sync.response(REACTIVATE).request();
        acknowledge(sync, REACTIVATE, refill, "capture.changed");
        assertFalse(sync.response(REACTIVATE).successful());
        assertEquals(List.of(WORK, REACTIVATE), replies.stream().map(StarLifterTerminalSync.Response::command).toList());
        assertEquals(List.of("action.applied", "capture.changed"), replies.stream().map(StarLifterTerminalSync.Response::message).toList());
    }

    @Test
    void reactivationUsesTheDisplayedQuoteAndRejectsReloads() {
        var sync = new StarLifterTerminalSync(null);
        var messages = new ArrayList<String>();
        sync.onFeedback(response -> messages.add(response.message()));

        var oldQuote = new CompoundTag();
        oldQuote.putLong("capacity", 100);
        var newQuote = new CompoundTag();
        newQuote.putLong("capacity", 200);
        var state = new CompoundTag();
        state.put("status", new CompoundTag());
        state.put("cost", oldQuote);
        var data = new FriendlyByteBuf(Unpooled.buffer());
        try {
            sync.readInitialData(data.writeNbt(state));
            var shown = sync.group("cost");
            data.clear();
            state.put("cost", newQuote);
            sync.readUpdateInfo(0, data.writeNbt(state));

            assertFalse(sync.reactivate(shown));
            assertEquals(List.of("capture.changed"), messages);
            assertTrue(sync.reactivate(sync.group("cost")));
            assertFalse(StarLifterTerminalSync.matchesCaptureQuote(oldQuote.hashCode(), oldQuote, newQuote));
            assertFalse(StarLifterTerminalSync.matchesCaptureQuote(oldQuote.hashCode(), newQuote, newQuote));
            assertTrue(StarLifterTerminalSync.matchesCaptureQuote(newQuote.hashCode(), newQuote, newQuote));
        } finally {
            data.release();
        }
    }

    @Test
    void terminalControlAvailabilityFollowsTheServerPermission() {
        var sync = new StarLifterTerminalSync(null);
        assertFalse(sync.controlsAllowed());
        var state = new CompoundTag();
        var status = new CompoundTag();
        state.put("status", status);
        var evolution = new CompoundTag();
        state.put("evolution", evolution);
        var data = new FriendlyByteBuf(Unpooled.buffer());
        try {
            sync.readInitialData(data.writeNbt(state));
            assertTrue(sync.controlsAllowed());
            evolution.putInt("stage", 0);
            data.clear();
            sync.readUpdateInfo(0, data.writeNbt(state));
            assertFalse(sync.controlsAllowed());

            status.putBoolean("canControl", true);
            data.clear();
            sync.readUpdateInfo(0, data.writeNbt(state));
            assertTrue(sync.controlsAllowed());
            status.putBoolean("canControl", false);
            evolution.putBoolean("canManage", true);
            data.clear();
            sync.readUpdateInfo(0, data.writeNbt(state));
            assertFalse(sync.controlsAllowed());
        } finally {
            data.release();
        }
    }

    @Test
    void terminalReceivesRecognitionInInitialAndUpdatedArchives() {
        var sync = new StarLifterTerminalSync(null);
        var promotions = new CompoundTag();
        var site = UUID.randomUUID();
        var finalStage = new CompoundTag();
        EngineeringRecognition.markPromotion(finalStage, 13, site, 40);
        promotions.put("13", finalStage);
        var state = new CompoundTag();
        state.put(EngineeringRecognition.SYNC_GROUP, EngineeringRecognition.archive(promotions, site));
        var data = new FriendlyByteBuf(Unpooled.buffer());
        try {
            sync.readInitialData(data.writeNbt(state));
            assertEquals(List.of(new EngineeringRecognition.Milestone(EngineeringRecognition.Event.FINAL_STAGE, 40)),
                    EngineeringRecognition.milestones(sync.group(EngineeringRecognition.SYNC_GROUP)));

            var omega = new CompoundTag();
            EngineeringRecognition.markPromotion(omega, 14, site, 100);
            promotions.put("14", omega);
            state.put(EngineeringRecognition.SYNC_GROUP, EngineeringRecognition.archive(promotions, site));
            data.clear();
            sync.readUpdateInfo(0, data.writeNbt(state));
            assertEquals(List.of(new EngineeringRecognition.Milestone(EngineeringRecognition.Event.OMEGA, 100),
                            new EngineeringRecognition.Milestone(EngineeringRecognition.Event.FINAL_STAGE, 40)),
                    EngineeringRecognition.milestones(sync.group(EngineeringRecognition.SYNC_GROUP)));
        } finally {
            data.release();
        }
    }

    private static void acknowledge(StarLifterTerminalSync sync, StarLifterTerminalSync.Command command,
                                    int request, String message) {
        var b = new FriendlyByteBuf(Unpooled.buffer());
        try {
            b.writeEnum(command);
            b.writeVarInt(request);
            b.writeUtf(message);
            sync.readUpdateInfo(1, b);
        } finally {
            b.release();
        }
    }
    @Test
    void recipeParallelShowsWideAndZeroValuesWithoutChangingClassicFallback() {
        var recipe = new CompoundTag();
        recipe.putInt("parallel", Integer.MAX_VALUE);
        assertEquals(Integer.MAX_VALUE, StarLifterTerminalSync.displayedParallel(recipe));
        recipe.putLong("harvestParallel", Long.MAX_VALUE);
        assertEquals(Long.MAX_VALUE, StarLifterTerminalSync.displayedParallel(recipe));
        recipe.putLong("harvestParallel", 0);
        assertEquals(0, StarLifterTerminalSync.displayedParallel(recipe));
        assertEquals(1,
                StarLifterTerminalSync.displayedParallel(new CompoundTag()));
    }
}
