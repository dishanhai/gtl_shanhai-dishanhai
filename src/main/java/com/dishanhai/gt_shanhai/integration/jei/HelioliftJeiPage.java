package com.dishanhai.gt_shanhai.integration.jei;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftEnergy;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Pace;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftRecipe;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftRecipe.Family;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftTariff;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftUpgrades;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftUpgrades.Node;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumFuel;
import mezz.jei.api.recipe.RecipeIngredientRole;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.resources.ResourceLocation;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** One complete beam group. Prices scale with beam count, but the catalogue already quotes group outputs. */
record HelioliftJeiPage(HelioliftRecipe recipe, List<Slot> slots, Quote quote,
                        List<Label> labels, List<Component> details, Map<Slot, Component> sampleHints) {
    private static final String PREFIX = "gt_shanhai.heliolift.jei.";
    static final int WIDTH = 196;
    static final int HEADER_HEIGHT = 44;

    enum Use {
        WATER, STABILIZER, INSTALLED, MATRIX, SAMPLE, OUTPUT;

        RecipeIngredientRole role() {
            return switch (this) {
                case INSTALLED -> RecipeIngredientRole.CATALYST;
                case OUTPUT -> RecipeIngredientRole.OUTPUT;
                default -> RecipeIngredientRole.INPUT;
            };
        }
    }

    record Slot(Use use, ResourceLocation id, boolean fluid, long amount, int x, int y) {
        Slot(Use use, String id, boolean fluid, long amount, int x, int y) {
            this(use, new ResourceLocation(id), fluid, amount, x, y);
        }

        String count() { return format(amount); }
    }

    record Quote(BigInteger power, long water, long cwu) {}

    static String format(long amount) { return String.format(Locale.ROOT, "%,d", amount); }
    static int height(Family family) { return family == Family.SEPARATION ? 116 : 147; }

    static HelioliftJeiPage of(HelioliftRecipe recipe) {
        int beams = recipe.beams();
        var quote = new Quote(HelioliftEnergy.UNIFIED_PER_SLOT.multiply(BigInteger.valueOf(beams)),
                Math.multiplyExact(HelioliftProgram.water(Tier.O), beams),
                Math.multiplyExact(HelioliftProgram.CWU, beams));

        var slots = new ArrayList<Slot>();
        slots.add(new Slot(Use.WATER, HelioliftProgram.WATER, true, quote.water(), 6, 46));
        slots.add(new Slot(Use.STABILIZER, HelioliftProgram.STABILIZER, false, 1, 103, 46));
        boolean separate = recipe.family() == Family.SEPARATION;
        if (!separate) {
            slots.add(new Slot(Use.INSTALLED, HelioliftProgram.COIL, false, 1, 6, 76));
            if (recipe.family() == Family.RING) {
                slots.add(new Slot(Use.INSTALLED, HelioliftProgram.SYNC, false, 1, 26, 76));
            }
            slots.add(new Slot(Use.MATRIX, HelioliftProgram.MATRIX, false, 1, 58, 76));
        }
        for (int i = 0; i < recipe.outputs().size(); i++) {
            var product = recipe.outputs().get(i);
            if (separate) {
                slots.add(new Slot(Use.OUTPUT, product.id(), product.fluid(), product.amount(),
                        10 + i % 9 * 20, 76 + i / 9 * 20));
            } else {
                slots.add(new Slot(Use.SAMPLE, product.id(), product.fluid(), HelioliftProgram.sample(product),
                        82 + i * 20, 76));
                slots.add(new Slot(Use.OUTPUT, product.id(), product.fluid(), product.amount(),
                        6 + i % 2 * 96, 107 + i / 2 * 20));
            }
        }
        var node = HelioliftUpgrades.nodeOf(recipe);
        var title = Component.translatable(recipe.translationKey());
        var nodeName = Component.translatable(node.key());
        var unlock = text("node", nodeName, node.slots());
        var parents = node.parents().isEmpty() ? text("root") : text("parents",
                ComponentUtils.formatList(node.parents(), parent -> Component.translatable(parent.key())));
        var supply = beams < 4 ? text("supply", beams, "OpV") : text("supply", beams / 4, "MAX");
        var rates = text("rates", MillenniumFuel.format(quote.power()), format(quote.cwu()));
        var labels = new ArrayList<Label>();
        labels.add(new Label(title, 6, 3, 184, true, true));
        // Keep the threshold separate so a long translated name can never displace it.
        labels.add(new Label(nodeName, 6, 13, 66, false, true));
        labels.add(new Label(text("threshold", node.slots()), 75, 13, 48, false));
        labels.add(new Label(text("duration", beams, Pace.BASE.ticksPerBatch()), 125, 13, 67, false));
        labels.add(new Label(parents, 6, 23, 140, false, true));
        labels.add(new Label(supply, 148, 23, 44, true));
        labels.add(new Label(rates, 6, 33, node.specialty() ? 140 : 184, false));
        if (node.specialty()) labels.add(new Label(text("unified"), 148, 33, 44, true));
        addSlotLabels(labels, recipe, slots, quote);

        var details = new ArrayList<Component>();
        details.add(title);
        if (node.specialty()) details.add(text("route", Component.translatable(node.main().key())));
        details.add(unlock);
        details.add(parents);
        if (!node.parents().isEmpty()) details.add(text("complete"));
        details.add(text("batch", supply, beams, Pace.BASE.ticksPerBatch()));
        details.add(text("links", Pace.MILLENNIUM.ticksPerBatch(), Pace.BOTH.ticksPerBatch()));
        details.add(rates);
        details.add(text(node.specialty() ? "unified_costs" : "costs"));
        return new HelioliftJeiPage(recipe, List.copyOf(slots), quote, List.copyOf(labels), List.copyOf(details), Map.of());
    }

    private record Candidate(HelioliftRecipe recipe, Slot slot) {}

    /** Index just the installed catalogue after registry filtering. Keep the original JEI page order. */
    static List<HelioliftJeiPage> linkSamples(List<HelioliftJeiPage> visible) {
        var index = new HashMap<ResourceLocation, List<Candidate>>();
        // Prefer the earliest threshold, breaking ties in catalogue order.
        visible.stream().sorted(Comparator.comparingInt(p -> HelioliftUpgrades.nodeOf(p.recipe).slots()))
                .forEachOrdered(page -> {
                    for (var slot : page.slots) {
                        if (slot.use == Use.SAMPLE || slot.use == Use.OUTPUT) {
                            index.computeIfAbsent(slot.id, id -> new ArrayList<>()).add(new Candidate(page.recipe, slot));
                        }
                    }
                });
        return visible.stream().map(page -> page.withHints(index)).toList();
    }

    // A producer must be a strict prerequisite. Same-node alternatives and parallel branches
    // cannot send players back to this very recipe to obtain its first sample.
    private static boolean precedes(Node producer, Node consumer) {
        for (var parent : consumer.parents()) {
            if (parent == producer || precedes(producer, parent)) return true;
        }
        return false;
    }

    private HelioliftJeiPage withHints(Map<ResourceLocation, List<Candidate>> index) {
        var here = HelioliftUpgrades.nodeOf(recipe);
        var hints = new HashMap<Slot, Component>();
        for (var slot : slots) {
            if (slot.use != Use.SAMPLE && slot.use != Use.OUTPUT) continue;
            boolean sample = slot.use == Use.SAMPLE;
            for (var candidate : index.get(slot.id)) {
                var other = candidate.slot;
                if (other.use == slot.use || other.fluid != slot.fluid) continue;
                var there = HelioliftUpgrades.nodeOf(candidate.recipe);
                if (!(sample ? precedes(there, here) : precedes(here, there))) continue;
                var name = Component.translatable(candidate.recipe.translationKey());
                if (!here.specialty() && there.specialty()) name.append(" · ").append(text("unified"));
                hints.put(slot, sample ? text("slot.reuse", name) :
                        text("slot.reserve", name, quantity(other.fluid, other.amount)));
                break;
            }
        }
        return new HelioliftJeiPage(recipe, slots, quote, labels, details, Map.copyOf(hints));
    }

    List<Component> tooltip(Slot slot) {
        var result = new ArrayList<Component>(3);
        result.add(description(slot));
        if (slot.use == Use.SAMPLE) result.add(text("slot.external"));
        var hint = sampleHints.get(slot);
        if (hint != null) result.add(hint);
        return List.copyOf(result);
    }

    static Component description(Slot slot) {
        return switch (slot.use()) {
            case WATER -> text("slot.water", quantity(true, slot.amount()));
            case STABILIZER -> text("slot.stabilizer", HelioliftTariff.PACK);
            case INSTALLED -> text("slot.installed");
            case MATRIX -> text("slot.matrix");
            case SAMPLE -> text("slot.sample", quantity(slot.fluid(), slot.amount()));
            case OUTPUT -> text("slot.output", quantity(slot.fluid(), slot.amount()));
        };
    }

    private static Component quantity(boolean fluid, long amount) {
        return fluid ? text("volume", format(amount)) :
                Component.translatable("gt_shanhai.heliolift.ui.production.unit.items", format(amount));
    }

    static Component text(String key, Object... values) {
        return Component.translatable(PREFIX + key, values);
    }

    record Label(Component text, int x, int y, int width, boolean heading, boolean abbreviate) {
        Label(Component text, int x, int y, int width, boolean heading) {
            this(text, x, y, width, heading, false);
        }
    }

    private static void addSlotLabels(List<Label> labels, HelioliftRecipe recipe, List<Slot> slots, Quote quote) {
        labels.add(new Label(text("volume", format(quote.water())), 25, 50, 74, false));
        labels.add(new Label(text("maintenance", HelioliftTariff.PACK), 122, 50, 70, false));
        var first = recipe.outputs().getFirst();
        if (recipe.family() == Family.SEPARATION) {
            labels.add(new Label(text("each", quantity(first.fluid(), first.amount())), 6, 65, 184, true));
        } else {
            labels.add(new Label(text("installed"), 6, 65, 46, true));
            labels.add(new Label(text("calibrate", quantity(first.fluid(), HelioliftProgram.sample(first))),
                    54, 65, 139, true));
            labels.add(new Label(text(first.fluid() ? "fluids" : "items"), 6, 95, 184, true));
            for (var slot : slots) {
                if (slot.use() == Use.OUTPUT) {
                    labels.add(new Label(Component.literal(slot.count()), slot.x() + 19, slot.y() + 4, 72, false));
                }
            }
        }
    }
}
