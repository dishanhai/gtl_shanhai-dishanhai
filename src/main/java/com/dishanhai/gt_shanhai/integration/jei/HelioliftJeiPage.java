package com.dishanhai.gt_shanhai.integration.jei;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftRecipe;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftRecipe.Family;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftTariff;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumFuel;
import mezz.jei.api.recipe.RecipeIngredientRole;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** One complete beam group. Prices scale with beam count, but the catalogue already quotes group outputs. */
record HelioliftJeiPage(HelioliftRecipe recipe, List<Slot> slots, List<Quote> quotes,
                        List<Label> labels) {
    private static final String PREFIX = "gt_shanhai.heliolift.jei.";
    static final int WIDTH = 196;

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

    record Quote(Tier tier, BigInteger power, long water, long cwu) {}

    static String format(long amount) { return String.format(Locale.ROOT, "%,d", amount); }
    static int height(Family family) { return family == Family.SEPARATION ? 116 : 147; }

    static HelioliftJeiPage of(HelioliftRecipe recipe) {
        var quotes = new ArrayList<Quote>();
        int beams = recipe.beams();
        for (var tier : Tier.values()) {
            if (tier.compareTo(recipe.minimum()) < 0) continue;
            quotes.add(new Quote(tier, HelioliftProgram.power(tier).multiply(BigInteger.valueOf(beams)),
                    Math.multiplyExact(HelioliftProgram.water(tier), beams),
                    Math.multiplyExact(HelioliftProgram.CWU, beams)));
        }

        var slots = new ArrayList<Slot>();
        slots.add(new Slot(Use.WATER, HelioliftProgram.WATER, true, quotes.getFirst().water(), 6, 42));
        slots.add(new Slot(Use.STABILIZER, HelioliftProgram.STABILIZER, false, 1, 103, 42));
        boolean separate = recipe.family() == Family.SEPARATION;
        if (!separate) {
            slots.add(new Slot(Use.INSTALLED, HelioliftProgram.COIL, false, 1, 6, 74));
            if (recipe.family() == Family.RING) {
                slots.add(new Slot(Use.INSTALLED, HelioliftProgram.SYNC, false, 1, 26, 74));
            }
            slots.add(new Slot(Use.MATRIX, HelioliftProgram.MATRIX, false, 1, 58, 74));
        }
        for (int i = 0; i < recipe.outputs().size(); i++) {
            var product = recipe.outputs().get(i);
            if (separate) {
                slots.add(new Slot(Use.OUTPUT, product.id(), product.fluid(), product.amount(),
                        10 + i % 9 * 20, 75 + i / 9 * 20));
            } else {
                slots.add(new Slot(Use.SAMPLE, product.id(), product.fluid(), HelioliftProgram.sample(product),
                        82 + i * 20, 74));
                slots.add(new Slot(Use.OUTPUT, product.id(), product.fluid(), product.amount(),
                        6 + i % 2 * 96, 107 + i / 2 * 20));
            }
        }
        return new HelioliftJeiPage(recipe, List.copyOf(slots), List.copyOf(quotes),
                labels(recipe, slots, quotes.getFirst()));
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

    static Component tier(Tier tier) {
        return Component.translatable("gt_shanhai.heliolift.ui.tier." + tier.name().toLowerCase(Locale.ROOT));
    }

    private static Component quantity(boolean fluid, long amount) {
        return fluid ? text("volume", format(amount)) :
                Component.translatable("gt_shanhai.heliolift.ui.production.unit.items", format(amount));
    }

    static Component text(String key, Object... values) {
        return Component.translatable(PREFIX + key, values);
    }

    record Label(Component text, int x, int y, int width, boolean heading) {}

    private static List<Label> labels(HelioliftRecipe recipe, List<Slot> slots, Quote minimum) {
        var labels = new ArrayList<Label>();
        labels.add(new Label(Component.translatable(recipe.translationKey()), 6, 4, 184, true));
        labels.add(new Label(text("batch", tier(recipe.minimum()), recipe.beams(), HelioliftTariff.DURATION),
                6, 16, 184, false));
        labels.add(new Label(text("rates", MillenniumFuel.format(minimum.power()), format(minimum.cwu())),
                6, 27, 184, false));
        labels.add(new Label(text("volume", format(minimum.water())), 26, 46, 72, false));
        labels.add(new Label(text("maintenance", HelioliftTariff.PACK), 123, 46, 67, false));
        var first = recipe.outputs().getFirst();
        if (recipe.family() == Family.SEPARATION) {
            labels.add(new Label(text("each", quantity(first.fluid(), first.amount())), 6, 63, 184, true));
        } else {
            labels.add(new Label(text("installed"), 6, 63, 46, true));
            labels.add(new Label(text("calibrate", quantity(first.fluid(), HelioliftProgram.sample(first))),
                    58, 63, 132, true));
            labels.add(new Label(text(first.fluid() ? "fluids" : "items"), 6, 95, 184, true));
            for (var slot : slots) {
                if (slot.use() == Use.OUTPUT) {
                    labels.add(new Label(Component.literal(slot.count()), slot.x() + 19, slot.y() + 4, 69, false));
                }
            }
        }
        return List.copyOf(labels);
    }
}
