package com.shanhai.client.fluid;

import com.shanhai.ShanhaiMod;
import com.shanhai.client.jei.ShanhaiJeiRuntime;
import com.shanhai.common.reality.ShanhaiRealityFluidTable;
import com.shanhai.fluid.ShanhaiRealityFluids;

import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.forge.ForgeTypes;
import mezz.jei.api.runtime.IIngredientManager;
import mezz.jei.api.runtime.IJeiRuntime;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * <b>让 32 个「现实流体」及其桶在 JEI 里也享受「没被自定义过就藏起来」的待遇</b> ——
 * 与现实物品（{@code ShanhaiItemJeiHide}）同一套语义。
 *
 * <h2>为什么必须有这一条（2026-11-28 用户原话）</h2>
 * > 「那个现实流体没有像现实物品一样自动隐藏+显示，现在这个现实流体是自动全部显示的」
 *
 * <p>后果不只是"列表里多 32 格"：它们全部出现在 JEI 的流体页，
 * 鼠标只要在那一格上停一下，JEI 就会求"这个流体的作弊物品"（{@code FluidIngredientHelper#getCheatItemStack}）
 * → 触发 {@code ForgeFlowingFluid#getBucket()} → 崩溃（见 {@link ShanhaiRealityFluids} 的类注释）。
 * 所以隐藏既是体验对齐，也是**减少踩到桶那条路的面积**。
 *
 * <h2>判据（唯一真源）</h2>
 * {@link ShanhaiRealityFluidTable.Entry#customized()} —— 名字 / tint / 贴图任一项改过就算"被自定义过"。
 * <ul>
 *   <li>**没自定义过** ⇒ 从 JEI 移除（流体 + 它对应的桶）；</li>
 *   <li>**自定义过** ⇒ 在 JEI 里（若之前被移除过则加回）。</li>
 * </ul>
 * 这与现实物品完全一致：那张表里"没动过的格子"不写进文件，也不该出现在 JEI。
 *
 * <h2>机制（照抄 {@code ShanhaiItemJeiHide} 已经实机验过的那一套）</h2>
 * <ul>
 *   <li>每 {@link #POLL_TICKS} tick 读一次表（表的读侧本来就有节流）⇒ 玩家在面板里一改，
 *       最迟 1 秒后 JEI 就跟着变，<b>不需要 /reload</b>；</li>
 *   <li>用 {@code IIngredientManager#removeIngredientsAtRuntime / addIngredientsAtRuntime}
 *       配合 {@code APPLIED} 台账做差集 ⇒ **稳态一次 JEI API 都不调**；</li>
 *   <li>{@link IJeiRuntime} 换了对象（JEI 重建 / 换世界 / 资源重载）⇒ 台账作废，重新同步一轮；</li>
 *   <li>JEI 没装或还没就绪 ⇒ 直接 return，下一拍再试（不抛、不刷屏）。</li>
 * </ul>
 *
 * <h2>两条诚实边界</h2>
 * <ol>
 *   <li>**只动 JEI 的 ingredient 列表**，不动 {@code ForgeRegistries.FLUIDS} / {@code ITEMS}
 *       —— 玩家已经搭好的机器、存档里的流体、配方匹配全都不受影响；</li>
 *   <li>{@code addIngredientsAtRuntime} 的固有语义是"把东西塞进 JEI"，
 *       所以如果一个本不该出现的流体被我们加回了，那是这个 API 的锅，不是判定错了
 *       （与物品那条同源的已知语义）。</li>
 * </ol>
 */
@Mod.EventBusSubscriber(modid = ShanhaiMod.MOD_ID, value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ShanhaiRealityFluidJeiHide {

    private static final String PREFIX = ShanhaiRealityFluidTable.PREFIX;

    /** 轮询周期（tick）。20 = 每秒一次；稳态代价为 0（差集为空时一次 JEI API 都不调）。 */
    public static final int POLL_TICKS = 20;

    /** 已经<b>从 JEI 移除过</b>的流体格号（0 基）= 我们欠 JEI 的"该拿掉了"。 */
    private static final Set<Integer> APPLIED_FLUID = new LinkedHashSet<>();

    /** 已经<b>从 JEI 移除过</b>的桶格号（0 基）。与上面分开记账：两者是不同的 ingredient 类型。 */
    private static final Set<Integer> APPLIED_BUCKET = new LinkedHashSet<>();

    /** 最近一次成功拿到 {@link IJeiRuntime} 的那个对象（换了 = JEI 重建过 ⇒ 台账作废）。 */
    private static volatile Object lastRuntime;

    private static int tickCounter;
    private static int totalRemoved;
    private static int totalRestored;
    private static String lastLine = "reality_fluid_jei_hide_init（还没跑过）";

    private ShanhaiRealityFluidJeiHide() {}

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (++tickCounter < POLL_TICKS) {
            return;
        }
        tickCounter = 0;
        try {
            sync();
        } catch (Throwable t) {
            ShanhaiMod.LOGGER.warn("{} jei_hide_sync_failed err={}（下一拍再试）", PREFIX, t.toString());
        }
    }

    /** 只打一次：把「桶」这个物品在注册表里到底是什么类打出来（排查 BucketItem 崩溃链用）。 */
    private static boolean bucketClassDumped = false;

    private static void dumpBucketClassOnce() {
        if (bucketClassDumped) {
            return;
        }
        bucketClassDumped = true;
        try {
            final ResourceLocation id = new ResourceLocation("shanhai", "reality_fluid_1_bucket");
            final Item it = ForgeRegistries.ITEMS.getValue(id);
            ShanhaiMod.LOGGER.info("{} bucket_class id={} present={} class={}", PREFIX, id,
                    Boolean.valueOf(it != null), (it == null ? "<null>" : it.getClass().getName()));
        } catch (Throwable t) {
            ShanhaiMod.LOGGER.warn("{} bucket_class_probe_failed err={}", PREFIX, t.toString());
        }
    }

    /** 一拍：读表 → 算差集 → 对 JEI 移除/加回（流体与桶各一轮）。 */
    private static void sync() {
        // 客户端那份表由服务端同步过来（FluidSyncMessage → applyFromJsonString）；
        // ensureLoaded 幂等，本地单人环境也直接读磁盘那份。
        ShanhaiRealityFluidTable.ensureLoaded();
        dumpBucketClassOnce();

        final IJeiRuntime rt = ShanhaiJeiRuntime.runtime();
        if (rt == null) {
            return;                                  // JEI 没装 / 还没就绪
        }
        if (rt != lastRuntime) {
            // JEI 重建过（换世界 / 资源重载）⇒ 它那份列表是全新的，之前移除的不存在了 ⇒ 台账作废
            if (lastRuntime != null && !(APPLIED_FLUID.isEmpty() && APPLIED_BUCKET.isEmpty())) {
                ShanhaiMod.LOGGER.info("{} jei_hide_runtime_changed -> 台账作废（JEI 重建过）"
                        + " old_fluid={} old_bucket={}", PREFIX, APPLIED_FLUID.size(), APPLIED_BUCKET.size());
            }
            lastRuntime = rt;
            APPLIED_FLUID.clear();
            APPLIED_BUCKET.clear();
        }

        final IIngredientManager im;
        try {
            im = rt.getIngredientManager();
        } catch (Throwable t) {
            return;
        }

        // ---- 目标集合：**没被自定义过**的格号 ----
        final Set<Integer> wantHidden = new LinkedHashSet<>();
        for (int i = 0; i < ShanhaiRealityFluidTable.SLOT_COUNT; i++) {
            if (!isCustomized(i)) {
                wantHidden.add(i);
            }
        }

        int removed = 0;
        int restored = 0;

        // ---- 流体：ForgeTypes.FLUID_STACK（JEI 把流体放在 Forge 侧，VanillaTypes 只有 ITEM_STACK）----
        for (int i : wantHidden) {
            if (APPLIED_FLUID.contains(i)) {
                continue;
            }
            final FluidStack st = fluidStackOf(i);
            if (st == null) {
                continue;
            }
            try {
                im.removeIngredientsAtRuntime(ForgeTypes.FLUID_STACK, List.of(st));
                APPLIED_FLUID.add(i);
                removed++;
            } catch (Throwable t) {
                ShanhaiMod.LOGGER.warn("{} jei_hide_fluid_remove_failed slot={} err={}（下一拍再试）",
                        PREFIX, i + 1, t.toString());
            }
        }
        final List<Integer> fluidBack = new ArrayList<>(APPLIED_FLUID);
        for (int i : fluidBack) {
            if (wantHidden.contains(i)) {
                continue;
            }
            final FluidStack st = fluidStackOf(i);
            if (st == null) {
                APPLIED_FLUID.remove(i);
                continue;
            }
            try {
                im.addIngredientsAtRuntime(ForgeTypes.FLUID_STACK, List.of(st));
                APPLIED_FLUID.remove(i);
                restored++;
            } catch (Throwable t) {
                ShanhaiMod.LOGGER.warn("{} jei_hide_fluid_restore_failed slot={} err={}（下一拍再试）",
                        PREFIX, i + 1, t.toString());
            }
        }

        // ---- 桶：VanillaTypes.ITEM_STACK（与 ShanhaiItemJeiHide 用的是同一个类型，但集合不重叠） ----
        for (int i : wantHidden) {
            if (APPLIED_BUCKET.contains(i)) {
                continue;
            }
            final ItemStack st = bucketStackOf(i);
            if (st == null) {
                continue;
            }
            try {
                im.removeIngredientsAtRuntime(VanillaTypes.ITEM_STACK, List.of(st));
                APPLIED_BUCKET.add(i);
                removed++;
            } catch (Throwable t) {
                ShanhaiMod.LOGGER.warn("{} jei_hide_bucket_remove_failed slot={} err={}（下一拍再试）",
                        PREFIX, i + 1, t.toString());
            }
        }
        final List<Integer> bucketBack = new ArrayList<>(APPLIED_BUCKET);
        for (int i : bucketBack) {
            if (wantHidden.contains(i)) {
                continue;
            }
            final ItemStack st = bucketStackOf(i);
            if (st == null) {
                APPLIED_BUCKET.remove(i);
                continue;
            }
            try {
                im.addIngredientsAtRuntime(VanillaTypes.ITEM_STACK, List.of(st));
                APPLIED_BUCKET.remove(i);
                restored++;
            } catch (Throwable t) {
                ShanhaiMod.LOGGER.warn("{} jei_hide_bucket_restore_failed slot={} err={}（下一拍再试）",
                        PREFIX, i + 1, t.toString());
            }
        }

        if (removed > 0 || restored > 0) {
            totalRemoved += removed;
            totalRestored += restored;
            lastLine = "jei_hide slots=" + ShanhaiRealityFluidTable.SLOT_COUNT
                    + " 未自定义=" + wantHidden.size()
                    + " 已隐藏(流体)=" + APPLIED_FLUID.size()
                    + " 已隐藏(桶)=" + APPLIED_BUCKET.size()
                    + " 本轮移除=" + removed + " 本轮加回=" + restored
                    + " 累计移除=" + totalRemoved + " 累计加回=" + totalRestored;
            // 判据行：玩家在面板里改一格 ⇒ 1 秒内应看到本轮移除/加回变化
            ShanhaiMod.LOGGER.info("{} {}", PREFIX, lastLine);
        }
    }

    /** 这一格是否被玩家自定义过（名字 / tint / 贴图任一项改过）。 */
    private static boolean isCustomized(int slot) {
        final ShanhaiRealityFluidTable.Entry e = ShanhaiRealityFluidTable.entry(slot);
        return e != null && e.customized();
    }

    /** 该格的流体栈；注册表还没填充/拿不到 ⇒ {@code null}（跳过，不猜）。 */
    private static FluidStack fluidStackOf(int slot) {
        try {
            final Fluid f = ShanhaiRealityFluids.fluid(slot);
            if (f == null) {
                return null;
            }
            return new FluidStack(f, 1000);          // 1000 mB = 1 桶，JEI 列表里显示的量无关紧要
        } catch (Throwable t) {
            return null;
        }
    }

    /** 该格对应的桶（{@code <fluidId>_bucket}）；没注册 ⇒ {@code null}。 */
    private static ItemStack bucketStackOf(int slot) {
        try {
            final ResourceLocation fluidId = ShanhaiRealityFluidTable.fluidId(slot);
            final ResourceLocation bucketId =
                    new ResourceLocation(fluidId.getNamespace(), fluidId.getPath() + "_bucket");
            final Item item = ForgeRegistries.ITEMS.getValue(bucketId);
            if (item == null) {
                return null;
            }
            return new ItemStack(item);
        } catch (Throwable t) {
            return null;
        }
    }

    /** 一行读数（给自检/命令用；未跑过时返回 init 文案）。 */
    public static String statsLine() {
        return lastLine;
    }
}
