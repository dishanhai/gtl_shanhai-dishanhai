package com.dishanhai.gt_shanhai.common.machine.part.cloud;

import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.stacks.AmountFormat;
import appeng.api.stacks.GenericStack;
import appeng.core.localization.GuiText;
import appeng.crafting.pattern.AECraftingPattern;
import com.dishanhai.gt_shanhai.common.item.SelectedRecipePattern;
import com.dishanhai.gt_shanhai.common.item.WildcardPatternBridge;
import com.dishanhai.gt_shanhai.common.item.generator.PatternGeneratorRecipes;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.gtlcore.gtlcore.integration.ae2.pattern.PatternEncoderMetadata;
import org.gtlcore.gtlcore.integration.ae2.pattern.PatternQuickUploadMetadata;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** 山海：原件保持不動，只解碼一次供顯示和搜尋；母樣板僅編碼第一個可預覽配方。 */
record StellarCloudPatternPreview(ItemStack definition, Component title, List<Component> tooltip, String searchText,
                                  List<Component> searchNames, boolean originalIcon) {
    private static final String PREFIX = "gt_shanhai.cloud.";

    /** A session holds only unfinished rows. One advance costs one ID or one material, including hasNext(). */
    static final class Scan {
        private final ItemStack original;
        private final Component originalTitle;
        private final StringBuilder search = new StringBuilder();
        private final List<Component> lines = new ArrayList<>();
        private final List<Component> shown = new ArrayList<>();
        private final Set<Component> names = new LinkedHashSet<>();
        private SelectedRecipePattern.CloudCursor selected;
        private Iterator<IPatternDetails> wildcard;
        private ItemStack icon = ItemStack.EMPTY;
        private int recipes = 1;
        private boolean started, attempted, failed;

        Scan(ItemStack original) {
            this.original = original;
            originalTitle = original.getHoverName();
            addName(originalTitle);
        }

        private void addName(Component name) {
            if (!names.add(name)) return;
            if (!search.isEmpty()) search.append(' ');
            search.append(name.getString());
        }

        ItemStack icon() { return icon; }
        boolean titleMatches(String query) { return originalTitle.getString().toLowerCase(Locale.ROOT).contains(query); }

        private void start(Level level) {
            started = true;
            lines.add(tr("ui.original", originalTitle));
            PatternEncoderMetadata.readEncoder(original).ifPresent(encoder -> lines.add(
                    Component.translatable("tooltip.gtlcore.pattern_encoder", encoder.displayName())));
            var typeIds = PatternQuickUploadMetadata.readRecipeTypeIds(original);
            if (!typeIds.isEmpty()) {
                var types = Component.empty();
                boolean first = true;
                for (var id : typeIds) {
                    if (!first) types.append(", ");
                    types.append(PatternQuickUploadMetadata.recipeTypeName(id));
                    first = false;
                }
                lines.add(Component.translatable("tooltip.gtlcore.pattern_quick_upload_recipe_types", types));
            }
            selected = SelectedRecipePattern.cloudCursor(original);
            if (selected == null && WildcardPatternBridge.isWildcardPattern(original)) {
                recipes = 0;
                wildcard = WildcardPatternBridge.iterateExpansion(original, level);
            }
        }

        @Nullable StellarCloudPatternPreview advance(Level level) {
            try {
                if (!started) start(level);
                if (selected != null && selected.hasNext()) {
                    var recipe = selected.next(level, shown);
                    if (recipe != null) {
                        var entry = PatternGeneratorRecipes.describe(recipe);
                        for (var output : entry.encodedOutputs()) {
                            if (output == null) continue;
                            addName(output.what().getDisplayName());
                        }
                        if (!attempted && !entry.encodedOutputs().isEmpty()) {
                            attempted = true;
                            try { icon = selected.encode(entry); }
                            catch (RuntimeException malformed) { failed = true; }
                        }
                    }
                    if (selected.hasNext()) return null;
                    recipes = selected.count();
                    if (recipes > 0) selected.appendTooltip(shown, lines);
                    if (failed) {
                        lines.add(tr("ui.preview_unavailable"));
                        return result(original, originalTitle);
                    }
                } else if (wildcard != null && wildcard.hasNext()) {
                    var pattern = wildcard.next();
                    if (pattern != null) {
                        if (recipes++ == 0) icon = pattern.getDefinition().toStack();
                        for (var output : pattern.getOutputs()) addName(output.what().getDisplayName());
                    }
                    return null;
                }
                return finish(level);
            } catch (RuntimeException malformed) {
                lines.add(tr("ui.preview_unavailable"));
                return result(original, originalTitle);
            }
        }

        private StellarCloudPatternPreview finish(Level level) {
            ItemStack definition = icon.isEmpty() ? original : icon;
            Component title = originalTitle;
            IPatternDetails details = PatternDetailsHelper.decodePattern(definition, level, false);
            if (details != null && details.getOutputs().length > 0) {
                title = details.getPrimaryOutput().what().getDisplayName();
                if (recipes > 1) lines.add(tr("ui.pattern_count", recipes));
                lines.add(tr("ui.inputs", Component.empty()));
                for (var input : details.getInputs()) {
                    var alternatives = input.getPossibleInputs();
                    if (alternatives.length == 0) continue;
                    lines.add(ingredient(alternatives[0], input.getMultiplier()));
                }
                lines.add(tr("ui.outputs", Component.empty()));
                for (var output : details.getOutputs()) {
                    addName(output.what().getDisplayName());
                    lines.add(ingredient(output, 1));
                }
                if (details instanceof AECraftingPattern crafting) {
                    lines.add(GuiText.Substitute.text().copy().append(" ")
                            .append((crafting.canSubstitute ? GuiText.Yes : GuiText.No).text()));
                }
            } else lines.add(tr("ui.preview_unavailable"));
            return result(definition, title);
        }

        private StellarCloudPatternPreview result(ItemStack definition, Component title) {
            return new StellarCloudPatternPreview(definition.copy(), title, List.copyOf(lines),
                    search.toString().toLowerCase(Locale.ROOT), List.copyOf(names), definition == original);
        }
    }

    private static Component ingredient(GenericStack stack, long multiplier) {
        long amount;
        try { amount = Math.multiplyExact(stack.amount(), multiplier); }
        catch (ArithmeticException overflow) { amount = Long.MAX_VALUE; }
        return tr("ui.ingredient", stack.what().formatAmount(amount, AmountFormat.FULL), stack.what().getDisplayName());
    }

    private static Component tr(String suffix, Object... values) { return Component.translatable(PREFIX + suffix, values); }
}
