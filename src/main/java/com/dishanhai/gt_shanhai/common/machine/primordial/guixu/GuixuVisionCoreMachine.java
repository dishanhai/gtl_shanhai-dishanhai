package com.dishanhai.gt_shanhai.common.machine.primordial.guixu;

import com.dishanhai.gt_shanhai.common.culture.CultureEvents;

import com.google.common.primitives.Ints;
import com.dishanhai.gt_shanhai.common.heat.ShanhaiHeatGate;
import com.dishanhai.gt_shanhai.common.heat.ShanhaiHeatSources;
import com.dishanhai.gt_shanhai.common.heat.ShanhaiHostMountSource;
import com.dishanhai.gt_shanhai.network.GuixuAnnihilationPacket;
import com.gregtechceu.gtceu.api.gui.GuiTextures;
import com.gregtechceu.gtceu.api.gui.fancy.FancyMachineUIWidget;
import com.gregtechceu.gtceu.api.gui.fancy.IFancyUIProvider;
import com.lowdragmc.lowdraglib.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib.gui.texture.ItemStackTexture;
import com.lowdragmc.lowdraglib.gui.widget.LabelWidget;
import com.gregtechceu.gtceu.api.capability.IEnergyContainer;
import com.gregtechceu.gtceu.api.capability.recipe.EURecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.capability.recipe.IRecipeHandler;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.TickableSubscription;
import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;
import com.gregtechceu.gtceu.api.machine.trait.NotifiableItemStackHandler;
import com.gregtechceu.gtceu.api.pattern.MultiblockState;
import com.lowdragmc.lowdraglib.gui.widget.SlotWidget;
import com.lowdragmc.lowdraglib.gui.widget.Widget;
import com.lowdragmc.lowdraglib.gui.widget.WidgetGroup;
import com.lowdragmc.lowdraglib.syncdata.annotation.DescSynced;
import com.lowdragmc.lowdraglib.syncdata.annotation.Persisted;
import com.lowdragmc.lowdraglib.syncdata.field.ManagedFieldHolder;
import com.lowdragmc.lowdraglib.syncdata.field.ManagedKey;
import com.mojang.logging.LogUtils;
import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialOmegaEngineMachine;
import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialOmegaEngineModuleBase;
import com.dishanhai.gt_shanhai.common.machine.primordial.module.core.PrimordialMyriadProliferationCore;
import com.gtladd.gtladditions.api.machine.gui.LimitedDurationConfigurator;
import com.gregtechceu.gtceu.api.gui.fancy.ConfiguratorPanel;
import com.gregtechceu.gtceu.api.gui.fancy.TabsWidget;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.GTRecipeType;
import com.gregtechceu.gtceu.api.recipe.RecipeHelper;
import com.gtladd.gtladditions.api.recipe.IWirelessGTRecipe;
import com.gregtechceu.gtceu.api.machine.trait.RecipeLogic;
import com.gtladd.gtladditions.api.machine.trait.IWirelessNetworkEnergyHandler;
import org.gtlcore.gtlcore.api.machine.trait.IRecipeStatus;
import org.gtlcore.gtlcore.api.recipe.RecipeResult;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

import org.gtlcore.gtlcore.api.machine.multiblock.IModularMachineModule;
import org.slf4j.Logger;

import java.util.List;
import java.util.Locale;
import java.math.BigInteger;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;

/**
 * 山海：由 Integrate/acb081f 移植的歸墟視界樞核。
 * 沿用 master 的原初主機與多配方引擎，提供 24 個模組位、獨立等級覆寫槽、
 * 常駐增產額外 +5、同款能源減免，以及獨立的動態環帶和黑洞渲染。
 * 原始實作：shanhai-rewrite/com/shanhai/machine/host。
 */
public class GuixuVisionCoreMachine extends PrimordialOmegaEngineMachine implements ShanhaiHostMountSource {

    private static final Logger LOGGER = LogUtils.getLogger();

    /**
     * 山海：歸墟常駐額外 +5；空槽 ×6，物質模組 Lv.17 時 ×23。
     * 物質模組槽只決定等級部分，耗能減免仍沿用原門控。
     */
    public static final int PRODUCTION_BONUS_EXTRA = 5;

    /**
     * 🔴 <b>本类自己的 {@link ManagedFieldHolder}</b>（2026-10-23 新增字段 ⇒ 必须有它）。
     *
     * <p>LDLib 的 holder 按<b>类</b>反射登记 {@code @Persisted}/{@code @DescSynced} 字段，
     * 父类的 holder 里没有本类的字段；漏掉这个覆写的表现是
     * <b>编译通过、游戏不报错、字段永不落盘也永不同步</b>（玩家在专属槽里放满 64 个模块，
     * 关掉 GUI 再打开就"回到空"）—— 本工程最忌讳的"静默失败"。
     *
     * <p>第二参取<b>父类的 holder</b>（{@code PrimordialOmegaEngineMachine.managedFieldHolder()}，
     * 那是本类新加的只读出口）：<b>不许跳级</b>写 {@code WorkableElectricMultiblockMachine.MANAGED_FIELD_HOLDER}，
     * 否则父类那一整段的字段（物质模块槽 / 最短耗时 / 球体风格…）会从本类的链上消失。
     */
    private static final ManagedFieldHolder MANAGED_FIELD_HOLDER = new ManagedFieldHolder(
            GuixuVisionCoreMachine.class, PrimordialOmegaEngineMachine.managedFieldHolder());

    @Override
    public ManagedFieldHolder getFieldHolder() {
        return MANAGED_FIELD_HOLDER;
    }

    /**
     * 「模块等级复写」专属槽（1 格，只收物质模块）。
     *
     * <p>用户规格（原话）：「<b>物质模块槽下面再加一格，放满 64 个物质模块生效 —— 用它复写安装在身上的
     * 模块的物质模块等级</b>」 ⇒ 门控 {@link #matterLevelOverride()}：
     * <b>必须 64 个同种物质模块</b>才返回 1..17，否则 0（未生效）。
     *
     * <p>与基类的「物质模块专属槽」（管 N3 增产 / N5 减免门控）是<b>两个独立槽</b>：
     * 那个管"主机自己的增产"，这个管"模块的等级复写"，互不影响。
     */
    @Persisted
    private final NotifiableItemStackHandler levelOverrideSlot;

    /** 山海：來源歸墟新增三槽；不縮減 master 模組已存在的六槽。 */
    public static final int EXTRA_MOUNT_SLOT_COUNT = 3;
    @Persisted
    private final NotifiableItemStackHandler extraMountSlots;
    private ItemStack[] cachedExtraMountStacks;
    private List<ShanhaiHeatGate.SlotContent> cachedExtraMountContents = List.of();

    public static final byte REASON_NONE = 0;
    public static final byte REASON_WORKING = 1;
    public static final byte REASON_NO_POWER = 2;
    public static final byte REASON_OUTPUT_FULL = 3;
    public static final byte REASON_BLOCKED = 4;
    @DescSynced
    private byte[] hostModReason = sentinelBytes(SNAP_SLOTS);
    private final GuixuEngineeringJournal engineeringJournal = new GuixuEngineeringJournal();
    @DescSynced
    private int engineeringAudioState = -1;

    public byte[] hostModReason() { return hostModReason; }
    public GuixuEngineeringJournal getEngineeringJournal() { return engineeringJournal; }
    public int getEngineeringAudioState() { return engineeringAudioState; }

    /**
     * {@link #matterLevelOverride()} 的<b>客户端镜像</b>（渲染/抬头在客户端，槽里的物品到不了那边）。
     *
     * <p>与基类 {@code matterBonusLevel} 同一个套路：值真变了才 {@code notifyBlockUpdate()}，
     * 不无脑同步（那会变成每 tick 一个包）。
     */
    @DescSynced
    private int hostMatterLevelOverride = 0;

    /**
     * <b>服务端认定的"已成型"位</b>（2026-10-24 新增）：{@code @DescSynced} ⇒ 客户端也读得到。
     *
     * <h2>为什么在 {@code controller.isFormed()} 之外还要这一位</h2>
     * 客户端渲染器原本只读 {@code IMultiController#isFormed()}。那一份是 GTCEu 自己的同步位，
     * 理论上够用；但 2026-10-24 实机排查「特效一点没看见」时<b>无法排除</b>"客户端成型状态没跟上"这一档
     * （当时渲染路径还没有日志，见 {@code GuixuHostFxRenderer} 的类注释）。
     * 多一位自己维护、在 {@code onStructureFormed()} / {@code onStructureInvalid()} 里显式写的同步位，
     * 渲染器就能判 {@code isFormed() || formedSync}，并把<b>两个值都</b>打进 {@code draw}/{@code gate} 日志
     * ⇒ 下一轮再有异常，一行日志就能定位是哪一边没跟上。
     *
     * <p>默认 {@code false}；值变化才 {@code notifyBlockUpdate()}（无脑同步 = 每 tick 一个包）。
     */
    @DescSynced
    private boolean hostFormedSync = false;

    public static final int HOST_RING_DEG_MIN = 1;

    public static final int HOST_RING_DEG_MAX = 60;

    public static final int HOST_RING_DEG_DEFAULT = 12;

    public static final int HOST_SHIP_DEG_MIN = 0;

    public static final int HOST_SHIP_DEG_MAX = 60;

    public static final int HOST_SHIP_UP_DEG_DEFAULT = 9;

    public static final int HOST_SHIP_DOWN_DEG_DEFAULT = 9;

    public static final int HOST_HOLE_RADIUS_TENTHS_MIN = 10;

    public static final int HOST_HOLE_RADIUS_TENTHS_MAX = 120;

    public static final int HOST_HOLE_RADIUS_TENTHS_DEFAULT = 52;

    @Persisted
    @DescSynced
    private boolean hostFxEnabled = true;

    @Persisted
    @DescSynced
    private int hostRingDegPerSec = HOST_RING_DEG_DEFAULT;

    @Persisted
    @DescSynced
    private int hostShipUpDegPerSec = HOST_SHIP_UP_DEG_DEFAULT;

    @Persisted
    @DescSynced
    private int hostShipDownDegPerSec = HOST_SHIP_DOWN_DEG_DEFAULT;

    @Persisted
    @DescSynced
    private int hostBlackHoleRadiusTenths = HOST_HOLE_RADIUS_TENTHS_DEFAULT;

    @Persisted
    @DescSynced
    private boolean hostLensEnabled = true;

    @Persisted
    @DescSynced
    private boolean hostLegacyBlackHole;

    @Persisted
    @DescSynced
    private boolean hostWhiteHole;

    @Persisted
    @DescSynced
    private boolean hostWhiteHoleUnlocked;

    @Persisted
    @DescSynced
    private boolean hostArMaskEnabled = true;

    @Persisted
    @DescSynced
    private boolean hostOuterStarsEnabled = true;

    @Persisted
    @DescSynced
    private boolean hostNebulaEnabled = true;

    /** 服务端演出起点，随控制器同步给附近客户端。 */
    @DescSynced
    private long stellarEndStartTick = -1;
    @DescSynced
    private long blackHolePreviewStartTick = -1;

    @Persisted
    @DescSynced
    private int kerrSpin = GuixuKerrOrbit.INITIAL_SPIN;
    @DescSynced
    private int kerrInnerOrbit;
    @DescSynced
    private int kerrOuterOrbit;
    @DescSynced
    private long kerrInnerRecovery = -1;
    @DescSynced
    private long kerrOuterRecovery = -1;
    @DescSynced
    private int containmentVisualStatus;
    @DescSynced
    private float containmentVisualStability;
    @DescSynced
    private long containmentVisualSource;
    @DescSynced
    private long containmentCollapseTick = -1;

    @DescSynced
    private long hostModuleMask = 0L;

    /** 山海：服務端模組物品 registry ID，遠端模組也能在客戶端本地化名稱。 */
    @DescSynced
    private int[] hostModMachineItems = sentinelInts(SNAP_SLOTS);

    /** 山海：包含萬象核心與遏制場的服務端總增產，客戶端不自行掃描重算。 */
    @DescSynced
    private int hostProductionMultiplier = -1;

    /** 山海：AR 狀態與模組讀數在同一次快照發布，不在客戶端反查遏制模組。 */
    @DescSynced
    private long[] hostArStatus = new long[0];

    public long[] hostArStatus() { return hostArStatus; }

    @DescSynced
    private long[] hostMonitorWork = new long[0];
    @DescSynced
    private String hostMonitorRecipe = "";
    @DescSynced
    private long hostMonitorUpdatedTick = -1;

    public record MonitorWork(long running, long waiting, long batches, long parallel, long completed,
                              long mounts, String recipe, long updatedTick) {
        public static final MonitorWork UNKNOWN = new MonitorWork(-1, -1, -1, -1L, -1L, -1, "", -1L);
    }

    public MonitorWork readMonitorWork() {
        if (hostMonitorWork.length != 6) return MonitorWork.UNKNOWN;
        return new MonitorWork(hostMonitorWork[0], hostMonitorWork[1], hostMonitorWork[2],
                hostMonitorWork[3], hostMonitorWork[4], hostMonitorWork[5], hostMonitorRecipe, hostMonitorUpdatedTick);
    }

    @DescSynced
    private byte[] hostModProgressPct = sentinelBytes(SNAP_SLOTS);

    @DescSynced
    private long[] hostModEuPerTick = sentinelLongs(SNAP_SLOTS);

    @DescSynced
    private long[] hostModParallel = sentinelLongs(SNAP_SLOTS);

    @DescSynced
    private int[] hostModThreads = sentinelInts(SNAP_SLOTS);

    @DescSynced
    private int[] hostModRemainSec = sentinelInts(SNAP_SLOTS);

    @DescSynced
    private int hostSnapSeq = 0;

    @DescSynced
    private int hostRecipeProgressPct = -1;

    @DescSynced
    private int hostRecipeRemainSec = -1;

    @DescSynced
    private int hostRecipeParallel = -1;

    @DescSynced
    private int hostRecipeThreads = -1;

    @DescSynced
    private long hostEuPerTick = -1L;

    @DescSynced
    private long hostTotalOutputCount = -1L;

    @DescSynced
    private int hostTotalOutputKinds = -1;

    @DescSynced
    private long hostTotalEuUsedPerTick = -1L;

    @DescSynced
    private long hostTotalEuGenPerTick = -1L;
    /** 山海：全部已載入掛接模組的當前耗能，包含跨維度接管；-1 表示有讀數未知。 */
    @DescSynced
    private long hostModuleEuPerTick = -1L;

    @DescSynced
    private int hostInstalledModules = -1;

    @DescSynced
    private int[] hostModOutCount = sentinelInts(SNAP_SLOTS);

    @DescSynced
    private int[] hostModOutItem = sentinelInts(SNAP_SLOTS * OUT_PER_MODULE);

    @DescSynced
    private int[] hostModOutAmount = sentinelInts(SNAP_SLOTS * OUT_PER_MODULE);

    @DescSynced
    private int[] hostOutItem = sentinelInts(HOST_OUT_MAX);

    @DescSynced
    private int[] hostOutAmount = sentinelInts(HOST_OUT_MAX);

    @DescSynced
    private int hostOutKinds = -1;

    @DescSynced
    private long hostEnergyInStored = -1L;

    @DescSynced
    private long hostEnergyInCapacity = -1L;

    @DescSynced
    private long hostEnergyOutStored = -1L;

    @DescSynced
    private long hostEnergyOutCapacity = -1L;

    @DescSynced private byte[] hostGenerationBig = new byte[0];
    @DescSynced private byte[] hostInputStoredBig = new byte[0];
    @DescSynced private byte[] hostInputCapacityBig = new byte[0];
    @DescSynced private byte[] hostOutputStoredBig = new byte[0];
    @DescSynced private byte[] hostOutputCapacityBig = new byte[0];
    @DescSynced private int hostEnergyDisplayFlags;
    private final GuixuGenerationMeter generationMeter = new GuixuGenerationMeter();

    public static final int DISPLAY_PRESENT = 1;
    public static final int DISPLAY_INFINITE = 2;
    public static final int DISPLAY_ABSENT = 4;

    public record EnergyDisplay(BigInteger stored, BigInteger capacity, int flags) {}

    void recordCommittedGeneration(BigInteger amount) {
        if (getLevel() != null) generationMeter.record(getLevel().getGameTime(), amount);
    }

    public BigInteger actualGenerationPerTick() {
        return getLevel() == null ? null : generationMeter.completedTick(getLevel().getGameTime());
    }

    private static BigInteger decodeDisplay(byte[] bytes) {
        return bytes == null || bytes.length == 0 ? null : new BigInteger(bytes);
    }

    public BigInteger hostGenerationBig() { return decodeDisplay(hostGenerationBig); }
    public BigInteger hostInputStoredBig() { return decodeDisplay(hostInputStoredBig); }
    public BigInteger hostInputCapacityBig() { return decodeDisplay(hostInputCapacityBig); }
    public BigInteger hostOutputStoredBig() { return decodeDisplay(hostOutputStoredBig); }
    public BigInteger hostOutputCapacityBig() { return decodeDisplay(hostOutputCapacityBig); }
    public int hostEnergyDisplayFlags() { return hostEnergyDisplayFlags; }

    public EnergyDisplay captureEnergyDisplay(IO io) {
        try {
            var containers = getGuixuEnergyContainers(io);
            if (containers.isEmpty()) return new EnergyDisplay(BigInteger.ZERO, BigInteger.ZERO, DISPLAY_ABSENT);
            BigInteger stored = BigInteger.ZERO, capacity = BigInteger.ZERO;
            var physical = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<IEnergyContainer, Boolean>());
            var pools = new java.util.HashSet<java.util.UUID>();
            int flags = DISPLAY_PRESENT;
            for (IEnergyContainer container : containers) {
                if (container == null || !physical.add(container)) continue;
                if (container instanceof com.gtladd.gtladditions.common.machine.trait.NetworkEnergyContainer network) {
                    java.util.UUID owner = network.getMachine().getUUID();
                    if (owner == null) return new EnergyDisplay(null, null, 0);
                    java.util.UUID team = com.hepdd.gtmthings.utils.TeamUtil.getTeamUUID(owner);
                    if (!pools.add(team == null ? owner : team)) continue;
                    BigInteger balance = com.hepdd.gtmthings.api.misc.WirelessEnergyManager.getUserEU(owner);
                    if (balance == null || balance.signum() < 0) return new EnergyDisplay(null, null, 0);
                    stored = stored.add(balance);
                } else {
                    long value = container.getEnergyStored();
                    if (value < 0) return new EnergyDisplay(null, null, 0);
                    stored = stored.add(BigInteger.valueOf(value));
                }
                long cap = container.getEnergyCapacity();
                if (cap < 0) return new EnergyDisplay(null, null, 0);
                if (cap == Long.MAX_VALUE) flags |= DISPLAY_INFINITE;
                capacity = capacity.add(BigInteger.valueOf(cap));
            }
            return new EnergyDisplay(stored, capacity, flags);
        } catch (RuntimeException failure) {
            return new EnergyDisplay(null, null, 0);
        }
    }

    private static byte[] displayBytes(BigInteger value) {
        return value == null ? new byte[0] : value.toByteArray();
    }

    private com.gregtechceu.gtceu.api.machine.TickableSubscription snapTick;

    private long snapTickCalls = 0L;

    private long snapRefreshCalls = 0L;

    private long snapProgressPushes = 0L;

    private long snapLogCount = 0L;

    private boolean snapErrorLogged = false;

    private final BigInteger[] powerInRing = new BigInteger[2];

    private final BigInteger[] powerOutRing = new BigInteger[2];

    private int powerRingFill = 0;

    /** 原始終焉引擎的模組位數；AR 遠端槽固定排在本機 24 槽之後。 */
    public static final int LINKED_ENGINE_MODULE_SLOTS = 16;
    public static final int SNAP_SLOTS = GuixuHostGeometry.SLOT_COUNT + LINKED_ENGINE_MODULE_SLOTS + 1;
    private static final long LOCAL_MODULE_MASK = (1L << GuixuHostGeometry.SLOT_COUNT) - 1L;

    /** Immutable geometry only; every sample still validates the live loaded chunk and module. */
    private record LocalModuleSlots(BlockPos origin, Direction facing, BlockPos[] positions) {}
    private volatile LocalModuleSlots localModuleSlots;

    public static final int OUT_PER_MODULE = 2;

    public static final int HOST_OUT_MAX = 3;

    public static final int SNAPSHOT_INTERVAL_TICKS = 10;

    public static final int POWER_WINDOW_TICKS = 20;

    static int[] sentinelInts(int n) {
        final int[] a = new int[n];
        java.util.Arrays.fill(a, -1);
        return a;
    }

    static long[] sentinelLongs(int n) {
        final long[] a = new long[n];
        java.util.Arrays.fill(a, -1L);
        return a;
    }

    static byte[] sentinelBytes(int n) {
        final byte[] a = new byte[n];
        java.util.Arrays.fill(a, (byte) -1);
        return a;
    }

    public boolean isHostFxEnabled() {
        return hostFxEnabled;
    }

    public void setHostFxEnabled(boolean value) {
        if (hostFxEnabled == value) {
            return;
        }
        hostFxEnabled = value;
        pushHostFxSync();
    }

    public int getHostRingDegPerSec() {
        return hostRingDegPerSec;
    }

    public void setHostRingDegPerSec(int degPerSec) {
        final int v = clampInt(degPerSec, HOST_RING_DEG_MIN, HOST_RING_DEG_MAX);
        if (hostRingDegPerSec == v) {
            return;
        }
        hostRingDegPerSec = v;
        pushHostFxSync();
    }

    public int getHostShipUpDegPerSec() {
        return hostShipUpDegPerSec;
    }

    public void setHostShipUpDegPerSec(int degPerSec) {
        final int v = clampInt(degPerSec, HOST_SHIP_DEG_MIN, HOST_SHIP_DEG_MAX);
        if (hostShipUpDegPerSec == v) {
            return;
        }
        hostShipUpDegPerSec = v;
        pushHostFxSync();
    }

    public int getHostShipDownDegPerSec() {
        return hostShipDownDegPerSec;
    }

    public void setHostShipDownDegPerSec(int degPerSec) {
        final int v = clampInt(degPerSec, HOST_SHIP_DEG_MIN, HOST_SHIP_DEG_MAX);
        if (hostShipDownDegPerSec == v) {
            return;
        }
        hostShipDownDegPerSec = v;
        pushHostFxSync();
    }

    public int getHostBlackHoleRadiusTenths() {
        return hostBlackHoleRadiusTenths;
    }

    public float getHostBlackHoleRadiusBlocks() {
        return hostBlackHoleRadiusTenths / 10.0F;
    }

    public void setHostBlackHoleRadiusTenths(int tenths) {
        final int v = clampInt(tenths, HOST_HOLE_RADIUS_TENTHS_MIN, HOST_HOLE_RADIUS_TENTHS_MAX);
        if (hostBlackHoleRadiusTenths == v) {
            return;
        }
        hostBlackHoleRadiusTenths = v;
        pushHostFxSync();
    }

    public boolean isHostLensEnabled() {
        return hostLensEnabled;
    }

    public boolean isHostLegacyBlackHole() {
        return hostLegacyBlackHole;
    }

    public void setHostLegacyBlackHole(boolean value) {
        setHostHoleStyle(value, false);
    }

    public boolean isHostWhiteHole() {
        return hostWhiteHole;
    }

    public boolean isHostWhiteHoleUnlocked() {
        return hostWhiteHoleUnlocked || hostWhiteHole;
    }

    public boolean unlockHostWhiteHole() {
        if (isRemote() || !isFormed() || isHostWhiteHoleUnlocked()) return false;
        hostWhiteHoleUnlocked = true;
        setHostHoleStyle(false, true);
        return true;
    }

    public void cycleHostHoleStyle() {
        if (hostWhiteHole) {
            setHostHoleStyle(false, false);
        } else if (hostLegacyBlackHole) {
            setHostHoleStyle(false, isHostWhiteHoleUnlocked());
        } else {
            setHostHoleStyle(true, false);
        }
    }

    private void setHostHoleStyle(boolean legacy, boolean whiteHole) {
        if (hostLegacyBlackHole == legacy && hostWhiteHole == whiteHole) return;
        // 旧存档已经启用白洞时，首次切换模式时补记解锁状态。
        hostWhiteHoleUnlocked = isHostWhiteHoleUnlocked();
        hostLegacyBlackHole = legacy;
        hostWhiteHole = whiteHole;
        markDirty();
        pushHostFxSync();
    }

    public boolean isHostArMaskEnabled() {
        return hostArMaskEnabled;
    }

    public boolean isHostOuterStarsEnabled() {
        return hostOuterStarsEnabled;
    }

    public void setHostOuterStarsEnabled(boolean value) {
        if (hostOuterStarsEnabled == value) return;
        hostOuterStarsEnabled = value;
        markDirty();
        pushHostFxSync();
    }

    public boolean isHostNebulaEnabled() {
        return hostNebulaEnabled;
    }

    public void setHostNebulaEnabled(boolean value) {
        if (hostNebulaEnabled == value) return;
        hostNebulaEnabled = value;
        markDirty();
        pushHostFxSync();
    }

    public long getStellarEndStartTick() {
        return stellarEndStartTick;
    }

    public boolean startStellarEnd() {
        if (!(getLevel() instanceof ServerLevel level) || !isFormed()) return false;
        stellarEndStartTick = level.getGameTime();
        pushHostFxSync();
        return true;
    }

    public void stopStellarEnd() {
        if (!(getLevel() instanceof ServerLevel) || stellarEndStartTick < 0) return;
        stellarEndStartTick = -1;
        pushHostFxSync();
    }

    public long getBlackHolePreviewStartTick() {
        return blackHolePreviewStartTick;
    }

    public boolean startBlackHolePreview() {
        if (!(getLevel() instanceof ServerLevel level) || !isFormed() || hasMatrixFailed()) return false;
        blackHolePreviewStartTick = level.getGameTime();
        pushHostFxSync();
        return true;
    }

    public void stopBlackHolePreview() {
        if (!(getLevel() instanceof ServerLevel) || blackHolePreviewStartTick < 0) return;
        blackHolePreviewStartTick = -1;
        pushHostFxSync();
    }

    public void setHostArMaskEnabled(boolean value) {
        if (hostArMaskEnabled == value) {
            return;
        }
        hostArMaskEnabled = value;
        pushHostFxSync();
    }

    public long hostModuleMask() {
        return hostModuleMask;
    }

    public int[] hostModMachineItems() {
        return hostModMachineItems;
    }

    public int hostProductionMultiplier() {
        return hostProductionMultiplier;
    }

    public int hostModuleCountAuthoritative() {
        return isRemote() ? hostInstalledModules : getFormedModuleCount();
    }

    private void refreshModuleMask() {
        if (isRemote()) {
            return;
        }

        ensureSnapshotTick();
        refreshModuleMask(snapshotModules());
    }

    private void refreshModuleMask(PrimordialOmegaEngineModuleBase[] modules) {
        long mask = 0L;
        int[] items = sentinelInts(SNAP_SLOTS);
        for (int i = 0; i < modules.length; i++) {
            if (modules[i] == null) continue;
            mask |= 1L << i;
            items[i] = net.minecraft.world.item.Item.getId(modules[i].getDefinition().getItem());
        }
        if (mask == hostModuleMask && java.util.Arrays.equals(items, hostModMachineItems)) {
            return;
        }
        hostModuleMask = mask;
        hostModMachineItems = items;
        notifyBlockUpdate();
    }

    public void setHostLensEnabled(boolean value) {
        if (hostLensEnabled == value) {
            return;
        }
        hostLensEnabled = value;
        pushHostFxSync();
    }

    private void pushHostFxSync() {
        if (!isRemote()) {
            notifyBlockUpdate();
        }
    }

    public int hostSnapSeq() {
        return hostSnapSeq;
    }

    public byte[] hostModProgressPct() {
        return hostModProgressPct;
    }

    public long[] hostModEuPerTick() {
        return hostModEuPerTick;
    }

    public long[] hostModParallel() {
        return hostModParallel;
    }

    public int[] hostModThreads() {
        return hostModThreads;
    }

    public int[] hostModRemainSec() {
        return hostModRemainSec;
    }

    public int hostRecipeProgressPct() {
        return hostRecipeProgressPct;
    }

    public int hostRecipeRemainSec() {
        return hostRecipeRemainSec;
    }

    public int hostRecipeParallel() {
        return hostRecipeParallel;
    }

    public int hostRecipeThreads() {
        return hostRecipeThreads;
    }

    public long hostEuPerTick() {
        return hostEuPerTick;
    }

    public long hostTotalOutputCount() {
        return hostTotalOutputCount;
    }

    public int hostTotalOutputKinds() {
        return hostTotalOutputKinds;
    }

    public long hostTotalEuUsedPerTick() {
        return hostTotalEuUsedPerTick;
    }

    public long hostTotalEuGenPerTick() {
        return hostTotalEuGenPerTick;
    }

    public long hostModuleEuPerTick() {
        return hostModuleEuPerTick;
    }

    public int hostInstalledModules() {
        return hostInstalledModules;
    }

    public int[] hostModOutCount() {
        return hostModOutCount;
    }

    public int[] hostModOutItem() {
        return hostModOutItem;
    }

    public int[] hostModOutAmount() {
        return hostModOutAmount;
    }

    public int[] hostOutItem() {
        return hostOutItem;
    }

    public int[] hostOutAmount() {
        return hostOutAmount;
    }

    public int hostOutKinds() {
        return hostOutKinds;
    }

    public long hostEnergyInStored() {
        return hostEnergyInStored;
    }

    public long hostEnergyInCapacity() {
        return hostEnergyInCapacity;
    }

    public long hostEnergyOutStored() {
        return hostEnergyOutStored;
    }

    public long hostEnergyOutCapacity() {
        return hostEnergyOutCapacity;
    }

    public void refreshHostRuntimeSnapshot() {
        tryRefreshHostRuntimeSnapshot();
    }

    private boolean tryRefreshHostRuntimeSnapshot() {
        if (isRemote()) {
            return false;
        }
        snapRefreshCalls++;
        boolean failed = false;
        Throwable failure = null;
        try {
            refreshHostRuntimeSnapshot$body();
        } catch (Throwable t) {
            failed = true;
            failure = t;
            if (!snapErrorLogged) {
                snapErrorLogged = true;
                LOGGER.warn("[SHANHAI-HOSTSNAP] 第 {} 次快照读取失败；保留上一份有效快照（本讯息只记一次）",
                        snapRefreshCalls, t);
            }
        }
        snapLogCount++;

        if (snapLogCount <= 3 || snapLogCount % 40 == 0) {
            LOGGER.info("[SHANHAI-HOSTSNAP] seq={} refresh#{} progress#{} tick#{} formed={} modules={}"
                            + " (installed={}) energyIn={} EU/t energyOut={} EU/t failed={}{}",
                    hostSnapSeq, snapRefreshCalls, snapProgressPushes, snapTickCalls, isFormed(),
                    getFormedModuleCount(), hostInstalledModules,
                    hostTotalEuUsedPerTick, hostTotalEuGenPerTick, failed,
                    failed ? (" err=" + (failure == null ? "?" : failure.getClass().getSimpleName())) : "");
        }
        return !failed;
    }

    private void refreshHostRuntimeSnapshot$body() {
        final PrimordialOmegaEngineModuleBase[] modules = snapshotModules();
        refreshModuleMask(modules);
        refreshBlackHoleMechanics(modules);

        final byte[] pct = sentinelBytes(SNAP_SLOTS);
        final byte[] reason = sentinelBytes(SNAP_SLOTS);
        final long[] eu = sentinelLongs(SNAP_SLOTS);
        final long[] par = sentinelLongs(SNAP_SLOTS);
        final int[] thr = sentinelInts(SNAP_SLOTS);
        final int[] rem = sentinelInts(SNAP_SLOTS);
        final int[] outCount = sentinelInts(SNAP_SLOTS);
        final int[] outItem = sentinelInts(SNAP_SLOTS * OUT_PER_MODULE);
        final int[] outAmount = sentinelInts(SNAP_SLOTS * OUT_PER_MODULE);

        long outEntries = 0L;
        final java.util.LinkedHashMap<Integer, Integer> hostOut = new java.util.LinkedHashMap<>();
        final java.util.HashSet<Integer> kinds = new java.util.HashSet<>();

        for (int i = 0; i < modules.length; i++) {
            if (modules[i] == null) continue;
            final ModuleReading reading = readModule(modules[i]);
            applyReading(i, reading, pct, eu, par, thr, rem, outCount, outItem, outAmount);
            reason[i] = reasonOf(modules[i]);
        }

        // 山海：摘要包含主機與跨維度接管模組；兩條可見輸出不應截斷總數。
        outEntries = collectSnapshotOutputs(getRecipeLogic(), hostOut, kinds);
        List<BigInteger> moduleEuRates = new ArrayList<>();
        for (var candidate : getModuleSet()) {
            if (!(candidate instanceof PrimordialOmegaEngineModuleBase module)
                    || module.getHost() != this || !module.isFormed() || module.isRemoteEngineSuspended()
                    || !snapshotChunkLoaded(module.getLevel(), module.getPos(), Level::hasChunkAt)) continue;
            moduleEuRates.add(snapshotModuleSignedEu(module));
            try {
                outEntries = saturatedAdd(outEntries, collectSnapshotOutputs(module.getRecipeLogic(), hostOut, kinds));
            } catch (RuntimeException ignored) {
                // 山海：單台模組輸出暫不可讀，不應阻止未知耗能 (-1) 的權威快照下發。
            }
        }
        long moduleEuTotal = snapshotModuleEuTotal(moduleEuRates.toArray(BigInteger[]::new));

        int hostPct = -1;
        int hostRemain = -1;
        int hostParallel = -1;
        long hostEu = -1L;
        try {
            final com.gregtechceu.gtceu.api.machine.trait.RecipeLogic logic = getRecipeLogic();
            if (logic != null) {

                final int[] pr = progressOf(logic.getProgress(), logic.getMaxProgress(), logic.isWorking());
                hostPct = pr[0];
                hostRemain = pr[1];
                final GTRecipe last = logic.getLastRecipe();
                if (last != null) {
                    hostEu = logic.isWorking() ? snapshotLong(snapshotSignedEuPerTick(last).max(BigInteger.ZERO)) : 0L;
                    if (last.data.contains("sh_guixu_parallel_budget")) {
                        hostParallel = Ints.saturatedCast(last.data.getLong("sh_guixu_parallel_budget"));
                    }
                } else {
                    hostEu = logic.isWorking() ? -1L : 0L;
                }
            }
        } catch (Throwable ignored) {
            hostPct = -1;
            hostRemain = -1;
            hostEu = -1L;
        }

        final BigInteger rateInPer20 = sumEnergyRatePer20(IO.IN, true);
        final BigInteger rateOutPer20 = sumEnergyRatePer20(IO.OUT, false);
        powerInRing[1] = powerInRing[0];
        powerInRing[0] = rateInPer20;
        powerOutRing[1] = powerOutRing[0];
        powerOutRing[0] = rateOutPer20;
        if (powerRingFill < 2) {
            powerRingFill++;
        }
        final long euUsedPower = averagePerTick(powerInRing, powerRingFill);
        final long euGenPower = averagePerTick(powerOutRing, powerRingFill);

        final BigInteger[] in = energyTotals(IO.IN);
        final BigInteger[] out = energyTotals(IO.OUT);
        final EnergyDisplay displayIn = captureEnergyDisplay(IO.IN);
        final EnergyDisplay displayOut = captureEnergyDisplay(IO.OUT);
        final byte[] generationBig = displayBytes(actualGenerationPerTick());
        final byte[] inputStoredBig = displayBytes(displayIn.stored());
        final byte[] inputCapacityBig = displayBytes(displayIn.capacity());
        final byte[] outputStoredBig = displayBytes(displayOut.stored());
        final byte[] outputCapacityBig = displayBytes(displayOut.capacity());
        final int displayFlags = displayIn.flags() | displayOut.flags() << 4;

        final int[] hostOutIds = sentinelInts(HOST_OUT_MAX);
        final int[] hostOutAmounts = sentinelInts(HOST_OUT_MAX);
        int hostIdx = 0;
        for (java.util.Map.Entry<Integer, Integer> e : hostOut.entrySet()) {
            if (hostIdx >= HOST_OUT_MAX) {
                break;
            }
            hostOutIds[hostIdx] = e.getKey();
            hostOutAmounts[hostIdx] = e.getValue();
            hostIdx++;
        }

        final int installedNow = hostModuleCountAuthoritative();
        final int kindsNow = kinds.size();
        final int production = getRecipeOutputMultiplier();
        var threadMonitor = ((GuixuVisionCoreRecipeLogic) getRecipeLogic()).getRecipeThreadMonitor();
        int mounts = 0;
        for (int i = 0; i < EXTRA_MOUNT_SLOT_COUNT; i++) {
            if (!getExtraMountStack(i).isEmpty()) mounts++;
        }
        final long[] monitorWork = {threadMonitor.getInt("running"), threadMonitor.getInt("waiting"),
                threadMonitor.getInt("executionBatches"), threadMonitor.getLong("runningParallel"),
                threadMonitor.getLong("completedBatches"), mounts};
        final String monitorRecipe = threadMonitor.getString("recipe");
        final GuixuArStatus captured = captureArStatus(modules);
        final long[] arStatus = captured.toWire();
        final int audioState = getLevel() == null ? -1
                : GuixuEngineeringTelemetry.sampleJournal(this, getLevel().getGameTime(), captured);
        final boolean changed =
                installedNow != hostInstalledModules
                        || audioState != engineeringAudioState
                        || !java.util.Arrays.equals(arStatus, hostArStatus)
                        || !java.util.Arrays.equals(monitorWork, hostMonitorWork)
                        || !monitorRecipe.equals(hostMonitorRecipe)
                        || production != hostProductionMultiplier
                        || hostParallel != hostRecipeParallel
                        || hostPct != hostRecipeProgressPct
                        || hostRemain != hostRecipeRemainSec
                        || hostEu != hostEuPerTick
                        || kindsNow != hostOutKinds
                        || outEntries != hostTotalOutputCount
                        || euUsedPower != hostTotalEuUsedPerTick
                        || euGenPower != hostTotalEuGenPerTick
                        || moduleEuTotal != hostModuleEuPerTick
                        || snapshotLong(in[0]) != hostEnergyInStored || snapshotLong(in[1]) != hostEnergyInCapacity
                        || snapshotLong(out[0]) != hostEnergyOutStored || snapshotLong(out[1]) != hostEnergyOutCapacity
                        || !java.util.Arrays.equals(generationBig, hostGenerationBig)
                        || !java.util.Arrays.equals(inputStoredBig, hostInputStoredBig)
                        || !java.util.Arrays.equals(inputCapacityBig, hostInputCapacityBig)
                        || !java.util.Arrays.equals(outputStoredBig, hostOutputStoredBig)
                        || !java.util.Arrays.equals(outputCapacityBig, hostOutputCapacityBig)
                        || displayFlags != hostEnergyDisplayFlags
                        || !java.util.Arrays.equals(pct, hostModProgressPct)
                        || !java.util.Arrays.equals(reason, hostModReason)
                        || !java.util.Arrays.equals(eu, hostModEuPerTick)
                        || !java.util.Arrays.equals(par, hostModParallel)
                        || !java.util.Arrays.equals(thr, hostModThreads)
                        || !java.util.Arrays.equals(rem, hostModRemainSec)
                        || !java.util.Arrays.equals(outCount, hostModOutCount)
                        || !java.util.Arrays.equals(outItem, hostModOutItem)
                        || !java.util.Arrays.equals(outAmount, hostModOutAmount)
                        || !java.util.Arrays.equals(hostOutIds, hostOutItem)
                        || !java.util.Arrays.equals(hostOutAmounts, hostOutAmount);
        if (!changed) {
            return;
        }

        hostInstalledModules = installedNow;
        engineeringAudioState = audioState;
        hostArStatus = arStatus;
        hostMonitorWork = monitorWork;
        hostMonitorRecipe = monitorRecipe;
        hostMonitorUpdatedTick = getLevel().getGameTime();
        hostProductionMultiplier = production;
        hostRecipeProgressPct = hostPct;
        hostRecipeRemainSec = hostRemain;
        hostEuPerTick = hostEu;

        hostRecipeParallel = hostParallel;
        hostRecipeThreads = -1;
        hostOutKinds = kindsNow;
        hostTotalOutputKinds = kindsNow;
        hostTotalOutputCount = outEntries;
        hostTotalEuUsedPerTick = euUsedPower;
        hostTotalEuGenPerTick = euGenPower;
        hostModuleEuPerTick = moduleEuTotal;
        hostEnergyInStored = snapshotLong(in[0]);
        hostEnergyInCapacity = snapshotLong(in[1]);
        hostEnergyOutStored = snapshotLong(out[0]);
        hostEnergyOutCapacity = snapshotLong(out[1]);
        hostGenerationBig = generationBig;
        hostInputStoredBig = inputStoredBig;
        hostInputCapacityBig = inputCapacityBig;
        hostOutputStoredBig = outputStoredBig;
        hostOutputCapacityBig = outputCapacityBig;
        hostEnergyDisplayFlags = displayFlags;
        hostModProgressPct = pct;
        hostModReason = reason;
        hostModEuPerTick = eu;
        hostModParallel = par;
        hostModThreads = thr;
        hostModRemainSec = rem;
        hostModOutCount = outCount;
        hostModOutItem = outItem;
        hostModOutAmount = outAmount;
        hostOutItem = hostOutIds;
        hostOutAmount = hostOutAmounts;
        hostSnapSeq++;
    }

    private GuixuArStatus captureArStatus(PrimordialOmegaEngineModuleBase[] modules) {
        int local = 0, remote = 0, echo = 0;
        for (int slot = 0; slot < modules.length; slot++) {
            if (modules[slot] == null) continue;
            if (slot < GuixuHostGeometry.SLOT_COUNT) local++;
            else if (slot < GuixuHostGeometry.SLOT_COUNT + LINKED_ENGINE_MODULE_SLOTS) remote++;
            else echo++;
        }
        GuixuPenroseContainmentModule field = getEffectiveContainment();
        return GuixuArStatus.capture(operationStateId, activeModuleCount, getRecipeLogic().isWorkingEnabled(),
                getContainmentLockSeconds(), field == null ? null : field.field(),
                GuixuEngineeringTelemetry.engineLinkSnapshot(this),
                hasNyarlathotepLink() ? (nyarlathotepLinkReady ? 2 : 1) : 0, local, remote, echo);
    }

    private BigInteger sumEnergyRatePer20(IO io, boolean input) {
        try {
            List<IEnergyContainer> containers = getGuixuEnergyContainers(io);
            if (containers.isEmpty()) return BigInteger.valueOf(-1L);
            BigInteger sum = BigInteger.ZERO;
            for (IEnergyContainer container : containers) {
                long value = snapshotEnergyRatePer20(container, input);
                if (value < 0L) return BigInteger.valueOf(-1L);
                sum = sum.add(BigInteger.valueOf(value));
            }
            return sum;
        } catch (RuntimeException ignored) {
            return BigInteger.valueOf(-1L);
        }
    }

    /** 山海：耗能是從輸入倉取走；發電是存入輸出倉，與外部充電／外送相反。 */
    static long snapshotEnergyRatePer20(IEnergyContainer container, boolean consumption) {
        return consumption ? container.getOutputPerSec() : container.getInputPerSec();
    }

    static <L> boolean snapshotChunkLoaded(L moduleLevel, BlockPos pos,
            java.util.function.BiPredicate<L, BlockPos> loaded) {
        return moduleLevel != null && loaded.test(moduleLevel, pos);
    }

    /** 正耗能、負發電；任何有效模組讀數未知則整體未知，空集合是真實零值。 */
    static long snapshotModuleEuTotal(BigInteger[] signedRates) {
        BigInteger sum = BigInteger.ZERO;
        for (BigInteger rate : signedRates) {
            if (rate == null) return -1L;
            sum = sum.add(rate.max(BigInteger.ZERO));
        }
        return snapshotLong(sum);
    }

    private static BigInteger snapshotModuleSignedEu(PrimordialOmegaEngineModuleBase module) {
        try {
            RecipeLogic logic = module.getRecipeLogic();
            if (logic == null) return null;
            if (!logic.isWorking()) return BigInteger.ZERO;
            GTRecipe recipe = logic.getLastRecipe();
            if (recipe == null) return null;
            if (recipe instanceof IWirelessGTRecipe wireless && wireless.getWirelessEuTickInputs() == null) return null;
            return snapshotSignedEuPerTick(recipe);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    static long averagePerTick(long[] ring, int fill) {
        BigInteger[] samples = new BigInteger[ring.length];
        for (int i = 0; i < ring.length; i++) samples[i] = BigInteger.valueOf(ring[i]);
        return averagePerTick(samples, fill);
    }

    static long averagePerTick(BigInteger[] ring, int fill) {
        if (fill <= 0 || fill > ring.length) return -1L;
        BigInteger sum = BigInteger.ZERO;
        for (int i = 0; i < fill; i++) {
            if (ring[i] == null || ring[i].signum() < 0) return -1L;
            sum = sum.add(ring[i]);
        }
        return snapshotLong(sum.divide(BigInteger.valueOf((long) fill * POWER_WINDOW_TICKS)));
    }

    static final class ModuleReading {

        int progressPct = -1;
        long euPerTick = -1L;
        long genPerTick = -1L;
        long parallel = -1L;
        int threads = -1;
        int remainSec = -1;
        final int[] outItem = sentinelInts(OUT_PER_MODULE);
        final int[] outAmount = sentinelInts(OUT_PER_MODULE);

        ModuleReading noOutputs() {
            for (int k = 0; k < OUT_PER_MODULE; k++) {
                outItem[k] = -1;
                outAmount[k] = -1;
            }
            return this;
        }
    }

    static void applyReading(int slot, ModuleReading r,
                             byte[] pct, long[] eu, long[] par, int[] thr, int[] rem,
                             int[] outCount, int[] outItem, int[] outAmount) {
        if (slot < 0 || slot >= SNAP_SLOTS) {
            return;
        }
        final boolean known = r != null;
        pct[slot] = (byte) (known ? clampPct(r.progressPct) : -1);
        eu[slot] = known ? r.euPerTick : -1L;
        par[slot] = known ? r.parallel : -1;
        thr[slot] = known ? r.threads : -1;
        rem[slot] = known ? r.remainSec : -1;
        int count = 0;
        for (int k = 0; k < OUT_PER_MODULE; k++) {
            final int idx = slot * OUT_PER_MODULE + k;
            final int id = known ? r.outItem[k] : -1;
            final int amount = known ? r.outAmount[k] : -1;
            final boolean valid = id >= 0 && amount > 0;
            outItem[idx] = valid ? id : -1;
            outAmount[idx] = valid ? amount : -1;
            if (valid) {
                count++;
            }
        }
        outCount[slot] = known ? count : -1;
    }

    static int clampPct(int pct) {
        if (pct < 0) {
            return -1;
        }
        return Math.min(100, pct);
    }

    static ModuleReading readModule(PrimordialOmegaEngineModuleBase module) {
        final ModuleReading r = new ModuleReading();
        try {
            final com.gregtechceu.gtceu.api.machine.trait.RecipeLogic logic = module.getRecipeLogic();
            if (logic == null) {
                return r;
            }
            final boolean working = logic.isWorking();

            final int[] pr = progressOf(logic.getProgress(), logic.getMaxProgress(), working);
            r.progressPct = pr[0];                    // −1 = 未知；0..100 = 真读数
            r.remainSec = pr[1];
            final GTRecipe last = logic.getLastRecipe();
            r.parallel = module.getAvailableRecipeParallel();
            r.threads = Ints.saturatedCast(module.getRecipeLogicThreadMultiplier());
            if (last != null) {

                BigInteger rate = working ? snapshotSignedEuPerTick(last) : BigInteger.ZERO;
                r.euPerTick = snapshotLong(rate);
                r.genPerTick = snapshotLong(rate.negate());
                final java.util.List<ItemStack> outs =
                        com.gregtechceu.gtceu.api.recipe.RecipeHelper.getOutputItems(last);
                if (outs != null) {
                    int k = 0;
                    for (ItemStack stack : outs) {
                        if (k >= OUT_PER_MODULE) {
                            break;
                        }
                        if (stack == null || stack.isEmpty()) {
                            continue;
                        }
                        final int id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getId(
                                stack.getItem());
                        if (id < 0) {
                            continue;
                        }
                        r.outItem[k] = id;
                        r.outAmount[k] = stack.getCount();
                        k++;
                    }
                }
            } else {

                r.euPerTick = working ? -1L : 0L;
                r.genPerTick = working ? -1L : 0L;
            }
        } catch (Throwable ignored) {
            // 山海：輸出摘要不可讀時，保留已讀到的並行、進度和耗能。
            return r;
        }
        return r;
    }

    private void ensureSnapshotTick() {
        if (isRemote() || snapTick != null || !(getLevel() instanceof ServerLevel)) {
            return;
        }
        snapTick = subscribeServerTick(this::shanhai$snapshotTick);
        if (snapTick == null) {

            LOGGER.warn("[SHANHAI-HOSTSNAP] subscribeServerTick returned null @{} —— 快照不会跑",
                    getPos());
        }
    }

    private void shanhai$snapshotTick() {
        if (isRemote()) {
            return;
        }
        snapTickCalls++;

        // The complete sample already reads/publishes local progress. Do not resolve those
        // positions twice in its tick. If it fails, still try to advance the progress-only view.
        if (getOffsetTimer() % SNAPSHOT_INTERVAL_TICKS != 0L || !tryRefreshHostRuntimeSnapshot()) refreshProgressTick();
    }

    private static final int[] PROGRESS_UNKNOWN = {-1, -1};

    private static final int[] PROGRESS_ZERO = {0, 0};

    static int[] progressOf(int progress, int maxProgress, boolean working) {
        if (maxProgress > 0) {
            final int pct = (int) Math.max(0L, Math.min(100L, (long) progress * 100L / maxProgress));
            return new int[]{pct, (int) Math.max(0L, ((long) maxProgress - progress + 19L) / 20L)};
        }

        return working ? PROGRESS_UNKNOWN : PROGRESS_ZERO;
    }

    private void refreshProgressTick() {
        final Level level = getLevel();
        if (level == null) {
            return;
        }
        boolean changed = false;

        try {
            final com.gregtechceu.gtceu.api.machine.trait.RecipeLogic logic = getRecipeLogic();
            if (logic != null) {
                final int[] pr = progressOf(logic.getProgress(), logic.getMaxProgress(), logic.isWorking());
                if (pr[0] != hostRecipeProgressPct) {
                    hostRecipeProgressPct = pr[0];
                    changed = true;
                }
                if (pr[1] != hostRecipeRemainSec) {
                    hostRecipeRemainSec = pr[1];
                    changed = true;
                }
            }
        } catch (Throwable ignored) {

        }

        final long mask = hostModuleMask & LOCAL_MODULE_MASK;
        if (mask != 0L) {
            final BlockPos[] positions = localModulePositions();
            byte[] pct = null;                       // 懒复制：真变了才换新数组
            int[] rem = null;
            for (long remaining = mask; remaining != 0L; remaining &= remaining - 1L) {
                int i = Long.numberOfTrailingZeros(remaining);
                final int[] pr = slotProgressAt(level, positions[i]);
                final int p = clampPct(pr[0]);        // -1 保持 -1；0..100 原样
                if (p == hostModProgressPct[i] && pr[1] == hostModRemainSec[i]) {
                    continue;
                }
                if (pct == null) {
                    pct = hostModProgressPct.clone();
                    rem = hostModRemainSec.clone();
                }
                pct[i] = (byte) p;
                rem[i] = pr[1];
                changed = true;
            }
            if (pct != null && rem != null) {
                hostModProgressPct = pct;
                hostModRemainSec = rem;
            }
        }

        if (!changed) {
            return;                                  // 空转：一个字节都不发
        }
        hostSnapSeq++;
        snapProgressPushes++;
    }

    private int[] slotProgressAt(Level level, BlockPos pos) {
        try {
            final var module = snapshotModuleAt(level, pos);
            if (module != null) return moduleProgressOf(module);
        } catch (Throwable ignored) {

        }
        return PROGRESS_UNKNOWN;
    }

    static int[] moduleProgressOf(PrimordialOmegaEngineModuleBase module) {
        try {
            final com.gregtechceu.gtceu.api.machine.trait.RecipeLogic logic = module.getRecipeLogic();
            if (logic == null) {
                return PROGRESS_UNKNOWN;
            }
            return progressOf(logic.getProgress(), logic.getMaxProgress(), logic.isWorking());
        } catch (Throwable t) {
            return PROGRESS_UNKNOWN;                 // 读不到 ⇒ --，绝不写 0
        }
    }



    private static int clampInt(int value, int min, int max) {
        return value < min ? min : (value > max ? max : value);
    }

    public String hostFxParamsLine() {
        return "fx=" + hostFxEnabled
                + " 环=" + hostRingDegPerSec + "°/s"
                + " 上舰=+" + hostShipUpDegPerSec + "°/s"
                + " 下舰=−" + hostShipDownDegPerSec + "°/s"
                + " 洞半径=" + String.format(Locale.ROOT, "%.1f", getHostBlackHoleRadiusBlocks())
                + "格(" + hostBlackHoleRadiusTenths + "×0.1)"
                + " 透镜=" + (hostLensEnabled ? "开" : "关")
                + " 外层星辰=" + (hostOuterStarsEnabled ? "开" : "关")
                + " 外层星云=" + (hostNebulaEnabled ? "开" : "关");
    }


    /** 山海：快照不載入區塊，也不讀已失效結構上的舊模組。 */
    private PrimordialOmegaEngineModuleBase snapshotModuleAt(Level level, BlockPos pos) {
        if (!isFormed() || level == null || !level.hasChunkAt(pos)) return null;
        MetaMachine machine = MetaMachine.getMachine(level, pos);
        return machine instanceof PrimordialOmegaEngineModuleBase module
                && module.isFormed() && module.getHost() == this && !module.isRemoteEngineSuspended()
                && getModuleSet().contains(module) ? module : null;
    }

    /** 山海：0..23 本機，24..39 鏈接引擎，40 奈亞；只讀已載入區塊。 */
    private PrimordialOmegaEngineModuleBase[] snapshotModules() {
        var modules = new PrimordialOmegaEngineModuleBase[SNAP_SLOTS];
        Level level = getLevel();
        if (isRemote() || !isFormed() || level == null) return modules;
        BlockPos[] own = localModulePositions();
        for (int i = 0; i < own.length; i++) {
            modules[i] = snapshotModuleAt(level, own[i]);
        }
        var tentacle = GuixuNyarlathotepLink.resolveTarget(this);
        if (tentacle != null && getModuleSet().contains(tentacle)) modules[SNAP_SLOTS - 1] = tentacle;
        if (!engineLinkReady || !hasEngineLink()) return modules;
        var resolved = resolveLinkedEngine(level);
        if (resolved.state() != GuixuEngineLink.State.READY) return modules;
        var engine = resolved.engine();
        BlockPos[] remote = engine.getModuleScanPositions();
        for (int i = 0; i < Math.min(remote.length, LINKED_ENGINE_MODULE_SLOTS); i++) {
            modules[GuixuHostGeometry.SLOT_COUNT + i] = snapshotModuleAt(engine.getLevel(), remote[i]);
        }
        return modules;
    }

    /** 顯示約定：正耗能、負發電；無線封裝的原生符號恰好相反。 */
    static BigInteger snapshotSignedEuPerTick(com.gregtechceu.gtceu.api.recipe.GTRecipe recipe) {
        if (recipe instanceof IWirelessGTRecipe wireless) {
            BigInteger nativeEu = wireless.getWirelessEuTickInputs();
            if (nativeEu != null) return nativeEu.negate();
        }
        return BigInteger.valueOf(RecipeHelper.getInputEUt(recipe))
                .subtract(BigInteger.valueOf(RecipeHelper.getOutputEUt(recipe)));
    }

    /** 僅顯示飽和；能源規劃與扣電仍使用原本 BigInteger 路徑。 */
    static long snapshotLong(BigInteger value) {
        return value.max(BigInteger.ZERO).min(BigInteger.valueOf(Long.MAX_VALUE)).longValue();
    }

    private static long saturatedAdd(long left, long right) {
        return left > Long.MAX_VALUE - right ? Long.MAX_VALUE : left + right;
    }

    private static long collectSnapshotOutputs(RecipeLogic logic,
            java.util.LinkedHashMap<Integer, Integer> outputs, java.util.Set<Integer> kinds) {
        if (logic == null || !logic.isWorking() || logic.getLastRecipe() == null) return 0L;
        long count = 0L;
        for (ItemStack stack : RecipeHelper.getOutputItems(logic.getLastRecipe())) {
            if (stack == null || stack.isEmpty()) continue;
            int id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getId(stack.getItem());
            if (id < 0) continue;
            kinds.add(id);
            count = saturatedAdd(count, stack.getCount());
            outputs.merge(id, stack.getCount(), (left, right) -> Ints.saturatedCast((long) left + right));
        }
        return count;
    }

    @DescSynced
    private int operationStateId;
    @DescSynced
    private int activeModuleCount;
    private GuixuEnergyHandler guixuEnergy;
    private final GuixuVisualState visualState = new GuixuVisualState();

    /**
     * 歸墟超維度鏈接：被接管的原始終焉引擎所在的維度（空字串 = 未綁定）與座標（{@code BlockPos.asLong()}）。
     * 只落盤不同步：接管只發生在服務端。
     */
    @Persisted
    private String linkedEngineDim = "";
    @Persisted
    private long linkedEnginePos;
    @Persisted
    private String linkedEngineInstance = "";
    /** 上一輪調和時鏈接是否有效（只用於顯示與模組位上限，不落盤）。 */
    @DescSynced
    private boolean engineLinkReady;
    private boolean engineModulesClaimed;
    private TickableSubscription engineLinkSubs;

    /** 山海：奈亞專用一對一連結，與原始終焉引擎連結各自獨立。 */
    @Persisted @DescSynced
    private String linkedNyarlathotepDim = "";
    @Persisted @DescSynced
    private long linkedNyarlathotepPos;
    @Persisted
    private String linkedNyarlathotepInstance = "";
    @DescSynced
    private boolean nyarlathotepLinkReady;
    private boolean nyarlathotepLinkLoaded;
    private TickableSubscription nyarlathotepLinkSubs;

    /** 遏制場坍縮後的鎖定時長：60 秒。 */
    public static final int CONTAINMENT_LOCK_TICKS = 1200;

    /** 坍縮鎖定剩餘 tick。落盤在主機上，拆掉遏制場也清不掉。 */
    @Persisted
    private int containmentLockTicks;
    /** 上一秒生效且處於失穩的遏制場（用來判定「失穩期間消失／被換掉」），不落盤。 */
    private GuixuPenroseContainmentModule containmentLastUnstable;
    private TickableSubscription containmentSubs;
    private long containmentCacheTick = Long.MIN_VALUE;
    private GuixuPenroseContainmentModule containmentCacheModule;
    private GuixuContainmentBonus containmentCache = GuixuContainmentBonus.NONE;

    @Persisted @DescSynced
    private int matrixPressure = GuixuEventHorizonMatrix.OFFLINE;
    @Persisted
    private long matrixSource;
    @Persisted
    private String matrixSourceId = "";
    @Persisted
    private long matrixCenter;
    @Persisted @DescSynced
    private long matrixSpacetime;
    private boolean matrixDetonationQueued;
    private TickableSubscription matrixWatch;
    private GuixuAnnihilation matrixFootprint = new GuixuAnnihilation();
    private static final String MATRIX_FOOTPRINT_KEY = "ShanhaiMatrixFootprint";

    @Override
    public GuixuEnergyHandler getWirelessNetworkEnergyHandler() {
        if (guixuEnergy == null) guixuEnergy = new GuixuEnergyHandler(this);
        return guixuEnergy;
    }

    public GuixuOperationState getOperationState() { return GuixuOperationState.fromId(operationStateId); }
    public int getActiveModuleCount() { return activeModuleCount; }
    public GuixuVisualState.Profile getVisualProfile(double seconds) {
        return visualState.advance(getOperationState(), seconds);
    }

    public float updateAccretionHeat(double seconds, float feed) {
        return visualState.advanceAccretionHeat(seconds, feed);
    }

    public float getAccretionHeat() {
        return visualState.accretionHeat();
    }

    /** 山海：三類配方全開；批次規劃器分隔耗電與發電方向後輪轉。 */
    @Override
    public GTRecipeType[] getSelectedRecipeTypes() {
        return getAllSelectableRecipeTypes();
    }

    @Override
    public boolean hasSelectedRecipeTypes() {
        return getAllSelectableRecipeTypes().length > 0;
    }

    @Override
    public boolean isRecipeTypeSelected(GTRecipeType type) {
        GTRecipeType[] selected = getSelectedRecipeTypes();
        for (GTRecipeType candidate : selected) if (candidate == type) return true;
        return false;
    }

    @Override
    public void setRecipeTypeSelected(GTRecipeType type, boolean selected) {
        // 山海：三類配方均參與輪轉，保留舊選擇存檔供回退使用。
    }

    @Override
    public void selectAllRecipeTypes() { }

    @Override
    public void onLoad() {
        super.onLoad();
        if (isRemote()) com.dishanhai.gt_shanhai.client.gui.guixu.GuixuWorldAudio.track(this);
        if (matrixPressure == GuixuEventHorizonMatrix.FAILURE) queueMatrixDetonation();
        else if (!isRemote() && isMatrixArmed()) subscribeMatrix();
        nyarlathotepLinkLoaded = true;
        subscribeNyarlathotepLink();
        ensureSnapshotTick();
    }

    @Override
    public void attachSideTabs(TabsWidget tabs) {
        tabs.setMainTab(this);
        attachCleanSideTabs(tabs);
    }

    @Override
    public com.lowdragmc.lowdraglib.gui.modular.ModularUI createUI(net.minecraft.world.entity.player.Player player) {
        return com.dishanhai.gt_shanhai.client.gui.guixu.GuixuWorkbench.create(this, player);
    }

    @Override
    public Widget createMainPage(FancyMachineUIWidget widget) {
        if (widget instanceof com.dishanhai.gt_shanhai.client.gui.guixu.GuixuWorkbench workbench) {
            return workbench.overview(this, matterSlotStorage(), levelOverrideSlot.storage, extraMountSlots.storage);
        }
        return super.createMainPage(widget);
    }

    @Override
    protected void attachCleanSideTabs(TabsWidget tabs) {
        super.attachCleanSideTabs(tabs);
        tabs.attachSubTab(new IFancyUIProvider() {
            @Override public Component getTitle() {
                return com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuArchiveReadouts.text("workbench.machine");
            }
            @Override public IGuiTexture getTabIcon() { return new ItemStackTexture(Items.COMPARATOR); }
            @Override public Widget createMainPage(FancyMachineUIWidget widget) {
                Widget nativePage = GuixuVisionCoreMachine.super.createMainPage(widget);
                return widget instanceof com.dishanhai.gt_shanhai.client.gui.guixu.GuixuWorkbench workbench
                        ? workbench.machineControls(nativePage) : nativePage;
            }
            @Override public void attachConfigurators(com.gregtechceu.gtceu.api.gui.fancy.ConfiguratorPanel panel) {
                GuixuVisionCoreMachine.this.attachConfigurators(panel);
            }
            @Override public void attachTooltips(com.gregtechceu.gtceu.api.gui.fancy.TooltipsPanel panel) {
                GuixuVisionCoreMachine.this.attachTooltips(panel);
            }
        });
        tabs.attachSubTab(GuixuControlPanels.modules(this));
        tabs.attachSubTab(new ExtraMountPageProvider());
    }

    /** 只觀察有效回連且區塊已載入的模組，始終渲染開關不參與工作判定。 */
    public void refreshOperationState() {
        if (isRemote()) return;
        boolean working = isFormed() && getRecipeLogic().isWorking();
        boolean generating = working && isGenerating(getRecipeLogic());
        boolean blocked = isFormed() && isBlocked(getRecipeLogic());
        int active = 0;
        if (isFormed()) {
            for (var candidate : getModuleSet()) {
                // 被接管的模組可能在別的維度：區塊要問模組自己的世界，不是本機的
                if (!(candidate instanceof PrimordialOmegaEngineModuleBase module)
                        || module.getHost() != this || !module.isFormed() || module.isRemoteEngineSuspended()
                        || module.getLevel() == null || !module.getLevel().hasChunkAt(module.getPos())) continue;
                if (module.getRecipeLogic().isWorking()) {
                    active++;
                    working = true;
                    generating |= isGenerating(module.getRecipeLogic());
                }
                blocked |= isBlocked(module.getRecipeLogic());
            }
        }
        int next = GuixuOperationState.resolve(working, generating, blocked).ordinal();
        if (operationStateId != next || activeModuleCount != active) {
            boolean wasWorking = operationStateId == GuixuOperationState.PROCESSING.ordinal()
                    || operationStateId == GuixuOperationState.GENERATING.ordinal();
            operationStateId = next;
            activeModuleCount = active;
            notifyBlockUpdate();
            if (working && !wasWorking && !hostWhiteHole && getLevel() instanceof ServerLevel level) {
                CultureEvents.emitNearby(level, getPos(), 32, "guixu_operation", "black_hole",
                        java.util.Map.of("generating", generating, "active_modules", active));
            }
        }
    }

    static boolean isBlocked(RecipeLogic logic) {
        if (!logic.isWorkingEnabled()) return false;
        if (logic.isWaiting() || logic.isHasNotEnoughEnergy()) return true;
        if (logic instanceof IRecipeStatus statuses) {
            RecipeResult result = statuses.getWorkingStatus();
            if (result == null || result.isSuccess()) result = statuses.getRecipeStatus();
            return result != null && !result.isSuccess() && !result.equals(RecipeResult.FAIL_FIND);
        }
        return false;
    }

    static boolean isGenerating(RecipeLogic logic) {
        var recipe = logic.getLastRecipe();
        if (recipe instanceof IWirelessGTRecipe wireless) {
            BigInteger amount = wireless.getWirelessEuTickInputs();
            return GuixuEnergyTransfer.generatesEnergy(amount);
        }
        return recipe != null && RecipeHelper.getOutputEUt(recipe) > 0L;
    }

    /** 去重後的原生能量能力；不把輸入和輸出存量混合。 */
    public List<IEnergyContainer> getGuixuEnergyContainers(IO io) {
        List<IEnergyContainer> result = new ArrayList<>();
        var seen = Collections.newSetFromMap(new IdentityHashMap<IEnergyContainer, Boolean>());
        List<IRecipeHandler<?>> handlers = getCapabilitiesProxy().get(io, EURecipeCapability.CAP);
        if (handlers != null) {
            for (IRecipeHandler<?> handler : handlers) {
                if (handler instanceof IEnergyContainer energy && seen.add(energy)) result.add(energy);
            }
        }
        return result;
    }

    public GuixuHatchPower getGuixuHatchPower(IO io) {
        return GuixuHatchPower.read(getGuixuEnergyContainers(io), io == IO.IN);
    }

    /** 给客户端渲染器读的"服务端成型位"（{@code @DescSynced} 镜像）。 */
    public boolean isHostFormedSync() {
        return hostFormedSync;
    }

    /** 只在值真的变化时写 + 推同步。 */
    private void setHostFormedSync(boolean value) {
        if (hostFormedSync == value) {
            return;
        }
        hostFormedSync = value;
        if (!isRemote()) {
            notifyBlockUpdate();
        }
    }

    public GuixuVisionCoreMachine(IMachineBlockEntity holder, Object... args) {
        super(holder);
        // 覆写 onContentsChanged ⇒ "槽一变就重算并推同步"，不等任何 tick 订阅。
        // 客户端也会收到这个回调（GUI 槽的本地交互），所以必须挡住 isRemote() 那一侧。
        this.levelOverrideSlot = new NotifiableItemStackHandler(this, 1, IO.NONE, IO.NONE) {
            @Override
            public void onContentsChanged() {
                super.onContentsChanged();
                if (!isRemote()) {
                    refreshMatterLevelOverride();
                }
            }
        }.setFilter(PrimordialOmegaEngineModuleBase::isMatterModuleStack);
        this.extraMountSlots = new NotifiableItemStackHandler(this, EXTRA_MOUNT_SLOT_COUNT, IO.NONE, IO.NONE);
    }

    public ItemStack getExtraMountStack(int index) {
        return extraMountSlots == null || index < 0 || index >= EXTRA_MOUNT_SLOT_COUNT
                ? ItemStack.EMPTY : extraMountSlots.storage.getStackInSlot(index);
    }

    public List<ShanhaiHeatGate.SlotContent> getExtraMountContents() {
        boolean hit = cachedExtraMountStacks != null
                && cachedExtraMountStacks.length == EXTRA_MOUNT_SLOT_COUNT;
        for (int i = 0; hit && i < EXTRA_MOUNT_SLOT_COUNT; i++) {
            ItemStack current = getExtraMountStack(i);
            ItemStack old = cachedExtraMountStacks[i];
            hit = ItemStack.isSameItemSameTags(current, old) && current.getCount() == old.getCount();
        }
        if (hit) return cachedExtraMountContents;
        ItemStack[] snapshot = new ItemStack[EXTRA_MOUNT_SLOT_COUNT];
        List<ShanhaiHeatGate.SlotContent> contents = new ArrayList<>(EXTRA_MOUNT_SLOT_COUNT);
        for (int i = 0; i < EXTRA_MOUNT_SLOT_COUNT; i++) {
            ItemStack current = getExtraMountStack(i);
            snapshot[i] = current.copy();
            contents.add(ShanhaiHeatSources.slotContentOf(current));
        }
        cachedExtraMountStacks = snapshot;
        cachedExtraMountContents = List.copyOf(contents);
        return cachedExtraMountContents;
    }

    @Override
    public List<ShanhaiHeatGate.SlotContent> hostExtraMountContents() { return getExtraMountContents(); }

    @Override
    public boolean canProvideHostMounts() {
        Level world = getLevel();
        return isFormed() && !isInValid() && world != null && world.hasChunkAt(getPos());
    }

    private final class ExtraMountPageProvider implements IFancyUIProvider {
        @Override public Component getTitle() {
            return GuixuArchiveReadouts.text("workbench.mount.title");
        }
        @Override public IGuiTexture getTabIcon() { return new ItemStackTexture(Items.HOPPER); }
        @Override public Widget createMainPage(FancyMachineUIWidget widget) {
            if (widget instanceof com.dishanhai.gt_shanhai.client.gui.guixu.GuixuWorkbench) {
                return new com.dishanhai.gt_shanhai.client.gui.guixu.GuixuMountPage(
                        GuixuVisionCoreMachine.this, extraMountSlots.storage);
            }
            WidgetGroup page = new WidgetGroup(0, 0, 176, 104);
            page.setBackground(GuiTextures.BACKGROUND_INVERSE);
            page.addWidget(new LabelWidget(8, 8, "主机额外挂载槽"));
            for (int i = 0; i < EXTRA_MOUNT_SLOT_COUNT; i++) {
                SlotWidget slot = new SlotWidget(extraMountSlots.storage, i, 8 + i * 34, 30, true, true);
                slot.setBackground(SlotWidget.ITEM_SLOT_TEXTURE);
                slot.setHoverTooltips(Component.literal("主机额外挂载槽 " + (i + 1)),
                        Component.literal("供本机和全部已连接模块共用；可与模块自身挂载互补"),
                        Component.literal("维护仓／维度碎片放一个生效；线圈／恒星容器需放满64个"));
                page.addWidget(slot);
            }
            page.addWidget(new LabelWidget(8, 58, "条件源与模组自身挂载合并判定"));
            page.addWidget(new LabelWidget(8, 72, "热力源需单格放满64个，不跨格合计"));
            return page;
        }
    }

    /** 待機及暫停不沿用上一批次原因；運行以真實狀態為準。 */
    static byte classifyReason(boolean working, boolean waiting, String key) {
        if (working) return REASON_WORKING;
        if (!waiting) return REASON_NONE;
        if ("gtceu.recipe.fail.no.enough.eu.in".equals(key)) return REASON_NO_POWER;
        if ("gtceu.recipe.fail.Output".equals(key)) return REASON_OUTPUT_FULL;
        return REASON_BLOCKED;
    }

    static byte reasonOf(PrimordialOmegaEngineModuleBase module) {
        try {
            RecipeLogic logic = module.getRecipeLogic();
            if (logic == null || !logic.isWorkingEnabled()) return REASON_NONE;
            String key = null;
            if (logic.isWaiting() && logic instanceof IRecipeStatus statuses) {
                RecipeResult failure = statuses.getWorkingStatus();
                if (failure == null || failure.isSuccess()) failure = statuses.getRecipeStatus();
                if (failure != null && !failure.isSuccess() && failure.reason() != null
                        && failure.reason().getContents()
                        instanceof net.minecraft.network.chat.contents.TranslatableContents text) key = text.getKey();
            }
            byte reason = classifyReason(logic.isWorking(), logic.isWaiting(), key);
            if (reason == REASON_NONE && module.getModuleConditionError() != null
                    && !module.getModuleConditionError().isBlank()) return REASON_BLOCKED;
            return reason;
        } catch (RuntimeException ignored) {
            return REASON_NONE;
        }
    }

    // ------------------------------------------------------------------ 模块等级复写（门控 + 出口）

    /**
     * 门控：槽里<b>恰好 64 个同种物质模块</b> ⇒ 该模块的等级（1..17）；否则 0（未生效）。
     *
     * <p>槽只有 1 格、一个 {@code ItemStack} 按定义就是一种物品，且过滤器只放物质模块
     * ⇒ "单一物品类型"是<b>结构性保证</b>，这里只需判数量（与基类那个门控同一口径）。
     */
    public int matterLevelOverride() {
        if (levelOverrideSlot == null) {
            return 0;
        }
        final ItemStack stack = levelOverrideSlot.storage.getStackInSlot(0);
        return stack.getCount() == 64 ? PrimordialOmegaEngineModuleBase.getModuleLevelByStack(stack) : 0;
    }

    /** 重算门控并（仅在值变化时）推一次同步。 */
    private void refreshMatterLevelOverride() {
        final int now = matterLevelOverride();
        if (now == hostMatterLevelOverride) {
            return;
        }
        hostMatterLevelOverride = now;
        notifyBlockUpdate();
    }

    /**
     * <b>加载期自检</b>：本类的字段 holder 必须同时登记了本类两个新字段与父类的关键字段。
     *
     * <h2>为什么值得为它写一段代码</h2>
     * LDLib 的字段登记失败是<b>完全静默</b>的（编译通过、游戏不报错、字段永不落盘也永不同步）；
     * 唯一的现场症状是"玩家放满 64 个模块，关掉 GUI 再打开就回到空"。把这件事变成
     * <b>注册期抛异常 + 一行可 grep 的日志</b>，是唯一能在没有玩家操作的情况下抓住它的办法
     * （与 {@link GuixuHostGeometry#verify()} 同一条纪律）。
     *
     * @throws IllegalStateException 缺字段 / 注解没生效（说明 holder 的父链写错了，通常是"跳级"）
     */
    public static void assertFieldHolderComplete() {
        final java.util.Set<String> names = new java.util.HashSet<>();
        boolean overrideSlotPersisted = false;
        boolean overrideLevelSynced = false;
        boolean extraMountPersisted = false;
        boolean moduleReasonSynced = false;
        boolean arStatusSynced = false;
        for (final ManagedKey key : MANAGED_FIELD_HOLDER.getFields()) {
            names.add(key.getName());
            if ("levelOverrideSlot".equals(key.getName())) {
                overrideSlotPersisted = key.isPersist();
            }
            if ("hostMatterLevelOverride".equals(key.getName())) {
                overrideLevelSynced = key.isDestSync();
            }
            if ("extraMountSlots".equals(key.getName())) extraMountPersisted = key.isPersist();
            if ("hostModReason".equals(key.getName())) moduleReasonSynced = key.isDestSync();
            if ("hostArStatus".equals(key.getName())) arStatusSynced = key.isDestSync();
        }
        final java.util.List<String> problems = new java.util.ArrayList<>();
        for (final String required : new String[]{"levelOverrideSlot", "hostMatterLevelOverride", "extraMountSlots", "hostModReason",
                "hostFormedSync", "matterBonusSlot", "limitedDuration", "matterBonusLevel",
                "operationStateId", "activeModuleCount", "linkedEngineDim", "linkedEnginePos", "engineLinkReady",
                "linkedNyarlathotepDim", "linkedNyarlathotepPos", "nyarlathotepLinkReady",
                "containmentLockTicks", "matrixPressure", "matrixSource", "matrixSourceId", "matrixCenter", "matrixSpacetime",
                "blackHolePreviewStartTick", "kerrSpin", "kerrInnerOrbit", "kerrOuterOrbit", "kerrInnerRecovery",
                "kerrOuterRecovery", "containmentVisualStatus", "containmentVisualStability", "containmentVisualSource",
                "containmentCollapseTick",
                "hostFxEnabled", "hostRingDegPerSec", "hostShipUpDegPerSec",
                "hostShipDownDegPerSec", "hostBlackHoleRadiusTenths", "hostLensEnabled", "hostArMaskEnabled",
                "hostLegacyBlackHole", "hostWhiteHole", "hostWhiteHoleUnlocked", "hostOuterStarsEnabled", "hostNebulaEnabled",
                "hostModuleMask", "hostModMachineItems", "hostProductionMultiplier", "hostArStatus", "hostModProgressPct", "hostModEuPerTick", "hostModParallel", "hostModThreads",
                "engineeringAudioState", "hostMonitorWork", "hostMonitorRecipe", "hostMonitorUpdatedTick",
                "hostModRemainSec", "hostSnapSeq", "hostRecipeProgressPct", "hostRecipeRemainSec",
                "hostRecipeParallel", "hostRecipeThreads", "hostEuPerTick", "hostTotalOutputCount",
                "hostTotalOutputKinds", "hostTotalEuUsedPerTick", "hostTotalEuGenPerTick", "hostModuleEuPerTick", "hostInstalledModules",
                "hostModOutCount", "hostModOutItem", "hostModOutAmount", "hostOutItem", "hostOutAmount", "hostOutKinds",
                "hostEnergyInStored", "hostEnergyInCapacity", "hostEnergyOutStored", "hostEnergyOutCapacity",
                "hostGenerationBig", "hostInputStoredBig", "hostInputCapacityBig",
                "hostOutputStoredBig", "hostOutputCapacityBig", "hostEnergyDisplayFlags"}) {
            if (!names.contains(required)) {
                problems.add("缺字段 " + required);
            }
        }
        if (!overrideSlotPersisted) {
            problems.add("levelOverrideSlot 没有落盘（@Persisted 未登记）");
        }
        if (!overrideLevelSynced) {
            problems.add("hostMatterLevelOverride 没有同步（@DescSynced 未登记）");
        }
        if (!extraMountPersisted) problems.add("extraMountSlots 没有落盘");
        if (!moduleReasonSynced) problems.add("hostModReason 没有同步");
        if (!arStatusSynced) problems.add("hostArStatus 没有同步");
        if (!problems.isEmpty()) {
            throw new IllegalStateException("[SHANHAI-HOST] 字段 holder 自检失败：" + problems
                    + " —— 这会导致「编译通过、游戏不报错、字段永不落盘也永不同步」。"
                    + "最常见原因是 MANAGED_FIELD_HOLDER 的父 holder 写成了跳级"
                    + "（必须 PrimordialOmegaEngineMachine.managedFieldHolder()，不能直接用"
                    + " WorkableElectricMultiblockMachine.MANAGED_FIELD_HOLDER）。实际登记的字段 = " + names);
        }
        LOGGER.info("[SHANHAI-HOST] 字段 holder 自检通过：{} 个字段（含本类 levelOverrideSlot/hostMatterLevelOverride"
                + " 与父类 matterBonusSlot/limitedDuration/matterBonusLevel）", names.size());
    }

    /**
     * 覆写基类的「模块等级复写」出口：模块侧 {@code getHostMatterLevelOverride()} 读的就是这个值。
     *
     * <p>返回 0 = 没有复写 ⇒ 模块侧 {@code max(自己, 0) == 自己} ⇒ 与今天逐位一致。
     * 服务端每次读都按槽内<b>实况</b>重算（不存在"要等某个 tick 才生效"的延迟）；
     * 客户端读 {@code @DescSynced} 镜像。
     */
    @Override
    public int getHostMatterLevelOverride() {
        if (!isRemote()) {
            refreshMatterLevelOverride();
            return hostMatterLevelOverride;
        }
        return hostMatterLevelOverride;
    }

    /**
     * 把「模块等级复写」槽画进 GUI —— 位置在基类那个物质模块槽的<b>正下方</b>。
     *
     * <p>基类 {@link PrimordialOmegaEngineMachine#createUIWidget()} 把物质模块槽放在
     * {@code (width-30, height-68)}（= (160, 57)）；本槽放在 {@code (width-30, height-48)}（= (160, 77)），
     * 仍在滚动区 {@code (4,4,182,117)} 之内、不越界。
     *
     * <p>🔴 少了这个覆写，玩家在界面上<b>找不到</b>这个槽 ⇒ 复写永远是 0，
     * <b>而且不报任何错</b>（与基类那个槽同一个坑，见基类方法的 javadoc）。
     */
    @Override
    public Widget createUIWidget() {
        final Widget widget = super.createUIWidget();
        if (widget instanceof WidgetGroup group) {
            final var size = group.getSize();
            final SlotWidget overrideSlot = new SlotWidget(levelOverrideSlot.storage, 0,
                    size.width - 30, size.height - 48, true, true);
            overrideSlot.setBackground(SlotWidget.ITEM_SLOT_TEXTURE);
            overrideSlot.setHoverTooltips(
                    Component.literal("§5§l模块等级复写槽"),
                    Component.literal("§7只收「山海的神人私货」的 17 种物质模块"),
                    Component.literal("§7必须放满 §b64§7 个§b同一种§7模块才生效"),
                    Component.literal("§7生效后用它的等级复写本机 24 个模块的"),
                    Component.literal("§7物质模块等级（§f并行§7 ＋ §f配方等级需求§7）"),
                    Component.literal("§8模块自己装的等级更高时，以模块自己的为准"));
            group.addWidget(overrideSlot);
        }
        return widget;
    }

    @Override
    protected void syncRingVisibility(boolean hide) {
        // 本機由 HostFxHide 台帳維護；不能發送舊主機的藏環封包。
    }

    @Override
    public void onMachineRemoved() {
        if (isMatrixArmed()) failMatrix();
        super.onMachineRemoved();
        clearInventory(levelOverrideSlot.storage);
        clearInventory(extraMountSlots.storage);
    }

    @Override
    public com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialOmegaEngineRecipeLogic createRecipeLogic(Object... args) {
        return new GuixuVisionCoreRecipeLogic(this);
    }

    @Override
    public int getRecipeOutputMultiplier() {
        return Ints.saturatedCast((long) getMountedOutputMultiplier() * productionMultiplier());
    }

    public int getFormedModuleCount() {
        return (int) getModuleSet().stream().filter(module -> module.isFormed() && module.getHost() == this
                && (!(module instanceof PrimordialOmegaEngineModuleBase remote) || !remote.isRemoteEngineSuspended())).count();
    }

    @Override
    protected void attachCleanConfigurators(ConfiguratorPanel panel) {
        super.attachCleanConfigurators(panel);
        panel.attachConfigurators(new LimitedDurationConfigurator(this));
    }

    // ------------------------------------------------------------------ 24 个模块槽位

    /** 24 个槽位的世界坐标。外部调用方不应能修改内部缓存。 */
    @Override
    public BlockPos[] getModuleScanPositions() {
        return localModulePositions().clone();
    }

    private BlockPos[] localModulePositions() {
        BlockPos origin = getPos();
        Direction facing = getFrontFacing();
        LocalModuleSlots slots = localModuleSlots;
        if (slots == null || !slots.origin.equals(origin) || slots.facing != facing) {
            slots = new LocalModuleSlots(origin.immutable(), facing, GuixuHostGeometry.slotPositions(origin, facing));
            localModuleSlots = slots;
        }
        return slots.positions;
    }

    /** 本机 24 个模块位（基类常量 {@code MAX_MODULE_COUNT = 16} 是原始终焉引擎的）；超维度鏈接生效時再加引擎的 16 位。 */
    @Override
    public int getMaxModuleCount() {
        return GuixuHostGeometry.SLOT_COUNT + (engineLinkReady ? LINKED_ENGINE_MODULE_SLOTS : 0)
                + (nyarlathotepLinkReady ? 1 : 0);
    }

    public boolean hasNyarlathotepLink() { return !linkedNyarlathotepDim.isEmpty(); }
    public String getLinkedNyarlathotepDim() { return linkedNyarlathotepDim; }
    public BlockPos getLinkedNyarlathotepPos() { return BlockPos.of(linkedNyarlathotepPos); }
    public boolean isNyarlathotepLinkReady() { return nyarlathotepLinkReady; }
    public boolean isNyarlathotepLinkLoaded() { return nyarlathotepLinkLoaded; }

    public boolean isLinkedToNyarlathotep(String dimension, BlockPos pos) {
        return hasNyarlathotepLink() && linkedNyarlathotepDim.equals(dimension)
                && linkedNyarlathotepPos == pos.asLong();
    }

    public void setNyarlathotepLink(String dimension, BlockPos pos) {
        setNyarlathotepLink(dimension, pos, null);
    }

    public String linkedNyarlathotepInstance() { return linkedNyarlathotepInstance; }

    void setNyarlathotepLink(String dimension, BlockPos pos, java.util.UUID instance) {
        if (isRemote()) return;
        linkedNyarlathotepInstance = instance == null ? "" : instance.toString();
        linkedNyarlathotepDim = dimension;
        linkedNyarlathotepPos = pos.asLong();
        markDirty();
        subscribeNyarlathotepLink();
    }

    public void clearNyarlathotepLink() {
        if (isRemote()) return;
        cancelNyarlathotepLink();
        linkedNyarlathotepDim = "";
        linkedNyarlathotepInstance = "";
        linkedNyarlathotepPos = 0L;
        setNyarlathotepLinkReady(false);
        markDirty();
    }

    public void setNyarlathotepLinkReady(boolean ready) {
        if (isRemote() || nyarlathotepLinkReady == ready) return;
        nyarlathotepLinkReady = ready;
        markDirty();
    }

    private void subscribeNyarlathotepLink() {
        if (isRemote() || !hasNyarlathotepLink()) return;
        nyarlathotepLinkSubs = subscribeServerTick(nyarlathotepLinkSubs, () -> {
            if (getOffsetTimer() % 20 == 0) GuixuNyarlathotepLink.reconcileHost(this);
        });
    }

    private void cancelNyarlathotepLink() {
        if (nyarlathotepLinkSubs == null) return;
        nyarlathotepLinkSubs.unsubscribe();
        nyarlathotepLinkSubs = null;
    }

    // ------------------------------------------------------------------ 歸墟超維度鏈接（接管原始終焉引擎的模組）

    public boolean hasEngineLink() {
        return !linkedEngineDim.isEmpty();
    }

    public boolean isEngineLinkReady() {
        return engineLinkReady;
    }

    public String getLinkedEngineDim() {
        return linkedEngineDim;
    }

    public BlockPos getLinkedEnginePos() {
        return BlockPos.of(linkedEnginePos);
    }

    public boolean isLinkedTo(String dimension, BlockPos pos) {
        return hasEngineLink() && linkedEngineDim.equals(dimension) && linkedEnginePos == pos.asLong();
    }

    public boolean isLinkedToEngine(PrimordialOmegaEngineMachine engine) {
        return engine.getLevel() != null && isLinkedTo(GuixuEngineLink.dimensionOf(engine.getLevel()), engine.getPos())
                && (linkedEngineInstance.isEmpty() || linkedEngineInstance.equals(engine.guixuInstanceId().toString()));
    }

    /**
     * 這台引擎的模組目前是否已被<b>另一台</b>歸墟接管。
     * 不另存「誰佔了引擎」：直接看引擎模組位上的模組現在掛在誰名下，並確認那台歸墟的鏈接確實指向這台引擎。
     */
    public boolean isEngineClaimedByOther(PrimordialOmegaEngineMachine engine) {
        var owner = engine.getLinkedGuixuHost();
        if (owner != null && owner != this) return true;
        Level engineLevel = engine.getLevel();
        if (engineLevel == null) return false;
        for (BlockPos pos : engine.getModuleScanPositions()) {
            if (!engineLevel.hasChunkAt(pos)) continue;
            if (MetaMachine.getMachine(engineLevel, pos) instanceof PrimordialOmegaEngineModuleBase module
                    && module.getHost() instanceof GuixuVisionCoreMachine other
                    && other != this && other.isFormed() && other.isLinkedToEngine(engine)) {
                return true;
            }
        }
        return false;
    }

    /** 服務端：建立綁定並立即調和一次。 */
    public void linkEngine(PrimordialOmegaEngineMachine engine) {
        if (isRemote() || engine.getLevel() == null) return;
        String dim = GuixuEngineLink.dimensionOf(engine.getLevel());
        if (hasEngineLink() && !isLinkedToEngine(engine)) unlinkEngine();
        linkedEngineDim = dim;
        linkedEnginePos = engine.getPos().asLong();
        linkedEngineInstance = engine.guixuInstanceId().toString();
        markDirty();
        if (isFormed()) {
            subscribeEngineLink();
            reconcileLinkedEngine();
        }
    }

    /** 服務端：解除綁定，被接管的模組立刻還給引擎。 */
    public void unlinkEngine() {
        if (isRemote()) return;
        Level level = getLevel();
        GuixuEngineLink.Resolved resolved = level == null ? null
                : resolveLinkedEngine(level);
        if (resolved != null && resolved.engine() != null && resolved.engine().getLinkedGuixuHost() == this) {
            resolved.engine().setLinkedGuixuHost(null);
        }
        linkedEngineDim = "";
        linkedEnginePos = 0L;
        linkedEngineInstance = "";
        engineLinkReady = false;
        markDirty();
        releaseRemoteModules();
        if (resolved != null && resolved.engine() != null) resolved.engine().scanAndConnectModules();
    }

    private void subscribeEngineLink() {
        engineLinkSubs = subscribeServerTick(engineLinkSubs, () -> {
            if (getOffsetTimer() % 20 == 0) reconcileLinkedEngine();
        });
    }

    private void cancelEngineLink() {
        if (engineLinkSubs != null) {
            engineLinkSubs.unsubscribe();
            engineLinkSubs = null;
        }
    }

    /**
     * 每秒調和一次：引擎仍在 ⇒ 把它模組位上還沒掛在本機名下的已成型模組接過來；
     * 區塊沒載入 ⇒ 暫停計入遠端槽位並保留接管；引擎消失或未成型 ⇒ 把模組放回去。
     * 引擎自己重新成型時會 {@code scanAndConnectModules} 把模組搶回去，下一輪這裡再接管，無需額外同步。
     */
    private void reconcileLinkedEngine() {
        if (isRemote() || !isFormed() || !hasEngineLink()) return;
        Level level = getLevel();
        if (level == null) return;
        reconcileLinkedEngine(resolveLinkedEngine(level));
    }

    private GuixuEngineLink.Resolved resolveLinkedEngine(Level level) {
        var resolved = GuixuEngineLink.resolve(level.getServer(), linkedEngineDim, linkedEnginePos);
        if (resolved.engine() != null && !linkedEngineInstance.isEmpty()
                && !linkedEngineInstance.equals(resolved.engine().guixuInstanceId().toString())) {
            return GuixuEngineLink.Resolved.MISSING;
        }
        return resolved;
    }

    void reconcileLinkedEngine(GuixuEngineLink.Resolved resolved) {
        switch (resolved.state()) {
            case UNLOADED -> {
                engineLinkReady = false;
                return;
            }
            case MISSING -> {
                engineLinkReady = false;
                if (engineModulesClaimed) releaseRemoteModules();
                return;
            }
            default -> { }
        }
        PrimordialOmegaEngineMachine engine = resolved.engine();
        Level engineLevel = engine.getLevel();
        if (engineLevel == null || isEngineClaimedByOther(engine)
                || !GuixuEngineLink.matchesOrPin(linkedEngineInstance, engine.guixuInstanceId(), id -> {
                    linkedEngineInstance = id;
                    markDirty();
                })) {
            engineLinkReady = false;
            if (engineModulesClaimed) releaseRemoteModules();
            return;
        }
        engineLinkReady = true;
        engineModulesClaimed = true;
        engine.setLinkedGuixuHost(this);
        for (BlockPos pos : engine.getModuleScanPositions()) {
            if (!engineLevel.hasChunkAt(pos)) continue;
            if (MetaMachine.getMachine(engineLevel, pos) instanceof PrimordialOmegaEngineModuleBase module
                    && module.isFormed() && !module.isInValid()) {
                module.connectThroughEngine(this, engine);
            }
        }
    }

    /** 放回所有不在本機 24 個槽位上的模組（= 超維度接管來的）；它們會自己找回原引擎。 */
    private void releaseRemoteModules() {
        engineModulesClaimed = false;
        java.util.Set<BlockPos> own = new java.util.HashSet<>(java.util.Arrays.asList(getModuleScanPositions()));
        for (var candidate : new ArrayList<>(getModuleSet())) {
            // 別的維度可能有同座標的模組：維度不同一律算外來
            if (candidate instanceof PrimordialOmegaEngineModuleBase module
                    && module.getHost() == this
                    && !(module instanceof com.dishanhai.gt_shanhai.common.machine.preview.ShanhaiNyarlathotepPreviewMachine)
                    && (module.getLevel() != getLevel() || !own.contains(module.getPos()))) {
                module.removeFromHost(this);
            }
        }
    }

    // ------------------------------------------------------------------ 歸墟彭羅斯黑洞遏制場

    /** 任意主機的遏制場增益：不是歸墟或未成型 ⇒ {@link GuixuContainmentBonus#NONE}。 */
    public static GuixuContainmentBonus containmentBonusOf(PrimordialOmegaEngineMachine host) {
        GuixuVisionCoreMachine guixu = host instanceof GuixuVisionCoreMachine current ? current
                : host == null ? null : host.getLinkedGuixuHost();
        return guixu != null && guixu.isFormed() ? guixu.getContainmentBonus() : GuixuContainmentBonus.NONE;
    }

    public record MyriadSelection(PrimordialMyriadProliferationCore source, int multiplier, int candidates) {}

    /** 山海：只比較未經停用歸零的候選值，不經有效倍率出口，避免遞迴及選舉反饋。 */
    public MyriadSelection getMyriadSelection() {
        if (!isFormed() || !isEngineLinkReady()) return new MyriadSelection(null, 1, 0);
        var ownPositions = new java.util.HashSet<>(java.util.Arrays.asList(getModuleScanPositions()));
        PrimordialMyriadProliferationCore winner = null;
        int highest = 1;
        int candidates = 0;
        boolean winnerLocal = false;
        String winnerKey = "";
        for (var module : getModuleSet()) {
            if (!(module instanceof PrimordialMyriadProliferationCore core)
                    || core.getHost() != this || core.isRemoteEngineSuspended() || !core.isMyriadSelectionCandidate()) continue;
            candidates++;
            int multiplier = Math.max(1, Math.min(1000, core.getCandidateOutputMultiplier()));
            boolean local = core.getLevel() == getLevel() && ownPositions.contains(core.getPos());
            String key = (core.getLevel() == null ? "" : core.getLevel().dimension().location().toString())
                    + ":" + core.getPos().asLong();
            if (winner == null || multiplier > highest || multiplier == highest
                    && (local && !winnerLocal || local == winnerLocal && key.compareTo(winnerKey) < 0)) {
                winner = core;
                highest = multiplier;
                winnerLocal = local;
                winnerKey = key;
            }
        }
        return new MyriadSelection(winner, highest, candidates);
    }

    public Component getMyriadConflictWarning() {
        var selection = getMyriadSelection();
        return selection.candidates() > 1 ? Component.translatable(
                "gt_shanhai.machine.primordial_myriad_proliferation_core.conflict_host",
                selection.candidates(), selection.multiplier(), selection.candidates() - 1).withStyle(ChatFormatting.RED) : null;
    }

    public boolean isContainmentLocked() {
        return containmentLockTicks > 0 || hasMatrixFailed();
    }

    public boolean hasMatrixFailed() {
        return matrixPressure == GuixuEventHorizonMatrix.FAILURE;
    }

    public void onClientMatrixDetonation() {
        if (isRemote()) matrixPressure = GuixuEventHorizonMatrix.FAILURE;
    }

    public boolean activateEventHorizonMatrix() {
        if (!(getLevel() instanceof ServerLevel) || !isFormed() || isContainmentLocked()
                || matrixPressure != GuixuEventHorizonMatrix.OFFLINE) return false;
        var module = getEffectiveContainment();
        if (module == null || module.getUuid() == null || !isNativeModule(module)
                || module.field().status() != GuixuContainmentField.Status.CONTAINED
                || module.field().stability() != GuixuContainmentField.MAX_STABILITY) return false;

        var footprint = new GuixuAnnihilation();
        if (!footprint.captureHost(this) || !footprint.captureModule(module) || !module.supplyMatrixStartup()) return false;
        for (var candidate : getModuleSet()) {
            if (candidate != module && candidate instanceof PrimordialOmegaEngineModuleBase nativeModule
                    && isNativeModule(nativeModule)) {
                footprint.captureModule(nativeModule);
            }
        }
        matrixFootprint = footprint;
        matrixSource = module.getPos().asLong();
        matrixSourceId = module.getUuid().toString();
        matrixCenter = GuixuHostGeometry.centerWorld(getPos(), getFrontFacing()).asLong();
        updateMatrix(0, GuixuEventHorizonMatrix.spacetimeCost(module.field().requiredSpacetime()));
        subscribeMatrix();
        return true;
    }

    private boolean isNativeModule(PrimordialOmegaEngineModuleBase module) {
        if (module.getLevel() != getLevel() || module.getHost() != this) return false;
        for (BlockPos pos : getModuleScanPositions()) if (pos.equals(module.getPos())) return true;
        return false;
    }

    public void recordMatrixModule(PrimordialOmegaEngineModuleBase module) {
        if (isRemote() || !isMatrixArmed() || !isNativeModule(module)) return;
        // A replacement at the anchor must not overwrite the original identity before the next watch tick.
        if (module.getPos().asLong() == matrixSource
                && (!(module instanceof GuixuPenroseContainmentModule anchor) || !isMatrixSource(anchor))) return;
        if (matrixFootprint.captureModule(module)) markDirty();
    }

    public void forgetMatrixModule(PrimordialOmegaEngineModuleBase module) {
        if (!isRemote() && isMatrixArmed() && module.getLevel() == getLevel()
                && module.getPos().asLong() != matrixSource
                && matrixFootprint.forgetModule(module.getPos(), module.getUuid())) markDirty();
    }

    boolean isMatrixArmed() {
        return matrixPressure >= 0 && matrixPressure < GuixuEventHorizonMatrix.FAILURE;
    }

    boolean isMatrixSource(GuixuPenroseContainmentModule module) {
        return matrixPressure != GuixuEventHorizonMatrix.OFFLINE
                && matrixSource == module.getPos().asLong() && module.getLevel() == getLevel()
                && module.getUuid() != null && matrixSourceId.equals(module.getUuid().toString())
                && (isRemote() || matrixFootprint.matchesAnchor(matrixSource, module.guixuInstanceId()));
    }

    boolean matrixAllowsShutdown() {
        return matrixPressure <= 0;
    }

    void shutDownMatrix(GuixuPenroseContainmentModule module) {
        if (!isMatrixSource(module) || matrixPressure != 0) return;
        matrixFootprint = new GuixuAnnihilation();
        matrixSource = 0L;
        matrixSourceId = "";
        updateMatrix(GuixuEventHorizonMatrix.OFFLINE, 0L);
        cancelMatrixWatch();
    }

    void settleMatrix(GuixuPenroseContainmentModule module, boolean supplied) {
        if (!isMatrixSource(module)) return;
        int pressure = GuixuEventHorizonMatrix.nextPressure(matrixPressure, supplied);
        if (pressure == GuixuEventHorizonMatrix.FAILURE) {
            failMatrix();
        } else {
            if (pressure >= GuixuEventHorizonMatrix.WARNING && matrixPressure < GuixuEventHorizonMatrix.WARNING
                    && getLevel() instanceof ServerLevel level) {
                warnMatrixPlayers(level, "warning", pressure, GuixuEventHorizonMatrix.FAILURE);
            }
            updateMatrix(pressure, GuixuEventHorizonMatrix.spacetimeCost(module.field().requiredSpacetime()));
        }
    }

    private void updateMatrix(int pressure, long spacetime) {
        if (matrixPressure == pressure && matrixSpacetime == spacetime) return;
        matrixPressure = pressure;
        matrixSpacetime = spacetime;
        containmentCacheTick = Long.MIN_VALUE;
        markDirty();
    }

    void failMatrix() {
        if (!(getLevel() instanceof ServerLevel level) || !isMatrixArmed()) return;
        updateMatrix(GuixuEventHorizonMatrix.FAILURE, 0L);
        cancelMatrixWatch();
        warnMatrixPlayers(level, "failed");
        queueMatrixDetonation();
    }

    private void subscribeMatrix() {
        matrixWatch = subscribeServerTick(matrixWatch, this::watchMatrix);
    }

    private void cancelMatrixWatch() {
        if (matrixWatch == null) return;
        matrixWatch.unsubscribe();
        matrixWatch = null;
    }

    private void watchMatrix() {
        if (getOffsetTimer() % 20 != 0 || !(getLevel() instanceof ServerLevel level) || !isMatrixArmed()) return;
        BlockPos source = BlockPos.of(matrixSource);
        if (matrixPatternBroken(this)) {
            failMatrix();
        } else if (level.hasChunkAt(source)) {
            if (!(MetaMachine.getMachine(level, source) instanceof GuixuPenroseContainmentModule module)
                    || module.getUuid() != null && (!isMatrixSource(module) || matrixPatternBroken(module))) {
                failMatrix();
            }
        }
    }

    static boolean matrixPatternBroken(MultiblockControllerMachine machine) {
        var lock = machine.getPatternLock();
        if (!lock.tryLock()) return false;
        try {
            var error = machine.getMultiblockState().error;
            return error != null && error != MultiblockState.UNLOAD_ERROR && error != MultiblockState.UNINIT_ERROR;
        } finally {
            lock.unlock();
        }
    }

    private void warnMatrixPlayers(ServerLevel level, String state, Object... args) {
        var message = Component.translatable(GuixuEventHorizonMatrix.LANG + state, args).withStyle(ChatFormatting.RED);
        var center = BlockPos.of(matrixCenter);
        for (var player : level.players()) {
            if (center.closerToCenterThan(player.position(), 160D)) player.displayClientMessage(message, true);
        }
    }

    boolean matrixDetonationPending() { return matrixDetonationQueued; }

    private void queueMatrixDetonation() {
        if (matrixDetonationQueued || !(getLevel() instanceof ServerLevel level)) return;
        matrixDetonationQueued = true;
        var burst = new GuixuAnnihilationPacket(getPos(), BlockPos.of(matrixCenter), getHostBlackHoleRadiusBlocks(),
                getKerrSpin(), level.getGameTime(), false);
        var server = level.getServer();
        server.tell(new TickTask(server.getTickCount(), () -> {
            matrixDetonationQueued = false;
            if (!hasMatrixFailed() || isInValid() || getLevel() != level || !level.hasChunkAt(burst.controller())
                    || MetaMachine.getMachine(level, burst.controller()) != this) return;
            if (!matrixFootprint.detonate(level, burst, this, matrixSource)) {
                com.dishanhai.gt_shanhai.GTDishanhaiMod.LOGGER.warn(
                        "[Guixu] Rejected unverified matrix footprint at {} {}", level.dimension().location(), getPos());
                return;
            }
            CultureEvents.emitNearby(level, burst.center(), 32, "guixu_operation", "annihilation", java.util.Map.of());
        }));
    }

    void addMatrixStatus(List<Component> lines) {
        if (matrixPressure == GuixuEventHorizonMatrix.OFFLINE) return;
        if (matrixPressure == GuixuEventHorizonMatrix.FAILURE) {
            lines.add(Component.translatable(GuixuEventHorizonMatrix.LANG + "failed").withStyle(ChatFormatting.RED));
            return;
        }
        lines.add(Component.translatable(GuixuEventHorizonMatrix.LANG + "status", matrixPressure,
                GuixuEventHorizonMatrix.FAILURE, matrixSpacetime,
                Component.translatable(GuixuEventHorizonMatrix.LANG + (matrixPressure == 0 ? "boosted" : "suspended")))
                .withStyle(matrixPressure >= GuixuEventHorizonMatrix.WARNING ? ChatFormatting.RED : ChatFormatting.AQUA));
    }

    @Override
    public void saveCustomPersistedData(CompoundTag tag, boolean forSyncing) {
        super.saveCustomPersistedData(tag, forSyncing);
        if (!forSyncing && !matrixFootprint.isEmpty()) tag.put(MATRIX_FOOTPRINT_KEY, matrixFootprint.save());
    }

    @Override
    public void loadCustomPersistedData(CompoundTag tag) {
        super.loadCustomPersistedData(tag);
        if (tag.contains(MATRIX_FOOTPRINT_KEY)) matrixFootprint = GuixuAnnihilation.load(tag.getCompound(MATRIX_FOOTPRINT_KEY));
    }

    public int getKerrSpin() { return kerrSpin; }

    public int getKerrOrbit(GuixuKerrOrbit.Track track) {
        return track == GuixuKerrOrbit.Track.INNER ? kerrInnerOrbit : kerrOuterOrbit;
    }

    public long getKerrRecovery(GuixuKerrOrbit.Track track) {
        return track == GuixuKerrOrbit.Track.INNER ? kerrInnerRecovery : kerrOuterRecovery;
    }

    public GuixuContainmentField.Status getContainmentVisualStatus() {
        return GuixuContainmentField.Status.fromId(containmentVisualStatus);
    }

    public float getContainmentVisualStability() { return containmentVisualStability; }

    public BlockPos getContainmentVisualSource() { return BlockPos.of(containmentVisualSource); }

    public long getContainmentCollapseTick() { return containmentCollapseTick; }

    void accreteKerrSpin(GuixuKerrOrbit.Track track) {
        kerrSpin = GuixuKerrOrbit.accrete(kerrSpin, track);
        markDirty();
        pushHostFxSync();
    }

    void recordKerrRecovery(GuixuKerrOrbit.Track track) {
        long now = getLevel().getGameTime();
        if (track == GuixuKerrOrbit.Track.INNER) kerrInnerRecovery = now;
        else kerrOuterRecovery = now;
        pushHostFxSync();
    }

    private void refreshBlackHoleMechanics(PrimordialOmegaEngineModuleBase[] modules) {
        GuixuPenroseContainmentModule effective = isFormed() ? getEffectiveContainment() : null;
        GuixuContainmentField field = effective == null ? null : effective.field();
        int fieldStatus = field == null ? GuixuContainmentField.Status.CLOSED.ordinal() : field.status().ordinal();
        float stability = field == null ? 0 : field.stability();
        long source = effective == null ? 0 : effective.getPos().asLong();
        int inner = 0;
        int outer = 0;
        for (int slot = 0; slot < GuixuHostGeometry.SLOT_COUNT; slot++) {
            if (modules[slot] instanceof GuixuKerrSingularityModule engine) {
                inner = Math.max(inner, engine.orbitProgress(GuixuKerrOrbit.Track.INNER));
                outer = Math.max(outer, engine.orbitProgress(GuixuKerrOrbit.Track.OUTER));
            }
        }
        if (kerrInnerOrbit == inner && kerrOuterOrbit == outer
                && containmentVisualStatus == fieldStatus && containmentVisualStability == stability
                && containmentVisualSource == source) return;
        kerrInnerOrbit = inner;
        kerrOuterOrbit = outer;
        containmentVisualStatus = fieldStatus;
        containmentVisualStability = stability;
        containmentVisualSource = source;
        pushHostFxSync();
    }

    public int getContainmentLockSeconds() {
        return (containmentLockTicks + 19) / 20;
    }

    /** 開始（或續滿）60 秒鎖定；重複呼叫不會疊加。 */
    public void startContainmentLock() {
        if (isRemote() || containmentLockTicks >= CONTAINMENT_LOCK_TICKS) return;
        containmentLockTicks = CONTAINMENT_LOCK_TICKS;
        containmentCacheTick = Long.MIN_VALUE;
        kerrSpin = GuixuKerrOrbit.INITIAL_SPIN;
        if (getLevel() != null) containmentCollapseTick = getLevel().getGameTime();
        markDirty();
        pushHostFxSync();
        LOGGER.info("[SHANHAI-CONTAINMENT] 归墟 @{} 黑洞坍缩，锁定 {} 秒", getPos(), CONTAINMENT_LOCK_TICKS / 20);
    }

    /** 唯一生效的遏制場：已成型、掛在本機名下、座標 {@code asLong()} 最小者；沒有則 null。 */
    public GuixuPenroseContainmentModule getEffectiveContainment() {
        refreshContainmentCache();
        return containmentCacheModule;
    }

    public GuixuContainmentBonus getContainmentBonus() {
        refreshContainmentCache();
        return containmentCache;
    }

    /** 每 tick 最多重算一次（配方查找會高頻讀取）。 */
    private void refreshContainmentCache() {
        long tick = getOffsetTimer();
        if (containmentCacheTick == tick) return;
        containmentCacheTick = tick;
        GuixuPenroseContainmentModule best = null;
        for (var candidate : getModuleSet()) {
            if (candidate instanceof GuixuPenroseContainmentModule module && module.isFormed()
                    && module.getHost() == this && !module.isRemoteEngineSuspended()
                    && (!isMatrixArmed() || isMatrixSource(module))
                    && !module.isInValid() && module.getLevel() != null
                    && module.getLevel().hasChunkAt(module.getPos())
                    && (best == null || module.getPos().asLong() < best.getPos().asLong())) {
                best = module;
            }
        }
        containmentCacheModule = best;
        if (isContainmentLocked()) {
            containmentCache = GuixuContainmentBonus.LOCKED;
        } else if (best == null) {
            containmentCache = GuixuContainmentBonus.NONE;
        } else {
            containmentCache = GuixuContainmentBonus.of(best.field().status(), best.field().stability());
            if (isMatrixSource(best) && best.field().status() == GuixuContainmentField.Status.CONTAINED
                    && !getMultiblockState().hasError() && !best.getMultiblockState().hasError()) {
                containmentCache = GuixuEventHorizonMatrix.boost(containmentCache, matrixPressure);
            }
        }
    }

    @Override
    protected int moduleCountMultiplier() {
        return getContainmentBonus().matterCountMultiplier();
    }

    private void subscribeContainment() {
        containmentSubs = subscribeServerTick(containmentSubs, this::containmentTick);
    }

    private void cancelContainment() {
        if (containmentSubs != null) {
            containmentSubs.unsubscribe();
            containmentSubs = null;
        }
    }

    /** 鎖定倒數每 tick 走；「失穩期間遏制場消失 ⇒ 鎖定」每秒判一次。 */
    private void containmentTick() {
        if (containmentLockTicks > 0) {
            containmentLockTicks--;
            if (containmentLockTicks == 0) {
                containmentCacheTick = Long.MIN_VALUE;
                markDirty();
                LOGGER.info("[SHANHAI-CONTAINMENT] 归墟 @{} 锁定结束", getPos());
            } else if (containmentLockTicks % 20 == 0) {
                markDirty();
            }
        }
        if (getOffsetTimer() % 20 != 0) return;
        GuixuPenroseContainmentModule module = getEffectiveContainment();
        GuixuPenroseContainmentModule last = containmentLastUnstable;
        if (last != null && module != last && !last.isInValid() && !isContainmentLocked()) {
            Level lastLevel = last.getLevel();
            // 區塊卸載 ⇒ 凍結，不罰；其餘（被拆、斷開、被換成冗餘）⇒ 視同坍縮
            if (lastLevel != null && lastLevel.hasChunkAt(last.getPos())) {
                if (last.field().forceCollapse() == GuixuContainmentField.Event.COLLAPSED) last.markDirty();
                startContainmentLock();
            }
        }
        containmentLastUnstable = module != null
                && module.field().status() == GuixuContainmentField.Status.UNSTABLE ? module : null;
    }

    // ------------------------------------------------------------------ 成型日志

    /**
     * 成型：先让基类做一次调和式重扫（断失效、补新增），再打<b>一行</b>可 grep 的日志。
     *
     * <p>日志格式（一行，前缀 {@code [SHANHAI-HOST]}）：
     * <pre>
     * [SHANHAI-HOST] 归墟视界枢核 成型 @(x,y,z) 朝F | 槽位 24 | 回连 N/24 | #0[外环E0](x,y,z)=&lt;方块/机器id&gt;[已连] | …
     * </pre>
     * 槽位号与 {@link GuixuHostGeometry#slots()} 的下标一致（0..15 外环、16..19 上柱、20..23 下柱）。
     */
    @Override
    public void onStructureFormed() {
        super.onStructureFormed();
        // 成型位（@DescSynced）：客户端渲染器的第二道成型判据，见 hostFormedSync 的 javadoc
        setHostFormedSync(true);
        // 成型时按槽内实况重算一次等级复写（存档读回后 @DescSynced 的值可能还没跟上）
        if (!isRemote()) {
            if (isMatrixArmed()) {
                for (var candidate : getModuleSet()) {
                    if (candidate instanceof PrimordialOmegaEngineModuleBase module) recordMatrixModule(module);
                }
                matrixFootprint.captureHost(this);
                markDirty();
            }
            refreshMatterLevelOverride();
            if (hasEngineLink()) subscribeEngineLink();
            subscribeNyarlathotepLink();
            GuixuNyarlathotepLink.reconcileHost(this);
            subscribeContainment();
            ensureSnapshotTick();
            refreshHostRuntimeSnapshot();
        }
        logModuleSlots();
    }

    @Override
    public void onUnload() {
        localModuleSlots = null;
        nyarlathotepLinkLoaded = false;
        cancelNyarlathotepLink();
        GuixuNyarlathotepLink.pauseHost(this);
        if (snapTick != null) {
            snapTick.unsubscribe();
            snapTick = null;
        }
        // 本機卸載而被接管的模組還在載入區塊裡：不放回去它們就會一直掛著一台已經不 tick 的主機
        cancelEngineLink();
        cancelContainment();
        cancelMatrixWatch();
        if (!isRemote()) releaseRemoteModules();
        engineLinkReady = false;
        super.onUnload();
    }

    /** 结构失效：把成型位翻回 false 并推同步（渲染器据此停特效并恢复真方块）。 */
    @Override
    public void onStructureInvalid() {
        localModuleSlots = null;
        if (!isRemote() && isMatrixArmed() && getMultiblockState().error != MultiblockState.UNLOAD_ERROR) {
            failMatrix();
        }
        stopStellarEnd();
        stopBlackHolePreview();
        cancelNyarlathotepLink();
        GuixuNyarlathotepLink.pauseHost(this);
        cancelEngineLink();
        cancelContainment();
        if (!isRemote()) {
            GuixuPenroseContainmentModule containment = getEffectiveContainment();
            if (containment != null && containment.field().forceCollapse() == GuixuContainmentField.Event.COLLAPSED) {
                containment.markDirty();
                startContainmentLock();
            }
        }
        containmentLastUnstable = null;
        engineLinkReady = false;
        engineModulesClaimed = false;
        setHostFormedSync(false);
        operationStateId = GuixuOperationState.IDLE.ordinal();
        activeModuleCount = 0;
        super.onStructureInvalid();
        if (!isRemote()) {
            hostModuleMask = 0L;
            refreshHostRuntimeSnapshot();
        }
    }

    /** 山海：沿用 master 集合快照與倍率快取維護，再更新 AR 權威位圖。 */
    @Override
    public <M extends IModularMachineModule<PrimordialOmegaEngineMachine, M>> void addModule(M module) {
        super.addModule(module);
        if (module instanceof PrimordialOmegaEngineModuleBase nativeModule) recordMatrixModule(nativeModule);
        refreshModuleMask();
    }

    @Override
    public <M extends IModularMachineModule<PrimordialOmegaEngineMachine, M>> void removeModule(M module) {
        super.removeModule(module);
        refreshModuleMask();
    }

    @Override
    public boolean grantsCrossTypeParallel() {
        return true;
    }

    @Override
    public String crossTypeModeDisplayName() {
        return PrimordialOmegaEngineMachine.resolveCrossTypeModeName(isFormed()
                && getRecipeLogic().isWorkingEnabled() && !isContainmentLocked()
                && !PrimordialOmegaEngineMachine.isRecipeLockedForDisplay(getRecipeLogic()),
                PrimordialOmegaEngineMachine.CROSS_TYPE_MODE_NAME_HOST);
    }

    /** 打那一行槽位/回连日志（服务端跑；客户端没有世界时直接跳过）。 */
    private void logModuleSlots() {
        final Level level = getLevel();
        if (level == null || level.isClientSide()) {
            return;
        }
        final BlockPos controller = getPos();
        final Direction facing = getFrontFacing();
        final BlockPos[] positions = getModuleScanPositions();
        final StringBuilder detail = new StringBuilder(2048);
        int connected = 0;
        for (int i = 0; i < positions.length; i++) {
            final BlockPos pos = positions[i];
            final MetaMachine machine = MetaMachine.getMachine(level, pos);
            String id = "-";
            if (machine instanceof MultiblockControllerMachine controllerMachine) {
                id = String.valueOf(controllerMachine.getDefinition().getId());
            } else if (machine != null) {
                id = machine.getClass().getSimpleName();
            }
            boolean linked = false;
            if (machine instanceof IModularMachineModule<?, ?> module) {
                linked = module.isFormed() && module.getHost() == this;
            }
            if (linked) {
                connected++;
            }
            detail.append(" #").append(i).append('[').append(slotLabel(i)).append("](")
                    .append(pos.getX()).append(',').append(pos.getY()).append(',').append(pos.getZ()).append(")=")
                    .append(id).append(linked ? "[已连]" : "");
        }
        LOGGER.info("[SHANHAI-HOST] 归墟视界枢核 成型 @({},{},{}) 朝{} | 槽位 {} | 回连 {}/{} |{}",
                controller.getX(), controller.getY(), controller.getZ(), facing,
                positions.length, connected, positions.length, detail);
    }

    /** 槽位短标签：外环 E0..N3 / 上柱 UE..UN / 下柱 LE..LN（只用于日志可读性）。 */
    static String slotLabel(int index) {
        final List<GuixuHostGeometry.Slot> slots = GuixuHostGeometry.slots();
        if (index < 0 || index >= slots.size()) {
            return "?";
        }
        final GuixuHostGeometry.Slot slot = slots.get(index);
        final String side = switch (slot.side()) {
            case EAST -> "E";
            case WEST -> "W";
            case SOUTH -> "S";
            case NORTH -> "N";
            default -> "?";
        };
        return switch (slot.kind()) {
            case OUTER_RING -> "外环" + side + slot.index();
            case UPPER_PILLAR -> "上柱" + side;
            case LOWER_PILLAR -> "下柱" + side;
        };
    }

    // ------------------------------------------------------------------ 材料增产（+5）与耗能减免（同款）

    // ------ 两个宿主钩子（引擎路径读它们；见 PrimordialEngineRecipeLogic#buildFinalNormalRecipe）------

    /** 山海：Integrate 新口徑，歸墟常駐 +5；不依賴物質模組專屬槽。 */
    public int getHostProductionBonusExtra() {
        return PRODUCTION_BONUS_EXTRA;
    }

    /**
     * <b>N5 耗电成本系数</b>（第 4 项：用户原话「耗能减免：同款」）。
     *
     * <p>与基类默认实现<b>逐位相同</b>（直接返回 {@code reductionFactor(gateBonus)}）——
     * 覆写它的意义是让"减免"也走本机这一个出口：将来若要给归墟换减免公式，只改这里一处，
     * 不必再回头拆引擎尾链。
     */
    public double getHostEnergyReductionFactor(int gateBonus) {
        return GuixuRecipeMath.reductionFactor(gateBonus);
    }

    /** 山海：等級部分與非負常駐倍率相加；飽和避免顯示或配方倍率翻負。 */
    public static int productionMultiplierOf(int gateBonus, int extra) {
        return Ints.saturatedCast(1L + Math.max(0, gateBonus) + Math.max(0, extra));
    }

    /** 本机当前的实际倍率（显示用）。 */
    public int productionMultiplier() {
        int base = productionMultiplierOf(moduleSlotBonus(), getHostProductionBonusExtra());
        return Ints.saturatedCast((long) base + getContainmentBonus().extraOutput());
    }

    // ------------------------------------------------------------------ 始终渲染为工作状态

    /**
     * 覆写「是否处于工作状态」：把基类侧栏那个开关（{@code isStarAlwaysWorking()}）接到本机的
     * 机壳/贴图活性上。
     *
     * <p>为什么只改这一处：GTCEu 渲染链里"是否工作状态"的读点就是
     * {@code IRecipeLogicMachine#isActive()}（<b>default 方法</b>，本类可覆写，javap 已核）。
     *
     * <p>🔴 为什么写 {@code getRecipeLogic().isActive()} 而不是 {@code super.isActive()}：
     * 接口 default 的字节码就是 {@code getRecipeLogic().isActive()}（javap 实证，见报告），
     * 两者语义逐位相同；但 {@code super.isActive()} 要求 JVM 在"类链"上解析到一个其实是
     * <b>接口 default</b> 的方法（JVMS 5.4.3.3 的 maximally-specific 回落），多一层解析依赖。
     * 本工程里<b>没有任何类</b>覆写过 {@code isActive()}（grep 全量核过）⇒ 显式调用与 super 等价，
     * 且开关关着时行为与加这个覆写之前<b>逐位相同</b>（默认 false）。
     */
    @Override
    public boolean isActive() {
        return isStarAlwaysWorking() || getRecipeLogic().isActive();
    }

    // ------------------------------------------------------------------ 能量双仓的存量（Jade 两行）

    /**
     * 某一侧的 {@code (存量, 容量)}。
     *
     * <p>{@code io = IO.IN} ⇒ <b>能源仓</b>（{@code PartAbility.INPUT_ENERGY} 贡献的 EU 输入仓）；
     * {@code io = IO.OUT} ⇒ <b>动力仓</b>（{@code PartAbility.OUTPUT_ENERGY} 贡献的 EU 输出仓）。
     * 两个集合都直接从 {@code getCapabilitiesProxy()} 取 —— 与 GTCEu 真正装配配方所用的
     * 是同一份集合（不是另算一遍），读法与 {@code EnergyHatchPower#containersOf} 同源。
     *
     * <p>纯读：任何异常都退回 {@code (0,0)}，绝不打断抬头渲染。
     */
    private BigInteger[] energyTotals(IO io) {
        BigInteger stored = BigInteger.ZERO;
        BigInteger capacity = BigInteger.ZERO;
        try {
            for (IEnergyContainer container : getGuixuEnergyContainers(io)) {
                if (io != IO.IN) stored = stored.add(BigInteger.valueOf(container.getEnergyStored()));
                capacity = capacity.add(BigInteger.valueOf(container.getEnergyCapacity()));
            }
            if (io == IO.IN) stored = getWirelessNetworkEnergyHandler().getMaxAvailableEnergy();
        } catch (Throwable ignored) {
            // 纯读：显示用，异常 ⇒ 当作"没有仓"
        }
        return new BigInteger[]{stored, capacity};
    }

    // ------------------------------------------------------------------ 显示文案（别放假数据）

    /**
     * 覆写显示文案（Jade / GUI 抬头）。
     *
     * <p>🔴 <b>不调 {@code super}</b>：基类那套写的是「[原始终焉引擎]」「16 个模块位」
     * 「kubejs:steam_assembly_block 占位」，对本机全是假数据；而 GTCEu 默认那条能量行
     * 也被这条覆写一并挡掉 —— <b>于是两边存量只在下面这两行里出现，不会重复</b>。
     *
     * <p>能量双仓两条的读法：能源仓 = {@code IO.IN} 侧全部 {@link IEnergyContainer} 的存量/容量之和；
     * 动力仓 = {@code IO.OUT} 侧同理。两侧都没装仓时显示 {@code 0 / 0}（不是假数据，是"真的没有"）。
     */
    @Override
    public void addDisplayText(List<Component> textList) {
        addMyriadConflictDisplay(textList);
        if (!isFormed()) {
            textList.add(Component.literal("[归墟视界枢核] ").withStyle(ChatFormatting.GOLD)
                    .append(Component.literal("结构未成型").withStyle(ChatFormatting.RED)));
            textList.add(Component.literal("24 个模块位：空槽可以留空（插/拆模块不会让本机失效）")
                    .withStyle(ChatFormatting.GRAY));
            textList.add(Component.literal("已连接模块：0 / " + getMaxModuleCount())
                    .withStyle(ChatFormatting.GRAY));
            return;
        }
        textList.add(Component.literal("[归墟视界枢核] ").withStyle(ChatFormatting.GOLD)
                .append(Component.literal("结构已成型").withStyle(ChatFormatting.GREEN)));
        textList.add(Component.literal("已连接模块：" + getFormedModuleCount() + " / " + getMaxModuleCount())
                .withStyle(ChatFormatting.GRAY));
        String crossTypeName = crossTypeModeDisplayName();
        if (crossTypeName != null) {
            textList.add(Component.literal("机器模式：" + crossTypeName).withStyle(ChatFormatting.AQUA));
        }
        textList.add(Component.literal("跨配方种类并行：主机三类配方轮转；模组沿用自身配方种类与执行绪")
                .withStyle(ChatFormatting.GRAY));
        textList.add(Component.literal("运作：" + getOperationState().label + "｜工作模组 " + activeModuleCount)
                .withStyle(ChatFormatting.AQUA));
        GuixuPenroseContainmentModule containment = getEffectiveContainment();
        textList.add(Component.literal(GuixuContainmentText.hostSummary(
                        containment == null ? null : containment.field(), getContainmentLockSeconds()))
                .withStyle(ChatFormatting.LIGHT_PURPLE));
        addMatrixStatus(textList);
        if (hasNyarlathotepLink()) {
            textList.add(Component.translatable("gt_shanhai.machine.guixu_vision_core.nyarlathotep_link",
                    linkedNyarlathotepDim, getLinkedNyarlathotepPos().toShortString(),
                    Component.translatable("gt_shanhai.machine.nyarlathoteps_tentacle_preview."
                            + (nyarlathotepLinkReady ? "ready" : "waiting")))
                    .withStyle(nyarlathotepLinkReady ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.GRAY));
        }
        if (hasEngineLink()) {
            BlockPos engine = getLinkedEnginePos();
            textList.add(Component.literal("超维度链接：" + linkedEngineDim + " [" + engine.getX() + ", "
                    + engine.getY() + ", " + engine.getZ() + "]｜" + (engineLinkReady ? "已接管" : "等待引擎"))
                    .withStyle(engineLinkReady ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.GRAY));
        }
        GTRecipeType mode = getPrimarySelectedRecipeType();
        if (mode != null) textList.add(Component.literal("模式：")
                .append(Component.translatable("gtceu." + mode.registryName.getPath())));
        if (getRecipeLogic().isWorking() || getRecipeLogic().isWaiting()) {
            textList.add(Component.literal("本批进度：" + getRecipeLogic().getProgress() + " / "
                    + getRecipeLogic().getMaxProgress() + " tick；剩余 "
                    + Math.max(0, getRecipeLogic().getMaxProgress() - getRecipeLogic().getProgress()) / 20.0 + " 秒"));
            var recipe = getRecipeLogic().getLastRecipe();
            if (recipe instanceof IWirelessGTRecipe wireless && wireless.getWirelessEuTickInputs() != null) {
                BigInteger eut = wireless.getWirelessEuTickInputs();
                textList.add(Component.literal((eut.signum() > 0 ? "本批发电：" : "本批耗电：") + eut.abs() + " EU/t"));
            }
            if (recipe != null) {
                if (recipe.data.contains("sh_guixu_base_ticks")) {
                    textList.add(Component.literal(String.format(Locale.ROOT,
                            "本批并行预算：%d｜批次速率：×%.2f",
                            recipe.data.getLong("sh_guixu_parallel_budget"),
                            (double) recipe.data.getInt("sh_guixu_base_ticks") / Math.max(1, recipe.duration))));
                }
                BigInteger items = BigInteger.ZERO;
                BigInteger fluids = BigInteger.ZERO;
                for (var stack : RecipeHelper.getOutputItems(recipe)) items = items.add(BigInteger.valueOf(stack.getCount()));
                for (var fluid : RecipeHelper.getOutputFluids(recipe)) fluids = fluids.add(BigInteger.valueOf(fluid.getAmount()));
                int ticks = Math.max(1, getRecipeLogic().getMaxProgress());
                textList.add(Component.literal("本批预估产出：" + outputRate(items, ticks)
                        + " 个/s，" + outputRate(fluids, ticks) + " mB/s"));
            }
            if (getRecipeLogic().isWaiting()) textList.addAll(getRecipeLogic().getFancyTooltip());
        }

        // ── 能量双仓：两行分别显示（默认那条已被本覆写挡掉，不重复）──
        final BigInteger[] input = energyTotals(IO.IN);
        final BigInteger[] output = energyTotals(IO.OUT);
        textList.add(Component.literal("能源仓 (IN)：" + input[0] + " / " + input[1] + " EU")
                .withStyle(ChatFormatting.AQUA));
        textList.add(Component.literal("动力仓 (OUT)：" + output[0] + " / " + output[1] + " EU")
                .withStyle(ChatFormatting.AQUA));
        for (IO side : new IO[]{IO.IN, IO.OUT}) {
            var power = getGuixuHatchPower(side);
            int tier = com.gregtechceu.gtceu.utils.GTUtil.getTierByVoltage(power.highestVoltage());
            String tierName = power.count() == 0 ? "无" : power.unlimited() ? "无上限"
                    : com.gregtechceu.gtceu.api.GTValues.VN[tier];
            textList.add(Component.literal((side == IO.IN ? "能源仓" : "动力仓") + "：" + power.count()
                    + " 个｜最高 " + tierName + "｜总功率 " + power.powerLabel() + " EU/t")
                    .withStyle(ChatFormatting.AQUA));
        }
        textList.add(Component.literal("仓室成长：功率共同分配给并行与速度；最短耗时 "
                + getLimitedDuration() + " tick").withStyle(ChatFormatting.GRAY));

        // ── 物质模块槽门控 ⇒ 增产 / 减免（生效了就必须看得见）──
        final int bonus = moduleSlotBonus();
        textList.add(Component.literal(bonus <= 0
                ? "物质模块等级：未生效（主机那格放 64 个物质模块才生效）"
                : "物质模块等级：Lv." + bonus + " / 17").withStyle(ChatFormatting.GRAY));
        // ── 模块等级复写（第二个专属槽）──
        final int levelOverride = getHostMatterLevelOverride();
        textList.add(Component.literal(levelOverride <= 0
                ? "模块等级复写：未生效（复写槽放满 64 个物质模块才生效）"
                : "模块等级复写：Lv." + levelOverride + "（本机 24 个模块的有效等级至少抬到这一档）")
                .withStyle(ChatFormatting.GRAY));
        textList.add(Component.literal("材料增产：x" + productionMultiplier()
                + "（主机那套 + " + PRODUCTION_BONUS_EXTRA + "）").withStyle(ChatFormatting.GRAY));
        textList.add(Component.literal(String.format(Locale.ROOT,
                "耗能减免：x%.4f 耗电（同主机那套）",
                getHostEnergyReductionFactor(bonus))).withStyle(ChatFormatting.GRAY));
    }

    private static String outputRate(BigInteger amount, int ticks) {
        return new BigDecimal(amount).multiply(BigDecimal.valueOf(20))
                .divide(BigDecimal.valueOf(ticks), 2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }
}
