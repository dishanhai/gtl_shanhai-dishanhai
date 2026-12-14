package com.dishanhai.gt_shanhai.common.item;

import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.stacks.GenericStack;

import com.dishanhai.gt_shanhai.common.item.generator.PatternGeneratorRecipes;
import com.dishanhai.gt_shanhai.common.item.generator.PatternGeneratorScale;
import com.gregtechceu.gtceu.api.capability.recipe.FluidRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.api.recipe.ingredient.FluidIngredient;

import com.lowdragmc.lowdraglib.side.fluid.FluidStack;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.Level;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 山海样板生成工具写出的星律通配样板。
 * 放进星律样板总成的通配符母槽后，按记录的配方 ID 展开，不走材料通配符。
 */
public final class SelectedRecipePattern {

    public static final String TAG = "gt_shanhai_selected_recipes";
    /** 右键面板放入格写入的配方 ID。生成器原有配方不进这份名单，取出样板时只撤这些。 */
    public static final String MANUAL_TAG = "gt_shanhai_selected_recipe_manual";
    public static final String RECIPE_ID = "gt_shanhai_bundle_recipe";
    public static final int VERSION = 1;
    public static final int MAX_RECIPES = 4096;
    /** 悬停只列前几条，剩下的进右键面板。 */
    public static final int TOOLTIP_RECIPES = 8;
    /** 面板里每张都是真实样板槽，和工具箱预览同一量级，避免一次同步上千张。 */
    public static final int PREVIEW_LIMIT = 270;
    /** GUI 四个角各叠一个物品材质。 */
    public static final int CORNER_ICONS = 4;

    private SelectedRecipePattern() {}

    public record Contents(int scale, int outputScale, String recipeType, List<String> recipes) {}

    public record Expanded(IPatternDetails pattern, ItemStack stack, GTRecipe recipe) {}

    /** 终端搜索用：通配样板内全部配方的产物名与原料名，去重后保持配方顺序。 */
    public record SearchNames(Set<String> outputs, Set<String> inputs) {}

    public static ItemStack create(Contents contents) {
        CompoundTag tag = write(contents);
        if (tag == null || !tag.contains(TAG) || DShanhaiItems.SELECTED_RECIPE_PATTERN == null) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = new ItemStack(DShanhaiItems.SELECTED_RECIPE_PATTERN.get());
        stack.setTag(tag);
        return stack;
    }

    public static boolean isPattern(ItemStack stack) {
        if (stack == null || stack.isEmpty() || DShanhaiItems.SELECTED_RECIPE_PATTERN == null) return false;
        return stack.getItem() == DShanhaiItems.SELECTED_RECIPE_PATTERN.get() && read(stack.getTag()) != null;
    }

    public static boolean hasRecipeId(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        CompoundTag tag = stack.getTag();
        return tag != null && tag.contains(RECIPE_ID, Tag.TAG_STRING) && !tag.getString(RECIPE_ID).isEmpty();
    }

    @Nullable
    public static CompoundTag write(@Nullable Contents contents) {
        if (contents == null || contents.recipes() == null || contents.recipes().isEmpty()) return null;
        ListTag recipes = new ListTag();
        Set<String> seen = new HashSet<>();
        for (String id : contents.recipes()) {
            if (recipes.size() >= MAX_RECIPES) break;
            if (id == null || ResourceLocation.tryParse(id) == null || !seen.add(id)) continue;
            recipes.add(StringTag.valueOf(id));
        }
        if (recipes.isEmpty()) return null;
        String recipeType = contents.recipeType() == null ? "" : contents.recipeType();
        if (!recipeType.isEmpty() && ResourceLocation.tryParse(recipeType) == null) recipeType = "";
        CompoundTag data = new CompoundTag();
        data.putInt("version", VERSION);
        data.putInt("scale", PatternGeneratorScale.clamp(contents.scale()));
        data.putInt("outputScale", PatternGeneratorScale.clamp(contents.outputScale()));
        data.putString("recipeType", recipeType);
        data.put("recipes", recipes);
        CompoundTag root = new CompoundTag();
        root.put(TAG, data);
        return root;
    }

    @Nullable
    public static Contents read(@Nullable CompoundTag root) {
        if (root == null || !root.contains(TAG, Tag.TAG_COMPOUND)) return null;
        CompoundTag data = root.getCompound(TAG);
        if (data.getInt("version") != VERSION || !data.contains("recipes", Tag.TAG_LIST)) return null;
        ListTag recipes = data.getList("recipes", Tag.TAG_STRING);
        List<String> ids = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < recipes.size() && ids.size() < MAX_RECIPES; i++) {
            String id = recipes.getString(i);
            if (ResourceLocation.tryParse(id) == null || !seen.add(id)) continue;
            ids.add(id);
        }
        if (ids.isEmpty()) return null;
        return contents(data, List.copyOf(ids));
    }

    private static Contents contents(CompoundTag data, List<String> ids) {
        String recipeType = data.getString("recipeType");
        if (!recipeType.isEmpty() && ResourceLocation.tryParse(recipeType) == null) recipeType = "";
        return new Contents(PatternGeneratorScale.clamp(data.getInt("scale")),
                PatternGeneratorScale.clamp(data.getInt("outputScale")), recipeType, ids);
    }

    /**
     * 先信样板上的配方 ID，且样板内容仍覆盖这条配方；对不上再走原来的样板匹配。
     * 通配样板自身不参与，避免套娃。
     */
    @Nullable
    public static GTRecipe matchEncodedPattern(ItemStack pattern, @Nullable Level level) {
        if (pattern == null || pattern.isEmpty() || level == null || isPattern(pattern)) return null;
        try {
            if (!PatternDetailsHelper.isEncodedPattern(pattern)) return null;
        } catch (RuntimeException ignored) {
            return null;
        }
        String stored = PatternRecipeTypeHelper.readRecipeId(pattern);
        if (!stored.isEmpty()) {
            GTRecipe recipe = PatternRecipeTypeHelper.resolveRecipe(level, stored);
            if (recipe != null && recipe.id != null
                    && PatternRecipeTypeHelper.storedRecipeFitsPattern(pattern, level, recipe)) {
                return recipe;
            }
        }
        GTRecipe peeked = PatternRecipeTypeHelper.peekRecipe(pattern, level);
        return peeked == null || peeked.id == null ? null : peeked;
    }

    /**
     * 用放入格当前匹配到的配方 ID 改写通配样板。
     * 生成器写下的配方留在底稿里；只增删 {@link #MANUAL_TAG} 记录过的 ID。
     * 已有配方类型保持不动，空样板才按本次放入结果补类型。
     */
    public static void syncManualRecipes(@Nullable CompoundTag root, List<String> slotRecipeIds,
            List<String> slotTypes) {
        if (root == null) return;
        List<String> previousManual = readManualIds(root);
        Contents current = read(root);
        List<String> base = new ArrayList<>();
        int scale = 1;
        int outputScale = 1;
        String type = "";
        if (current != null) {
            base.addAll(current.recipes());
            scale = current.scale();
            outputScale = current.outputScale();
            type = current.recipeType();
            for (String manualId : previousManual) {
                base.remove(manualId);
            }
        }
        List<String> manualNow = new ArrayList<>();
        List<String> manualTypes = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        if (slotRecipeIds != null) {
            for (int i = 0; i < slotRecipeIds.size() && base.size() + manualNow.size() < MAX_RECIPES; i++) {
                String id = slotRecipeIds.get(i);
                if (!validRecipeId(id) || !seen.add(id) || base.contains(id)) {
                    continue;
                }
                manualNow.add(id);
                String slotType = slotTypes != null && i < slotTypes.size() ? slotTypes.get(i) : "";
                manualTypes.add(slotType == null ? "" : slotType);
            }
        }
        if (manualNow.isEmpty()) {
            root.remove(MANUAL_TAG);
        } else {
            ListTag manual = new ListTag();
            for (String id : manualNow) {
                manual.add(StringTag.valueOf(id));
            }
            root.put(MANUAL_TAG, manual);
        }
        List<String> merged = new ArrayList<>(base);
        merged.addAll(manualNow);
        if (merged.isEmpty()) {
            root.remove(TAG);
            return;
        }
        String nextType = type.isEmpty() ? singleRecipeType(manualTypes) : type;
        CompoundTag written = write(new Contents(scale, outputScale, nextType, merged));
        if (written == null) {
            root.remove(TAG);
            return;
        }
        root.put(TAG, written.getCompound(TAG));
    }

    /** 放入格写进 {@link #MANUAL_TAG} 的配方。生成器底稿不在这里。 */
    public static List<String> manualRecipeIds(@Nullable CompoundTag root) {
        if (root == null) return List.of();
        return List.copyOf(readManualIds(root));
    }

    /** 生成器写下、且没有被手动名单盖住的配方。顺序跟样板记录一致。 */
    public static List<String> generatedRecipeIds(@Nullable CompoundTag root) {
        if (root == null) return List.of();
        Contents contents = read(root);
        if (contents == null) return List.of();
        List<String> manual = readManualIds(root);
        if (manual.isEmpty()) return contents.recipes();
        Set<String> manualIds = new HashSet<>(manual);
        List<String> generated = new ArrayList<>();
        for (String id : contents.recipes()) {
            if (!manualIds.contains(id)) generated.add(id);
        }
        return List.copyOf(generated);
    }

    private static List<String> readManualIds(CompoundTag root) {
        if (!root.contains(MANUAL_TAG, Tag.TAG_LIST)) return List.of();
        ListTag list = root.getList(MANUAL_TAG, Tag.TAG_STRING);
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            String id = list.getString(i);
            if (validRecipeId(id)) ids.add(id);
        }
        return ids;
    }

    private static boolean validRecipeId(String id) {
        if (id == null || id.isBlank()) return false;
        ResourceLocation parsed = ResourceLocation.tryParse(id);
        return parsed != null && id.equals(parsed.toString());
    }

    private static String singleRecipeType(List<String> types) {
        String only = "";
        for (String type : types) {
            if (type == null || type.isEmpty() || ResourceLocation.tryParse(type) == null) continue;
            if (only.isEmpty()) {
                only = type;
            } else if (!only.equals(type)) {
                return "";
            }
        }
        return only;
    }

    /**
     * 按记录顺序取产出物品，跳过流体、空产出和重复物品，最多四个。
     * 只给客户端角标用，不编码 AE 样板。
     */
    public static List<ItemStack> cornerIcons(ItemStack bundle, @Nullable Level level) {
        Contents contents = bundle == null ? null : read(bundle.getTag());
        if (contents == null || level == null) return List.of();
        List<ItemStack> icons = new ArrayList<>(CORNER_ICONS);
        Set<Item> seen = new HashSet<>();
        for (String id : contents.recipes()) {
            if (icons.size() >= CORNER_ICONS) break;
            collectCornerIcons(level, id, icons, seen);
        }
        return List.copyOf(icons);
    }

    private static void collectCornerIcons(Level level, String id, List<ItemStack> icons, Set<Item> seen) {
        try {
            ResourceLocation key = ResourceLocation.tryParse(id);
            if (key == null || !(level.getRecipeManager().byKey(key).orElse(null) instanceof GTRecipe recipe)) {
                return;
            }
            List<Content> outputs = recipe.getOutputContents(ItemRecipeCapability.CAP);
            if (outputs == null) return;
            for (Content content : outputs) {
                if (icons.size() >= CORNER_ICONS) return;
                ItemStack icon = firstOutputStack(content);
                if (icon == null || icon.isEmpty() || isSelf(icon) || !seen.add(icon.getItem())) continue;
                icons.add(icon);
            }
        } catch (RuntimeException ignored) {
            // 单个配方读失败就跳过，不影响其余角标。
        }
    }

    @Nullable
    private static ItemStack firstOutputStack(@Nullable Content content) {
        if (content == null) return null;
        Ingredient ingredient = ItemRecipeCapability.CAP.of(content.getContent());
        if (ingredient == null || ingredient.isEmpty()) return null;
        ItemStack[] stacks = ingredient.getItems();
        if (stacks.length == 0 || stacks[0].isEmpty()) return null;
        ItemStack icon = stacks[0].copy();
        icon.setCount(1);
        return icon;
    }

    private static boolean isSelf(ItemStack stack) {
        return DShanhaiItems.SELECTED_RECIPE_PATTERN != null
                && stack.getItem() == DShanhaiItems.SELECTED_RECIPE_PATTERN.get();
    }

    public static List<String> tooltipIds(@Nullable Contents contents) {
        if (contents == null || contents.recipes() == null || contents.recipes().isEmpty()) return List.of();
        int shown = Math.min(TOOLTIP_RECIPES, contents.recipes().size());
        return List.copyOf(contents.recipes().subList(0, shown));
    }

    public static void appendTooltip(ItemStack stack, @Nullable Level level, List<Component> lines) {
        Contents contents = read(stack == null ? null : stack.getTag());
        if (contents == null) {
            lines.add(Component.translatable("tooltip.gt_shanhai.selected_recipe_pattern.empty")
                    .withStyle(ChatFormatting.GRAY));
            lines.add(Component.translatable("tooltip.gt_shanhai.selected_recipe_pattern.open")
                    .withStyle(ChatFormatting.DARK_GRAY));
            return;
        }
        List<Component> shown = new ArrayList<>();
        for (String id : tooltipIds(contents)) shown.add(describeRecipe(level, id));
        appendSummary(contents, contents.recipes().size(), shown, lines);
    }

    private static void appendSummary(Contents contents, int count, List<Component> shown, List<Component> lines) {
        lines.add(Component.translatable("tooltip.gt_shanhai.selected_recipe_pattern.use")
                .withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("tooltip.gt_shanhai.selected_recipe_pattern.count", count)
                .withStyle(ChatFormatting.AQUA));
        if (!contents.recipeType().isEmpty()) {
            ResourceLocation typeId = ResourceLocation.tryParse(contents.recipeType());
            if (typeId != null) {
                lines.add(Component.translatable("tooltip.gt_shanhai.selected_recipe_pattern.type",
                        Component.translatable(typeId.getNamespace() + "." + typeId.getPath()))
                        .withStyle(ChatFormatting.GRAY));
            }
        }
        lines.add(Component.translatable("tooltip.gt_shanhai.selected_recipe_pattern.scale",
                contents.scale(), PatternGeneratorScale.outputFactor(contents.scale(), contents.outputScale()))
                .withStyle(ChatFormatting.GRAY));
        lines.addAll(shown);
        int rest = count - shown.size();
        if (rest > 0) {
            lines.add(Component.translatable("tooltip.gt_shanhai.selected_recipe_pattern.more", rest)
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
        lines.add(Component.translatable("tooltip.gt_shanhai.selected_recipe_pattern.open")
                .withStyle(ChatFormatting.DARK_GRAY));
    }

    /** 右键面板用的只读样板。编码失败或配方已不在时给屏障，避免整张清单断掉。 */
    public static List<ItemStack> previewStacks(ItemStack bundle, @Nullable Level level, int limit) {
        return previewStacks(bundle, level, limit, false);
    }

    /**
     * @param generatedOnly 为真时跳过放入格写入的配方，只留生成器底稿
     */
    public static List<ItemStack> previewStacks(ItemStack bundle, @Nullable Level level, int limit,
            boolean generatedOnly) {
        Contents contents = bundle == null ? null : read(bundle.getTag());
        if (contents == null || level == null || limit <= 0) return List.of();
        List<String> ids = generatedOnly ? generatedRecipeIds(bundle.getTag()) : contents.recipes();
        List<ItemStack> stacks = new ArrayList<>();
        for (String id : ids) {
            if (stacks.size() >= limit) break;
            stacks.add(previewStack(id, contents, level));
        }
        return stacks;
    }

    private static ItemStack previewStack(String id, Contents contents, Level level) {
        try {
            ResourceLocation key = ResourceLocation.tryParse(id);
            if (key == null || !(level.getRecipeManager().byKey(key).orElse(null) instanceof GTRecipe recipe)) {
                return missing(id);
            }
            if (recipe.recipeType == null || recipe.recipeType.registryName == null) return missing(id);
            PatternGeneratorRecipes.Entry entry = PatternGeneratorRecipes.describe(recipe);
            if (entry.encodedOutputs().isEmpty()) return missing(id);
            ItemStack encoded = PatternGeneratorRecipes.encodeDefinition(entry, contents.scale(), contents.outputScale());
            if (encoded.isEmpty()) return missing(id);
            encoded.getOrCreateTag().putString(RECIPE_ID, recipe.id.toString());
            encoded.setHoverName(Component.literal(recipe.id.toString()));
            return encoded;
        } catch (RuntimeException ignored) {
            return missing(id);
        }
    }

    private static ItemStack missing(String id) {
        ItemStack stack = new ItemStack(Items.BARRIER);
        stack.setHoverName(Component.translatable("gui.gt_shanhai.selected_recipe_pattern.missing", id));
        return stack;
    }

    private static Component describeRecipe(@Nullable Level level, String id) {
        ResourceLocation key = ResourceLocation.tryParse(id);
        return describeRecipe(id, level != null && key != null
                && level.getRecipeManager().byKey(key).orElse(null) instanceof GTRecipe recipe ? recipe : null);
    }

    private static Component describeRecipe(String id, @Nullable GTRecipe recipe) {
        Component output = recipe == null ? null : firstItemName(recipe.getOutputContents(ItemRecipeCapability.CAP));
        if (recipe != null && output == null) output = firstFluidName(recipe.getOutputContents(FluidRecipeCapability.CAP));
        if (output == null) return Component.literal(id).withStyle(ChatFormatting.DARK_GRAY);
        return output.copy().append(Component.literal(" " + id).withStyle(ChatFormatting.DARK_GRAY));
    }

    @Nullable
    private static Component firstItemName(@Nullable List<Content> contents) {
        if (contents == null) return null;
        for (Content content : contents) {
            if (content == null) continue;
            Ingredient ingredient = ItemRecipeCapability.CAP.of(content.getContent());
            if (ingredient == null || ingredient.isEmpty()) continue;
            ItemStack[] stacks = ingredient.getItems();
            if (stacks.length == 0 || stacks[0].isEmpty()) continue;
            return stacks[0].getHoverName();
        }
        return null;
    }

    @Nullable
    private static Component firstFluidName(@Nullable List<Content> contents) {
        if (contents == null) return null;
        for (Content content : contents) {
            if (content == null) continue;
            FluidIngredient ingredient = FluidRecipeCapability.CAP.of(content.getContent());
            if (ingredient == null || ingredient.isEmpty()) continue;
            FluidStack[] stacks = ingredient.getStacks();
            if (stacks.length == 0 || stacks[0].isEmpty()) continue;
            return stacks[0].getDisplayName();
        }
        return null;
    }

    public static List<Expanded> expand(ItemStack bundle, @Nullable Level level) {
        List<Expanded> expanded = new ArrayList<>();
        var candidates = iterateExpansion(bundle, level);
        while (candidates.hasNext()) {
            Expanded one = candidates.next();
            if (one != null) expanded.add(one);
        }
        return expanded;
    }

    /** Each step examines one stored recipe ID, including IDs that no longer resolve. */
    public static Iterator<Expanded> iterateExpansion(ItemStack bundle, @Nullable Level level) {
        Contents contents = bundle == null ? null : read(bundle.getTag());
        if (contents == null || level == null) return Collections.emptyIterator();
        return contents.recipes().stream().map(id -> expandOne(id, contents, level)).iterator();
    }

    /**
     * Cloud catalog classification. Each next() consumes one stored row, even if it is invalid,
     * duplicated, no longer registered or already represented by an eligible recipe of the same type.
     * A null iterator means this is not a selected-recipe pattern.
     */
    @Nullable
    public static Iterator<String> iterateCloudRecipeTypes(ItemStack stack, @Nullable Level level) {
        CloudCursor cursor = cloudCursor(stack);
        if (cursor == null) return null;
        if (level == null) return Collections.emptyIterator();
        return new Iterator<>() {
            private final Set<String> eligibleTypes = new HashSet<>();
            @Override public boolean hasNext() { return cursor.hasNext(); }

            @Override public String next() {
                var recipe = cursor.next(level, null);
                if (recipe == null || recipe.recipeType == null || recipe.recipeType.registryName == null) return null;
                String type = recipe.recipeType.registryName.toString();
                return !eligibleTypes.contains(type) && PatternGeneratorRecipes.canEncodeDefinition(recipe,
                        cursor.settings.scale(), cursor.settings.outputScale())
                        && eligibleTypes.add(type) ? type : null;
            }
        };
    }

    public static @Nullable CloudCursor cloudCursor(ItemStack stack) {
        return stack.isEmpty() || !isSelf(stack) ? null : new CloudCursor(stack.getTag());
    }

    /** One raw entry per advance, including duplicates and malformed IDs. Never forces a full read. */
    public static final class CloudCursor {
        private final ListTag ids;
        private final Contents settings;
        private final Set<String> seen = new HashSet<>();
        private int position;

        CloudCursor(@Nullable CompoundTag root) {
            var data = root == null ? new CompoundTag() : root.getCompound(TAG);
            ids = data.getInt("version") == VERSION ? data.getList("recipes", Tag.TAG_STRING) : new ListTag();
            settings = contents(data, List.of());
        }

        public boolean hasNext() { return position < ids.size() && seen.size() < MAX_RECIPES; }
        public int count() { return seen.size(); }
        public ItemStack encode(PatternGeneratorRecipes.Entry entry) {
            return PatternGeneratorRecipes.encodeDefinition(entry, settings.scale(), settings.outputScale());
        }
        public void appendTooltip(List<Component> shown, List<Component> lines) {
            appendSummary(settings, count(), shown, lines);
        }
        public @Nullable GTRecipe next(@Nullable Level level, @Nullable List<Component> shown) {
            if (!hasNext()) throw new java.util.NoSuchElementException();
            String id = ids.getString(position++);
            ResourceLocation key = ResourceLocation.tryParse(id);
            if (key == null || !seen.add(id)) return null;
            GTRecipe recipe = level != null && level.getRecipeManager().byKey(key).orElse(null) instanceof GTRecipe found
                    ? found : null;
            if (shown != null && shown.size() < TOOLTIP_RECIPES) shown.add(describeRecipe(id, recipe));
            return recipe;
        }
    }

    /** 只读配方内容取名，不编码样板。客户端终端搜索母槽时用，配方未同步到的条目直接略过。 */
    public static SearchNames searchNames(ItemStack bundle, @Nullable Level level) {
        Set<String> outputs = new LinkedHashSet<>();
        Set<String> inputs = new LinkedHashSet<>();
        Contents contents = bundle == null ? null : read(bundle.getTag());
        if (contents == null || level == null) return new SearchNames(outputs, inputs);
        for (String id : contents.recipes()) {
            ResourceLocation key = ResourceLocation.tryParse(id);
            if (key == null) continue;
            if (!(level.getRecipeManager().byKey(key).orElse(null) instanceof GTRecipe recipe)) continue;
            PatternGeneratorRecipes.Entry entry = PatternGeneratorRecipes.describe(recipe);
            collectNames(entry.encodedOutputs(), outputs);
            collectNames(entry.encodedInputs(), inputs);
        }
        return new SearchNames(outputs, inputs);
    }

    private static void collectNames(List<GenericStack> stacks, Set<String> names) {
        for (GenericStack stack : stacks) {
            if (stack != null) names.add(stack.what().getDisplayName().getString());
        }
    }

    @Nullable
    public static GTRecipe recipeOf(ItemStack patternStack, @Nullable Level level, String assignedTypeId) {
        if (!hasRecipeId(patternStack) || level == null) return null;
        ResourceLocation id = ResourceLocation.tryParse(patternStack.getTag().getString(RECIPE_ID));
        if (id == null) return null;
        if (!(level.getRecipeManager().byKey(id).orElse(null) instanceof GTRecipe recipe)) return null;
        if (assignedTypeId != null && !assignedTypeId.isEmpty()
                && (recipe.recipeType == null || recipe.recipeType.registryName == null
                || !assignedTypeId.equals(recipe.recipeType.registryName.toString()))) {
            return null;
        }
        return recipe;
    }

    @Nullable
    private static Expanded expandOne(String id, Contents contents, Level level) {
        ResourceLocation key = ResourceLocation.tryParse(id);
        if (key == null) return null;
        if (!(level.getRecipeManager().byKey(key).orElse(null) instanceof GTRecipe recipe)) return null;
        if (recipe.recipeType == null || recipe.recipeType.registryName == null) return null;
        PatternGeneratorRecipes.Entry entry = PatternGeneratorRecipes.describe(recipe);
        if (entry.encodedOutputs().isEmpty()) return null;
        ItemStack encoded;
        try {
            encoded = PatternGeneratorRecipes.encodeDefinition(entry, contents.scale(), contents.outputScale());
        } catch (RuntimeException ignored) {
            return null;
        }
        if (encoded.isEmpty()) return null;
        encoded.getOrCreateTag().putString(RECIPE_ID, recipe.id.toString());
        PatternRecipeTypeHelper.writeAuthoritativeRecipeType(encoded, recipe);
        IPatternDetails details = PatternDetailsHelper.decodePattern(encoded, level);
        if (details == null) return null;
        return new Expanded(details, encoded, recipe);
    }
}
