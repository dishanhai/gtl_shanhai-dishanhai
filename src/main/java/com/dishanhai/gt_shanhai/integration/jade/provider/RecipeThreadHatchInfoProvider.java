package com.dishanhai.gt_shanhai.integration.jade.provider;

// Author: dishanhai
import com.dishanhai.gt_shanhai.api.machine.IRecipeThreadDisplay;
import com.dishanhai.gt_shanhai.common.machine.part.HatchGuide;
import com.dishanhai.gt_shanhai.common.machine.part.RecipeThreadHatchPartMachine;
import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialOmegaEngineModuleBase;
import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialThreadScheduler;
import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.feature.IRecipeLogicMachine;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiController;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import org.gtlcore.gtlcore.utils.NumberUtils;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;
import snownee.jade.api.ui.IElement;

/** 山海：配方執行緒倉本體 Jade 顯示（能力開關、槽內執行緒物、批次容量、連接控制器與匯總在途狀態）。 */
public enum RecipeThreadHatchInfoProvider implements IBlockComponentProvider, IServerDataProvider<BlockAccessor> {
    INSTANCE;

    private static final ResourceLocation UID = new ResourceLocation("gt_shanhai", "recipe_thread_hatch_info");
    private static final String DATA_KEY = "recipeThreadHatch";

    public static String getDataKey() {
        return DATA_KEY;
    }

    @Override
    public ResourceLocation getUid() {
        return UID;
    }

    @Override
    public void appendServerData(CompoundTag data, BlockAccessor accessor) {
        if (accessor == null || !(accessor.getLevel() instanceof ServerLevel level) || accessor.isFakeBlock()
                || !(accessor.getBlockEntity() instanceof MetaMachineBlockEntity holder)
                || holder.isRemoved() || holder.getLevel() != level || !holder.getBlockPos().equals(accessor.getPosition())
                || !(holder.getMetaMachine() instanceof RecipeThreadHatchPartMachine hatch)) return;

        CompoundTag tag = new CompoundTag();
        tag.putBoolean("enabled", hatch.isRecipeThreadsEnabled());
        tag.putLong("capacity", hatch.getRecipeThreadCapacity());

        ItemStack stack = hatch.getThreadSlot().getStackInSlot(0);
        if (!stack.isEmpty()) {
            tag.put("item", boosterIcon(stack));
            tag.putInt("itemCount", stack.getCount());
            tag.putLong("itemBoost", PrimordialOmegaEngineModuleBase.getRecipeThreadBoostForStack(stack));
        }

        var owners = hatch.gtShanhai$getJadeControllerPositions();
        tag.putInt("owners", owners.size());
        var samples = new Samples();
        for (var pos : owners) {
            var owner = HatchJadeData.loadedMachine(level, pos);
            if (owner instanceof IMultiController controller && controller.isFormed()
                    && owner instanceof IRecipeLogicMachine machine
                    && machine.getRecipeLogic() instanceof IRecipeThreadDisplay display
                    && display.isRecipeThreadDisplayAvailable()) {
                samples.add(display.getRecipeThreadDisplay(0, 0));
            }
        }
        samples.writeTo(tag);
        data.put(DATA_KEY, tag);
    }

    // The booster contract only uses the item ID and count. Never copy the slot's NBT or Forge capabilities.
    static CompoundTag boosterIcon(ItemStack stack) {
        var icon = new CompoundTag();
        icon.putString("id", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        icon.putByte("Count", (byte) stack.getCount());
        return icon;
    }

    static final class Samples {
        private int sampled;
        private long running, waiting, reserved, parallel;
        private boolean independent;

        void add(CompoundTag snapshot) {
            if (snapshot == null || !snapshot.contains("running", Tag.TAG_INT) || snapshot.getInt("running") < 0
                    || !snapshot.contains("waiting", Tag.TAG_INT) || snapshot.getInt("waiting") < 0
                    || !snapshot.contains("reserved", Tag.TAG_LONG) || snapshot.getLong("reserved") < 0
                    || !snapshot.contains("parallelCapacity", Tag.TAG_LONG) || snapshot.getLong("parallelCapacity") < 0
                    || snapshot.contains("independentRecipePools") && !HatchJadeData.flag(snapshot, "independentRecipePools")) {
                return;
            }
            sampled++;
            // NativeRecipeThreadRuntime has one shared pool and omits this flag. Primordial modules set it explicitly.
            independent |= snapshot.getBoolean("independentRecipePools");
            running = saturatedAdd(running, snapshot.getInt("running"));
            waiting = saturatedAdd(waiting, snapshot.getInt("waiting"));
            reserved = saturatedAdd(reserved, snapshot.getLong("reserved"));
            parallel = saturatedAdd(parallel, snapshot.getLong("parallelCapacity"));
        }

        void writeTo(CompoundTag tag) {
            tag.putInt("sampled", sampled);
            if (sampled == 0) return;
            tag.putBoolean("independent", independent);
            tag.putLong("running", running);
            tag.putLong("waiting", waiting);
            tag.putLong("reserved", reserved);
            tag.putLong("parallel", parallel);
        }
    }

    @Override
    public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
        if (accessor == null || !accessor.getServerData().contains(DATA_KEY)) return;
        CompoundTag data = accessor.getServerData().getCompound(DATA_KEY);
        if (data.isEmpty()) return;

        var helper = tooltip.getElementHelper();
        tooltip.add(helper.text(Component.translatable("gt_shanhai.recipe_threads.ui.title")));
        tooltip.add(helper.text(Component.translatable("gt_shanhai.recipe_threads.ui.state",
                Component.translatable(data.getBoolean("enabled")
                        ? "gt_shanhai.recipe_threads.enabled"
                        : "gt_shanhai.recipe_threads.disabled"))));
        tooltip.add(helper.text(Component.translatable("gt_shanhai.recipe_threads.ui.capacity",
                capacityText(data.getLong("capacity")))));

        if (data.contains("item", 10)) {
            ItemStack stack = ItemStack.of(data.getCompound("item"));
            IElement icon = stack.isEmpty() ? null : helper.smallItem(stack);
            Component itemLine = Component.translatable("gt_shanhai.recipe_threads.jade.item",
                    stack.getHoverName(),
                    data.getInt("itemCount"),
                    boostText(data.getLong("itemBoost")));
            if (icon != null) {
                tooltip.add(new PrimordialRecipeThreadText(itemLine, helper.text(itemLine), icon));
            } else {
                tooltip.add(helper.text(itemLine));
            }
        } else {
            tooltip.add(helper.text(Component.translatable("gt_shanhai.recipe_threads.jade.item_empty")));
        }

        tooltip.add(helper.text(Component.translatable("gt_shanhai.recipe_threads.ui.owners",
                data.getInt("owners"))));
        if (!hasSamples(data)) return;
        Component activity = Component.translatable("gt_shanhai.recipe_threads.ui.activity",
                NumberUtils.formatLong(data.getLong("running")), NumberUtils.formatLong(data.getLong("waiting")));
        tooltip.add(helper.text(describeSample(data, activity)));
        // Keep the original seven rows for a legacy server that predates both sample fields.
        boolean legacy = !data.contains("sampled") && !data.contains("independent");
        if (!legacy && !hasSharedPool(data)) return;
        tooltip.add(helper.text(Component.translatable("gt_shanhai.recipe_threads.ui.parallel",
                NumberUtils.formatLong(data.getLong("reserved")),
                capacityText(data.getLong("parallel")))));
    }

    static Component describeSample(CompoundTag data, Component value) {
        return data.contains("sampled", Tag.TAG_INT) && data.getInt("sampled") < data.getInt("owners")
                ? HatchGuide.text("jade.partial", value) : value;
    }

    static boolean hasSharedPool(CompoundTag data) {
        return hasSamples(data) && data.contains("sampled", Tag.TAG_INT)
                && data.getInt("sampled") == data.getInt("owners")
                && HatchJadeData.flag(data, "independent") && !data.getBoolean("independent");
    }

    static boolean hasSamples(CompoundTag data) {
        if (!data.contains("owners", Tag.TAG_INT) || data.getInt("owners") <= 0) return false;
        if (data.contains("sampled")) {
            if (!data.contains("sampled", Tag.TAG_INT) || data.getInt("sampled") <= 0
                    || data.getInt("sampled") > data.getInt("owners")) return false;
        } else if (data.getLong("running") == 0 && data.getLong("waiting") == 0
                && data.getLong("reserved") == 0 && data.getLong("parallel") == 0) {
            // Older servers also sent four zeros when none of the controllers supplied a snapshot.
            return false;
        }
        return data.contains("running", Tag.TAG_LONG) && data.getLong("running") >= 0
                && data.contains("waiting", Tag.TAG_LONG) && data.getLong("waiting") >= 0
                && data.contains("reserved", Tag.TAG_LONG) && data.getLong("reserved") >= 0
                && data.contains("parallel", Tag.TAG_LONG) && data.getLong("parallel") >= 0;
    }

    private static Object capacityText(long capacity) {
        return capacity == Long.MAX_VALUE
                ? Component.translatable("gt_shanhai.primordial.threads.unlimited")
                : NumberUtils.formatLong(capacity);
    }

    static boolean unlimitedBoost(long boost) {
        return PrimordialThreadScheduler.threadCount(boost) == Long.MAX_VALUE;
    }

    private static Object boostText(long boost) {
        return unlimitedBoost(boost)
                ? Component.translatable("gt_shanhai.primordial.threads.unlimited")
                : "+" + NumberUtils.formatLong(boost);
    }

    private static long saturatedAdd(long a, long b) {
        return b <= 0L ? a : a > Long.MAX_VALUE - b ? Long.MAX_VALUE : a + b;
    }
}
