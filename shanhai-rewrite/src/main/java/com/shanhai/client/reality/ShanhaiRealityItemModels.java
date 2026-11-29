package com.shanhai.client.reality;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import com.shanhai.ShanhaiMod;
import com.shanhai.common.reality.ShanhaiRealityItemTable;
import com.shanhai.common.reality.ShanhaiRealityTexIcon;
import com.shanhai.common.reality.ShanhaiShaderColorProbe;
import com.shanhai.item.RealityShellItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.model.geometry.IGeometryBakingContext;
import net.minecraftforge.client.model.geometry.IGeometryLoader;
import net.minecraftforge.client.model.geometry.IUnbakedGeometry;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

/**
 * 🔴 <b>「图标要热」的那一半</b>：128 个现实物品的 {@link BakedModel} 与 {@link ItemOverrides}。
 *
 * <h2>1. 链路（为什么不需要重新烘焙 / 不需要 F3+T）</h2>
 * <pre>
 *   模型 json（构建期就在 jar 里）：{ "loader": "shanhai:reality_item", "slot": N,
 *                                     "fallback": "shanhai:item/reality_shell_K" }
 *        ↓ 加载期（本类的几何加载器）
 *   RealityItemGeometry.bake(...)  →  RealityShellModel（槽位号 + 兜底模型 + 自己的 ItemOverrides）
 *        ↓ 每次渲染（ItemRenderer.getModel 里【没有缓存】，见类注释的证据）
 *   RealityOverrides.resolve(...)  →  现读表 → 兜底色块 / 借用物品的 BakedModel
 * </pre>
 * ⇒ "改表"这一件事只需要让 {@link ShanhaiRealityItemTable#version()} 变一下：
 * 本类的解析缓存按版本号整块作废，<b>下一帧就是新图标</b>。既不用改资源包，也不用重烘焙。
 *
 * <h2>2. 证据（都是只读取证，不是猜的）</h2>
 * <ul>
 *   <li>{@code IGeometryLoader#read(JsonObject, JsonDeserializationContext)} 与
 *       {@code IUnbakedGeometry#bake(IGeometryBakingContext, ModelBaker, Function, ModelState,
 *       ItemOverrides, ResourceLocation)} —— 见解出的
 *       {@code temp/creative-items/forge-src/net/minecraftforge/client/model/geometry/*.java}；</li>
 *   <li>注册口 = {@code ModelEvent.RegisterGeometryLoaders#register(String, IGeometryLoader)}（同一个
 *       解出的 {@code ModelEvent.java}）——名字会落到「当前 mod 命名空间」= {@code shanhai}，
 *       所以 json 里写 {@code "loader": "shanhai:reality_item"};</li>
 *   <li>烘焙期能烤另一个模型：{@code IForgeModelBaker#bake(ResourceLocation, ModelState, Function)}
 *       （{@code javap} forge 47.4.20 实测）；</li>
 *   <li>{@code ItemRenderer.getModel} 每次都调 {@code getOverrides().resolve(...)} 且不缓存结果
 *       （解出的 {@code ItemRenderer.java:204-216}）；{@code ItemOverrides} 的构造器是
 *       {@code protected}（{@code javap}），可以继承。</li>
 * </ul>
 *
 * <h2>3. 兜底 16 张色块怎么进图集（构建期产物，不是运行期生成）</h2>
 * 1.20.1 的 {@code assets/minecraft/atlases/blocks.json} 里有
 * {@code {"type":"directory","source":"item","prefix":"item/"}} ⇒ <b>所有命名空间</b>的
 * {@code textures/item/*.png} 都会被缝进方块/物品图集。
 * 所以 {@code assets/shanhai/textures/item/reality_block_0..15.png} 只要在 jar 里，
 * 对应的 {@code shanhai:item/reality_shell_0..15} 模型（{@code parent: item/generated}）就能正常取到贴图。
 */
@Mod.EventBusSubscriber(modid = ShanhaiMod.MOD_ID, value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ShanhaiRealityItemModels {

    public static final String PREFIX = "[SHANHAI-REALITY]";

    /** 几何加载器在模型 json 里用的名字（前面会补上 {@code shanhai:}）。 */
    public static final String LOADER_NAME = "reality_item";

    private ShanhaiRealityItemModels() {}

    @SubscribeEvent
    public static void onRegisterGeometryLoaders(ModelEvent.RegisterGeometryLoaders event) {
        event.register(LOADER_NAME, RealityItemGeometry.LOADER);
        ShanhaiMod.LOGGER.info("{} geometry_loader_registered name=shanhai:{}", PREFIX, LOADER_NAME);
    }

    @SubscribeEvent
    public static void onClientSetup(net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent event) {
        // JEI 的增量同步要一个"启动时 JEI 里已经有什么"的基线（否则第一次保存会重复 add）
        ShanhaiRealityClientRefresh.captureBaseline();
        ShanhaiMod.LOGGER.info("{} client_setup {} | {}", PREFIX,
                com.shanhai.common.reality.ShanhaiCreativeItemsPanel.layoutLine(),
                com.shanhai.common.reality.ShanhaiCreativeIconPicker.layoutLine());
    }

    // ==================================================================
    // 几何：从模型 json 读槽位号与兜底模型
    // ==================================================================

    /** 自定义几何（一个槽位一份；由 json 里的 {@code slot} / {@code fallback} 决定）。 */
    public static final class RealityItemGeometry implements IUnbakedGeometry<RealityItemGeometry> {

        static final IGeometryLoader<RealityItemGeometry> LOADER =
                (json, ctx) -> new RealityItemGeometry(readSlot(json), readFallback(json));

        private final int slot;
        private final ResourceLocation fallback;

        private RealityItemGeometry(int slot, ResourceLocation fallback) {
            this.slot = slot;
            this.fallback = fallback;
        }

        private static int readSlot(com.google.gson.JsonObject json) {
            if (json.has("slot")) {
                try {
                    // 🔴 json 里的 slot 是【1 基】（= 用户看到的槽位号 = id 后缀），
                    //    而表与渲染层一律用【0 基】⇒ 这里必须减 1。
                    //    （这一处偏移写错过一次：图标会整体错一格 —— 1 号槽位显示 2 号的图标。）
                    return json.get("slot").getAsInt() - 1;
                } catch (Throwable ignored) {
                    // 落到下面的兜底
                }
            }
            return -1;
        }

        private static ResourceLocation readFallback(com.google.gson.JsonObject json) {
            final String raw = json.has("fallback") ? json.get("fallback").getAsString()
                    : "shanhai:item/reality_shell_0";
            final ResourceLocation rl = ResourceLocation.tryParse(raw);
            return rl == null ? new ResourceLocation("shanhai", "item/reality_shell_0") : rl;
        }

        @Override
        public BakedModel bake(IGeometryBakingContext context, ModelBaker baker,
                              Function<Material, TextureAtlasSprite> spriteGetter, ModelState modelState,
                              ItemOverrides overrides, ResourceLocation modelLocation) {
            final BakedModel[] shells = ShellCache.get(baker, modelState, spriteGetter);
            final int slot = this.slot >= 0 ? this.slot : slotFromModelLocation(modelLocation);
            final int k = Math.floorMod(slot, shells.length);
            BakedModel base = shells[k];
            if (base == null) {
                base = Minecraft.getInstance().getModelManager().getMissingModel();
                ShanhaiMod.LOGGER.error("{} bake_fallback_missing slot={} shell={}",
                        PREFIX, slot + 1, this.fallback);
            }
            return new RealityShellModel(slot, base, shells);
        }

        /** json 里没写 slot 时，从模型位置 {@code shanhai:item/reality_item_N} 反推。 */
        private static int slotFromModelLocation(ResourceLocation location) {
            if (location == null) {
                return 0;
            }
            final String path = location.getPath();
            final int cut = path.lastIndexOf("reality_item_");
            if (cut < 0) {
                return 0;
            }
            try {
                return Integer.parseInt(path.substring(cut + "reality_item_".length())) - 1;
            } catch (NumberFormatException e) {
                return 0;
            }
        }
    }

    /** 16 张兜底模型（整个资源重载里只烤一次，所有槽位共用）。 */
    private static final class ShellCache {

        private static final Object LOCK = new Object();
        private static BakedModel[] shells;

        private ShellCache() {}

        static BakedModel[] get(ModelBaker baker, ModelState state,
                                Function<Material, TextureAtlasSprite> spriteGetter) {
            synchronized (LOCK) {
                if (shells != null) {
                    return shells;
                }
                final BakedModel[] out =
                        new BakedModel[ShanhaiRealityItemTable.BUILTIN_ICON_COUNT];
                for (int k = 0; k < out.length; k++) {
                    try {
                        out[k] = baker.bake(new ResourceLocation("shanhai", "item/reality_shell_" + k),
                                state, spriteGetter);
                    } catch (Throwable t) {
                        ShanhaiMod.LOGGER.error("{} shell_bake_failed k={} err={}", PREFIX, k, t.toString());
                        out[k] = null;
                    }
                }
                shells = out;
                ShanhaiMod.LOGGER.info("{} shell_models_baked count={} (兜底色块 16 张)",
                        PREFIX, out.length);
                return shells;
            }
        }

        /** 资源重载时重新烤（由 {@link ShanhaiRealityItemModels#onModelBakeCompleted} 调）。 */
        static void invalidate() {
            synchronized (LOCK) {
                shells = null;
            }
        }
    }

    /**
     * 资源重载后必须丢掉上一次烘焙的模型引用（否则新图集下画的是旧 sprite）。
     *
     * <p>🆕 2026-11：同时把 {@code tex:} 图标的解析缓存作废 —— 图集重缝之后
     * {@link TextureAtlasSprite} 是<b>新对象</b>（旧对象指向已经作废的图集贴图），
     * 只按"表版本号"缓存会让 {@code tex:} 图标在资源重载后继续画旧图 / 画成全黑。
     */
    @SubscribeEvent
    public static void onModelBakeCompleted(ModelEvent.BakingCompleted event) {
        ShellCache.invalidate();
        TexIconModels.invalidate();
    }

    // ==================================================================
    // BakedModel：一律转发给兜底模型，只有 getOverrides() 换成我们那一份
    // ==================================================================

    /** 一个槽位的物品模型（薄壳）。 */
    public static final class RealityShellModel implements BakedModel {

        private final int slot;
        private final BakedModel base;
        private final BakedModel[] shells;
        private final ItemOverrides overrides;

        RealityShellModel(int slot, BakedModel base, BakedModel[] shells) {
            this.slot = slot;
            this.base = base;
            this.shells = shells;
            this.overrides = new RealityOverrides(slot, shells);
        }

        int slot() {
            return this.slot;
        }

        @Override
        public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource rand) {
            return this.base.getQuads(state, side, rand);
        }

        @Override
        public boolean useAmbientOcclusion() {
            return this.base.useAmbientOcclusion();
        }

        @Override
        public boolean isGui3d() {
            return this.base.isGui3d();
        }

        @Override
        public boolean usesBlockLight() {
            return this.base.usesBlockLight();
        }

        @Override
        public boolean isCustomRenderer() {
            return false;
        }

        @Override
        public TextureAtlasSprite getParticleIcon() {
            return this.base.getParticleIcon();
        }

        @Override
        public ItemTransforms getTransforms() {
            return this.base.getTransforms();
        }

        @Override
        public ItemOverrides getOverrides() {
            return this.overrides;
        }

        @Override
        public List<BakedModel> getRenderPasses(ItemStack stack, boolean fabulous) {
            return this.base.getRenderPasses(stack, fabulous);
        }

        @Override
        public List<RenderType> getRenderTypes(ItemStack stack, boolean fabulous) {
            return this.base.getRenderTypes(stack, fabulous);
        }
    }

    // ==================================================================
    // ItemOverrides：每次渲染现读表
    // ==================================================================

    /** 按"表版本号"缓存解析结果；版本一变就整块作废（第 ③ 条：立刻换图）。 */
    public static final class RealityOverrides extends ItemOverrides {

        private final int slot;
        private final BakedModel[] shells;

        private int cachedVersion = Integer.MIN_VALUE;
        /** 🆕 图集代次：资源重载后它会变，于是 {@code tex:} 图标会重新解析到新 sprite 上。 */
        private int cachedTexEpoch = Integer.MIN_VALUE;
        private BakedModel cached;

        RealityOverrides(int slot, BakedModel[] shells) {
            super();
            this.slot = slot;
            this.shells = shells;
        }

        @Override
        public BakedModel resolve(BakedModel originalModel, ItemStack stack,
                                 net.minecraft.client.multiplayer.ClientLevel level,
                                 LivingEntity entity, int seed) {
            final int v = ShanhaiRealityItemTable.version();
            final int e = TexIconModels.epoch();
            if (v == this.cachedVersion && e == this.cachedTexEpoch) {
                return this.cached == null ? originalModel : this.cached;
            }
            this.cachedVersion = v;
            this.cachedTexEpoch = e;
            final BakedModel resolved = compute(level, entity, seed);
            this.cached = resolved;
            return resolved == null ? originalModel : resolved;
        }

        /** 现算一次；{@code null} = 就用兜底（= {@code originalModel}）。 */
        private BakedModel compute(net.minecraft.client.multiplayer.ClientLevel level,
                                  LivingEntity entity, int seed) {
            final String icon = ShanhaiRealityItemTable.iconOf(this.slot);
            if (icon == null || icon.isEmpty() || icon.startsWith("builtin:")) {
                final int k = builtinIndex(icon);
                if (k < 0) {
                    return null;
                }
                if (this.shells != null && k < this.shells.length && this.shells[k] != null) {
                    return this.shells[k];
                }
                return null;
            }
            // 🆕 第 4 种形态：直接指向一张贴图（可以落在 config 资源包里 ⇒ 换图标不用重新构建）
            if (icon.startsWith(ShanhaiRealityTexIcon.PREFIX)) {
                return this.texModel(icon);
            }
            if (icon.startsWith("item:")) {
                final ResourceLocation id = ResourceLocation.tryParse(icon.substring("item:".length()));
                final Item item = id == null ? null : ForgeRegistries.ITEMS.getValue(id);
                if (item == null || item == Items.AIR || item instanceof RealityShellItem) {
                    return null;
                }
                try {
                    final ItemStack borrowed = new ItemStack(item);
                    final BakedModel model = Minecraft.getInstance().getItemRenderer()
                            .getModel(borrowed, level, entity, seed);
                    return model;
                } catch (Throwable t) {
                    ShanhaiMod.LOGGER.warn("{} borrow_icon_failed slot={} id={} err={}",
                            PREFIX, this.slot + 1, id, t.toString());
                    return null;
                }
            }
            return null;
        }

        /**
         * {@code tex:<ns>:<path>} ⇒ 一个"用那张图集 sprite 画、但几何/变换沿用兜底色块"的模型。
         *
         * <p>返回 {@code null} 表示"这一格画不出来"（调用方退回兜底色块），两种原因都会打日志：
         * <ul>
         *   <li>路径不合法（{@link ShanhaiRealityTexIcon#sprite} 给 null）；</li>
         *   <li><b>图集里还没有这张图</b> —— 也就是"玩家刚把 png 丢进 config，但还没做资源重载"。
         *       这是本功能唯一的时效边界，日志里要把话说死，别让人以为功能坏了。</li>
         * </ul>
         */
        private BakedModel texModel(String icon) {
            final ResourceLocation spriteId = ShanhaiRealityTexIcon.sprite(icon);
            if (spriteId == null) {
                TexIconModels.warnOnce("bad_path|" + icon, "tex_icon_bad_path slot={} icon={}",
                        this.slot + 1, icon);
                return null;
            }
            try {
                final ModelManager manager = Minecraft.getInstance().getModelManager();
                if (manager == null) {
                    return null;
                }
                final TextureAtlas atlas = manager.getAtlas(TextureAtlas.LOCATION_BLOCKS);
                if (atlas == null) {
                    return null;
                }
                final TextureAtlasSprite sprite = atlas.getSprite(spriteId);
                if (isMissing(atlas, sprite)) {
                    TexIconModels.warnOnce("not_stitched|" + spriteId,
                            "tex_icon_not_in_atlas slot={} sprite={} file={} -> 退回兜底色块；"
                                    + "请做一次客户端资源重载（F3+T 或面板里的「重载 config 贴图」）",
                            this.slot + 1, spriteId, ShanhaiRealityTexIcon.textureFile(icon));
                    return null;
                }
                final BakedModel geometry = (this.shells != null && this.shells.length > 0)
                        ? this.shells[Math.floorMod(this.slot, this.shells.length)] : null;
                final BakedModel wrapped = TexIconModels.wrap(geometry, sprite);
                if (wrapped == null) {
                    TexIconModels.warnOnce("wrap_failed|" + spriteId,
                            "tex_icon_wrap_failed slot={} sprite={}（几何取不到，退回兜底色块）",
                            this.slot + 1, spriteId);
                }
                return wrapped;
            } catch (Throwable t) {
                ShanhaiMod.LOGGER.warn("{} tex_icon_resolve_failed slot={} sprite={} err={}",
                        PREFIX, this.slot + 1, spriteId, t.toString());
                return null;
            }
        }

        /** 这个 sprite 是不是"缺失贴图"（{@code TextureAtlas#getSprite} 查不到时会回落到它）。 */
        private static boolean isMissing(TextureAtlas atlas, TextureAtlasSprite sprite) {
            if (sprite == null) {
                return true;
            }
            final TextureAtlasSprite missing = atlas.getSprite(MissingTextureAtlasSprite.getLocation());
            return missing != null && sprite == missing;
        }

        private int builtinIndex(String icon) {
            if (icon == null || icon.isEmpty()) {
                return Math.floorMod(this.slot, ShanhaiRealityItemTable.BUILTIN_ICON_COUNT);
            }
            try {
                return Math.floorMod(
                        Integer.parseInt(icon.substring("builtin:".length()).trim()),
                        ShanhaiRealityItemTable.BUILTIN_ICON_COUNT);
            } catch (Throwable t) {
                return Math.floorMod(this.slot, ShanhaiRealityItemTable.BUILTIN_ICON_COUNT);
            }
        }
    }

    // ==================================================================
    // 🆕 tex: 形态 —— 用一张图集贴图替换兜底色块的那根管线
    // ==================================================================

    /**
     * {@code tex:} 形态的"换贴图"工具：拿一个<b>已经烤好的</b> {@code item/generated} 模型当几何骨架，
     * 只把每个顶点的 UV 从"骨架自己的 sprite"重映射到"目标 sprite"。
     *
     * <h2>1. 为什么是"重映射 UV"而不是"自己造四边形"</h2>
     * <ul>
     *   <li>几何（4 个顶点位置、双面、法线、{@code ItemTransforms}）与材质无关，
     *       而这些恰恰是 {@code item/generated} 生成器的产物 —— 自己重写等于把
     *       {@code ItemModelGenerator} 的规则抄一份，任何一次上游微调都会让我们分叉；</li>
     *   <li>重映射公式与 sprite 无关：{@code u' = 目标.u0 + ((u - 源.u0)/(源.u1-源.u0)) * (目标.u1-目标.u0)}。
     *       它<b>天然保留了原四边形上的镜像/翻转</b>（背面那一张就是镜像的），不写特例。</li>
     * </ul>
     *
     * <h2>2. 🔴 顶点缓冲的布局是【现算】的，不写死偏移</h2>
     * <p>{@code BakedQuad#getVertices()} 返回的是按 {@code DefaultVertexFormat.BLOCK} 打包的 {@code int[]}。
     * 这里不硬写"UV 在第 4/5 个 int"，而是运行时从格式里找"usage == UV 且 index == 0"的那个元素，
     * 再用 {@code VertexFormat#getOffset} 算字节偏移 —— 因为写死偏移一旦上游改了元素顺序，
     * 后果是<b>把坐标当 UV 写回去</b>（画面炸成一片乱纹，而且不报错）。
     * 找不到就<b>整条 tex: 路径停用</b>（退回兜底色块并打日志），宁可不换图也不写坏内存。
     *
     * <h2>3. 什么时候失效</h2>
     * <p>{@link #epoch()} 由 {@code ModelEvent.BakingCompleted} 自增。{@code RealityOverrides}
     * 把它和 {@code ShanhaiRealityItemTable.version()} 一起当缓存键 ⇒ 资源重载之后
     * 会重新取 sprite（旧 sprite 对象指向已作废的图集贴图）。
     */
    static final class TexIconModels {

        /** 图集代次（每完成一次烘焙 +1）。 */
        private static volatile int epoch;

        /** 已打过日志的键（{@code resolve} 每帧都跑，不能让它刷屏）。 */
        private static final Set<String> WARNED = new HashSet<>();

        private TexIconModels() {}

        static int epoch() {
            return epoch;
        }

        static void invalidate() {
            epoch++;
            synchronized (WARNED) {
                WARNED.clear();
            }
        }

        static void warnOnce(String key, String format, Object... args) {
            synchronized (WARNED) {
                if (!WARNED.add(key)) {
                    return;
                }
                if (WARNED.size() > 512) {
                    WARNED.clear();
                    WARNED.add(key);
                }
            }
            ShanhaiMod.LOGGER.warn("{} " + format, prepend(args));
        }

        /** 把 {@code format} 的第一位留给日志前缀。 */
        private static Object[] prepend(Object[] args) {
            final Object[] out = new Object[args.length + 1];
            out[0] = PREFIX;
            System.arraycopy(args, 0, out, 1, args.length);
            return out;
        }

        /**
         * 用 {@code target} 这张 sprite 包一个能画的模型。
         *
         * @param geometry 几何骨架（通常是某个兜底色块模型；<b>只借它的四边形与变换</b>）
         * @param target   目标 sprite
         * @return {@code null} = 造不出来（调用方退回兜底色块）
         */
        static BakedModel wrap(BakedModel geometry, TextureAtlasSprite target) {
            // 🔴 2026-11-29：原来三个 return null 都不带原因，日志只剩一句"几何取不到"，
            //    实战里分不清是"骨架是 null"、"layout 算不出来"、"骨架没有四边形"还是"UV 全部重映射失败"。
            //    现在每个口各打一条（每键只打一次），下一次进游戏就能一眼定位。
            if (geometry == null) {
                warnOnce("wrap_null_geom", "tex_wrap_null_geometry sprite={} -> 退回兜底色块", nameOf(target));
                return null;
            }
            if (target == null) {
                warnOnce("wrap_null_target", "tex_wrap_null_target -> 退回兜底色块");
                return null;
            }
            final BlockLayout layout = BlockLayout.get();
            if (layout == null) {
                warnOnce("wrap_null_layout", "tex_wrap_null_layout sprite={} -> 退回兜底色块", nameOf(target));
                return null;
            }

            List<BakedQuad> source = quadsOf(geometry);
            if (source.isEmpty()) {
                // 🔴 兜底色块模型烘出来却没有四边形（tint/父模型/图集任何一环出问题都可能这样）。
                //    不直接放弃：换一个**确定的原版物品模型**当骨架 —— 我们只要它的四边形与变换，
                //    UV 会被 remap 整体换成目标贴图，所以骨架是谁的贴图完全不影响结果。
                final BakedModel stone = stoneSkeleton();
                final List<BakedQuad> fallback = stone == null ? List.of() : quadsOf(stone);
                warnOnce("wrap_empty_geom", "tex_wrap_empty_geometry sprite={} geom_class={} "
                                + "quads=0 stone_quads={} -> {}",
                        nameOf(target), geometry.getClass().getName(), fallback.size(),
                        fallback.isEmpty() ? "退回兜底色块" : "改用原版物品骨架");
                source = fallback;
            }
            if (source.isEmpty()) {
                return null;
            }

            final List<BakedQuad> resprited = new ArrayList<>(source.size());
            int remapNull = 0;
            for (BakedQuad quad : source) {
                final BakedQuad copy = remap(quad, target, layout);
                if (copy != null) {
                    resprited.add(copy);
                } else {
                    remapNull++;
                }
            }
            if (resprited.isEmpty()) {
                warnOnce("wrap_all_remap_failed|" + nameOf(target),
                        "tex_wrap_all_remap_failed sprite={} quads={} remap_null={} stride_ints={} uv_int={}",
                        nameOf(target), source.size(), remapNull, layout.strideInts, layout.uvInt);
                return null;
            }
            if (remapNull > 0) {
                warnOnce("wrap_partial_remap|" + nameOf(target),
                        "tex_wrap_partial_remap sprite={} ok={} null={}", nameOf(target),
                        resprited.size(), remapNull);
            }
            return new TexIconModel(geometry, resprited, target);
        }

        /** 目标 sprite 的可读名（只为日志；拿不到就回退到 toString）。 */
        private static String nameOf(TextureAtlasSprite sprite) {
            try {
                return sprite == null ? "null" : String.valueOf(sprite.contents().name());
            } catch (Throwable t) {
                return String.valueOf(sprite);
            }
        }

        /**
         * 取一个模型的<b>全部</b>四边形；异常一律当"没有"。
         *
         * <h2>🔴 2026-11-29 修：必须逐方向取，不能只问 {@code side==null}</h2>
         * 原版 {@code SimpleBakedModel#getQuads(state, direction, rand)}（javap 实证）：
         * <pre>
         *   direction == null  ⇒  返回 this.generalQuads     ← 只装"无朝向"的四边形
         *   direction != null  ⇒  返回 this.culledFaces.get(direction)
         * </pre>
         * 而 {@code item/generated}（物品图标）与 {@code block/*}（我们的兜底色块）这类模型，
         * 四边形全都按方向存在 <b>{@code culledFaces}</b> 里，{@code generalQuads} 是<b>空的</b>。
         * ⇒ 只问 {@code side==null} 会稳定拿到 0 个 ⇒ 这正是实机日志里
         * {@code tex_wrap_empty_geometry … quads=0 stone_quads=0} 的根因
         * （连"换原版石头当骨架"都救不回来，因为石头也是 sided 模型）。
         *
         * <p>所以这里先收 generalQuads，再<b>遍历六个方向</b>各取一次，合并返回。
         */
        private static List<BakedQuad> quadsOf(BakedModel model) {
            try {
                if (model == null) {
                    return List.of();
                }
                final List<BakedQuad> out = new ArrayList<>();
                final List<BakedQuad> general = model.getQuads(null, null, RandomSource.create(42L));
                if (general != null && !general.isEmpty()) {
                    out.addAll(general);
                }
                for (Direction side : Direction.values()) {
                    final List<BakedQuad> q = model.getQuads(null, side, RandomSource.create(42L));
                    if (q != null && !q.isEmpty()) {
                        out.addAll(q);
                    }
                }
                return out;
            } catch (Throwable t) {
                return List.of();
            }
        }

        /** 一个**确定有四边形**的原版骨架（原版石头的物品模型）。拿不到就 null。 */
        private static BakedModel stoneSkeleton() {
            try {
                final Minecraft mc = Minecraft.getInstance();
                if (mc == null || mc.getItemRenderer() == null) {
                    return null;
                }
                return mc.getItemRenderer().getModel(
                        new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STONE),
                        null, null, 0);
            } catch (Throwable t) {
                return null;
            }
        }

        /** 一个四边形的 UV 重映射；任何不一致（顶点数不对/没有源 sprite）都返回 {@code null}。 */
        private static BakedQuad remap(BakedQuad quad, TextureAtlasSprite target, BlockLayout layout) {
            try {
                final TextureAtlasSprite from = quad.getSprite();
                if (from == null) {
                    return null;
                }
                final int[] vertices = quad.getVertices();
                if (vertices.length % layout.strideInts != 0) {
                    return null;
                }
                final int[] copy = new int[vertices.length];
                System.arraycopy(vertices, 0, copy, 0, vertices.length);
                final float fu0 = from.getU0();
                final float fu1 = from.getU1();
                final float fv0 = from.getV0();
                final float fv1 = from.getV1();
                final float tu0 = target.getU0();
                final float tu1 = target.getU1();
                final float tv0 = target.getV0();
                final float tv1 = target.getV1();
                final float du = fu1 - fu0;
                final float dv = fv1 - fv0;
                for (int base = 0; base + layout.strideInts <= copy.length; base += layout.strideInts) {
                    final float u = Float.intBitsToFloat(copy[base + layout.uvInt]);
                    final float v = Float.intBitsToFloat(copy[base + layout.uvInt + 1]);
                    final float lu = du == 0.0F ? 0.0F : (u - fu0) / du;
                    final float lv = dv == 0.0F ? 0.0F : (v - fv0) / dv;
                    copy[base + layout.uvInt] = Float.floatToRawIntBits(tu0 + lu * (tu1 - tu0));
                    copy[base + layout.uvInt + 1] = Float.floatToRawIntBits(tv0 + lv * (tv1 - tv0));
                }
                // 🔎 只读探针（默认关，-Dshanhai.iconProbe=true）：把造出来的四边形【逐顶点颜色】
                //    打出来 —— 顶点色在每顶点第 4 个 int（DefaultVertexFormat.BLOCK：pos/pos/pos/color/uv/uv/uv2/normal）。
                //    为什么要实测：ItemRenderer#renderQuadList 传给 putBulkData 的最后一个参数是 true
                //    （readExistingColor），顶点色真的会乘进最终颜色，所以"是不是白"必须看真实打包值。
                if (ShanhaiShaderColorProbe.enabled()) {
                    ShanhaiShaderColorProbe.logQuadColors("TexIconModels.remap",
                            "sprite=" + nameOf(target) + " src=" + nameOf(from),
                            copy, layout.strideInts, quad.getTintIndex());
                }
                return new BakedQuad(copy, quad.getTintIndex(), quad.getDirection(), target,
                        quad.isShade(), quad.hasAmbientOcclusion());
            } catch (Throwable t) {
                return null;
            }
        }
    }

    /**
     * {@code DefaultVertexFormat.BLOCK} 的运行时布局（每顶点几个 int、UV0 在第几个 int）。
     *
     * <p>只算一次；算不出来（元素顺序变了 / 找不到 UV0）就永久返回 {@code null} 并<b>报一次错</b>，
     * 让"tex: 图标画不出来"这件事在日志里有据可查，而不是变成一片乱纹。
     */
    private static final class BlockLayout {

        private static volatile BlockLayout instance;
        private static volatile boolean failed;

        final int strideInts;
        /** UV0 的 u 在第几个 int（v 就是下一个）。 */
        final int uvInt;

        private BlockLayout(int strideInts, int uvInt) {
            this.strideInts = strideInts;
            this.uvInt = uvInt;
        }

        static BlockLayout get() {
            BlockLayout out = instance;
            if (out != null) {
                return out;
            }
            if (failed) {
                return null;
            }
            synchronized (BlockLayout.class) {
                if (instance != null) {
                    return instance;
                }
                if (failed) {
                    return null;
                }
                try {
                    final VertexFormat format = DefaultVertexFormat.BLOCK;
                    final int strideInts = format.getVertexSize() / 4;
                    final List<VertexFormatElement> elements = format.getElements();
                    int uvInt = -1;
                    for (int i = 0; i < elements.size(); i++) {
                        final VertexFormatElement element = elements.get(i);
                        if (element.getUsage() == VertexFormatElement.Usage.UV && element.getIndex() == 0) {
                            uvInt = format.getOffset(i) / 4;
                            break;
                        }
                    }
                    if (strideInts <= 0 || uvInt < 0 || uvInt + 1 >= strideInts) {
                        failed = true;
                        ShanhaiMod.LOGGER.error("{} block_layout_unsupported stride_ints={} uv_int={} "
                                        + "-> tex: 图标停用（退回兜底色块，绝不写坏顶点缓冲）",
                                PREFIX, strideInts, uvInt);
                        return null;
                    }
                    instance = new BlockLayout(strideInts, uvInt);
                    ShanhaiMod.LOGGER.info("{} block_layout stride_ints={} uv_int={} (vec={})",
                            PREFIX, strideInts, uvInt, format.getVertexSize());
                    return instance;
                } catch (Throwable t) {
                    failed = true;
                    ShanhaiMod.LOGGER.error("{} block_layout_failed err={} -> tex: 图标停用",
                            PREFIX, t.toString(), t);
                    return null;
                }
            }
        }
    }

    /**
     * {@code tex:} 图标的 {@link BakedModel}：<b>除了"画哪些四边形 / 粒子图标 / 渲染通道"，
     * 其余全部转发给几何骨架</b>。
     *
     * <h2>三个必须自己实现的点（少一个就会画错）</h2>
     * <ol>
     *   <li>{@link #getQuads} —— 返回重映射过 UV 的四边形（否则画的还是兜底色块）；</li>
     *   <li>{@link #getParticleIcon} —— 否则掉落物/破坏粒子还是兜底色块；</li>
     *   <li>🔴 {@link #getRenderPasses} —— {@code ItemRenderer#render} 是<b>按 renderPasses 遍历</b>的
     *       （{@code javap -p -c} 实测：{@code render} 里先 {@code getRenderPasses}（偏移 215）、
     *       再 {@code getRenderTypes}（偏移 254）、最后 {@code renderModelLists}（偏移 439））。
     *       {@code BakedModel#getRenderPasses} 的默认实现是 {@code List.of(this)} ——
     *       如果这里转发给骨架，遍历到的就是<b>骨架自己</b>，我们的 UV 重映射就永远画不出来。</li>
     * </ol>
     */
    static final class TexIconModel implements BakedModel {

        private final BakedModel base;
        private final List<BakedQuad> quads;
        private final TextureAtlasSprite sprite;

        TexIconModel(BakedModel base, List<BakedQuad> quads, TextureAtlasSprite sprite) {
            this.base = base;
            this.quads = quads;
            this.sprite = sprite;
        }

        @Override
        public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource rand) {
            // 只承接 item/generated 那种"没有朝向"的四边形；带朝向的（属于方块模型）这里没有。
            // 🔎 只读探针（默认关，-Dshanhai.iconProbe=true）：这是 ItemRenderer 把顶点喂进
            //    VertexConsumer 之前的最后一步（renderModelLists 的 general 那一趟），
            //    此时的 shader color 就是随后 GuiGraphics#renderItem 里 flush() 会用的那个值。
            if (side == null && ShanhaiShaderColorProbe.enabled()) {
                ShanhaiShaderColorProbe.log("TexIconModel.getQuads", "feed",
                        "quads=" + this.quads.size() + " sprite=" + TexIconModels.nameOf(this.sprite));
            }
            return side == null ? this.quads : List.of();
        }

        @Override
        public boolean useAmbientOcclusion() {
            return this.base.useAmbientOcclusion();
        }

        @Override
        public boolean isGui3d() {
            return this.base.isGui3d();
        }

        @Override
        public boolean usesBlockLight() {
            return this.base.usesBlockLight();
        }

        @Override
        public boolean isCustomRenderer() {
            return false;
        }

        @Override
        public TextureAtlasSprite getParticleIcon() {
            return this.sprite;
        }

        @Override
        public ItemTransforms getTransforms() {
            return this.base.getTransforms();
        }

        /** 转发骨架的 {@code ItemOverrides}（{@code item/generated} 的是 EMPTY ⇒ 不会被二次解析）。 */
        @Override
        public ItemOverrides getOverrides() {
            return this.base.getOverrides();
        }

        @Override
        public List<BakedModel> getRenderPasses(ItemStack stack, boolean fabulous) {
            return List.of(this);
        }

        @Override
        public List<RenderType> getRenderTypes(ItemStack stack, boolean fabulous) {
            return this.base.getRenderTypes(stack, fabulous);
        }
    }
}
