package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Group;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Order;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Plan;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Policy;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftUpgrades.Node;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.groups;
import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.valid;
import static org.junit.jupiter.api.Assertions.*;

class HelioliftProgramTest {
    // These pairs come from opposite lens coordinates in the three HLL1 blueprints.
    // The last two beams are polar. Offsetting each ordinal by half the beam count is wrong.
    @ParameterizedTest
    @EnumSource(Tier.class)
    void oppositeLensesDefineTheOnlyValidPairs(Tier tier) {
        var beams = HelioliftLayout.of(tier).beams();
        var expected = tier == Tier.STANDARD ? Set.of(0x05, 0x0A, 0x30) : Set.of(0x09, 0x12, 0x24, 0xC0);
        var actual = new HashSet<Integer>();
        for (int a = 0; a < beams.size(); a++) {
            for (int b = a + 1; b < beams.size(); b++) {
                if (opposite(beams.get(a).source(), beams.get(b).source())
                        && opposite(beams.get(a).sink(), beams.get(b).sink())) {
                    actual.add(1 << a | 1 << b);
                }
            }
        }
        assertEquals(expected, actual);
        var candidates = groups(tier, beams.size(), 2);
        assertEquals(expected.size(), candidates.size());
        for (int pair : expected) assertTrue(candidates.contains(new Group(1, pair)));
    }

    private static boolean opposite(BlockPos a, BlockPos b) {
        return a.getX() == -b.getX() && a.getY() == -b.getY() && a.getZ() == -b.getZ();
    }

    @ParameterizedTest
    @EnumSource(Tier.class)
    void everyPartialLayerOffersOnlyFullyUnlockedMasks(Tier tier) {
        int width = tier == Tier.STANDARD ? 6 : 8;
        int slots = switch (tier) {
            case STANDARD -> 6;
            case AB -> 24;
            case O -> 96;
        };
        int[] singles = width == 6 ? new int[]{1, 2, 4, 8, 16, 32} : new int[]{1, 2, 4, 8, 16, 32, 64, 128};
        int[] pairs = width == 6 ? new int[]{0x05, 0x0A, 0x30} : new int[]{0x09, 0x12, 0x24, 0xC0};
        for (int unlocked = 0; unlocked <= slots; unlocked++) {
            checkGroups(tier, unlocked, width, 1, singles);
            checkGroups(tier, unlocked, width, 2, pairs);
            if (tier == Tier.O) {
                checkGroups(tier, unlocked, width, 4, 0x1B, 0x2D, 0xC9, 0x36, 0xD2, 0xE4);
                checkGroups(tier, unlocked, width, 8, 0xFF);
            }
        }
    }

    private static void checkGroups(Tier tier, int unlocked, int width, int count, int... masks) {
        var expected = new HashSet<Group>();
        for (int first = 0; first < unlocked; first += width) {
            int enabled = Math.min(unlocked - first, width);
            for (int mask : masks) {
                if (mask < (1 << enabled)) expected.add(new Group(1 + first / width, mask));
            }
        }
        var candidates = groups(tier, unlocked, count);
        String label = tier + " / " + unlocked + " / " + count;
        assertEquals(expected.size(), candidates.size(), label);
        assertEquals(expected, Set.copyOf(candidates), label);
    }

    @Test
    void fourBeamOrdersMayShareALayerOnlyAsComplementaryPairs() {
        var choices = groups(Tier.O, 8, 4);
        assertEquals(6, choices.size());
        int validPairs = 0;
        for (var first : choices) {
            for (var second : choices) {
                boolean complementary = (first.mask() ^ second.mask()) == 0xFF;
                var mixed = new Plan("P", List.of(loop("stellar_confinement", first), loop("chaos", second)));
                assertEquals(complementary, valid(mixed, Tier.O, 8));
                assertEquals(complementary, valid(plan("chaos", first, second), Tier.O, 8));
                if (complementary) validPairs++;
            }
        }
        assertEquals(6, validPairs);
        assertTrue(valid(plan("chaos", new Group(1, 0x1B), new Group(2, 0x1B)), Tier.O, 16));
        assertFalse(valid(plan("chaos", new Group(1, 0x0F)), Tier.O, 8));
        assertFalse(valid(plan("chaos", new Group(1, 0x1B)), Tier.AB, 24));
    }

    private static Order loop(String id, Group... groups) {
        return new Order(id, List.of(groups), Policy.LOOP, 0, 0L);
    }

    private static Plan plan(String id, Group... groups) {
        return new Plan("P", List.of(loop(id, groups)));
    }

    @Test
    void planBoundsRejectCrossTierOrdersAndLockedOrOverlappingSlots() {
        assertTrue(valid(plan("refractory_metals", new Group(1, 1)), Tier.STANDARD, 1));
        assertFalse(valid(plan("unknown", new Group(1, 1)), Tier.O, 96));
        assertFalse(valid(plan("superheavy_alloys", new Group(1, 1)), Tier.STANDARD, 6));
        assertTrue(valid(plan("superheavy_alloys", new Group(1, 1)), Tier.AB, 1));
        assertTrue(valid(plan("dwarf_matter", new Group(1, 0x05)), Tier.STANDARD, 3));
        assertFalse(valid(plan("dwarf_matter", new Group(1, 0x05)), Tier.STANDARD, 2));
        assertFalse(valid(plan("dwarf_matter", new Group(1, 0x05)), Tier.AB, 8));
        assertFalse(valid(plan("dwarf_matter", new Group(1, 0x09)), Tier.STANDARD, 6));
        assertTrue(valid(plan("cosmic_matter", new Group(3, 0xC0)), Tier.AB, 24));
        assertFalse(valid(plan("cosmic_matter", new Group(3, 0xC0)), Tier.AB, 23));
        assertFalse(valid(plan("cosmic_matter", new Group(4, 0x09)), Tier.AB, 24));
        assertFalse(valid(plan("spacetime_torrent", new Group(1, 0xFF)), Tier.AB, 24));
        assertTrue(valid(plan("spacetime_torrent", new Group(12, 0xFF)), Tier.O, 96));
        assertFalse(valid(plan("spacetime_torrent", new Group(12, 0xFF)), Tier.O, 95));
        assertFalse(valid(plan("spacetime_torrent", new Group(1, 0x7F)), Tier.O, 96));
        var single = loop("armor", new Group(1, 0x01));
        var overlap = loop("dwarf_matter", new Group(1, 0x09));
        assertFalse(valid(new Plan("P", List.of(single, overlap)), Tier.O, 96));
        assertFalse(valid(plan("armor", new Group(1, 1), new Group(1, 1)), Tier.O, 96));
    }

    @Test
    void masksAreValidatedByShapeInsteadOfBitCountAlone() {
        var pairs = Set.of(0x09, 0x12, 0x24, 0xC0);
        var quads = Set.of(0x1B, 0x2D, 0xC9, 0x36, 0xD2, 0xE4);
        for (int mask = 1; mask <= 255; mask++) {
            var group = new Group(1, mask);
            assertEquals(Integer.bitCount(mask) == 1, valid(plan("armor", group), Tier.O, 8));
            assertEquals(pairs.contains(mask), valid(plan("dwarf_matter", group), Tier.O, 8));
            assertEquals(quads.contains(mask), valid(plan("stellar_confinement", group), Tier.O, 8));
            assertEquals(mask == 0xFF, valid(plan("cosmic_torrent", group), Tier.O, 8));
        }
    }

    @Test
    void loopAndFiniteTargetsAndProductBoundsAreDistinct() {
        for (var policy : Policy.values()) {
            long target = policy == Policy.LOOP ? 0 : 1;
            assertTrue(valid(single(policy, 0, target), Tier.STANDARD, 1));
            assertFalse(valid(single(policy, 0, 1 - target), Tier.STANDARD, 1));
            assertFalse(valid(single(policy, 0, -1L), Tier.STANDARD, 1));
            assertFalse(valid(single(policy, -1, target), Tier.STANDARD, 1));
            assertFalse(valid(single(policy, 17, target), Tier.STANDARD, 1));
        }
        assertTrue(valid(single(Policy.AMOUNT, 16, 10_000_000_000_000L), Tier.STANDARD, 1));
    }

    private static Plan single(Policy policy, int product, long target) {
        var order = new Order("rare_earths", List.of(new Group(1, 1)), policy, product, target);
        return new Plan("P", List.of(order));
    }

    @Test
    void namesAndEmptyOrdersAreCheckedAtThePlanBoundary() {
        var orders = List.of(loop("armor", new Group(1, 1)));
        assertTrue(valid(new Plan("A".repeat(24), orders), Tier.O, 96));
        assertFalse(valid(null, Tier.O, 96));
        assertFalse(valid(new Plan("P", orders), null, 96));
        assertFalse(valid(new Plan(null, orders), Tier.O, 96));
        assertTrue(valid(new Plan("🌟", orders), Tier.O, 96));
        for (String name : List.of(" ", "", "a\nb", "A".repeat(25), "§kX", String.valueOf((char) 0xD800))) {
            assertFalse(valid(new Plan(name, orders), Tier.O, 96));
        }
        assertFalse(valid(new Plan("P", List.of()), Tier.O, 96));
        assertFalse(valid(plan("armor"), Tier.O, 96));
        assertFalse(valid(new Plan("P", orders), Tier.STANDARD, 0));
        assertFalse(valid(new Plan("P", orders), Tier.STANDARD, 7));
        assertFalse(valid(new Plan("P", orders), Tier.O, 97));
        assertFalse(valid(single(null, 0, 1), Tier.STANDARD, 1));
        assertFalse(valid(plan(null, new Group(1, 1)), Tier.STANDARD, 1));
    }

    @ParameterizedTest
    @EnumSource(Tier.class)
    void presetsAreAlwaysLegalAtTheirAdvertisedUnlockCount(Tier tier) {
        int slots = HelioliftTariff.of(tier).getSlots();
        for (int unlocked = 0; unlocked <= slots; unlocked++) {
            var plans = HelioliftProgram.presets(tier, unlocked);
            var names = new HashSet<String>();
            if (unlocked >= (tier == Tier.STANDARD ? 3 : 4)) names.add("超并行仓");
            if (unlocked >= 24) names.add("递归逆转");
            if (tier == Tier.O && unlocked == 96) names.add("日相地脉");
            if (tier == Tier.O && unlocked >= 8) names.add("星门基座");
            assertEquals(names.size(), plans.size());
            for (var preset : plans) {
                assertTrue(names.remove(preset.name()));
                assertTrue(valid(preset, tier, unlocked), tier + " " + unlocked + " " + preset.name());
                if (preset.name().equals("星门基座")) {
                    checkBatch(preset.orders().getFirst(), "spacetime_torrent", unlocked / 8, 625);
                }
            }
        }
    }

    @Test
    void unsupportedWidthsLayersAndMaskBitsAreRejectedWithoutIndexingOutsideTheShell() {
        for (int width : new int[]{-1, 0, 3, 5, 6, 7, 9}) assertTrue(groups(Tier.O, 96, width).isEmpty());
        for (var tier : List.of(Tier.STANDARD, Tier.AB)) {
            int unlocked = HelioliftTariff.of(tier).getSlots();
            assertTrue(groups(tier, unlocked, 4).isEmpty());
            assertTrue(groups(tier, unlocked, 8).isEmpty());
        }
        assertTrue(groups(null, 8, 1).isEmpty());
        assertTrue(groups(Tier.O, -1, 1).isEmpty());
        assertTrue(groups(Tier.O, 97, 1).isEmpty());
        assertTrue(HelioliftProgram.presets(Tier.AB, 25).isEmpty());
        for (int layer : new int[]{-1, 0, 13, Integer.MAX_VALUE}) {
            assertFalse(valid(plan("armor", new Group(layer, 1)), Tier.O, 96));
        }
        for (int mask : new int[]{-1, 0, 256, 257, Integer.MIN_VALUE}) {
            assertFalse(valid(plan("armor", new Group(1, mask)), Tier.O, 96));
        }
        assertEquals(0, new Group(1, 0x05).first(6));
        assertEquals(4, new Group(1, 0x30).first(6));
        assertEquals(22, new Group(3, 0xC0).first(8));
        assertEquals(90, new Group(12, 0xE4).first(8));
        assertEquals(95, new Group(12, 0x80).first(8));
    }

    @Test
    void allNinetySixIndependentSlotsAreUsableAndPlansHaveNoMutableAliases() {
        var available = groups(Tier.O, 96, 1);
        var orders = new ArrayList<Order>();
        for (var group : available) orders.add(loop("armor", group));
        var plan = new Plan("P", orders);
        orders.add(loop("armor", available.getFirst()));
        assertEquals(96, plan.orders().size());
        assertTrue(valid(plan, Tier.O, 96));
        assertFalse(valid(plan, Tier.O, 95));
        assertFalse(valid(new Plan("P", orders), Tier.O, 96));
        var groups = new ArrayList<>(available);
        var single = new Order("armor", groups, Policy.LOOP, 0, 0);
        groups.add(available.getFirst());
        assertTrue(valid(new Plan("P", List.of(single)), Tier.O, 96));
        assertFalse(valid(plan("armor", groups.toArray(Group[]::new)), Tier.O, 96));
        assertThrows(UnsupportedOperationException.class, single.groups()::clear);
        assertThrows(UnsupportedOperationException.class, plan.orders()::clear);
    }

    @Test
    void amountUsesTheSelectedProductWithCeilingDivisionWithoutLongOverflow() {
        var process = HelioliftRecipe.find("spacetime_torrent");
        assertNotNull(process);
        var ring = List.of(new Group(1, 0xFF));
        for (long target : new long[]{1, 9_216_000_000L, 9_216_000_001L, 5_760_000_000_000L, Long.MAX_VALUE}) {
            var order = new Order("spacetime_torrent", ring, Policy.AMOUNT, 1, target);
            assertTrue(valid(new Plan("P", List.of(order)), Tier.O, 8));
            assertEquals(Math.ceilDiv(target, 9_216_000_000L), order.batches(process));
            assertFalse(order.inventory());
        }
        for (var policy : List.of(Policy.STOCK, Policy.PRIORITY)) {
            var order = new Order("spacetime_torrent", ring, policy, 0, 10_000_000_000_000L);
            assertTrue(order.inventory());
            assertEquals(Long.MAX_VALUE, order.batches(process));
        }
    }

    @Test
    void equipmentPresetsEncodeTheRequiredBatchRatiosAndPhysicalMasks() {
        var firstPair = preset(Tier.STANDARD, 3, "超并行仓");
        checkBatch(firstPair.orders().getFirst(), "dwarf_matter", 1, 1);
        assertEquals(List.of(new Group(1, 0x05)), firstPair.orders().getFirst().groups());
        checkBatch(preset(Tier.STANDARD, 6, "超并行仓").orders().getFirst(), "dwarf_matter", 3, 3);

        var array = preset(Tier.AB, 24, "递归逆转");
        assertEquals(2, array.orders().size());
        checkBatch(array.orders().getFirst(), "cosmic_matter", 10, 10);
        checkBatch(array.orders().getLast(), "dense_matter", 2, 2);
        assertEquals(List.of(new Group(3, 0x24), new Group(3, 0xC0)), array.orders().getLast().groups());

        var crystallizer = preset(Tier.O, 96, "日相地脉");
        assertEquals(2, crystallizer.orders().size());
        checkBatch(crystallizer.orders().getFirst(), "stellar_confinement", 8, 8);
        checkBatch(crystallizer.orders().getLast(), "chaos", 16, 16);
        for (int layer = 1; layer <= 12; layer++) {
            var groups = crystallizer.orders().get(layer <= 4 ? 0 : 1).groups();
            assertTrue(groups.contains(new Group(layer, 0x1B)));
            assertTrue(groups.contains(new Group(layer, 0xE4)));
        }

        var base = preset(Tier.O, 96, "星门基座");
        assertEquals(1, base.orders().size());
        var order = base.orders().getFirst();
        checkBatch(order, "spacetime_torrent", 12, 625);
        assertEquals(53, Math.ceilDiv(order.target(), order.groups().size()));
        assertEquals(1, order.target() % order.groups().size());
    }

    @Test
    void unifiedPresetsFollowTheBranchGraphAndKeepStableDisplayKeys() {
        assertEquals(-1, HelioliftProgram.presetIndex("基础粉料"));
        assertEquals(-1, HelioliftProgram.presetIndex("My @hl/foundry"));
        assertEquals(-1, HelioliftProgram.presetIndex(null));
        assertTrue(HelioliftProgram.presets(Tier.STANDARD, 6, 0).isEmpty());
        assertTrue(HelioliftProgram.presets(Tier.O, 7, 0).isEmpty());
        assertEquals(7, Node.MAINS.size());
        assertEquals(14, Node.SPECIALTIES.size());
        for (int slots : HelioliftUpgrades.MILESTONES) {
            // Exhaust the original seven bits at every milestone, not the Cartesian product with 14 side nodes.
            for (int mask = 0; mask < 128; mask++) checkFrontier(slots, mask);
            for (int bad : new int[]{-1, Integer.MIN_VALUE, 1 << 21, (1 << 21) | 127})
                assertTrue(HelioliftProgram.presets(Tier.O, slots, bad).isEmpty());
        }
        for (var node : Node.MAINS) assertEquals(4 + node.ordinal(), HelioliftProgram.guideIndex(node));
        var old = HelioliftProgram.presets(Tier.O, 96, 127).subList(0, 12);
        var all = HelioliftProgram.presets(Tier.O, 96, (1 << 21) - 1);
        assertEquals(26, all.size());
        assertEquals(HelioliftProgram.presets(Tier.O, 96), all.subList(0, 4));
        assertEquals(old, all.subList(0, 12));
        assertEquals(List.of("@hl/foundry", "@hl/panels", "@hl/supplies", "@hl/trusses",
                "@hl/seals", "@hl/cores", "@hl/torrents", "@hl/restock"),
                old.subList(4, 12).stream().map(Plan::name).toList());
        assertThrows(UnsupportedOperationException.class, all::clear);
    }

    private static void checkFrontier(int slots, int mask) {
        var plans = HelioliftProgram.presets(Tier.O, slots, mask);
        if (!HelioliftUpgrades.consistent(slots, mask)) {
            assertTrue(plans.isEmpty());
            return;
        }
        var keys = new ArrayList<Integer>();
        for (var plan : plans) {
            assertTrue(valid(plan, Tier.O, slots), plan.name());
            assertTrue(HelioliftUpgrades.allowed(plan, slots, mask), plan.name());
            int key = HelioliftProgram.presetIndex(plan.name());
            assertTrue(key >= 0 && key < 26 && (keys.isEmpty() || keys.getLast() < key), plan.name());
            keys.add(key);
        }
        for (var node : Node.values())
            assertEquals(node.available(slots, mask), keys.contains(HelioliftProgram.guideIndex(node)), node.name());
        assertEquals(Node.SPACETIME.finished(mask), keys.contains(11));
    }

    @Test
    void specialtyGuidesUseStableNamesAndOneDisjointBatchOfEveryRecipeAtTheFirstLegalCapacity() {
        int[] beams = {1, 1, 1, 1, 2, 2, 1, 1, 2, 2, 4, 4, 8, 8};
        int[] slots = {6, 8, 6, 8, 8, 24, 24, 24, 24, 48, 48, 48, 96, 96};
        int starts = 0;
        for (int i = 0; i < slots.length; i++) {
            var node = Node.SPECIALTIES.get(i);
            var id = node.name().toLowerCase(java.util.Locale.ROOT);
            assertEquals(12 + i, HelioliftProgram.guideIndex(node));
            assertEquals(slots[i], node.slots());
            int before = ancestors(node);
            int after = before | node.bit();
            assertTrue(HelioliftUpgrades.consistent(slots[i], after), id);
            checkFrontier(slots[i], before);
            checkFrontier(slots[i], after);
            for (var parent : node.parents()) {
                int orphan = after ^ parent.bit();
                assertFalse(HelioliftUpgrades.consistent(slots[i], orphan), id);
                assertTrue(HelioliftProgram.presets(Tier.O, slots[i], orphan).isEmpty(), id);
            }
            var plan = HelioliftProgram.presets(Tier.O, slots[i], before).stream()
                    .filter(p -> p.name().equals("@hl/" + id)).findFirst().orElseThrow();
            assertEquals(i < 10 ? 2 : 1, plan.orders().size());
            for (int j = 0; j < plan.orders().size(); j++) {
                var order = plan.orders().get(j);
                checkBatch(order, id + (j == 0 ? "_a" : "_b"), 1, 1);
                assertEquals(beams[i], Integer.bitCount(order.groups().getFirst().mask()));
                starts += beams[i];
            }
        }
        assertEquals(52, starts);
    }

    private static int ancestors(Node node) {
        int result = 0;
        for (var parent : node.parents()) result |= parent.bit() | ancestors(parent);
        return result;
    }

    @Test
    void aSingleStabilizerCanCommissionAllSeventeenNewProcessesInOrder() {
        var f = new HelioliftIndustrialFixture(Tier.O);
        int mask = 0;
        var ids = new ArrayList<String>();
        f.link.inputs.put(HelioliftProgram.STABILIZER, 1L);
        f.link.inputs.put(HelioliftProgram.MATRIX, 14L);
        f.link.inputs.put(HelioliftProgram.COIL, 1L);
        f.link.inputs.put(HelioliftProgram.SYNC, 1L);
        for (var node : Node.MAINS) {
            int key = HelioliftProgram.guideIndex(node);
            var plan = HelioliftProgram.presets(Tier.O, node.slots(), mask).stream()
                    .filter(p -> HelioliftProgram.presetIndex(p.name()) == key).findFirst().orElseThrow();
            for (var order : plan.orders()) {
                assertEquals(node, HelioliftUpgrades.nodeOf(HelioliftRecipe.find(order.recipe())));
                checkBatch(order, order.recipe(), 1, 1);
                ids.add(order.recipe());
            }
            f.start(plan);
            for (int tick = 1; tick < HelioliftTariff.DURATION; tick++) f.tick(f.s.site.all);
            assertEquals(mask, HelioliftUpgrades.completed(f.s.industry));
            f.tick(f.s.site.all);
            assertEquals(HelioliftAccount.Mode.PAUSED, f.s.mode());
            mask |= node.bit();
            assertEquals(mask, HelioliftUpgrades.completed(f.s.industry));
        }
        assertEquals(HelioliftRecipe.all().stream().skip(23).limit(17).sorted(Comparator.comparing(HelioliftUpgrades::nodeOf))
                .map(HelioliftRecipe::id).toList(), ids);
        assertEquals(51, f.star.done());
        assertEquals(9, f.s.industry.credit());
        assertEquals(51 * HelioliftProgram.water(Tier.O), f.link.taken.get(HelioliftProgram.WATER));
        assertEquals(51 * HelioliftProgram.CWU * HelioliftTariff.DURATION, f.link.computed);
        assertTrue(f.link.inputs.values().stream().allMatch(left -> left == 0));
        assertEquals(f.ledger.save(), HelioliftLedger.load(f.ledger.save()).save());
    }

    @Test
    void missingTrussSampleDoesNotBlockArmorOrConsumeTheTrussCalibration() {
        var f = new HelioliftIndustrialFixture(Tier.O);
        int mask = HelioliftUpgrades.Node.SEPARATION.bit() | HelioliftUpgrades.Node.SMELTING.bit();
        var plan = HelioliftProgram.presets(Tier.O, 24, mask).stream()
                .filter(p -> HelioliftProgram.presetIndex(p.name()) == 7).findFirst().orElseThrow();
        String sample = "gtceu:astraltitanium_frame";
        f.link.inputs.put(sample, 0L);
        f.link.cwu = HelioliftProgram.CWU;
        f.start(plan);
        for (int tick = 0; tick <= HelioliftTariff.DURATION; tick++) f.tick(f.s.site.all);
        assertEquals(1, f.star.done());
        assertEquals(List.of("dwarf_armor"), f.s.industry.calibrated());
        assertEquals(1L, f.link.taken.get(HelioliftProgram.MATRIX));
        assertFalse(f.link.taken.containsKey(sample));
        f.link.inputs.put(sample, 64L);
        for (int tick = 0; tick < HelioliftTariff.DURATION; tick++) f.tick(f.s.site.all);
        assertEquals(2, f.star.done());
        assertEquals(64L, f.link.taken.get(sample));
        assertEquals(2L, f.link.taken.get(HelioliftProgram.MATRIX));
        assertEquals(HelioliftAccount.Mode.PAUSED, f.s.mode());
    }

    @Test
    void restockingUsesIndependentProductsAndWaitsWhenTheNetworkIsUnavailable() {
        var f = new HelioliftIndustrialFixture(Tier.O);
        var plan = HelioliftProgram.presets(Tier.O, 96, 127).get(11);
        assertEquals(11, HelioliftProgram.presetIndex(plan.name()));
        var products = new ArrayList<String>();
        for (var order : plan.orders()) {
            assertEquals(Policy.PRIORITY, order.policy());
            var output = HelioliftRecipe.find(order.recipe()).outputs().get(order.product());
            assertEquals(output.amount(), order.target());
            products.add(output.id());
            f.link.sent.put(output.id(), order.target());
        }
        assertEquals(List.of("gtceu:sodium_potassium", "gtceu:mutated_living_solder", "gtceu:infinity"), products);
        f.start(plan);
        f.tick(f.s.site.all);
        f.link.sent.remove(products.get(1));
        f.link.offlineStock = true;
        f.tick(f.s.site.all);
        assertEquals(0, f.link.debits);
        assertTrue(f.link.taken.isEmpty());
        f.link.offlineStock = false;
        for (int tick = 0; tick <= HelioliftTariff.DURATION; tick++) f.tick(f.s.site.all);
        assertEquals(2, f.star.done());
        assertEquals(HelioliftTariff.DURATION, f.link.debits);
        assertEquals(plan.orders().get(1).target(), f.link.sent.get(products.get(1)));
        assertEquals(Set.of("matrix_feed"), f.s.industry.totals.completed.keySet());
        f.link.sent.remove(products.get(1));
        for (int tick = 0; tick <= HelioliftTariff.DURATION; tick++) f.tick(f.s.site.all);
        assertEquals(4, f.star.done());
        assertEquals(1L, f.link.taken.get(HelioliftProgram.MATRIX));
        assertEquals(1_000L, f.link.taken.get(products.get(1)));
    }

    private static Plan preset(Tier tier, int unlocked, String name) {
        return HelioliftProgram.presets(tier, unlocked).stream().filter(plan -> plan.name().equals(name))
                .findFirst().orElseThrow();
    }

    private static void checkBatch(Order order, String id, int groups, long target) {
        assertEquals(id, order.recipe());
        assertEquals(groups, order.groups().size());
        assertEquals(Policy.BATCHES, order.policy());
        assertEquals(0, order.product());
        assertEquals(target, order.target());
        assertEquals(target, order.batches(HelioliftRecipe.find(id)));
    }
}
