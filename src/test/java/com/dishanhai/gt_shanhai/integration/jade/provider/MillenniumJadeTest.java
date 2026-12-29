package com.dishanhai.gt_shanhai.integration.jade.provider;

import com.dishanhai.gt_shanhai.client.gui.starlifter.MillenniumDossier;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipPositionResolver.Rect;
import com.google.gson.JsonParser;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MillenniumJadeTest {
    private static final String WORLD = "minecraft:overworld";

    @Test
    void blockIdentitiesMatchThePublishedTagAndAllLocales() throws Exception {
        var resources = Path.of("src/main/resources");
        var tag = resources.resolve("data/gt_shanhai/tags/blocks/millennium_stars.json");
        var blocks = JsonParser.parseString(Files.readString(tag)).getAsJsonObject().getAsJsonArray("values");
        assertEquals(13, blocks.size());
        for (var locale : List.of("zh_cn", "zh_tw", "en_us")) {
            var path = resources.resolve("assets/gt_shanhai/lang/" + locale + ".json");
            var keys = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
            assertTrue(keys.has("gt_shanhai.tooltip.millennium.output"));
            for (var key : List.of("power", "compute", "rated", "remaining", "window", "cwu", "wired",
                    "wireless", "no_transmitter", "fuel", "installed", "detached", "paired", "unpaired", "invalid_link")) {
                assertTrue(keys.has("gt_shanhai.tooltip.millennium.telemetry." + key), locale + " " + key);
            }
            for (var value : blocks) {
                var id = new ResourceLocation(value.getAsString());
                var entry = MillenniumDossier.forBlock(id);
                assertNotNull(entry, id::toString);
                assertEquals(id.getPath().equals("millennium_stars"), entry.controller());
                String series = keys.get("block.gt_shanhai.millennium_stars").getAsString();
                String full = keys.get("block.gt_shanhai." + id.getPath()).getAsString();
                String title = MillenniumJadeLayout.partName(full, series);
                assertFalse(title.isBlank());
                assertEquals(entry.controller(), title.equals(full), locale + " " + full);
                for (var line : List.of(entry.subtitle(), entry.inscription(), entry.purpose(), entry.details())) {
                    var key = ((net.minecraft.network.chat.contents.TranslatableContents) line.getContents()).getKey();
                    assertTrue(keys.has(key), locale + " " + key);
                }
            }
        }
        for (var other : List.of("minecraft:stone", "gtceu:iv_input_bus", "gt_shanhai:star_lifter",
                "gt_shanhai:millennium_miniature", "gt_shanhai:millennium_computation_tuner", "other:millennium_stars")) {
            assertNull(MillenniumDossier.forBlock(new ResourceLocation(other)));
        }
    }

    @Test
    void unrelatedNamesAndUnrecognizedSeparatorsStayIntact() {
        for (String full : List.of("千载星辰", "千载星辰·", "千载星辰仪", "我的千载星辰·外层装甲")) {
            assertEquals(full, MillenniumJadeLayout.partName(full, "千载星辰"));
        }
        assertEquals("外层装甲", MillenniumJadeLayout.partName("千载星辰·外层装甲", "千载星辰"));
        assertEquals("Core Lattice", MillenniumJadeLayout.partName("Millennium Stars Core Lattice", "Millennium Stars"));
    }

    @Test
    void avoidActualInfoPanelWithoutMovingClearAnchors() {
        var desired = new Rect(131, 0, 218, 108);
        var centered = new Rect(131, 5, 218, 108);
        assertEquals(centered, MillenniumJadeLayout.place(desired, null, 480, 270));
        assertEquals(centered, MillenniumJadeLayout.place(desired, new Rect(4, 4, 102, 126), 480, 270));
        var wide = new Rect(4, 4, 147, 126);
        var clear = MillenniumJadeLayout.place(desired, wide, 480, 270);
        assertEquals(new Rect(157, 5, 218, 108), clear);
        assertEquals(clear, MillenniumJadeLayout.place(clear, wide, 480, 270));
        assertEquals(0, clear.intersection(wide));
        assertEquals(105, MillenniumJadeLayout.place(desired, new Rect(329, 4, 147, 126), 480, 270).x());
        var lower = new Rect(131, 149, 218, 66);
        assertEquals(lower, MillenniumJadeLayout.place(lower, wide, 480, 270));
    }

    @Test
    void infoPanelAvoidanceRespectsCrosshairAndBottomHud() {
        var desired = new Rect(160, 5, 160, 45);
        assertEquals(new Rect(160, 54, 160, 45),
                MillenniumJadeLayout.place(desired, new Rect(0, 0, 480, 48), 480, 270));
        for (int w : List.of(320, 480, 960)) {
            for (int x = 0; x < w; x += 10) {
                Rect panel = MillenniumJadeLayout.place(desired, new Rect(x, 4, 151, 122), w, 240);
                assertTrue(panel.x() >= 5 && panel.right() <= w - 5);
                assertTrue(panel.y() >= 5 && panel.bottom() <= 240 - 52);
                assertEquals(0, panel.intersection(new Rect(w / 2 - 5, 115, 10, 10)));
            }
        }
    }

    @Test
    void batchMovesBelowBeforeQuantitiesStackAndNoColumnOverlaps() {
        var normal = MillenniumJadeLayout.columns(200, 45, 48, 50);
        assertTrue(normal.paired() && normal.inlineBatch());
        var narrow = MillenniumJadeLayout.columns(124, 45, 48, 50);
        assertTrue(narrow.paired());
        assertFalse(narrow.inlineBatch());
        assertFalse(MillenniumJadeLayout.columns(88, 45, 48, 50).paired());
        for (int width = 88; width <= 200; width++) {
            for (int power : List.of(25, 48, 71, 250)) {
                for (int batch : List.of(0, 40, 58, 130)) {
                    var columns = MillenniumJadeLayout.columns(width, power, 50, batch);
                    if (columns.inlineBatch()) {
                        assertTrue(batch > 0 && columns.batchOffset() + batch <= width);
                        assertTrue(columns.outputWidth() < columns.batchOffset());
                    } else assertEquals(width, columns.outputWidth());
                    if (columns.paired()) {
                        assertTrue(columns.computeOffset() >= power + MillenniumJadeLayout.GAP);
                        assertTrue(columns.computeOffset() + 50 <= columns.outputWidth());
                    } else assertTrue(power + MillenniumJadeLayout.GAP + 50 > width);
                }
            }
        }
    }

    private static CompoundTag sample() {
        var tag = new CompoundTag();
        tag.putString("Dimension", WORLD);
        tag.putString("Phase", "working");
        tag.putInt("Grade", 6);
        tag.putInt("Mode", 1);
        tag.putInt("Batch", 0);
        tag.putInt("Progress", 122);
        tag.putInt("Duration", 600);
        tag.putLong("CurrentEU", 0);
        tag.putLong("CurrentCwu", 524288);
        return tag;
    }

    @Test
    void jadeBackdropAndTerminalSkyKeepDistinctShaderContracts() throws Exception {
        var root = Path.of("src/main/resources/assets/gt_shanhai/shaders/core");
        var sky = JsonParser.parseString(Files.readString(root.resolve("millennium_jade_sky.json"))).getAsJsonObject();
        assertEquals("gt_shanhai:millennium_jade_sky", sky.get("fragment").getAsString());
        assertEquals("gt_shanhai:star_lifter_tooltip", sky.get("vertex").getAsString());
        assertTrue(sky.getAsJsonArray("samplers").isEmpty());
        var shader = Files.readString(root.resolve("millennium_jade_sky.fsh"));
        assertTrue(shader.contains("uniform vec4 Sky;"));
        assertTrue(shader.contains("uniform float Motif;"));
        var terminal = JsonParser.parseString(Files.readString(root.resolve("millennium_sky.json"))).getAsJsonObject();
        assertEquals("gt_shanhai:millennium_sky", terminal.get("vertex").getAsString());
        assertNotEquals(terminal.get("fragment"), sky.get("fragment"));
    }

    @Test
    void everyBlockHasADistinctProceduralMotif() throws Exception {
        var assets = Path.of("src/main/resources/assets/gt_shanhai/shaders/core");
        var shader = Files.readString(assets.resolve("millennium_jade.fsh"));
        var program = JsonParser.parseString(Files.readString(assets.resolve("millennium_jade.json"))).getAsJsonObject();
        assertEquals("gt_shanhai:millennium_jade", program.get("fragment").getAsString());
        assertTrue(program.getAsJsonArray("samplers").isEmpty());
        var tag = Path.of("src/main/resources/data/gt_shanhai/tags/blocks/millennium_stars.json");
        var blocks = JsonParser.parseString(Files.readString(tag)).getAsJsonObject().getAsJsonArray("values");
        var ids = new HashSet<Integer>();
        for (var value : blocks) {
            var id = new ResourceLocation(value.getAsString());
            var motif = MillenniumDossier.forBlock(id).jadeMotif();
            assertTrue(ids.add(motif), id::toString);
            assertTrue(shader.contains("case " + motif + ":"), id::toString);
        }
    }

    @Test
    void modeChangesDoNotRelabelThePaidBatchOrTruncateWirelessCredit() {
        var tag = sample();
        var wireless = BigInteger.TEN.pow(60);
        tag.putString("CurrentWirelessEU", wireless.toString());
        var reading = MillenniumJadeData.read(tag, WORLD);
        assertEquals(1, reading.mode());
        assertEquals(0, reading.batch());
        assertEquals(wireless, reading.power());
        assertEquals(524288, reading.cwu());
        tag.remove("CurrentWirelessEU");
        tag.putLong("CurrentEU", 8192);
        assertEquals(BigInteger.valueOf(8192), MillenniumJadeData.read(tag, WORLD).power());
        tag.putInt("Batch", 2);
        assertEquals(2, MillenniumJadeData.read(tag, WORLD).batch());
    }

    @Test
    void progressRequiresAValidBatchAndCompletionMayStillBeWaitingForOutput() {
        var tag = sample();
        tag.putString("Phase", "waiting");
        assertEquals("waiting", MillenniumJadeData.read(tag, WORLD).phase());
        tag.putInt("Progress", 600);
        assertEquals("awaiting_output", MillenniumJadeData.read(tag, WORLD).phase());
        tag.putString("Phase", "working");
        for (var field : List.of("Duration", "Progress", "Batch")) {
            var incomplete = tag.copy();
            incomplete.remove(field);
            var reading = MillenniumJadeData.read(incomplete, WORLD);
            assertFalse(reading.hasBatch());
            assertEquals("pending", reading.phase());
        }
        tag.putInt("Progress", Integer.MAX_VALUE);
        assertFalse(MillenniumJadeData.read(tag, WORLD).hasBatch());
        tag.putString("Phase", "unformed");
        var unformed = MillenniumJadeData.read(tag, WORLD);
        assertFalse(unformed.formed());
        assertFalse(unformed.hasBatch());
        assertNull(unformed.power());
    }

    @Test
    void onlyTheSameGenericWarningIsRedundant() {
        String missing = "gtceu.recipe.fail.Input";
        String wrapper = "gtceu.recipe.fail.reason";
        String disabled = "gtceu.top.working_disabled";
        assertTrue(MillenniumJadePanel.matchesMessage(Component.translatable(disabled), disabled));
        var cause = Component.translatable(missing);
        assertTrue(MillenniumJadePanel.matchesMessage(Component.translatable(wrapper, cause), missing));
        assertFalse(MillenniumJadePanel.matchesMessage(Component.translatable(wrapper, cause), disabled));
        assertFalse(MillenniumJadePanel.matchesMessage(Component.translatable(wrapper,
                Component.translatable(missing + ".Content", "iron")), missing));
        assertFalse(MillenniumJadePanel.matchesMessage(Component.translatable(wrapper, cause.append("iron")), missing));
        assertFalse(MillenniumJadePanel.matchesMessage(Component.literal(missing), missing));
    }

    @Test
    void remainingTicksDoNotPredictDeliveryOrRoundUpAnUnfinishedBatch() {
        var tag = sample();
        tag.putString("Phase", "suspended");
        var paused = MillenniumJadeData.read(tag, WORLD);
        assertEquals(478, paused.remaining());
        assertEquals("20.3", paused.percent());
        tag.putInt("Duration", Integer.MAX_VALUE);
        tag.putInt("Progress", Integer.MAX_VALUE - 1);
        assertEquals("99.9", MillenniumJadeData.read(tag, WORLD).percent());
        tag.putInt("Progress", Integer.MAX_VALUE);
        assertEquals("100.0", MillenniumJadeData.read(tag, WORLD).percent());
        tag.putString("Phase", "waiting");
        tag.putString("Plan", "damaged");
        var damaged = MillenniumJadeData.read(tag, WORLD);
        assertEquals("waiting", damaged.phase());
        assertEquals("damaged", damaged.issue());
        tag.putInt("Batch", 2);
        tag.putString("Plan", "transmitter");
        assertEquals("transmitter", MillenniumJadeData.read(tag, WORLD).issue());
    }

    @Test
    void ratingAndHistoryAreOptionalAndNeverSubstituteForLivePower() {
        var tag = sample();
        assertNull(MillenniumJadeData.read(tag, WORLD).rating());
        assertNull(MillenniumJadeData.read(tag, WORLD).totals());
        tag.putString("BatchFuel", "strange_annihilation_fuel_rod");
        tag.putInt("Duration", 3200);
        tag.putLong("ActiveCWU", 1024);
        tag.putString("ActiveWirelessEU", BigInteger.TEN.pow(60).toString());
        tag.putString("Phase", "suspended");
        tag.putLong("CurrentCwu", 0);
        tag.putInt("WindowTicks", 20);
        var total = BigInteger.TEN.pow(60).multiply(BigInteger.valueOf(19));
        tag.putString("WindowEU", total.toString());
        tag.putString("WindowCwu", "19456");
        var paused = MillenniumJadeData.read(tag, WORLD);
        assertEquals(BigInteger.ZERO, paused.power());
        assertEquals(0, paused.cwu());
        assertEquals(BigInteger.TEN.pow(60), paused.rating().power());
        assertEquals(1024, paused.rating().cwu());
        assertEquals(4, paused.rating().fuel().tier());
        assertEquals(total, paused.totals().energy());
        assertEquals(BigInteger.valueOf(19456), paused.totals().computation());
        tag.putString("BatchFuel", "helium");
        tag.putString("WindowCwu", "12.5");
        assertNull(MillenniumJadeData.read(tag, WORLD).rating());
        assertNull(MillenniumJadeData.read(tag, WORLD).totals());
        tag.putString("WindowCwu", "0");
        tag.putInt("WindowTicks", 21);
        assertNull(MillenniumJadeData.read(tag, WORLD).totals());
        tag.remove("Duration");
        assertNull(MillenniumJadeData.read(tag, WORLD).rating());
    }

    @Test
    void portRequiresAConfirmedInstallationFlagAndMatchingIdentity() {
        String receiver = "gt_shanhai:millennium_research_hatch";
        var tag = new CompoundTag();
        tag.putString("Dimension", WORLD);
        tag.putString("Port", receiver);
        assertNull(MillenniumJadeData.port(tag, WORLD, receiver));
        tag.putByte("Installed", (byte) 2);
        assertNull(MillenniumJadeData.port(tag, WORLD, receiver));
        tag.putBoolean("Installed", false);
        assertNull(MillenniumJadeData.port(tag, WORLD, receiver).pairing());
        tag.putBoolean("Bound", true);
        assertEquals(new MillenniumJadeData.Port(false, "paired"), MillenniumJadeData.port(tag, WORLD, receiver));
        tag.putBoolean("Bound", false);
        assertEquals("unpaired", MillenniumJadeData.port(tag, WORLD, receiver).pairing());
        tag.putBoolean("Bound", true);
        tag.putBoolean("InvalidLink", true);
        assertEquals("invalid_link", MillenniumJadeData.port(tag, WORLD, receiver).pairing());
        tag.remove("Bound");
        assertEquals("invalid_link", MillenniumJadeData.port(tag, WORLD, receiver).pairing());
        tag.putByte("InvalidLink", (byte) 2);
        assertNull(MillenniumJadeData.port(tag, WORLD, receiver).pairing());
        assertNull(MillenniumJadeData.port(tag, WORLD, "gt_shanhai:millennium_transmitter"));
        assertNull(MillenniumJadeData.port(tag, "minecraft:the_nether", receiver));
    }

    @Test
    void onlyKnownBlockersApplyToTheCurrentJob() {
        var tag = sample();
        tag.putString("Plan", "transmitter");
        assertNull(MillenniumJadeData.read(tag, WORLD).issue());
        tag.putString("Phase", "waiting");
        tag.putString("Plan", "wireless_full");
        assertEquals("wireless_full", MillenniumJadeData.read(tag, WORLD).issue());
        tag.remove("Duration");
        tag.putString("Phase", "idle");
        tag.putString("Plan", "transmitter");
        assertEquals("transmitter", MillenniumJadeData.read(tag, WORLD).issue());
        for (var plan : List.of("queue_empty", "queue_ready", "unknown", "running")) {
            tag.putString("Plan", plan);
            assertNull(MillenniumJadeData.read(tag, WORLD).issue());
        }
    }

    @Test
    void partialAndForeignReadingsNeverProduceInventedValues() {
        assertNull(MillenniumJadeData.read(new CompoundTag(), WORLD));
        var tag = sample();
        assertNull(MillenniumJadeData.read(tag, "minecraft:the_nether"));
        tag.remove("CurrentCwu");
        for (String bad : List.of("-1", "", "1E60", "9".repeat(1000))) {
            tag.putString("CurrentWirelessEU", bad);
            var reading = MillenniumJadeData.read(tag, WORLD);
            assertNull(reading.power());
            assertEquals(-1, reading.cwu());
        }
        tag.putInt("Grade", 7);
        assertNull(MillenniumJadeData.read(tag, WORLD));
        tag.putLong("Grade", (1L << 32) + 6);
        assertNull(MillenniumJadeData.read(tag, WORLD));
        tag.putInt("Grade", 1);
        tag.putLong("Duration", (1L << 32) + 600);
        assertFalse(MillenniumJadeData.read(tag, WORLD).hasBatch());
        tag.putString("Phase", "unknown");
        assertNull(MillenniumJadeData.read(tag, WORLD));
    }
}
