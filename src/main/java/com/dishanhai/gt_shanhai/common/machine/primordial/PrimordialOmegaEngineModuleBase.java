package com.dishanhai.gt_shanhai.common.machine.primordial;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import net.minecraft.world.level.block.entity.BlockEntity;

import com.dishanhai.gt_shanhai.api.DShanhaiTextUtil;
import com.dishanhai.gt_shanhai.api.machine.CleanSelectableRecipeTypeSetMachine;
import com.dishanhai.gt_shanhai.api.machine.output.IOutputMultiplierSource;
import com.dishanhai.gt_shanhai.client.gui.primordial.OmegaModulePage;
import com.dishanhai.gt_shanhai.client.gui.primordial.OmegaMountPage;
import com.dishanhai.gt_shanhai.common.heat.ShanhaiHeatGate;
import com.dishanhai.gt_shanhai.common.heat.ShanhaiHeatSources;
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuVisionCoreMachine;
import com.dishanhai.gt_shanhai.config.DShanhaiConfig;

import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.gui.fancy.IFancyUIProvider;
import com.gregtechceu.gtceu.api.gui.fancy.FancyMachineUIWidget;
import com.gregtechceu.gtceu.api.gui.fancy.TabsWidget;
import com.gregtechceu.gtceu.api.gui.GuiTextures;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.TickableSubscription;
import com.gregtechceu.gtceu.api.machine.trait.RecipeLogic;
import com.gregtechceu.gtceu.api.machine.trait.NotifiableItemStackHandler;
import com.gregtechceu.gtceu.api.recipe.GTRecipeType;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.pattern.BlockPattern;
import com.gregtechceu.gtceu.api.pattern.MultiblockState;


import com.gtladd.gtladditions.api.machine.IThreadModifierMachine;
import com.gtladd.gtladditions.utils.module.AntichristPosHelper;

import com.lowdragmc.lowdraglib.side.item.IItemTransfer;
import com.lowdragmc.lowdraglib.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib.gui.texture.ItemStackTexture;
import com.lowdragmc.lowdraglib.gui.widget.ComponentPanelWidget;
import com.lowdragmc.lowdraglib.gui.widget.DraggableScrollableWidgetGroup;
import com.lowdragmc.lowdraglib.gui.widget.ImageWidget;
import com.lowdragmc.lowdraglib.gui.widget.LabelWidget;
import com.lowdragmc.lowdraglib.gui.widget.SlotWidget;
import com.lowdragmc.lowdraglib.gui.widget.Widget;
import com.lowdragmc.lowdraglib.gui.widget.WidgetGroup;
import net.minecraft.world.item.Items;
import net.minecraftforge.registries.ForgeRegistries;

import org.gtlcore.gtlcore.api.machine.multiblock.IModularMachineModule;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 原始终焉引擎模块基类
 * 所有模块继承此类，自动扫描并连接到主机。
 * 支持独立运行模式（配置项 workWithoutHost）。
 */
public abstract class PrimordialOmegaEngineModuleBase extends CleanSelectableRecipeTypeSetMachine
        implements IModularMachineModule<PrimordialOmegaEngineMachine, PrimordialOmegaEngineModuleBase>,
                   IThreadModifierMachine, IOutputMultiplierSource {

    private BlockPos hostPosition;
    private PrimordialOmegaEngineMachine host;
    // Runtime claim only. An unloaded engine retains its reservation but cannot authorize work.
    private java.lang.ref.WeakReference<PrimordialOmegaEngineMachine> remoteEngine;
    private boolean hostConnected;
    @com.lowdragmc.lowdraglib.syncdata.annotation.DescSynced
    private boolean crossTypeModeActive;
    private static final com.lowdragmc.lowdraglib.syncdata.field.ManagedFieldHolder MODULE_FIELD_HOLDER =
            new com.lowdragmc.lowdraglib.syncdata.field.ManagedFieldHolder(PrimordialOmegaEngineModuleBase.class,
                    MANAGED_FIELD_HOLDER);

    @Override
    public com.lowdragmc.lowdraglib.syncdata.field.ManagedFieldHolder getFieldHolder() {
        return MODULE_FIELD_HOLDER;
    }

    public boolean isCrossTypeParallelActive() {
        if (isRemote()) return crossTypeModeActive;
        var current = getHost();
        boolean active = isFormed() && !getDefinition().isGenerator()
                && (usesIndependentRecipePools()
                        || current != null && current.isFormed() && current.grantsCrossTypeParallel())
                && !(current instanceof com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuVisionCoreMachine guixu
                        && guixu.isContainmentLocked())
                && !PrimordialOmegaEngineMachine.isRecipeLockedForDisplay(getRecipeLogic());
        if (active != crossTypeModeActive) {
            crossTypeModeActive = active;
            markDirty();
        }
        return active;
    }

    public String crossTypeModeDisplayName() {
        return PrimordialOmegaEngineMachine.resolveCrossTypeModeName(isCrossTypeParallelActive(),
                PrimordialOmegaEngineMachine.CROSS_TYPE_MODE_NAME_MODULE);
    }

    private TickableSubscription hostScanSubs;
    private final PrimordialStructureCheck structureCheck = new PrimordialStructureCheck();
    private String lastModuleConditionError;
    private GTRecipeType[] cachedRecipeTypesRef;
    private Set<String> cachedRecipeTypeNames = Collections.emptySet();
    private long cachedThreadBoostTick = Long.MIN_VALUE;
    private long cachedThreadBoost;
    private long cachedExtraMountTick = Long.MIN_VALUE;
    private int cachedExtraMountMask;
    private ItemStack[] cachedExtraMountStacks;
    private List<ShanhaiHeatGate.SlotContent> cachedExtraMountContents = List.of();
    private long cachedCanWorkTick = Long.MIN_VALUE;
    private boolean cachedCanWork;
    private Item cachedModuleItem = Items.AIR;
    private int cachedModuleCount = -1;
    private String cachedModuleItemId;
    private int cachedModuleLevel;
    private String cachedModuleDisplayName;
    private static final String KEY_MODULE_SLOT = "sh_module";
    private static final String KEY_THREAD_SLOT = "sh_thread";
    private static final String KEY_EXTRA_MOUNT_SLOT = "sh_extra_mount";
    private static final String KEY_CHILD_STORAGES = "sh_child_storages";

    // ========== 全局线程倍率物品注册表 ==========
    // 存储字符串 ID 避免 startup 阶段 ForgeRegistries 不可用
    private static final Map<String, Long> GLOBAL_THREAD_BOOST_IDS = new java.util.LinkedHashMap<>();
    private static final String OVERDRIVER_ID = "dishanhai:universal_parallel_overdriver";
    public static final int OVERDRIVER_THREAD_CAPACITY = 96;
    private static final String DARK_ENERGY_MULTIPLIER_ID = "dishanhai:dark_energy_multiplier";
    private static final String ANNIHILATION_CORE_ID = "dishanhai:annihilation_core";
    private static final String HYPERSTABLE_BLACK_HOLE_SEED_ID = "dishanhai:bhd_hyper_seed";
    private static final int ANNIHILATION_SAFE_MODULE_LEVEL = 15;
    private static final int EXTRA_MOUNT_DARK_ENERGY = 1;
    private static final int EXTRA_MOUNT_ANNIHILATION = 2;
    private static final int EXTRA_MOUNT_BLACK_HOLE_SEED = 4;

    /** gtmthings 无线电网账本查询方法，类加载时解析一次；gtmthings 缺失时为 null。
     *  放在静态块里初始化，避免每次显示刷新都走 Class.forName + getMethod 的反射查找。 */
    private static final java.lang.reflect.Method WIRELESS_GET_USER_EU;
    static {
        java.lang.reflect.Method method = null;
        try {
            method = Class.forName("com.hepdd.gtmthings.api.misc.WirelessEnergyManager")
                    .getMethod("getUserEU", UUID.class);
        } catch (Exception ignored) {
            // gtmthings 未加载：保持 null，所有调用方安静降级
        }
        WIRELESS_GET_USER_EU = method;
    }

    /** KubeJS 可调用：注册线程倍率物品 */
    public static void registerThreadBoostItem(String itemId, long boost) {
        GLOBAL_THREAD_BOOST_IDS.put(itemId, boost);
    }

    /** 提供给外部类查询线程倍率 */
    public static long getThreadBoostValue(String itemId) {
        if (OVERDRIVER_ID.equals(itemId)) return Long.MAX_VALUE;
        Long v = GLOBAL_THREAD_BOOST_IDS.get(itemId);
        return v == null ? 0 : v;
    }

    static long getThreadBoostValue(String itemId, int count) {
        if (count <= 0) return 0L;
        long base = getThreadBoostValue(itemId);
        return base <= 0L ? 0L : base > Long.MAX_VALUE / count ? Long.MAX_VALUE : base * count;
    }

    /** 山海：主機與模組共用同一線程物品註冊表及堆疊飽和運算。 */
    public static long getThreadBoostForStack(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 0L;
        var id = net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(stack.getItem());
        return id == null ? 0L : getThreadBoostValue(id.toString(), stack.getCount());
    }

    /** 左侧配方线程入口使用额外批次槽数。 */
    public static long getRecipeThreadBoostForStack(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 0L;
        var id = net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(stack.getItem());
        return id == null ? 0L : getRecipeThreadBoostValue(id.toString(), stack.getCount());
    }

    static long getRecipeThreadBoostValue(String itemId, int count) {
        if (count > 0 && OVERDRIVER_ID.equals(itemId)) return OVERDRIVER_THREAD_CAPACITY - 1L;
        return getThreadBoostValue(itemId, count);
    }

    /** 获取线程倍率（已乘以堆叠数量） */
    public long getThreadBoost() {
        long tick = getOffsetTimer();
        if (cachedThreadBoostTick == tick) {
            return cachedThreadBoost;
        }
        cachedThreadBoostTick = tick;
        cachedThreadBoost = getThreadBoostForStack(threadBoostSlot.storage.getStackInSlot(0));
        return cachedThreadBoost;
    }

    /** 山海：「多线程并行」的批次數獨立於物質模組提供的跨配方名額。 */
    public long getParallelRecipeThreadCount() {
        if (hasParallelOverdriver()) return OVERDRIVER_THREAD_CAPACITY;
        return PrimordialThreadScheduler.threadCount(getThreadBoost());
    }

    // ========== 通用线程倍率槽 ==========
    protected final NotifiableItemStackHandler threadBoostSlot;
    protected final NotifiableItemStackHandler moduleSlot;
    protected final NotifiableItemStackHandler extraMountSlots;

    public PrimordialOmegaEngineModuleBase(IMachineBlockEntity holder, Object... args) {
        super(holder, null, args);
        threadBoostSlot = new NotifiableItemStackHandler(this, 1, IO.NONE, IO.BOTH) {
            @Override
            public void onContentsChanged() {
                super.onContentsChanged();
                cachedThreadBoostTick = Long.MIN_VALUE;
                if (!isRemote() && getRecipeLogic() instanceof PrimordialThreadedRecipeLogic logic) {
                    logic.onThreadInputsChanged();
                }
            }
        };
        threadBoostSlot.setFilter(stack -> {
            if (stack == null || stack.isEmpty()) return true;
            return getThreadBoostForStack(stack) > 0;
        });
        moduleSlot = new NotifiableItemStackHandler(this, 1, IO.NONE, IO.BOTH);
        moduleSlot.setFilter(stack -> {
            if (stack == null || stack.isEmpty()) return true;
            return isValidModule(stack);
        });
        extraMountSlots = new NotifiableItemStackHandler(this, ShanhaiHeatGate.SLOT_COUNT, IO.NONE, IO.BOTH);
    }

    private static boolean isValidModule(ItemStack stack) {
        String id = net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(stack.getItem()).toString();
        return id.startsWith("dishanhai:wz") || "dishanhai:create_mk".equals(id)
                || "dishanhai:reality_anchor_module".equals(id);
    }

    // ====== 物质模块等级表（对应 KubeJS 注册顺序 17 个） ======
    private static final java.util.Map<String, Integer> MODULE_LEVELS = new java.util.LinkedHashMap<>();
    static {
        String[] ids = {
            "dishanhai:wzrm",                // 1  入门
            "dishanhai:wzjc",                // 2  基础
            "dishanhai:wzcz1",               // 3  物质推演
            "dishanhai:wzxc",                // 4  虚像
            "dishanhai:wzsb",                // 5  嬗变
            "dishanhai:wzax",                // 6  暗星
            "dishanhai:wzcz2",               // 7  物质重组
            "dishanhai:wzqs",                // 8  虚数跃迁
            "dishanhai:wzgl",                // 9  归零
            "dishanhai:wzhy",                // 10 巅峰
            "dishanhai:wzsw",                // 11 升维
            "dishanhai:wzcx",                // 12 超限
            "dishanhai:wzdf",                // 13 混沌
            "dishanhai:wzyh",                // 14 永恒
            "dishanhai:wzcz3",               // 15 物质创造
            "dishanhai:reality_anchor_module", // 16 现实锚点
            "dishanhai:create_mk",            // 17 创始现实修改
        };
        for (int i = 0; i < ids.length; i++) MODULE_LEVELS.put(ids[i], i + 1);
    }

    /** 获取模块槽中物品的完整 ID，空则返回 null */
    public String getModuleItemId() {
        refreshModuleSlotCache();
        return cachedModuleItemId;
    }

    /** 获取当前搭载的物质模块显示名（直接从物品原名读取），无模块时返回 null */
    public String getModuleDisplayName() {
        refreshModuleSlotCache();
        return cachedModuleDisplayName;
    }

    /** 按模块 ID 查等级（1~17），非模块 ID 返回 0 */
    public static int getModuleLevelById(String id) {
        return id != null ? MODULE_LEVELS.getOrDefault(id, 0) : 0;
    }

    /** 已注册物质模块 id，顺序与 {@link #MODULE_LEVELS} 一致。配方编辑器只读这张表。 */
    public static java.util.List<String> registeredModuleIds() {
        return java.util.List.copyOf(MODULE_LEVELS.keySet());
    }

    /** 获取物质模块搭配的详细诊断信息（模块不足时输出具体差距） */
    public String getModuleConditionDiagnosis(String moduleId, int requiredLevel) {
        int requiredLv = getModuleLevelById(moduleId);
        String reqName = getDisplayNameForModuleId(moduleId);
        String slotId = getModuleItemId();
        int slotLv = getModuleLevel();

        if (slotId == null) {
            return Component.literal(
                String.format("§c✗ 需搭载 %s§c(Lv.%d) 或以上，当前未搭载任何模块", reqName, requiredLv))
                .getString();
        }
        if (slotLv < requiredLv) {
            String curName = getModuleDisplayName();
            return Component.literal(
                String.format("§c✗ 需搭载 %s§c(Lv.%d) 或以上，当前: %s§c(Lv.%d)",
                    reqName, requiredLv, curName != null ? curName : "未知", slotLv))
                .getString();
        }
        long count = com.dishanhai.gt_shanhai.api.ModuleLevelCondition.calculateEquivalentCount(
                slotLv, getModuleCount(), requiredLv);
        if (!com.dishanhai.gt_shanhai.api.ModuleLevelCondition.isRequirementSatisfied(
                slotLv, getModuleCount(), requiredLv, requiredLevel)) {
            return Component.literal(
                String.format("§c✗ 模块数量不足: %s§c 需 ×%d(等效)，当前 ×%d",
                    reqName, requiredLevel, count))
                .getString();
        }
        return null; // 满足条件
    }

    /** 按模块 ID 获取物品显示名 */
    private static String getDisplayNameForModuleId(String moduleId) {
        try {
            var item = net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(
                    new net.minecraft.resources.ResourceLocation(moduleId));
            if (item != null && item != net.minecraft.world.item.Items.AIR) {
                return item.getDefaultInstance().getHoverName().getString();
            }
        } catch (Exception ignored) {}
        return moduleId;
    }

    /** 获取当前搭载的物质模块等级（1~16），无模块时返回 0 */
    public int getModuleLevel() {
        refreshModuleSlotCache();
        return Math.max(cachedModuleLevel, getHostMatterLevelOverride());
    }

    /** 山海：只有仍成型且維持雙向連接的歸墟主機才提供等級下限。 */
    public int getHostMatterLevelOverride() {
        PrimordialOmegaEngineMachine current = getHost();
        return current != null && !isRemoteEngineSuspended() && current.isFormed() && current.getModuleSet().contains(this)
                ? current.getHostMatterLevelOverride() : 0;
    }

    public static int getModuleLevelByStack(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 0;
        var key = net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(stack.getItem());
        return key == null ? 0 : getModuleLevelById(key.toString());
    }

    public static boolean isMatterModuleStack(ItemStack stack) {
        return stack == null || stack.isEmpty() || getModuleLevelByStack(stack) > 0;
    }

    /** 保留實物與數量，只用主機的較高等級選取並行表項目。 */
    protected Item effectiveParallelItem(Item item) {
        int hostLevel = getHostMatterLevelOverride();
        if (hostLevel <= 0) return item;
        var key = net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(item);
        if (key != null && getModuleLevelById(key.toString()) >= hostLevel) return item;
        String id = canonicalModuleIdForLevel(hostLevel);
        return id == null ? item : net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(
                new net.minecraft.resources.ResourceLocation(id));
    }

    static String canonicalModuleIdForLevel(int level) {
        for (var entry : MODULE_LEVELS.entrySet()) {
            if (entry.getValue() == level) return entry.getKey();
        }
        return null;
    }

    /** 获取当前物质模块槽中的物品堆叠数量 */
    public int getModuleCount() {
        refreshModuleSlotCache();
        return cachedModuleCount;
    }

    private void refreshModuleSlotCache() {
        var stack = moduleSlot.storage.getStackInSlot(0);
        Item item = stack.isEmpty() ? Items.AIR : stack.getItem();
        int count = stack.isEmpty() ? 0 : stack.getCount();
        if (item == cachedModuleItem && count == cachedModuleCount) {
            return;
        }
        cachedModuleItem = item;
        cachedModuleCount = count;
        if (item == Items.AIR || !isValidModule(stack)) {
            cachedModuleItemId = null;
            cachedModuleLevel = 0;
            cachedModuleDisplayName = null;
            return;
        }
        var key = net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(item);
        cachedModuleItemId = key == null ? null : key.toString();
        cachedModuleLevel = getModuleLevelById(cachedModuleItemId);
        // 剥离 FCS & 码：原始物品名形如 "&$ultimateRainbow-现实锚点模块"，
        // 幽灵字符会让显示面板/Jade 按胖宽度断行导致错行溢出
        cachedModuleDisplayName = DShanhaiTextUtil.stripFcsString(stack.getHoverName().getString());
    }

    /** 是否允许脱离主机独立运行 */
    public boolean canWorkWithoutHost() {
        return DShanhaiConfig.COMMON.modulesWorkWithoutHost.get();
    }

    // ========== 模块接口 ==========

    @Override
    public BlockPos getHostPosition() {
        return hostPosition;
    }

    @Override
    public void setHostPosition(BlockPos pos) {
        this.hostPosition = pos;
    }

    @Override
    public PrimordialOmegaEngineMachine getHost() {
        return host;
    }

    public int getHostOutputMultiplier() {
        var currentHost = getHost();
        if (currentHost == null || isRemoteEngineSuspended() || !currentHost.isFormed()) {
            return 1;
        }
        if (currentHost instanceof com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuVisionCoreMachine
                || currentHost.getLinkedGuixuHost() != null) {
            // 山海：萬象與遏制場由主機彙總，所有掛載模組共用同一最終倍率。
            return currentHost.getRecipeOutputMultiplier();
        }
        return currentHost.getMountedOutputMultiplier();
    }

    @Override
    public Object getOutputMultiplierSourceKey() {
        var currentHost = getHost();
        if (currentHost != null) {
            return currentHost.getOutputMultiplierSourceKey();
        }
        return hostPosition == null ? getPos() : hostPosition;
    }

    @Override
    public long getOutputMultiplierContribution() {
        return getHostOutputMultiplier();
    }

    public void invalidateHostOutputMultiplierCache() {
        var currentHost = getHost();
        if (currentHost != null) {
            currentHost.invalidateMountedOutputMultiplier();
        }
    }

    @Override
    public void setHost(PrimordialOmegaEngineMachine host) {
        this.host = host;
        remoteEngine = null;
        cachedCanWorkTick = Long.MIN_VALUE;
    }

    public void connectThroughEngine(GuixuVisionCoreMachine upstream, PrimordialOmegaEngineMachine engine) {
        if (host != upstream) connectToHost(upstream);
        if (remoteEngine == null || remoteEngine.get() != engine) {
            remoteEngine = new java.lang.ref.WeakReference<>(engine);
            cachedCanWorkTick = Long.MIN_VALUE;
        }
    }

    public boolean isRemoteEngineSuspended() {
        if (remoteEngine == null) return false;
        var engine = remoteEngine.get();
        return engine == null || host == null || engine.getLinkedGuixuHost() != host;
    }

    @Override
    public Class<PrimordialOmegaEngineMachine> getHostType() {
        return PrimordialOmegaEngineMachine.class;
    }

    @Override
    public BlockPos[] getHostScanPositions() {
        var positions = new java.util.LinkedHashSet<BlockPos>();
        java.util.Collections.addAll(positions,
                AntichristPosHelper.INSTANCE.calculatePossibleHostPositions(getPos(), getFrontFacing()));
        positions.addAll(com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuHostGeometry
                .candidateHostPositions(getPos(), getFrontFacing()));
        return positions.toArray(BlockPos[]::new);
    }

    @Override
    public boolean isValidHost(MetaMachine machine) {
        return machine instanceof PrimordialOmegaEngineMachine engine && engine.isFormed()
                && java.util.Arrays.asList(engine.getModuleScanPositions()).contains(getPos());
    }

    // ========== 生命周期 ==========
    // 注：曾有一条 hostPatternSyncSubs 订阅每 100/20 tick 遍历主机全部部件同步 hostPatternBuffers，
    // 但该列表没有任何消费者（样板配方的发现走 GTLCore 原生 lookup + marked 路径），整套已删除。

    @Override
    public BlockPattern getPattern() {
        return PrimordialStructurePattern.optimize(super.getPattern());
    }

    @Override
    public void asyncCheckPattern(long period) {
        structureCheck.asyncCheck(this, period);
    }

    @Override
    public void onUnload() {
        structureCheck.cancel();
        super.onUnload();
    }

    @Override
    public void onStructureFormed() {
        super.onStructureFormed();
        if (!tryConnectToHost()) {
            hostScanSubs = subscribeServerTick(hostScanSubs, () -> {
                if (getOffsetTimer() % 20 == 0 && tryConnectToHost()) {
                    hostConnected = true;
                    if (hostScanSubs != null) {
                        hostScanSubs.unsubscribe();
                        hostScanSubs = null;
                    }
                }
            });
        } else {
            hostConnected = true;
        }
        if (getHost() instanceof GuixuVisionCoreMachine guixu) guixu.recordMatrixModule(this);
    }

    @Override
    public void onStructureInvalid() {
        if (!isRemote() && host instanceof GuixuVisionCoreMachine guixu
                && getMultiblockState().error != MultiblockState.UNLOAD_ERROR) {
            guixu.forgetMatrixModule(this);
        }
        structureCheck.cancel();
        super.onStructureInvalid();
        if (host != null) {
            host.removeModule(this);
            host = null;
            hostConnected = false;
        }
        cachedCanWorkTick = Long.MIN_VALUE;
        if (hostScanSubs != null) {
            hostScanSubs.unsubscribe();
            hostScanSubs = null;
        }
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (getUuid() == null) {
            setUuid(UUID.randomUUID());
        }
    }

    /**
     * 拆掉控制器時把機器自己 GUI 裡的物品掉出來。
     * 父類多方塊不持有這些槽，{@code @Persisted} 只負責存檔，不會在方塊移除時掉落。
     */
    @Override
    public void onMachineRemoved() {
        if (host instanceof GuixuVisionCoreMachine guixu) guixu.forgetMatrixModule(this);
        super.onMachineRemoved();
        clearInventory(moduleSlot.storage);
        clearInventory(threadBoostSlot.storage);
        clearInventory(extraMountSlots.storage);
        NotifiableItemStackHandler[] extra = getPersistedStorages();
        if (extra == null) {
            return;
        }
        for (NotifiableItemStackHandler storage : extra) {
            if (storage == null || isBaseStorage(storage)) {
                continue;
            }
            clearInventory(storage.storage);
        }
    }

    private boolean tryConnectToHost() {
        if (getLevel() == null) return false;
        BlockPos[] positions = getHostScanPositions();
        for (BlockPos pos : positions) {
            if (!getLevel().hasChunkAt(pos)) continue;
            BlockEntity be = getLevel().getBlockEntity(pos);
            if (be instanceof IMachineBlockEntity machineBE) {
                MetaMachine machine = machineBE.getMetaMachine();
                if (machine instanceof PrimordialOmegaEngineMachine engine && isValidHost(engine)) {
                    engine.addModule(this);
                    setHost(engine);
                    setHostPosition(pos);
                    cachedCanWorkTick = Long.MIN_VALUE;
                    onConnected(engine);
                    return true;
                }
            }
        }
        return false;
    }

    public Set<String> getRecipeTypeNameSet() {
        GTRecipeType[] recipeTypes = getDefinition().getRecipeTypes();
        if (recipeTypes == cachedRecipeTypesRef) {
            return cachedRecipeTypeNames;
        }
        cachedRecipeTypesRef = recipeTypes;
        if (recipeTypes == null || recipeTypes.length == 0) {
            cachedRecipeTypeNames = Collections.emptySet();
            return cachedRecipeTypeNames;
        }
        LinkedHashSet<String> names = new LinkedHashSet<>();
        for (GTRecipeType type : recipeTypes) {
            if (type != null && type.registryName != null) {
                names.add(type.registryName.toString());
            }
        }
        cachedRecipeTypeNames = names.isEmpty() ? Collections.emptySet() : Collections.unmodifiableSet(names);
        return cachedRecipeTypeNames;
    }

    public boolean isHostConnected() {
        return hasLiveHost();
    }

    public void setModuleConditionError(String msg) { this.lastModuleConditionError = msg; }
    public String getModuleConditionError() { return lastModuleConditionError; }

    /** 遠端模組由既有超維度調和流程將實際宿主切為歸墟，不另存可過期的解鎖旗標。 */
    protected boolean isGuixuHostBlocked() {
        return isRemoteEngineSuspended() || DShanhaiConfig.isPrimordialEngineModuleBlocked(getDefinition().getId())
                && !(host instanceof GuixuVisionCoreMachine && host.isFormed());
    }

    /** 模块是否可以运行（连接了主机，或启用了独立模式） */
    protected boolean canModuleWork() {
        if (isRemoteEngineSuspended()) return false;
        long tick = getOffsetTimer();
        if (cachedCanWorkTick == tick) {
            return cachedCanWork && !isGuixuHostBlocked();
        }
        cachedCanWorkTick = tick;
        if (PrimordialSeriesMachines.isDisabled(getDefinition())) {
            cachedCanWork = false;
            setModuleConditionError("§c该原初模块已被配置禁用");
            return false;
        }
        if (hasLiveHost()) {
            cachedCanWork = !isGuixuHostBlocked();
            return cachedCanWork;
        }
        if (isFormed() && tick % 20 == 0 && tryConnectToHost()) {
            hostConnected = true;
            cachedCanWork = !isGuixuHostBlocked();
            return cachedCanWork;
        }
        cachedCanWork = canWorkWithoutHost() && !isGuixuHostBlocked();
        return cachedCanWork;
    }

    private boolean hasLiveHost() {
        if (isRemoteEngineSuspended()) return false;
        if (host != null && host.isFormed()) {
            if (!host.getModuleSet().contains(this)) {
                host.addModule(this);
            }
            hostConnected = true;
            return true;
        }
        if (hostConnected) {
            hostConnected = false;
            cachedCanWorkTick = Long.MIN_VALUE;
        }
        return false;
    }

    // ========== 工作控制 ==========

    /**
     * 保持 tick 订阅常驻。
     * 本系列模块的输入料来自 AE 网络（库存总线），AE 发料不触发机器自身 inventory 的
     * onContentsChanged，导致 RecipeLogic 空闲取消订阅后无法被唤醒、永久待机。
     * 返回 true 可让 RecipeLogic 每 5 tick 主动轮询配方，避免该问题。
     */
    @Override
    public boolean keepSubscribing() {
        return true;
    }

    @Override
    public boolean beforeWorking(GTRecipe recipe) {
        return !isGuixuHostBlocked() && super.beforeWorking(recipe);
    }

    @Override
    public boolean onWorking() {
        if (!canModuleWork()) {
            return false;
        }
        return super.onWorking();
    }

    @Override
    public int getAdditionalThread() {
        long boost = hasParallelOverdriver() || hasInfiniteMatterThreads() ? Long.MAX_VALUE : getThreadBoost();
        return boost > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) boost;
    }

    @Override
    public long getRecipeLogicMaxParallel() {
        return Math.max(1L, getCurrentParallel());
    }

    public long getRecipeLogicThreadMultiplier() {
        if (hasParallelOverdriver() || hasInfiniteMatterThreads()) return Long.MAX_VALUE;
        long boost = getThreadBoost();
        return boost > 0L ? boost : 1L;
    }

    /** 山海：現實錨點／創始物質模組供給配方名額，不依賴專用超限器。 */
    private boolean hasInfiniteMatterThreads() {
        return getModuleLevel() >= 16 || getParallelModuleLevel() >= 16;
    }

    /** 子類既有獨立槽中只辨識物質模組；不把線程槽或額外挂載當並行物質來源。 */
    protected int getParallelModuleLevel() {
        int level = getHostMatterLevelOverride();
        for (NotifiableItemStackHandler storage : getPersistedStorages()) {
            if (storage == null || isBaseStorage(storage)) continue;
            for (int slot = 0; slot < storage.storage.getSlots(); slot++) {
                level = Math.max(level, getModuleLevelByStack(storage.storage.getStackInSlot(slot)));
            }
        }
        return level;
    }

    /** AR 與機器 UI 共用真正配方分配的容量，包含線程及主機增益，與是否正在加工無關。 */
    public long getAvailableRecipeParallel() {
        return getRecipeLogic() instanceof PrimordialModuleRecipeLogic logic
                ? logic.getParallelCapacity() : getRecipeLogicMaxParallel();
    }


    /** 检测线程倍率槽是否装有寰宇并行超限器 */
    public boolean hasParallelOverdriver() {
        if (threadBoostSlot == null) return false;
        var stack = threadBoostSlot.storage.getStackInSlot(0);
        if (stack.isEmpty()) return false;
        var id = net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(stack.getItem());
        return id != null && OVERDRIVER_ID.equals(id.toString());
    }

    private boolean usesIndependentRecipePools() {
        return getRecipeLogic() instanceof PrimordialThreadedRecipeLogic logic && logic.usesIndependentRecipePools();
    }

    private Component overdriverParallelDisplay() {
        return Component.translatable(usesIndependentRecipePools()
                ? "gt_shanhai.primordial.overdriver.independent"
                : "gt_shanhai.primordial.overdriver.shared").withStyle(ChatFormatting.GRAY);
    }

    private Component crossRecipeMultiplierDisplay() {
        return Component.translatable("gt_shanhai.recipe_threads.cross_recipe_multiplier",
                threadCountText(getRecipeLogicThreadMultiplier()));
    }

    /** 检测额外挂载槽是否装有暗能量倍增器；多个槽位或堆叠只生效一次。 */
    public boolean hasDarkEnergyMultiplierMounted() {
        return hasExtraMountItem(DARK_ENERGY_MULTIPLIER_ID);
    }

    /** 检测额外挂载槽是否装有湮灭核心；多个槽位或堆叠只生效一次。 */
    public boolean hasAnnihilationCoreMounted() {
        return hasExtraMountItem(ANNIHILATION_CORE_ID);
    }

    /** 检测额外挂载槽是否装有超稳态黑洞种子。 */
    public boolean hasHyperstableBlackHoleSeedMounted() {
        return hasExtraMountItem(HYPERSTABLE_BLACK_HOLE_SEED_ID);
    }

    private boolean hasExtraMountItem(String itemId) {
        int expectedMask;
        if (DARK_ENERGY_MULTIPLIER_ID.equals(itemId)) {
            expectedMask = EXTRA_MOUNT_DARK_ENERGY;
        } else if (ANNIHILATION_CORE_ID.equals(itemId)) {
            expectedMask = EXTRA_MOUNT_ANNIHILATION;
        } else if (HYPERSTABLE_BLACK_HOLE_SEED_ID.equals(itemId)) {
            expectedMask = EXTRA_MOUNT_BLACK_HOLE_SEED;
        } else {
            return false;
        }
        return (getExtraMountMask() & expectedMask) != 0;
    }

    private int getExtraMountMask() {
        long tick = getOffsetTimer();
        if (cachedExtraMountTick == tick) {
            return cachedExtraMountMask;
        }
        cachedExtraMountTick = tick;
        int mask = 0;
        for (int i = 0; i < extraMountSlots.storage.getSlots(); i++) {
            var stack = extraMountSlots.storage.getStackInSlot(i);
            if (stack.isEmpty()) continue;
            var id = net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(stack.getItem());
            if (id == null) continue;
            String value = id.toString();
            if (DARK_ENERGY_MULTIPLIER_ID.equals(value)) {
                mask |= EXTRA_MOUNT_DARK_ENERGY;
            } else if (ANNIHILATION_CORE_ID.equals(value)) {
                mask |= EXTRA_MOUNT_ANNIHILATION;
            } else if (HYPERSTABLE_BLACK_HOLE_SEED_ID.equals(value)) {
                mask |= EXTRA_MOUNT_BLACK_HOLE_SEED;
            }
        }
        cachedExtraMountMask = mask;
        return cachedExtraMountMask;
    }

    /** 额外挂载槽第 {@code index} 格的当前堆叠。 */
    public ItemStack getExtraMountStack(int index) {
        ensureExtraMountSlotCount();
        return extraMountSlots.storage.getStackInSlot(index);
    }

    /**
     * 旧存档的 Size 是 3。ItemStackTransfer 读档会把格子缩回存档里的数量，这里再补回 6 格。
     * 补格前先抄走原有物品，setSize 会清空。
     */
    private void ensureExtraMountSlotCount() {
        var storage = extraMountSlots.storage;
        int wanted = ShanhaiHeatGate.SLOT_COUNT;
        int have = storage.getSlots();
        if (have == wanted) {
            return;
        }
        int keep = Math.min(have, wanted);
        ItemStack[] kept = new ItemStack[keep];
        for (int i = 0; i < keep; i++) {
            kept[i] = storage.getStackInSlot(i).copy();
        }
        storage.setSize(wanted);
        for (int i = 0; i < keep; i++) {
            if (!kept[i].isEmpty()) {
                storage.setStackInSlot(i, kept[i]);
            }
        }
    }

    /** 额外挂载槽第 {@code index} 格的当前数量。 */
    public int getExtraMountCount(int index) {
        return getExtraMountStack(index).getCount();
    }

    /**
     * 读取各格的能力快照。缓存同时比较物品、NBT 与数量，避免 63/64 的热力门槛读到旧值。
     */
    public List<ShanhaiHeatGate.SlotContent> getExtraMountContents() {
        boolean cacheHit = cachedExtraMountStacks != null
                && cachedExtraMountStacks.length == ShanhaiHeatGate.SLOT_COUNT;
        if (cacheHit) {
            for (int i = 0; i < ShanhaiHeatGate.SLOT_COUNT; i++) {
                ItemStack current = getExtraMountStack(i);
                ItemStack cached = cachedExtraMountStacks[i];
                if (!ItemStack.isSameItemSameTags(current, cached)
                        || current.getCount() != cached.getCount()) {
                    cacheHit = false;
                    break;
                }
            }
        }
        if (cacheHit) {
            return cachedExtraMountContents;
        }

        List<ShanhaiHeatGate.SlotContent> computed = new ArrayList<>(ShanhaiHeatGate.SLOT_COUNT);
        ItemStack[] snapshot = new ItemStack[ShanhaiHeatGate.SLOT_COUNT];
        for (int i = 0; i < ShanhaiHeatGate.SLOT_COUNT; i++) {
            ItemStack current = getExtraMountStack(i);
            snapshot[i] = current.copy();
            computed.add(ShanhaiHeatSources.slotContentOf(current));
        }
        cachedExtraMountStacks = snapshot;
        cachedExtraMountContents = List.copyOf(computed);
        return cachedExtraMountContents;
    }

    /** 各格内容的可读诊断。 */
    public String describeExtraMounts() {
        StringBuilder result = new StringBuilder();
        List<ShanhaiHeatGate.SlotContent> contents = getExtraMountContents();
        for (int i = 0; i < contents.size(); i++) {
            if (i > 0) {
                result.append(" / ");
            }
            result.append('[').append(i + 1).append(']').append(contents.get(i).describe());
        }
        return result.toString();
    }

    /** 当前模块方块的注册 ID，用于额外挂载热力白名单。 */
    public String getMachineId() {
        ResourceLocation key = ForgeRegistries.BLOCKS.getKey(getBlockState().getBlock());
        return key == null ? null : key.toString();
    }

    /** 只有指定的三台机器可把额外挂载槽当作热力源。 */
    public boolean canUseExtraMountAsHeatSource() {
        return ShanhaiHeatGate.hasHeatSlot(getMachineId());
    }

    /** 原初模块额外挂载提供的配方 EU 系数。 */
    public double getExtraMountEuMultiplier() {
        return hasDarkEnergyMultiplierMounted() ? 0.5D : 1.0D;
    }

    /** 湮灭核心提供 90% 配方时长压缩。 */
    public double getExtraMountDurationMultiplier() {
        return hasAnnihilationCoreMounted() ? 0.1D : 1.0D;
    }

    /** 湮灭核心产物湮灭风险；高级物质模块挂载后归零。 */
    public double getAnnihilationOutputLossChance() {
        if (!hasAnnihilationCoreMounted()) return 0.0D;
        return isAnnihilationRiskSuppressed() ? 0.0D : 0.01D;
    }

    public boolean isAnnihilationRiskSuppressed() {
        return getModuleLevel() >= ANNIHILATION_SAFE_MODULE_LEVEL;
    }


    // ========== NBT 持久化 ==========
    // 直接读写字段，不依赖 getPersistedStorages()（子类覆写时会遗漏基类槽）

    private final GuixuMachineIdentity guixuIdentity = new GuixuMachineIdentity();

    public UUID guixuInstanceId() {
        return guixuIdentity.get(this::markDirty);
    }

    /** Read-only snapshot for validating a persisted Guixu module footprint, including a broken anchor. */
    public it.unimi.dsi.fastutil.longs.LongSet guixuTemplatePositions() {
        var lock = getPatternLock();
        lock.lock();
        try {
            if (getPattern() instanceof PrimordialStructurePattern fixed) {
                return fixed.templatePositions(getPos(), getFrontFacing(), getUpwardsFacing(), isFlipped());
            }
            var state = getMultiblockState();
            if (!isFormed() || state.hasError() || !state.isPosInCache(getPos())) {
                return it.unimi.dsi.fastutil.longs.LongSets.EMPTY_SET;
            }
            return new it.unimi.dsi.fastutil.longs.LongOpenHashSet(state.cache.toLongArray());
        } finally {
            lock.unlock();
        }
    }

    @Override
    public void saveCustomPersistedData(net.minecraft.nbt.CompoundTag tag, boolean forSyncing) {
        super.saveCustomPersistedData(tag, forSyncing);
        if (forSyncing) return;
        guixuIdentity.save(tag);
        if (getRecipeLogic() instanceof PrimordialThreadedRecipeLogic logic) {
            logic.saveRecipeThreads(tag);
        }
        tag.put(KEY_MODULE_SLOT, moduleSlot.storage.serializeNBT());
        tag.put(KEY_THREAD_SLOT, threadBoostSlot.storage.serializeNBT());
        tag.put(KEY_EXTRA_MOUNT_SLOT, extraMountSlots.storage.serializeNBT());

        var storages = getPersistedStorages();
        if (storages != null && storages.length > 0) {
            var list = new net.minecraft.nbt.ListTag();
            for (var storage : storages) {
                if (storage == null || isBaseStorage(storage)) {
                    continue;
                }
                list.add(storage.storage.serializeNBT());
            }
            if (!list.isEmpty()) {
                tag.put(KEY_CHILD_STORAGES, list);
            }
        }
    }

    @Override
    public void loadCustomPersistedData(net.minecraft.nbt.CompoundTag tag) {
        super.loadCustomPersistedData(tag);
        guixuIdentity.load(tag);
        if (getRecipeLogic() instanceof PrimordialThreadedRecipeLogic logic) {
            logic.loadRecipeThreads(tag);
        }
        if (tag.contains(KEY_MODULE_SLOT)) {
            moduleSlot.storage.deserializeNBT(tag.getCompound(KEY_MODULE_SLOT));
        }
        if (tag.contains(KEY_THREAD_SLOT)) {
            threadBoostSlot.storage.deserializeNBT(tag.getCompound(KEY_THREAD_SLOT));
        }
        if (tag.contains(KEY_EXTRA_MOUNT_SLOT)) {
            extraMountSlots.storage.deserializeNBT(tag.getCompound(KEY_EXTRA_MOUNT_SLOT));
            ensureExtraMountSlotCount();
        }
        if (tag.contains(KEY_CHILD_STORAGES)) {
            var list = tag.getList(KEY_CHILD_STORAGES, net.minecraft.nbt.Tag.TAG_COMPOUND);
            var storages = getPersistedStorages();
            int index = 0;
            if (storages != null) {
                for (var storage : storages) {
                    if (storage == null || isBaseStorage(storage)) {
                        continue;
                    }
                    if (index >= list.size()) {
                        break;
                    }
                    storage.storage.deserializeNBT(list.getCompound(index++));
                }
            }
        }
    }

    /** @deprecated 子类覆写保留兼容，实际持久化已改为直接读写字段 */
    @Deprecated
    protected com.gregtechceu.gtceu.api.machine.trait.NotifiableItemStackHandler[] getPersistedStorages() {
        return new com.gregtechceu.gtceu.api.machine.trait.NotifiableItemStackHandler[0];
    }

    private boolean isBaseStorage(NotifiableItemStackHandler storage) {
        return storage == moduleSlot || storage == threadBoostSlot || storage == extraMountSlots;
    }

    @Override
    protected void attachCleanSideTabs(TabsWidget tabsWidget) {
        tabsWidget.attachSubTab(new ExtraMountPageProvider());
    }

    @Override
    protected void onRecipeTypeSelectionChanged(RecipeLogic logic) {
        super.onRecipeTypeSelectionChanged(logic);
        if (logic instanceof PrimordialModuleRecipeLogic moduleLogic) {
            moduleLogic.onRecipeTypeSelectionChanged();
        }
    }

    // ========== UI & 线程倍率槽显示 ==========

    private static final int MAIN_PAGE_WIDTH = 190;
    private static final int MAIN_PAGE_HEIGHT = 125;
    private static final int MAIN_COLUMN_X = 132;
    private static final int MAIN_COLUMN_WIDTH = 54;

    /** 子类往主页加槽之后，用它把短标签贴到槽旁边。 */
    private WidgetGroup mainPage;

    @Override
    public com.lowdragmc.lowdraglib.gui.modular.ModularUI createUI(net.minecraft.world.entity.player.Player player) {
        var archive = com.dishanhai.gt_shanhai.common.engineering.EngineeringCatalog.builtinArchive(getDefinition().getId());
        if (archive != null && "guixu".equals(archive.getProject())) {
            return com.dishanhai.gt_shanhai.client.gui.guixu.GuixuWorkbench.create(this, player);
        }
        if (!PrimordialIdentity.isProjectDevice(getDefinition().getId())) return super.createUI(player);
        return new com.lowdragmc.lowdraglib.gui.modular.ModularUI(MAIN_PAGE_WIDTH, MAIN_PAGE_HEIGHT, this, player)
                .widget(new com.dishanhai.gt_shanhai.client.gui.primordial.OmegaFrame(this));
    }

    @Override
    public Widget createUIWidget() {
        boolean omega = PrimordialIdentity.isProjectDevice(getDefinition().getId());
        WidgetGroup page = omega ? new OmegaModulePage(this::panelConnection, this::panelPool)
                : new WidgetGroup(0, 0, MAIN_PAGE_WIDTH, MAIN_PAGE_HEIGHT);
        this.mainPage = page;

        int textWidth = mainStatusTextWidth();
        DraggableScrollableWidgetGroup text = new DraggableScrollableWidgetGroup(
                4, omega ? 25 : 4, textWidth, omega ? 96 : 117);
        if (omega) {
            text.setYScrollBarWidth(3).setYBarStyle(OmegaModulePage.track(), OmegaModulePage.thumb());
        } else {
            page.setBackground(GuiTextures.BACKGROUND_INVERSE);
            text.setBackground(getScreenTexture());
            page.addWidget(new ImageWidget(MAIN_COLUMN_X, 4, MAIN_COLUMN_WIDTH, 117, GuiTextures.DISPLAY));
        }
        boolean remote = getLevel() != null && getLevel().isClientSide;
        java.util.function.Consumer<List<Component>> lines = omega ? this::addPanelText : this::addDisplayText;
        text.addWidget(new ComponentPanelWidget(4, 5, lines)
                .textSupplier(remote ? null : lines)
                .setMaxWidthLimit(Math.max(40, textWidth - (omega ? 12 : 8)))
                .clickHandler(this::handleDisplayClick));
        page.addWidget(text);

        if (showsModuleAndThreadSlots()) {
            addLabeledStorageSlot(page, moduleSlot.storage, page.getSize().width - 30, page.getSize().height - 68, "matter", "§6物质",
                    Component.literal("§6§l物质模块"),
                    Component.literal("§7放入物质模块系列"),
                    Component.literal("§7用于标识模块等级并参与配方条件判定"),
                    Component.literal("§7并非模块并行槽位注意区分"));
            addLabeledStorageSlot(page, threadBoostSlot.storage, page.getSize().width - 30, page.getSize().height - 48, "thread", "§d线程",
                    Component.literal("§d§l线程倍率槽"),
                    Component.literal("§7放入已注册的线程倍率物品"),
                    Component.literal("§7提升本模块的跨配方线程数"),
                    Component.literal("§7多线程并行：增加独立运行批次数，共享整机并行上限"),
                    Component.literal("§7§6寰宇并行超限器 §7可启用超限模式"));
        } else if (showsStandaloneThreadSlot()) {
            // 質能核心／零點感應銜鐵的下方槽與按鈕保持原位，僅補上方線程入口。
            addLabeledStorageSlot(page, threadBoostSlot.storage, page.getSize().width - 30,
                    page.getSize().height - 88, "thread", "§d线程",
                    Component.literal("§d§l多线程并行"),
                    Component.literal("§7放入已注册的线程倍率物品增加独立运行批次数"),
                    Component.literal("§7各线程预留份额，共享整机并行上限"));
        }
        return page;
    }

    protected OmegaModulePage.Pool panelPool() {
        if (!(getRecipeLogic() instanceof PrimordialThreadedRecipeLogic logic) || !logic.tracksActualParallel()) {
            return OmegaModulePage.Pool.NONE;
        }
        return logic.usesIndependentRecipePools() ? OmegaModulePage.Pool.INDEPENDENT : OmegaModulePage.Pool.SHARED;
    }

    /** Read current facts only: no host lookup, recipe simulation, or optimistic acknowledgement. */
    private OmegaModulePage.Connection panelConnection() {
        if (!isFormed()) return OmegaModulePage.Connection.UNFORMED;
        if (PrimordialSeriesMachines.isDisabled(getDefinition())) return OmegaModulePage.Connection.DISABLED;
        if (isGuixuHostBlocked()) return OmegaModulePage.Connection.REQUIRES_HOST;
        if (hostConnected && host != null && !host.isInValid() && host.isFormed()) {
            return OmegaModulePage.Connection.LINKED;
        }
        return canWorkWithoutHost() ? OmegaModulePage.Connection.STANDALONE : OmegaModulePage.Connection.OFFLINE;
    }

    protected Component unformedPanelHint() {
        return PrimordialIdentity.text("module.inspect");
    }

    private void addPanelText(List<Component> lines) {
        addDisplayText(lines);
        // The native title already carries the module name. Keep the original interactive components intact.
        lines.removeIf(line -> line.getSiblings().isEmpty() && line.getContents() instanceof TranslatableContents t
                && t.getKey().startsWith("gt_shanhai.machine.primordial_") && t.getKey().endsWith(".name"));
        if (!isFormed()) {
            lines.removeIf(line -> line.getContents() instanceof TranslatableContents t
                    && t.getKey().equals("gtceu.multiblock.invalid_structure"));
            lines.add(PrimordialIdentity.text("module.check"));
            lines.add(unformedPanelHint().copy().withStyle(ChatFormatting.GRAY));
        }
    }

    protected int mainStatusTextWidth() {
        return 124;
    }

    private void addLabeledStorageSlot(WidgetGroup page, IItemTransfer storage,
            int x, int y, String key, String label, Component... tooltips) {
        SlotWidget slot = new SlotWidget(storage, 0, x, y, true, true);
        slot.setBackground(SlotWidget.ITEM_SLOT_TEXTURE);
        if (!(page instanceof OmegaModulePage)) slot.setHoverTooltips(tooltips);
        page.addWidget(slot);
        labelBesideSlot(slot, key, label);
    }

    /** 槽在右缘时标签放左边，否则放右边，避免盖住槽本身。 */
    protected void labelBesideSlot(SlotWidget slot, String key, String label) {
        if (mainPage instanceof OmegaModulePage module) {
            module.port(slot, key);
            return;
        }
        if (mainPage == null || slot == null) {
            return;
        }
        int x = slot.getSelfPositionX();
        int y = slot.getSelfPositionY();
        int labelX = x >= 156 ? x - 26 : x + 20;
        mainPage.addWidget(new LabelWidget(labelX, y + 5, label));
    }

    /** 物质模块槽 / 线程倍率槽是否在 UI 中显示。部分模块（如零点能发生器，并行由编程电路
     *  独立决定）对这两个槽位完全无感知，子类可覆写为 false 隐藏，避免误导玩家放物品。 */
    protected boolean showsModuleAndThreadSlots() {
        return true;
    }

    protected boolean showsStandaloneThreadSlot() {
        return true;
    }

    private class ExtraMountPageProvider implements IFancyUIProvider {

        private static final int PAGE_WIDTH = 176;
        private static final int PAGE_HEIGHT = 170;

        @Override
        public Component getTitle() {
            return PrimordialIdentity.isProjectDevice(getDefinition().getId())
                    ? PrimordialIdentity.text("module.mount.title") : Component.literal("§b额外挂载");
        }

        @Override
        public IGuiTexture getTabIcon() {
            return new ItemStackTexture(Items.HOPPER);
        }

        @Override
        public Widget createMainPage(FancyMachineUIWidget widget) {
            if (widget instanceof com.dishanhai.gt_shanhai.client.gui.primordial.OmegaFrame) {
                ensureExtraMountSlotCount();
                OmegaMountPage page = new OmegaMountPage(canUseExtraMountAsHeatSource(), ShanhaiHeatGate.REQUIRED_COUNT,
                        PrimordialOmegaEngineModuleBase.this::describeMount);
                for (int i = 0; i < ShanhaiHeatGate.SLOT_COUNT; i++) {
                    SlotWidget slot = new SlotWidget(extraMountSlots.storage, i, 8 + i % 2 * 86, 46 + i / 2 * 28, true, true);
                    slot.setBackground(SlotWidget.ITEM_SLOT_TEXTURE);
                    page.mount(slot);
                }
                return page;
            }
            WidgetGroup page = new WidgetGroup(0, 0, PAGE_WIDTH, PAGE_HEIGHT);
            page.setBackground(GuiTextures.BACKGROUND_INVERSE);
            ensureExtraMountSlotCount();
            page.addWidget(new LabelWidget(6, 4, "额外挂载槽"));
            page.addWidget(new LabelWidget(6, 16, "§7六格各自独立生效"));
            page.addWidget(new LabelWidget(6, 27, "§7每格单独满足一条额外要求"));
            page.addWidget(new LabelWidget(146, 6, PrimordialOmegaEngineModuleBase.this::extraMountFillText)
                    .setHoverTooltips("已放入 / 六个挂载槽"));

            // 物品槽不能放进滚动列表：超出视口的槽会被设成不可见，canPutStack 直接拒绝放入。
            int originY = 42;
            int pitchX = 86;
            int pitchY = 28;
            for (int i = 0; i < ShanhaiHeatGate.SLOT_COUNT; i++) {
                int slotIndex = i;
                int x = 4 + (i % 2) * pitchX;
                int y = originY + (i / 2) * pitchY;
                page.addWidget(new ImageWidget(x, y, 82, 26, GuiTextures.DISPLAY));
                SlotWidget slot = new SlotWidget(
                        extraMountSlots.storage,
                        slotIndex,
                        x + 4,
                        y + 4,
                        true,
                        true);
                slot.setBackground(SlotWidget.ITEM_SLOT_TEXTURE);
                slot.setHoverTooltips(shanhai$extraMountTooltips(slotIndex));
                page.addWidget(slot);
                page.addWidget(new LabelWidget(x + 24, y + 2, "挂载槽 " + (slotIndex + 1)));
                page.addWidget(new LabelWidget(x + 24, y + 13, () -> extraMountStatusLine(slotIndex)));
            }
            page.addWidget(new LabelWidget(6, 130, () -> extraMountRuleLine(0)));
            page.addWidget(new LabelWidget(6, 141, () -> extraMountRuleLine(1)));
            page.addWidget(new LabelWidget(6, 152, () -> extraMountRuleLine(2)));
            return page;
        }
    }

    /** 右上角已放入格数。LabelWidget 在服务端取样后同步，换物品不用重开界面。 */
    private String extraMountFillText() {
        int filled = 0;
        for (int i = 0; i < ShanhaiHeatGate.SLOT_COUNT; i++) {
            if (!getExtraMountStack(i).isEmpty()) {
                filled++;
            }
        }
        String color = filled == 0 ? "§c" : filled == ShanhaiHeatGate.SLOT_COUNT ? "§a" : "§e";
        return color + filled + "§7/" + ShanhaiHeatGate.SLOT_COUNT;
    }

    private String extraMountRuleLine(int line) {
        if (line == 0) {
            return "§7维护、重力、维度碎片§8：放 1 个";
        }
        if (line == 1) {
            return canUseExtraMountAsHeatSource()
                    ? "§7线圈、恒星容器§8：放满 " + ShanhaiHeatGate.REQUIRED_COUNT
                    : "§8线圈与恒星容器在此机不生效";
        }
        return "§7暗能量 / 湮灭核心 / 黑洞种子§8：各算一次";
    }

    /** Derived from the very stack LDLib presents, never from another tab's label packets. */
    private Component describeMount(ItemStack stack) {
        if (stack.isEmpty()) return PrimordialIdentity.text("module.mount.empty");
        String id = extraMountItemId(stack);
        if (DARK_ENERGY_MULTIPLIER_ID.equals(id)) return Component.literal("EU −50%");
        if (ANNIHILATION_CORE_ID.equals(id)) return PrimordialIdentity.text("module.mount.duration");
        if (HYPERSTABLE_BLACK_HOLE_SEED_ID.equals(id)) return PrimordialIdentity.text("module.mount.sink");
        var content = ShanhaiHeatSources.slotContentOf(stack);
        if (content.allData) return PrimordialIdentity.text("module.mount.all");
        if (content.isBlank()) return PrimordialIdentity.text("module.mount.invalid").withStyle(ChatFormatting.RED);
        List<Component> parts = new ArrayList<>(3);
        if (content.coilTemperature > 0 || content.containmentTier > 0) {
            if (!canUseExtraMountAsHeatSource()) {
                parts.add(PrimordialIdentity.text("module.mount.not_used").withStyle(ChatFormatting.YELLOW));
            } else if (content.count < ShanhaiHeatGate.REQUIRED_COUNT) {
                parts.add(Component.literal(content.count + "/" + ShanhaiHeatGate.REQUIRED_COUNT)
                        .withStyle(ChatFormatting.YELLOW));
            } else {
                if (content.coilTemperature > 0) parts.add(Component.literal(content.coilTemperature + " K"));
                if (content.containmentTier > 0) parts.add(PrimordialIdentity.text("module.mount.tier", content.containmentTier));
            }
        }
        if (content.cleanroomTier > 0) {
            parts.add(PrimordialIdentity.text(switch (content.cleanroomTier) {
                case ShanhaiHeatGate.CLEANROOM_STERILE -> "module.mount.sterile";
                case ShanhaiHeatGate.CLEANROOM_LAW -> "module.mount.law";
                default -> "module.mount.clean";
            }));
        }
        if (content.gravity) parts.add(PrimordialIdentity.text("module.mount.gravity"));
        if (content.research) parts.add(PrimordialIdentity.text("module.mount.no_check"));
        for (String dimension : content.dimensions) parts.add(Component.literal(dimension));
        var result = Component.empty();
        for (Component part : parts) {
            if (!result.getSiblings().isEmpty()) result.append(" · ");
            result.append(part);
        }
        return result;
    }

    /** 槽位右侧的一行状态。特殊效果物不走热力解析，不能标成无效挂载。 */
    private String extraMountStatusLine(int index) {
        ItemStack stack = getExtraMountStack(index);
        if (stack.isEmpty()) {
            return "§8空";
        }
        String itemId = extraMountItemId(stack);
        if (DARK_ENERGY_MULTIPLIER_ID.equals(itemId)) {
            return "§bEU -50%";
        }
        if (ANNIHILATION_CORE_ID.equals(itemId)) {
            return "§c耗时 -90%";
        }
        if (HYPERSTABLE_BLACK_HOLE_SEED_ID.equals(itemId)) {
            return "§d吞噬溢出";
        }
        ShanhaiHeatGate.SlotContent content = ShanhaiHeatSources.slotContentOf(stack);
        if (content.allData) {
            return "§a全满足";
        }
        if (content.isBlank()) {
            return "§c无效挂载";
        }
        return extraMountCapabilityLine(content);
    }

    private static String extraMountItemId(ItemStack stack) {
        var key = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return key == null ? "" : key.toString();
    }

    private static String extraMountCapabilityLine(ShanhaiHeatGate.SlotContent content) {
        StringBuilder line = new StringBuilder();
        if (content.coilTemperature > 0 || content.containmentTier > 0) {
            if (content.count >= ShanhaiHeatGate.REQUIRED_COUNT) {
                if (content.coilTemperature > 0) {
                    appendMountPart(line, "§a" + compactKelvin(content.coilTemperature));
                }
                if (content.containmentTier > 0) {
                    appendMountPart(line, "§a" + content.containmentTier + "级");
                }
            } else {
                appendMountPart(line, "§e" + content.count + "/" + ShanhaiHeatGate.REQUIRED_COUNT);
            }
        }
        if (content.cleanroomTier > 0) {
            appendMountPart(line, "§a" + cleanroomLabel(content.cleanroomTier));
        }
        if (content.gravity) {
            appendMountPart(line, "§a重力");
        }
        if (content.research) {
            appendMountPart(line, "§e研究 §8不检查");
        }
        if (!content.dimensions.isEmpty()) {
            appendMountPart(line, "§a" + fitCardText(shortDimensionName(content.dimensions.iterator().next())));
        }
        return line.length() == 0 ? "§c无效挂载" : line.toString();
    }

    /** 半宽卡片大约只能放 58 像素。满格用绿色短名，未满只留数量。 */
    private static String compactKelvin(int kelvin) {
        if (kelvin >= 10000 && kelvin % 1000 == 0) {
            int tenths = kelvin / 1000;
            if (tenths % 10 == 0) {
                return (tenths / 10) + "万K";
            }
            return (tenths / 10) + "." + (tenths % 10) + "万K";
        }
        return kelvin + "K";
    }

    private static String fitCardText(String text) {
        if (text.length() <= 8) {
            return text;
        }
        return text.substring(0, 7) + "…";
    }

    private static void appendMountPart(StringBuilder line, String part) {
        if (line.length() > 0) {
            line.append("§7 · ");
        }
        line.append(part);
    }

    private static String cleanroomLabel(int tier) {
        return switch (tier) {
            case ShanhaiHeatGate.CLEANROOM_PLAIN -> "清洁维护";
            case ShanhaiHeatGate.CLEANROOM_STERILE -> "无菌维护";
            case ShanhaiHeatGate.CLEANROOM_LAW -> "法则维护";
            default -> "超净间";
        };
    }

    private static String shortDimensionName(String dimensionId) {
        int slash = dimensionId.lastIndexOf(':');
        return slash >= 0 && slash + 1 < dimensionId.length()
                ? dimensionId.substring(slash + 1)
                : dimensionId;
    }

    private Component[] shanhai$extraMountTooltips(int index) {
        return new Component[] {
                Component.literal("§b§l额外挂载槽 " + (index + 1)),
                Component.literal("§7状态在槽位右侧，换物品后立即更新"),
                Component.literal("§7万象原核：同时满足炉温、恒星热力容器、超净间、重力和任意维度"),
                Component.literal("§7维护仓：超净间 / 重力，放 1 个即可"),
                Component.literal("§7世界碎片：对应维度，放 1 个即可"),
                Component.literal("§7研究/数据访问不参与正常限制"),
                Component.literal("§7旧式无限制模式：gt_shanhai-common.toml → primordial_omega_engine"),
                Component.literal("§7线圈 / 恒星热力容器：必须放满 " + ShanhaiHeatGate.REQUIRED_COUNT + " 个"),
                Component.literal(canUseExtraMountAsHeatSource()
                        ? "§7这台机器可以把线圈和恒星容器当热力源"
                        : "§7这台机器不把线圈和恒星容器当热力源"),
                Component.literal("§7暗能量倍增器 / 湮灭核心 / 黑洞种子仍保留原有效果")
        };
    }

    protected void configureParallelModuleSlot(SlotWidget slot) {
        slot.setBackground(SlotWidget.ITEM_SLOT_TEXTURE);
        if (!(mainPage instanceof OmegaModulePage)) slot.setHoverTooltips(
                Component.literal("§6§l模块并行槽"),
                Component.literal("§7放入山海物质模块系列"),
                Component.literal("§7决定此原初模块的并行上限"),
                Component.literal("§7等级越高并行越高，现实锚点/创始现实修改提供超高并行"));
        labelBesideSlot(slot, "parallel", "§6并行");
    }

    // ========== 显示 ==========

    /** 添加主机连接/独立模式状态显示，子类可调用 */
    protected void addHostStatusDisplay(List<Component> textList) {
        if (isGuixuHostBlocked()) {
            textList.add(Component.translatable("gt_shanhai.machine.primordial_omega_engine.requires_guixu_host")
                    .withStyle(ChatFormatting.RED));
        }
        if (!hostConnected) {
            if (canWorkWithoutHost()) {
                textList.add(DShanhaiTextUtil.createAuroraText(
                        Component.translatable("gt_shanhai.misc.module_independent_mode").getString()));
            } else {
                textList.add(Component.translatable("gt_shanhai.machine.primordial_omega_engine.no_host")
                        .withStyle(ChatFormatting.RED));
            }
        }
        if (host instanceof com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuVisionCoreMachine guixu
                && guixu.isContainmentLocked()) {
            textList.add(Component.literal("归墟黑洞坍缩：模组锁定剩余 " + guixu.getContainmentLockSeconds() + " 秒")
                    .withStyle(ChatFormatting.RED));
        }
        // 物质模块搭载信息（所有子类的 addDisplayText 都调用了此方法，确保可见）
        if (showsModuleAndThreadSlots()) {
            addModuleSlotDisplay(textList);
        }
    }

    /** 获取当前模块并行值（子类覆写返回模块等级对应的并行数，默认无限） */
    public long getCurrentParallel() {
        return Long.MAX_VALUE;
    }

    /** 按模块并行槽堆叠数量计算并行倍率：每满 16 个翻一倍（1个=1x，16个=2x，32个=3x...），
     *  乘法溢出时钳到 Long.MAX_VALUE。供各原初模块子类的 scanBoostItem() 统一调用。 */
    protected static long applyModuleCountParallelMultiplier(long baseParallel, int count) {
        if (baseParallel <= 0 || count <= 1) return baseParallel;
        long multiplier = 1L + (count / 16);
        if (multiplier <= 1L) return baseParallel;
        return baseParallel > Long.MAX_VALUE / multiplier ? Long.MAX_VALUE : baseParallel * multiplier;
    }

    @Override
    protected void addParallelDisplay(List<Component> textList) {
        long parallel = getAvailableRecipeParallel();
        boolean isInfinite = parallel > Integer.MAX_VALUE;
        var parallelText = isInfinite
            ? DShanhaiTextUtil.createUltimateRainbow("无限")
            : Component.literal(String.format("%,d", parallel)).withStyle(ChatFormatting.GOLD);

        textList.add(Component.literal("")
                .append(Component.literal("同时处理至多"))
                .append(parallelText)
                .append(Component.literal("个配方")));
        textList.add(crossRecipeMultiplierDisplay());
        addParallelRecipeThreadDisplay(textList);
        if (hasParallelOverdriver()) {
            textList.add(Component.literal("")
                    .append(DShanhaiTextUtil.createUltimateRainbow("◆ 超限模式 · 已激活"))
                    .append(overdriverParallelDisplay()));
        }
        if (hasDarkEnergyMultiplierMounted()) {
            textList.add(Component.literal("§b◆ 暗能量倍增器 · 配方 EU 消耗 -50%"));
        }
        if (hasAnnihilationCoreMounted()) {
            textList.add(Component.literal(isAnnihilationRiskSuppressed()
                    ? "§c◆ 湮灭核心 · 配方耗时 -90% · 高级模块稳定"
                    : "§c◆ 湮灭核心 · 配方耗时 -90% · 产物湮灭风险 1%"));
        }
        if (hasHyperstableBlackHoleSeedMounted()) {
            textList.add(Component.literal("§d◆ 超稳态黑洞种子 · 输出端可写时吞噬溢出产物"));
        }
        if (lastModuleConditionError != null) {
            textList.add(Component.literal(lastModuleConditionError));
        }
    }

    /** 获取超级并行补偿倍率（来自配置文件，优先级高于枢纽/引力波倍率） */
    public long getSuperParallelCompensation(long rawParallel) {
        double mul = DShanhaiConfig.COMMON.superParallelMultiplier.get();
        if (mul <= 1.0) return rawParallel;
        long multiplied = (long) ((double) rawParallel * mul);
        return multiplied < 0 ? Long.MAX_VALUE : Math.min(multiplied, Long.MAX_VALUE);
    }

    /** 供子类 addParallelDisplay 调用来显示线程倍率信息 */
    protected void addThreadBoostDisplay(List<Component> textList) {
        textList.add(crossRecipeMultiplierDisplay());
        addParallelRecipeThreadDisplay(textList);
        if (hasParallelOverdriver()) {
            textList.add(Component.literal("")
                    .append(DShanhaiTextUtil.createUltimateRainbow("◆ 超限模式 · 已激活"))
                    .append(overdriverParallelDisplay()));
        }
        if (hasDarkEnergyMultiplierMounted()) {
            textList.add(Component.literal("§b◆ 暗能量倍增器 · 配方 EU 消耗 -50%"));
        }
        if (hasAnnihilationCoreMounted()) {
            textList.add(Component.literal(isAnnihilationRiskSuppressed()
                    ? "§c◆ 湮灭核心 · 配方耗时 -90% · 高级模块稳定"
                    : "§c◆ 湮灭核心 · 配方耗时 -90% · 产物湮灭风险 1%"));
        }
        if (hasHyperstableBlackHoleSeedMounted()) {
            textList.add(Component.literal("§d◆ 超稳态黑洞种子 · 输出端可写时吞噬溢出产物"));
        }
    }

    /** 山海：顯示邏輯執行緒占用，不把批次內配方數當作執行緒數。 */
    protected void addParallelRecipeThreadDisplay(List<Component> textList) {
        int active = getRecipeLogic() instanceof PrimordialThreadedRecipeLogic logic
                ? logic.getActiveRecipeThreadCount() : 0;
        textList.add(Component.literal("多线程并行: ")
                .append(Component.literal(Integer.toString(active)))
                .append(Component.literal(" / "))
                .append(threadCountText(getParallelRecipeThreadCount())));
    }

    private static Component threadCountText(long threads) {
        return threads >= Integer.MAX_VALUE ? DShanhaiTextUtil.createUltimateRainbow("无限")
                : DShanhaiTextUtil.createNeonText(String.format("%,d", Math.max(1L, threads)));
    }

    /** 添加物质模块搭载信息 */
    protected void addModuleSlotDisplay(List<Component> textList) {
        String modName = getModuleDisplayName();
        int level = getModuleLevel();
        if (modName == null) {
            textList.add(Component.literal("")
                    .append(Component.literal("§7物质模块: §8未搭载")));
            return;
        }
        int count = getModuleCount();
        String countStr = count > 1 ? " §7×" + count : "";
        textList.add(Component.literal("")
                .append(Component.literal("§6§l物质模块: "))
                .append(DShanhaiTextUtil.createGoldenText(modName))
                .append(Component.literal(" §7Lv." + level + countStr)));
    }

    /** 模块槽物品名通用显示组件：剥离 FCS & 码后按物品自身主题逐字上色，空槽显示灰色占位。
     *  供各模块 addParallelDisplay 的「已安装:」行统一调用，替代直塞 getHoverName()。 */
    protected static Component moduleSlotItemName(ItemStack stack) {
        if (stack.isEmpty()) {
            return Component.translatable("gt_shanhai.machine.module_slot.empty").withStyle(ChatFormatting.GRAY);
        }
        return DShanhaiTextUtil.stripFcsName(stack.getHoverName(), ChatFormatting.AQUA);
    }

    /** 解析本模块所属的无线能源电网 UUID：优先用主机 UUID（整个原初引擎结构共用同一电网），
     *  没连接主机时退回自己的 UUID。必须和 onWorking() 写入 WirelessEnergyManager 用的
     *  解析逻辑保持一致，否则读到的就不是自己写进去的那份电网。 */
    protected UUID resolveWirelessGridUuid() {
        var host = getHost();
        return host != null && host.getUuid() != null ? host.getUuid() : getUuid();
    }

    /**
     * 覆写继承自 GTLAdd 基类的原生 addEnergyDisplay()：原版逻辑只认 getWirelessNetworkEnergyHandler()
     * 和 long 类型的 energyContainer 电压，原初系机器两者都没有实现，只会一直显示写死的
     * getMaxVoltage()=Long.MAX_VALUE 换算出来的"最大功率(MAX+16)"，是个永远不变的假数字。
     * 原初系真正的经济体系是 com.hepdd.gtmthings 的 WirelessEnergyManager（UUID 记账的
     * BigInteger 全局电网，见 onWorking()），这里直接读同一份电网余额显示，数值真实会变化。
     */
    /**
     * 读取本模块所属无线电网（gtmthings UUID 账本）的当前余额，供 GUI 与 Jade 共用同一份数据。
     * gtmthings 未加载、UUID 未解析或反射失败时返回 null，调用方直接跳过该行显示。
     */
    public java.math.BigInteger getWirelessGridEnergy() {
        return readWirelessGridEnergy(resolveWirelessGridUuid());
    }

    static java.math.BigInteger readWirelessGridEnergy(UUID uuid) {
        if (WIRELESS_GET_USER_EU == null || uuid == null) return null;
        try {
            Object total = WIRELESS_GET_USER_EU.invoke(null, uuid);
            return total instanceof java.math.BigInteger bigTotal ? bigTotal : null;
        } catch (Exception ignored) {
            return null;
        }
    }

    @Override
    protected void addEnergyDisplay(List<Component> textList) {
        java.math.BigInteger total = getWirelessGridEnergy();
        if (total == null) return;
        textList.add(Component.literal("")
                .append(DShanhaiTextUtil.createElectricText("电网能源总量: "))
                .append(Component.literal(com.gtladd.gtladditions.utils.CommonUtils.formatBigIntegerFixed(total) + " EU")
                        .withStyle(ChatFormatting.AQUA)));
    }

    @Override
    public void addDisplayText(List<Component> textList) {
        String modeName = crossTypeModeDisplayName();
        if (modeName != null) textList.add(Component.literal("机器模式：" + modeName).withStyle(ChatFormatting.AQUA));
        if (isFormed()) {
            addHostStatusDisplay(textList);
            addEnergyDisplay(textList);
            addParallelDisplay(textList);
            addWorkingStatus(textList);
            if (lastModuleConditionError != null) {
                textList.add(Component.literal(lastModuleConditionError));
            }
        } else {
            textList.add(Component.translatable("gtceu.multiblock.invalid_structure")
                    .withStyle(ChatFormatting.RED));
        }
        textList.add(Component.translatable("gt_shanhai.machine.primordial_omega_module.name")
                .withStyle(ChatFormatting.GOLD));
    }

}
