package com.shanhai.fluid;

import com.shanhai.ShanhaiMod;
import com.shanhai.common.reality.ShanhaiRealityFluidTable;
import com.shanhai.registry.ShanhaiRegistration;
import com.tterrag.registrate.util.entry.FluidEntry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.fluids.ForgeFlowingFluid;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * 32 个「现实流体」占位流体的注册点：{@code shanhai:reality_fluid_1 … _32}。
 *
 * <h2>1. 照的是工程里既有的那条链（不是新基建）</h2>
 * 与 {@link ShanhaiFluids}（B2 批的 25 个流体）<b>同一条</b>：
 * 全工程唯一的 {@link ShanhaiRegistration#REGISTRATE}，调用它<b>继承自</b>
 * {@code AbstractRegistrate} 的 {@code fluid(...)}（{@code javap} 已核实存在这些重载：
 * {@code fluid(String, ResourceLocation, ResourceLocation, FluidBuilder$FluidTypeFactory)}）。
 * 每个 id 落进两个 Forge 原生注册表：
 * <pre>
 *   ForgeRegistries.FLUIDS        ← {@code shanhai:reality_fluid_N}（源 + 流动两态）
 *   ForgeRegistries.FLUID_TYPES   ← {@code shanhai:reality_fluid_N}（{@link ShanhaiRealityFluidType}）
 * </pre>
 *
 * <h2>2. 🔴 为什么这次必须显式 {@code noBlock() / noBucket()}</h2>
 * {@code FluidBuilder} 默认会给每个流体派生一个 {@code LiquidBlock} 与一个
 * {@code <id>_bucket} 桶物品（{@link ShanhaiFluids} 的类注释逐字写了这条：
 * {@code create(...)} 内部已串好 {@code defaultSource/defaultBlock/defaultBucket}）。
 * 而用户拍板的第一版范围是：<b>不做桶、不做流体方块、不进 JEI 独立条目、不生成到世界</b>。
 * ⇒ 这里把这两项关掉（{@code javap -c} 核实：{@code noBlock()/noBucket()} 只是把
 * {@code defaultBlock/defaultBucket} 置 {@code FALSE}，且在 {@code register()} 里被读取，
 * <b>不会</b>触发 {@code defaultBlock()} 那个 "Cannot set a default block…" 异常）。
 * <p>关掉之后的直接结果：注册表里<b>只有</b> FluidType + 源/流动两态流体，
 * 没有 LiquidBlock、没有 BucketItem ⇒ JEI / 创造栏不会多出 32 个桶；世界里也不会有方块形态。
 *
 * <h2>3. 贴图：注册期给的是"兜底"，真正显示的那张每次现读表</h2>
 * {@code fluid(id, still, flow, factory)} 里的两个 {@link ResourceLocation} 只是
 * {@code FluidBuilder} 的必填参数（默认工厂会用它们建贴图）。本类传的是<b>原版水</b>
 * （任何环境都存在），而真正的 still/flow 由
 * {@link com.shanhai.client.reality.ShanhaiRealityFluidClientExtensions} 每次渲染现读
 * {@link ShanhaiRealityFluidTable} ⇒ 玩家在面板里换贴图立刻生效。
 *
 * <h2>4. 显示名 / 颜色</h2>
 * 名字走 {@link ShanhaiRealityFluidType#getDescription()}（现读表），
 * 颜色走客户端扩展的 {@code getTintColor()}（现读表）。两者都<b>不</b>依赖 lang 文件。
 *
 * <h2>5. 注册时机</h2>
 * 本类的静态字段初始化即"把 builder 入列"。入口 {@link #init()} 由
 * {@code ShanhaiMod} 的构造器在 {@code ShanhaiRegistry.init()} 之后<b>只加一行</b>调用
 * （流体是 Forge 原生注册表，构造期入列即可，不受 GTCEu {@code GTRegistry} 冻结窗口约束 ——
 * 与 {@link ShanhaiFluids#init()} 同一个理由）。
 */
public final class ShanhaiRealityFluids {

    /** 占位流体个数（用户拍板：32）。 */
    public static final int SLOT_COUNT = ShanhaiRealityFluidTable.SLOT_COUNT;

    /** id 前缀。 */
    public static final String ID_PREFIX = ShanhaiRealityFluidTable.ID_PREFIX;

    /** 注册期兜底贴图（原版水；真正的贴图每次现读表）。 */
    private static final ResourceLocation FALLBACK_STILL = new ResourceLocation("minecraft", "block/water_still");
    private static final ResourceLocation FALLBACK_FLOW = new ResourceLocation("minecraft", "block/water_flow");

    /** 32 个流体的注册句柄（下标 = 槽位，0 基）。 */
    @SuppressWarnings("unchecked")
    public static final FluidEntry<ForgeFlowingFluid.Flowing>[] FLUIDS =
            (FluidEntry<ForgeFlowingFluid.Flowing>[]) new FluidEntry<?>[SLOT_COUNT];

    static {
        for (int i = 0; i < SLOT_COUNT; i++) {
            FLUIDS[i] = registerOne(i);
        }
    }

    private ShanhaiRealityFluids() {}

    /**
     * 触发本类静态初始化（进而把 32 个流体交给 REGISTRATE）。
     *
     * <p>与 {@link ShanhaiFluids#init()} 逐字同款：方法体为空，只为"显式触达类"而存在，
     * <b>不要在这里塞任何逻辑</b>。
     */
    public static void init() {
        // 静态字段初始化即注册。
    }

    /** 注册一个占位流体（源 + 流动两态 + 一份 FluidType；不带方块、不带桶）。 */
    private static FluidEntry<ForgeFlowingFluid.Flowing> registerOne(int slot) {
        final String id = ID_PREFIX + (slot + 1);
        final FluidEntry<ForgeFlowingFluid.Flowing> fluidEntry = ShanhaiRegistration.REGISTRATE
                .fluid(id, FALLBACK_STILL, FALLBACK_FLOW,
                        (props, stillTex, flowTex) -> new ShanhaiRealityFluidType(props, slot))
                // 🔴 2026-11-28 修正（用户拍板「还是给这些流体添加对应的桶吧」）：
                //   **默认 source + 默认 bucket 必须成对**，这是唯一不崩的写法。
                //
                // 崩溃现场（`crash-2026-11-28_20.02.59-client.txt`，渲染线程）：
                //   java.lang.IllegalArgumentException: Unknown registration reality_fluid_1_bucket
                //     at FluidBuilder.lambda$new$2 → AbstractRegistrate.get(ITEMS, "<id>_bucket")
                //     ← ForgeFlowingFluid.getBucket()
                //     ← jei FluidIngredientHelper.getCheatItemStack
                //     ← IngredientGrid.getHighlightedSlot → drawScreenPost
                //
                // 机制（`javap -c` 逐条核过，别再凭印象改）：
                //   ① `FluidBuilder` 默认会给 source 挂一个桶 supplier =
                //      `owner.get("<id>_bucket", ITEMS)`（即 `lambda$new$2`）；
                //   ② 而**注册那个桶**是另一条路：`createEntry` 偏移 93-99 ——
                //      只有 `defaultBucket == TRUE` 才调 `bucket().register()`；
                //   ③ 原来写的是 `noBucket()`（把 `defaultBucket` 置 FALSE）⇒ **桶从不注册**，
                //      但 ① 那条 supplier 照旧存在 ⇒ 任何一次 `getBucket()` 都抛异常。
                //      ⚠️ 还有一层：`defaultSource` 不显式给 TRUE 时，`createEntry` 偏移 61 会**跳过**
                //      默认 source 那一步 ⇒ 所以两个 `default*()` 都要点名。
                //   ⇒ 现在 source / bucket 都走默认：supplier 指向的 id 与真注册的桶是同一个 ⇒ 一致。
                //
                // ⚠️ 桶的**外观**资源要另行提供（本工程不跑 Registrate 的 data-gen）：
                //    `assets/shanhai/models/item/reality_fluid_<N>_bucket.json` 指向原版桶贴图，
                //    见 `temp\reality-fluid-bucket\gen-models.mjs`。
                // ⚠️ 🔴 **`defaultSource()` 和 `defaultBucket()` 两个都不能调**（2026-11-28 两次冒烟实测）：
                //    `FluidBuilder` 在**构造函数里**就把 source 与 bucket 都建成了"custom"，
                //    再调任一 `default*()` 都会抛 `IllegalStateException`：
                //      `Cannot set a default source after a custom source has been created`
                //      `Cannot set a default bucket after a custom bucket has been created`
                //    第一个会让整包 `ExceptionInInitializerError`（服务端加载失败），第二个同样。
                //    ⇒ 只能保持 `noBucket()`，然后**用同一个 REGISTRATE 单独把桶注册出来**（见下）。
                .noBucket()
                .noBlock()
                .register();

        // 🔴 桶必须"另外注册"，而且**必须挂在同一个 REGISTRATE 上**：
        //    `FluidBuilder` 那条 getBucket() 回调查的是 `AbstractRegistrate#get("<id>_bucket", ITEMS)`
        //    —— 查的是 **registrate 自己的登记表**，不是 `ForgeRegistries`。
        //    ⇒ 用别的 DeferredRegister 注册同一个 id 也救不了它；只能用同一个 REGISTRATE。
        //
        //    ⚠️ 这些桶**舀不到东西**（流体本身 noBlock()，世界里没有液体方块），
        //       右键就是普通空桶行为，不崩、也不产物流体。它们的意义是：
        //       ① 让 `getBucket()` 有一个合法返回值（= JEI 悬停不再抛异常把渲染线程打崩）；
        //       ② 在 JEI / 创造栏里能代表这个流体。
        final int bucketSlot = slot;
        ShanhaiRegistration.REGISTRATE
                .item(id + "_bucket", properties -> new ShanhaiRealityBucketItem(properties))
                .register();

        return fluidEntry;
    }

    // ------------------------------------------------------------------ 查询（注册表填充之后才可用）

    /** 第 {@code slot}（0 基）个流体的注册句柄。 */
    public static FluidEntry<ForgeFlowingFluid.Flowing> entry(int slot) {
        return slot >= 0 && slot < SLOT_COUNT ? FLUIDS[slot] : null;
    }

    /** 第 {@code slot}（0 基）个流体本体；拿不到（注册没跑完）= {@code null}。 */
    public static Fluid fluid(int slot) {
        if (slot < 0 || slot >= SLOT_COUNT) {
            return null;
        }
        return ForgeRegistries.FLUIDS.getValue(ShanhaiRealityFluidTable.fluidId(slot));
    }

    /** 第 {@code slot}（0 基）个流体的 {@code FluidType}；拿不到 = {@code null}。 */
    public static ShanhaiRealityFluidType type(int slot) {
        if (slot < 0 || slot >= SLOT_COUNT) {
            return null;
        }
        // ⚠️ FLUID_TYPES 是 Forge 的"延迟注册表"（类型是 Supplier<IForgeRegistry<…>>）⇒ 必须先 .get()
        final net.minecraftforge.fluids.FluidType t =
                ForgeRegistries.FLUID_TYPES.get().getValue(ShanhaiRealityFluidTable.fluidId(slot));
        return t instanceof ShanhaiRealityFluidType ours ? ours : null;
    }

    /** 一行读数（开机日志用）。 */
    public static String statsLine() {
        return "fluids=" + SLOT_COUNT + " id_prefix=" + ShanhaiMod.MOD_ID + ":" + ID_PREFIX
                + " blocks=none buckets=none worldgen=none";
    }

    /**
     * <b>只做"占位桶"的 {@link BucketItem}</b> —— 让 `getBucket()` 有合法返回值，但**绝不执行"倒出"**。
     *
     * <h2>为什么必须覆写 {@code emptyContents}（2026-11-28 实机崩了两次）</h2>
     * 现实流体是 {@code noBlock()} 注册的 —— 世界里**没有对应的 `LiquidBlock`**。
     * 而原版 {@code BucketItem#emptyContents} 会走：
     * <pre>
     *   FluidState#createLegacyBlock()  →  ForgeFlowingFluid#getBlock()
     *   →  去 BLOCKS 注册表查 "<id>"  →  查不到  →  抛
     *   java.lang.IllegalArgumentException: Unknown registration reality_fluid_1
     *       for type ResourceKey[minecraft:root / minecraft:block]
     * </pre>
     * 崩溃报告：`crash-2026-11-28_20.28.34-client.txt`（玩家用桶右键地面时，主线程抛 → 游戏退出）。
     *
     * <p>⇒ 这里恒返回 {@code false}（= "倒不出来"），{@code use()} 会继续走"尝试舀"那条路，
     * 既不崩、也不会凭空造出方块。
     *
     * <h2>⚠️ 诚实边界</h2>
     * 这些桶**只能看、不能倒**。要让它们真能倒，必须给流体加 {@code LiquidBlock}
     * （去掉 {@code noBlock()} + 补 blockstate/model），那是另一个取舍，等用户拍板。
     */
    /**
     * <b>桶</b> —— 只是一个**看得见的占位物品**，<b>不是</b> {@code BucketItem}。
     *
     * <h2>为什么不继承 BucketItem（2026-11-28 连崩 3 次后改）</h2>
     * {@code BucketItem#use} 会走
     * {@code emptyContents} → {@code FluidState#createLegacyBlock()} → {@code ForgeFlowingFluid#getBlock()}
     * → 去 BLOCKS 注册表取 "&lt;id&gt;"，而现实流体是 {@code noBlock()} 注册的（世界里没有对应液体方块）
     * ⇒ 抛 {@code IllegalArgumentException: Unknown registration reality_fluid_1 for type minecraft:block}
     * ⇒ 主线程崩、客户端退出。
     *
     * <p>曾试图覆写 {@code emptyContents} 返回 {@code false} 挡掉它（字节码确认覆写成功、确实是
     * {@code iconst_0 / ireturn}），但实机三次仍从父类 {@code emptyContents} 抛出 ⇒ 这条路在
     * {@code BucketItem} 的某个分支上绕不过去。
     *
     * <p>⇒ 改成<b>只继承 {@link Item}</b>：{@code use()} 是 {@code Item} 的默认实现（返回 PASS、什么都不做），
     * <b>结构上不可能</b>再去碰 block 注册表。
     *
     * <p>代价：这些桶<b>只能看、不能倒</b>（本来也倒不出来 —— 流体没方块）。
     * 要让它们真能倒，必须给流体加 {@code LiquidBlock}（去掉 {@code noBlock()} + 补 blockstate/model）。
     */
    private static final class ShanhaiRealityBucketItem extends Item {

        ShanhaiRealityBucketItem(final Item.Properties properties) {
            super(properties);
        }
    }
}
