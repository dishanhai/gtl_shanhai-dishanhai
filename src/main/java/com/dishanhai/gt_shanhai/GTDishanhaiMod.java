package com.dishanhai.gt_shanhai;

import com.gregtechceu.gtceu.api.GTCEuAPI;
import com.gregtechceu.gtceu.api.recipe.GTRecipeType;

import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Rarity;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import com.dishanhai.gt_shanhai.common.block.DShanhaiFumos;
import com.dishanhai.gt_shanhai.common.item.EternalGregTechWorkshopDataModuleItem;
import com.dishanhai.gt_shanhai.common.item.GuixuHyperdimensionalLinkModuleItem;
import com.dishanhai.gt_shanhai.common.item.GuixuLinkAccess;
import com.dishanhai.gt_shanhai.common.item.GuixuEventHorizonMatrixItem;
import com.dishanhai.gt_shanhai.common.item.GuixuHorizonInversionMatrixItem;
import com.dishanhai.gt_shanhai.common.item.GuixuNyarlathotepLinkModuleItem;
import com.dishanhai.gt_shanhai.common.item.StellarAbyssResonanceCoreItem;
import com.dishanhai.gt_shanhai.common.item.NyarlathotepEchoLinkModuleItem;
import com.dishanhai.gt_shanhai.common.item.GravitonShardItem;
import com.dishanhai.gt_shanhai.common.item.GuideBookItem;
import com.dishanhai.gt_shanhai.common.item.SuperDiskArrayItem;
import com.dishanhai.gt_shanhai.common.item.SuperDiskArrayCellHandler;
import com.dishanhai.gt_shanhai.common.item.VirtualItemProviderItem;
import com.dishanhai.gt_shanhai.common.item.OmniformNucleusItem;
import com.dishanhai.gt_shanhai.common.item.RecipeModifierDevItem;
import com.dishanhai.gt_shanhai.common.item.GenesisCalculatorItem;
import com.dishanhai.gt_shanhai.common.item.UniverseCircuitReassemblyUnitItem;
import com.dishanhai.gt_shanhai.common.item.UniverseSimulationUnitItem;

import net.minecraft.world.item.Item;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.function.Consumer;

@Mod(GTDishanhaiMod.MOD_ID)
public class GTDishanhaiMod {

    public static final String MOD_ID = "gt_shanhai";
    public static final String NAME = "dishanhai";
    public static final Logger LOGGER = LogManager.getLogger(MOD_ID);

    // SDA 启动自动同步的延迟触发 tick（-1 表示未安排）。首次访问 DShanhaiVirtualCellSavedData 会同步
    // 加载+解析整个存档 NBT（大存档实测 9MB+ 解压后要 3 秒以上），不能直接放在 ServerStartedEvent 里做，
    // 否则会卡住玩家登录；改成记录目标 tick，交给下面的 ServerTickEvent 延迟触发，登录流程不再等它。
    private static long sdaAutoSyncTargetTick = -1;

    /** 开发者 Markdown 导出延迟触发 tick（-1 表示未安排）。放在登录流程之后，避免启动卡顿。 */
    private static long devExportTargetTick = -1;

    // 活性中子机械方块 (大明科技外壳)
    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, MOD_ID);
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, MOD_ID);
    public static final DeferredRegister<net.minecraft.world.inventory.MenuType<?>> MENUS =
            DeferredRegister.create(ForgeRegistries.MENU_TYPES, MOD_ID);
    public static final RegistryObject<net.minecraft.world.inventory.MenuType<?>> WIRELESS_PATTERN_MANAGEMENT_MENU =
            MENUS.register("wireless_pattern_management_terminal",
                    () -> com.dishanhai.gt_shanhai.common.item.terminal.ShanhaiPatternManagementMenu.TYPE);
    public static final RegistryObject<Block> ACTIVE_NEUTRON_CASING = BLOCKS.register(
        "active_neutron_casing",
        () -> new Block(BlockBehaviour.Properties.of()
            .mapColor(MapColor.METAL).strength(50f, 1200f)
            .sound(SoundType.METAL).requiresCorrectToolForDrops()));
    public static final RegistryObject<Item> ACTIVE_NEUTRON_CASING_ITEM = ITEMS.register(
        "active_neutron_casing",
        () -> new BlockItem(ACTIVE_NEUTRON_CASING.get(), new Item.Properties()));
    public static final RegistryObject<Block> ZERO_PHOTON_CASING = BLOCKS.register(
        "casing_zero_photon",
        () -> new Block(BlockBehaviour.Properties.of()
            .mapColor(MapColor.METAL).strength(5.0f, 6.0f)
            .sound(SoundType.METAL).requiresCorrectToolForDrops()));
    public static final RegistryObject<Item> ZERO_PHOTON_CASING_ITEM = ITEMS.register(
        "casing_zero_photon",
        () -> new BlockItem(ZERO_PHOTON_CASING.get(), new Item.Properties()));
    public static final RegistryObject<Item> ETERNAL_WORKSHOP_DATA_MODULE = ITEMS.register(
        "eternal_workshop_data_module",
        () -> new EternalGregTechWorkshopDataModuleItem(new Item.Properties()
            .stacksTo(1)
            .rarity(Rarity.EPIC)));
    public static final RegistryObject<Item> GUIXU_HYPERDIMENSIONAL_LINK_MODULE = ITEMS.register(
        "guixu_hyperdimensional_link_module",
        () -> new GuixuHyperdimensionalLinkModuleItem(new Item.Properties()
            .stacksTo(1)
            .rarity(Rarity.EPIC)));
    public static final RegistryObject<Item> GRAVITON_SHARD = ITEMS.register(
        "graviton_shard",
        () -> new GravitonShardItem(new Item.Properties()
            .stacksTo(64)
            .rarity(Rarity.EPIC)));

    public static final RegistryObject<Item> GUIXU_NYARLATHOTEP_LINK_MODULE = ITEMS.register(
        "guixu_nyarlathotep_link_module",
        () -> new GuixuNyarlathotepLinkModuleItem(new Item.Properties()
            .stacksTo(1)
            .rarity(Rarity.EPIC)));

    public static final RegistryObject<Item> STELLAR_ABYSS_RESONANCE_CORE = ITEMS.register(
        "stellar_abyss_resonance_core",
        () -> new StellarAbyssResonanceCoreItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC)));

    public static final RegistryObject<Item> GUIXU_EVENT_HORIZON_MATRIX = ITEMS.register(
        "guixu_event_horizon_matrix",
        () -> new GuixuEventHorizonMatrixItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC)));

    public static final RegistryObject<Item> GUIXU_HORIZON_INVERSION_MATRIX = ITEMS.register(
        "guixu_horizon_inversion_matrix",
        () -> new GuixuHorizonInversionMatrixItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC)));

    public static final RegistryObject<Item> NYARLATHOTEP_ECHO_LINK_MODULE = ITEMS.register(
        "nyarlathotep_echo_link_module",
        () -> new NyarlathotepEchoLinkModuleItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC)));

    public static final RegistryObject<Item> SUPER_DISK_ARRAY = ITEMS.register(
        "super_disk_array",
        () -> new SuperDiskArrayItem(new Item.Properties()
            .stacksTo(1)
            .rarity(Rarity.EPIC)
            .fireResistant()));

    public static final RegistryObject<Item> VIRTUAL_ITEM_PROVIDER = ITEMS.register(
        "virtual_item_provider",
        () -> new VirtualItemProviderItem(new Item.Properties()
            .stacksTo(1)
            .rarity(Rarity.RARE)));

    public static final RegistryObject<Item> GUIDE_BOOK = ITEMS.register(
        "guide_book",
        () -> new GuideBookItem(new Item.Properties()
            .stacksTo(1)
            .rarity(Rarity.UNCOMMON)));

    public static final RegistryObject<Item> WALLET = ITEMS.register(
        "wallet",
        () -> new com.dishanhai.gt_shanhai.common.item.WalletItem(new Item.Properties()
            .stacksTo(1)
            .rarity(Rarity.UNCOMMON)));

    /** 额外挂载槽：一个即满足炉温、恒星容器、超净间、重力和任意维度。 */
    public static final RegistryObject<Item> OMNIFORM_NUCLEUS = ITEMS.register(
        "omniform_nucleus",
        () -> new OmniformNucleusItem(new Item.Properties()
            .rarity(Rarity.EPIC)));

    public static final RegistryObject<Item> UNIVERSE_SIMULATION_UNIT = ITEMS.register(
        "universe_simulation_unit",
        () -> new UniverseSimulationUnitItem(new Item.Properties()
            .stacksTo(64)
            .rarity(Rarity.EPIC)));

    public static final RegistryObject<Item> UNIVERSE_CIRCUIT_REASSEMBLY_UNIT = ITEMS.register(
        "universe_circuit_reassembly_unit",
        () -> new UniverseCircuitReassemblyUnitItem(new Item.Properties()
            .stacksTo(64)
            .rarity(Rarity.EPIC)));

    public static final RegistryObject<Item> GENESIS_CALCULATOR = ITEMS.register(
        "genesis_calculator",
        () -> new GenesisCalculatorItem(new Item.Properties()
            .stacksTo(64)
            .rarity(Rarity.EPIC)));

    /** 配方修改器专属开发者工具，不提供配方，只作为命令入口的物品化快捷入口。 */
    public static final RegistryObject<Item> RECIPE_MODIFIER_DEV = ITEMS.register(
        "_recipe_modifier_dev",
        () -> new RecipeModifierDevItem(new Item.Properties()
            .stacksTo(1)
            .rarity(Rarity.EPIC)));

    /** 获取模组版本号，供 KubeJS 调用 */
    public static String getVersion() {
        return net.minecraftforge.fml.ModList.get().getModContainerById(MOD_ID)
                .map(c -> c.getModInfo().getVersion().toString())
                .orElse("unknown");
    }

    public GTDishanhaiMod() {
        LOGGER.info("=== GTDishanhaiMod 构造开始 ===");

        // 注册配置文件 (config/gt_shanhai/gt_shanhai-common.toml)
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, com.dishanhai.gt_shanhai.config.DShanhaiConfig.COMMON_SPEC, "gt_shanhai/gt_shanhai-common.toml");
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT,
                com.dishanhai.gt_shanhai.config.JeiSeriesConfig.SPEC, "gt_shanhai/jei-series-client.toml");
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER,
                com.dishanhai.gt_shanhai.config.StellarLegacyServerConfig.SPEC, "gt_shanhai-stellar-legacy.toml");
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER,
                com.dishanhai.gt_shanhai.config.OrbitalServerConfig.SPEC, "gt_shanhai-chaos-orbital.toml");
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER,
                com.dishanhai.gt_shanhai.common.culture.CultureServerConfig.SPEC, "gt_shanhai-culture.toml");
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER,
                com.dishanhai.gt_shanhai.common.personnel.PersonnelReportConfig.SPEC, "gt_shanhai-personnel.toml");
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT,
                com.dishanhai.gt_shanhai.config.GuixuClientConfig.SPEC, "gt_shanhai/guixu-client.toml");
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT,
                com.dishanhai.gt_shanhai.config.OrbitalClientConfig.SPEC, "gt_shanhai/chaos-orbital-client.toml");
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT,
                        com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.SPEC, "gt_shanhai/ui-client.toml"));
        LOGGER.info("Config registered");

        // 旧版平铺配置 → 分组结构迁移；必须早于任何业务模块读配置
        com.dishanhai.gt_shanhai.config.ShanhaiConfigPaths.migrateLegacyLayout();
        var installation = InstallationCheck.verify();

        // 多方块注册开关：必须在所有模组注册多方块之前读取；扫描与移除在 FMLCommonSetupEvent 完成。
        com.dishanhai.gt_shanhai.config.MultiblockRegistryConfig.load();
        net.minecraftforge.common.crafting.CraftingHelper.register(
                com.dishanhai.gt_shanhai.common.recipe.DShanhaiRecipeEnabledCondition.Serializer.INSTANCE);

        // 加载剥离规则持久化
        com.dishanhai.gt_shanhai.api.DShanhaiRecipeModifierAPI.loadStripRules();
        com.dishanhai.gt_shanhai.api.DShanhaiRecipeModifierAPI.loadReplaceRules();
        com.dishanhai.gt_shanhai.api.DShanhaiRecipeModifierAPI.loadDeleteRules();
        com.dishanhai.gt_shanhai.api.DShanhaiRecipeModifierAPI.loadRecipeToggles();
        // 先恢复规则内存，让客户端首次 JEI 收集就能看到过滤后的配方；lookup 等类型就绪后再统一重建。
        com.dishanhai.gt_shanhai.api.DShanhaiRecipeModifierAPI.loadActivePresets();

        var bus = FMLJavaModLoadingContext.get().getModEventBus();

        // 全部模组完成注册后扫描多方块并按模组写盘，再移除配置禁用的机器。
        com.dishanhai.gt_shanhai.config.MultiblockRegistryConfig.init(bus);

        // 配方库缓存数据包：把 DShanhaiRecipeCache 落盘的 json 常驻注入成数据包，vanilla 原生加载
        bus.addListener(com.dishanhai.gt_shanhai.common.recipe.DShanhaiRecipePackFinder::onAddPackFinders);
        bus.addListener(com.dishanhai.gt_shanhai.api.pack.TextAssetPack::addPack);
        bus.addListener(com.dishanhai.gt_shanhai.api.pack.RuntimeAssetPack::addPack);
        bus.addListener(com.dishanhai.gt_shanhai.common.recipe.EmbeddedRecipeResources::addPack);

        DShanhaiFumos.init(bus);
        BLOCKS.register(bus);
        ITEMS.register(bus);
        MENUS.register(bus);
        com.dishanhai.gt_shanhai.common.block.DShanhaiAE2Blocks.init(bus);

        GTDishanhaiRegistration.REGISTRATE.registerRegistrate();
        bus.register(GTDishanhaiRegistration.REGISTRATE);

        Consumer<GTCEuAPI.RegisterEvent<?, GTRecipeType>> listener = event -> com.dishanhai.gt_shanhai.api.recipe.DShanhaiRecipeTypes.init();
        bus.addGenericListener(GTRecipeType.class, listener);

        // 在 InterModProcessEvent 中注册 PartAbility（此时方块已全部注册完成）
        bus.addListener((net.minecraftforge.fml.event.lifecycle.InterModProcessEvent event) -> {
            com.dishanhai.gt_shanhai.common.machine.DShanhaiMachines.registerPartAbilities();
            event.enqueueWork(com.dishanhai.gt_shanhai.integration.gtladditions.DraconicCollapseInputCompat::install);
        });

        // 网络通道初始化
        com.dishanhai.gt_shanhai.network.ShanhaiNetwork.init();
        com.dishanhai.gt_shanhai.common.culture.CultureNetwork.init();
        com.dishanhai.gt_shanhai.common.culture.GuixuMemorialNetwork.init();
        com.dishanhai.gt_shanhai.network.PersonnelNetwork.init();
        com.dishanhai.gt_shanhai.common.time.ShanhaiClockInit.init();
        com.dishanhai.gt_shanhai.common.recipe.editor.ShanhaiRecipeEditorFactory.register();
        com.dishanhai.gt_shanhai.network.StellarCloudTerminalNetwork.init();
        LOGGER.info("ShanhaiNetwork.init() 完成");

        // 自定义磁盘槽掉落保护（服务端/单机均需注册）
        com.dishanhai.gt_shanhai.common.misc.DiskMachineDropHandler.init();

        appeng.api.storage.StorageCells.addCellHandler(SuperDiskArrayCellHandler.INSTANCE);

        // 注册 tooltip 事件（仅客户端有效 — DistExecutor 防止服务端加载客户端类）
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> {
            com.dishanhai.gt_shanhai.api.DShanhaiItemTooltipAPI.init();
            com.dishanhai.gt_shanhai.api.DShanhaiAttributionAPI.init();
            com.dishanhai.gt_shanhai.common.misc.HaloEndTooltipHandler.init();
            com.dishanhai.gt_shanhai.common.misc.TooltipEffectHandler.init();
            com.dishanhai.gt_shanhai.common.misc.SuperDiskArrayTooltipHandler.init();
            LOGGER.info("Tooltip handlers 注册完成");
        });

        // 服务端就绪后应用剥离+替换规则（配方类型已注册，JEI 尚未初始化）
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(
                (net.minecraftforge.event.server.ServerAboutToStartEvent e) -> {
                    com.dishanhai.gt_shanhai.common.shop.ShopConfig.reload();
                    com.dishanhai.gt_shanhai.common.recipe.DShanhaiDynamicStarCoreStripperRecipes.register();
                    // 配方库缓存：山海的配方库.js 源文件/gtlcore配置没变就跳过重导出；
                    // 变了就把这次 Rhino 真实注册出的配方从 RecipeManager 取出，编码成标准数据包 json 落盘，
                    // 交给 DShanhaiRecipePackFinder 常驻注入，下次开服直接走 vanilla 原生加载。
                    com.dishanhai.gt_shanhai.common.recipe.DShanhaiRecipeCache.exportIfNeeded(e.getServer());
                    // 「禁用原初系列機器」：移除產出被禁機器的配方，時機與鑄幣工廠一致，都在完整匯出後。
                    com.dishanhai.gt_shanhai.common.recipe.PrimordialSeriesRecipeGate.stripLoaded(
                            e.getServer().getRecipeManager());
                    // 必须在完整配方导出后再移除禁用配方，否则缓存会丢失可恢复的配方快照。
                    com.dishanhai.gt_shanhai.api.DShanhaiRecipeModifierAPI.runRuleBatch(
                            com.dishanhai.gt_shanhai.api.DShanhaiRecipeModifierAPI::applyPersistedRecipeToggles);
                    // 禁用状态定稿后只做一次全量重建：重建本身已含 strip/replace/delete/override
                    // 与双表写回，且只在批次收尾发一个同步包。
                    com.dishanhai.gt_shanhai.common.recipe.RecipeRebuildService.rebuildAll(
                            com.dishanhai.gt_shanhai.common.recipe.RecipeRebuildService.RebuildReason.STARTUP);
                    com.dishanhai.gt_shanhai.common.misc.MekanismFurnaceRecipeStripper.strip(e.getServer());
                });

        // 限购总量剩余次数按存档隔离回填/初始化，见 ShopLimitSavedData（不能再等 shop.json 里
        // 那份跨存档共享的数字说了算，否则不同存档会互相"继承"彼此的购买消耗，见反馈）。
        // 必须放 ServerStartingEvent 而不是上面的 ServerAboutToStartEvent——后者此时世界还没加载，
        // server.overworld() 是 null，ShopLimitSavedData.get() 里调 getDataStorage() 会直接 NPE 崩服。
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(
                (net.minecraftforge.event.server.ServerStartingEvent e) -> {
                    com.dishanhai.gt_shanhai.common.shop.ShopConfig.syncLimitsFromSave(e.getServer());
                });

        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(
                net.minecraftforge.eventbus.api.EventPriority.HIGHEST,
                (net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock event) -> {
                    if (event.getItemStack().getItem() instanceof EternalGregTechWorkshopDataModuleItem item) {
                        var result = item.handleBlockUse(event.getLevel(), event.getEntity(), event.getItemStack(), event.getPos());
                        if (result.consumesAction()) {
                            event.setCanceled(true);
                            event.setCancellationResult(result);
                        }
                    }
                });

        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(
                net.minecraftforge.eventbus.api.EventPriority.LOWEST,
                (net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock event) -> {
                    var held = event.getItemStack().getItem();
                    var useItem = GuixuLinkAccess.itemUse(held.getClass(), event.getUseBlock(), event.getUseItem());
                    if (useItem != event.getUseItem()) event.setUseItem(useItem);
                    if (useItem == net.minecraftforge.eventbus.api.Event.Result.DENY) return;
                    net.minecraft.world.InteractionResult result;
                    if (held instanceof GuixuHyperdimensionalLinkModuleItem item) {
                        result = item.handleBlockUse(event.getLevel(), event.getEntity(), event.getItemStack(), event.getPos());
                    } else if (held instanceof GuixuNyarlathotepLinkModuleItem item) {
                        result = item.handleBlockUse(event.getLevel(), event.getEntity(), event.getItemStack(), event.getPos());
                    } else if (held instanceof NyarlathotepEchoLinkModuleItem item) {
                        result = item.handleBlockUse(event.getLevel(), event.getEntity(), event.getItemStack(), event.getPos());
                    } else {
                        return;
                    }
                    if (result.consumesAction()) {
                        event.setCanceled(true);
                        event.setCancellationResult(result);
                    }
                });

        // 服务端启动完成后自动同步所有 SDA 到 kubejs/data（彻底消除手动迁移需求）。
        // SDA 不在这里同步做——只记录目标 tick，真正的加载交给下面延迟 100 tick 的任务。
        // 配方规则必须在这里写回：此时 GTCEu lookup 已定稿，再晚机器会先吃到原配方。
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(
                net.minecraftforge.eventbus.api.EventPriority.LOWEST,
                (net.minecraftforge.event.server.ServerStartedEvent e) -> {
                    sdaAutoSyncTargetTick = e.getServer().getTickCount() + 100;
                    if (com.dishanhai.gt_shanhai.config.DShanhaiConfig.COMMON.developerExportContents.get()
                            || com.dishanhai.gt_shanhai.config.DShanhaiConfig.COMMON.developerExportRecipes.get()) {
                        devExportTargetTick = e.getServer().getTickCount() + 120;
                    }
                    // ServerAboutToStart 时 GTCEu / KubeJS 还会用原数据包配方重建 lookup。
                    // 等服务器起来、查找表定稿后再写一次，效果与 /山海 配方 重载 相同。
                    // 这里只做一轮：reapply 内部就是一次 rebuildAll，重建已含禁用状态与覆写。
                    com.dishanhai.gt_shanhai.api.DShanhaiRecipeModifierAPI.reapplyPersistedLookupRules("server-started");
                    // apply 末尾 GTCEu 会按数据包重建查找表。查找表定稿后再写一次逆熵构成。
                    com.dishanhai.gt_shanhai.common.recipe.PrimordialReverseEntropyRecipes.install(
                            e.getServer().getRecipeManager());
                    com.dishanhai.gt_shanhai.common.recipe.MillenniumFusionRecipes.install(e.getServer());
                    com.dishanhai.gt_shanhai.common.recipe.CoinForgeLoadGate.stripLoaded(
                            e.getServer().getRecipeManager());
                });

        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(
                (net.minecraftforge.event.TickEvent.ServerTickEvent e) -> {
                    if (e.phase != net.minecraftforge.event.TickEvent.Phase.END) return;
                    if (sdaAutoSyncTargetTick < 0) return;
                    if (e.getServer().getTickCount() < sdaAutoSyncTargetTick) return;
                    sdaAutoSyncTargetTick = -1;
                    try {
                        com.dishanhai.gt_shanhai.api.ae.DShanhaiVirtualCellSavedData data =
                                com.dishanhai.gt_shanhai.api.ae.DShanhaiVirtualCellSavedData.get(e.getServer());
                        data.syncAllSdaToContentStore();
                    } catch (Exception ex) {
                        LOGGER.warn("[SDA] 启动自动同步失败: {}", ex.getMessage());
                    }
                    // 顺路后台预热虚拟样板编码的配方输出索引（全量扫描、GTL 体量下秒级）。
                    // 放这里而不是 ServerStartedEvent：启动期的配方剥离规则/缓存失效此时已全部落定，
                    // 预热到的就是最终 revision；异步守护线程执行，不卡登录。
                    com.dishanhai.gt_shanhai.common.item.VirtualPatternEncodingHelper
                            .prewarmRecipeOutputIndexesAsync("server started +100t");
                    // 登入橫幅會掃全部配方 JSON。提前在伺服器執行緒做完，玩家登入只讀快照。
                    com.dishanhai.gt_shanhai.api.DShanhaiRecipeEngine.warmRecipeStats(e.getServer());
                });

        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(
                (net.minecraftforge.event.TickEvent.ServerTickEvent e) -> {
                    if (e.phase != net.minecraftforge.event.TickEvent.Phase.END) return;
                    if (devExportTargetTick < 0) return;
                    if (e.getServer().getTickCount() < devExportTargetTick) return;
                    devExportTargetTick = -1;
                    com.dishanhai.gt_shanhai.common.debug.DevContentExport.run(
                            com.dishanhai.gt_shanhai.config.ShanhaiConfigPaths.devExportDir(),
                            com.dishanhai.gt_shanhai.config.DShanhaiConfig.COMMON.developerExportContents.get(),
                            com.dishanhai.gt_shanhai.config.DShanhaiConfig.COMMON.developerExportRecipes.get());
                });

        // 客户端初始化推迟到 FMLClientSetupEvent（此时 RegistryObject 已可用）
        FMLJavaModLoadingContext.get().getModEventBus().addListener(
            (net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent event) -> {
                com.dishanhai.gt_shanhai.client.ClientInit.init();
                com.dishanhai.gt_shanhai.client.ClientInit.warnAboutInstallation(
                        installation.optional().size(), installation.mods());
                LOGGER.info("ClientInit.init() 完成");
            });

    }
}
