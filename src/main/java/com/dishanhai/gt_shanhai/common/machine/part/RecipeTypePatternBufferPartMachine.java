package com.dishanhai.gt_shanhai.common.machine.part;

import appeng.api.config.Actionable;
import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.features.IPlayerRegistry;
import appeng.api.inventories.InternalInventory;
import appeng.api.networking.IGrid;
import appeng.api.networking.crafting.ICraftingLink;
import appeng.api.networking.crafting.ICraftingRequester;
import appeng.api.networking.security.IActionSource;
import appeng.helpers.MultiCraftingTracker;

import com.google.common.collect.ImmutableSet;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.api.DShanhaiRecipeModifierAPI;
import com.dishanhai.gt_shanhai.api.gui.configurators.FancyConfiguratorSidebarPage;
import com.dishanhai.gt_shanhai.common.machine.part.ui.RecipeThreadConfigurationPage;
import com.dishanhai.gt_shanhai.common.machine.part.ui.RecipeThreadPanelWidget;
import com.dishanhai.gt_shanhai.common.machine.part.ui.StellarGlassTexture;
import com.dishanhai.gt_shanhai.common.item.PatternRecipeTypeHelper;
import com.dishanhai.gt_shanhai.common.item.PatternSlotScopedRecipe;
import com.dishanhai.gt_shanhai.common.item.PatternRecipeIdMatchPolicy;
import com.dishanhai.gt_shanhai.common.item.PatternRecipeExecutionGuard;
import com.dishanhai.gt_shanhai.common.item.RecipeTypePatternSearchHelper;
import com.dishanhai.gt_shanhai.common.item.RecipeTypePatternSlotAccess;
import com.dishanhai.gt_shanhai.common.item.RecipeTypeSharedSearchSets;
import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialModuleRecipeLogic;
import com.dishanhai.gt_shanhai.common.item.SelectedRecipePattern;
import com.dishanhai.gt_shanhai.common.item.SuperDiskArrayInventory;
import com.dishanhai.gt_shanhai.common.item.SuperDiskArrayItem;
import com.dishanhai.gt_shanhai.common.item.VirtualPatternBufferMachineAccess;
import com.dishanhai.gt_shanhai.common.item.VirtualPatternBufferSlotState;
import com.dishanhai.gt_shanhai.common.item.VirtualPatternEncodingHelper;
import com.dishanhai.gt_shanhai.common.item.WildcardPatternBridge;
import com.dishanhai.gt_shanhai.common.item.terminal.StellarTerminalDetail;
import com.dishanhai.gt_shanhai.common.item.terminal.ShanhaiTerminalReport;
import com.dishanhai.gt_shanhai.common.item.terminal.ShanhaiStellarRemoteUIHolder;
import com.dishanhai.gt_shanhai.common.item.WildcardPatternRecipeTypeBinding;
import com.dishanhai.gt_shanhai.common.patternmover.HostPatternMoverBatch;
import com.dishanhai.gt_shanhai.api.machine.IRecipeThreadDisplay;
import com.dishanhai.gt_shanhai.common.machine.part.cloud.StellarCloudSource;
import com.dishanhai.gt_shanhai.common.machine.part.cloud.StellarCloudSavedData;
import com.dishanhai.gt_shanhai.common.machine.part.cloud.StellarCloudAEIdentity;
import com.dishanhai.gt_shanhai.common.machine.part.cloud.StellarCloudSlotIndex;
import com.dishanhai.gt_shanhai.common.machine.part.cloud.StellarCloudPatterns;
import com.dishanhai.gt_shanhai.common.machine.part.cloud.StellarCloudPatternState;
import com.dishanhai.gt_shanhai.common.machine.part.cloud.StellarCloudMaterials;
import com.dishanhai.gt_shanhai.common.machine.part.cloud.StellarCloudRecoveryState;
import com.dishanhai.gt_shanhai.common.machine.part.cloud.StellarCloudLibraryMachine;
import com.dishanhai.gt_shanhai.common.machine.part.cloud.StellarCloudConfiguratorUi;
import com.dishanhai.gt_shanhai.common.machine.part.cloud.StellarCloudUiContract;
import com.dishanhai.gt_shanhai.mixin.MEPatternBufferSlot2PatternAccessor;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.gui.fancy.ConfiguratorPanel;
import com.gregtechceu.gtceu.api.gui.fancy.FancyMachineUIWidget;
import com.gregtechceu.gtceu.api.gui.fancy.IFancyConfigurator;
import com.gregtechceu.gtceu.api.gui.fancy.TabsWidget;
import com.gregtechceu.gtceu.api.gui.GuiTextures;
import com.gregtechceu.gtceu.api.gui.UITemplate;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.feature.IRecipeLogicMachine;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiController;
import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.part.MultiblockPartMachine;
import com.gregtechceu.gtceu.api.machine.TickableSubscription;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.GTRecipeType;
import com.gregtechceu.gtceu.api.recipe.ingredient.FluidIngredient;
import com.gregtechceu.gtceu.api.capability.recipe.FluidRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.common.data.GTRecipeTypes;
import com.gregtechceu.gtceu.common.item.IntCircuitBehaviour;
import com.gregtechceu.gtceu.integration.ae2.machine.trait.GridNodeHolder;
import com.gregtechceu.gtceu.integration.ae2.utils.SerializableManagedGridNode;
import com.gregtechceu.gtceu.integration.ae2.slot.ExportOnlyAEFluidSlot;
import com.gregtechceu.gtceu.integration.ae2.slot.ExportOnlyAEItemSlot;
import com.gregtechceu.gtceu.api.gui.widget.LongInputWidget;
import com.gregtechceu.gtceu.utils.FormattingUtil;
import com.lowdragmc.lowdraglib.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib.gui.texture.GuiTextureGroup;
import com.lowdragmc.lowdraglib.gui.texture.ColorRectTexture;
import com.lowdragmc.lowdraglib.gui.texture.ColorBorderTexture;
import com.lowdragmc.lowdraglib.gui.texture.ResourceTexture;
import com.lowdragmc.lowdraglib.gui.texture.TextTexture;
import com.lowdragmc.lowdraglib.gui.modular.IUIHolder;
import com.lowdragmc.lowdraglib.gui.modular.ModularUI;
import com.lowdragmc.lowdraglib.gui.modular.ModularUIContainer;
import com.lowdragmc.lowdraglib.gui.widget.ButtonWidget;
import com.lowdragmc.lowdraglib.gui.widget.DraggableScrollableWidgetGroup;
import com.lowdragmc.lowdraglib.gui.widget.ImageWidget;
import com.lowdragmc.lowdraglib.gui.widget.LabelWidget;
import com.lowdragmc.lowdraglib.gui.widget.SlotWidget;
import com.lowdragmc.lowdraglib.gui.widget.SwitchWidget;
import com.lowdragmc.lowdraglib.gui.widget.Widget;
import com.lowdragmc.lowdraglib.gui.widget.WidgetGroup;
import com.lowdragmc.lowdraglib.misc.ItemStackTransfer;
import com.lowdragmc.lowdraglib.side.fluid.FluidStack;
import com.lowdragmc.lowdraglib.syncdata.annotation.DescSynced;
import com.lowdragmc.lowdraglib.syncdata.annotation.Persisted;
import com.lowdragmc.lowdraglib.syncdata.field.ManagedFieldHolder;
import it.unimi.dsi.fastutil.ints.Int2ReferenceMap;
import it.unimi.dsi.fastutil.ints.Int2ReferenceMaps;
import it.unimi.dsi.fastutil.ints.Int2ReferenceOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.IntConsumer;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2LongMap;
import it.unimi.dsi.fastutil.objects.Object2LongMaps;
import it.unimi.dsi.fastutil.objects.Object2LongOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectArraySet;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import it.unimi.dsi.fastutil.objects.ObjectSet;
import it.unimi.dsi.fastutil.Pair;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;

import org.gtlcore.gtlcore.api.gui.MEPatternCatalystUIManager;

import org.gtlcore.gtlcore.client.gui.widget.PatternCycleWidget;
import org.gtlcore.gtlcore.common.machine.multiblock.part.ae.MEPatternBufferPartMachineBase;
import org.gtlcore.gtlcore.common.machine.multiblock.part.ae.MEPatternBufferRecipeHandlerTrait;
import org.gtlcore.gtlcore.integration.ae2.AEUtils;
import org.gtlcore.gtlcore.utils.NumberUtils;
import com.dishanhai.gt_shanhai.common.machine.output.OutputMultiplierResolver;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.HashMap;
import java.util.HashSet;
import java.util.function.IntPredicate;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * 星律样板总成：沿用 GTLCore 库存ME样板总成的库存输入語義，並接入超級樣板總成的 IV 類型入口。
 * 库存输入区域"真扣料时才实时提取"的消耗语义继承父类；周期同步与配方模拟阶段的可用量查询
 * 改走 StorageService 增量缓存（syncStockInput / findStock*Key 覆写），不再对全网做模拟提取遍历。
 */
public class RecipeTypePatternBufferPartMachine extends StellarSuperPatternBufferPartMachine
        implements RecipeTypePatternSlotAccess, ICraftingRequester {

    public static final int DEFAULT_PATTERNS_PER_ROW = 10;
    public static final int DEFAULT_ROWS_PER_PAGE = 10;
    public static final int DEFAULT_MAX_PAGES = 10;
    public static final int DEFAULT_PATTERN_COUNT = DEFAULT_PATTERNS_PER_ROW * DEFAULT_ROWS_PER_PAGE * DEFAULT_MAX_PAGES;
    public static final int DEFAULT_WILDCARD_SLOTS_PER_PAGE = 10;
    public static final int DEFAULT_WILDCARD_MAX_PAGES = 2;
    public static final int DEFAULT_WILDCARD_SLOT_COUNT =
            DEFAULT_WILDCARD_SLOTS_PER_PAGE * DEFAULT_WILDCARD_MAX_PAGES;
    private static final int REMOTE_PLAYER_INVENTORY_HEIGHT = 80;
    private static final IGuiTexture STOCK_INPUT_ICON =
            new ResourceTexture("gt_shanhai:textures/gui/stock_input_panel.png");
    private static final IGuiTexture STRONG_MATCH_ICON =
            new ResourceTexture("gt_shanhai:textures/gui/strong_pattern_match.png");
    private static final IGuiTexture WILDCARD_INPUT_ICON = new TextTexture("*");
    /**
     * 宿主倍率来源是多方聚合（万象核心、维护仓、其他来源及固定广播），不能只靠某一个来源的回调。
     * 平稳时错峰读取，发现变化后下一 tick 复核，避免把交替跳变当作稳定倍率。
     */
    private static final long OUTPUT_MULTIPLIER_HOST_CHECK_TICKS = 5L;
    /**
     * 主机配方类型只服务红框告警，不参与发配数量。量子计算机每个成功推送会读两次，
     * 收集本身会展开全部配方类型。缓存 20 tick，告警最多晚 1 秒跟上主机切换。
     */
    private static final long HOST_RECIPE_TYPE_ID_CACHE_TICKS = 20L;
    private static final int[] NO_ACTIVE_SLOTS = new int[0];
    private static final int[] NO_ACTIVE_UNCACHED_SLOTS = new int[0];
    private static final int PARENT_REFUND = 0;
    private static final int PARENT_SHARED_ITEM = 1;
    private static final int PARENT_SHARED_FLUID = 2;
    private static final int PARENT_SHARED_CIRCUIT = 3;
    private static final int PARENT_BYPRODUCT = 4;
    private static final int PARENT_TERMINAL_VISIBILITY = 5;
    private static final int PARENT_PATTERN_CIRCUIT = 6;
    private static final int PARENT_ADVANCED_ME = 8;
    /** 库存页视口。窗口另加 8 像素边框和 86 像素背包，232 在 GUI 比例 3 下能留在 1080p 屏幕内。 */
    private static final int STOCK_PAGE_MAX_HEIGHT = 232;
    public static final ManagedFieldHolder MANAGED_FIELD_HOLDER = new ManagedFieldHolder(
            RecipeTypePatternBufferPartMachine.class, StellarSuperPatternBufferPartMachine.MANAGED_FIELD_HOLDER);
    private static final String STOCK_ITEM_TRACKER = "ShanhaiPatternBufferItemCraftingTracker";
    private static final String STOCK_FLUID_TRACKER = "ShanhaiPatternBufferFluidCraftingTracker";

    @Persisted
    private String stockTagWhite = "";
    @Persisted
    private String stockTagBlack = "";
    @DescSynced
    @Persisted
    private boolean stockRequestEnabled;
    @Persisted
    private CompoundTag stockManualConfiguration = new CompoundTag();
    @Persisted
    private CompoundTag stockAutomaticConfiguration = new CompoundTag();
    @Persisted
    private CompoundTag stockSuppressedKeys = new CompoundTag();
    @Persisted
    private CompoundTag stockRequestLimits = new CompoundTag();

    private final PatternBufferStockPull stockPull = new PatternBufferStockPull();
    private final long[] stockDraftAmount = new long[CONFIG_SIZE * 2];
    private final long[] stockDraftBatch = new long[CONFIG_SIZE * 2];
    private final boolean[] stockDraftAmountSet = new boolean[CONFIG_SIZE * 2];
    private final boolean[] stockDraftBatchSet = new boolean[CONFIG_SIZE * 2];
    private MultiCraftingTracker stockItemCraftingTracker;
    private MultiCraftingTracker stockFluidCraftingTracker;

    private final CachedPatternPaginationUIManager paginationUIManager;
    private final String[] patternRecipeTypeIds;
    private final String[] patternRecipeTypeTags;
    private final int[] inferredPatternStackHashes;
    private final BitSet configuredPatternSlots = new BitSet();
    private final int[] strictRecipeIdWarningStackHashes;
    private final int[] strongMatchLogStamps;
    @DescSynced
    private String warningSlots = "";
    private BitSet cachedWarningSlots = new BitSet();
    private String cachedWarningSlotsEncoded = "";
    private List<String> cachedHostRecipeTypeIds = List.of();
    private long cachedHostRecipeTypeTick = Long.MIN_VALUE;
    private final BitSet stuckRuntimeWarningSlots = new BitSet();
    private final BitSet strictRecipeIdWarningSlots = new BitSet();
    private final Int2ReferenceOpenHashMap<Object2LongMap<AEItemKey>> stuckRuntimeItemSnapshots =
            new Int2ReferenceOpenHashMap<>();
    private final Int2ReferenceOpenHashMap<Object2LongMap<AEFluidKey>> stuckRuntimeFluidSnapshots =
            new Int2ReferenceOpenHashMap<>();
    private final Int2ReferenceOpenHashMap<String> stuckRuntimeBroadcasts = new Int2ReferenceOpenHashMap<>();
    private final Int2ReferenceOpenHashMap<StellarPatternStuckReport.Entry> stuckRuntimeReports = new Int2ReferenceOpenHashMap<>();
    private String cachedStrongMatchReport = "";
    private long cachedStrongMatchReportTick = Long.MIN_VALUE;
    private int cachedStrongMatchReportHash = Integer.MIN_VALUE;

    @Persisted
    private final ItemStackTransfer wildcardPatternInventory;
    @DescSynced
    @Persisted
    private boolean strongPatternMatchMode;
    @Persisted
    private boolean outputMultiplierModeEnabled;
    @Persisted
    private long patternOutputMultiplier = 1L;
    @DescSynced
    @Persisted
    private long cachedHostOutputMultiplier = 1L;
    private long lastDetectedHostOutputMultiplier = Long.MIN_VALUE;
    private long pendingDetectedHostOutputMultiplier = Long.MIN_VALUE;
    private long lastDetectedUniversalHostOutputMultiplier = Long.MIN_VALUE;
    private long pendingDetectedUniversalHostOutputMultiplier = Long.MIN_VALUE;
    private int lastDetectedForgeRecipeTypeFingerprint = Integer.MIN_VALUE;
    private int pendingDetectedForgeRecipeTypeFingerprint = Integer.MIN_VALUE;
    @Nullable
    private TickableSubscription outputMultiplierHostSyncSubscription;
    private long outputMultiplierConfirmationTick = Long.MIN_VALUE;
    private static final String MOTHER_CIRCUITS_TAG = "gtShanhaiWildcardMotherCircuits";
    private static final String EXPANDED_CIRCUIT_TAG = "gtShanhaiWildcardMotherCircuitIdentity";
    private final int[] wildcardMotherCircuits;
    private final ItemStack[] wildcardMotherIdentities;
    private boolean writingWildcardMother;
    private boolean loadingWildcardMothers;
    private final List<IPatternDetails> wildcardPatterns;
    private final List<List<IPatternDetails>> wildcardPreviewByMother;
    private final List<ItemStack> wildcardPatternStacks;
    private final List<MEPatternBufferPartMachineBase.InternalSlot> wildcardInternalSlots;
    // 山海：通配重建只釋放自己的地址，雲端執行材料的地址在租約期間保持穩定。
    private final StellarCloudSlotIndex extendedSlotIndex = new StellarCloudSlotIndex();
    private final List<MEPatternBufferPartMachineBase.InternalSlot> extendedInternalSlots = new ArrayList<>();
    private final List<Integer> wildcardGlobalSlots = new ArrayList<>();
    private final Map<Integer, Integer> wildcardLocalSlots = new HashMap<>();
    private final Map<CompoundTag, WildcardSlot> wildcardSlots = new LinkedHashMap<>();
    private final BitSet activeWildcardSlots = new BitSet();
    private final WildcardMotherExpansion[] wildcardMotherExpansions;
    private long wildcardAddressSequence;
    private long wildcardRecipeRevision = Long.MIN_VALUE;
    private boolean wildcardCapacityLimited;
    @Persisted @DescSynced private boolean cloudEnabled;
    @Persisted private UUID cloudExecutorId = UUID.randomUUID();
    @DescSynced private String cloudStatus = "gui.gt_shanhai.stellar_cloud.disabled";
    @DescSynced private int cloudPublishedCount;
    private final Map<String, CloudSlot> cloudSlots = new LinkedHashMap<>();
    private final Map<Integer, CloudSlot> cloudBySlot = new HashMap<>();
    private final Map<IPatternDetails, Integer> cloudPatternToSlot = new HashMap<>();
    private List<IPatternDetails> cloudPublishedPatterns = List.of();
    private boolean cloudPublicationDirty;
    private boolean notifyingCloudPatterns;
    private boolean cloudRetirementsPending;
    private StellarCloudSource checkedCloudSource;
    private long checkedCloudLeases = -1L;
    private StellarCloudSource cloudSource;
    private TickableSubscription cloudSubscription;
    private CompoundTag pendingCloudState = new CompoundTag();
    private boolean cloudRestorePending;
    private boolean cloudRemovalHandled;
    private boolean suppressReplayRemovalDrops;
    private java.util.Iterator<UUID> cloudCandidates = java.util.Collections.emptyIterator();
    private CloudCompilation cloudCompilation;
    private static final int CLOUD_CANDIDATES_PER_POLL = 64;
    private Map<UUID, CloudCompilation> cloudCompiledTemplates = new HashMap<>();
    private final Map<CloudRecipeKey, List<ItemStack>> cloudLocalNormalRecipes = new HashMap<>();
    private final Set<ResourceLocation> cloudLocalWildcardRecipes = new HashSet<>();
    private boolean cloudLocalRecipesDirty = true;
    private long jadeRecipeTypesTick = Long.MIN_VALUE;
    private List<String> jadeRecipeTypes = List.of();
    private Set<String> cloudHostTypes = Set.of();
    private long cloudScannedRevision = Long.MIN_VALUE;
    private long cloudMultiplierFingerprint = Long.MIN_VALUE;
    private int cloudTemplateCursor;
    private long cloudScanFinishedTick = Long.MIN_VALUE;
    private Set<String> cloudDesiredKeys = new HashSet<>();
    // 山海：舊外部來源僅保留恢復資料，禁止被原生庫接管或重播。
    private boolean retiredCloudSource;
    private final List<GTRecipe> wildcardResolvedRecipes;
    private final Object2IntMap<IPatternDetails> wildcardPatternToSlot;
    private final Int2ReferenceMap<GTRecipe> wildcardRecipeCache;
    private final Int2ReferenceMap<OutputMultiplierPatternCacheEntry> outputMultiplierPatternCache;
    private final Object2LongOpenHashMap<String> confirmedPatternOutputMultipliers = new Object2LongOpenHashMap<>();
    /** 伪神自身对各配方类型的量化倍率（0 = 无伪神来源）。容器输入/空罐子只吃这个，不含枢纽/线程/引力波叠加层。 */
    private final Object2LongOpenHashMap<String> confirmedPatternForgeMultipliers = new Object2LongOpenHashMap<>();
    private final RecipeTypePatternWildcardPersistence wildcardPersistence;
    @Nullable
    private Supplier<Level> patternPreviewLevelFallback;
    private final InternalInventory combinedTerminalPatternInventory;
    private boolean outputMultiplierPatternsRefreshNeeded = true;
    private boolean refreshingOutputMultiplierPatterns;
    private int[] visibleOutputMultiplierStamps;
    private IntConsumer wildcardRemoveSlotFromMap;
    private boolean rebuildingWildcardPatterns;
    private final Map<AEKey, java.math.BigInteger> stellarOutputOverflow = new LinkedHashMap<>();
    private boolean flushingStellarOverflow;
    private boolean wildcardBatchRebuildPending;
    private final HostPatternMoverBatch.Rebuilder wildcardBatchRebuilder = () -> {
        if (!wildcardBatchRebuildPending || isRemote() || getLevel() == null) return false;
        onWildcardPatternInventoryChanged();
        return true;
    };
    private final int wildcardSlotsPerPage;
    private final int wildcardMaxPages;
    private final int wildcardSlotCount;
    private int selectedWildcardPage;
    private int selectedWildcardMotherSlot;
    private int[] activeSlotsScratch;
    private int[] activeUncachedSlotsScratch;

    public RecipeTypePatternBufferPartMachine(@Nullable IMachineBlockEntity holder) {
        this(holder, DEFAULT_PATTERNS_PER_ROW, DEFAULT_ROWS_PER_PAGE, DEFAULT_MAX_PAGES,
                DEFAULT_WILDCARD_SLOTS_PER_PAGE, DEFAULT_WILDCARD_MAX_PAGES);
    }

    public RecipeTypePatternBufferPartMachine(@Nullable IMachineBlockEntity holder, int patternsPerRow,
            int rowsPerPage, int maxPages) {
        this(holder, patternsPerRow, rowsPerPage, maxPages,
                DEFAULT_WILDCARD_SLOTS_PER_PAGE, DEFAULT_WILDCARD_MAX_PAGES);
    }

    public RecipeTypePatternBufferPartMachine(@Nullable IMachineBlockEntity holder, int patternsPerRow,
            int rowsPerPage, int maxPages, int wildcardSlotsPerPage, int wildcardMaxPages) {
        super(holder, patternsPerRow * rowsPerPage * maxPages, IO.BOTH);
        this.wildcardSlotsPerPage = Math.max(1, wildcardSlotsPerPage);
        this.wildcardMaxPages = Math.max(1, wildcardMaxPages);
        this.wildcardSlotCount = this.wildcardSlotsPerPage * this.wildcardMaxPages;
        this.wildcardMotherCircuits = new int[this.wildcardSlotCount];
        this.wildcardMotherIdentities = new ItemStack[this.wildcardSlotCount];
        this.wildcardMotherExpansions = new WildcardMotherExpansion[this.wildcardSlotCount];
        Arrays.fill(this.wildcardMotherIdentities, ItemStack.EMPTY);
        this.activeSlotsScratch =
                new int[patternsPerRow * rowsPerPage * maxPages + this.wildcardSlotCount];
        this.activeUncachedSlotsScratch =
                new int[patternsPerRow * rowsPerPage * maxPages + this.wildcardSlotCount];
        this.patternRecipeTypeIds = new String[patternsPerRow * rowsPerPage * maxPages];
        Arrays.fill(this.patternRecipeTypeIds, "");
        this.patternRecipeTypeTags = new String[patternsPerRow * rowsPerPage * maxPages];
        this.inferredPatternStackHashes = new int[patternsPerRow * rowsPerPage * maxPages];
        Arrays.fill(this.inferredPatternStackHashes, Integer.MIN_VALUE);
        this.strictRecipeIdWarningStackHashes = new int[patternsPerRow * rowsPerPage * maxPages];
        Arrays.fill(this.strictRecipeIdWarningStackHashes, Integer.MIN_VALUE);
        this.strongMatchLogStamps = new int[patternsPerRow * rowsPerPage * maxPages];
        Arrays.fill(this.strongMatchLogStamps, Integer.MIN_VALUE);
        this.wildcardPatterns = new ObjectArrayList<>();
        this.wildcardPreviewByMother = new ObjectArrayList<>();
        for (int previewSlot = 0; previewSlot < this.wildcardSlotCount; previewSlot++) {
            this.wildcardPreviewByMother.add(new ObjectArrayList<>());
        }
        this.wildcardPatternStacks = new ObjectArrayList<>();
        this.wildcardInternalSlots = new ObjectArrayList<>();
        this.wildcardResolvedRecipes = new ObjectArrayList<>();
        this.wildcardPatternToSlot = new Object2IntOpenHashMap<>();
        this.wildcardPatternToSlot.defaultReturnValue(-1);
        this.wildcardRecipeCache = new Int2ReferenceOpenHashMap<>();
        this.outputMultiplierPatternCache = new Int2ReferenceOpenHashMap<>();
        this.visibleOutputMultiplierStamps = new int[patternsPerRow * rowsPerPage * maxPages];
        this.wildcardPersistence = new RecipeTypePatternWildcardPersistence();
        this.wildcardPatternInventory = new ItemStackTransfer(this.wildcardSlotCount);
        this.wildcardPatternInventory.setFilter(RecipeTypePatternBufferPartMachine::acceptsWildcardMother);
        this.wildcardPatternInventory.setOnContentsChanged(this::onWildcardPatternInventoryChanged);
        this.combinedTerminalPatternInventory = createCombinedTerminalPatternInventory(super.getTerminalPatternInventory());

        int uiWidth = Math.max(patternsPerRow * 18 + 16, 106);
        int uiHeight = rowsPerPage * 18 + 32;
        this.paginationUIManager = new CachedPatternPaginationUIManager(
                patternsPerRow, rowsPerPage, maxPages, uiWidth, uiHeight,
                this::onPatternChange,
                slot -> Boolean.valueOf(slot != null && slot >= 0 && slot < this.cacheRecipe.length && this.cacheRecipe[slot]),
                this::gtShanhai$isPatternSlotWarning,
                getPatternInventory(),
                this::patternPreviewLevel);
        this.paginationUIManager.setSlotTooltip(this::gtShanhai$patternSlotTooltips);
    }

    @Override
    protected MEPatternBufferRecipeHandlerTrait createRecipeHandler(IO io) {
        return new StellarWideBufferTrait(this, io);
    }

    void gtShanhai$bufferOutput(@Nullable AEKey key, long amount) {
        if (key == null || amount <= 0) return;
        long current = buffer.getLong(key);
        long updated = StellarOverflowBuffer.store(stellarOutputOverflow, key, current, amount);
        if (updated != current) buffer.put(key, updated);
        markDirty();
    }

    /** Make room before the parent refunds, retaining its virtual-target stripping mixin. */
    @Override
    protected void refundSlot(Object2LongOpenHashMap<AEItemKey> items,
                              Object2LongOpenHashMap<AEFluidKey> fluids) {
        gtShanhai$reserveRefundSpace(items);
        gtShanhai$reserveRefundSpace(fluids);
        super.refundSlot(items, fluids);
    }

    private <K extends AEKey> void gtShanhai$reserveRefundSpace(Object2LongOpenHashMap<K> inventory) {
        for (var entry : inventory.object2LongEntrySet()) {
            long amount = entry.getLongValue();
            long current = buffer.getLong(entry.getKey());
            if (amount > 0 && current > 0 && amount > Long.MAX_VALUE - current) {
                stellarOutputOverflow.merge(entry.getKey(), java.math.BigInteger.valueOf(current), java.math.BigInteger::add);
                buffer.removeLong(entry.getKey());
                markDirty();
            }
        }
    }

    private void gtShanhai$flushOverflow() {
        if (stellarOutputOverflow.isEmpty() || flushingStellarOverflow) return;
        flushingStellarOverflow = true;
        try {
            IGrid grid = getMainNode().getGrid();
            if (grid == null) return;
            MEStorage storage = grid.getStorageService().getInventory();
            if (storage == null) return;
            long moved = StellarOverflowBuffer.flush(stellarOutputOverflow, 64,
                    (key, amount) -> {
                        long accepted = storage.insert(key, amount, Actionable.MODULATE, actionSource);
                        if (accepted > 0) markDirty();
                        return accepted;
                    });
            if (moved > 0) markDirty();
        } catch (RuntimeException failure) {
            if (getOffsetTimer() % 100 == 0) GTDishanhaiMod.LOGGER.warn("Stellar overflow flush failed at {}", getPos(), failure);
        } finally {
            flushingStellarOverflow = false;
        }
    }

    @Override
    protected MEPatternBufferPartMachineBase.InternalSlot createInternalSlot(int slotIndex) {
        return new StellarPatternBufferInternalSlot(slotIndex);
    }

    @Override
    public boolean pushPattern(IPatternDetails patternDetails, KeyCounter[] inputHolder) {
        Integer cloudSlot = cloudPatternToSlot.get(patternDetails);
        if (cloudSlot != null && !cloudAccepts(cloudSlot)) return false;
        Integer slotIndex = getSlotIndexForPattern(patternDetails);
        boolean accepted = super.pushPattern(patternDetails, inputHolder);
        if (accepted && !isRemote()) {
            notifyParallelRecipeThreads(slotIndex);
        }
        if (accepted && slotIndex != null && gtShanhai$isRuntimeTrackableSlot(slotIndex) && !isRemote()) {
            int slot = slotIndex;
            gtShanhai$clearPatternSlotRuntimeWarning(slot);
            StellarPatternStuckWatch.schedule(
                    this,
                    slot,
                    patternDetails,
                    gtShanhai$getSlotItemInventory(slot),
                    gtShanhai$getSlotFluidInventory(slot),
                    gtShanhai$hostRecipeTypeIds(),
                    gtShanhai$getPatternRecipeTypeId(slot),
                    gtShanhai$getPatternRecipeId(slot),
                    StellarPatternCraftingContext.currentAePlayerId());
        }
        return accepted;
    }

    /** 山海：成功推送才喚醒所屬批次主機，不另行預取或重複扣除樣板材料。 */
    private void notifyParallelRecipeThreads(@Nullable Integer slotIndex) {
        GTRecipeType dispatchType = strongDispatchRecipeType(slotIndex);
        for (IMultiController controller : getControllers()) {
            if (controller.self() instanceof IRecipeLogicMachine host
                    && host.getRecipeLogic() instanceof IRecipeThreadDisplay logic) {
                if (logic instanceof PrimordialModuleRecipeLogic primordial) {
                    primordial.onStellarPatternDispatched(dispatchType);
                } else {
                    logic.onThreadInputsChanged();
                }
            }
        }
    }

    private @Nullable GTRecipeType strongDispatchRecipeType(@Nullable Integer slot) {
        if (!strongPatternMatchMode || slot == null || slot < 0 || slot >= maxPatternCount
                || slot >= getPatternInventory().getSlots() || cloudSlotAt(slot) != null) return null;
        ItemStack stack = getPatternInventory().getStackInSlot(slot);
        return gtShanhai$hasStrongPatternMetadata(stack) && !PatternRecipeTypeHelper.isRecipeLookupPending(stack)
                ? PatternRecipeTypeHelper.resolveRecipeType(PatternRecipeTypeHelper.readRecipeTypeId(stack)) : null;
    }

    private final class StellarPatternBufferInternalSlot extends StockingPatternBufferInternalSlot {

        private StellarPatternBufferInternalSlot(int slotIndex) {
            super(slotIndex);
        }

        @Override
        public boolean isItemActive(boolean simulate) {
            return hasPatternInSlot(getSlotIndex());
        }

        @Override
        public boolean isFluidActive(boolean simulate) {
            return hasPatternInSlot(getSlotIndex());
        }

        @Override
        public boolean testVirtualItemInternal(GTRecipe recipe) {
            if (!super.testVirtualItemInternal(recipe)) return false;
            var targets = VirtualPatternBufferSlotState.getVirtualTargets(getItemInventory());
            if (targets.isEmpty()) return true;
            List<Ingredient> physical = new ArrayList<>();
            boolean overlap = false;
            for (Content content : recipe.getInputContents(ItemRecipeCapability.CAP)) {
                if (content.chance > 0 && content.content instanceof Ingredient ingredient) {
                    physical.add(ingredient);
                    if (!overlap) overlap = targets.keySet().stream().anyMatch(key -> key.matches(ingredient));
                }
            }
            if (!overlap) return true;
            // GTLCore checks one ME slot per recipe; mirrored keys may be stripped from the simulated list.
            return VirtualPatternBufferSlotState.canAllocatePhysicalStock(getItemInventory(),
                    AEUtils.ingredientsMap(physical), (remaining, ingredient, amount) -> stockItemHandler.hasConfig()
                            ? findStockItemKey(ingredient, remaining, Object2LongMaps.emptyMap(), amount, false)
                            : getCacheManager().getBestItemMatch(ingredient, remaining, amount));
        }

        @Override
        public boolean testVirtualFluidInternal(GTRecipe recipe) {
            if (!super.testVirtualFluidInternal(recipe)) return false;
            var targets = VirtualPatternBufferSlotState.getVirtualTargets(getFluidInventory());
            if (targets.isEmpty()) return true;
            List<FluidIngredient> physical = new ArrayList<>();
            boolean overlap = false;
            for (Content content : recipe.getInputContents(FluidRecipeCapability.CAP)) {
                if (content.chance > 0 && content.content instanceof FluidIngredient ingredient) {
                    physical.add(ingredient);
                    if (!overlap) {
                        overlap = targets.keySet().stream().anyMatch(key -> AEUtils.testFluidIngredient(ingredient, key));
                    }
                }
            }
            if (!overlap) return true;
            return VirtualPatternBufferSlotState.canAllocatePhysicalStock(getFluidInventory(),
                    AEUtils.fluidIngredientsMap(physical), (remaining, ingredient, amount) -> stockFluidHandler.hasConfig()
                            ? findStockFluidKey(ingredient, remaining, Object2LongMaps.emptyMap(), amount, false)
                            : getCacheManager().getBestFluidMatch(ingredient, remaining, amount));
        }

        @Override
        public boolean handleItemInternal(Object2LongMap<Ingredient> left, int circuit, boolean simulate) {
            if (simulate) return super.handleItemInternal(left, circuit, true);
            return VirtualPatternBufferSlotState.withPhysicalStock(getItemInventory(),
                    () -> super.handleItemInternal(left, circuit, false));
        }

        @Override
        public boolean handleFluidInternal(Object2LongMap<FluidIngredient> left, boolean simulate) {
            if (simulate) return super.handleFluidInternal(left, true);
            return VirtualPatternBufferSlotState.withPhysicalStock(getFluidInventory(),
                    () -> super.handleFluidInternal(left, false));
        }
    }

    /**
     * 虚拟供料桥接实现：InternalSlot 是父类 protected 内部类型，类体内部直接访问合法，
     * 供 {@code RecipeTypePatternSearchHelper.topUpVirtualSupply} 星律路径绕开反射。
     */
    @Override
    public Object2LongMap<AEItemKey> gtShanhai$getSlotItemInventory(int slot) {
        if (slot < 0 || slot >= getInternalSlotCount()) return null;
        return getInternalSlot(slot).getItemInventory();
    }

    @Override
    public Object2LongMap<AEFluidKey> gtShanhai$getSlotFluidInventory(int slot) {
        if (slot < 0 || slot >= getInternalSlotCount()) return null;
        return getInternalSlot(slot).getFluidInventory();
    }

    @Override
    public boolean gtShanhai$addToSlot(int slot, AEKey key, long amount) {
        if (slot < 0 || slot >= getInternalSlotCount() || key == null || amount <= 0) return false;
        var internal = getInternalSlot(slot);
        internal.add(key, amount);
        updateActiveWildcardSlot(slot, internal);
        return true;
    }

    @Override
    public Pair<Object2LongOpenHashMap<Item>, Object2LongOpenHashMap<Fluid>> getMergedInternalSlot() {
        Pair<Object2LongOpenHashMap<Item>, Object2LongOpenHashMap<Fluid>> merged = super.getMergedInternalSlot();
        Object2LongOpenHashMap<Item> items = merged.left();
        Object2LongOpenHashMap<Fluid> fluids = merged.right();
        for (int slot = 0; slot < getInternalSlotCount(); slot++) {
            MEPatternBufferPartMachineBase.InternalSlot internalSlot = getInternalSlot(slot);
            boolean active = internalSlot.isActive();
            Object2LongMap<AEItemKey> itemTargets = VirtualPatternBufferSlotState
                    .getVirtualTargets(internalSlot.getItemInventory());
            for (Object2LongMap.Entry<AEItemKey> entry : itemTargets.object2LongEntrySet()) {
                AEItemKey key = entry.getKey();
                long internalAmount = active
                        ? Math.min(entry.getLongValue(), internalSlot.getItemInventory().getLong(key)) : 0L;
                long catalystAmount = Math.min(entry.getLongValue(),
                        internalSlot.getItemCatalystInventory().getLong(key));
                gtShanhai$subtractMergedAmount(items, key.toStack().getItem(), internalAmount + catalystAmount);
            }
            Object2LongOpenHashMap<AEItemKey> itemInventory = internalSlot.getItemInventory();
            int virtualCircuit = VirtualPatternBufferSlotState.getVirtualCircuit(itemInventory);
            if (virtualCircuit >= 0 && virtualCircuit <= IntCircuitBehaviour.CIRCUIT_MAX) {
                AEItemKey circuitKey = AEItemKey.of(IntCircuitBehaviour.stack(virtualCircuit));
                if (!itemTargets.containsKey(circuitKey)) {
                    long internalAmount = active ? Math.min(1L, itemInventory.getLong(circuitKey)) : 0L;
                    long catalystAmount = Math.min(1L,
                            internalSlot.getItemCatalystInventory().getLong(circuitKey));
                    gtShanhai$subtractMergedAmount(items, circuitKey.toStack().getItem(),
                            internalAmount + catalystAmount);
                }
            }
            for (Object2LongMap.Entry<AEFluidKey> entry : VirtualPatternBufferSlotState
                    .getVirtualTargets(internalSlot.getFluidInventory()).object2LongEntrySet()) {
                AEFluidKey key = entry.getKey();
                long internalAmount = active
                        ? Math.min(entry.getLongValue(), internalSlot.getFluidInventory().getLong(key)) : 0L;
                long catalystAmount = Math.min(entry.getLongValue(),
                        internalSlot.getFluidCatalystInventory().getLong(key));
                gtShanhai$subtractMergedAmount(fluids, key.getFluid(), internalAmount + catalystAmount);
            }
        }
        return merged;
    }

    private static <T> void gtShanhai$subtractMergedAmount(Object2LongOpenHashMap<T> merged, T key, long amount) {
        if (key == null || amount <= 0L) return;
        long remaining = merged.getLong(key) - amount;
        if (remaining > 0L) {
            merged.put(key, remaining);
        } else {
            merged.removeLong(key);
        }
    }

    /**
     * 存档槽位数与当前配置对账。patternsPerRow/rowsPerPage/maxPages 在放置后被改小时：
     * patternInventory 反序列化按存档旧 Size 重建，而父类 hasPatternArray 等定长数组按当前配置分配，
     * 父类 onLoad 按 patternInventory.getSlots() 遍历并写 hasPatternArray[i]，越界直接 AIOOBE 崩服。
     * 必须在父类 onLoad 之前收缩库存；越界槽的样板延迟 1 tick 掉落在机器位置（此时 AE 网络未就绪无法退回）。
     * 被裁槽位的内部缓冲料在父类反序列化阶段已按新长度截断，此处无法挽回。
     * 另：GTLCore 新版 loadCustomPersistedData 里 cacheRecipeCount 的 arraycopy 也会越界，
     * 由 loadCustomPersistedData 先行截断（RecipeTypePatternCacheCountGuard）。
     */
    private void gtShanhai$reconcilePatternInventorySize() {
        ItemStackTransfer inv = getPatternInventory();
        int expected = maxPatternCount;
        int actual = inv.getSlots();
        if (actual == expected) return;
        int keptCount = Math.min(actual, expected);
        List<ItemStack> kept = new ArrayList<>(keptCount);
        for (int i = 0; i < keptCount; i++) {
            kept.add(inv.getStackInSlot(i));
        }
        List<ItemStack> overflow = new ArrayList<>();
        for (int i = expected; i < actual; i++) {
            ItemStack stack = inv.getStackInSlot(i);
            if (!stack.isEmpty()) overflow.add(stack.copy());
        }
        inv.setSize(expected);
        for (int i = 0; i < keptCount; i++) {
            inv.setStackInSlot(i, kept.get(i));
        }
        if (!overflow.isEmpty() && getLevel() instanceof ServerLevel serverLevel) {
            serverLevel.getServer().tell(new TickTask(1, () -> {
                for (ItemStack stack : overflow) {
                    Block.popResource(serverLevel, getPos(), stack);
                }
            }));
        }
    }

    /** 通配符母槽按当前每页格数和页数对账。调小配置时，高位槽里的样板掉在机器位置。 */
    private void gtShanhai$reconcileWildcardInventorySize() {
        int actual = wildcardPatternInventory.getSlots();
        if (actual == wildcardSlotCount) return;
        int keptCount = Math.min(actual, wildcardSlotCount);
        List<ItemStack> kept = new ArrayList<>(keptCount);
        for (int i = 0; i < keptCount; i++) {
            kept.add(wildcardPatternInventory.getStackInSlot(i));
        }
        List<ItemStack> overflow = new ArrayList<>();
        for (int i = wildcardSlotCount; i < actual; i++) {
            ItemStack stack = wildcardPatternInventory.getStackInSlot(i);
            if (!stack.isEmpty()) overflow.add(stack.copy());
        }
        wildcardPatternInventory.setSize(wildcardSlotCount);
        for (int i = 0; i < keptCount; i++) {
            wildcardPatternInventory.setStackInSlot(i, kept.get(i));
        }
        if (selectedWildcardMotherSlot >= wildcardSlotCount) selectedWildcardMotherSlot = 0;
        if (selectedWildcardPage >= wildcardMaxPages) selectedWildcardPage = 0;
        if (!overflow.isEmpty() && getLevel() instanceof ServerLevel serverLevel) {
            serverLevel.getServer().tell(new TickTask(1, () -> {
                for (ItemStack stack : overflow) {
                    Block.popResource(serverLevel, getPos(), stack);
                }
            }));
        }
    }

    @Override
    public void onMachinePlaced(LivingEntity placer, ItemStack stack) {
        super.onMachinePlaced(placer, stack);
        if (placer instanceof ServerPlayer player) {
            getMainNode().setOwningPlayer(player);
            markDirty();
        }
    }

    @Override
    public void onLoad() {
        gtShanhai$reconcilePatternInventorySize();
        gtShanhai$reconcileWildcardInventorySize();
        super.onLoad();
        rebuildConfiguredPatternSlots();
        // 父类 onLoad 已通过 getRealPattern 构造并发布倍率样板，无需在首次 AE 查询时再解码一遍。
        outputMultiplierPatternsRefreshNeeded = false;
        if ((Object) this instanceof VirtualPatternBufferMachineAccess access) {
            access.gtShanhai$restoreVirtualTargetsFromPatterns(getAvailablePatterns());
        }
        refreshPatternRecipeTypes();
        if (getLevel() instanceof ServerLevel serverLevel) {
            serverLevel.getServer().tell(new TickTask(1, () -> {
                // GTLCore 的載入建表可能排在 server.execute；在它完成後再核對一次。
                if (getHolder().getSelf().isRemoved()) return;
                rebuildConfiguredPatternSlots();
                restoreCloudSlots();
                refreshWildcardPatterns(true);
            }));
        }
        updateOutputMultiplierHostSyncSubscription();
        if (!isRemote()) cloudSubscription = subscribeServerTick(this::tickCloudPatterns);
    }

    @Override
    public void onUnload() {
        if (cloudSubscription != null) { cloudSubscription.unsubscribe(); cloudSubscription = null; }
        if (cloudSource != null) cloudSource.unload();
        if (outputMultiplierHostSyncSubscription != null) {
            outputMultiplierHostSyncSubscription.unsubscribe();
            outputMultiplierHostSyncSubscription = null;
        }
        super.onUnload();
    }

    // ==== 库存输入 AE 查询降载：同步/模拟走 StorageService 增量缓存，真扣料保持父类实时 ====

    /**
     * 只读缓存视图：extract(SIMULATE) 直接返回缓存计数，喂给父类 syncStock 复用其槽位/stockMap 回写。
     * 父类原实现对每个已配置条目做 extract(key, Long.MAX_VALUE, SIMULATE)——请求量永远凑不满，
     * NetworkStorage 必然遍历全网全部挂载存储（性能监测实测单次 syncStockInput ~3ms，
     * 摊成 Jade 平均延迟 73µs）。StorageService 缓存有 watcher 时每 tick 末刷新，
     * 无 watcher 时按需每 tick 至多重建一次，最多旧 1 tick。
     */
    private static final class CachedNetworkAmountView implements MEStorage {

        private static final Component DESCRIPTION = Component.literal("gt_shanhai:cached_stock_view");

        private final KeyCounter cached;

        private CachedNetworkAmountView(KeyCounter cached) {
            this.cached = cached;
        }

        @Override
        public Component getDescription() {
            return DESCRIPTION;
        }

        @Override
        public long extract(AEKey what, long amount, Actionable mode, IActionSource source) {
            // 视图背后没有真实存储，MODULATE 一律拒绝，防止被误当可扣料库存
            if (mode != Actionable.SIMULATE) return 0L;
            long available = cached.get(what);
            return available <= 0L ? 0L : Math.min(available, amount);
        }
    }

    @Nullable
    private KeyCounter gtShanhai$cachedNetworkInventory() {
        IGrid grid = getMainNode().getGrid();
        return grid == null ? null : grid.getStorageService().getCachedInventory();
    }

    @Override
    protected void syncStockInput() {
        KeyCounter cached = gtShanhai$cachedNetworkInventory();
        if (!isRemote() && cached != null) {
            refreshStockTagConfiguration(cached);
        }
        if (cached == null) {
            stockItemHandler.clearStocks();
            stockFluidHandler.clearStocks();
            return;
        }
        MEStorage view = new CachedNetworkAmountView(cached);
        stockItemHandler.syncStock(view);
        stockFluidHandler.syncStock(view);
        if (!isRemote()) {
            requestStockShortages();
        }
    }

    private void refreshStockTagConfiguration(KeyCounter network) {
        PatternBufferStockPull.Refresh refresh = stockPull.refreshItems(
                stockItemHandler.getInventory(), network, getMainNode().getGrid(), getLevel().getGameTime(),
                stockTagWhite, stockTagBlack,
                stockManualConfiguration, stockAutomaticConfiguration, stockSuppressedKeys);
        boolean dirty = false;
        if (refresh.manual != null && !refresh.manual.equals(stockManualConfiguration)) {
            stockManualConfiguration = refresh.manual;
            dirty = true;
        }
        if (refresh.automatic != null && !refresh.automatic.equals(stockAutomaticConfiguration)) {
            stockAutomaticConfiguration = refresh.automatic;
            dirty = true;
        }
        if (refresh.suppressed != null && !refresh.suppressed.equals(stockSuppressedKeys)) {
            stockSuppressedKeys = refresh.suppressed;
            dirty = true;
        }
        if (dirty) {
            markDirty();
        }
        if (refresh.configsChanged) {
            boolean removed = stockItemHandler.onConfigChanged();
            if (removed || refresh.removedConfig) {
                invalidateRecipeCaches();
            }
        }
    }

    private void requestStockShortages() {
        if (!stockRequestEnabled || !isOnline()) {
            return;
        }
        IGrid grid = getMainNode().getGrid();
        if (grid == null) {
            return;
        }
        ensureStockTrackers();
        stockPull.request(stockItemHandler.getInventory(), stockFluidHandler.getInventory(),
                stockRequestLimits, stockItemCraftingTracker, stockFluidCraftingTracker,
                getLevel(), grid.getCraftingService(), this.actionSource);
    }

    private void ensureStockTrackers() {
        if (stockItemCraftingTracker != null) {
            return;
        }
        stockItemCraftingTracker = new MultiCraftingTracker(this, stockItemHandler.getInventory().length);
        stockFluidCraftingTracker = new MultiCraftingTracker(this, stockFluidHandler.getInventory().length);
    }

    /** 已配置条目才允许由库存输入区供料（对齐父类 getAvailableAmount 的 configList 门控）。 */
    private long gtShanhai$cachedConfiguredItemAmount(KeyCounter cached, AEItemKey key) {
        for (ExportOnlyAEItemSlot slot : stockItemHandler.getInventory()) {
            GenericStack config = slot.getConfig();
            if (config != null && key.equals(config.what())) {
                return Math.max(0L, cached.get(key));
            }
        }
        return 0L;
    }

    private long gtShanhai$cachedConfiguredFluidAmount(KeyCounter cached, AEFluidKey key) {
        for (ExportOnlyAEFluidSlot slot : stockFluidHandler.getInventory()) {
            GenericStack config = slot.getConfig();
            if (config != null && key.equals(config.what())) {
                return Math.max(0L, cached.get(key));
            }
        }
        return 0L;
    }

    /**
     * includeCatalyst=true 恰为配方搜索的模拟阶段（handleItemInternal 把 simulate 原样传入）：
     * 每原料一次的全网 Long.MAX_VALUE 模拟提取改为缓存 O(1)。缓存高估会在真扣料阶段被父类
     * 实时复查拦下（check 循环先于消耗，最多浪费一次尝试，不会部分消耗后吞料）；
     * 低估最多 1 tick 后自愈。includeCatalyst=false 是真扣料阶段：委托父类实时查询，不走缓存。
     */
    @Override
    @Nullable
    protected AEItemKey findStockItemKey(Ingredient ingredient, Object2LongMap<AEItemKey> internal,
            Object2LongMap<AEItemKey> catalyst, long needAmount, boolean includeCatalyst) {
        if (!includeCatalyst) {
            return super.findStockItemKey(ingredient, internal, catalyst, needAmount, false);
        }
        Object2LongMap<AEItemKey> virtualTargets = internal instanceof Object2LongOpenHashMap<AEItemKey> inventory
                ? VirtualPatternBufferSlotState.getVirtualTargets(inventory) : Object2LongMaps.emptyMap();
        Object2LongMap<AEItemKey> distinctCatalyst =
                VirtualPatternBufferSlotState.withoutVirtualCatalystMirrors(virtualTargets, internal, catalyst);
        KeyCounter cached = gtShanhai$cachedNetworkInventory();
        if (cached == null) {
            AEItemKey key = super.findStockItemKey(ingredient, internal, distinctCatalyst, needAmount, true);
            if (key != null && key.matches(ingredient)) return key;
        } else {
            for (ItemStack item : ingredient.getItems()) {
                if (item.isEmpty()) continue;
                AEItemKey key = AEItemKey.of(item);
                long amount = NumberUtils.saturatedAdd(internal.getLong(key),
                        gtShanhai$cachedConfiguredItemAmount(cached, key));
                amount = NumberUtils.saturatedAdd(amount, distinctCatalyst.getLong(key));
                if (amount >= needAmount) return key;
            }
            for (ExportOnlyAEItemSlot slot : stockItemHandler.getInventory()) {
                GenericStack config = slot.getConfig();
                if (config == null || !(config.what() instanceof AEItemKey key) || !key.matches(ingredient)) {
                    continue;
                }
                long amount = NumberUtils.saturatedAdd(internal.getLong(key), Math.max(0L, cached.get(key)));
                amount = NumberUtils.saturatedAdd(amount, distinctCatalyst.getLong(key));
                if (amount >= needAmount) return key;
            }
        }
        return VirtualPatternBufferSlotState.findMatchingVirtualTarget(
                virtualTargets, internal, catalyst, needAmount, key -> key.matches(ingredient));
    }

    @Override
    @Nullable
    protected AEFluidKey findStockFluidKey(FluidIngredient ingredient, Object2LongMap<AEFluidKey> internal,
            Object2LongMap<AEFluidKey> catalyst, long needAmount, boolean includeCatalyst) {
        if (!includeCatalyst) {
            return super.findStockFluidKey(ingredient, internal, catalyst, needAmount, false);
        }
        Object2LongMap<AEFluidKey> virtualTargets = internal instanceof Object2LongOpenHashMap<AEFluidKey> inventory
                ? VirtualPatternBufferSlotState.getVirtualTargets(inventory) : Object2LongMaps.emptyMap();
        Object2LongMap<AEFluidKey> distinctCatalyst =
                VirtualPatternBufferSlotState.withoutVirtualCatalystMirrors(virtualTargets, internal, catalyst);
        KeyCounter cached = gtShanhai$cachedNetworkInventory();
        if (cached == null) {
            AEFluidKey key = super.findStockFluidKey(ingredient, internal, distinctCatalyst, needAmount, true);
            if (key != null && AEUtils.testFluidIngredient(ingredient, key)) return key;
        } else {
            for (FluidStack stack : ingredient.getStacks()) {
                if (stack.isEmpty()) continue;
                AEFluidKey key = AEFluidKey.of(stack.getFluid(), stack.getTag());
                long amount = NumberUtils.saturatedAdd(internal.getLong(key),
                        gtShanhai$cachedConfiguredFluidAmount(cached, key));
                amount = NumberUtils.saturatedAdd(amount, distinctCatalyst.getLong(key));
                if (amount >= needAmount) return key;
            }
            for (ExportOnlyAEFluidSlot slot : stockFluidHandler.getInventory()) {
                GenericStack config = slot.getConfig();
                if (config == null || !(config.what() instanceof AEFluidKey key)
                        || !AEUtils.testFluidIngredient(ingredient, key)) {
                    continue;
                }
                long amount = NumberUtils.saturatedAdd(internal.getLong(key), Math.max(0L, cached.get(key)));
                amount = NumberUtils.saturatedAdd(amount, distinctCatalyst.getLong(key));
                if (amount >= needAmount) return key;
            }
        }
        return VirtualPatternBufferSlotState.findMatchingVirtualTarget(
                virtualTargets, internal, catalyst, needAmount,
                key -> AEUtils.testFluidIngredient(ingredient, key));
    }

    @Override
    protected void onPatternChange(int index) {
        jadeRecipeTypesTick = Long.MIN_VALUE;
        cloudLocalRecipesDirty = true;
        clearOutputMultiplierPatternCache();
        super.onPatternChange(index);
        if (configuredPatternSlots != null && index >= 0 && index < maxPatternCount) {
            configuredPatternSlots.set(index, hasPatternInSlot(index));
        }
        if (!isRemote()) {
            RecipeTypePatternSearchHelper.clearPatternSlotState(this, index);
        }
        if (!refreshingOutputMultiplierPatterns) {
            outputMultiplierPatternsRefreshNeeded = publishedProductOutputsMissMultiplier();
        }
        refreshPatternRecipeType(index);
        if (index >= 0 && index < strictRecipeIdWarningStackHashes.length) {
            strictRecipeIdWarningStackHashes[index] = Integer.MIN_VALUE;
            strictRecipeIdWarningSlots.clear(index);
        }
        if (!isRemote() && strongPatternMatchMode && index >= 0 && index < maxPatternCount
                && index < getPatternInventory().getSlots()) {
            ItemStack stack = getPatternInventory().getStackInSlot(index);
            gtShanhai$setStrongPatternMatchWarning(index,
                    !stack.isEmpty() && !gtShanhai$hasStrongPatternMetadata(stack));
        }
        gtShanhai$refreshPatternSlotWarning(index);
    }

    @Override
    protected void refreshAllByProduct() {
        cloudScannedRevision = Long.MIN_VALUE;
        cloudLocalRecipesDirty = true;
        clearOutputMultiplierPatternCache();
        super.refreshAllByProduct();
        rebuildConfiguredPatternSlots();
        outputMultiplierPatternsRefreshNeeded = false;
        refreshPatternRecipeTypes();
        refreshWildcardPatterns(false);
    }

    @Override
    protected void invalidateRecipeCaches() {
        clearOutputMultiplierPatternCache();
        super.invalidateRecipeCaches();
        clearWildcardRecipeCache();
    }

    @Override
    public void onMachineRemoved() {
        if (cloudRemovalHandled) return;
        cloudRemovalHandled = true;
        try {
            StellarRemovalPolicy.handoff(com.dishanhai.gt_shanhai.common.time.ShanhaiClockHooks.inReplayWrite(),
                    this::gtShanhai$handoffRemovedMachine);
        } finally {
            suppressReplayRemovalDrops = com.dishanhai.gt_shanhai.common.time.ShanhaiClockHooks.inReplayWrite();
            try {
                super.onMachineRemoved();
            } finally {
                suppressReplayRemovalDrops = false;
            }
        }
    }

    @Override
    public void clearInventory(com.lowdragmc.lowdraglib.side.item.IItemTransfer inventory) {
        StellarRemovalPolicy.clearInventory(suppressReplayRemovalDrops && inventory == sharedCatalystInventory,
                () -> StellarRemovalPolicy.clearSlots(inventory.getSlots(),
                        i -> !inventory.getStackInSlot(i).isEmpty(),
                        i -> inventory.setStackInSlot(i, ItemStack.EMPTY), inventory::onContentsChanged),
                () -> super.clearInventory(inventory));
    }

    private void gtShanhai$handoffRemovedMachine() {
        if (!(getLevel() instanceof ServerLevel level)) return;
        boolean hadCloudData = cloudRestorePending || !cloudSlots.isEmpty();
        if (cloudRestorePending) restoreCloudSlots();
        boolean runningCloudTask = cloudSlots.values().stream().anyMatch(this::cloudSlotHasRunningTask);
        // 本類並非 IDropSaveMachine：拆除時必須實際交網或交付獨立的 SDA 退料載體。
        for (CloudSlot cloud : cloudSlots.values()) {
            setCloudPublished(cloud, false);
            var internal = getInternalSlot(cloud.slot);
            if ((Object) this instanceof VirtualPatternBufferMachineAccess access)
                access.gtShanhai$indexRefundSlot(internal, internal.getItemInventory(), internal.getFluidInventory());
            refundSlot(internal.getItemInventory(), internal.getFluidInventory());
        }
        rebuildingWildcardPatterns = true;
        // Drain native inputs before the parent clears their patterns. The helper
        // also handles virtual-only slots and reserves space for overflowing counts.
        for (var slot : internalInventory) refundWildcardSlot(slot);
        refundWildcardSlots();
        // AE may accept only a prefix. Any remainder needs a carrier even without cloud slots.
        boolean refunded = buffer.isEmpty()
                || StellarCloudMaterials.deliverRefund(buffer, amounts -> {
                    enqueueStellarRecovery(level, null, amounts);
                    return true;
                });
        if (!cloudRestorePending && !runningCloudTask && refunded && buffer.isEmpty()
                && cloudSlots.values().stream().noneMatch(this::cloudHasMaterial) && releaseRemovedCloudSlots()) {
            if (cloudSource != null) cloudSource.removed();
            for (CloudSlot cloud : cloudSlots.values()) {
                configuredPatternSlots.clear(cloud.slot);
                extendedSlotIndex.release("cloud/" + cloud.key, false);
            }
            cloudSlots.clear(); cloudBySlot.clear(); cloudSource = null;
            cloudPublicationDirty = true;
            pendingCloudState = new CompoundTag();
        }
        if (hadCloudData && (cloudRestorePending || !cloudSlots.isEmpty())) {
            enqueueStellarRecovery(level, snapshotCloudState(), Map.of());
        }
        updateCloudPublication();
        clearInventory(wildcardPatternInventory);
        clearWildcardPatternData(true);
        rebuildingWildcardPatterns = false;
        if (!stellarOutputOverflow.isEmpty()) {
            enqueueStellarRecovery(level, null, Map.copyOf(stellarOutputOverflow));
            stellarOutputOverflow.clear();
        }
    }

    private boolean releaseRemovedCloudSlots() {
        if (cloudSlots.isEmpty()) return true;
        if (!(getLevel() instanceof ServerLevel level)) return false;
        Map<String, Set<UUID>> entriesBySource = new HashMap<>();
        for (CloudSlot slot : cloudSlots.values()) {
            entriesBySource.computeIfAbsent(slot.source, ignored -> new HashSet<>()).add(slot.entry);
        }
        var data = StellarCloudSavedData.get(level);
        boolean complete = true;
        for (var entry : entriesBySource.entrySet()) {
            complete &= data.releaseDetached(entry.getKey(), cloudExecutorId, this, entry.getValue());
        }
        return complete;
    }

    private CompoundTag snapshotCloudState() {
        CompoundTag tag = new CompoundTag(); saveCloudSlots(tag);
        CompoundTag state = tag.getCompound("gtShanhaiCloudSlots").copy();
        state.putLong("recoveryOrigin",pendingCloudState.contains("recoveryOrigin")
                ? pendingCloudState.getLong("recoveryOrigin") : getPos().asLong());
        state.putString("recoveryDimension",pendingCloudState.contains("recoveryDimension")
                ? pendingCloudState.getString("recoveryDimension") : getLevel().dimension().location().toString());
        return state;
    }

    // 退料與未結算執行狀態各自交付一次；落實體被拒時，同一憑證留待原區塊重試。
    private void enqueueStellarRecovery(ServerLevel level, @Nullable CompoundTag pending,
                                        Map<AEKey, java.math.BigInteger> amounts) {
        UUID cellId = UUID.randomUUID();
        ItemStack recovery = new ItemStack(GTDishanhaiMod.SUPER_DISK_ARRAY.get());
        recovery.getOrCreateTag().putUUID(SuperDiskArrayInventory.TAG_UUID, cellId);
        recovery.getOrCreateTag().putBoolean(SuperDiskArrayInventory.TAG_RUNTIME_UUID, true);
        com.dishanhai.gt_shanhai.api.ae.DShanhaiVirtualCellSavedData.get(level.getServer()).updateCellBig(
                cellId, "sda", SuperDiskArrayItem.TOTAL_BYTES, amounts);
        if (pending != null && !pending.isEmpty()) {
            recovery.getOrCreateTag().put(StellarCloudRecoveryState.ITEM_KEY,
                    new StellarCloudRecoveryState(cloudExecutorId,pending).save());
            recovery.setHoverName(Component.translatable("gui.gt_shanhai.stellar_cloud.recovery_item"));
            var lore = new net.minecraft.nbt.ListTag();
            lore.add(net.minecraft.nbt.StringTag.valueOf(Component.Serializer.toJson(Component.translatable(
                    "gui.gt_shanhai.stellar_cloud.recovery_hint",pending.getString("recoveryDimension")
                            + " " + BlockPos.of(pending.getLong("recoveryOrigin")).toShortString()))));
            recovery.getOrCreateTag().getCompound("display").put("Lore",lore);
        }
        StellarRecoverySavedData.get(level.getServer()).enqueue(level, getPos(), recovery);
    }

    @Override
    public net.minecraft.world.InteractionResult onUse(net.minecraft.world.level.block.state.BlockState state,
            Level level, BlockPos pos, Player player, net.minecraft.world.InteractionHand hand,
            net.minecraft.world.phys.BlockHitResult hit) {
        ItemStack held = player.getItemInHand(hand);
        if (held.is(com.dishanhai.gt_shanhai.GTDishanhaiMod.SUPER_DISK_ARRAY.get()) && held.hasTag()
                && held.getTag().contains(StellarCloudRecoveryState.ITEM_KEY,Tag.TAG_COMPOUND)) {
            if (!(player instanceof ServerPlayer server)) return net.minecraft.world.InteractionResult.SUCCESS;
            if (cloudSource != null || !cloudSlots.isEmpty() || cloudRestorePending || !buffer.isEmpty()
                    || !configuredPatternSlots.isEmpty() || !wildcardSlots.isEmpty()
                    || cloudHostWorking() || !level.mayInteract(server,pos)) {
                server.displayClientMessage(Component.translatable("gui.gt_shanhai.stellar_cloud.recovery_busy"),true);
                return net.minecraft.world.InteractionResult.FAIL;
            }
            StellarCloudRecoveryState recovery;
            try { recovery = StellarCloudRecoveryState.load(held.getTag().getCompound(StellarCloudRecoveryState.ITEM_KEY)); }
            catch (RuntimeException invalid) { return net.minecraft.world.InteractionResult.FAIL; }
            CompoundTag restored = recovery.pending();
            if (restored.contains("recoveryOrigin") && (restored.getLong("recoveryOrigin") != pos.asLong()
                    || !restored.getString("recoveryDimension").equals(level.dimension().location().toString()))) {
                server.displayClientMessage(Component.translatable("gui.gt_shanhai.stellar_cloud.recovery_hint",
                        restored.getString("recoveryDimension")+" "+BlockPos.of(restored.getLong("recoveryOrigin")).toShortString()),true);
                return net.minecraft.world.InteractionResult.FAIL;
            }
            cloudExecutorId = recovery.executor(); pendingCloudState = restored; cloudRestorePending = true;
            retiredCloudSource = pendingCloudState.getBoolean("enhanced");
            cloudEnabled = false; cloudScannedRevision = Long.MIN_VALUE; cloudMultiplierFingerprint = Long.MIN_VALUE;
            clearCloudScan(); cloudHostTypes = Set.of();
            restoreCloudSlots(); markDirty();
            // 只轉移專屬恢復資料；SDA 本身及其既有實料後端保留給玩家。
            held.getTag().remove(StellarCloudRecoveryState.ITEM_KEY); held.resetHoverName();
            held.getOrCreateTag().getCompound("display").remove("Lore");
            server.displayClientMessage(Component.translatable("gui.gt_shanhai.stellar_cloud.recovery_loaded"),true);
            return net.minecraft.world.InteractionResult.CONSUME;
        }
        return super.onUse(state,level,pos,player,hand,hit);
    }

    @Override
    public void saveCustomPersistedData(@NotNull CompoundTag tag, boolean forDrop) {
        super.saveCustomPersistedData(tag, forDrop);
        net.minecraft.nbt.ListTag overflowTag = new net.minecraft.nbt.ListTag();
        stellarOutputOverflow.forEach((key, amount) -> {
            CompoundTag entry = key.toTagGeneric();
            entry.putByteArray("gtShanhaiAmount", amount.toByteArray());
            overflowTag.add(entry);
        });
        // On removal the recovery cell owns this material; it must not also enter a machine drop.
        if (!forDrop && !overflowTag.isEmpty()) tag.put("gtShanhaiStellarOverflow", overflowTag);
        else tag.remove("gtShanhaiStellarOverflow");
        saveCloudSlots(tag);
        tag.putIntArray(MOTHER_CIRCUITS_TAG, wildcardMotherCircuits);
        if (forDrop && cloudSlots.isEmpty() && buffer.isEmpty() && !cloudRestorePending) tag.remove("cloudExecutorId");
        if (!forDrop && stockItemCraftingTracker != null && stockFluidCraftingTracker != null) {
            CompoundTag itemTag = new CompoundTag();
            CompoundTag fluidTag = new CompoundTag();
            stockItemCraftingTracker.writeToNBT(itemTag);
            stockFluidCraftingTracker.writeToNBT(fluidTag);
            tag.put(STOCK_ITEM_TRACKER, itemTag);
            tag.put(STOCK_FLUID_TRACKER, fluidTag);
        }
        if (wildcardPersistence.hasPending()) {
            // onLoad 后延迟 1 tick 的恢复还没执行，内存列表是空的：直接回写未消费的
            // pendingSlots，避免这次保存把存档里的通配符槽数据抹掉（保存+崩服组合会永久丢料）。
            wildcardPersistence.writePending(tag);
            return;
        }
        List<CompoundTag> internalSlotData = new ArrayList<>(wildcardInternalSlots.size());
        for (MEPatternBufferPartMachineBase.InternalSlot internalSlot : wildcardInternalSlots) {
            internalSlotData.add(internalSlot.isActive() ? internalSlot.serializeNBT() : null);
        }
        wildcardPersistence.save(tag, 0, wildcardPatternStacks, internalSlotData, wildcardLocalRecipeCache());
    }

    @Override
    public void loadCustomPersistedData(@NotNull CompoundTag tag) {
        // 先于 super：GTLCore 载入 cacheRecipeCount 时按存档长度 arraycopy，配置调小后会越界丢整台。
        RecipeTypePatternCacheCountGuard.clampToSlotCount(tag, maxPatternCount);
        loadingWildcardMothers = true;
        try {
            super.loadCustomPersistedData(tag);
            stellarOutputOverflow.clear();
            var overflowTag = tag.getList("gtShanhaiStellarOverflow", Tag.TAG_COMPOUND);
            for (int i = 0; i < overflowTag.size(); i++) {
                CompoundTag entry = overflowTag.getCompound(i);
                AEKey key = AEKey.fromTagGeneric(entry);
                byte[] bytes = entry.getByteArray("gtShanhaiAmount");
                if (key == null || bytes.length == 0) throw new IllegalStateException("Invalid stellar overflow entry");
                java.math.BigInteger amount = new java.math.BigInteger(bytes);
                if (amount.signum() <= 0) throw new IllegalStateException("Invalid stellar overflow amount");
                stellarOutputOverflow.merge(key, amount, java.math.BigInteger::add);
            }
            int[] storedCircuits = tag.getIntArray(MOTHER_CIRCUITS_TAG);
            for (int i = 0; i < wildcardMotherCircuits.length; i++) {
                wildcardMotherCircuits[i] = i < storedCircuits.length ? normalizeMotherCircuit(storedCircuits[i]) : 0;
            }
            rememberMotherIdentities(false);
        } finally {
            loadingWildcardMothers = false;
        }
        pendingCloudState = tag.getCompound("gtShanhaiCloudSlots").copy();
        cloudRestorePending = !pendingCloudState.isEmpty();
        wildcardPersistence.load(tag);
        if (tag.contains(STOCK_ITEM_TRACKER) || tag.contains(STOCK_FLUID_TRACKER)) {
            ensureStockTrackers();
            if (tag.contains(STOCK_ITEM_TRACKER)) {
                stockItemCraftingTracker.readFromNBT(tag.getCompound(STOCK_ITEM_TRACKER));
            }
            if (tag.contains(STOCK_FLUID_TRACKER)) {
                stockFluidCraftingTracker.readFromNBT(tag.getCompound(STOCK_FLUID_TRACKER));
            }
        }
    }

    @Override
    public boolean pasteFromTag(net.minecraft.nbt.CompoundTag tag) {
        UUID executor = cloudExecutorId;
        CompoundTag pending = pendingCloudState;
        boolean restoring = cloudRestorePending;
        CompoundTag configuration = tag.copy();
        configuration.remove("cloudExecutorId"); configuration.remove("gtShanhaiCloudSlots");
        boolean result = super.pasteFromTag(configuration);
        cloudExecutorId = executor; pendingCloudState = pending; cloudRestorePending = restoring;
        // 闪存可能从不同槽位配置的总成复制而来，同样存在尺寸错配。
        gtShanhai$reconcilePatternInventorySize();
        rebuildConfiguredPatternSlots();
        refreshPatternRecipeTypes();
        return result;
    }

    @Override
    public net.minecraft.nbt.CompoundTag cutToTag(net.minecraft.nbt.CompoundTag tags) {
        net.minecraft.nbt.CompoundTag result = super.cutToTag(tags);
        result.remove("cloudExecutorId"); result.remove("gtShanhaiCloudSlots");
        rebuildConfiguredPatternSlots();
        refreshPatternRecipeTypes();
        return result;
    }

    @Override
    public String gtShanhai$getPatternRecipeTypeId(int slot) {
        if (slot < 0) return "";
        CloudSlot cloud = cloudSlotAt(slot);
        if (cloud != null) return cloud.recipe == null || cloud.recipe.recipeType.registryName == null
                ? "" : cloud.recipe.recipeType.registryName.toString();
        String typeId;
        if (slot < patternRecipeTypeIds.length) {
            if (slot < getPatternInventory().getSlots()) {
                ItemStack stack = getPatternInventory().getStackInSlot(slot);
                String taggedTypeId = PatternRecipeTypeHelper.readRecipeTypeId(stack);
                // 明確標記類型的槽只讀單一欄位；推斷類型仍需偵測輸入／輸出被原地修改。
                if (!Objects.equals(patternRecipeTypeTags[slot], taggedTypeId)
                        || (!taggedTypeId.equals(patternRecipeTypeIds[slot])
                                && inferredPatternStackHashes[slot] != stackKeyHash(stack))) {
                    refreshPatternRecipeType(slot);
                }
            }
            typeId = patternRecipeTypeIds[slot];
        } else {
            int localSlot = wildcardLocalIndex(slot);
            if (localSlot < 0 || localSlot >= wildcardResolvedRecipes.size()) return "";
            GTRecipe recipe = wildcardResolvedRecipes.get(localSlot);
            typeId = recipe == null || recipe.recipeType == null || recipe.recipeType.registryName == null
                    ? "" : recipe.recipeType.registryName.toString();
        }
        return typeId == null ? "" : typeId;
    }

    /** 卡死告警用。普通槽讀樣板 NBT，通配展開槽讀已解析配方，不在推樣板熱路徑上重掃配方表。 */
    public String gtShanhai$getPatternRecipeId(int slot) {
        if (slot < 0) return "";
        CloudSlot cloud = cloudSlotAt(slot);
        if (cloud != null) return cloud.recipe == null ? "" : cloud.recipe.id.toString();
        if (slot >= maxPatternCount) {
            int localSlot = wildcardLocalIndex(slot);
            if (localSlot < 0 || localSlot >= wildcardResolvedRecipes.size()) return "";
            GTRecipe recipe = wildcardResolvedRecipes.get(localSlot);
            return recipe == null || recipe.id == null ? "" : recipe.id.toString();
        }
        if (slot >= getPatternInventory().getSlots()) return "";
        return PatternRecipeTypeHelper.readRecipeId(getPatternInventory().getStackInSlot(slot));
    }

    @Override
    public GTRecipe gtShanhai$getPatternRecipe(int slot) {
        return gtShanhai$getPatternRecipe(slot, gtShanhai$getPatternInferenceInputs());
    }

    @Override
    public GTRecipe gtShanhai$getPatternRecipe(int slot, GenericStack[] availableCatalystInputs) {
        CloudSlot cloud = cloudSlotAt(slot);
        if (cloud != null) return cloudHasMaterial(cloud) || cloudAccepts(slot) ? cloud.recipe : null;
        if (slot >= maxPatternCount) {
            int localSlot = wildcardLocalIndex(slot);
            return localSlot >= 0 && localSlot < wildcardResolvedRecipes.size()
                    ? wildcardResolvedRecipes.get(localSlot) : null;
        }
        if (slot < 0 || slot >= patternRecipeTypeIds.length || slot >= getPatternInventory().getSlots()) return null;
        ItemStack stack = getPatternInventory().getStackInSlot(slot);
        if (stack.isEmpty()) return null;
        if (PatternRecipeTypeHelper.isRecipeLookupPending(stack)) return null;
        String recipeId = PatternRecipeTypeHelper.readRecipeId(stack);
        String recipeTypeId = PatternRecipeTypeHelper.readRecipeTypeId(stack);
        if (strongPatternMatchMode && (recipeId.isEmpty() || recipeTypeId.isEmpty())) {
            gtShanhai$setStrongPatternMatchWarning(slot, true);
            gtShanhai$logStrongMatchReject(slot, stack, recipeTypeId, recipeId, "",
                    new StellarPatternStrongMatchMessages.Report(
                            StellarPatternStrongMatchMessages.Kind.MISSING, "").line(500));
            return null;
        }
        if (strongPatternMatchMode && !PatternRecipeIdMatchPolicy.hasTypePrefix(recipeTypeId, recipeId)) {
            gtShanhai$setStrongPatternMatchWarning(slot, true);
            gtShanhai$logStrongMatchReject(slot, stack, recipeTypeId, recipeId, "",
                    new StellarPatternStrongMatchMessages.Report(
                            StellarPatternStrongMatchMessages.Kind.PREFIX, recipeId).line(500));
            return null;
        }
        GTRecipe recipe = PatternRecipeTypeHelper.resolveRecipeForPattern(getLevel(), recipeTypeId, recipeId);
        if (recipe != null && PatternRecipeTypeHelper.storedRecipeFitsPattern(stack, getLevel(), recipe)) {
            patternRecipeTypeIds[slot] = recipe.recipeType.registryName.toString();
            patternRecipeTypeTags[slot] = recipeTypeId;
            if (!recipeTypeId.equals(patternRecipeTypeIds[slot])) {
                inferredPatternStackHashes[slot] = stackKeyHash(stack);
            }
            if (strongPatternMatchMode) {
                gtShanhai$setStrongPatternMatchWarning(slot, false);
                if (slot < strongMatchLogStamps.length) {
                    strongMatchLogStamps[slot] = Integer.MIN_VALUE;
                }
            }
            return recipe;
        }
        if (strongPatternMatchMode) {
            gtShanhai$setStrongPatternMatchWarning(slot, true);
            String resolvedId = recipe == null || recipe.getId() == null ? "" : recipe.getId().toString();
            StellarPatternStrongMatchMessages.Report report = recipe == null
                    ? new StellarPatternStrongMatchMessages.Report(
                            StellarPatternStrongMatchMessages.Kind.UNRESOLVED,
                            PatternRecipeTypeHelper.describeResolveMiss(getLevel(), recipeTypeId, recipeId))
                    : new StellarPatternStrongMatchMessages.Report(
                            StellarPatternStrongMatchMessages.Kind.IDENTITY,
                            PatternRecipeTypeHelper.explainStoredRecipeMismatch(stack, getLevel(), recipe));
            gtShanhai$logStrongMatchReject(slot, stack, recipeTypeId, recipeId, resolvedId, report.line(500));
            return null;
        }
        // 只读：本槽同时在向 AE 网络供货，绝不能像过去那样借"自愈"之机悄悄改写 NBT
        // （AEItemKey 含 NBT，改动即变身份，见 PatternRecipeTypeHelper.peekRecipe 文档）。
        recipe = PatternRecipeTypeHelper.peekRecipe(
                stack, getLevel(), gtShanhai$mergePatternInferenceInputs(slot, availableCatalystInputs));
        if (recipe != null && recipe.recipeType != null && recipe.recipeType.registryName != null) {
            patternRecipeTypeIds[slot] = recipe.recipeType.registryName.toString();
            patternRecipeTypeTags[slot] = recipeTypeId;
            if (!recipeTypeId.equals(patternRecipeTypeIds[slot])) {
                inferredPatternStackHashes[slot] = stackKeyHash(stack);
            }
        }
        return recipe;
    }

    private void gtShanhai$logStrongMatchReject(int slot, ItemStack stack, String recipeTypeId, String recipeId,
            String resolvedId, String reason) {
        if (isRemote() || slot < 0 || slot >= strongMatchLogStamps.length) return;
        String text = reason == null ? "" : reason.replace('\n', ' ');
        if (text.length() > 500) {
            text = text.substring(0, 500);
        }
        int stamp = 31 * stackKeyHash(stack) + text.hashCode();
        if (strongMatchLogStamps[slot] == stamp) return;
        strongMatchLogStamps[slot] = stamp;
        GTDishanhaiMod.LOGGER.info("[样板强匹配] pos={} slot={} type={} id={} resolved={} reason={}",
                getPos(), slot, recipeTypeId == null || recipeTypeId.isEmpty() ? "<none>" : recipeTypeId,
                recipeId == null || recipeId.isEmpty() ? "<none>" : recipeId,
                resolvedId == null || resolvedId.isEmpty() ? "<none>" : resolvedId, text);
    }

    /**
     * 卡死已经确认时打印。强匹配没拒绝就不会走进上面那条日志，所以取料失败要在这里单独记。
     */
    public void gtShanhai$logStuckDiagnosis(int slot) {
        if (isRemote()) return;
        ItemStack stack = gtShanhai$getPatternStack(slot);
        String typeId = PatternRecipeTypeHelper.readRecipeTypeId(stack);
        String recipeId = PatternRecipeTypeHelper.readRecipeId(stack);
        GTRecipe resolved = PatternRecipeTypeHelper.resolveRecipeForPattern(getLevel(), typeId, recipeId);
        String resolvedId = resolved == null || resolved.getId() == null ? "<none>" : resolved.getId().toString();
        String resolveDetail = resolved == null
                ? PatternRecipeTypeHelper.describeResolveMiss(getLevel(), typeId, recipeId) : "ok";
        String fit = resolved == null ? "<no-recipe>"
                : (PatternRecipeTypeHelper.storedRecipeFitsPattern(stack, getLevel(), resolved)
                        ? "ok" : PatternRecipeTypeHelper.explainStoredRecipeMismatch(stack, getLevel(), resolved));
        if (fit != null && fit.length() > 400) {
            fit = fit.substring(0, 400);
        }
        boolean slotActive = slot >= 0 && slot < getInternalSlotCount() && getInternalSlot(slot).isActive();
        long multiplier = resolvePatternOutputMultiplier(typeId);
        GTDishanhaiMod.LOGGER.info(
                "[样板卡死] pos={} slot={} strong={} active={} type={} id={} resolved={} resolve={} fit={} hostType={} multiplier={} outputMultiplierMode={}",
                getPos(), slot, strongPatternMatchMode, slotActive,
                typeId == null || typeId.isEmpty() ? "<none>" : typeId,
                recipeId == null || recipeId.isEmpty() ? "<none>" : recipeId,
                resolvedId, oneLineDiagnosis(resolveDetail), oneLineDiagnosis(fit),
                gtShanhai$currentHostRecipeTypeIds(), multiplier, outputMultiplierModeEnabled);
    }

    private String gtShanhai$currentHostRecipeTypeIds() {
        StringBuilder text = new StringBuilder();
        for (IMultiController controller : getControllers()) {
            if (!(controller.self() instanceof IRecipeLogicMachine logicMachine)) continue;
            GTRecipeType type = logicMachine.getRecipeType();
            if (text.length() > 0) text.append(", ");
            text.append(type == null || type.registryName == null ? "<none>" : type.registryName.toString());
        }
        return text.length() == 0 ? "<none>" : text.toString();
    }

    private static String oneLineDiagnosis(String text) {
        if (text == null || text.isBlank()) return "<none>";
        return text.replace('\n', ' ').replace('\r', ' ');
    }

    @Override
    public GenericStack[] gtShanhai$getPatternInferenceInputs() {
        List<GenericStack> inputs = new ArrayList<>();
        // 反推缺省催化剂只能看玩家显式放入的共享催化仓/罐。
        // stockItemHandler/stockFluidHandler 的 getStock() 会混入 AE 可见库存、主机并行池或运行中缓存，
        // 用它做 presence 会把当前任务原料误当成可省略输入，导致误缓存和误红框。
        for (int slot = 0; slot < getSharedCatalystInventory().getSlots(); slot++) {
            ItemStack stack = getSharedCatalystInventory().getStackInSlot(slot);
            if (!stack.isEmpty()) {
                inputs.add(new GenericStack(AEItemKey.of(stack), stack.getCount()));
            }
        }
        for (int tank = 0; tank < getSharedCatalystTank().getTanks(); tank++) {
            FluidStack stack = getSharedCatalystTank().getFluidInTank(tank);
            if (stack == null || stack.isEmpty()) continue;
            inputs.add(new GenericStack(gtShanhai$fluidKey(stack), stack.getAmount()));
        }
        return inputs.toArray(GenericStack[]::new);
    }

    @Override
    public long gtShanhai$getPatternInferenceFingerprint(int slot, long sharedFingerprint) {
        long hash = sharedFingerprint;
        if (slot < 0 || slot >= maxPatternCount) return hash;
        for (int i = 0; i < this.catalystItems[slot].getSlots(); i++) {
            ItemStack stack = this.catalystItems[slot].getStackInSlot(i);
            if (stack.isEmpty()) continue;
            hash = 31L * hash + AEItemKey.of(stack).hashCode();
            hash = 31L * hash + Long.hashCode(stack.getCount());
        }
        for (int tank = 0; tank < this.catalystFluids[slot].getTanks(); tank++) {
            FluidStack stack = this.catalystFluids[slot].getFluidInTank(tank);
            if (stack == null || stack.isEmpty()) continue;
            hash = 31L * hash + gtShanhai$fluidKey(stack).hashCode();
            hash = 31L * hash + Long.hashCode(stack.getAmount());
        }
        return hash;
    }

    private GenericStack[] gtShanhai$mergePatternInferenceInputs(int slot,
            @Nullable GenericStack[] sharedInputs) {
        int sharedCount = sharedInputs == null ? 0 : sharedInputs.length;
        List<GenericStack> inputs = new ArrayList<>(sharedCount + 18);
        if (sharedInputs != null) {
            for (GenericStack input : sharedInputs) {
                if (input != null && input.what() != null && input.amount() > 0L) {
                    inputs.add(input);
                }
            }
        }
        for (int i = 0; i < this.catalystItems[slot].getSlots(); i++) {
            ItemStack stack = this.catalystItems[slot].getStackInSlot(i);
            if (!stack.isEmpty()) {
                inputs.add(new GenericStack(AEItemKey.of(stack), stack.getCount()));
            }
        }
        for (int tank = 0; tank < this.catalystFluids[slot].getTanks(); tank++) {
            FluidStack stack = this.catalystFluids[slot].getFluidInTank(tank);
            if (stack != null && !stack.isEmpty()) {
                inputs.add(new GenericStack(gtShanhai$fluidKey(stack), stack.getAmount()));
            }
        }
        return inputs.toArray(GenericStack[]::new);
    }

    private static AEFluidKey gtShanhai$fluidKey(FluidStack stack) {
        return stack.getTag() == null
                ? AEFluidKey.of(stack.getFluid())
                : AEFluidKey.of(stack.getFluid(), stack.getTag());
    }

    public IPatternDetails gtShanhai$applyOutputMultiplier(IPatternDetails pattern, ItemStack stack) {
        if (!outputMultiplierModeEnabled || pattern == null || getLevel() == null) return pattern;
        String recipeTypeId = PatternRecipeTypeHelper.readRecipeTypeId(stack);
        long multiplier = resolvePatternOutputMultiplier(recipeTypeId);
        long forgeMultiplier = resolvePatternForgeMultiplier(recipeTypeId);
        long recipeRevision = DShanhaiRecipeModifierAPI.getPatternCacheRevision();
        int cacheKey = makeOutputMultiplierPatternCacheKey(pattern, stack, recipeTypeId, multiplier, forgeMultiplier, recipeRevision);
        OutputMultiplierPatternCacheEntry cached = outputMultiplierPatternCache.get(cacheKey);
        if (cached != null && cached.matches(pattern, stack, recipeTypeId, multiplier, forgeMultiplier, recipeRevision)) {
            return cached.pattern();
        }
        IPatternDetails rewritten = VirtualPatternEncodingHelper.rewritePatternOutputMultiplier(
                pattern, getLevel(), recipeTypeId, multiplier, forgeMultiplier);
        // 改寫失敗也要記住。否則 AE 每次重建提供者都會再掃整份配方表。
        outputMultiplierPatternCache.put(cacheKey,
                new OutputMultiplierPatternCacheEntry(pattern, stack, recipeTypeId, multiplier, forgeMultiplier,
                        recipeRevision, rewritten));
        return rewritten;
    }

    public boolean isOutputMultiplierModeEnabled() {
        return outputMultiplierModeEnabled;
    }

    public boolean isStrongPatternMatchMode() {
        return strongPatternMatchMode;
    }

    public void setStrongPatternMatchMode(boolean enabled) {
        if (strongPatternMatchMode == enabled) return;
        strongPatternMatchMode = enabled;
        gtShanhai$invalidateStrongMatchReport();
        markDirty();
        Arrays.fill(strictRecipeIdWarningStackHashes, Integer.MIN_VALUE);
        int[] activeSlots = gtShanhai$getActiveSlots();
        for (int slot : activeSlots) {
            if (slot >= 0 && slot < maxPatternCount) {
                removeSlotFromGTRecipeCache(slot);
                if (enabled) {
                    ItemStack stack = getPatternInventory().getStackInSlot(slot);
                    if (!stack.isEmpty() && !gtShanhai$hasStrongPatternMetadata(stack)) {
                        gtShanhai$setStrongPatternMatchWarning(slot, true);
                    }
                }
            }
        }
        RecipeTypePatternSearchHelper.clearPatternState(this);
        if (!enabled && !strictRecipeIdWarningSlots.isEmpty()) {
            BitSet slots = (BitSet) strictRecipeIdWarningSlots.clone();
            strictRecipeIdWarningSlots.clear();
            for (int slot = slots.nextSetBit(0); slot >= 0; slot = slots.nextSetBit(slot + 1)) {
                gtShanhai$refreshPatternSlotWarning(slot);
            }
        }
    }

    public long getPatternOutputMultiplier() {
        return clampOutputMultiplier(patternOutputMultiplier);
    }

    public void setOutputMultiplierModeEnabled(boolean enabled) {
        if (enabled && !outputMultiplierModeEnabled) {
            lastDetectedHostOutputMultiplier = Long.MIN_VALUE;
            pendingDetectedHostOutputMultiplier = Long.MIN_VALUE;
            lastDetectedForgeRecipeTypeFingerprint = Integer.MIN_VALUE;
            pendingDetectedForgeRecipeTypeFingerprint = Integer.MIN_VALUE;
            lastDetectedUniversalHostOutputMultiplier = Long.MIN_VALUE;
            pendingDetectedUniversalHostOutputMultiplier = Long.MIN_VALUE;
            if (!isRemote()) {
                syncOutputMultiplierFromHost();
                return;
            }
        }
        applyOutputMultiplierSettings(enabled, patternOutputMultiplier);
    }

    public void setPatternOutputMultiplier(long multiplier) {
        applyOutputMultiplierSettings(outputMultiplierModeEnabled, multiplier);
    }

    public long getConnectedHostOutputMultiplier() {
        if (isRemote()) return getCachedHostOutputMultiplier();
        long multiplier = resolveConnectedHostOutputMultiplier();
        updateCachedHostOutputMultiplier(multiplier);
        return getCachedHostOutputMultiplier();
    }

    private long resolveConnectedHostOutputMultiplier() {
        return clampOutputMultiplier(OutputMultiplierResolver.resolveMaxHostOutputMultiplier(
                getControllers(), getLevel(), getPos()));
    }

    private long resolveConnectedUniversalHostOutputMultiplier() {
        return clampOutputMultiplier(OutputMultiplierResolver.resolveUniversalHostOutputMultiplier(
                getControllers(), getLevel(), getPos()));
    }

    private long resolveConnectedHostOutputMultiplier(@Nullable String recipeTypeId) {
        return clampOutputMultiplier(OutputMultiplierResolver.resolveHostOutputMultiplier(
                getControllers(), getLevel(), getPos(), recipeTypeId));
    }

    private long resolvePatternOutputMultiplier(@Nullable String recipeTypeId) {
        String key = recipeTypeId == null ? "" : recipeTypeId;
        if (confirmedPatternOutputMultipliers.containsKey(key)) {
            return confirmedPatternOutputMultipliers.getLong(key);
        }
        long resolved = Math.max(getPatternOutputMultiplier(), resolveConnectedHostOutputMultiplier(recipeTypeId));
        confirmedPatternOutputMultipliers.put(key, resolved);
        return resolved;
    }

    private long resolvePatternForgeMultiplier(@Nullable String recipeTypeId) {
        String key = recipeTypeId == null ? "" : recipeTypeId;
        if (confirmedPatternForgeMultipliers.containsKey(key)) {
            return confirmedPatternForgeMultipliers.getLong(key);
        }
        long resolved = OutputMultiplierResolver.resolveForgeOutputMultiplier(getControllers(), recipeTypeId);
        confirmedPatternForgeMultipliers.put(key, resolved);
        return resolved;
    }

    private void invalidateConfirmedPatternOutputMultipliers() {
        confirmedPatternOutputMultipliers.clear();
        confirmedPatternForgeMultipliers.clear();
    }

    private long getCachedHostOutputMultiplier() {
        return clampOutputMultiplier(cachedHostOutputMultiplier);
    }

    private void updateCachedHostOutputMultiplier(long multiplier) {
        long clamped = clampOutputMultiplier(multiplier);
        if (cachedHostOutputMultiplier == clamped) return;
        cachedHostOutputMultiplier = clamped;
        markDirty();
    }

    private static long clampOutputMultiplier(long multiplier) {
        return multiplier <= 1L ? 1L : multiplier;
    }

    public void syncOutputMultiplierFromHost() {
        if (isRemote()) return;
        long multiplier = resolveConnectedHostOutputMultiplier();
        long universalMultiplier = resolveConnectedUniversalHostOutputMultiplier();
        int fingerprint = resolveForgeRecipeTypeFingerprint();
        lastDetectedHostOutputMultiplier = multiplier;
        pendingDetectedHostOutputMultiplier = multiplier;
        lastDetectedUniversalHostOutputMultiplier = universalMultiplier;
        pendingDetectedUniversalHostOutputMultiplier = universalMultiplier;
        lastDetectedForgeRecipeTypeFingerprint = fingerprint;
        pendingDetectedForgeRecipeTypeFingerprint = fingerprint;
        updateCachedHostOutputMultiplier(multiplier);
        if (!outputMultiplierModeEnabled || getPatternOutputMultiplier() != universalMultiplier) {
            applyOutputMultiplierSettings(true, universalMultiplier);
            return;
        }
        invalidateConfirmedPatternOutputMultipliers();
        clearOutputMultiplierPatternCache();
        refreshOutputMultiplierPatterns();
        updateOutputMultiplierHostSyncSubscription();
    }

    public void syncOutputMultiplierFromPattern() {
        if (getLevel() == null) return;
        for (int slot = 0; slot < getPatternInventory().getSlots(); slot++) {
            ItemStack stack = getPatternInventory().getStackInSlot(slot);
            if (stack.isEmpty()) continue;
            IPatternDetails pattern = PatternDetailsHelper.decodePattern(stack, getLevel());
            long multiplier = VirtualPatternEncodingHelper.detectPatternOutputMultiplier(
                    pattern, PatternRecipeTypeHelper.readRecipeTypeId(stack));
            if (multiplier > 0) {
                applyOutputMultiplierSettings(true, multiplier);
                return;
            }
        }
    }

    public void refreshOutputMultiplierPatterns() {
        refreshOutputMultiplierPatterns(null);
    }

    private void refreshOutputMultiplierPatterns(@Nullable IntPredicate needsRefresh) {
        if (isRemote() || refreshingOutputMultiplierPatterns) return;
        clearOutputMultiplierPatternCache();
        refreshingOutputMultiplierPatterns = true;
        boolean normalPatternsChanged = false;
        try {
            for (int slot = 0; slot < getPatternInventory().getSlots(); slot++) {
                if (!getPatternInventory().getStackInSlot(slot).isEmpty()
                        && (needsRefresh == null || needsRefresh.test(slot))) {
                    normalPatternsChanged = true;
                    removeSlotFromGTRecipeCache(slot);
                    onPatternChange(slot);
                }
            }
            if (!wildcardPatterns.isEmpty() || wildcardBatchRebuildPending || hasWildcardMother()) {
                refreshWildcardPatterns(false);
            }
        } finally {
            // 父類逐槽更新會要求重建反向索引；連同快取失效一起合併，例外也不留下舊索引。
            refreshingOutputMultiplierPatterns = false;
            outputMultiplierPatternsRefreshNeeded = true;
            if (normalPatternsChanged || needsRefresh == null) reCalculatePatternSlotMap();
            if (needsRefresh == null) {
                invalidateRecipeCaches();
                RecipeTypePatternSearchHelper.clearPatternState(this);
            }
        }
        outputMultiplierPatternsRefreshNeeded = publishedProductOutputsMissMultiplier();
    }

    private boolean hasWildcardMother() {
        for (int slot = 0; slot < wildcardPatternInventory.getSlots(); slot++) {
            if (!wildcardPatternInventory.getStackInSlot(slot).isEmpty()) return true;
        }
        return false;
    }

    @Override
    protected void reCalculatePatternSlotMap() {
        if (refreshingOutputMultiplierPatterns) return;
        super.reCalculatePatternSlotMap();
    }

    private void refreshVisibleOutputMultiplierPatterns(boolean resetSlotCaches) {
        if (isRemote() || !outputMultiplierModeEnabled) return;
        if (!resetSlotCaches && !outputMultiplierPatternsRefreshNeeded) return;
        boolean changed = false;
        for (int slot = 0; slot < getPatternInventory().getSlots() && slot < maxPatternCount; slot++) {
            if (refreshVisibleOutputMultiplierPattern(slot, resetSlotCaches)) {
                changed = true;
            }
        }
        outputMultiplierPatternsRefreshNeeded = publishedProductOutputsMissMultiplier();
        if (changed) {
            reCalculatePatternSlotMap();
            needPatternSync = true;
        }
    }

    private boolean refreshVisibleOutputMultiplierPattern(int slot, boolean resetSlotCaches) {
        if (isRemote() || !outputMultiplierModeEnabled) return false;
        if (slot < 0 || slot >= maxPatternCount || slot >= getPatternInventory().getSlots()) return false;
        ItemStack patternStack = getPatternInventory().getStackInSlot(slot);
        if (patternStack.isEmpty()) return false;
        if (!((Object) this instanceof MEPatternBufferSlot2PatternAccessor access)) return false;

        String slotRecipeTypeId = PatternRecipeTypeHelper.readRecipeTypeId(patternStack);
        long multiplier = resolvePatternOutputMultiplier(slotRecipeTypeId);
        long forgeMultiplier = resolvePatternForgeMultiplier(slotRecipeTypeId);
        if (!resetSlotCaches && visibleOutputMultiplierStampMatches(slot, patternStack, multiplier, forgeMultiplier)) {
            return false;
        }

        Int2ObjectMap<IPatternDetails> slot2PatternMap = access.gtShanhai$getSlot2PatternMap();
        IPatternDetails currentPattern = slot2PatternMap.get(slot);
        IPatternDetails basePattern = createOutputMultiplierBasePattern(slot, patternStack);
        if (basePattern == null) return false;
        IPatternDetails effectivePattern = gtShanhai$applyOutputMultiplier(basePattern, patternStack);
        if (effectivePattern == null) return false;
        if (VirtualPatternEncodingHelper.productOutputsReflectMultiplier(effectivePattern, multiplier)) {
            rememberVisibleOutputMultiplierStamp(slot, patternStack, multiplier, forgeMultiplier);
        }
        // 視圖和 1x 樣板共用 definition。產出數量沒變就不要再標 needPatternSync，否則 AE 每個 tick 重建提供者。
        if (sameVisiblePattern(currentPattern, effectivePattern)) {
            return false;
        }

        slot2PatternMap.put(slot, effectivePattern);
        if (resetSlotCaches) {
            MEPatternBufferPartMachineBase.InternalSlot internalSlot = getInternalSlot(slot);
            internalSlot.getCacheManager().clearAllCaches();
            removeSlotFromGTRecipeCache(slot);
            if ((Object) this instanceof VirtualPatternBufferMachineAccess virtualAccess) {
                virtualAccess.gtShanhai$indexRefundSlot(internalSlot,
                        internalSlot.getItemInventory(), internalSlot.getFluidInventory());
            }
            refundSlot(internalSlot.getItemInventory(), internalSlot.getFluidInventory());
            if (!buffer.isEmpty()) AEUtils.reFunds(buffer, getMainNode().getGrid(), actionSource);
        }
        needPatternSync = true;
        return true;
    }

    private IPatternDetails createOutputMultiplierBasePattern(int slot, ItemStack patternStack) {
        if (getLevel() == null || patternStack.isEmpty()) return null;
        MEPatternBufferPartMachineBase.InternalSlot internalSlot = getInternalSlot(slot);
        return realPatternHelper.processPatternWithCircuit(patternStack,
                circuit -> internalSlot.getCacheManager().setCircuitCache(circuit),
                getLevel(), keepByProduct);
    }

    private boolean publishedProductOutputsMissMultiplier() {
        if (!outputMultiplierModeEnabled || isRemote()) return false;
        if (!((Object) this instanceof MEPatternBufferSlot2PatternAccessor access)) return false;
        Int2ObjectMap<IPatternDetails> slot2PatternMap = access.gtShanhai$getSlot2PatternMap();
        for (int slot = 0; slot < maxPatternCount && slot < getPatternInventory().getSlots(); slot++) {
            ItemStack stack = getPatternInventory().getStackInSlot(slot);
            if (stack.isEmpty()) continue;
            long multiplier = resolvePatternOutputMultiplier(PatternRecipeTypeHelper.readRecipeTypeId(stack));
            IPatternDetails published = slot2PatternMap.get(slot);
            if (!VirtualPatternEncodingHelper.productOutputsReflectMultiplier(published, multiplier)) {
                return true;
            }
        }
        return false;
    }

    private static boolean sameVisiblePattern(IPatternDetails first, IPatternDetails second) {
        if (first == second) return true;
        if (first == null || second == null) return false;
        if (!Objects.equals(first.getDefinition(), second.getDefinition())) return false;
        return sameGenericStacks(first.getOutputs(), second.getOutputs());
    }

    private static boolean sameGenericStacks(GenericStack[] first, GenericStack[] second) {
        if (first == second) return true;
        if (first == null || second == null || first.length != second.length) return false;
        for (int i = 0; i < first.length; i++) {
            GenericStack left = first[i];
            GenericStack right = second[i];
            if (left == right) continue;
            if (left == null || right == null
                    || left.amount() != right.amount()
                    || !Objects.equals(left.what(), right.what())) {
                return false;
            }
        }
        return true;
    }

    private void applyOutputMultiplierSettings(boolean enabled, long multiplier) {
        long clamped = clampOutputMultiplier(multiplier);
        if (outputMultiplierModeEnabled == enabled && patternOutputMultiplier == clamped) return;
        outputMultiplierModeEnabled = enabled;
        patternOutputMultiplier = clamped;
        invalidateConfirmedPatternOutputMultipliers();
        clearOutputMultiplierPatternCache();
        markDirty();
        refreshOutputMultiplierPatterns();
        updateOutputMultiplierHostSyncSubscription();
    }

    private void updateOutputMultiplierHostSyncSubscription() {
        if (isRemote()) return;
        if (outputMultiplierModeEnabled) {
            outputMultiplierHostSyncSubscription = subscribeServerTick(
                    outputMultiplierHostSyncSubscription, this::pollOutputMultiplierHostState);
        } else if (outputMultiplierHostSyncSubscription != null) {
            outputMultiplierHostSyncSubscription.unsubscribe();
            outputMultiplierHostSyncSubscription = null;
            outputMultiplierConfirmationTick = Long.MIN_VALUE;
        }
    }

    private void pollOutputMultiplierHostState() {
        if (!outputMultiplierModeEnabled) return;
        long tick = getOffsetTimer();
        boolean confirm = tick == outputMultiplierConfirmationTick;
        if (!confirm && tick % OUTPUT_MULTIPLIER_HOST_CHECK_TICKS != 0L) return;
        outputMultiplierConfirmationTick = Long.MIN_VALUE;
        OutputMultiplierResolver.HostSnapshot snapshot = OutputMultiplierResolver.resolveHostSnapshot(
                getControllers(), getLevel(), getPos());
        long detected = clampOutputMultiplier(snapshot.maxMultiplier());
        long detectedUniversal = clampOutputMultiplier(snapshot.universalMultiplier());
        int fingerprint = snapshot.forgeFingerprint();
        boolean hostStateChanged = false;
        boolean universalStateChanged = false;
        if (detected == lastDetectedHostOutputMultiplier
                && fingerprint == lastDetectedForgeRecipeTypeFingerprint) {
            // 读值回落到已应用值时必须复位 pending，否则交替翻转会被残留的旧 pending 误"确认"
            pendingDetectedHostOutputMultiplier = detected;
            pendingDetectedForgeRecipeTypeFingerprint = fingerprint;
        } else if (lastDetectedHostOutputMultiplier != Long.MIN_VALUE
                && (!confirm || detected != pendingDetectedHostOutputMultiplier
                || fingerprint != pendingDetectedForgeRecipeTypeFingerprint)) {
            // 防抖：宿主倍率在模块工作↔空闲转换间会瞬时跳变（如增殖核心 idle=10 / working=1000），
            // 每次跳变都触发全量样板重编码（spark 实测单窗口累计 930ms+ 的尖峰热点）。
            // 除首次同步外，要求连续两次轮询读到同一新值才应用；交替翻转永不满足，彻底静音。
            pendingDetectedHostOutputMultiplier = detected;
            pendingDetectedForgeRecipeTypeFingerprint = fingerprint;
            if (!confirm) outputMultiplierConfirmationTick = tick + 1L;
        } else {
            pendingDetectedHostOutputMultiplier = detected;
            lastDetectedHostOutputMultiplier = detected;
            pendingDetectedForgeRecipeTypeFingerprint = fingerprint;
            lastDetectedForgeRecipeTypeFingerprint = fingerprint;
            hostStateChanged = true;
        }

        if (detectedUniversal == lastDetectedUniversalHostOutputMultiplier) {
            pendingDetectedUniversalHostOutputMultiplier = detectedUniversal;
        } else if (lastDetectedUniversalHostOutputMultiplier != Long.MIN_VALUE
                && (!confirm || detectedUniversal != pendingDetectedUniversalHostOutputMultiplier)) {
            pendingDetectedUniversalHostOutputMultiplier = detectedUniversal;
            if (!confirm) outputMultiplierConfirmationTick = tick + 1L;
        } else {
            pendingDetectedUniversalHostOutputMultiplier = detectedUniversal;
            lastDetectedUniversalHostOutputMultiplier = detectedUniversal;
            universalStateChanged = true;
        }

        if (hostStateChanged) {
            int oldPriority = getPatternPriority();
            updateCachedHostOutputMultiplier(detected);
            if (oldPriority != getPatternPriority()) needPatternSync = true;
        }
        if (universalStateChanged && getPatternOutputMultiplier() != detectedUniversal) {
            refreshChangedHostOutputMultiplierPatterns(detectedUniversal);
            return;
        }
        if (hostStateChanged) {
            refreshChangedHostOutputMultiplierPatterns(getPatternOutputMultiplier());
        }
    }

    private void refreshChangedHostOutputMultiplierPatterns(long universalMultiplier) {
        var previousOutputs = new Object2LongOpenHashMap<>(confirmedPatternOutputMultipliers);
        var previousForge = new Object2LongOpenHashMap<>(confirmedPatternForgeMultipliers);
        if (patternOutputMultiplier != universalMultiplier) {
            int oldPriority = getPatternPriority();
            patternOutputMultiplier = universalMultiplier;
            if (oldPriority != getPatternPriority()) needPatternSync = true;
            markDirty();
        }
        invalidateConfirmedPatternOutputMultipliers();
        refreshOutputMultiplierPatterns(slot -> {
            String type = PatternRecipeTypeHelper.readRecipeTypeId(getPatternInventory().getStackInSlot(slot));
            return !previousOutputs.containsKey(type) || !previousForge.containsKey(type)
                    || previousOutputs.getLong(type) != resolvePatternOutputMultiplier(type)
                    || previousForge.getLong(type) != resolvePatternForgeMultiplier(type);
        });
    }

    private int resolveForgeRecipeTypeFingerprint() {
        return OutputMultiplierResolver.resolveForgeRecipeTypeFingerprint(getControllers());
    }

    private int makeOutputMultiplierPatternCacheKey(IPatternDetails pattern, ItemStack stack,
            String recipeTypeId, long multiplier, long forgeMultiplier, long recipeRevision) {
        int result = 31 + patternDefinitionHash(pattern);
        result = 31 * result + stackKeyHash(stack);
        result = 31 * result + Objects.hashCode(recipeTypeId);
        result = 31 * result + Long.hashCode(multiplier);
        result = 31 * result + Long.hashCode(forgeMultiplier);
        result = 31 * result + Long.hashCode(recipeRevision);
        return result;
    }

    private void clearOutputMultiplierPatternCache() {
        if (refreshingOutputMultiplierPatterns) return;
        outputMultiplierPatternCache.clear();
        if (visibleOutputMultiplierStamps != null) {
            Arrays.fill(visibleOutputMultiplierStamps, 0);
        }
    }

    private boolean visibleOutputMultiplierStampMatches(int slot, ItemStack stack, long multiplier,
            long forgeMultiplier) {
        int[] stamps = visibleOutputMultiplierStamps;
        if (stamps == null || slot < 0 || slot >= stamps.length) return false;
        int stamp = stamps[slot];
        return stamp != 0 && stamp == visibleOutputMultiplierStamp(stack, multiplier, forgeMultiplier);
    }

    private void rememberVisibleOutputMultiplierStamp(int slot, ItemStack stack, long multiplier,
            long forgeMultiplier) {
        if (visibleOutputMultiplierStamps == null || slot < 0 || slot >= visibleOutputMultiplierStamps.length) {
            return;
        }
        int stamp = visibleOutputMultiplierStamp(stack, multiplier, forgeMultiplier);
        visibleOutputMultiplierStamps[slot] = stamp == 0 ? 1 : stamp;
    }

    private int visibleOutputMultiplierStamp(ItemStack stack, long multiplier, long forgeMultiplier) {
        int result = 31 + stackKeyHash(stack);
        result = 31 * result + Long.hashCode(multiplier);
        result = 31 * result + Long.hashCode(forgeMultiplier);
        result = 31 * result + Long.hashCode(DShanhaiRecipeModifierAPI.getPatternCacheRevision());
        result = 31 * result + Boolean.hashCode(keepByProduct);
        return result;
    }

    private static int stackKeyHash(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 0;
        int result = 31 + Objects.hashCode(stack.getItem());
        result = 31 * result + stack.getDamageValue();
        result = 31 * result + Objects.hashCode(stack.getTag());
        return result;
    }

    private static int patternDefinitionHash(IPatternDetails pattern) {
        return pattern == null ? 0 : Objects.hashCode(pattern.getDefinition());
    }

    @Override
    public boolean gtShanhai$slotAllowsRecipe(int slot, GTRecipe recipe) {
        if (PatternRecipeExecutionGuard.isAuxiliaryIORecipe(recipe)) return true;
        if (gtShanhai$wildcardSlotRejectsRecipe(slot, recipe)) return false;
        if (strongPatternMatchMode && slot >= 0 && slot < gtShanhai$getPatternSlotCount()) {
            ItemStack stack = gtShanhai$getPatternStack(slot);
            if (stack.isEmpty() || recipe == null || recipe.recipeType == null) return false;
            String patternRecipeId = PatternRecipeTypeHelper.readRecipeId(stack);
            String patternRecipeTypeId = PatternRecipeTypeHelper.readRecipeTypeId(stack);
            if (!PatternRecipeIdMatchPolicy.matchesRegisteredRecipe(patternRecipeTypeId, patternRecipeId,
                    recipe.recipeType.registryName, PatternSlotScopedRecipe.publicId(recipe))) {
                return false;
            }
        }
        String taggedTypeId = gtShanhai$getPatternRecipeTypeId(slot);
        if (PatternRecipeTypeHelper.recipeMatchesTypeId(recipe, taggedTypeId)) return true;
        // 星律共享搜索集：宿主原生搜索命中同组类型的等价配方（如大型化反命中化反槽）时也允许从本槽扣料；
        // 样板身份指纹校验（PatternIdentityMatcher）不受影响，跨槽串配方仍会被拦。
        return recipe != null && recipe.recipeType != null && recipe.recipeType.registryName != null
                && RecipeTypeSharedSearchSets.isShared(taggedTypeId, recipe.recipeType.registryName.toString());
    }

    /** 通配展開槽不在父類 slot2PatternMap；一律以已解析公開 ID 防止庫存驅動串單。 */
    public boolean gtShanhai$wildcardSlotRejectsRecipe(int slot, GTRecipe recipe) {
        if (slot < maxPatternCount) return false;
        GTRecipe resolved = gtShanhai$getPatternRecipe(slot, null);
        ResourceLocation candidateId = PatternSlotScopedRecipe.publicId(recipe);
        return resolved == null || candidateId == null
                || !candidateId.equals(PatternSlotScopedRecipe.publicId(resolved));
    }

    @Override
    public int gtShanhai$getPatternSlotCount() {
        return getInternalSlotCount();
    }

    @Override
    public ItemStack gtShanhai$getPatternStack(int slot) {
        CloudSlot cloud = cloudSlotAt(slot);
        if (cloud != null) return cloudHasMaterial(cloud) || cloudAccepts(slot) ? cloud.stack : ItemStack.EMPTY;
        if (slot >= 0 && slot < maxPatternCount) {
            return getPatternInventory().getStackInSlot(slot);
        }
        int localSlot = wildcardLocalIndex(slot);
        return localSlot >= 0 && localSlot < wildcardPatternStacks.size()
                ? wildcardPatternStacks.get(localSlot) : ItemStack.EMPTY;
    }

    public boolean gtShanhai$isPatternSlotWarning(int slot) {
        if (slot < 0 || slot >= maxPatternCount) return false;
        if (strongPatternMatchMode && slot < getPatternInventory().getSlots()) {
            ItemStack stack = getPatternInventory().getStackInSlot(slot);
            int stackHash = stackKeyHash(stack);
            if (strictRecipeIdWarningStackHashes[slot] != stackHash) {
                strictRecipeIdWarningStackHashes[slot] = stackHash;
                boolean strictWarning = !stack.isEmpty() && !gtShanhai$hasStrongPatternMetadata(stack);
                if (isRemote()) {
                    strictRecipeIdWarningSlots.set(slot, strictWarning);
                } else {
                    gtShanhai$setStrongPatternMatchWarning(slot, strictWarning);
                }
            }
        }
        return gtShanhai$warningSlotSet().get(slot) || strictRecipeIdWarningSlots.get(slot);
    }

    public int gtShanhai$getWarningSlotCount() {
        return gtShanhai$warningSlotSet().cardinality();
    }

    public int gtShanhai$getStuckWarningSlotCount() {
        return stuckRuntimeWarningSlots.cardinality();
    }

    public void gtShanhai$setPatternSlotWarning(int slot, boolean warning) {
        if (slot < 0 || slot >= maxPatternCount) return;
        BitSet slots = (BitSet) gtShanhai$warningSlotSet().clone();
        if (slots.get(slot) == warning) return;
        slots.set(slot, warning);
        warningSlots = StellarPatternWarningPolicy.encodeWarningSlots(slots);
        cachedWarningSlots = (BitSet) slots.clone();
        cachedWarningSlotsEncoded = warningSlots;
        if (!isRemote()) {
            markDirty();
        }
    }

    public void gtShanhai$setPatternSlotStuckWarning(int slot,
            Object2LongMap<AEItemKey> itemSnapshot, Object2LongMap<AEFluidKey> fluidSnapshot) {
        if (!gtShanhai$isRuntimeTrackableSlot(slot)) return;
        Object2LongMap<AEItemKey> items = gtShanhai$copyPositiveSnapshot(itemSnapshot);
        Object2LongMap<AEFluidKey> fluids = gtShanhai$copyPositiveSnapshot(fluidSnapshot);
        if (items.isEmpty() && fluids.isEmpty()) {
            gtShanhai$clearPatternSlotRuntimeWarning(slot);
            return;
        }
        stuckRuntimeWarningSlots.set(slot);
        stuckRuntimeItemSnapshots.put(slot, items);
        stuckRuntimeFluidSnapshots.put(slot, fluids);
        if (slot < maxPatternCount) {
            gtShanhai$setPatternSlotWarning(slot, true);
        }
    }

    public void gtShanhai$rememberStuckBroadcast(int slot, String text) {
        if (!gtShanhai$isRuntimeTrackableSlot(slot) || text == null || text.isEmpty()) return;
        stuckRuntimeBroadcasts.put(slot, text);
    }

    public void gtShanhai$rememberStuckReport(int slot, StellarPatternStuckReport.Entry entry) {
        if (gtShanhai$isRuntimeTrackableSlot(slot) && entry != null) stuckRuntimeReports.put(slot, entry);
    }

    /** 歷史條目被叉掉後，槽位按鈕不能再拿這份快照把同一條報告打開。 */
    public void gtShanhai$forgetDismissedStuckReport(int slot) {
        if (gtShanhai$isRuntimeTrackableSlot(slot)) stuckRuntimeReports.remove(slot);
    }

    public ShanhaiTerminalReport gtShanhai$buildStuckReport() {
        gtShanhai$clearResolvedRuntimeWarnings();
        if (getLevel() instanceof ServerLevel level) {
            return StellarPatternWarningHistory.get(level.getServer()).build(level.dimension().location(), getPos());
        }
        return StellarPatternStuckReport.build(getLevel().dimension().location(), getPos(), List.of());
    }

    public @Nullable StellarPatternStuckReport.Entry gtShanhai$getStuckReportEntry(int slot) {
        gtShanhai$clearResolvedRuntimeWarnings();
        if (getLevel() instanceof ServerLevel level) {
            var entries = StellarPatternWarningHistory.get(level.getServer()).entries(level.dimension().location(), getPos());
            for (int index = entries.size() - 1; index >= 0; index--) if (entries.get(index).slot() == slot) return entries.get(index);
        }
        return stuckRuntimeReports.get(slot);
    }

    public void gtShanhai$clearPatternSlotRuntimeWarning(int slot) {
        if (!gtShanhai$isRuntimeTrackableSlot(slot)) return;
        gtShanhai$clearPatternSlotRuntimeSnapshot(slot);
        if (slot < maxPatternCount) {
            gtShanhai$refreshPatternSlotWarning(slot);
        }
    }

    public void gtShanhai$clearPatternSlotWarnings() {
        boolean hadWarnings = warningSlots != null && !warningSlots.isEmpty();
        gtShanhai$clearPatternSlotRuntimeSnapshots();
        strictRecipeIdWarningSlots.clear();
        if (!hadWarnings) return;
        warningSlots = "";
        cachedWarningSlots = new BitSet();
        cachedWarningSlotsEncoded = "";
        if (!isRemote()) {
            markDirty();
        }
    }

    @Override
    protected @Nullable Integer getSlotIndexForPattern(IPatternDetails pattern) {
        Integer cloudSlot = cloudPatternToSlot == null ? null : cloudPatternToSlot.get(pattern);
        if (cloudSlot != null) return cloudAccepts(cloudSlot) ? cloudSlot : null;
        Integer normalSlot = super.getSlotIndexForPattern(pattern);
        if (normalSlot != null) return normalSlot;
        if (wildcardPatternToSlot == null) return null;
        int slot = wildcardPatternToSlot.getInt(pattern);
        if (slot < 0) return null;
        // Some multiplied views share the same AE definition as their former output amounts.
        IPatternDetails registered = wildcardPatterns.get(wildcardLocalIndex(slot));
        return sameVisiblePattern(registered, pattern) ? slot : null;
    }

    @Override
    protected int getInternalSlotCount() {
        return maxPatternCount + (extendedSlotIndex == null ? 0 : extendedSlotIndex.extent());
    }

    @Override
    protected MEPatternBufferPartMachineBase.InternalSlot getInternalSlot(int slot) {
        if (slot >= 0 && slot < maxPatternCount) return super.getInternalSlot(slot);
        int localSlot = slot - maxPatternCount;
        if (extendedInternalSlots != null && localSlot >= 0 && localSlot < extendedInternalSlots.size()) {
            return extendedInternalSlots.get(localSlot);
        }
        throw new IndexOutOfBoundsException("Wildcard pattern slot: " + slot);
    }

    @Override
    protected int[] getActiveAndUnCachedSlots() {
        gtShanhai$clearResolvedRuntimeWarnings();
        int slotCount = getInternalSlotCount();
        if (activeUncachedSlotsScratch.length < slotCount) {
            activeUncachedSlotsScratch = Arrays.copyOf(activeUncachedSlotsScratch, slotCount);
        }

        int activeCount = 0;
        for (int slotIndex = nextActiveSlotCandidate(0); slotIndex >= 0 && slotIndex < slotCount;
                slotIndex = nextActiveSlotCandidate(slotIndex + 1)) {
            if (isActiveSlot(slotIndex) && !hasRecipeCacheInSlot(slotIndex)) {
                activeUncachedSlotsScratch[activeCount++] = slotIndex;
            }
        }
        return activeCount == 0
                ? NO_ACTIVE_UNCACHED_SLOTS
                : Arrays.copyOf(activeUncachedSlotsScratch, activeCount);
    }

    @Override
    protected int[] getActiveSlots() {
        return gtShanhai$getActiveSlots();
    }

    @Override
    public int[] gtShanhai$getActiveSlots() {
        gtShanhai$clearResolvedRuntimeWarnings();
        int slotCount = getInternalSlotCount();
        if (activeSlotsScratch.length < slotCount) {
            activeSlotsScratch = Arrays.copyOf(activeSlotsScratch, slotCount);
        }

        int activeCount = 0;
        for (int slotIndex = nextActiveSlotCandidate(0); slotIndex >= 0 && slotIndex < slotCount;
                slotIndex = nextActiveSlotCandidate(slotIndex + 1)) {
            if (isActiveSlot(slotIndex)) {
                activeSlotsScratch[activeCount++] = slotIndex;
            }
        }
        return activeCount == 0
                ? NO_ACTIVE_SLOTS
                : Arrays.copyOf(activeSlotsScratch, activeCount);
    }

    private int nextActiveSlotCandidate(int start) {
        int configured = configuredPatternSlots.nextSetBit(start);
        int wildcard = activeWildcardSlots.nextSetBit(start);
        if (configured < 0) return wildcard;
        return wildcard < 0 ? configured : Math.min(configured, wildcard);
    }

    private boolean isActiveSlot(int slot) {
        boolean active = getInternalSlot(slot).isActive();
        if (!active) activeWildcardSlots.clear(slot);
        return active;
    }

    @Override
    protected boolean hasRecipeCacheInSlot(int slot) {
        if (cloudSlotAt(slot) != null) return cloudSlotAt(slot).recipe != null;
        if (slot >= 0 && slot < maxPatternCount) return super.hasRecipeCacheInSlot(slot);
        return wildcardRecipeCache != null && wildcardRecipeCache.containsKey(slot);
    }

    @Override
    protected boolean hasPatternInSlot(int slot) {
        if (slot >= 0 && slot < maxPatternCount) return super.hasPatternInSlot(slot);
        CloudSlot cloud = cloudSlotAt(slot);
        if (cloud != null) return cloudHasMaterial(cloud) || cloudAccepts(slot);
        int localSlot = wildcardLocalIndex(slot);
        return wildcardPatterns != null && localSlot >= 0 && localSlot < wildcardPatterns.size();
    }

    @Override
    public int getPatternPriority() {
        // 同物品若還有別處的 1x 樣板，AE 會先用優先級高的。倍率模式必須壓過 1x，否則計畫仍顯示合成 1 個。
        if (outputMultiplierModeEnabled
                && (getPatternOutputMultiplier() > 1L || cachedHostOutputMultiplier > 1L)) {
            return 1;
        }
        return 0;
    }

    @Override
    public List<IPatternDetails> getAvailablePatterns() {
        if (outputMultiplierModeEnabled && !isRemote() && publishedProductOutputsMissMultiplier()) {
            outputMultiplierPatternsRefreshNeeded = true;
        }
        refreshVisibleOutputMultiplierPatterns(false);
        List<IPatternDetails> patterns = super.getAvailablePatterns();
        if (cloudPublishedPatterns.isEmpty()) {
            if (wildcardPatterns == null || wildcardPatterns.isEmpty()) return patterns;
        }
        if (wildcardPatterns == null) return patterns;
        List<IPatternDetails> combined = new ArrayList<>(patterns.size() + wildcardPatterns.size() + cloudPublishedPatterns.size());
        combined.addAll(patterns);
        combined.addAll(wildcardPatterns);
        if (!cloudPublishedPatterns.isEmpty() && cloudEnabled && !retiredCloudSource
                && cloudSource != null && getMainNode().isActive()) {
            Set<String> types = currentCloudHostTypes();
            Predicate<UUID> ownsEntry = cloudSource.checkOwnership(cloudExecutorId);
            String source = cloudSource.sourceId();
            for (IPatternDetails cloudPattern : cloudPublishedPatterns) {
                Integer index = cloudPatternToSlot.get(cloudPattern);
                CloudSlot slot = index == null ? null : cloudSlotAt(index);
                if (slot != null && slot.published && source.equals(slot.source)
                        && ownsEntry.test(slot.entry) && cloudHostAllows(slot, types)) {
                    combined.add(cloudPattern);
                }
            }
        }
        return List.copyOf(combined);
    }

    @Override
    public InternalInventory getTerminalPatternInventory() {
        return combinedTerminalPatternInventory == null
                ? super.getTerminalPatternInventory() : combinedTerminalPatternInventory;
    }

    @Override
    protected @NotNull MEPatternTrait createMETrait() {
        return new CombinedPatternTrait();
    }

    @Override
    protected GridNodeHolder createNodeHolder() {
        return new StockRequestGridNodeHolder(this);
    }

    @Override
    public long insertCraftedItems(ICraftingLink link, AEKey what, long amount, Actionable mode) {
        IGrid grid = getMainNode().getGrid();
        if (grid == null || what == null || amount <= 0L) {
            return 0L;
        }
        MEStorage storage = grid.getStorageService().getInventory();
        if (storage == null) {
            return 0L;
        }
        return storage.insert(what, amount, mode, this.actionSource);
    }

    @Override
    public void jobStateChange(ICraftingLink link) {
        if (stockItemCraftingTracker != null) {
            stockItemCraftingTracker.jobStateChange(link);
        }
        if (stockFluidCraftingTracker != null) {
            stockFluidCraftingTracker.jobStateChange(link);
        }
    }

    @Override
    public ImmutableSet<ICraftingLink> getRequestedJobs() {
        if (stockItemCraftingTracker == null && stockFluidCraftingTracker == null) {
            return ImmutableSet.of();
        }
        ImmutableSet.Builder<ICraftingLink> jobs = ImmutableSet.builder();
        if (stockItemCraftingTracker != null) {
            jobs.addAll(stockItemCraftingTracker.getRequestedJobs());
        }
        if (stockFluidCraftingTracker != null) {
            jobs.addAll(stockFluidCraftingTracker.getRequestedJobs());
        }
        return jobs.build();
    }

    @Override
    public void attachConfigurators(@NotNull ConfiguratorPanel configuratorPanel) {
        List<IFancyConfigurator> parentConfigurators = collectParentConfigurators();
        if (PARENT_REFUND < parentConfigurators.size()) {
            configuratorPanel.attachConfigurators(StellarGlassTexture.configurator(parentConfigurators.get(PARENT_REFUND)));
        }
    }

    @Override
    public void attachSideTabs(TabsWidget sideTabs) {
        super.attachSideTabs(sideTabs);
        List<IFancyConfigurator> parentConfigurators = collectParentConfigurators();
        sideTabs.attachSubTab(createStockInputSidebarPage(parentConfigurators));
        sideTabs.attachSubTab(FancyConfiguratorSidebarPage.single(new WildcardPatternConfigurator()));
        sideTabs.attachSubTab(FancyConfiguratorSidebarPage.single(new CloudPatternConfigurator()));
        sideTabs.attachSubTab(FancyConfiguratorSidebarPage.single(new OutputMultiplierConfigurator()));
        sideTabs.attachSubTab(FancyConfiguratorSidebarPage.single(new StrongPatternMatchConfigurator()));
        sideTabs.attachSubTab(sharedInputsPage(parentConfigurators));
        sideTabs.attachSubTab(patternBehaviorPage(parentConfigurators));
    }

    private List<IFancyConfigurator> collectParentConfigurators() {
        List<IFancyConfigurator> result = new ArrayList<>();
        ConfiguratorPanel collector = new ConfiguratorPanel(0, 0) {
            @Override
            public void attachConfigurators(IFancyConfigurator... configurators) {
                result.addAll(Arrays.asList(configurators));
            }
        };
        super.attachConfigurators(collector);
        return result;
    }

    private FancyConfiguratorSidebarPage createStockInputSidebarPage(List<IFancyConfigurator> configurators) {
        PatternBufferStockRequestConfigurator request = new PatternBufferStockRequestConfigurator(this);
        StockInputConfigurator stockInput = new StockInputConfigurator(request);
        List<IFancyConfigurator> selected = new ArrayList<>(2);
        selected.add(stockInput);
        selected.add(request);
        if (PARENT_ADVANCED_ME < configurators.size()) {
            selected.add(configurators.get(PARENT_ADVANCED_ME));
        }
        return new FancyConfiguratorSidebarPage(stockInput.getTitle(), stockInput.getIcon(),
                stockInput.getTooltips(), selected, 1, STOCK_PAGE_MAX_HEIGHT);
    }

    private FancyConfiguratorSidebarPage sharedInputsPage(List<IFancyConfigurator> configurators) {
        return createGroupedSidebarPage(
                "gui.gt_shanhai.pattern_buffer_shared_inputs", 2, configurators,
                PARENT_SHARED_ITEM, PARENT_SHARED_FLUID, PARENT_SHARED_CIRCUIT);
    }

    private FancyConfiguratorSidebarPage patternBehaviorPage(List<IFancyConfigurator> configurators) {
        return createGroupedSidebarPage(
                "gui.gt_shanhai.pattern_buffer_pattern_behavior", 1, configurators,
                PARENT_BYPRODUCT, PARENT_TERMINAL_VISIBILITY, PARENT_PATTERN_CIRCUIT);
    }

    private FancyConfiguratorSidebarPage createGroupedSidebarPage(
            String titleKey, int firstRowColumns, List<IFancyConfigurator> configurators, int... indices) {
        List<IFancyConfigurator> selected = new ArrayList<>(indices.length);
        for (int index : indices) {
            if (index >= 0 && index < configurators.size()) {
                selected.add(configurators.get(index));
            }
        }
        Component title = Component.translatable(titleKey);
        IGuiTexture icon = selected.isEmpty() ? IGuiTexture.EMPTY : selected.get(selected.size() - 1).getIcon();
        return new FancyConfiguratorSidebarPage(title, icon, List.of(title), selected, firstRowColumns);
    }

    @Override
    public ModularUI createUI(Player player) {
        return RecipeThreadConfigurationPage.createGlassUI(this, player);
    }

    public int stellarPatternUiWidth() {
        return paginationUIManager.getUiWidth();
    }

    public int stellarPatternUiHeight() {
        return paginationUIManager.getUiHeight();
    }

    @Override
    public @NotNull Widget createUIWidget() {
        return createFocusedUIWidget(-1);
    }

    @Override
    public Widget createMainPage(FancyMachineUIWidget widget) {
        if (widget.getGui() != null && widget.getGui().holder instanceof ShanhaiStellarRemoteUIHolder remote) {
            if (remote.mode() == ShanhaiStellarRemoteUIHolder.Mode.FOCUSED_WILDCARD) {
                return createRemoteWildcardContent(remote.wildcardTypeIds(), remote.wildcardTypeNames(), remote.slot());
            }
            if (remote.mode() == ShanhaiStellarRemoteUIHolder.Mode.FULL_PATTERN && isValidRemotePatternSlot(remote.slot())) {
                return createFocusedUIWidget(remote.slot());
            }
        }
        return super.createMainPage(widget);
    }

    private Widget createFocusedUIWidget(int focusedSlot) {
        CachedPatternPaginationUIManager pagination = focusedSlot >= 0
                ? this.paginationUIManager.copyForFocus(focusedSlot) : this.paginationUIManager;
        int width = this.paginationUIManager.getUiWidth();
        int patternBottom = this.paginationUIManager.getUiHeight();
        WidgetGroup group = new WidgetGroup(0, 0, width, patternBottom);
        group.setBackground(StellarGlassTexture.page());
        group.addWidget(new LabelWidget(8, 2, () -> this.isOnline ? "gtceu.gui.me_network.online" : "gtceu.gui.me_network.offline"));
        group.addWidget(StellarGlassTexture.renameButton(width - 78, 2, 70, 10)
                .setText(this.customName)
                .setOnConfirm(this::setCustomName)
                .setButtonTooltips(new Component[]{Component.translatable("gui.gtceu.rename.desc")}));
        MEPatternCatalystUIManager catalystUIManager = createGlassCatalystUIManager(width + 4);
        catalystUIManager.setBackground(StellarGlassTexture.floatingPanel());
        group.waitToAdded(catalystUIManager);
        group.addWidget(pagination.createPaginationUI(catalystUIManager::toggleFor));
        return group;
    }

    @Override
    public @NotNull ManagedFieldHolder getFieldHolder() {
        return MANAGED_FIELD_HOLDER;
    }

    private class StockInputConfigurator implements IFancyConfigurator {

        private final PatternBufferStockRequestConfigurator request;

        private StockInputConfigurator(PatternBufferStockRequestConfigurator request) {
            this.request = request;
        }

        @Override
        public Component getTitle() {
            return Component.translatable("gui.gtlcore.stock_input_config");
        }

        @Override
        public IGuiTexture getIcon() {
            return STOCK_INPUT_ICON;
        }

        @Override
        public Widget createConfigurator() {
            WidgetGroup group = new WidgetGroup(0, 0, 176, 146);
            group.addWidget(new LabelWidget(8, 2,
                    () -> Component.translatable("gui.gtlcore.stock_input_config").getString()));
            group.addWidget(new LabelWidget(130, 2,
                    () -> FormattingUtil.formatNumbers(countConfiguredStockSlots()) + " / 32"));
            group.addWidget(new PatternBufferStockSlotWidget(8, 14, stockItemHandler, stockFluidHandler,
                    RecipeTypePatternBufferPartMachine.this::setPage, page,
                    RecipeTypePatternBufferPartMachine.this));
            group.addWidget(request.createPickPanel(0, 110));
            return group;
        }
    }

    private class OutputMultiplierConfigurator implements IFancyConfigurator {

        @Override
        public Component getTitle() {
            return Component.translatable("gt_shanhai.machine.recipe_type_pattern_buffer.foa_config.title");
        }

        @Override
        public IGuiTexture getIcon() {
            return new TextTexture("x");
        }

        @Override
        public Widget createConfigurator() {
            WidgetGroup group = new WidgetGroup(0, 0, 160, 116);
            group.addWidget(new LabelWidget(6, 4, () -> outputMultiplierModeEnabled
                    ? "§a" + Component.translatable(
                            "gt_shanhai.machine.recipe_type_pattern_buffer.foa_mode.enabled").getString()
                    : "§7" + Component.translatable(
                            "gt_shanhai.machine.recipe_type_pattern_buffer.foa_mode.disabled").getString()));
            group.addWidget(new LabelWidget(6, 22, () -> Component.translatable(
                    "gt_shanhai.machine.recipe_type_pattern_buffer.foa_host_multiplier",
                    getConnectedHostOutputMultiplier()).getString()));
            group.addWidget(new LabelWidget(6, 40,
                    Component.translatable("gt_shanhai.machine.recipe_type_pattern_buffer.foa_multiplier").getString()));
            LongInputWidget multiplierInput = new LongInputWidget(78, 35, 76, 18,
                    RecipeTypePatternBufferPartMachine.this::getPatternOutputMultiplier,
                    RecipeTypePatternBufferPartMachine.this::setPatternOutputMultiplier);
            multiplierInput.setMin(1L).setMax(Long.MAX_VALUE);
            RecipeThreadPanelWidget.styleStellarNumberInput(multiplierInput);
            group.addWidget(multiplierInput);
            group.addWidget(new ButtonWidget(6, 58, 46, 16, glassButton(new TextTexture("§f开关", -1)),
                    click -> setOutputMultiplierModeEnabled(!outputMultiplierModeEnabled)));
            group.addWidget(new ButtonWidget(56, 58, 46, 16, glassButton(new TextTexture("§b读宿主", -1)),
                    click -> syncOutputMultiplierFromHost()));
            group.addWidget(new ButtonWidget(106, 58, 48, 16, glassButton(new TextTexture("§d读样板", -1)),
                    click -> syncOutputMultiplierFromPattern()));
            group.addWidget(new ButtonWidget(6, 78, 148, 16, glassButton(new TextTexture("§e刷新内部样板", -1)),
                    click -> refreshOutputMultiplierPatterns()));
            group.addWidget(new LabelWidget(6, 100, Component.translatable(
                    "gt_shanhai.machine.recipe_type_pattern_buffer.foa_pending_warning").getString())
                    .setHoverTooltips(Component.translatable(
                            "gt_shanhai.machine.recipe_type_pattern_buffer.foa_pending_warning.detail")));
            return group;
        }
    }

    private class StrongPatternMatchConfigurator implements IFancyConfigurator {

        @Override
        public Component getTitle() {
            return Component.translatable("gt_shanhai.machine.recipe_type_pattern_buffer.strong_match.title");
        }

        @Override
        public IGuiTexture getIcon() {
            return STRONG_MATCH_ICON;
        }

        @Override
        public Widget createConfigurator() {
            WidgetGroup group = new WidgetGroup(0, 0, 176, 72);
            group.addWidget(new LabelWidget(6, 4, () -> Component.translatable(
                    isStrongPatternMatchMode()
                            ? "gt_shanhai.machine.recipe_type_pattern_buffer.strong_match.enabled"
                            : "gt_shanhai.machine.recipe_type_pattern_buffer.strong_match.disabled").getString()));
            group.addWidget(new SwitchWidget(6, 24, 14, 12,
                    (click, enabled) -> setStrongPatternMatchMode(enabled))
                    .setTexture(new ColorBorderTexture(-1, 0xFFFF3030), new ColorBorderTexture(-1, 0xFF20B24B))
                    .setPressed(isStrongPatternMatchMode())
                    .setSupplier(RecipeTypePatternBufferPartMachine.this::isStrongPatternMatchMode)
                    .setHoverTooltips(
                            Component.translatable(
                                    "gt_shanhai.machine.recipe_type_pattern_buffer.strong_match.on"),
                            Component.translatable(
                                    "gt_shanhai.machine.recipe_type_pattern_buffer.strong_match.off")));
            group.addWidget(new LabelWidget(24, 26, () -> Component.translatable(
                    "gt_shanhai.machine.recipe_type_pattern_buffer.strong_match.toggle").getString()));
            group.addWidget(new LabelWidget(6, 46, RecipeTypePatternBufferPartMachine.this::gtShanhai$strongMatchReportLine));
            return group;
        }
    }

    private int wildcardPanelWidth() {
        return Math.max(176, 16 + wildcardSlotsPerPage * 18);
    }

    private static IGuiTexture glassButton(IGuiTexture face) {
        return new GuiTextureGroup(StellarGlassTexture.button(), StellarGlassTexture.adapt(face));
    }

    private void addWildcardPageControls(WidgetGroup group, int y, int width, Runnable onChange) {
        group.addWidget(new ButtonWidget(8, y, 24, 12, glassButton(new TextTexture("<<", -1)), click -> {
            if (selectedWildcardPage <= 0) return;
            selectedWildcardPage--;
            onChange.run();
        }));
        group.addWidget(new LabelWidget(width / 2 - 12, y + 2,
                () -> (selectedWildcardPage + 1) + " / " + wildcardMaxPages));
        group.addWidget(new ButtonWidget(width - 32, y, 24, 12, glassButton(new TextTexture(">>", -1)), click -> {
            if (selectedWildcardPage >= wildcardMaxPages - 1) return;
            selectedWildcardPage++;
            onChange.run();
        }));
    }

    private void addWildcardMotherSlots(WidgetGroup group, int originX, int slotY, int buttonY, Runnable onSelect) {
        if (selectedWildcardPage < 0 || selectedWildcardPage >= wildcardMaxPages) selectedWildcardPage = 0;
        int start = selectedWildcardPage * wildcardSlotsPerPage;
        int end = Math.min(start + wildcardSlotsPerPage, wildcardSlotCount);
        for (int slot = start; slot < end; slot++) {
            int column = slot - start;
            int motherSlot = slot;
            group.addWidget(new SlotWidget(wildcardPatternInventory, slot, originX + column * 18, slotY)
                    .setBackground(StellarGlassTexture.slot(), GuiTextures.PATTERN_OVERLAY));
            String slotText = (selectedWildcardMotherSlot == slot ? "§a" : "§7") + (slot + 1);
            group.addWidget(new ButtonWidget(originX + 1 + column * 18, buttonY, 16, 10,
                    glassButton(new TextTexture(slotText, -1)), click -> {
                        selectedWildcardMotherSlot = motherSlot;
                        onSelect.run();
                    }));
        }
    }

    private class WildcardPatternConfigurator implements IFancyConfigurator {

        private WidgetGroup configuratorPage;
        private DraggableScrollableWidgetGroup recipeTypeList;

        @Override
        public Component getTitle() {
            return Component.translatable("gui.gt_shanhai.wildcard_pattern_config");
        }

        @Override
        public IGuiTexture getIcon() {
            return WILDCARD_INPUT_ICON;
        }

        @Override
        public Widget createConfigurator() {
            configuratorPage = new WidgetGroup(0, 0, wildcardPanelWidth(), 192);
            fillConfigurator(configuratorPage);
            return configuratorPage;
        }

        private void fillConfigurator(WidgetGroup group) {
            int width = group.getSize().width;
            List<GTRecipeType> hostTypes =
                    WildcardPatternRecipeTypeBinding.collectHostRecipeTypes(getControllers());
            group.addWidget(new LabelWidget(8, 2,
                    () -> Component.translatable("gui.gt_shanhai.wildcard_pattern_config").getString()));
            addWildcardPageControls(group, 14, width, this::rebuildConfigurator);
            addWildcardMotherSlots(group, 8, 28, 47, this::rebuildConfigurator);
            group.addWidget(new LabelWidget(8, 60,
                    () -> Component.translatable("gui.gt_shanhai.wildcard_pattern_slot",
                            selectedWildcardMotherSlot + 1, currentWildcardRecipeTypeText(hostTypes)).getString()));
            group.addWidget(new LabelWidget(8, 73,
                    () -> Component.translatable("gui.gt_shanhai.wildcard_pattern_expanded",
                            selectedWildcardPreviewPatterns().size()).getString()));
            addMotherCircuitControls(group, selectedWildcardMotherSlot, width);
            group.addWidget(new PatternCycleWidget(8, 109, width - 16, 36,
                    () -> selectedWildcardPreviewPatterns()));

            recipeTypeList = new DraggableScrollableWidgetGroup(8, 147, width - 16, 42);
            recipeTypeList.setBackground(StellarGlassTexture.display());
            recipeTypeList.setYScrollBarWidth(4).setYBarStyle(
                    new ColorRectTexture(0xFF3F4252),
                    new ColorRectTexture(0xFFE0E2EA).setRadius(2));
            group.addWidget(recipeTypeList);
            addRecipeTypeButtons(hostTypes);
        }

        private void addRecipeTypeButtons(List<GTRecipeType> hostTypes) {
            String assignedTypeId = currentWildcardRecipeTypeId();
            int y = 2;
            String autoText = (assignedTypeId.isEmpty() ? "§a> " : "§7")
                    + Component.translatable("gui.gt_shanhai.wildcard_pattern_auto").getString();
            recipeTypeList.addWidget(new ButtonWidget(2, y, 134, 16,
                    glassButton(new TextTexture(autoText, -1)), clickData -> {
                        clearWildcardRecipeType(selectedWildcardMotherSlot);
                        rebuildConfigurator();
                    }));
            y += 18;

            if (hostTypes.isEmpty()) {
                recipeTypeList.addWidget(new ImageWidget(2, y, 134, 16,
                        new TextTexture(Component.translatable(
                                "gui.gt_shanhai.wildcard_pattern_no_host_types").getString(), -1)));
                return;
            }

            for (GTRecipeType type : hostTypes) {
                if (type == null || type.registryName == null) continue;
                boolean selected = type.registryName.toString().equals(assignedTypeId);
                String text = (selected ? "§a> " : "§f") + wildcardRecipeTypeDisplayName(type);
                recipeTypeList.addWidget(new ButtonWidget(2, y, 134, 16,
                        glassButton(new TextTexture(text, -1)), clickData -> {
                            assignWildcardRecipeType(selectedWildcardMotherSlot, type);
                            rebuildConfigurator();
                        }));
                y += 18;
            }
        }

        private void rebuildConfigurator() {
            if (configuratorPage == null) return;
            int scrollY = recipeTypeList == null ? 0 : recipeTypeList.getScrollYOffset();
            configuratorPage.clearAllWidgets();
            fillConfigurator(configuratorPage);
            if (recipeTypeList != null) recipeTypeList.setScrollYOffset(scrollY);
        }
    }

    /** Only the local machine configuration can mutate circuits; remote terminal holders are read-only here. */
    private void addMotherCircuitControls(WidgetGroup group, int motherSlot, int width) {
        // Bind this rendered control to its displayed mother, not the machine-global selection.
        ItemStack[] shownMother = {wildcardPatternInventory.getStackInSlot(motherSlot),
                wildcardPatternInventory.getStackInSlot(motherSlot).copy()};
        group.addWidget(new LabelWidget(8, 87, () -> {
            int circuit = gtShanhai$getWildcardMotherCircuit(motherSlot);
            return Component.translatable("gui.gt_shanhai.mother_circuit.value", motherSlot + 1,
                    circuit == 0 ? Component.translatable("gui.gt_shanhai.mother_circuit.default").getString()
                            : Integer.toString(circuit)).getString();
        }));
        int startX = width - 62;
        for (int delta : new int[]{-1, 0, 1}) {
            String text = delta < 0 ? "−" : delta > 0 ? "+" : "0";
            group.addWidget(new ButtonWidget(startX, 85, 18, 18,
                    glassButton(new TextTexture(text, -1)), click -> {
                        if (click.isRemote || click.button != 0 || group.getGui() == null) return;
                        Player player = group.getGui().entityPlayer;
                        if (!(player instanceof ServerPlayer server) || server.isSpectator()
                                || !server.getAbilities().mayBuild || !cloudUiDisabledReason(player).isEmpty()
                                || MetaMachine.getMachine(server.serverLevel(), getPos()) != this
                                || motherSlot < 0 || motherSlot >= wildcardSlotCount
                                || (shownMother[0] != wildcardPatternInventory.getStackInSlot(motherSlot)
                                || !ItemStack.isSameItemSameTags(shownMother[1], wildcardPatternInventory.getStackInSlot(motherSlot)))) {
                            if (player instanceof ServerPlayer server) server.displayClientMessage(
                                    Component.translatable("gui.gt_shanhai.mother_circuit.denied"), true);
                            return;
                        }
                        int next = delta == 0 ? 0 : gtShanhai$getWildcardMotherCircuit(motherSlot) + delta;
                        if (next < 0 || next > 32) return;
                        if (!gtShanhai$setWildcardMotherCircuit(motherSlot, next)) {
                            server.displayClientMessage(Component.translatable("gui.gt_shanhai.mother_circuit.busy"), true);
                        } else {
                            shownMother[0] = wildcardPatternInventory.getStackInSlot(motherSlot);
                            shownMother[1] = shownMother[0].copy();
                        }
                    }).setHoverTooltips(Component.translatable("gui.gt_shanhai.mother_circuit.hint")));
            startX += 20;
        }
    }

    private List<IPatternDetails> selectedWildcardPreviewPatterns() {
        int slot = selectedWildcardMotherSlot;
        if (slot < 0 || slot >= wildcardPreviewByMother.size()) return List.of();
        List<IPatternDetails> preview = wildcardPreviewByMother.get(slot);
        return preview == null ? List.of() : preview;
    }

    private void addWildcardPreview(int motherSlot, @Nullable IPatternDetails pattern) {
        if (pattern == null || motherSlot < 0 || motherSlot >= wildcardPreviewByMother.size()) return;
        wildcardPreviewByMother.get(motherSlot).add(pattern);
    }

    private String currentWildcardRecipeTypeId() {
        if (selectedWildcardMotherSlot < 0 || selectedWildcardMotherSlot >= wildcardSlotCount) return "";
        return PatternRecipeTypeHelper.readRecipeTypeId(
                wildcardPatternInventory.getStackInSlot(selectedWildcardMotherSlot));
    }

    private String currentWildcardRecipeTypeText(List<GTRecipeType> hostTypes) {
        String typeId = currentWildcardRecipeTypeId();
        if (typeId.isEmpty()) {
            return Component.translatable("gui.gt_shanhai.wildcard_pattern_auto").getString();
        }
        for (GTRecipeType type : hostTypes) {
            if (type != null && type.registryName != null && typeId.equals(type.registryName.toString())) {
                return wildcardRecipeTypeDisplayName(type);
            }
        }
        return Component.translatable("gui.gt_shanhai.wildcard_pattern_unavailable_type", typeId).getString();
    }

    private void assignWildcardRecipeType(int slot, GTRecipeType type) {
        if (slot < 0 || slot >= wildcardSlotCount || type == null || type.registryName == null) return;
        ItemStack stack = wildcardPatternInventory.getStackInSlot(slot);
        if (stack.isEmpty()) return;
        gtShanhai$setWildcardMotherPattern(slot,
                WildcardPatternRecipeTypeBinding.assign(stack, type.registryName.toString()),
                gtShanhai$getWildcardMotherCircuit(slot));
    }

    private void clearWildcardRecipeType(int slot) {
        if (slot < 0 || slot >= wildcardSlotCount) return;
        ItemStack stack = wildcardPatternInventory.getStackInSlot(slot);
        if (stack.isEmpty()) return;
        gtShanhai$setWildcardMotherPattern(slot, WildcardPatternRecipeTypeBinding.clear(stack),
                gtShanhai$getWildcardMotherCircuit(slot));
    }

    private static String wildcardRecipeTypeDisplayName(GTRecipeType type) {
        if (type == null || type.registryName == null) return "unknown";
        String namespace = type.registryName.getNamespace();
        String path = type.registryName.getPath();
        String[] keys = {
                type.registryName.toLanguageKey(),
                "gtceu." + path,
                "gtceu.recipe_type." + path,
                "recipe_type." + path,
                "gtceu.recipe_type." + namespace + "." + path
        };
        for (String key : keys) {
            String translated = Component.translatable(key).getString();
            if (!translated.equals(key)) return translated;
        }
        return path;
    }

    private class CombinedPatternTrait extends MEPatternTrait {

        CombinedPatternTrait() {
            super(RecipeTypePatternBufferPartMachine.this);
        }

        @Override
        public RecipeTypePatternBufferPartMachine getMachine() {
            return RecipeTypePatternBufferPartMachine.this;
        }

        @Override
        public @NotNull ObjectSet<GTRecipe> getCachedGTRecipe() {
            ObjectOpenHashSet<GTRecipe> result = new ObjectOpenHashSet<>();
            for (Int2ReferenceMap.Entry<ObjectSet<GTRecipe>> entry : Int2ReferenceMaps.fastIterable(recipeMultipleCacheMap)) {
                int slot = entry.getIntKey();
                if (slot >= 0 && slot < maxPatternCount && cacheRecipe[slot]
                        && internalInventory[slot].isActive()) {
                    result.addAll(entry.getValue());
                }
            }
            if (wildcardRecipeCache != null && wildcardInternalSlots != null) {
                for (Int2ReferenceMap.Entry<GTRecipe> entry : Int2ReferenceMaps.fastIterable(wildcardRecipeCache)) {
                    int slot = wildcardLocalIndex(entry.getIntKey());
                    if (slot >= 0 && slot < wildcardInternalSlots.size()
                            && wildcardInternalSlots.get(slot).isActive()) {
                        result.add(entry.getValue());
                    }
                }
            }
            for (CloudSlot cloud : cloudSlots.values()) {
                if (cloud.recipe != null && getInternalSlot(cloud.slot).isActive()) result.add(cloud.recipe);
            }
            return result;
        }

        @Override
        public void setSlotCacheRecipe(int index, GTRecipe recipe) {
            CloudSlot cloud = cloudSlotAt(index);
            if (cloud != null) {
                if (recipe != null && recipe.recipeType != GTRecipeTypes.DUMMY_RECIPES) cloud.recipe = recipe;
                return;
            }
            if (index < maxPatternCount) {
                if (recipe != null && recipe.recipeType != GTRecipeTypes.DUMMY_RECIPES) {
                    ObjectSet<GTRecipe> recipes = recipeMultipleCacheMap.computeIfAbsent(index,
                            ignored -> new ObjectArraySet<>());
                    if (recipes.add(recipe)) {
                        cacheRecipe[index] = recipes.size() >= cacheRecipeCount[index];
                    }
                }
                return;
            }
            if (recipe != null && recipe.recipeType != GTRecipeTypes.DUMMY_RECIPES
                    && wildcardInternalSlots != null && wildcardRecipeCache != null
                    && wildcardLocalIndex(index) >= 0) {
                wildcardRecipeCache.put(index, recipe);
                int localSlot = wildcardLocalIndex(index);
                GTRecipe previous = wildcardResolvedRecipes.get(localSlot);
                if (previous == null || !previous.id.equals(recipe.id)) cloudLocalRecipesDirty = true;
                wildcardResolvedRecipes.set(localSlot, recipe);
                ItemStack stack = wildcardPatternStacks.get(localSlot);
                PatternRecipeTypeHelper.writeRecipeType(stack, recipe);
            }
        }

        @Override
        public @NotNull Int2ReferenceMap<ObjectSet<GTRecipe>> getSlot2RecipesCache() {
            Int2ReferenceMap<ObjectSet<GTRecipe>> result = new Int2ReferenceOpenHashMap<>();
            result.putAll(recipeMultipleCacheMap);
            if (wildcardRecipeCache != null) {
                for (Int2ReferenceMap.Entry<GTRecipe> entry : Int2ReferenceMaps.fastIterable(wildcardRecipeCache)) {
                    ObjectSet<GTRecipe> recipes = new ObjectArraySet<>();
                    recipes.add(entry.getValue());
                    result.put(entry.getIntKey(), recipes);
                }
            }
            for (CloudSlot cloud : cloudSlots.values()) {
                if (cloud.recipe != null) {
                    ObjectSet<GTRecipe> recipes = new ObjectArraySet<>(); recipes.add(cloud.recipe);
                    result.put(cloud.slot, recipes);
                }
            }
            return result;
        }

        @Override
        public void setOnPatternChange(IntConsumer removeMapOnSlot) {
            wildcardRemoveSlotFromMap = removeMapOnSlot;
            RecipeTypePatternBufferPartMachine.this.removeSlotFromMap = removeMapOnSlot;
        }

        @Override
        public boolean hasCacheInSlot(int slot) {
            if (cloudSlotAt(slot) != null) return cloudSlotAt(slot).recipe != null;
            return slot >= 0 && slot < maxPatternCount ? cacheRecipe[slot]
                    : wildcardRecipeCache != null && wildcardRecipeCache.containsKey(slot);
        }
    }

    private InternalInventory createCombinedTerminalPatternInventory(InternalInventory normalInventory) {
        return new InternalInventory() {

            @Override
            public int size() {
                return normalInventory.size() + wildcardSlotCount;
            }

            @Override
            public ItemStack getStackInSlot(int slot) {
                if (slot < normalInventory.size()) return normalInventory.getStackInSlot(slot);
                int wildcardSlot = slot - normalInventory.size();
                return wildcardSlot >= 0 && wildcardSlot < wildcardSlotCount
                        ? wildcardPatternInventory.getStackInSlot(wildcardSlot) : ItemStack.EMPTY;
            }

            @Override
            public void setItemDirect(int slot, ItemStack stack) {
                if (slot < normalInventory.size()) {
                    normalInventory.setItemDirect(slot, stack);
                    return;
                }
                int wildcardSlot = slot - normalInventory.size();
                if (wildcardSlot >= 0 && wildcardSlot < wildcardSlotCount) {
                    wildcardPatternInventory.setStackInSlot(wildcardSlot, stack);
                    wildcardPatternInventory.onContentsChanged(wildcardSlot);
                }
            }

            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                if (slot < normalInventory.size()) return normalInventory.isItemValid(slot, stack);
                int wildcardSlot = slot - normalInventory.size();
                return wildcardSlot >= 0 && wildcardSlot < wildcardSlotCount
                        && acceptsWildcardMother(stack);
            }
        };
    }

    private static int normalizeMotherCircuit(int value) {
        return value >= 1 && value <= 32 ? value : 0;
    }

    /** Mother configuration, not runtime circuit: zero means preserve pre-feature behaviour. */
    public int gtShanhai$getWildcardMotherCircuit(int motherSlot) {
        return motherSlot >= 0 && motherSlot < wildcardMotherCircuits.length
                && wildcardPatternInventory != null && motherSlot < wildcardPatternInventory.getSlots()
                ? wildcardMotherCircuits[motherSlot] : 0;
    }

    public boolean gtShanhai$setWildcardMotherCircuit(int motherSlot, int value) {
        if (motherSlot < 0 || motherSlot >= wildcardSlotCount || value < 0 || value > 32
                || wildcardPatternInventory == null || motherSlot >= wildcardPatternInventory.getSlots()) return false;
        return gtShanhai$setWildcardMotherPattern(motherSlot,
                wildcardPatternInventory.getStackInSlot(motherSlot), value);
    }

    /**
     * Commit one mother and its configuration together. False guarantees no write.
     * Once committed, rebuild failures are reported but do not turn success into a retry/duplication.
     * Pending disk-restoration must complete before an editor may replace a mother.
     */
    public boolean gtShanhai$setWildcardMotherPattern(int motherSlot, ItemStack stack, int circuit) {
        if (isRemote() || getLevel() == null || loadingWildcardMothers || writingWildcardMother
                || rebuildingWildcardPatterns || wildcardPersistence.hasPending()
                || motherSlot < 0 || motherSlot >= wildcardSlotCount || circuit < 0 || circuit > 32 || stack == null
                || wildcardPatternInventory == null || motherSlot >= wildcardPatternInventory.getSlots()
                || (!stack.isEmpty() && (!acceptsWildcardMother(stack) || stack.getCount() != 1))) return false;
        ItemStack copy = stack.copy();
        int normalized = copy.isEmpty() ? 0 : normalizeMotherCircuit(circuit);
        writingWildcardMother = true;
        try {
            try {
                wildcardPatternInventory.setStackInSlot(motherSlot, copy);
            } catch (RuntimeException failure) {
                // Some inventory implementations notify after mutation. Never report a committed
                // item as unplaced, even if such a notification unexpectedly throws.
                ItemStack stored = wildcardPatternInventory.getStackInSlot(motherSlot);
                if (!ItemStack.isSameItemSameTags(stored, copy) || stored.getCount() != copy.getCount()) {
                    throw failure;
                }
                GTDishanhaiMod.LOGGER.error("Mother inventory accepted pattern but notification failed at {}", getPos(), failure);
            }
            wildcardMotherCircuits[motherSlot] = normalized;
            wildcardMotherIdentities[motherSlot] = copy.copy();
        } finally {
            writingWildcardMother = false;
        }
        // Inventory owns the item from here on, even if dependent AE publication fails.
        try {
            markDirty();
            onWildcardPatternInventoryChanged();
        } catch (RuntimeException failure) {
            GTDishanhaiMod.LOGGER.error("Mother pattern committed but rebuild failed at {} slot {}",
                    getPos(), motherSlot, failure);
        }
        return true;
    }

    private void rememberMotherIdentities(boolean clearChanged) {
        if (wildcardMotherIdentities == null || wildcardPatternInventory == null) return;
        for (int i = 0; i < wildcardMotherCircuits.length; i++) {
            ItemStack current = i < wildcardPatternInventory.getSlots()
                    ? wildcardPatternInventory.getStackInSlot(i) : ItemStack.EMPTY;
            boolean changed = !ItemStack.isSameItemSameTags(current, wildcardMotherIdentities[i]);
            if (current.isEmpty() || clearChanged && changed) {
                wildcardMotherCircuits[i] = 0;
            }
            if (changed) wildcardMotherIdentities[i] = current.copy();
        }
    }

    private void onWildcardPatternInventoryChanged() {
        if (loadingWildcardMothers || writingWildcardMother) return;
        rememberMotherIdentities(true);
        if (rebuildingWildcardPatterns || isRemote() || getLevel() == null) return;
        markDirty();
        wildcardBatchRebuildPending = true;
        if (HostPatternMoverBatch.suppress(wildcardBatchRebuilder)) return;
        refreshWildcardPatterns(false);
        wildcardBatchRebuildPending = false;
    }

    /** 订单临时电路释放后恢复槽位自身的配置，不把共享电路或订单材料写成样板配置。 */
    public int gtShanhai$getInstalledPatternCircuit(int slot) {
        if (slot < 0) return -1;
        if (slot < maxPatternCount) {
            if (!((Object) this instanceof MEPatternBufferSlot2PatternAccessor access)
                    || !access.gtShanhai$getSlot2PatternMap().containsKey(slot)) return -1;
            int[] circuits = access.gtShanhai$getPatternCircuitConfigs();
            return slot < circuits.length ? circuits[slot] : -1;
        }
        CloudSlot cloud = cloudSlotAt(slot);
        if (cloud != null) return cloud.configuredCircuit;
        return wildcardCircuit(slot);
    }

    private int wildcardCircuit(int slot) {
        int local = wildcardLocalIndex(slot);
        if (local >= 0 && local < wildcardPatternStacks.size()) {
            ItemStack pattern = wildcardPatternStacks.get(local);
            int circuit = pattern.hasTag() ? normalizeMotherCircuit(pattern.getTag().getInt(EXPANDED_CIRCUIT_TAG)) : 0;
            if (circuit != 0) return circuit;
        }
        return -1;
    }

    @Override
    public ItemStack getCircuitForRecipe(int slot) {
        int circuit = wildcardCircuit(slot);
        return circuit >= 0 ? IntCircuitBehaviour.stack(circuit) : super.getCircuitForRecipe(slot);
    }

    private static boolean acceptsWildcardMother(ItemStack stack) {
        return WildcardPatternBridge.isWildcardPattern(stack) || SelectedRecipePattern.isPattern(stack);
    }

    private List<WildcardBasePattern> expandWildcardMother(ItemStack wildcardStack) {
        String assignedTypeId = PatternRecipeTypeHelper.readRecipeTypeId(wildcardStack);
        List<WildcardBasePattern> base = new ArrayList<>();
        if (SelectedRecipePattern.isPattern(wildcardStack)) {
            for (SelectedRecipePattern.Expanded expanded : SelectedRecipePattern.expand(wildcardStack, getLevel())) {
                GTRecipe recipe = expanded.recipe();
                if (!assignedTypeId.isEmpty() && (recipe == null || recipe.recipeType == null
                        || recipe.recipeType.registryName == null
                        || !assignedTypeId.equals(recipe.recipeType.registryName.toString()))) continue;
                base.add(createWildcardBase(expanded.pattern(), expanded.stack(), recipe));
            }
        } else {
            for (IPatternDetails pattern : WildcardPatternBridge.expandPatterns(wildcardStack, getLevel())) {
                ItemStack stack = pattern.getDefinition().toStack();
                if (stack.isEmpty()) continue;
                GTRecipe recipe = WildcardPatternRecipeTypeBinding.findRecipe(pattern, assignedTypeId);
                if (!assignedTypeId.isEmpty() && recipe == null) continue;
                base.add(createWildcardBase(pattern, stack, recipe));
            }
        }
        return base;
    }

    private WildcardBasePattern createWildcardBase(IPatternDetails pattern, ItemStack stack, GTRecipe recipe) {
        String storedRecipeId = PatternRecipeTypeHelper.readRecipeId(stack);
        writeWildcardRecipe(stack, recipe, storedRecipeId);
        return new WildcardBasePattern(pattern, stack, recipe, storedRecipeId,
                PatternRecipeTypeHelper.readRecipeTypeId(stack));
    }

    private static void writeWildcardRecipe(ItemStack stack, GTRecipe recipe, String storedRecipeId) {
        if (recipe == null) return;
        PatternRecipeTypeHelper.writeRecipeType(stack, recipe);
        if (!storedRecipeId.isEmpty()) PatternRecipeTypeHelper.writeRecipeId(stack, storedRecipeId);
    }

    @Nullable
    private ExpandedWildcardPattern materializeWildcardPattern(WildcardBasePattern base, int motherCircuit) {
        IPatternDetails pattern = base.pattern();
        ItemStack patternStack = base.stack();
        if (motherCircuit != 0) {
            patternStack = patternStack.copy();
            patternStack.getOrCreateTag().putInt(EXPANDED_CIRCUIT_TAG, motherCircuit);
            // Stamp before wrapping: decoding a scaled view afterwards would discard its adjusted outputs.
            pattern = PatternDetailsHelper.decodePattern(patternStack, getLevel());
            if (pattern == null || !AEItemKey.of(patternStack).equals(pattern.getDefinition())) {
                throw new IllegalStateException("Explicit mother circuit identity was not preserved by decoder");
            }
        }
        IPatternDetails effectivePattern = gtShanhai$applyOutputMultiplier(pattern, patternStack);
        if (effectivePattern == null) return null;
        ItemStack effectiveStack = effectivePattern.getDefinition().toStack();
        if (effectiveStack.isEmpty()) return null;
        if (motherCircuit != 0 && (!effectiveStack.hasTag()
                || effectiveStack.getTag().getInt(EXPANDED_CIRCUIT_TAG) != motherCircuit)) {
            throw new IllegalStateException("Output multiplier discarded mother circuit identity");
        }
        writeWildcardRecipe(effectiveStack, base.recipe(), base.storedRecipeId());
        return new ExpandedWildcardPattern(effectivePattern, effectiveStack, base.recipe(), effectiveStack.serializeNBT().copy());
    }

    private WildcardMotherExpansion expandWildcardMother(WildcardMotherExpansion previous, ItemStack stack,
            int circuit, long revision) {
        boolean sameSource = previous != null && previous.revision() == revision
                && ItemStack.isSameItemSameTags(previous.source(), stack);
        List<WildcardBasePattern> base = sameSource ? previous.base() : expandWildcardMother(stack);
        Set<String> types = sameSource ? previous.types() : new HashSet<>();
        if (!sameSource) {
            for (WildcardBasePattern pattern : base) types.add(pattern.recipeTypeId());
        }
        Map<String, WildcardMultiplier> multipliers = new HashMap<>();
        if (outputMultiplierModeEnabled) {
            for (String type : types) {
                multipliers.put(type, new WildcardMultiplier(
                        resolvePatternOutputMultiplier(type), resolvePatternForgeMultiplier(type)));
            }
        }
        if (sameSource && circuit == previous.circuit() && multipliers.equals(previous.multipliers())) return previous;

        List<ExpandedWildcardPattern> expanded = new ArrayList<>(base.size());
        for (WildcardBasePattern pattern : base) {
            ExpandedWildcardPattern effective = materializeWildcardPattern(pattern, circuit);
            if (effective != null) expanded.add(effective);
        }
        return new WildcardMotherExpansion(stack.copy(), circuit, revision, base, types, multipliers, expanded);
    }

    private void refreshWildcardPatterns(boolean restorePersistedData) {
        if (isRemote() || getLevel() == null || rebuildingWildcardPatterns
                || !restorePersistedData && wildcardPersistence.hasPending()) return;
        rebuildingWildcardPatterns = true;
        try {
            long revision = DShanhaiRecipeModifierAPI.getPatternCacheRevision();
            WildcardMotherExpansion[] mothers = wildcardMotherExpansions.clone();
            boolean changed = restorePersistedData || wildcardCapacityLimited && extendedSlotIndex.hasFreeSlot();
            for (int motherSlot = 0; motherSlot < mothers.length; motherSlot++) {
                ItemStack stack = wildcardPatternInventory.getStackInSlot(motherSlot);
                WildcardMotherExpansion previous = mothers[motherSlot];
                mothers[motherSlot] = stack.isEmpty() ? null : expandWildcardMother(previous, stack,
                        gtShanhai$getWildcardMotherCircuit(motherSlot), revision);
                changed |= mothers[motherSlot] != previous;
            }
            if (changed) reconcileWildcardSlots(mothers, restorePersistedData);
            wildcardRecipeRevision = revision;
        } finally {
            rebuildingWildcardPatterns = false;
        }
    }

    private void reconcileWildcardSlots(WildcardMotherExpansion[] mothers, boolean restorePersistedData) {
        Map<CompoundTag, ExpandedWildcardPattern> desired = new LinkedHashMap<>();
        for (WildcardMotherExpansion mother : mothers) {
            if (mother == null) continue;
            for (ExpandedWildcardPattern pattern : mother.expanded()) desired.putIfAbsent(pattern.key(), pattern);
        }

        Map<CompoundTag, WildcardSlot> retained = new HashMap<>();
        for (var entry : wildcardSlots.entrySet()) {
            ExpandedWildcardPattern next = desired.get(entry.getKey());
            WildcardSlot slot = entry.getValue();
            if (next != null && slot.expanded().sameExecution(next)) retained.put(entry.getKey(), slot);
        }
        // Quota is decided before touching installed slots. An over-capacity edit never evicts a valid retained slot.
        int remaining = extendedSlotIndex.freeSlots() + wildcardSlots.size() - retained.size();
        List<ExpandedWildcardPattern> added = new ArrayList<>(Math.min(remaining, desired.size() - retained.size()));
        Set<CompoundTag> scheduled = new HashSet<>();
        if (restorePersistedData && remaining < desired.size() - retained.size()) {
            // Resume previously admitted orders first when the machine had more definitions than addresses.
            for (CompoundTag key : wildcardPersistence.pendingPatternKeys()) {
                if (remaining == 0) break;
                ExpandedWildcardPattern pattern = desired.get(key);
                if (pattern != null && !retained.containsKey(key) && scheduled.add(key)) {
                    added.add(pattern);
                    remaining--;
                }
            }
        }
        for (ExpandedWildcardPattern pattern : desired.values()) {
            if (remaining == 0) break;
            if (retained.containsKey(pattern.key()) || scheduled.contains(pattern.key())) continue;
            added.add(pattern);
            remaining--;
        }
        boolean limited = retained.size() + added.size() < desired.size();
        if (limited && !wildcardCapacityLimited) {
            GTDishanhaiMod.LOGGER.warn("Stellar wildcard capacity reached at {}: publishing {} of {} expanded patterns",
                    getPos(), retained.size() + added.size(), desired.size());
        }
        wildcardCapacityLimited = limited;

        boolean removed = false;
        for (var entry : wildcardSlots.entrySet()) {
            if (retained.containsKey(entry.getKey())) continue;
            WildcardSlot slot = entry.getValue();
            refundWildcardSlot(getInternalSlot(slot.globalSlot()));
            removeWildcardSlot(slot);
            removed = true;
        }
        for (ExpandedWildcardPattern expanded : added) {
            String identity = "wildcard/" + wildcardAddressSequence++;
            int globalSlot = allocateExtendedSlot(identity);
            applyWildcardCircuit(expanded.stack(), getInternalSlot(globalSlot));
            retained.put(expanded.key(), new WildcardSlot(identity, globalSlot, expanded));
        }

        if (removed || !added.isEmpty() || restorePersistedData) {
            wildcardSlots.clear();
            for (CompoundTag key : desired.keySet()) {
                WildcardSlot slot = retained.get(key);
                if (slot != null) wildcardSlots.put(key, slot);
            }
            rebuildWildcardSlotViews();
            if (restorePersistedData) restoreWildcardSlots();
            if (removed || !added.isEmpty()) {
                cloudLocalRecipesDirty = true;
                needPatternSync = true;
                RecipeTypePatternSearchHelper.invalidateActiveMarkedRecipeCache();
            }
        }
        if (removed) {
            if ((Object) this instanceof VirtualPatternBufferMachineAccess access) access.gtShanhai$invalidateRefundSlotIndex();
        }
        if ((removed || restorePersistedData) && !buffer.isEmpty()) AEUtils.reFunds(buffer, getMainNode().getGrid(), actionSource);

        for (int motherSlot = 0; motherSlot < mothers.length; motherSlot++) {
            if (mothers[motherSlot] == wildcardMotherExpansions[motherSlot]
                    && !removed && added.isEmpty()) continue;
            wildcardPreviewByMother.get(motherSlot).clear();
            if (mothers[motherSlot] != null) {
                for (ExpandedWildcardPattern pattern : mothers[motherSlot].expanded()) {
                    WildcardSlot installed = retained.get(pattern.key());
                    if (installed != null) addWildcardPreview(motherSlot, installed.expanded().pattern());
                }
            }
        }
        System.arraycopy(mothers, 0, wildcardMotherExpansions, 0, mothers.length);
    }

    private void rebuildWildcardSlotViews() {
        wildcardPatterns.clear();
        wildcardPatternStacks.clear();
        wildcardResolvedRecipes.clear();
        wildcardInternalSlots.clear();
        wildcardGlobalSlots.clear();
        wildcardLocalSlots.clear();
        wildcardPatternToSlot.clear();
        for (WildcardSlot slot : wildcardSlots.values()) {
            int globalSlot = slot.globalSlot();
            ExpandedWildcardPattern expanded = slot.expanded();
            wildcardLocalSlots.put(globalSlot, wildcardPatterns.size());
            wildcardPatterns.add(expanded.pattern());
            wildcardPatternStacks.add(expanded.stack());
            wildcardResolvedRecipes.add(wildcardRecipeCache.getOrDefault(globalSlot, expanded.recipe()));
            var internal = getInternalSlot(globalSlot);
            wildcardInternalSlots.add(internal);
            wildcardGlobalSlots.add(globalSlot);
            wildcardPatternToSlot.put(expanded.pattern(), globalSlot);
        }
    }

    private void restoreWildcardSlots() {
        Int2ReferenceMap<GTRecipe> restoredRecipes = new Int2ReferenceOpenHashMap<>();
        wildcardPersistence.restore(0, wildcardPatternStacks, wildcardInternalSlots.size(), (local, data) -> {
            var internal = wildcardInternalSlots.get(local);
            internal.deserializeNBT(data);
            applyWildcardCircuit(wildcardPatternStacks.get(local), internal);
            activeWildcardSlots.set(wildcardGlobalSlots.get(local), internal.isActive());
        }, wildcardResolvedRecipes, restoredRecipes, this::refundPersistedWildcardSlots);
        for (var restored : restoredRecipes.int2ReferenceEntrySet()) {
            wildcardRecipeCache.put(wildcardGlobalSlots.get(restored.getIntKey()).intValue(), restored.getValue());
        }
    }

    private static void applyWildcardCircuit(ItemStack stack, MEPatternBufferPartMachineBase.InternalSlot internal) {
        int circuit = stack.hasTag() ? normalizeMotherCircuit(stack.getTag().getInt(EXPANDED_CIRCUIT_TAG)) : 0;
        if (circuit != 0) internal.getCacheManager().setCircuitCache(circuit);
    }

    private void removeWildcardSlot(WildcardSlot slot) {
        int global = slot.globalSlot();
        if (wildcardRemoveSlotFromMap != null) wildcardRemoveSlotFromMap.accept(global);
        notifyProxySlotRemoved(global);
        activeWildcardSlots.clear(global);
        wildcardRecipeCache.remove(global);
        gtShanhai$clearPatternSlotRuntimeSnapshot(global);
        RecipeTypePatternSearchHelper.clearPatternSlotState(this, global);
        extendedSlotIndex.release(slot.identity(), false);
    }

    private void clearWildcardPatternData(boolean clearPendingPersistence) {
        for (WildcardSlot slot : wildcardSlots.values()) removeWildcardSlot(slot);
        wildcardSlots.clear();
        rebuildWildcardSlotViews();
        for (var preview : wildcardPreviewByMother) preview.clear();
        Arrays.fill(wildcardMotherExpansions, null);
        wildcardRecipeRevision = Long.MIN_VALUE;
        wildcardCapacityLimited = false;
        if ((Object) this instanceof VirtualPatternBufferMachineAccess access) {
            access.gtShanhai$invalidateRefundSlotIndex();
        }
        if (clearPendingPersistence) wildcardPersistence.clearPending();
        RecipeTypePatternSearchHelper.clearPatternState(this);
    }

    private void clearWildcardRecipeCache() {
        if (wildcardRecipeCache == null || wildcardRecipeCache.isEmpty()) return;
        for (int slot : wildcardRecipeCache.keySet().toIntArray()) {
            if (wildcardRemoveSlotFromMap != null) wildcardRemoveSlotFromMap.accept(slot);
            notifyProxySlotRemoved(slot);
        }
        wildcardRecipeCache.clear();
    }

    private void refundWildcardSlots() {
        if (wildcardInternalSlots == null) return;
        for (MEPatternBufferPartMachineBase.InternalSlot slot : wildcardInternalSlots) {
            refundWildcardSlot(slot);
        }
        if (!buffer.isEmpty()) AEUtils.reFunds(buffer, getMainNode().getGrid(), actionSource);
    }

    private void refundWildcardSlot(MEPatternBufferPartMachineBase.InternalSlot slot) {
        if (slot.getItemInventory().isEmpty() && slot.getFluidInventory().isEmpty()
                && !VirtualPatternBufferSlotState.hasVirtualTargets(slot.getItemInventory())
                && !VirtualPatternBufferSlotState.hasVirtualTargets(slot.getFluidInventory())
                && VirtualPatternBufferSlotState.getVirtualCircuit(slot.getItemInventory()) < 0) return;
        if ((Object) this instanceof VirtualPatternBufferMachineAccess access) {
            access.gtShanhai$indexRefundSlot(slot, slot.getItemInventory(), slot.getFluidInventory());
        }
        refundSlot(slot.getItemInventory(), slot.getFluidInventory());
    }

    private void refundPersistedWildcardSlots(List<CompoundTag> slotDataList) {
        Object2LongOpenHashMap<AEItemKey> itemInventory = new Object2LongOpenHashMap<>();
        Object2LongOpenHashMap<AEFluidKey> fluidInventory = new Object2LongOpenHashMap<>();
        for (CompoundTag slotData : slotDataList) {
            AEUtils.appendPersistedInventory(slotData.getList("inventory", Tag.TAG_COMPOUND),
                    AEItemKey::fromTag, itemInventory);
            AEUtils.appendPersistedInventory(slotData.getList("fluidInventory", Tag.TAG_COMPOUND),
                    AEFluidKey::fromTag, fluidInventory);
        }
        refundSlot(itemInventory, fluidInventory);
    }

    private record WildcardMultiplier(long output, long forge) {}

    private record WildcardBasePattern(IPatternDetails pattern, ItemStack stack, GTRecipe recipe,
            String storedRecipeId, String recipeTypeId) {}

    private record WildcardMotherExpansion(ItemStack source, int circuit, long revision,
            List<WildcardBasePattern> base, Set<String> types, Map<String, WildcardMultiplier> multipliers,
            List<ExpandedWildcardPattern> expanded) {}

    private record ExpandedWildcardPattern(IPatternDetails pattern, ItemStack stack, GTRecipe recipe, CompoundTag key) {
        boolean sameExecution(ExpandedWildcardPattern other) {
            return this == other || recipe == other.recipe && sameVisiblePattern(pattern, other.pattern);
        }
    }

    private record WildcardSlot(String identity, int globalSlot, ExpandedWildcardPattern expanded) {}

    private int wildcardLocalIndex(int globalSlot) {
        return wildcardLocalSlots == null ? -1 : wildcardLocalSlots.getOrDefault(globalSlot, -1);
    }

    private int allocateExtendedSlot(String identity) {
        int relative = extendedSlotIndex.allocate(identity);
        int global = maxPatternCount + relative;
        if (relative < extendedInternalSlots.size()) {
            // Reused addresses must not inherit the old material, catalysts or circuit cache.
            extendedInternalSlots.set(relative, createExtendedSlot(global));
        } else {
            ensureExtendedSlot(relative);
        }
        return global;
    }

    private void ensureExtendedSlot(int relative) {
        while (extendedInternalSlots.size() <= relative) {
            extendedInternalSlots.add(createExtendedSlot(maxPatternCount + extendedInternalSlots.size()));
        }
    }

    private MEPatternBufferPartMachineBase.InternalSlot createExtendedSlot(int globalSlot) {
        var slot = new StellarPatternBufferInternalSlot(globalSlot);
        slot.setOnContentsChanged(() -> {
            updateActiveWildcardSlot(globalSlot, slot);
            markDirty(); ((StellarWideBufferTrait) recipeHandler).notifyPatternListeners();
        });
        return slot;
    }

    private void updateActiveWildcardSlot(int globalSlot, MEPatternBufferPartMachineBase.InternalSlot slot) {
        if (globalSlot < maxPatternCount || wildcardLocalIndex(globalSlot) < 0) return;
        boolean active = slot.isActive();
        if (active == activeWildcardSlots.get(globalSlot)) return;
        activeWildcardSlots.set(globalSlot, active);
        RecipeTypePatternSearchHelper.invalidateActiveMarkedRecipeCache();
    }

    private Int2ReferenceMap<GTRecipe> wildcardLocalRecipeCache() {
        Int2ReferenceMap<GTRecipe> result = new Int2ReferenceOpenHashMap<>();
        for (int local = 0; local < wildcardGlobalSlots.size(); local++) {
            GTRecipe recipe = wildcardRecipeCache.get(wildcardGlobalSlots.get(local).intValue());
            if (recipe != null) result.put(local, recipe);
        }
        return result;
    }

    private record CloudLeaseKey(String source, UUID entry) {}

    private static final class CloudSlot {
        final String key, source;
        final UUID entry;
        final CloudLeaseKey leaseKey;
        final int slot;
        final ItemStack baseStack;
        final CompoundTag configuration;
        int configuredCircuit = -1;
        ItemStack stack;
        IPatternDetails pattern;
        GTRecipe recipe;
        long fingerprint;
        boolean published;
        boolean retiring;
        UUID generation = UUID.randomUUID();
        CloudSlot(String key, String source, UUID entry, int slot, ItemStack baseStack, CompoundTag configuration) {
            this.key = key; this.source = source; this.entry = entry; this.slot = slot;
            this.leaseKey = new CloudLeaseKey(source, entry);
            this.baseStack = baseStack.copy(); this.configuration = configuration.copy();
        }
    }

    private CloudSlot cloudSlotAt(int slot) {
        return cloudBySlot == null ? null : cloudBySlot.get(slot);
    }

    private Set<String> currentCloudHostTypes() {
        Set<String> types = new java.util.LinkedHashSet<>();
        for (GTRecipeType type : WildcardPatternRecipeTypeBinding.collectHostRecipeTypes(getControllers())) {
            if (type == null || type.registryName == null) continue;
            for (IMultiController controller : getControllers()) {
                if (controller.isFormed() && controller.self() instanceof IRecipeLogicMachine machine
                        && RecipeTypePatternSearchHelper.hostAllowsVirtualRecipeType(machine, type)) {
                    types.add(type.registryName.toString()); break;
                }
            }
        }
        return Set.copyOf(types);
    }

    private boolean cloudAccepts(int index) {
        CloudSlot slot = cloudSlotAt(index);
        if (slot == null || !slot.published || !cloudEnabled || retiredCloudSource
                || cloudSource == null || !getMainNode().isActive()
                || !cloudSource.sourceId().equals(slot.source) || !cloudSource.owns(cloudExecutorId, slot.entry)) return false;
        return cloudHostAllows(slot, currentCloudHostTypes());
    }

    private boolean cloudHostAllows(CloudSlot slot, Set<String> hostTypes) {
        String type = slot.recipe == null || slot.recipe.recipeType.registryName == null ? ""
                : slot.recipe.recipeType.registryName.toString();
        for (String host : hostTypes) {
            if (RecipeTypeSharedSearchSets.isShared(host, type)) return true;
        }
        return false;
    }

    private boolean cloudHostWorking() {
        for (IMultiController controller : getControllers()) {
            if (controller.self() instanceof IRecipeLogicMachine machine) {
                var logic = machine.getRecipeLogic();
                if (logic instanceof IRecipeThreadDisplay threads && threads.getActiveRecipeThreadCount() > 0) return true;
                if (logic.isActive() || logic.getLastRecipe() != null && logic.getDuration() > 0) return true;
            }
        }
        return false;
    }

    private boolean cloudHasMaterial(CloudSlot slot) {
        var internal = getInternalSlot(slot.slot);
        var items = internal.getItemInventory(); var fluids = internal.getFluidInventory();
        int circuit = VirtualPatternBufferSlotState.getVirtualCircuit(items);
        AEItemKey legacyCircuit = circuit >= 0 && circuit <= IntCircuitBehaviour.CIRCUIT_MAX
                ? AEItemKey.of(IntCircuitBehaviour.stack(circuit)) : null;
        return StellarCloudMaterials.hasPhysical(items, VirtualPatternBufferSlotState.getVirtualTargets(items), legacyCircuit)
                || StellarCloudMaterials.hasPhysical(fluids, VirtualPatternBufferSlotState.getVirtualTargets(fluids), null);
    }

    private void updateCloudPublication() {
        if (!cloudPublicationDirty) return;
        cloudPublicationDirty = false;
        List<IPatternDetails> published = new ArrayList<>();
        cloudPatternToSlot.clear();
        for (CloudSlot slot : cloudSlots.values()) {
            if (slot.pattern != null) {
                cloudPatternToSlot.put(slot.pattern, slot.slot);
                if (slot.published) published.add(slot.pattern);
            }
        }
        if (!published.equals(cloudPublishedPatterns)) {
            cloudPublishedPatterns = List.copyOf(published);
            cloudPublishedCount = published.size();
            notifyCloudPatterns();
            RecipeTypePatternSearchHelper.clearPatternState(this);
            markDirty();
        }
    }

    private void notifyCloudPatterns() {
        // AE2 remounts the complete provider synchronously. Never clear a refresh queued by another path.
        if (notifyingCloudPatterns) {
            needPatternSync = true;
            return;
        }
        boolean delivered = false;
        notifyingCloudPatterns = true;
        try {
            var node = getMainNode();
            var previous = node.getNode();
            IGrid grid = previous != null && node.isActive() ? node.getGrid() : null;
            appeng.api.networking.crafting.ICraftingProvider.requestUpdate(node);
            delivered = grid != null && node == getMainNode() && previous == node.getNode() && node.isActive()
                    && grid == node.getGrid() && !cloudPublicationDirty;
        } finally {
            notifyingCloudPatterns = false;
            if (!delivered) needPatternSync = true;
        }
    }

    private void setCloudPublished(CloudSlot slot, boolean published) {
        if (slot.published == published) return;
        slot.published = published;
        cloudPublicationDirty = true;
    }

    private void retireCloudSlot(CloudSlot slot) {
        setCloudPublished(slot, false);
        slot.retiring = true;
        cloudRetirementsPending = true;
    }

    private void drainRetiredCloudSlots(@Nullable String replacementSource) {
        if (cloudSlots.isEmpty() || !(getLevel() instanceof ServerLevel level)) return;
        var data = StellarCloudSavedData.get(level);
        String boundSource = cloudSource == null ? null : cloudSource.sourceId();
        Map<CloudLeaseKey, Integer> counts = null;
        Set<String> hostTypes = null;
        var iterator = cloudSlots.values().iterator();
        while (iterator.hasNext()) {
            CloudSlot slot = iterator.next();
            if (!slot.retiring) continue;
            if (cloudSlotHasRunningTask(slot)) continue;
            if (!buffer.isEmpty()) continue;
            var internal = getInternalSlot(slot.slot);
            if (cloudHasMaterial(slot)) {
                if (slot.recipe == null) continue; // 尚待來源重驗的舊槽不得先退掉已付款材料。
                // 已接收材料仍可執行時保留槽讓主機完成；撤回發布不取消已接收的加工。
                if (hostTypes == null) hostTypes = currentCloudHostTypes();
                if (cloudHostAllows(slot, hostTypes)) continue;
            }
            if ((Object) this instanceof VirtualPatternBufferMachineAccess access)
                access.gtShanhai$indexRefundSlot(internal, internal.getItemInventory(), internal.getFluidInventory());
            refundSlot(internal.getItemInventory(), internal.getFluidInventory());
            // 同時清掉非實料的常駐鏡像；退款暫存尚未交付 AE 時不得釋租。
            if (cloudHasMaterial(slot) || !buffer.isEmpty()) continue;
            if (counts == null) {
                counts = new HashMap<>();
                for (CloudSlot other : cloudSlots.values()) counts.merge(other.leaseKey, 1, Integer::sum);
            }
            int remaining = counts.get(slot.leaseKey);
            if (!data.drainRetiredSlot(cloudEnabled, boundSource, replacementSource,
                    slot.source, cloudExecutorId, this, slot.entry, remaining == 1)) continue;
            if (remaining == 1) counts.remove(slot.leaseKey);
            else counts.put(slot.leaseKey, remaining - 1);
            if (wildcardRemoveSlotFromMap != null) wildcardRemoveSlotFromMap.accept(slot.slot);
            notifyProxySlotRemoved(slot.slot);
            configuredPatternSlots.clear(slot.slot);
            gtShanhai$clearPatternSlotRuntimeSnapshot(slot.slot);
            cloudBySlot.remove(slot.slot);
            extendedSlotIndex.release("cloud/" + slot.key, false);
            iterator.remove();
            cloudPublicationDirty = true;
            cloudScannedRevision = Long.MIN_VALUE;
            markDirty();
        }
    }

    private boolean cloudSlotHasRunningTask(CloudSlot slot) {
        java.util.function.Predicate<GTRecipe> references = recipe ->
                com.dishanhai.gt_shanhai.common.machine.part.cloud.StellarCloudTaskOwnership.references(
                        recipe, slot.recipe, getLevel().dimension().location(), getPos(), slot.slot);
        for (IMultiController controller : getControllers()) {
            if (!(controller.self() instanceof IRecipeLogicMachine machine)) continue;
            var logic = machine.getRecipeLogic();
            if (logic instanceof com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialThreadedRecipeLogic threads) {
                if (threads.hasRunningRecipeMatching(references)) return true;
            } else if (logic instanceof IRecipeThreadDisplay threads && threads.getActiveRecipeThreadCount() > 0) {
                return true; // 未提供逐任務觀測的外部執行器仍保守保留。
            }
            if ((logic.isActive() || logic.getDuration() > 0) && references.test(logic.getLastRecipe())) return true;
        }
        return false;
    }

    private void tickCloudPatterns() {
        if (isRemote() || getLevel() == null) return;
        gtShanhai$flushOverflow();
        if (getOffsetTimer() % 5 != 0) return;
        boolean wildcardNeedsRefresh = wildcardBatchRebuildPending
                || wildcardCapacityLimited && extendedSlotIndex.hasFreeSlot()
                || wildcardRecipeRevision != DShanhaiRecipeModifierAPI.getPatternCacheRevision();
        if (wildcardNeedsRefresh && !HostPatternMoverBatch.active()) {
            try {
                refreshWildcardPatterns(false);
                wildcardBatchRebuildPending = false;
            } catch (RuntimeException failure) {
                GTDishanhaiMod.LOGGER.warn("Wildcard batch rebuild retry failed at {}", getPos(), failure);
            }
        }
        try {
            tickCloudPatternsChecked();
        } catch (RuntimeException failure) {
            checkedCloudSource = null;
            for (CloudSlot slot : cloudSlots.values()) setCloudPublished(slot, false);
            updateCloudPublication();
            if (!cloudStatus.equals("gui.gt_shanhai.stellar_cloud.unavailable"))
                com.dishanhai.gt_shanhai.GTDishanhaiMod.LOGGER.warn("Stellar cloud source unavailable at {}", getPos(), failure);
            cloudStatus = "gui.gt_shanhai.stellar_cloud.unavailable";
        }
    }

    private void tickCloudPatternsChecked() {
        if (cloudRestorePending) return;
        if (!cloudEnabled && cloudSlots.isEmpty() && cloudSource == null) {
            cloudStatus = "gui.gt_shanhai.stellar_cloud.disabled";
            return;
        }
        String replacementSource = null;
        if (cloudSource == null && (cloudEnabled || !cloudSlots.isEmpty())) {
            StellarCloudSource resolved = retiredCloudSource ? null : StellarCloudLibraryMachine.resolve(this);
            if (resolved != null) {
                String previous = pendingCloudState.getString("source");
                if (cloudSlots.isEmpty() || resolved.sourceId().equals(previous)) {
                    if (resolved.sourceId().equals(previous)) {
                        resolved.loadBinding(pendingCloudState.getCompound("binding"));
                    } else {
                        pendingCloudState = new CompoundTag();
                    }
                    cloudSource = resolved;
                    cloudScannedRevision = Long.MIN_VALUE;
                } else {
                    replacementSource = resolved.sourceId();
                }
            }
        }
        Set<String> types = cloudEnabled && !retiredCloudSource && cloudSource != null
                && getMainNode().isActive() ? currentCloudHostTypes() : Set.of();
        var poll = types.isEmpty() ? null : cloudSource.openPoll(cloudExecutorId);
        if (poll == null) {
            for (CloudSlot slot : cloudSlots.values()) retireCloudSlot(slot);
            drainRetiredCloudSlots(replacementSource);
            updateCloudPublication();
            cloudStatus = !cloudSlots.isEmpty() ? "gui.gt_shanhai.stellar_cloud.draining"
                    : cloudEnabled ? cloudUnavailableStatus() : "gui.gt_shanhai.stellar_cloud.disabled";
            if (cloudScannedRevision != Long.MIN_VALUE || cloudCompilation != null
                    || !cloudCompiledTemplates.isEmpty() || cloudCandidates.hasNext()) clearCloudScan();
            if (cloudSlots.isEmpty() && cloudSource != null) {
                cloudSource.unload(); cloudSource = null; pendingCloudState = new CompoundTag();
            }
            return;
        }
        poll.refreshClassification();
        long revision = poll.revision();
        long multiplier = 31L * getPatternOutputMultiplier() + getConnectedHostOutputMultiplier();
        multiplier = 31L * multiplier + (outputMultiplierModeEnabled ? 1 : 0);
        multiplier = 31L * multiplier + DShanhaiRecipeModifierAPI.getPatternCacheRevision();
        multiplier = 31L * multiplier + (keepByProduct ? 1 : 0);
        multiplier = 31L * multiplier + resolveForgeRecipeTypeFingerprint();
        for (String type : types.stream().sorted().toList()) {
            multiplier = 31L * multiplier + type.hashCode();
            multiplier = 31L * multiplier + resolvePatternOutputMultiplier(type);
            multiplier = 31L * multiplier + resolvePatternForgeMultiplier(type);
        }
        boolean sourceChanged = revision != cloudScannedRevision || !types.equals(cloudHostTypes)
                || multiplier != cloudMultiplierFingerprint;
        if (sourceChanged) {
            cloudCompiledTemplates = new HashMap<>();
            cloudHostTypes = types;
            cloudScannedRevision = revision;
            cloudMultiplierFingerprint = multiplier;
        }
        long tick = getOffsetTimer();
        if (sourceChanged || cloudLocalRecipesDirty
                || cloudScanFinishedTick != Long.MIN_VALUE && tick - cloudScanFinishedTick >= 100) {
            cloudCandidates = poll.candidates(types);
            cloudCompilation = null;
            cloudTemplateCursor = 0;
            cloudDesiredKeys = new HashSet<>();
            cloudScanFinishedTick = Long.MIN_VALUE;
        }
        if (cloudLocalRecipesDirty) rebuildLocalCloudRecipeIndex();

        for (int remaining = CLOUD_CANDIDATES_PER_POLL; remaining > 0; remaining--) {
            if (cloudCompilation == null) {
                if (!cloudCandidates.hasNext()) break;
                UUID id = cloudCandidates.next();
                if (id == null) continue;
                cloudCompilation = cloudCompiledTemplates.get(id);
                if (cloudCompilation == null) {
                    var entry = poll.entry(id);
                    if (entry == null) continue;
                    cloudCompilation = new CloudCompilation(entry, StellarCloudPatterns.compile(entry, getLevel(), types));
                    cloudCompiledTemplates.put(id, cloudCompilation);
                }
            }
            var compilation = cloudCompilation;
            StellarCloudPatterns.Template template;
            if (cloudTemplateCursor < compilation.templates.size()) {
                template = compilation.templates.get(cloudTemplateCursor++);
            } else if (compilation.candidates.hasNext()) {
                template = compilation.candidates.next();
                if (template == null) continue;
                compilation.templates.add(template);
                cloudTemplateCursor++;
            } else {
                cloudCompilation = null;
                cloudTemplateCursor = 0;
                continue;
            }
            if (!localCloudDuplicate(template)) processCloudTemplate(compilation.entry, template, poll);
        }
        boolean finished = cloudCompilation == null && !cloudCandidates.hasNext();
        // Recheck the binding every poll; only reuse slot membership for the same source and both revisions.
        long leases = poll.leaseRevision();
        boolean finishing = finished && cloudScanFinishedTick == Long.MIN_VALUE;
        if (sourceChanged || checkedCloudSource != cloudSource || revision < 0 || poll.revision() != revision
                || leases < 0 || leases != checkedCloudLeases || finishing) {
            cloudRetirementsPending = false;
            for (CloudSlot slot : cloudSlots.values()) {
                if (!poll.owns(slot.entry) || finished && !cloudDesiredKeys.contains(slot.key)) retireCloudSlot(slot);
                else if (slot.retiring) cloudRetirementsPending = true;
            }
            checkedCloudSource = cloudSource;
            checkedCloudLeases = leases;
        }
        if (cloudRetirementsPending) drainRetiredCloudSlots(null);
        updateCloudPublication();
        if (finishing) cloudScanFinishedTick = tick;
        cloudStatus = "gui.gt_shanhai.stellar_cloud.connected";
    }

    private void clearCloudScan() {
        checkedCloudSource = null;
        cloudCandidates = java.util.Collections.emptyIterator();
        cloudCompilation = null;
        cloudTemplateCursor = 0;
        cloudDesiredKeys = new HashSet<>();
        cloudCompiledTemplates = new HashMap<>();
        cloudScanFinishedTick = cloudScannedRevision = Long.MIN_VALUE;
    }

    private void processCloudTemplate(StellarCloudSource.Entry entry, StellarCloudPatterns.Template template,
            StellarCloudSource.Poll poll) {
        String key = cloudSource.sourceId() + "/" + entry.id() + "/" + template.recipe().recipeType.registryName
                + "/" + template.recipe().id;
        CloudSlot slot = cloudSlots.get(key);
        if (slot == null && !extendedSlotIndex.hasFreeSlot()) return;
        boolean alreadyOwned = poll.owns(entry.id());
        if (!alreadyOwned && !poll.claim(entry.id())) return;

        if (slot == null) {
            int index = allocateExtendedSlot("cloud/" + key);
            slot = new CloudSlot(key, cloudSource.sourceId(), entry.id(), index, template.stack(), entry.configuration());
            try {
                prepareCloudSlot(slot, template.recipe());
            } catch (RuntimeException invalid) {
                extendedSlotIndex.release("cloud/" + key, false);
                if (!alreadyOwned && cloudSlots.values().stream().noneMatch(other -> other.entry.equals(entry.id()))) {
                    cloudSource.release(cloudExecutorId, entry.id());
                }
                throw invalid;
            }
            cloudSlots.put(key, slot);
            cloudBySlot.put(index, slot);
            cloudPublicationDirty = true;
            configuredPatternSlots.set(index);
            markDirty();
        }
        cloudDesiredKeys.add(key);
        // Old slots with no saved recipe ID can bind only to a currently validated template.
        if (slot.recipe == null && PatternRecipeTypeHelper.readRecipeId(slot.baseStack).isEmpty()
                && slot.configuration.equals(entry.configuration())
                && PatternRecipeTypeHelper.storedRecipeFitsPattern(slot.baseStack, getLevel(), template.recipe())) {
            slot.recipe = template.recipe();
            PatternRecipeTypeHelper.writeRecipeType(slot.baseStack, slot.recipe);
            slot.baseStack.getOrCreateTag().putString(PatternRecipeTypeHelper.TAG_RECIPE_ID, slot.recipe.id.toString());
            markDirty();
        }
        if (slot.fingerprint != cloudMultiplierFingerprint
                || !ItemStack.isSameItemSameTags(slot.baseStack, template.stack())
                || !slot.configuration.equals(entry.configuration())) {
            retireCloudSlot(slot);
        } else {
            setCloudPublished(slot, slot.pattern != null);
            slot.retiring = false;
        }
    }

    private void rebuildLocalCloudRecipeIndex() {
        cloudLocalNormalRecipes.clear();
        cloudLocalWildcardRecipes.clear();
        for (int slot = configuredPatternSlots.nextSetBit(0); slot >= 0 && slot < maxPatternCount;
                slot = configuredPatternSlots.nextSetBit(slot + 1)) {
            ItemStack stack = getPatternInventory().getStackInSlot(slot);
            String recipeId = PatternRecipeTypeHelper.readRecipeId(stack);
            if (!recipeId.isEmpty()) {
                var key = new CloudRecipeKey(PatternRecipeTypeHelper.readRecipeTypeId(stack), recipeId);
                cloudLocalNormalRecipes.computeIfAbsent(key, ignored -> new ArrayList<>()).add(stack);
            }
        }
        for (GTRecipe recipe : wildcardResolvedRecipes) {
            if (recipe != null) cloudLocalWildcardRecipes.add(recipe.id);
        }
        cloudLocalRecipesDirty = false;
    }

    private boolean localCloudDuplicate(StellarCloudPatterns.Template template) {
        GTRecipe recipe = template.recipe();
        if (cloudLocalWildcardRecipes.contains(recipe.id)) return true;
        var key = new CloudRecipeKey(recipe.recipeType.registryName.toString(), recipe.id.toString());
        List<ItemStack> normal = cloudLocalNormalRecipes.get(key);
        if (normal == null) return false;
        for (ItemStack stack : normal) {
            if (PatternRecipeTypeHelper.storedRecipeFitsPattern(stack, getLevel(), recipe)) return true;
        }
        return false;
    }

    private record CloudRecipeKey(String type, String id) {}

    private static final class CloudCompilation {
        final StellarCloudSource.Entry entry;
        final java.util.Iterator<StellarCloudPatterns.Template> candidates;
        final List<StellarCloudPatterns.Template> templates = new ArrayList<>();

        CloudCompilation(StellarCloudSource.Entry entry, java.util.Iterator<StellarCloudPatterns.Template> candidates) {
            this.entry = entry;
            this.candidates = candidates;
        }
    }

    private void prepareCloudSlot(CloudSlot slot, GTRecipe recipe) {
        ItemStack routed = slot.baseStack.copy();
        CompoundTag route = new CompoundTag();
        route.putUUID("executor", cloudExecutorId); route.putUUID("entry", slot.entry);
        route.putUUID("generation", slot.generation); route.putInt("slot", slot.slot);
        route.putString("source", slot.source);
        routed.getOrCreateTag().put("gtShanhaiCloudRoute", route);
        var internal = getInternalSlot(slot.slot);
        slot.configuredCircuit = -1;
        IPatternDetails decoded = realPatternHelper.processPatternWithCircuit(routed,
                circuit -> slot.configuredCircuit = circuit, getLevel(), keepByProduct);
        if (decoded != null) {
            // GTLCore 剝離電路／副產物會重新編碼；復用山海既有保留額外 NBT 的工具。
            ItemStack processed = decoded.getDefinition().toStack();
            IPatternDetails original = appeng.api.crafting.PatternDetailsHelper.decodePattern(routed, getLevel());
            com.dishanhai.gt_shanhai.common.ae2.PatternByproductOrder.copyDefinitionTags(original, processed);
            decoded = appeng.api.crafting.PatternDetailsHelper.decodePattern(processed, getLevel());
        }
        if (slot.configuration.contains("circuit")) slot.configuredCircuit = slot.configuration.getInt("circuit");
        if (slot.configuredCircuit >= 0 && slot.configuredCircuit <= IntCircuitBehaviour.CIRCUIT_MAX) {
            internal.getCacheManager().setCircuitCache(slot.configuredCircuit);
        }
        var catalysts = slot.configuration.getList("stellarCloudCatalysts", Tag.TAG_COMPOUND);
        for (int i = 0; i < catalysts.size(); i++) {
            var row = catalysts.getCompound(i);
            AEKey key = AEKey.fromTagGeneric(row.getCompound("key")); long amount = row.getLong("amount");
            if (amount <= 0) continue;
            if (key instanceof AEItemKey item) internal.getItemCatalystInventory().put(item, amount);
            if (key instanceof AEFluidKey fluid) internal.getFluidCatalystInventory().put(fluid, amount);
        }
        slot.pattern = decoded == null ? null : gtShanhai$applyOutputMultiplier(decoded, routed);
        slot.stack = slot.pattern == null ? routed : slot.pattern.getDefinition().toStack();
        slot.recipe = recipe; slot.fingerprint = cloudMultiplierFingerprint;
        slot.published = slot.pattern != null;
    }

    private void saveCloudSlots(CompoundTag root) {
        if (cloudRestorePending) {
            root.put("gtShanhaiCloudSlots", pendingCloudState.copy()); return;
        }
        CompoundTag state = new CompoundTag(); var slots = new net.minecraft.nbt.ListTag();
        state.putInt("schema", 1);
        state.putBoolean("enhanced", retiredCloudSource);
        if (cloudSource != null) {
            state.putString("source", cloudSource.sourceId()); state.put("binding", cloudSource.saveBinding());
        } else {
            state.putString("source", pendingCloudState.getString("source")); state.put("binding", pendingCloudState.getCompound("binding").copy());
        }
        for (CloudSlot slot : cloudSlots.values()) {
            CompoundTag row = new CompoundTag(); row.putString("key", slot.key); row.putString("source", slot.source);
            row.putUUID("entry", slot.entry); row.putInt("address", slot.slot - maxPatternCount);
            row.put("execution", new StellarCloudPatternState(slot.generation, slot.fingerprint,
                    slot.stack.save(new CompoundTag())).save());
            row.put("pattern", slot.baseStack.save(new CompoundTag())); row.put("configuration", slot.configuration.copy());
            row.put("inventory", getInternalSlot(slot.slot).serializeNBT()); slots.add(row);
        }
        state.put("slots", slots); root.put("gtShanhaiCloudSlots", state);
    }

    private void restoreCloudSlots() {
        if (!cloudRestorePending) return;
        List<CloudSlot> reserved = new ArrayList<>();
        try {
            restoreCloudSlotsChecked(reserved);
        } catch (RuntimeException invalid) {
            // refundAll scans the entire address range, including holes below a live wildcard.
            // Only the pending NBT may own material from an aborted restore.
            for (CloudSlot slot : reserved) {
                int address = slot.slot - maxPatternCount;
                extendedSlotIndex.release("cloud/" + slot.key, false);
                if (address < extendedInternalSlots.size()) {
                    extendedInternalSlots.set(address, createExtendedSlot(slot.slot));
                }
                configuredPatternSlots.clear(slot.slot);
                cloudBySlot.remove(slot.slot, slot);
                cloudSlots.remove(slot.key, slot);
            }
            cloudPatternToSlot.values().removeIf(index -> !cloudBySlot.containsKey(index));
            cloudRestorePending = true;
            cloudPublicationDirty = true;
            cloudStatus = "gui.gt_shanhai.stellar_cloud.unavailable";
            com.dishanhai.gt_shanhai.GTDishanhaiMod.LOGGER.warn("Quarantined persisted stellar cloud slots at {}", getPos(), invalid);
        }
    }

    private void restoreCloudSlotsChecked(List<CloudSlot> reserved) {
        if (pendingCloudState.getInt("schema") > 1) {
            cloudStatus = "gui.gt_shanhai.stellar_cloud.unavailable"; return;
        }
        retiredCloudSource = pendingCloudState.getBoolean("enhanced");
        var rows = pendingCloudState.getList("slots", Tag.TAG_COMPOUND);
        Set<Integer> addresses = new HashSet<>(); Set<String> keys = new HashSet<>();
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.getCompound(i); int address = row.getInt("address");
            if (!row.hasUUID("entry") || row.getString("key").isEmpty() || address < 0 || address > 65535
                    || !addresses.add(address) || !keys.add(row.getString("key"))
                    || ItemStack.of(row.getCompound("pattern")).isEmpty()) {
                cloudStatus = "gui.gt_shanhai.stellar_cloud.unavailable"; return;
            }
        }
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.getCompound(i); String key = row.getString("key"); int address = row.getInt("address");
            CloudSlot slot = new CloudSlot(key, row.getString("source"), row.getUUID("entry"), maxPatternCount + address,
                    ItemStack.of(row.getCompound("pattern")), row.getCompound("configuration"));
            if (cloudSlots.containsKey(key) || !extendedSlotIndex.restore("cloud/" + key, address))
                throw new IllegalStateException("Invalid persisted stellar cloud slot");
            reserved.add(slot);
            ensureExtendedSlot(address);
            StellarCloudPatternState paid = StellarCloudPatternState.load(row.getCompound("execution"));
            slot.generation = paid.generation();
            GTRecipe recipe = PatternRecipeTypeHelper.resolveRecipeForPattern(getLevel(),
                    PatternRecipeTypeHelper.readRecipeTypeId(slot.baseStack), PatternRecipeTypeHelper.readRecipeId(slot.baseStack));
            prepareCloudSlot(slot, recipe); slot.published = false;
            ItemStack effective = ItemStack.of(paid.definition());
            slot.pattern = appeng.api.crafting.PatternDetailsHelper.decodePattern(effective, getLevel());
            if (slot.pattern == null) throw new IllegalStateException("Undecodable persisted cloud execution definition");
            slot.stack = effective; slot.fingerprint = paid.fingerprint();
            getInternalSlot(slot.slot).deserializeNBT(row.getCompound("inventory"));
        }
        for (CloudSlot slot : reserved) {
            cloudSlots.put(slot.key, slot); cloudBySlot.put(slot.slot, slot); configuredPatternSlots.set(slot.slot);
            cloudPublicationDirty = true;
        }
        updateCloudPublication();
        // 保留來源 binding；若來源暫不可用，仍能再次序列化所有執行材料。
        pendingCloudState.remove("slots");
        cloudRestorePending = false;
    }

    private String cloudUnavailableStatus() {
        var node = getMainNode().getNode();
        return node != null && node.getOwningPlayerProfileId() == null
                ? "gui.gt_shanhai.stellar_cloud.identity_missing" : "gui.gt_shanhai.stellar_cloud.unavailable";
    }

    private String changeCloudEnabled(Player player, boolean enabled) {
        String prefix = "gui.gt_shanhai.stellar_cloud.";
        String denied = cloudUiDisabledReason(player);
        if (!denied.isEmpty()) return denied;
        ServerPlayer server = (ServerPlayer) player;
        // 舊 GTL 節點的 p=-1 不能用於庫權限檢查；僅在玩家明確啟用時補綁本人。
        if (enabled) StellarCloudAEIdentity.bindUnowned(getMainNode(), IPlayerRegistry.getPlayerId(server));
        cloudEnabled = enabled; cloudScannedRevision = Long.MIN_VALUE; markDirty();
        return prefix + "settings_applied";
    }

    private String cloudUiDisabledReason(Player player) {
        if (!(player instanceof ServerPlayer server) || server.serverLevel() != getLevel()
                || !(server.containerMenu instanceof ModularUIContainer menu) || menu.getModularUI().holder != this
                || server.distanceToSqr(getPos().getX() + .5, getPos().getY() + .5, getPos().getZ() + .5) > 64
                || !server.serverLevel().mayInteract(server, getPos())) return "gui.gt_shanhai.stellar_cloud.settings_denied";
        return "";
    }

    private final class CloudPatternConfigurator implements IFancyConfigurator {
        @Override public Component getTitle() { return Component.translatable("gui.gt_shanhai.stellar_cloud.title"); }
        @Override public IGuiTexture getIcon() { return STOCK_INPUT_ICON; }
        @Override public Widget createConfigurator() {
            return StellarCloudConfiguratorUi.create(player -> new StellarCloudUiContract.ConfiguratorView(
                            true, cloudEnabled, "gui.gt_shanhai.stellar_cloud.source_native", cloudStatus, cloudPublishedCount,
                            StellarCloudUiContract.control(cloudUiDisabledReason(player))),
                    RecipeTypePatternBufferPartMachine.this::changeCloudEnabled, () -> cloudPublishedPatterns);
        }
    }

    public RecipeTypePatternBufferPartMachine resolveRemotePatternOwner() {
        return this;
    }

    public void setPatternPreviewLevelFallback(@Nullable Supplier<Level> fallback) {
        this.patternPreviewLevelFallback = fallback;
    }

    private Level patternPreviewLevel() {
        Level level = getLevel();
        if (level != null) return level;
        Supplier<Level> fallback = patternPreviewLevelFallback;
        return fallback == null ? null : fallback.get();
    }

    public StellarTerminalDetail terminalDetail(long serverId) {
        Component name = this.customName == null || this.customName.isEmpty()
                ? Component.translatable(getDefinition().getDescriptionId())
                : Component.literal(this.customName);
        Component host = Component.empty();
        int hostCount = 0;
        boolean hostFormed = false;
        int hostX = 0;
        int hostY = 0;
        int hostZ = 0;
        List<? extends IMultiController> controllers = getControllers();
        if (controllers != null) {
            for (int index = 0; index < controllers.size(); index++) {
                IMultiController controller = controllers.get(index);
                if (controller == null) continue;
                hostCount++;
                if (controller.isFormed()) hostFormed = true;
                MultiblockControllerMachine machine = controller.self();
                if (machine == null || machine.getDefinition() == null || !host.getString().isEmpty()) continue;
                host = Component.translatable(machine.getDefinition().getDescriptionId());
                hostX = machine.getPos().getX();
                hostY = machine.getPos().getY();
                hostZ = machine.getPos().getZ();
            }
        }
        int capacity = Math.max(0, maxPatternCount);
        int filled = 0;
        ItemStackTransfer patterns = getPatternInventory();
        if (patterns != null) {
            int slots = Math.min(capacity, patterns.getSlots());
            for (int slot = 0; slot < slots; slot++) {
                if (!patterns.getStackInSlot(slot).isEmpty()) filled++;
            }
        }
        int mothers = 0;
        for (int slot = 0; slot < wildcardSlotCount; slot++) {
            if (!wildcardPatternInventory.getStackInSlot(slot).isEmpty()) mothers++;
        }
        ItemStack circuitStack = getSharedCircuitInventory().getStackInSlot(0);
        int circuit = circuitStack.isEmpty() ? -1 : IntCircuitBehaviour.getCircuitConfiguration(circuitStack);
        String hostStatus = hostCount == 0 ? "" : StellarPatternStuckWatch.currentHostStatus(this);
        String hostTypes = hostCount == 0 ? "" : terminalHostRecipeTypes();
        List<BlockPos> proxyPositions = getBoundProxyPositions();
        int proxyCount = proxyPositions == null ? 0 : proxyPositions.size();
        return new StellarTerminalDetail(serverId, name, host,
                getPos().getX(), getPos().getY(), getPos().getZ(),
                filled, capacity, mothers, wildcardPatterns.size(),
                isOutputMultiplierModeEnabled(), getPatternOutputMultiplier(),
                circuit, gtShanhai$getWarningSlotCount(), isOnline(),
                hostCount, hostFormed, hostX, hostY, hostZ,
                hostStatus, hostTypes, terminalStuckBroadcast(),
                proxyCount, terminalProxyLines(proxyPositions, proxyCount));
    }

    private String terminalProxyLines(List<BlockPos> positions, int proxyCount) {
        if (positions == null || proxyCount <= 0) return "";
        StringBuilder builder = new StringBuilder();
        int shown = 0;
        Level level = getLevel();
        int limit = Math.min(proxyCount, 8);
        for (int index = 0; index < limit; index++) {
            BlockPos pos = positions.get(index);
            if (pos == null) continue;
            if (builder.length() > 0) builder.append('\n');
            builder.append(pos.getX()).append(", ").append(pos.getY()).append(", ").append(pos.getZ());
            builder.append(' ').append(proxyStateLabel(level, pos));
            shown++;
        }
        int hidden = proxyCount - shown;
        if (hidden > 0) {
            if (builder.length() > 0) builder.append('\n');
            builder.append("还有 ").append(hidden).append(" 个代理");
        }
        return clip(builder.toString(), 480);
    }

    private static String proxyStateLabel(Level level, BlockPos pos) {
        if (level == null || !level.hasChunkAt(pos)) return "区块未加载";
        if (MetaMachine.getMachine(level, pos) instanceof MultiblockPartMachine part && part.isFormed()) {
            return "已成型";
        }
        return "未成型";
    }

    private String terminalHostRecipeTypes() {
        List<String> ids = gtShanhai$hostRecipeTypeIds();
        if (ids.isEmpty()) return "";
        StringBuilder builder = new StringBuilder();
        int shown = 0;
        for (int index = 0; index < ids.size() && shown < 3; index++) {
            if (builder.length() > 0) builder.append(" / ");
            GTRecipeType type = PatternRecipeTypeHelper.resolveRecipeType(ids.get(index));
            builder.append(type == null ? ids.get(index) : wildcardRecipeTypeDisplayName(type));
            shown++;
        }
        if (ids.size() > shown) {
            builder.append(" 等").append(ids.size() - shown).append("项");
        }
        return clip(builder.toString(), 120);
    }

    private String terminalStuckBroadcast() {
        StringBuilder builder = new StringBuilder();
        int shown = 0;
        for (int slot = stuckRuntimeWarningSlots.nextSetBit(0); slot >= 0 && shown < 4;
                slot = stuckRuntimeWarningSlots.nextSetBit(slot + 1)) {
            String line = stuckRuntimeBroadcasts.get(slot);
            if (line == null || line.isEmpty()) continue;
            if (builder.length() > 0) builder.append('\n');
            builder.append(line);
            shown++;
        }
        int hidden = stuckRuntimeWarningSlots.cardinality() - shown;
        if (hidden > 0) {
            if (builder.length() > 0) builder.append('\n');
            builder.append("还有 ").append(hidden).append(" 个卡死槽");
        }
        String strong = terminalStrongMatchLines();
        if (!strong.isEmpty()) {
            if (builder.length() > 0) builder.append('\n');
            builder.append(strong);
        }
        return clip(builder.toString(), 960);
    }

    private String terminalStrongMatchLines() {
        if (!strongPatternMatchMode || strictRecipeIdWarningSlots.isEmpty()) return "";
        StringBuilder builder = new StringBuilder();
        int shown = 0;
        for (int slot = strictRecipeIdWarningSlots.nextSetBit(0); slot >= 0 && shown < 3;
                slot = strictRecipeIdWarningSlots.nextSetBit(slot + 1)) {
            String line = gtShanhai$strongMatchReason(slot);
            if (line.isEmpty()) continue;
            if (builder.length() > 0) builder.append('\n');
            builder.append("槽位 ").append(slot + 1).append(' ').append(line);
            shown++;
        }
        int hidden = strictRecipeIdWarningSlots.cardinality() - shown;
        if (hidden > 0) {
            if (builder.length() > 0) builder.append('\n');
            builder.append("还有 ").append(hidden).append(" 个强匹配报错槽");
        }
        return builder.toString();
    }

    private static String clip(String text, int max) {
        if (text == null || text.isEmpty()) return "";
        return text.length() <= max ? text : text.substring(0, max);
    }

    public boolean isValidRemotePatternSlot(int slot) {
        return slot >= 0 && slot < this.maxPatternCount;
    }

    public void snapshotWildcardHostTypes(List<String> ids, List<String> names) {
        for (GTRecipeType type : WildcardPatternRecipeTypeBinding.collectHostRecipeTypes(getControllers())) {
            if (type == null || type.registryName == null || ids.size() >= 64) continue;
            ids.add(type.registryName.toString());
            names.add(wildcardRecipeTypeDisplayName(type));
        }
    }

    public ModularUI createRemotePatternUI(Player player, IUIHolder holder) {
        return createRemotePatternUI(player, holder, -1);
    }

    public ModularUI createRemotePatternUI(Player player, IUIHolder holder, int slot) {
        boolean wildcard = holder instanceof ShanhaiStellarRemoteUIHolder remote
                && remote.mode() == ShanhaiStellarRemoteUIHolder.Mode.FOCUSED_WILDCARD;
        if (wildcard ? slot < 0 || slot >= wildcardSlotCount : slot >= 0 && !isValidRemotePatternSlot(slot)) return null;
        return RecipeThreadConfigurationPage.createGlassUI(this, player, holder);
    }

    public ModularUI createRemoteSlotCatalystUI(Player player, int slot, IUIHolder holder) {
        if (!isValidRemotePatternSlot(slot)) return null;

        WidgetGroup root = RecipeThreadPanelWidget.stellarRoot(176, 180);
        root.addWidget(new LabelWidget(8, 4, () -> Component.translatable(
                "gui.gt_shanhai.remote_pattern_catalyst", slot + 1).getString()));
        CachedPatternSlotWidget preview = new CachedPatternSlotWidget(getPatternInventory(), slot, 150, 134,
                () -> gtShanhai$isPatternSlotWarning(slot), this::patternPreviewLevel);
        preview.setCanTakeItems(false).setCanPutItems(false).setBackground(StellarGlassTexture.slot());
        preview.setOccupiedTexture(StellarGlassTexture.slot());
        preview.setFocused(true);
        root.addWidget(preview);
        root.addWidget(new ButtonWidget(8, 134, 136, 16, glassButton(new TextTexture(
                Component.translatable("gui.gt_shanhai.ultimate_terminal.report.open_main").getString())), click -> {
                    if (player instanceof ServerPlayer serverPlayer && holder instanceof
                            com.dishanhai.gt_shanhai.common.item.terminal.ShanhaiStellarRemoteUIHolder remote) {
                        remote.openMainUI(serverPlayer);
                    }
                }));
        MEPatternCatalystUIManager manager = createGlassCatalystUIManager(8);
        manager.setBackground(StellarGlassTexture.panel());
        root.addWidget(manager);
        manager.toggleFor(slot);
        layoutRemoteCatalystContainers(manager);
        root.addWidget(new ButtonWidget(8, 158, 100, 16, glassButton(new TextTexture(
                Component.translatable("gui.gt_shanhai.ultimate_terminal.report.slot_info").getString())), click -> {
                    if (!(player instanceof ServerPlayer serverPlayer)) return;
                    StellarPatternStuckReport.Entry entry = gtShanhai$getStuckReportEntry(slot);
                    if (entry == null) {
                        serverPlayer.sendSystemMessage(Component.translatable(
                                "gui.gt_shanhai.ultimate_terminal.report.slot_resolved"));
                        return;
                    }
                    serverPlayer.closeContainer();
                    com.dishanhai.gt_shanhai.network.ShanhaiTerminalReportPacket.sendAndOpenTo(serverPlayer,
                            gtShanhai$buildStuckReport());
                }));
        root.addWidget(new ButtonWidget(112, 158, 56, 16, glassButton(new TextTexture(
                Component.translatable("gui.gt_shanhai.remote_pattern_return").getString())), click -> {
                    if (player instanceof ServerPlayer serverPlayer) {
                        com.dishanhai.gt_shanhai.common.item.terminal.ShanhaiPatternTerminalOpenHelper
                                .openFirst(serverPlayer);
                    }
                }));
        return new ModularUI(176, 266, holder, player)
                .widget(root)
                .widget(UITemplate.bindPlayerInventory(player.getInventory(), StellarGlassTexture.slot(), 7, 184, true))
                .background(StellarGlassTexture.root());
    }

    private static void layoutRemoteCatalystContainers(MEPatternCatalystUIManager manager) {
        if (manager.widgets.size() < 3) return;
        Widget itemContainer = manager.widgets.get(1);
        Widget fluidContainer = manager.widgets.get(2);
        fluidContainer.setSelfPosition(
                itemContainer.getPositionX() + itemContainer.getSizeWidth() + 4,
                itemContainer.getPositionY());
        manager.setSize(
                Math.max(manager.widgets.get(0).getSizeWidth(),
                        fluidContainer.getPositionX() + fluidContainer.getSizeWidth()),
                Math.max(itemContainer.getPositionY() + itemContainer.getSizeHeight(),
                        fluidContainer.getPositionY() + fluidContainer.getSizeHeight()));
    }

    private MEPatternCatalystUIManager createGlassCatalystUIManager(int dockX) {
        return new MEPatternCatalystUIManager(dockX, this.catalystItems, this.catalystFluids,
                this.cacheRecipeCount, this::removeSlotFromGTRecipeCache) {
            @Override
            public void toggleFor(int index) {
                super.toggleFor(index);
                RecipeThreadPanelWidget.styleCatalystControls(this);
            }
        };
    }

    public ModularUI createRemoteStockInputUI(Player player, IUIHolder holder) {
        return createRemoteSidebarUI(player, holder,
                createStockInputSidebarPage(collectParentConfigurators()));
    }

    public ModularUI createRemoteOutputMultiplierUI(Player player, IUIHolder holder) {
        return createRemoteSidebarUI(player, holder,
                FancyConfiguratorSidebarPage.single(new OutputMultiplierConfigurator()));
    }

    public ModularUI createRemoteStrongPatternMatchUI(Player player, IUIHolder holder) {
        return createRemoteSidebarUI(player, holder,
                FancyConfiguratorSidebarPage.single(new StrongPatternMatchConfigurator()));
    }

    public ModularUI createRemoteSharedInputsUI(Player player, IUIHolder holder) {
        return createRemoteSidebarUI(player, holder, sharedInputsPage(collectParentConfigurators()));
    }

    public ModularUI createRemotePatternBehaviorUI(Player player, IUIHolder holder) {
        return createRemoteSidebarUI(player, holder, patternBehaviorPage(collectParentConfigurators()));
    }

    public ModularUI createRemoteRefundUI(Player player, IUIHolder holder) {
        List<IFancyConfigurator> parent = collectParentConfigurators();
        if (PARENT_REFUND >= parent.size()) return null;
        return createRemoteSidebarUI(player, holder,
                FancyConfiguratorSidebarPage.single(parent.get(PARENT_REFUND)));
    }

    public ModularUI createRemoteWildcardUI(Player player, IUIHolder holder,
            List<String> typeIds, List<String> typeNames) {
        int width = Math.max(176, wildcardPanelWidth());
        int inventoryY = 182;
        int height = inventoryY + REMOTE_PLAYER_INVENTORY_HEIGHT;
        WidgetGroup root = RecipeThreadPanelWidget.stellarRoot(width, height);
        root.addWidget(createRemoteWildcardContent(typeIds, typeNames, -1));
        root.addWidget(remoteReturnButton(player, width - 64, 162));
        root.addWidget(remotePlayerInventory(player, width, inventoryY));
        return new ModularUI(width, height, holder, player).widget(root).background(StellarGlassTexture.root());
    }

    /** 遠端通配頁以介面區域狀態保存選取，不改機器上其他檢視者的母槽與頁碼。 */
    private WidgetGroup createRemoteWildcardContent(List<String> typeIds, List<String> typeNames, int focusedMother) {
        int width = Math.max(176, wildcardPanelWidth());
        int mother = focusedMother >= 0 ? focusedMother : Math.max(0, Math.min(selectedWildcardMotherSlot, wildcardSlotCount - 1));
        int[] selection = {mother, mother / wildcardSlotsPerPage};
        WidgetGroup root = new WidgetGroup(0, 0, width, 160);
        WidgetGroup slotHost = new WidgetGroup(0, 30, width, 30);
        Runnable[] rebuildSlots = new Runnable[1];
        rebuildSlots[0] = () -> {
            slotHost.clearAllWidgets();
            int start = selection[1] * wildcardSlotsPerPage;
            int end = Math.min(start + wildcardSlotsPerPage, wildcardSlotCount);
            for (int index = start; index < end; index++) {
                int selected = index;
                int x = 8 + (index - start) * 18;
                slotHost.addWidget(new SlotWidget(wildcardPatternInventory, index, x, 0) {
                    @Override
                    public void drawInBackground(net.minecraft.client.gui.GuiGraphics graphics, int mx, int my, float partialTicks) {
                        super.drawInBackground(graphics, mx, my, partialTicks);
                        if (selected == focusedMother) CachedPatternSlotWidget.gtShanhai$drawFocusBorder(
                                graphics, getPositionX(), getPositionY(), getSizeWidth(), getSizeHeight());
                    }
                }.setBackground(StellarGlassTexture.slot(), GuiTextures.PATTERN_OVERLAY));
                slotHost.addWidget(new ButtonWidget(x + 1, 18, 16, 10,
                        glassButton(new TextTexture((selection[0] == index ? "§a" : "§7") + (index + 1), -1)), click -> {
                            selection[0] = selected;
                            rebuildSlots[0].run();
                        }));
            }
        };
        root.addWidget(new LabelWidget(8, 4, () -> Component.translatable(
                "gui.gt_shanhai.wildcard_pattern_config").getString()));
        root.addWidget(new ButtonWidget(8, 16, 24, 12, glassButton(new TextTexture("<<", -1)), click -> {
            if (selection[1] > 0) { selection[1]--; rebuildSlots[0].run(); }
        }));
        root.addWidget(new LabelWidget(width / 2 - 12, 18, () -> (selection[1] + 1) + " / " + wildcardMaxPages));
        root.addWidget(new ButtonWidget(width - 32, 16, 24, 12, glassButton(new TextTexture(">>", -1)), click -> {
            if (selection[1] < wildcardMaxPages - 1) { selection[1]++; rebuildSlots[0].run(); }
        }));
        rebuildSlots[0].run();
        root.addWidget(slotHost);
        root.addWidget(new LabelWidget(8, 62, () -> Component.translatable(
                "gui.gt_shanhai.wildcard_pattern_slot",
                selection[0] + 1, remoteWildcardTypeText(selection[0])).getString()));
        root.addWidget(new LabelWidget(8, 74, () -> Component.translatable(
                "gui.gt_shanhai.wildcard_pattern_expanded", wildcardPreviewByMother.get(selection[0]).size()).getString()));

        DraggableScrollableWidgetGroup typeList = new DraggableScrollableWidgetGroup(8, 86, width - 16, 72);
        typeList.setBackground(StellarGlassTexture.display());
        typeList.setYScrollBarWidth(4).setYBarStyle(
                new ColorRectTexture(0xFF3F4252),
                new ColorRectTexture(0xFFE0E2EA).setRadius(2));
        int count = Math.min(typeIds.size(), typeNames.size());
        int y = 2;
        typeList.addWidget(new ButtonWidget(2, y, 148, 16,
                glassButton(new TextTexture(Component.translatable("gui.gt_shanhai.wildcard_pattern_auto").getString(), -1)),
                click -> clearWildcardRecipeType(selection[0])));
        y += 18;
        for (int index = 0; index < count; index++) {
            String typeId = typeIds.get(index);
            String typeName = typeNames.get(index);
            typeList.addWidget(new ButtonWidget(2, y, 148, 16,
                    glassButton(new TextTexture(typeName, -1)),
                    click -> assignWildcardRecipeTypeId(selection[0], typeId)));
            y += 18;
        }
        root.addWidget(typeList);
        return root;
    }

    private ModularUI createRemoteSidebarUI(Player player, IUIHolder holder, FancyConfiguratorSidebarPage page) {
        Widget content = page.createMainPage(null);
        int width = Math.max(176, content.getSize().width);
        int inventoryY = content.getSize().height + 22;
        int height = inventoryY + REMOTE_PLAYER_INVENTORY_HEIGHT;
        WidgetGroup root = RecipeThreadPanelWidget.stellarRoot(width, height);
        root.addWidget(content);
        root.addWidget(remoteReturnButton(player, width - 64, content.getSize().height + 2));
        root.addWidget(remotePlayerInventory(player, width, inventoryY));
        return new ModularUI(width, height, holder, player)
                .widget(root)
                .background(StellarGlassTexture.root());
    }

    private static Widget remotePlayerInventory(Player player, int width, int y) {
        int x = Math.max(7, (width - 162) / 2);
        return UITemplate.bindPlayerInventory(player.getInventory(), StellarGlassTexture.slot(), x, y, true);
    }

    private ButtonWidget remoteReturnButton(Player player, int x, int y) {
        return new ButtonWidget(x, y, 56, 16, glassButton(new TextTexture(
                Component.translatable("gui.gt_shanhai.remote_pattern_return").getString())), click -> {
            if (player instanceof ServerPlayer serverPlayer) {
                com.dishanhai.gt_shanhai.common.item.terminal.ShanhaiPatternTerminalOpenHelper
                        .openFirst(serverPlayer);
            }
        });
    }

    private void assignWildcardRecipeTypeId(int slot, String typeId) {
        if (slot < 0 || slot >= wildcardSlotCount || typeId == null || typeId.isEmpty()) return;
        ItemStack stack = wildcardPatternInventory.getStackInSlot(slot);
        if (stack.isEmpty()) return;
        gtShanhai$setWildcardMotherPattern(slot, WildcardPatternRecipeTypeBinding.assign(stack, typeId),
                gtShanhai$getWildcardMotherCircuit(slot));
    }

    private String remoteWildcardTypeText(int mother) {
        String typeId = mother < 0 || mother >= wildcardSlotCount ? "" : PatternRecipeTypeHelper.readRecipeTypeId(
                wildcardPatternInventory.getStackInSlot(mother));
        if (typeId.isEmpty()) {
            return Component.translatable("gui.gt_shanhai.wildcard_pattern_auto").getString();
        }
        GTRecipeType type = PatternRecipeTypeHelper.resolveRecipeType(typeId);
        if (type == null) {
            return Component.translatable("gui.gt_shanhai.wildcard_pattern_unavailable_type", typeId).getString();
        }
        return wildcardRecipeTypeDisplayName(type);
    }

    /** 统计已配置的库存输入格数（物品+流体），用于 UI 上的 "X / 32" 显示。 */
    private int countConfiguredStockSlots() {
        int count = 0;
        for (int i = 0; i < this.stockItemHandler.getConfigurableSlots(); i++) {
            if (this.stockItemHandler.getConfigurableSlot(i).getConfig() != null) count++;
        }
        for (int i = 0; i < this.stockFluidHandler.getConfigurableSlots(); i++) {
            if (this.stockFluidHandler.getConfigurableSlot(i).getConfig() != null) count++;
        }
        return count;
    }

    private void refreshPatternRecipeTypes() {
        jadeRecipeTypesTick = Long.MIN_VALUE;
        Arrays.fill(patternRecipeTypeIds, "");
        Arrays.fill(patternRecipeTypeTags, null);
        Arrays.fill(inferredPatternStackHashes, Integer.MIN_VALUE);
    }

    /** Let Jade look up already loaded hosts without getControllers() loading their chunks. */
    public List<BlockPos> gtShanhai$getJadeControllerPositions() {
        return List.copyOf(controllerPositions);
    }

    /** Keeps Jade observers on the same ordinary-slot summary; a short lease also catches in-place NBT changes. */
    public List<String> gtShanhai$getJadeRecipeTypeIds() {
        Level level = getLevel();
        long tick = level == null ? Long.MIN_VALUE : level.getGameTime();
        if (jadeRecipeTypesTick != Long.MIN_VALUE && tick >= jadeRecipeTypesTick && tick - jadeRecipeTypesTick < 20)
            return jadeRecipeTypes;
        var ids = new java.util.LinkedHashSet<String>();
        var patterns = getPatternInventory();
        for (int slot = 0; slot < patterns.getSlots(); slot++) {
            String id = PatternRecipeTypeHelper.readRecipeTypeId(patterns.getStackInSlot(slot));
            if (!id.isEmpty()) ids.add(id);
        }
        jadeRecipeTypesTick = tick;
        jadeRecipeTypes = List.copyOf(ids);
        return jadeRecipeTypes;
    }

    private void rebuildConfiguredPatternSlots() {
        configuredPatternSlots.clear(0, maxPatternCount);
        for (int slot = 0; slot < Math.min(maxPatternCount, getPatternInventory().getSlots()); slot++) {
            configuredPatternSlots.set(slot, hasPatternInSlot(slot));
        }
    }

    private void refreshPatternRecipeType(int slot) {
        if (slot < 0 || slot >= patternRecipeTypeIds.length) return;
        inferredPatternStackHashes[slot] = Integer.MIN_VALUE;
        if (slot >= getPatternInventory().getSlots()) {
            patternRecipeTypeIds[slot] = "";
            patternRecipeTypeTags[slot] = null;
            return;
        }
        ItemStack stack = getPatternInventory().getStackInSlot(slot);
        patternRecipeTypeIds[slot] = PatternRecipeTypeHelper.readRecipeTypeId(stack);
        patternRecipeTypeTags[slot] = patternRecipeTypeIds[slot];
    }

    private List<Component> gtShanhai$patternSlotTooltips(Integer slot) {
        if (slot == null || !strongPatternMatchMode || !gtShanhai$isPatternSlotWarning(slot)) {
            return List.of();
        }
        if (slot < 0 || slot >= getPatternInventory().getSlots()) return List.of();
        ArrayList<Component> lines = new ArrayList<>(2);
        StellarPatternStrongMatchMessages.explain(patternPreviewLevel(), getPatternInventory().getStackInSlot(slot))
                .addTooltip(lines);
        return lines;
    }

    /** 星律卡死告警用。强匹配没拒绝时返回空串，沿用原来的主机状态。 */
    public String gtShanhai$strongMatchReason(int slot) {
        return gtShanhai$strongMatchReason(slot, 180);
    }

    /** 完整告警詳情專用，保留原摘要 API 的長度限制。 */
    public String gtShanhai$fullStrongMatchReason(int slot) {
        return gtShanhai$strongMatchReason(slot, 0);
    }

    private String gtShanhai$strongMatchReason(int slot, int maxDetail) {
        if (!strongPatternMatchMode || slot < 0 || slot >= maxPatternCount
                || slot >= getPatternInventory().getSlots()) {
            return "";
        }
        return StellarPatternStrongMatchMessages.explain(getLevel(), getPatternInventory().getStackInSlot(slot))
                .line(maxDetail);
    }

    public String gtShanhai$firstStrongMatchLine() {
        if (!strongPatternMatchMode || strictRecipeIdWarningSlots.isEmpty()) return "";
        for (int slot = strictRecipeIdWarningSlots.nextSetBit(0); slot >= 0;
                slot = strictRecipeIdWarningSlots.nextSetBit(slot + 1)) {
            String line = gtShanhai$strongMatchReason(slot);
            if (!line.isEmpty()) return line;
        }
        return "";
    }

    private String gtShanhai$strongMatchReportLine() {
        if (!strongPatternMatchMode) {
            return Component.translatable("gt_shanhai.stellar.strong_match.report_off").getString();
        }
        // 服务端的样板变化一定经 onPatternChange → gtShanhai$setStrongPatternMatchWarning 失效缓存，
        // 窗口内不必再对全部槽的 NBT 求哈希；客户端收不到失效回调，仍用哈希发现同步过来的变化。
        boolean remote = isRemote();
        int hash = remote ? gtShanhai$strongMatchInventoryHash() : 0;
        long tick = getOffsetTimer();
        if ((!remote || hash == cachedStrongMatchReportHash)
                && tick - cachedStrongMatchReportTick >= 0L
                && tick - cachedStrongMatchReportTick < 20L) {
            return cachedStrongMatchReport;
        }
        int count = 0;
        String first = "";
        int slots = Math.min(maxPatternCount, getPatternInventory().getSlots());
        Level level = patternPreviewLevel();
        for (int slot = 0; slot < slots; slot++) {
            StellarPatternStrongMatchMessages.Report report = StellarPatternStrongMatchMessages.explain(
                    level, getPatternInventory().getStackInSlot(slot));
            if (!report.failed()) continue;
            count++;
            if (first.isEmpty()) {
                first = report.headline().getString();
            }
        }
        cachedStrongMatchReportTick = tick;
        cachedStrongMatchReportHash = hash;
        cachedStrongMatchReport = count == 0
                ? Component.translatable("gt_shanhai.stellar.strong_match.report_clear").getString()
                : Component.translatable("gt_shanhai.stellar.strong_match.report_count", count, first).getString();
        return cachedStrongMatchReport;
    }

    private int gtShanhai$strongMatchInventoryHash() {
        int hash = Boolean.hashCode(strongPatternMatchMode);
        int slots = Math.min(maxPatternCount, getPatternInventory().getSlots());
        for (int slot = 0; slot < slots; slot++) {
            hash = 31 * hash + stackKeyHash(getPatternInventory().getStackInSlot(slot));
        }
        return hash;
    }

    private void gtShanhai$invalidateStrongMatchReport() {
        cachedStrongMatchReportTick = Long.MIN_VALUE;
    }

    private void gtShanhai$setStrongPatternMatchWarning(int slot, boolean warning) {
        if (isRemote() || slot < 0 || slot >= maxPatternCount) return;
        if (slot < getPatternInventory().getSlots()) {
            strictRecipeIdWarningStackHashes[slot] =
                    stackKeyHash(getPatternInventory().getStackInSlot(slot));
        }
        if (warning) {
            strictRecipeIdWarningSlots.set(slot);
        } else {
            strictRecipeIdWarningSlots.clear(slot);
        }
        gtShanhai$invalidateStrongMatchReport();
        gtShanhai$refreshPatternSlotWarning(slot);
    }

    private boolean gtShanhai$hasStrongPatternMetadata(ItemStack stack) {
        return PatternRecipeIdMatchPolicy.hasTypePrefix(
                PatternRecipeTypeHelper.readRecipeTypeId(stack),
                PatternRecipeTypeHelper.readRecipeId(stack));
    }

    private void gtShanhai$refreshPatternSlotWarning(int slot) {
        if (isRemote() || slot < 0 || slot >= maxPatternCount || slot >= getPatternInventory().getSlots()) return;
        ItemStack stack = getPatternInventory().getStackInSlot(slot);
        if (stack.isEmpty()) {
            gtShanhai$clearPatternSlotRuntimeSnapshot(slot);
            strictRecipeIdWarningSlots.clear(slot);
            gtShanhai$setPatternSlotWarning(slot, false);
            return;
        }
        List<String> hostRecipeTypeIds = gtShanhai$hostRecipeTypeIds();
        if (hostRecipeTypeIds.isEmpty()) {
            gtShanhai$setPatternSlotWarning(slot,
                    strictRecipeIdWarningSlots.get(slot) || stuckRuntimeWarningSlots.get(slot));
            return;
        }
        boolean wrongHost = StellarPatternWarningPolicy.isWrongHost(
                gtShanhai$getPatternRecipeTypeId(slot),
                true,
                true,
                hostRecipeTypeIds,
                RecipeTypeSharedSearchSets::isShared);
        gtShanhai$setPatternSlotWarning(slot,
                strictRecipeIdWarningSlots.get(slot) || stuckRuntimeWarningSlots.get(slot) || wrongHost);
    }

    private void gtShanhai$clearResolvedRuntimeWarnings() {
        if (isRemote() || stuckRuntimeWarningSlots.isEmpty()) return;
        BitSet slots = (BitSet) stuckRuntimeWarningSlots.clone();
        for (int slot = slots.nextSetBit(0); slot >= 0; slot = slots.nextSetBit(slot + 1)) {
            if (gtShanhai$isRuntimeWarningResolved(slot)) {
                gtShanhai$clearPatternSlotRuntimeWarning(slot);
            }
        }
    }

    /** 通配展開槽沒有主頁樣板格。告警裡改寫成展開序號和母槽，普通槽仍用原來的槽號。 */
    public String gtShanhai$describeStuckSlot(int slot) {
        if (slot < maxPatternCount || wildcardPatterns == null) return "";
        CloudSlot cloud = cloudSlotAt(slot);
        if (cloud != null) return Component.translatable("gui.gt_shanhai.stellar_cloud.title").getString()
                + " / " + cloud.entry + " / " + gtShanhai$getPatternRecipeId(slot);
        int localSlot = wildcardLocalIndex(slot);
        if (localSlot < 0 || localSlot >= wildcardPatterns.size()) return "";
        IPatternDetails pattern = wildcardPatterns.get(localSlot);
        if (pattern == null || wildcardPreviewByMother == null) {
            return StellarPatternWarningText.store(StellarPatternWarningText.line("wildcard_slot", localSlot + 1));
        }
        StringBuilder mothers = new StringBuilder();
        for (int mother = 0; mother < wildcardPreviewByMother.size(); mother++) {
            List<IPatternDetails> preview = wildcardPreviewByMother.get(mother);
            if (preview == null || !preview.contains(pattern)) continue;
            if (mothers.length() > 0) mothers.append(',');
            mothers.append(mother + 1);
        }
        if (mothers.length() == 0) {
            return StellarPatternWarningText.store(StellarPatternWarningText.line("wildcard_slot", localSlot + 1));
        }
        return StellarPatternWarningText.store(StellarPatternWarningText.line(
                "wildcard_slot_mother", localSlot + 1, mothers.toString()));
    }

    public int gtShanhai$findStuckMotherSlot(int slot) {
        int local = wildcardLocalIndex(slot);
        if (wildcardPatterns == null || local < 0 || local >= wildcardPatterns.size()) return -1;
        IPatternDetails pattern = wildcardPatterns.get(local);
        if (pattern == null) return -1;
        for (int mother = 0; mother < wildcardPreviewByMother.size(); mother++) {
            List<IPatternDetails> preview = wildcardPreviewByMother.get(mother);
            if (preview != null && preview.contains(pattern)) return mother;
        }
        return -1;
    }

    /** 普通樣板槽與通配展開槽都要能登記卡死。展開槽從 {@code maxPatternCount} 起編。 */
    private boolean gtShanhai$isRuntimeTrackableSlot(int slot) {
        return slot >= 0 && slot < getInternalSlotCount();
    }

    private void gtShanhai$clearWildcardRuntimeWarnings() {
        if (stuckRuntimeWarningSlots.isEmpty()) return;
        int slot = stuckRuntimeWarningSlots.nextSetBit(maxPatternCount);
        while (slot >= 0) {
            int next = stuckRuntimeWarningSlots.nextSetBit(slot + 1);
            gtShanhai$clearPatternSlotRuntimeSnapshot(slot);
            slot = next;
        }
    }

    /** 僅決定取料紅框是否解除；AE 訂單歷史由真實連結另外判定，不在此標為已解決。 */
    private boolean gtShanhai$isRuntimeWarningResolved(int slot) {
        if (!gtShanhai$isRuntimeTrackableSlot(slot)) return true;
        Object2LongMap<AEItemKey> itemSnapshot = stuckRuntimeItemSnapshots.get(slot);
        Object2LongMap<AEFluidKey> fluidSnapshot = stuckRuntimeFluidSnapshots.get(slot);
        if ((itemSnapshot == null || itemSnapshot.isEmpty()) && (fluidSnapshot == null || fluidSnapshot.isEmpty())) {
            return true;
        }
        MEPatternBufferPartMachineBase.InternalSlot internalSlot = getInternalSlot(slot);
        return !gtShanhai$stillContainsAll(itemSnapshot, internalSlot.getItemInventory())
                || !gtShanhai$stillContainsAll(fluidSnapshot, internalSlot.getFluidInventory());
    }

    private void gtShanhai$clearPatternSlotRuntimeSnapshot(int slot) {
        stuckRuntimeWarningSlots.clear(slot);
        stuckRuntimeItemSnapshots.remove(slot);
        stuckRuntimeFluidSnapshots.remove(slot);
        stuckRuntimeBroadcasts.remove(slot);
        stuckRuntimeReports.remove(slot);
    }

    private void gtShanhai$clearPatternSlotRuntimeSnapshots() {
        stuckRuntimeWarningSlots.clear();
        stuckRuntimeItemSnapshots.clear();
        stuckRuntimeFluidSnapshots.clear();
        stuckRuntimeBroadcasts.clear();
        stuckRuntimeReports.clear();
    }

    private static <T> Object2LongOpenHashMap<T> gtShanhai$copyPositiveSnapshot(@Nullable Object2LongMap<T> source) {
        Object2LongOpenHashMap<T> result = new Object2LongOpenHashMap<>();
        if (source == null) return result;
        for (Object2LongMap.Entry<T> entry : source.object2LongEntrySet()) {
            if (entry.getLongValue() > 0L) {
                result.put(entry.getKey(), entry.getLongValue());
            }
        }
        return result;
    }

    private static <T> boolean gtShanhai$stillContainsAll(@Nullable Object2LongMap<T> snapshot,
            @Nullable Object2LongMap<T> current) {
        if (snapshot == null || snapshot.isEmpty()) return true;
        if (current == null) return false;
        for (Object2LongMap.Entry<T> entry : snapshot.object2LongEntrySet()) {
            if (current.getLong(entry.getKey()) < entry.getLongValue()) {
                return false;
            }
        }
        return true;
    }

    private List<String> gtShanhai$hostRecipeTypeIds() {
        long tick = getOffsetTimer();
        if (tick - cachedHostRecipeTypeTick >= 0L
                && tick - cachedHostRecipeTypeTick < HOST_RECIPE_TYPE_ID_CACHE_TICKS) {
            return cachedHostRecipeTypeIds;
        }
        List<GTRecipeType> hostTypes = WildcardPatternRecipeTypeBinding.collectHostRecipeTypes(getControllers());
        if (hostTypes.isEmpty()) {
            cachedHostRecipeTypeIds = List.of();
        } else {
            List<String> result = new ArrayList<>(hostTypes.size());
            for (GTRecipeType type : hostTypes) {
                if (type != null && type.registryName != null) {
                    result.add(type.registryName.toString());
                }
            }
            cachedHostRecipeTypeIds = List.copyOf(result);
        }
        cachedHostRecipeTypeTick = tick;
        return cachedHostRecipeTypeIds;
    }

    private BitSet gtShanhai$warningSlotSet() {
        String encoded = warningSlots == null ? "" : warningSlots;
        if (!Objects.equals(cachedWarningSlotsEncoded, encoded)) {
            cachedWarningSlots = StellarPatternWarningPolicy.decodeWarningSlots(encoded);
            cachedWarningSlotsEncoded = encoded;
        }
        return cachedWarningSlots;
    }

    private record OutputMultiplierPatternCacheEntry(
            int sourcePatternDefinitionHash,
            int sourceStackHash,
            String recipeTypeId,
            long multiplier,
            long forgeMultiplier,
            long recipeRevision,
            IPatternDetails pattern) {

        OutputMultiplierPatternCacheEntry(IPatternDetails sourcePattern, ItemStack sourceStack,
                String recipeTypeId, long multiplier, long forgeMultiplier, long recipeRevision,
                IPatternDetails pattern) {
            this(patternDefinitionHash(sourcePattern), stackKeyHash(sourceStack),
                    recipeTypeId, multiplier, forgeMultiplier, recipeRevision, pattern);
        }

        boolean matches(IPatternDetails sourcePattern, ItemStack sourceStack,
                String recipeTypeId, long multiplier, long forgeMultiplier, long recipeRevision) {
            return sourcePatternDefinitionHash == patternDefinitionHash(sourcePattern)
                    && sourceStackHash == stackKeyHash(sourceStack)
                    && Objects.equals(this.recipeTypeId, recipeTypeId)
                    && this.multiplier == multiplier
                    && this.forgeMultiplier == forgeMultiplier
                    && this.recipeRevision == recipeRevision;
        }
    }

    String stockTagWhite() {
        return stockTagWhite == null ? "" : stockTagWhite;
    }

    String stockTagBlack() {
        return stockTagBlack == null ? "" : stockTagBlack;
    }

    void setStockTagWhite(String value) {
        String next = value == null ? "" : value;
        if (next.equals(stockTagWhite)) {
            return;
        }
        stockTagWhite = next;
        if (!isRemote()) {
            markDirty();
        }
    }

    void setStockTagBlack(String value) {
        String next = value == null ? "" : value;
        if (next.equals(stockTagBlack)) {
            return;
        }
        stockTagBlack = next;
        if (!isRemote()) {
            markDirty();
        }
    }

    private boolean stockPickSet;
    private boolean stockPickFluid;
    private int stockPickSlot = -1;
    private PatternBufferStockRequestConfigurator stockRequestUi;

    void bindStockRequestUi(PatternBufferStockRequestConfigurator ui) {
        stockRequestUi = ui;
    }

    boolean stockPickSet() {
        return stockPickSet;
    }

    boolean stockPickFluid() {
        return stockPickFluid;
    }

    int stockPickSlot() {
        return stockPickSlot;
    }

    void noteStockPick(boolean set, boolean fluid, int slot) {
        if (stockPickSet == set && (!set || stockPickFluid == fluid && stockPickSlot == slot)) {
            return;
        }
        stockPickSet = set;
        stockPickFluid = fluid;
        stockPickSlot = slot;
        if (stockRequestUi != null) {
            stockRequestUi.rebuildPickPanel();
        }
    }

    boolean stockRequestEnabled() {
        return stockRequestEnabled;
    }

    void setStockRequestEnabled(boolean enabled) {
        if (isRemote() || stockRequestEnabled == enabled) {
            return;
        }
        stockRequestEnabled = enabled;
        markDirty();
    }

    int stockTagFilledCount() {
        int count = 0;
        for (int i = 0; i < CONFIG_SIZE; i++) {
            if (stockAutomaticConfiguration.contains("Item" + i)) {
                count++;
            }
        }
        return count;
    }

    boolean stockRequestRowEnabled(boolean fluid, int slot) {
        CompoundTag row = PatternBufferStockPull.row(stockRequestLimits, fluid, slot);
        return !row.contains("Enabled") || row.getBoolean("Enabled");
    }

    void setStockRequestRowEnabled(boolean fluid, int slot, boolean enabled) {
        if (isRemote() || stockDraftIndex(fluid, slot) < 0) {
            return;
        }
        CompoundTag row = PatternBufferStockPull.row(stockRequestLimits, fluid, slot);
        if (row.contains("Enabled") && row.getBoolean("Enabled") == enabled) {
            return;
        }
        stockRequestLimits = PatternBufferStockPull.writeRow(stockRequestLimits, fluid, slot, enabled,
                row.getLong("Amount"), row.getLong("Batch"), row.getBoolean("Submitted"));
        markDirty();
    }

    String stockRequestDraft(boolean fluid, int slot, boolean amount) {
        int index = stockDraftIndex(fluid, slot);
        CompoundTag row = PatternBufferStockPull.row(stockRequestLimits, fluid, slot);
        if (index >= 0 && (amount ? stockDraftAmountSet[index] : stockDraftBatchSet[index])) {
            return Long.toString(amount ? stockDraftAmount[index] : stockDraftBatch[index]);
        }
        return Long.toString(amount ? row.getLong("Amount") : row.getLong("Batch"));
    }

    void setStockRequestDraft(boolean fluid, int slot, boolean amount, String text) {
        int index = stockDraftIndex(fluid, slot);
        if (index < 0 || isRemote()) {
            return;
        }
        long parsed = parseStockDraft(text);
        if (parsed < 0L) {
            return;
        }
        if (amount) {
            stockDraftAmount[index] = parsed;
            stockDraftAmountSet[index] = true;
        } else {
            stockDraftBatch[index] = parsed;
            stockDraftBatchSet[index] = true;
        }
    }

    void submitStockRequest(boolean fluid, int slot) {
        int index = stockDraftIndex(fluid, slot);
        if (index < 0 || isRemote()) {
            return;
        }
        CompoundTag row = PatternBufferStockPull.row(stockRequestLimits, fluid, slot);
        long amount = stockDraftAmountSet[index] ? stockDraftAmount[index] : row.getLong("Amount");
        long batch = stockDraftBatchSet[index] ? stockDraftBatch[index] : row.getLong("Batch");
        boolean enabled = !row.contains("Enabled") || row.getBoolean("Enabled");
        stockRequestLimits = PatternBufferStockPull.writeRow(stockRequestLimits, fluid, slot,
                enabled, amount, batch, true);
        stockDraftAmountSet[index] = false;
        stockDraftBatchSet[index] = false;
        markDirty();
    }

    private int stockDraftIndex(boolean fluid, int slot) {
        int items = stockItemHandler.getInventory().length;
        if (slot < 0 || slot >= items) {
            return -1;
        }
        int index = fluid ? items + slot : slot;
        return index >= 0 && index < stockDraftAmount.length ? index : -1;
    }

    private static long parseStockDraft(String text) {
        if (text == null) {
            return 0L;
        }
        String trimmed = text.trim();
        if (trimmed.isEmpty()) {
            return 0L;
        }
        try {
            long value = Long.parseLong(trimmed);
            return value < 0L ? -1L : value;
        } catch (NumberFormatException ignored) {
            return -1L;
        }
    }

    private static final class StockRequestGridNodeHolder extends GridNodeHolder {

        private StockRequestGridNodeHolder(RecipeTypePatternBufferPartMachine machine) {
            super(machine);
        }

        @Override
        protected SerializableManagedGridNode createManagedNode() {
            SerializableManagedGridNode node = super.createManagedNode();
            node.addService(ICraftingRequester.class, (RecipeTypePatternBufferPartMachine) this.machine);
            return node;
        }
    }
}
