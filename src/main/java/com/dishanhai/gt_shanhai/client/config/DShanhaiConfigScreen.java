package com.dishanhai.gt_shanhai.client.config;

import com.dishanhai.gt_shanhai.api.structure.GTStructureResources;
import com.dishanhai.gt_shanhai.config.CultureDisplayConfig;
import com.dishanhai.gt_shanhai.config.DShanhaiConfig;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig;
import com.dishanhai.gt_shanhai.config.DShanhaiConfig.ConfigValues.RecipeTypePatternSwitchMode;
import com.dishanhai.gt_shanhai.config.DShanhaiConfig.ConfigValues.SphereStyleOverride;
import com.dishanhai.gt_shanhai.config.DShanhaiConfig.ConfigValues.VirtualProviderMode;
import com.dishanhai.gt_shanhai.config.DShanhaiConfig.ConfigValues.JeiBookmarkMode;
import com.dishanhai.gt_shanhai.jei.JeiBookmarkExclusions;
import com.dishanhai.gt_shanhai.client.loading.ShanhaiLoadingPreferences;
import com.dishanhai.gt_shanhai.client.loading.BrandMotion;
import com.dishanhai.gt_shanhai.client.loading.StarHarvesterSettings;

import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.api.ConfigCategory;
import me.shedaniel.clothconfig2.api.ConfigEntryBuilder;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * 山海模组配置界面（客户端，基于 cloth-config）。
 *
 * <p>模组列表「配置」按钮走 Forge 的 {@code ConfigScreenHandler} 扩展点，
 * 由 {@code ClientInit} 注册工厂指向本类 {@link #build(Screen)}。
 * 界面把 {@link DShanhaiConfig#COMMON} 的各 {@code ForgeConfigSpec.*Value}
 * 映射成 cloth 的可视条目，保存时通过每项 {@code setSaveConsumer} 调 {@code .set()} 写回，
 * ForgeConfigSpec 自动持久化到 {@code config/gt_shanhai/gt_shanhai-common.toml}。</p>
 *
 * <p>本类只在客户端加载（cloth-config 是客户端 GUI 库），服务端不触及。</p>
 */
public final class DShanhaiConfigScreen {

    private DShanhaiConfigScreen() {}

    public static Screen build(Screen parent) {
        var cfg = DShanhaiConfig.COMMON;
        ConfigBuilder builder = ConfigBuilder.create()
                .setParentScreen(parent)
                .setTitle(Component.literal("山海私货 配置"));
        ConfigEntryBuilder e = builder.entryBuilder();

        JeiSeriesOptions.add(builder, e);
        ShanhaiUiClientConfig.SERIES_TOOLTIP.addOptions(builder, e);
        ConfigCategory appearance = builder.getOrCreateCategory(Component.translatable("config.gt_shanhai.ui.category"));
        appearance.addEntry(e.startBooleanToggle(Component.translatable("config.gt_shanhai.ui.clear_glass"),
                        com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.clearGlass())
                .setDefaultValue(false)
                .setTooltip(Component.translatable("config.gt_shanhai.ui.clear_glass.tooltip"))
                .setSaveConsumer(com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig::setClearGlass).build());
        knowledgeOptions(builder, e);
        cultureOptions(builder, e);
        var stellar = builder.getOrCreateCategory(Component.translatable("config.gt_shanhai.stellar_background"));
        var quality = ShanhaiUiClientConfig.StellarBackgroundQuality.current();
        stellar.addEntry(e.startEnumSelector(Component.translatable("config.gt_shanhai.stellar_background.quality"),
                        ShanhaiUiClientConfig.StellarBackgroundQuality.class, quality)
                .setDefaultValue(ShanhaiUiClientConfig.StellarBackgroundQuality.ADAPTIVE)
                .setEnumNameProvider(value -> Component.translatable("config.gt_shanhai.stellar_background.quality."
                        + value.name().toLowerCase(Locale.ROOT)))
                .setSaveConsumer(ShanhaiUiClientConfig.StellarBackgroundQuality::set).build());
        stellar.addEntry(e.startBooleanToggle(Component.translatable("config.gt_shanhai.stellar_background.reduced_motion"),
                        ShanhaiUiClientConfig.stellarBackgroundReducedMotion())
                .setDefaultValue(false)
                .setSaveConsumer(ShanhaiUiClientConfig::setStellarBackgroundReducedMotion).build());

        // 山海雙階段載入：獨立 client 設定，在啟動 reload 前即可讀取。
        ConfigCategory loading = builder.getOrCreateCategory(Component.literal("山海载入动画"));
        backgroundOptions(builder, e, loading);
        loading.addEntry(e.startEnumSelector(Component.translatable("gui.gt_shanhai.loading.brand.intro"),
                        BrandMotion.Intro.class, ShanhaiLoadingPreferences.brandIntro())
                .setDefaultValue(BrandMotion.Intro.FULL)
                .setEnumNameProvider(mode -> Component.translatable("gui.gt_shanhai.loading.brand.intro." + mode.name().toLowerCase(Locale.ROOT)))
                .setSaveConsumer(ShanhaiLoadingPreferences::setBrandIntro).build());
        loading.addEntry(e.startEnumSelector(Component.translatable("gui.gt_shanhai.loading.brand.quality"),
                        BrandMotion.Quality.class, ShanhaiLoadingPreferences.brandQuality())
                .setDefaultValue(BrandMotion.Quality.STANDARD)
                .setEnumNameProvider(mode -> Component.translatable("gui.gt_shanhai.loading.brand.quality." + mode.name().toLowerCase(Locale.ROOT)))
                .setSaveConsumer(ShanhaiLoadingPreferences::setBrandQuality).build());
        loading.addEntry(e.startBooleanToggle(Component.literal("世界資料非同步載入"),
                com.dishanhai.gt_shanhai.client.loading.ShanhaiLoadingPreferences.asyncWorldData())
                .setDefaultValue(true).setSaveConsumer(com.dishanhai.gt_shanhai.client.loading.ShanhaiLoadingPreferences::setAsyncWorldData)
                .setTooltip(tip("玩家選擇世界後，資料包、登錄表及配方在專用工作者依序載入", "主執行緒繼續更新視窗；JEI 與 OpenGL 保持原執行緒", "若第三方模組要求世界資料在主執行緒套用，可關閉此項相容回退")).build());
        loading.addEntry(e.startBooleanToggle(Component.literal("载入 CPU 与配置量抽样"),
                com.dishanhai.gt_shanhai.client.loading.ShanhaiLoadingPreferences.sampling())
                .setDefaultValue(true).setSaveConsumer(com.dishanhai.gt_shanhai.client.loading.ShanhaiLoadingPreferences::setSampling)
                .setTooltip(tip("使用 JDK 内建 JFR，20ms CPU 抽样，补充其他模组自有线程的热点", "只在两段载入期间记录，滚动上限 32MiB；配置量抽样是估计值", "可单独关闭，保留直接计时与 CPU/配置统计")).build());
        loading.addEntry(e.startBooleanToggle(Component.literal("载入性能分析器"),
                com.dishanhai.gt_shanhai.client.loading.ShanhaiLoadingPreferences.profiling())
                .setDefaultValue(true).setSaveConsumer(com.dishanhai.gt_shanhai.client.loading.ShanhaiLoadingPreferences::setProfiling)
                .setTooltip(tip("记录资源加载、资料包与配方慢项、CPU 时间和分配量", "主菜单「载入分析」或 /shloading 查看，报告自动写入 client/loading_reports", "单笔配方仅量耗时以控制分析开销")).build());
        loading.addEntry(e.startBooleanToggle(Component.literal("启动初始化动画"),
                com.dishanhai.gt_shanhai.client.loading.ShanhaiLoadingPreferences.startup())
                .setDefaultValue(true).setSaveConsumer(com.dishanhai.gt_shanhai.client.loading.ShanhaiLoadingPreferences::setStartup)
                .setTooltip(tip("显示 Forge 初始化工作与实际资源加载进度", "装入寰宇初启服务并在 Forge 配置中选用后，也应用于独立早期窗口")).build());
        loading.addEntry(e.startBooleanToggle(Component.literal("进入世界动画"),
                com.dishanhai.gt_shanhai.client.loading.ShanhaiLoadingPreferences.world())
                .setDefaultValue(true).setSaveConsumer(com.dishanhai.gt_shanhai.client.loading.ShanhaiLoadingPreferences::setWorld)
                .setTooltip(tip("显示资料包、配方解析与同步、出生区块准备", "加载细节过长时自动分页，也可用鼠标滚轮翻页")).build());
        loading.addEntry(e.startBooleanToggle(Component.literal("载入时减少动态效果"),
                com.dishanhai.gt_shanhai.client.loading.ShanhaiLoadingPreferences.reduceMotion())
                .setDefaultValue(false).setSaveConsumer(com.dishanhai.gt_shanhai.client.loading.ShanhaiLoadingPreferences::setReduceMotion)
                .setTooltip(tip("停止星点闪烁、环流与进度游标运动，保留工作详情与真实数字")).build());
        loading.addEntry(e.startBooleanToggle(Component.translatable("gui.gt_shanhai.config.loading.world_details"),
                ShanhaiLoadingPreferences.worldDetails()).setDefaultValue(false)
                .setSaveConsumer(ShanhaiLoadingPreferences::setWorldDetails).build());
        loading.addEntry(e.startBooleanToggle(Component.translatable("gui.gt_shanhai.config.loading.announcement_animation"),
                ShanhaiLoadingPreferences.announcementAnimation()).setDefaultValue(true)
                .setSaveConsumer(ShanhaiLoadingPreferences::setAnnouncementAnimation).build());
        loading.addEntry(e.startBooleanToggle(Component.translatable("gt_shanhai.sponsor.online"),
                ShanhaiLoadingPreferences.sponsorOnline()).setDefaultValue(true)
                .setSaveConsumer(ShanhaiLoadingPreferences::setSponsorOnline).build());
        loading.addEntry(e.startBooleanToggle(Component.translatable("gt_shanhai.sponsor.meteors"),
                ShanhaiLoadingPreferences.sponsorMeteors()).setDefaultValue(true)
                .setSaveConsumer(ShanhaiLoadingPreferences::setSponsorMeteors).build());

        // ===== 特大号标签过滤总线 =====
        ConfigCategory tagBus = builder.getOrCreateCategory(Component.literal("标签过滤总线"));
        tagBus.addEntry(e.startIntField(Component.literal("每页槽位数"), cfg.tagBusSlotsPerPage.get())
                .setDefaultValue(16).setMin(1).setMax(256)
                .setTooltip(tip("UI 每页显示的槽位数"))
                .setSaveConsumer(cfg.tagBusSlotsPerPage::set).build());
        tagBus.addEntry(e.startIntField(Component.literal("最大页数"), cfg.tagBusMaxPages.get())
                .setDefaultValue(50).setMin(1).setMax(1000)
                .setTooltip(tip("最大页数"))
                .setSaveConsumer(cfg.tagBusMaxPages::set).build());
        tagBus.addEntry(e.startIntField(Component.literal("最大拉取种类数"), cfg.tagBusSlotsCount.get())
                .setDefaultValue(32).setMin(1).setMax(256)
                .setTooltip(tip("最大拉取种类数（配置槽位总数）"))
                .setSaveConsumer(cfg.tagBusSlotsCount::set).build());

        // ===== 维护仓 =====
        ConfigCategory maint = builder.getOrCreateCategory(Component.literal("维护仓"));
        maint.addEntry(e.startBooleanToggle(Component.literal("启用维护仓绕过"), cfg.maintenanceHatchEnabled.get())
                .setDefaultValue(true)
                .setTooltip(tip("设为 false 可禁用绕过功能，但维护仓仍可放置"))
                .setSaveConsumer(cfg.maintenanceHatchEnabled::set).build());

        // ===== 并行相关 =====
        ConfigCategory parallel = builder.getOrCreateCategory(Component.literal("并行"));
        parallel.addEntry(e.startBooleanToggle(Component.literal("并行全面覆写"), cfg.parallelForceMode.get())
                .setDefaultValue(false)
                .setTooltip(tip("false=精准覆写（仅已知机器类），true=全面覆写（尝试覆写所有机器）",
                        "开启后可突破纳米核心等机器内部的 8192 并行限制"))
                .setSaveConsumer(cfg.parallelForceMode::set).build());
        parallel.addEntry(e.startBooleanToggle(Component.literal("枢纽并行作为产出倍率"), cfg.hubOutputMultiplier.get())
                .setDefaultValue(false)
                .setTooltip(tip("false=禁用枢纽并行/线程倍率产出，枢纽仅提供电压绕过和维护",
                        "true=启用枢纽并行/线程值作为产出倍率（原行为）"))
                .setSaveConsumer(cfg.hubOutputMultiplier::set).build());
        parallel.addEntry(e.startDoubleField(Component.literal("超级并行倍率补偿系数"), cfg.superParallelMultiplier.get())
                .setDefaultValue(1.0D).setMin(1.0D).setMax(1.0E15D)
                .setTooltip(tip("寰宇并行超限器配方倍率补偿系数（默认 1.0）",
                        "1.0=每配方独立 Long.MAX 并行；>1.0=在结果上乘此系数",
                        "建议范围 1.0 ~ 1.0E12"))
                .setSaveConsumer(cfg.superParallelMultiplier::set).build());
        parallel.addEntry(e.startLongField(Component.translatable("gt_shanhai.asteria.config.base"),
                        cfg.asteriaBaseMultiplier.get())
                .setDefaultValue(1L).setMin(1L).setMax(Long.MAX_VALUE)
                .setTooltip(Component.translatable("gt_shanhai.asteria.config.base_hint"))
                .setSaveConsumer(cfg.asteriaBaseMultiplier::set).build());

        // ===== 机器行为 =====
        ConfigCategory machine = builder.getOrCreateCategory(Component.literal("机器行为"));
        machine.addEntry(e.startBooleanToggle(Component.literal("大明科技全配方模式"), cfg.nineIndustrialShuffle.get())
                .setDefaultValue(true)
                .setTooltip(tip("true=每大类聚合搜索全部子配方类型",
                        "false=仅搜索主配方类型（性能更好）"))
                .setSaveConsumer(cfg.nineIndustrialShuffle::set).build());
        machine.addEntry(e.startBooleanToggle(Component.literal("模块脱离主机独立运行"), cfg.modulesWorkWithoutHost.get())
                .setDefaultValue(false)
                .setTooltip(tip("false=模块必须有主机才能运行",
                        "true=模块脱离主机后可独立运行配方"))
                .setSaveConsumer(cfg.modulesWorkWithoutHost::set).build());
        machine.addEntry(e.startBooleanToggle(Component.literal("禁用铸币工厂"), cfg.disableCoinForge.get())
                .setDefaultValue(false)
                .setTooltip(tip("默认关闭：注册原初铸币工厂并加载 coin_forge 配方",
                        "开启后不注册该机器，并移除 coin_forge 配方和产出该机器的配方",
                        "需重启生效。已放置的铸币工厂会因方块未注册而丢失"))
                .setSaveConsumer(cfg.disableCoinForge::set).build());
        machine.addEntry(e.startBooleanToggle(Component.literal("禁用原初系列机器"),
                        cfg.disablePrimordialSeriesMachines.get())
                .setDefaultValue(false)
                .setTooltip(tip("只禁用配方类型全部来自 gtceu / gtlcore / gtladditions 的原初模块",
                        "例：原初临界加工模块（没有 gt_shanhai 自建配方类型）",
                        "带 gt_shanhai 自建配方类型的机器不会被禁用（如原初分歧发生器）",
                        "被动模块与主机本体始终保留",
                        "方块仍注册、旧存档不损坏；需重启生效"))
                .setSaveConsumer(cfg.disablePrimordialSeriesMachines::set).build());
        machine.addEntry(e.startBooleanToggle(Component.literal("允许引擎无条件安装任意原初模块"),
                        cfg.primordialEngineAllowAnyModule.get())
                .setDefaultValue(false)
                .setTooltip(tip("默认关闭：按下方物品 ID 黑名单限制普通原始终焉引擎",
                        "开启后忽略此黑名单，允许普通引擎运行任意原初模块",
                        "仅控制宿主准入；机器禁用与配方其他运行条件仍按原配置检查"))
                .setSaveConsumer(cfg.primordialEngineAllowAnyModule::set).build());
        machine.addEntry(e.startStrList(Component.literal("原始引擎模块物品 ID 黑名单"),
                        new ArrayList<>(cfg.primordialEngineBlockedModuleItemIds.get()))
                .setDefaultValue(new ArrayList<>(cfg.primordialEngineBlockedModuleItemIds.getDefault()))
                .setTooltip(tip("默认十种高阶原初模块，可自行增删完整物品 ID：命名空间:物品名",
                        "删除 ID 即允许该模块在普通引擎运行；清空列表表示全部允许",
                        "名单内模块可安装，但必须接入已成型归墟或由归墟超维度链接接管才能工作",
                        "上方全局开关开启时不使用此名单，保存后最迟下一工作 tick 生效"))
                .setCellErrorSupplier(id -> DShanhaiConfig.isValidModuleItemId(id) ? Optional.empty()
                        : Optional.of(Component.literal("请输入完整物品 ID：命名空间:物品名")))
                .setSaveConsumer(list -> cfg.primordialEngineBlockedModuleItemIds.set(list)).build());
        machine.addEntry(e.startBooleanToggle(Component.literal("原初模块旧式无限制模式"),
                        cfg.primordialModuleUnrestrictedMode.get())
                .setDefaultValue(false)
                .setTooltip(tip("默认关闭：检查超净间、重力、维度、线圈温度和恒星热力容器等级",
                        "研究/数据访问条件不作为原初模块的额外挂载限制",
                        "开启后恢复旧行为：除重力外不检查上述额外挂载限制"))
                .setSaveConsumer(cfg.primordialModuleUnrestrictedMode::set).build());
        machine.addEntry(e.startBooleanToggle(Component.literal("递归反演阵列破除子模块限制"), cfg.recursiveReverseArrayBypassModuleRestrictions.get())
                .setDefaultValue(false)
                .setTooltip(tip("false=保持原逻辑：催化剂/聚焦材料/温度/运行状态全部正常检查",
                        "true=子模块成型并连接阵列时视作满状态参与递归反演增益"))
                .setSaveConsumer(cfg.recursiveReverseArrayBypassModuleRestrictions::set).build());
        machine.addEntry(e.startIntField(Component.literal("ME 磁盘仓室槽位数"), cfg.meDiskHatchSlots.get())
                .setDefaultValue(108).setMin(1).setMax(256)
                .setTooltip(tip("默认 108，修改后需重新放置仓室生效"))
                .setSaveConsumer(cfg.meDiskHatchSlots::set).build());
        machine.addEntry(e.startBooleanToggle(Component.literal("AE 库存增量刷新缓存"), cfg.aeStorageDeltaCacheEnabled.get())
                .setDefaultValue(true)
                .setTooltip(tip("true=仅当 NetworkStorage.insert/extract 记录到变化时才全量重扫库存（省一个 tick 的重扫开销）",
                        "false=每 tick 强制全量重扫，保证取出磁盘、无限盘挂载等不走 insert/extract 的变化也及时刷新",
                        "⚠ 无限盘/ExtendedAE 库存闪烁、下单误报“材料不足”时请关闭此项",
                        "改动后需重进存档生效"))
                .setSaveConsumer(cfg.aeStorageDeltaCacheEnabled::set).build());
        machine.addEntry(e.startIntField(Component.literal("AE 库存强制重扫间隔"), cfg.aeStorageForceRescanTicks.get())
                .setDefaultValue(40).setMin(10).setMax(1200)
                .setTooltip(tip("仅在增量缓存开启时生效，单位 tick，默认 40（2 秒）",
                        "存储总线背后的箱子/机器被管道、漏斗或玩家直接改动时，不走 insert/extract",
                        "此安全网保证这类变化最迟 N tick 内被看见"))
                .setSaveConsumer(cfg.aeStorageForceRescanTicks::set).build());
        machine.addEntry(e.startEnumSelector(Component.literal("原始终焉引擎球体渲染风格"),
                        SphereStyleOverride.class, cfg.primordialSphereStyle.get())
                .setDefaultValue(SphereStyleOverride.FOLLOW_MACHINE)
                .setTooltip(tip("FOLLOW_MACHINE=跟随每台机器 GUI 侧栏的切换按钮（默认）",
                        "UNIVERSE=强制全部渲染成鸿蒙微型宇宙",
                        "NEUTRON_STAR=强制全部渲染成中子星",
                        "纯客户端显示偏好：只影响你自己看到的画面，不改写机器状态，也不影响其他玩家",
                        "保存后即时生效，无需重进存档"))
                .setSaveConsumer(cfg.primordialSphereStyle::set).build());

        // ===== 虚拟物品提供器 =====
        ConfigCategory vip = builder.getOrCreateCategory(Component.literal("虚拟物品提供器"));
        vip.addEntry(e.startEnumSelector(Component.literal("下单校验模式"), VirtualProviderMode.class, cfg.virtualProviderMode.get())
                .setDefaultValue(VirtualProviderMode.AE_TARGET_CHECK)
                .setTooltip(tip("AE_TARGET_CHECK=检查网络真实目标物并解成镜像；不依赖供应机",
                        "SUPPLY_MACHINE=检查同网络供应机槽内是否存在目标物"))
                .setSaveConsumer(cfg.virtualProviderMode::set).build());
        vip.addEntry(e.startStrList(Component.literal("自动包裹排除物品 ID"), new ArrayList<>(cfg.virtualProviderAutoWrapExclusions.get()))
                .setDefaultValue(List.of("gtceu:programmed_circuit"))
                .setTooltip(tip("这些物品写样板时不包裹为虚拟提供器，按原物品直接写入保留 NBT"))
                .setSaveConsumer(list -> cfg.virtualProviderAutoWrapExclusions.set(list)).build());
        vip.addEntry(e.startBooleanToggle(Component.translatable("config.gt_shanhai.virtual_item_provider.restore_omitted"),
                        cfg.virtualProviderForceWrapOmittedNonConsumables.get())
                .setDefaultValue(true)
                .setTooltip(Component.translatable("config.gt_shanhai.virtual_item_provider.restore_omitted.tooltip"))
                .setSaveConsumer(cfg.virtualProviderForceWrapOmittedNonConsumables::set).build());
        vip.addEntry(e.startBooleanToggle(Component.literal("编码时写入配方 ID"), cfg.encodeWriteRecipeId.get())
                .setDefaultValue(true)
                .setTooltip(tip("开启：样板编码和快速编码上传都写入精确配方 ID（默认）",
                        "关闭：两边都不写。已有样板上的旧 ID 不会被清掉"))
                .setSaveConsumer(cfg.encodeWriteRecipeId::set).build());
        vip.addEntry(e.startBooleanToggle(Component.literal("编码时写入虚拟供应器"), cfg.encodeWriteVirtualProvider.get())
                .setDefaultValue(true)
                .setTooltip(tip("开启：不消耗输入按原规则写成虚拟供应器（默认）",
                        "关闭：样板编码和快速编码上传都保留原物品或流体"))
                .setSaveConsumer(cfg.encodeWriteVirtualProvider::set).build());

        // ===== 配方类型样板总成 =====
        ConfigCategory pattern = builder.getOrCreateCategory(Component.literal("配方类型样板总成"));
        pattern.addEntry(e.startBooleanToggle(
                        Component.translatable("config.gt_shanhai.recipe_type_pattern_buffer.require_stellar"),
                        cfg.requireStellarPatternBuffer.get())
                .setDefaultValue(true)
                .setTooltip(Component.translatable("config.gt_shanhai.recipe_type_pattern_buffer.require_stellar.tooltip"))
                .setSaveConsumer(cfg.requireStellarPatternBuffer::set).build());
        pattern.addEntry(e.startEnumSelector(Component.literal("主机配方类型联动模式"), RecipeTypePatternSwitchMode.class, cfg.recipeTypePatternSwitchMode.get())
                .setDefaultValue(RecipeTypePatternSwitchMode.VIRTUAL_ACTIVE_TYPE)
                .setTooltip(tip("PROGRAMMABLE_HATCH_REQUIRED=需可编程仓随主机成型才切类型",
                        "VIRTUAL_ACTIVE_TYPE=不要求可编程仓，但默认只执行宿主支持的类型"))
                .setSaveConsumer(cfg.recipeTypePatternSwitchMode::set).build());
        pattern.addEntry(e.startBooleanToggle(Component.literal("允许执行宿主不支持的虚拟配方类型"),
                        cfg.recipeTypePatternAllowUnsupportedHostRecipeTypes.get())
                .setDefaultValue(false)
                .setTooltip(tip("默认关闭：样板类型必须存在于主机当前配方类型集合",
                        "⚠ 作弊/破限兼容：开启后恢复旧行为，允许完整 GTRecipe 绕过主机配方类型限制直接执行"))
                .setSaveConsumer(cfg.recipeTypePatternAllowUnsupportedHostRecipeTypes::set).build());
        pattern.addEntry(e.startBooleanToggle(Component.literal("作弊：允许星律虚拟执行链破限"),
                        cfg.recipeTypePatternAllowCheatVirtualExecution.get())
                .setDefaultValue(false)
                .setTooltip(tip("默认关闭：AE 已下单槽位正常执行，未下单槽位不会主动预填原料",
                        "默认关闭：遵守宿主配方类型、并行和机器条件",
                        "⚠ 作弊/破限兼容：开启后允许未下单首配预填，并跳过宿主 beforeWorking/part 检查",
                        "可能绕过内部小机器槽、模式/维护条件；普通耗材仍按宿主并行夹限"))
                .setSaveConsumer(cfg.recipeTypePatternAllowCheatVirtualExecution::set).build());
        pattern.addEntry(e.startStrList(Component.literal("星律共享搜索集"),
                        new ArrayList<>(cfg.recipeTypeSharedSearchSets.get()))
                .setDefaultValue(List.of("gtceu:chemical_reactor,gtceu:large_chemical_reactor"))
                .setTooltip(tip("每条 = 一组逗号分隔的配方类型ID（带命名空间），同组类型互相视为可共同搜索/执行",
                        "例：gtceu:chemical_reactor,gtceu:large_chemical_reactor",
                        "化反样板可在大型化反宿主执行、反之亦然；按组精确授权，不同于上面的全放开开关",
                        "空列表 = 保持严格隔离"))
                .setSaveConsumer(list -> cfg.recipeTypeSharedSearchSets.set(list)).build());
        pattern.addEntry(e.startIntField(Component.literal("卡死告警延迟（秒）"), cfg.recipeTypePatternStuckWarningSeconds.get())
                .setDefaultValue(10).setMin(1).setMax(3600)
                .setTooltip(tip("样板槽收到 AE 下单原料后，延迟结束时原料仍完整留在槽内，就向附近玩家与下单玩家广播",
                        "默认 10 秒，避开主机低并行刚开始吃料时的误报"))
                .setSaveConsumer(cfg.recipeTypePatternStuckWarningSeconds::set).build());
        pattern.addEntry(e.startIntField(Component.literal("每行样板槽位数"), cfg.recipeTypePatternsPerRow.get())
                .setDefaultValue(10).setMin(1).setMax(16)
                .setTooltip(tip("修改后重启生效：已放置的总成在下次区块加载时采用新配置",
                        "调小会裁剪槽位，被裁槽位里的样板会掉在机器位置，内部缓冲料无法保留，改小前请先清空高位槽"))
                .setSaveConsumer(cfg.recipeTypePatternsPerRow::set).build());
        pattern.addEntry(e.startIntField(Component.literal("每页行数"), cfg.recipeTypeRowsPerPage.get())
                .setDefaultValue(10).setMin(1).setMax(16)
                .setTooltip(tip("生效方式与裁剪风险同每行样板槽位数"))
                .setSaveConsumer(cfg.recipeTypeRowsPerPage::set).build());
        pattern.addEntry(e.startIntField(Component.literal("最大页数"), cfg.recipeTypeMaxPages.get())
                .setDefaultValue(10).setMin(1).setMax(64)
                .setTooltip(tip("总槽位 = 每行槽位 × 每页行数 × 最大页数，默认 10×10×10 = 1000",
                        "生效方式与裁剪风险同每行样板槽位数"))
                .setSaveConsumer(cfg.recipeTypeMaxPages::set).build());
        pattern.addEntry(e.startIntField(Component.literal("通配符槽每页格数"), cfg.recipeTypeWildcardSlotsPerPage.get())
                .setDefaultValue(10).setMin(1).setMax(16)
                .setTooltip(tip("星律通配符样板槽一页显示的格数，默认 10",
                        "总槽位 = 每页格数 × 页数，默认 20",
                        "修改后重启生效；调小会把高位槽里的通配样板掉在机器位置"))
                .setSaveConsumer(cfg.recipeTypeWildcardSlotsPerPage::set).build());
        pattern.addEntry(e.startIntField(Component.literal("通配符槽页数"), cfg.recipeTypeWildcardMaxPages.get())
                .setDefaultValue(2).setMin(1).setMax(64)
                .setTooltip(tip("继续加大页数即可追加通配符槽位",
                        "生效方式与裁剪风险同通配符槽每页格数"))
                .setSaveConsumer(cfg.recipeTypeWildcardMaxPages::set).build());
        pattern.addEntry(e.startLongField(Component.literal("虚拟供料单次并行上限"), cfg.patternVirtualSupplyBatchParallel.get())
                .setDefaultValue(65536L).setMin(1L).setMax(Long.MAX_VALUE)
                .setTooltip(tip("首配路径单个样板槽位单次从无线 ME 网络真实提取的目标并行批量上限",
                        "实际并行取此值与网络真实库存的较小值，不会超过网络库存",
                        "不影响配方类型选择集本身的机器最大并行上限"))
                .setSaveConsumer(cfg.patternVirtualSupplyBatchParallel::set).build());

        // ===== 高级样板包装箱 =====
        ConfigCategory patternBox = builder.getOrCreateCategory(Component.literal("高级样板包装箱"));
        patternBox.addEntry(e.startIntField(Component.literal("每行样板槽位数"), cfg.advancedPatternBoxPatternsPerRow.get())
                .setDefaultValue(9).setMin(1).setMax(16)
                .setTooltip(tip("总容量 = 每行槽位 × 每页行数 × 最大页数，默认 9×6×4 = 216"))
                .setSaveConsumer(cfg.advancedPatternBoxPatternsPerRow::set).build());
        patternBox.addEntry(e.startIntField(Component.literal("每页行数"), cfg.advancedPatternBoxRowsPerPage.get())
                .setDefaultValue(6).setMin(1).setMax(8)
                .setTooltip(tip("调大会撑高 GUI，小分辨率或大 GUI 缩放下可能超出屏幕"))
                .setSaveConsumer(cfg.advancedPatternBoxRowsPerPage::set).build());
        patternBox.addEntry(e.startIntField(Component.literal("最大页数"), cfg.advancedPatternBoxMaxPages.get())
                .setDefaultValue(4).setMin(1).setMax(64)
                .setTooltip(tip("调大后下次打开包装箱即按新容量扩容",
                        "调小不会丢样板：高位槽有样板时实际槽位保持原尺寸，清空后才缩回"))
                .setSaveConsumer(cfg.advancedPatternBoxMaxPages::set).build());

        // ===== 样板总成工具箱 =====
        ConfigCategory toolkit = builder.getOrCreateCategory(Component.literal("样板总成工具箱"));
        toolkit.addEntry(e.startIntField(Component.literal("剪贴板预览上限"), cfg.patternBufferToolkitPreviewLimit.get())
                .setDefaultValue(270).setMin(9).setMax(2048)
                .setTooltip(tip("面板最多渲染的样板数，默认 270 = 9 列 × 30 行，面板内滚动查看",
                        "只影响预览，不限制剪贴板实际容量：超出部分照常复制/剪切/套用，只是不在面板里画出来",
                        "每个预览格都要同步给客户端，调太大会卡顿甚至撑爆数据包"))
                .setSaveConsumer(cfg.patternBufferToolkitPreviewLimit::set).build());

        // ===== JEI =====
        ConfigCategory jei = builder.getOrCreateCategory(Component.literal("JEI"));
        jei.addEntry(e.startEnumSelector(Component.literal("配方侧边收藏模式"),
                        JeiBookmarkMode.class, cfg.jeiBookmarkMode.get())
                .setDefaultValue(JeiBookmarkMode.MISSING_ITEMS)
                .setTooltip(tip("MISSING_ITEMS=收藏当前配方中 AE 网络存储低于单次需求量的输入物品或流体",
                        "NO_RECIPE_ITEMS=收藏当前配方中 AE 网络没有对应样板合成流程的输入物品或流体",
                        "COMBINED=仅在无 AE 主产物样板且数量不足时收藏；数量极高时视为足够",
                        "保存后下一次渲染 tooltip 即反映新模式"))
                .setSaveConsumer(cfg.jeiBookmarkMode::set).build());
        jei.addEntry(e.startStrList(Component.literal("被排除的配方收藏物"),
                        new ArrayList<>(cfg.jeiBookmarkExclusions.get()))
                .setDefaultValue(new ArrayList<>(JeiBookmarkExclusions.DEFAULTS))
                .setTooltip(tip("命中的物品不会进入配方收藏",
                        "只写物品 ID：不论 NBT 都拒绝，例 gtceu:data_module",
                        "物品ID{SNBT}：ID 相同且 NBT 包含这些键值才拒绝",
                        "字符串值 * 表示该键存在且非空，例 gtceu:data_stick{assembly_line_research:{research_id:\"*\"}}",
                        "也接受 Item.of('物品ID', '{SNBT}')",
                        "保存后下一次点收藏即生效"))
                .setSaveConsumer(list -> cfg.jeiBookmarkExclusions.set(list)).build());

        // ===== 山海商店 =====
        ConfigCategory shop = builder.getOrCreateCategory(Component.literal("商店"));
        shop.addEntry(e.startBooleanToggle(Component.literal("停用商店"), cfg.shopDisabled.get())
                .setDefaultValue(cfg.shopDisabled.getDefault())
                .setTooltip(tip("停用后所有玩家均不能交易，管理员可重新启用"))
                .setSaveConsumer(cfg.shopDisabled::set).build());
        shop.addEntry(e.startLongField(Component.literal("货币兑换基础限额"), cfg.shopCurrencySaleLimit.get())
                .setDefaultValue(cfg.shopCurrencySaleLimit.getDefault()).setMin(0L).setMax(Long.MAX_VALUE)
                .setTooltip(tip("每位玩家各币种独立计数；设为 0 可禁止出售"))
                .setSaveConsumer(cfg.shopCurrencySaleLimit::set).build());
        shop.addEntry(e.startLongField(Component.literal("货币限额刷新周期（秒）"), cfg.shopCurrencySalePeriodSeconds.get())
                .setDefaultValue(cfg.shopCurrencySalePeriodSeconds.getDefault()).setMin(1L)
                .setMax(com.dishanhai.gt_shanhai.common.shop.CurrencySaleLimit.MAX_SECONDS)
                .setTooltip(tip("从首次成功出售起算"))
                .setSaveConsumer(cfg.shopCurrencySalePeriodSeconds::set).build());
        shop.addEntry(e.startLongField(Component.literal("SDA 打包阈值"), cfg.shopSdaPackThreshold.get())
                .setDefaultValue(1000L).setMin(1L).setMax(Long.MAX_VALUE)
                .setTooltip(tip("非 AE 模式下，单次购买货物总量 ≥ 此值时打包成超级磁盘阵列赠送（而非塞背包）",
                        "默认 1000；设 1 则任何购买都给 SDA"))
                .setSaveConsumer(cfg.shopSdaPackThreshold::set).build());
        shop.addEntry(e.startLongField(Component.literal("奖励抽取次数上限"), cfg.shopRewardRollCap.get())
                .setDefaultValue(1_000_000L).setMin(1L).setMax(Long.MAX_VALUE)
                .setTooltip(tip("奖励表模式单次购买最多独立随机抽取的次数，超出部分留到下次购买",
                        "每次抽取都在服务端主线程同步跑完，调太大可能卡死甚至触发看门狗崩服",
                        "FTBQ 模式实际仍会夹到 Integer.MAX_VALUE"))
                .setSaveConsumer(cfg.shopRewardRollCap::set).build());
        shop.addEntry(e.startBooleanToggle(Component.literal("AE 模式禁止注入"), cfg.shopAeDeliverDisabled.get())
                .setDefaultValue(false)
                .setTooltip(tip("开启后 AE 模式只用来拉取材料付款/检索库存，购买/兑换得到的物品一律正常交付（进背包/按 SDA 打包阈值打包），不再注入 AE 网络"))
                .setSaveConsumer(cfg.shopAeDeliverDisabled::set).build());
        shop.addEntry(e.startLongField(Component.literal("AE 注入限额"), cfg.shopAeInjectMin.get())
                .setDefaultValue(64L).setMin(1L).setMax(Long.MAX_VALUE)
                .setTooltip(tip("AE 模式下，单种物品本次数量低于此值时进背包，达到才注入 AE",
                        "默认 64。设 1 恢复旧行为：能注入就注入。流体不受此项影响"))
                .setSaveConsumer(cfg.shopAeInjectMin::set).build());
        shop.addEntry(e.startBooleanToggle(Component.literal("将SDA直接注入磁盘仓室"), cfg.shopSdaDirectDiskHatchInject.get())
                .setDefaultValue(true)
                .setTooltip(tip("开启后有内容 SDA 会优先放入同网 ME 磁盘仓室直接挂载",
                        "磁盘仓室必须与 FTBQ AE提交器或商店终端在同一 AE 网络；空 SDA 商品不挂载"))
                .setSaveConsumer(cfg.shopSdaDirectDiskHatchInject::set).build());
        shop.addEntry(e.startIntField(Component.literal("出售回收比例（%）"), cfg.shopSellRatioPercent.get())
                .setDefaultValue(70).setMin(1).setMax(100)
                .setTooltip(tip("出售拿回买价的百分比，默认 70，即卖出价 = 买价 × 70%",
                        "买卖价差防止买了立刻卖回零损耗；100 = 无价差"))
                .setSaveConsumer(cfg.shopSellRatioPercent::set).build());

        // ===== 商店银行 =====
        ConfigCategory bank = builder.getOrCreateCategory(Component.literal("商店银行"));
        bank.addEntry(e.startIntField(Component.literal("存款每小时基点"), cfg.shopBankDepositRateBpPerHour.get())
                .setDefaultValue(5).setMin(0).setMax(10_000)
                .setTooltip(tip("万分之 N，默认 5 ≈ 0.05%/小时，约 1.2%/天",
                        "线性单利，利息不滚入本金，按系统时间惰性结算"))
                .setSaveConsumer(cfg.shopBankDepositRateBpPerHour::set).build());
        bank.addEntry(e.startIntField(Component.literal("贷款每小时基点"), cfg.shopBankLoanRateBpPerHour.get())
                .setDefaultValue(15).setMin(0).setMax(10_000)
                .setTooltip(tip("万分之 N，默认 15 ≈ 0.15%/小时，约 3.6%/天",
                        "高于存款利率。还款先冲利息再冲本金，不做强制追讨"))
                .setSaveConsumer(cfg.shopBankLoanRateBpPerHour::set).build());
        bank.addEntry(e.startLongField(Component.literal("阶段贷款总上限（星火）"), cfg.shopBankMaxLoanSpark.get())
                .setDefaultValue(100_000_000L).setMin(0L).setMax(Long.MAX_VALUE)
                .setTooltip(tip("阶段额度与此值取较小值，默认总上限 1 亿",
                        "未提交电压阶段不能借；ULV 1000 星火，此后每阶 ×4",
                        "已欠本金加利息占用额度，旧欠款不会因额度降低而清除"))
                .setSaveConsumer(cfg.shopBankMaxLoanSpark::set).build());
        bank.addEntry(e.startIntField(Component.literal("贷款期限（小时）"), cfg.shopBankLoanTermHours.get())
                .setDefaultValue(24).setMin(1).setMax(8760)
                .setTooltip(tip("从这笔贷款开始起算，默认 24 小时",
                        "到期后只要本金或利息还在，就拒绝下一笔，直到还清",
                        "期限内追加借款不延后到期时间"))
                .setSaveConsumer(cfg.shopBankLoanTermHours::set).build());

        // ===== 缓存与诊断 =====
        ConfigCategory cache = builder.getOrCreateCategory(Component.literal("缓存与诊断"));
        cache.addEntry(e.startBooleanToggle(Component.literal("运行期配方缓存统计"), cfg.runtimeRecipeCacheDiagnostics.get())
                .setDefaultValue(false)
                .setTooltip(tip("统计 hit/miss/negativeHit/clear，不影响缓存读写",
                        "关闭时计数器不自增；开启后用 /shanhai cache stats 查看"))
                .setSaveConsumer(cfg.runtimeRecipeCacheDiagnostics::set).build());
        cache.addEntry(e.startBooleanToggle(Component.literal("KJS 配方库磁盘缓存"), cfg.kjsRecipeLibraryCacheEnabled.get())
                .setDefaultValue(false)
                .setTooltip(tip("默认关闭。开启有风险，一般只用于开发环境加快进游戏",
                        "正常游玩或生产环境不建议开启",
                        "修改后需重启游戏或服务端"))
                .setSaveConsumer(cfg.kjsRecipeLibraryCacheEnabled::set).build());
        cache.addEntry(e.startBooleanToggle(Component.translatable("config.gt_shanhai.gtbss.binary"),
                        cfg.gtStructuresBinary.get())
                .setDefaultValue(cfg.gtStructuresBinary.getDefault())
                .setTooltip(Component.translatable("config.gt_shanhai.gtbss.binary.tooltip"))
                .setSaveConsumer(cfg.gtStructuresBinary::set).build());
        cache.addEntry(e.startBooleanToggle(Component.translatable("config.gt_shanhai.gtbss.compile"),
                        cfg.gtStructuresCompile.get())
                .setDefaultValue(cfg.gtStructuresCompile.getDefault())
                .setTooltip(Component.translatable("config.gt_shanhai.gtbss.compile.tooltip"))
                .setSaveConsumer(cfg.gtStructuresCompile::set).build());
        cache.addEntry(e.startBooleanToggle(Component.translatable("config.gt_shanhai.gtbss.native"),
                        cfg.gtStructuresNative.get())
                .setDefaultValue(cfg.gtStructuresNative.getDefault())
                .setTooltip(Component.translatable("config.gt_shanhai.gtbss.native.tooltip"))
                .setSaveConsumer(cfg.gtStructuresNative::set).build());
        var structureCache = GTStructureResources.statistics();
        cache.addEntry(e.startIntField(Component.translatable("config.gt_shanhai.gtbss.positions"),
                        cfg.gtStructuresCachePositions.get())
                .setDefaultValue(cfg.gtStructuresCachePositions.getDefault()).setMin(0).setMax(64 * 1024 * 1024)
                .setTooltip(Component.translatable("config.gt_shanhai.gtbss.positions.tooltip"),
                        Component.translatable("config.gt_shanhai.gtbss.positions.stats",
                                structureCache.cachedLayouts(), structureCache.estimatedBytes(), structureCache.memoryHits()))
                .setSaveConsumer(cfg.gtStructuresCachePositions::set).build());
        cache.addEntry(e.startIntField(Component.translatable("config.gt_shanhai.gtbss.memory"),
                        cfg.gtStructuresCacheMemory.get())
                .setDefaultValue(cfg.gtStructuresCacheMemory.getDefault()).setMin(0).setMax(4096)
                .setTooltip(Component.translatable("config.gt_shanhai.gtbss.memory.tooltip"))
                .setSaveConsumer(cfg.gtStructuresCacheMemory::set).build());
        cache.addEntry(e.startIntField(Component.translatable("config.gt_shanhai.gtbss.disk"),
                        cfg.gtStructuresCacheDisk.get())
                .setDefaultValue(cfg.gtStructuresCacheDisk.getDefault()).setMin(0).setMax(16384)
                .setTooltip(Component.translatable("config.gt_shanhai.gtbss.disk.tooltip"))
                .setSaveConsumer(cfg.gtStructuresCacheDisk::set).build());

        // ===== 开发 =====
        ConfigCategory developer = builder.getOrCreateCategory(Component.literal("开发"));
        developer.addEntry(e.startBooleanToggle(Component.literal("开发模式"), cfg.developerMode.get())
                .setDefaultValue(false)
                .setTooltip(tip("关闭：配方修改器导出 json 写到游戏目录 kubejs/data/Exported_Recipe/",
                        "开启：直接写入本机 gt_shanhai 源码 recipes 目录",
                        "只在这台开发机打开。其他机器没有该目录，导出会失败"))
                .setSaveConsumer(cfg.developerMode::set).build());

        developer.addEntry(e.startBooleanToggle(Component.literal("导出 GT 物品与流体清单"), cfg.developerExportContents.get())
                .setDefaultValue(false)
                .setTooltip(tip("服务器启动完成时写出 config/gt_shanhai/dev-export/gt-contents.md",
                        "修改后需要重启服务器才会导出",
                        "只收录 gtceu / kubejs / gtlcore / gtladditions / gt_shanhai / dishanhai",
                        "按模组分组、组内按 ID 字母排序",
                        "列为中文名、英文 ID、前两个标签 ID",
                        "内容较大，查完建议关掉"))
                .setSaveConsumer(cfg.developerExportContents::set).build());
        developer.addEntry(e.startBooleanToggle(Component.literal("导出 GT 配方清单"), cfg.developerExportRecipes.get())
                .setDefaultValue(false)
                .setTooltip(tip("服务器启动完成时写出 config/gt_shanhai/dev-export/gt-recipes.md",
                        "修改后需要重启服务器才会导出",
                        "按配方 ID 的命名空间分组、组内按 ID 字母排序",
                        "列为配方 ID、机器类型、前两输入、前两输出",
                        "物品与流体合并计数；内容较大，查完建议关掉"))
                .setSaveConsumer(cfg.developerExportRecipes::set).build());

        return builder.build();
    }

    private static void knowledgeOptions(ConfigBuilder builder, ConfigEntryBuilder e) {
        var category = builder.getOrCreateCategory(knowledge("title"));
        category.addEntry(e.startIntField(knowledge("hold_time"), ShanhaiUiClientConfig.knowledgeHold())
                .setDefaultValue(450).setMin(150).setMax(2000)
                .setTooltip(knowledge("settings.controls"))
                .setSaveConsumer(ShanhaiUiClientConfig::setKnowledgeHold).build());
        category.addEntry(e.startBooleanToggle(knowledge("settings.world"), ShanhaiUiClientConfig.knowledgeWorldEnabled())
                .setDefaultValue(true).setSaveConsumer(ShanhaiUiClientConfig::setKnowledgeWorldEnabled).build());
        category.addEntry(e.startEnumSelector(knowledge("settings.mode"), ShanhaiUiClientConfig.KnowledgeHintMode.class,
                        ShanhaiUiClientConfig.knowledgeHintMode()).setDefaultValue(ShanhaiUiClientConfig.KnowledgeHintMode.FULL)
                .setEnumNameProvider(value -> knowledge("settings.mode." + value.name().toLowerCase(Locale.ROOT)))
                .setSaveConsumer(ShanhaiUiClientConfig::setKnowledgeHintMode).build());
        category.addEntry(e.startEnumSelector(knowledge("settings.anchor"), ShanhaiUiClientConfig.KnowledgeHintAnchor.class,
                        ShanhaiUiClientConfig.knowledgeHintAnchor())
                .setDefaultValue(ShanhaiUiClientConfig.KnowledgeHintAnchor.BOTTOM_RIGHT)
                .setEnumNameProvider(value -> knowledge("settings.anchor." + value.name().toLowerCase(Locale.ROOT)))
                .setSaveConsumer(ShanhaiUiClientConfig::setKnowledgeHintAnchor).build());
        category.addEntry(e.startIntSlider(knowledge("settings.anchor_x"), ShanhaiUiClientConfig.knowledgeHintX(), 0, 100)
                .setDefaultValue(100).setSaveConsumer(ShanhaiUiClientConfig::setKnowledgeHintX).build());
        category.addEntry(e.startIntSlider(knowledge("settings.anchor_y"), ShanhaiUiClientConfig.knowledgeHintY(), 0, 100)
                .setDefaultValue(100).setSaveConsumer(ShanhaiUiClientConfig::setKnowledgeHintY).build());
        category.addEntry(e.startIntSlider(knowledge("settings.opacity"), ShanhaiUiClientConfig.knowledgeOpacity(), 30, 100)
                .setDefaultValue(88).setSaveConsumer(ShanhaiUiClientConfig::setKnowledgeOpacity).build());
        category.addEntry(e.startIntSlider(knowledge("settings.scale"), ShanhaiUiClientConfig.knowledgeHintScale(), 75, 150)
                .setDefaultValue(100).setSaveConsumer(ShanhaiUiClientConfig::setKnowledgeHintScale).build());
        category.addEntry(e.startBooleanToggle(knowledge("settings.jade"), ShanhaiUiClientConfig.knowledgeJade())
                .setDefaultValue(true).setSaveConsumer(ShanhaiUiClientConfig::setKnowledgeJade).build());
        category.addEntry(e.startBooleanToggle(knowledge("settings.count"), ShanhaiUiClientConfig.knowledgeCount())
                .setDefaultValue(true).setSaveConsumer(ShanhaiUiClientConfig::setKnowledgeCount).build());
        category.addEntry(e.startBooleanToggle(knowledge("settings.sound"), ShanhaiUiClientConfig.knowledgeSound())
                .setDefaultValue(true).setSaveConsumer(ShanhaiUiClientConfig::setKnowledgeSound).build());
        category.addEntry(e.startIntSlider(knowledge("settings.reading_width"), ShanhaiUiClientConfig.knowledgeReadingWidth(), 300, 900)
                .setDefaultValue(640).setSaveConsumer(ShanhaiUiClientConfig::setKnowledgeReadingWidth).build());
        category.addEntry(e.startIntSlider(knowledge("settings.text_scale"), ShanhaiUiClientConfig.knowledgeTextScale(), 85, 160)
                .setDefaultValue(100).setSaveConsumer(ShanhaiUiClientConfig::setKnowledgeTextScale).build());
        category.addEntry(e.startIntSlider(knowledge("settings.nav_width"), ShanhaiUiClientConfig.knowledgeNavWidth(), 100, 260)
                .setDefaultValue(156).setSaveConsumer(ShanhaiUiClientConfig::setKnowledgeNavWidth).build());
        category.addEntry(e.startBooleanToggle(knowledge("settings.contents"), ShanhaiUiClientConfig.knowledgeContents())
                .setDefaultValue(true).setSaveConsumer(ShanhaiUiClientConfig::setKnowledgeContents).build());
        category.addEntry(e.startBooleanToggle(knowledge("settings.compact"), ShanhaiUiClientConfig.knowledgeCompact())
                .setDefaultValue(false).setSaveConsumer(ShanhaiUiClientConfig::setKnowledgeCompact).build());
        category.addEntry(e.startBooleanToggle(knowledge("settings.humanistic_prompts"), ShanhaiUiClientConfig.humanisticPrompts())
                .setDefaultValue(true).setTooltip(knowledge("settings.humanistic_prompts_help"))
                .setSaveConsumer(ShanhaiUiClientConfig::setHumanisticPrompts).build());
        category.addEntry(e.startIntSlider(knowledge("settings.motion"), ShanhaiUiClientConfig.knowledgeMotionSpeed(), 0, 200)
                .setDefaultValue(100).setSaveConsumer(ShanhaiUiClientConfig::setKnowledgeMotionSpeed).build());
    }

    private static Component knowledge(String key) { return Component.translatable("gt_shanhai.ukn." + key); }

    private static void cultureOptions(ConfigBuilder builder, ConfigEntryBuilder entries) {
        var options = CultureDisplayConfig.get();
        var category = builder.getOrCreateCategory(Component.translatable("gt_shanhai.culture.ui.title"));
        cultureToggle(category, entries, "humor", options.humor(), options::setHumor);
        cultureToggle(category, entries, "announcements", options.announcements(), options::setAnnouncements);
        cultureToggle(category, entries, "care", options.carePreference(), options::setCare);
        cultureToggle(category, entries, "interactions", options.interactions(), options::setInteractions);
        cultureToggle(category, entries, "sounds", options.sounds(), options::setSounds);
        cultureToggle(category, entries, "fullscreen", options.fullscreen(), options::setFullscreen);
        cultureToggle(category, entries, "replay", options.replay(), options::setReplay);
        category.addEntry(entries.startIntSlider(culture("frequency"), options.intervalSeconds(), 2, 300)
                .setDefaultValue(10).setSaveConsumer(options::setIntervalSeconds).build());
        category.addEntry(entries.startIntSlider(culture("volume"), options.volumePercent(), 0, 100)
                .setDefaultValue(35).setSaveConsumer(options::setVolumePercent).build());
        category.addEntry(entries.startIntSlider(culture("rarity"), options.minimumRarity(), 0, 6)
                .setDefaultValue(0).setSaveConsumer(options::setMinimumRarity).build());
        category.addEntry(entries.startEnumSelector(culture("motion"), CultureDisplayConfig.Motion.class, options.motion())
                .setDefaultValue(CultureDisplayConfig.Motion.FULL)
                .setEnumNameProvider(value -> culture("motion." + value.name().toLowerCase(Locale.ROOT)))
                .setSaveConsumer(options::setMotion).build());
    }

    private static void cultureToggle(ConfigCategory category, ConfigEntryBuilder entries, String key, boolean value,
                                      java.util.function.Consumer<Boolean> save) {
        category.addEntry(entries.startBooleanToggle(culture(key), value).setDefaultValue(true).setSaveConsumer(save).build());
    }

    private static Component culture(String key) { return Component.translatable("gt_shanhai.culture.ui.preference." + key); }

    private static void backgroundOptions(ConfigBuilder builder, ConfigEntryBuilder entries, ConfigCategory loading) {
        var settings = ShanhaiLoadingPreferences.background().copy();
        builder.setSavingRunnable(() -> ShanhaiLoadingPreferences.saveBackground(settings));
        loading.addEntry(entries.startEnumSelector(background("theme"), StarHarvesterSettings.Theme.class, settings.theme)
                .setDefaultValue(StarHarvesterSettings.Theme.STAR_HARVESTER)
                .setTooltip(background("theme.tooltip"))
                .setEnumNameProvider(value -> background("theme." + value.name().toLowerCase(Locale.ROOT)))
                .setSaveConsumer(value -> settings.theme = value).build());
        var theme = entries.startSubCategory(background("artwork"));
        theme.add(entries.startEnumSelector(background("quality"), StarHarvesterSettings.Quality.class, settings.quality)
                .setDefaultValue(StarHarvesterSettings.Quality.ADAPTIVE)
                .setEnumNameProvider(value -> background("quality." + value.name().toLowerCase(Locale.ROOT)))
                .setSaveConsumer(value -> settings.quality = value).build());
        theme.add(entries.startEnumSelector(background("source"), StarHarvesterSettings.Source.class, settings.source)
                .setDefaultValue(StarHarvesterSettings.Source.DEMO)
                .setEnumNameProvider(value -> background("source." + value.name().toLowerCase(Locale.ROOT)))
                .setTooltip(background("source.tooltip"))
                .setSaveConsumer(value -> settings.source = value).build());
        theme.add(entries.startBooleanToggle(background("intro"), settings.intro).setDefaultValue(true)
                .setTooltip(background("intro.tooltip")).setSaveConsumer(value -> settings.intro = value).build());
        theme.add(entries.startBooleanToggle(background("camera"), settings.camera).setDefaultValue(true)
                .setSaveConsumer(value -> settings.camera = value).build());
        for (var control : StarHarvesterSettings.Control.values()) {
            theme.add(entries.startIntSlider(background("control." + control.key()), settings.value(control), control.min, control.max)
                    .setDefaultValue(control.initial).setSaveConsumer(value -> settings.set(control, value)).build());
        }
        var layers = entries.startSubCategory(background("layers"));
        for (var layer : StarHarvesterSettings.Layer.values()) {
            layers.add(entries.startIntSlider(background("layer." + layer.key()), settings.layer(layer), 0, 4)
                    .setDefaultValue(4).setTooltip(background("layers.tooltip"))
                    .setSaveConsumer(value -> settings.setLayer(layer, value)).build());
        }
        theme.add(layers.build());
        loading.addEntry(theme.build());
    }

    private static Component background(String key) {
        return Component.translatable("config.gt_shanhai.loading.background." + key);
    }

    /** 把多行中文注释转成 cloth tooltip 需要的 Component 数组。 */
    private static Component[] tip(String... lines) {
        Component[] arr = new Component[lines.length];
        for (int i = 0; i < lines.length; i++) {
            arr[i] = Component.literal(lines[i]);
        }
        return arr;
    }
}
