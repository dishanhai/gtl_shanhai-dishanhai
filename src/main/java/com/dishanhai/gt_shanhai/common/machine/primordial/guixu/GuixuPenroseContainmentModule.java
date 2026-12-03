package com.dishanhai.gt_shanhai.common.machine.primordial.guixu;

// Author: dishanhai
import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialOmegaEngineModuleBase;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.TickableSubscription;
import com.gregtechceu.gtceu.api.machine.trait.NotifiableFluidTank;
import com.gregtechceu.gtceu.api.machine.trait.NotifiableItemStackHandler;
import com.gregtechceu.gtceu.api.pattern.MultiblockState;
import com.gregtechceu.gtceu.integration.ae2.slot.ExportOnlyAEItemList;
import com.lowdragmc.lowdraglib.side.fluid.FluidStack;
import com.mojang.logging.LogUtils;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.registries.ForgeRegistries;

import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;

/**
 * 山海：歸墟彭羅斯黑洞遏制場（被動模組，不跑配方）。
 *
 * <p>只認歸墟視界樞核作主機。每秒一次：收種子／坍縮器 → 扣時空流體 → 推進
 * {@link GuixuContainmentField}；坍縮時通知主機鎖定。增益由主機讀 {@link #field()} 算出。
 * 冗餘（不是主機選中的那一個）時狀態凍結。
 */
public class GuixuPenroseContainmentModule extends PrimordialOmegaEngineModuleBase {

    private static final Logger LOGGER = LogUtils.getLogger();
    static final ResourceLocation SEED = new ResourceLocation("gtladditions", "black_hole_seed");
    static final ResourceLocation HYPER_SEED = new ResourceLocation("dishanhai", "bhd_hyper_seed");
    static final ResourceLocation COLLAPSER = new ResourceLocation("dishanhai", "bhd_collapser");
    static final ResourceLocation SPACETIME = new ResourceLocation("gtceu", "spacetime");
    private static final String NBT_KEY = "ShanhaiContainment";
    private static boolean missingSpacetimeWarned;

    private final GuixuContainmentField field = new GuixuContainmentField();
    private long supplySampleTick = Long.MIN_VALUE;
    private boolean supplySatisfied;

    /** Null until the active field has made a recent, real drain attempt. */
    public Boolean recentSpacetimeSupply() {
        var level = getLevel();
        if (level == null || field.status() != GuixuContainmentField.Status.CONTAINED
                || supplySampleTick == Long.MIN_VALUE || level.getGameTime() - supplySampleTick > 20) return null;
        return supplySatisfied;
    }
    private TickableSubscription containmentSubs;

    public GuixuPenroseContainmentModule(IMachineBlockEntity holder, Object... args) {
        super(holder, args);
    }

    public GuixuContainmentField field() {
        return field;
    }

    @Override
    public boolean isValidHost(MetaMachine machine) {
        return machine instanceof GuixuVisionCoreMachine && super.isValidHost(machine);
    }

    /** 不跑配方：不需要每 5 tick 輪詢配方。 */
    @Override
    public boolean keepSubscribing() {
        return false;
    }

    /** 物質模塊槽與線程槽對本模組沒有意義。 */
    @Override
    protected boolean showsModuleAndThreadSlots() {
        return false;
    }

    private GuixuVisionCoreMachine guixuHost() {
        return getHost() instanceof GuixuVisionCoreMachine guixu && guixu.isFormed() ? guixu : null;
    }

    boolean supplyMatrixStartup() {
        if (!drainSpacetime(GuixuEventHorizonMatrix.spacetimeCost(field.requiredSpacetime()))) return false;
        field.tickSecond(true);
        markDirty();
        return true;
    }

    // ------------------------------------------------------------------ 生命週期

    @Override
    public void onStructureFormed() {
        super.onStructureFormed();
        if (!isRemote()) {
            containmentSubs = subscribeServerTick(containmentSubs, this::containmentTick);
        }
    }

    @Override
    public void onStructureInvalid() {
        if (!isRemote() && getMultiblockState().error != MultiblockState.UNLOAD_ERROR) failAnchoredMatrix();
        if (!isRemote() && field.forceCollapse() == GuixuContainmentField.Event.COLLAPSED) {
            // 鎖定那條不要求主機已成型
            GuixuVisionCoreMachine guixu = getHost() instanceof GuixuVisionCoreMachine g ? g : null;
            LOGGER.info("[SHANHAI-CONTAINMENT] 遏制场 @{} 失稳期间结构失效，视同坍缩", getPos());
            if (guixu != null) guixu.startContainmentLock();
            markDirty();
        }
        cancelContainment();
        super.onStructureInvalid();
    }

    @Override
    public void onMachineRemoved() {
        failAnchoredMatrix();
        super.onMachineRemoved();
    }

    private void failAnchoredMatrix() {
        if (getHost() instanceof GuixuVisionCoreMachine guixu && guixu.isMatrixSource(this)) guixu.failMatrix();
    }

    @Override
    public void onUnload() {
        cancelContainment();
        super.onUnload();
    }

    private void cancelContainment() {
        if (containmentSubs != null) {
            containmentSubs.unsubscribe();
            containmentSubs = null;
        }
    }

    private void containmentTick() {
        if (getOffsetTimer() % 20 != 0) return;
        GuixuVisionCoreMachine guixu = guixuHost();
        if (guixu == null || guixu.getEffectiveContainment() != this || guixu.isContainmentLocked()) return;
        boolean matrix = guixu.isMatrixSource(this);
        if (matrix && (guixu.getMultiblockState().hasError() || getMultiblockState().hasError())) return;
        consumeControlItem(guixu);
        matrix = guixu.isMatrixSource(this);
        GuixuContainmentField.Status status = field.status();
        if (matrix && status != GuixuContainmentField.Status.CONTAINED) {
            guixu.failMatrix();
            return;
        }
        if (status != GuixuContainmentField.Status.CONTAINED && status != GuixuContainmentField.Status.UNSTABLE) return;
        long need = field.requiredSpacetime();
        if (matrix) need = GuixuEventHorizonMatrix.spacetimeCost(need);
        boolean supplied = need > 0L && drainSpacetime(need);
        supplySampleTick = getLevel().getGameTime();
        supplySatisfied = supplied;
        GuixuContainmentField.Event event = field.tickSecond(supplied);
        if (event == GuixuContainmentField.Event.DESTABILIZED) {
            LOGGER.info("[SHANHAI-CONTAINMENT] 遏制场 @{} 失稳", getPos());
            if (matrix) guixu.failMatrix();
        } else if (event == GuixuContainmentField.Event.COLLAPSED) {
            LOGGER.info("[SHANHAI-CONTAINMENT] 遏制场 @{} 坍缩", getPos());
            guixu.startContainmentLock();
        }
        if (matrix) guixu.settleMatrix(this, supplied);
        markDirty();
    }

    // ------------------------------------------------------------------ 倉室：物品與時空流體

    /** 每次最多處理一個物品：種子開啟、坍縮器關閉；不適用的物品原樣留著。 */
    private void consumeControlItem(GuixuVisionCoreMachine guixu) {
        for (var part : getParts()) {
            if (!(part instanceof MetaMachine machine)) continue;
            for (var trait : machine.getTraits()) {
                if (!(trait instanceof NotifiableItemStackHandler handler) || handler.handlerIO != IO.IN) continue;
                for (int i = 0; i < handler.getSlots(); i++) {
                    ItemStack stack = handler.getStackInSlot(i);
                    if (stack.isEmpty()) continue;
                    ResourceLocation id = ForgeRegistries.ITEMS.getKey(stack.getItem());
                    boolean isSeed = SEED.equals(id) || HYPER_SEED.equals(id);
                    boolean isCollapser = COLLAPSER.equals(id);
                    // 先按物品 id 判斷這次投入會不會成立，不成立的物品原樣留著
                    if (isSeed ? field.status() != GuixuContainmentField.Status.CLOSED
                            : !isCollapser || !field.isOpen()) continue;
                    if (isCollapser && !guixu.matrixAllowsShutdown()) continue;
                    // AE 清單的槽位不在基類 storage 中，必須走覆寫的取出方法才能扣網路庫存。
                    ItemStack taken = handler instanceof ExportOnlyAEItemList
                            ? handler.extractItem(i, 1, false)
                            : handler.extractItemInternal(i, 1, false);
                    if (taken.isEmpty()) continue;
                    if (isCollapser) guixu.shutDownMatrix(this);
                    GuixuContainmentField.Event event = isSeed
                            ? field.open(HYPER_SEED.equals(id)) : field.shutDown();
                    LOGGER.info("[SHANHAI-CONTAINMENT] 遏制场 @{} {}（{}）", getPos(),
                            event == GuixuContainmentField.Event.OPENED ? "开启" : "主动关闭", id);
                    markDirty();
                    return;
                }
            }
        }
    }

    /** 先模擬加總所有輸入流體倉能扣的時空流體，夠才逐倉實扣；不夠就一滴不扣。 */
    private boolean drainSpacetime(long need) {
        Fluid spacetime = ForgeRegistries.FLUIDS.getValue(SPACETIME);
        if (spacetime == null || spacetime == Fluids.EMPTY) {
            if (!missingSpacetimeWarned) {
                missingSpacetimeWarned = true;
                LOGGER.warn("[SHANHAI-CONTAINMENT] 找不到流体 {}，视为时空流体不足", SPACETIME);
            }
            return false;
        }
        List<NotifiableFluidTank> tanks = new ArrayList<>();
        long available = 0L;
        for (var part : getParts()) {
            if (!(part instanceof MetaMachine machine)) continue;
            for (var trait : machine.getTraits()) {
                if (!(trait instanceof NotifiableFluidTank tank) || tank.handlerIO != IO.IN) continue;
                tanks.add(tank);
                long amount = tank.drainInternal(FluidStack.create(spacetime, need), true).getAmount();
                available = available > Long.MAX_VALUE - amount ? Long.MAX_VALUE : available + amount;
            }
        }
        if (available < need) return false;
        long remaining = need;
        for (NotifiableFluidTank tank : tanks) {
            if (remaining <= 0L) break;
            // 內部路徑：會真正扣 ME 輸入倉的 AE 庫存（直接寫回儲罐不會）
            FluidStack drained = tank.drainInternal(FluidStack.create(spacetime, remaining), false);
            remaining -= drained.getAmount();
        }
        // 兩個 ME 倉接同一 AE 網路時模擬會重複計算；實扣不足就判為未供給（已扣的不退）
        if (remaining > 0L) {
            LOGGER.warn("[SHANHAI-CONTAINMENT] 遏制场 @{} 时空流体实扣不足：需 {}，缺 {}", getPos(), need, remaining);
            return false;
        }
        return true;
    }

    // ------------------------------------------------------------------ 存檔

    @Override
    public void saveCustomPersistedData(CompoundTag tag, boolean forSyncing) {
        super.saveCustomPersistedData(tag, forSyncing);
        if (forSyncing) return;
        CompoundTag data = new CompoundTag();
        data.putInt("Status", field.status().ordinal());
        data.putFloat("Stability", field.stability());
        data.putLong("CostModifier", field.costModifier());
        data.putInt("Catalysis", field.catalysisCounter());
        tag.put(NBT_KEY, data);
    }

    @Override
    public void loadCustomPersistedData(CompoundTag tag) {
        super.loadCustomPersistedData(tag);
        if (!tag.contains(NBT_KEY)) return;
        CompoundTag data = tag.getCompound(NBT_KEY);
        field.restore(data.getInt("Status"), data.getFloat("Stability"),
                data.getLong("CostModifier"), data.getInt("Catalysis"));
    }

    // ------------------------------------------------------------------ 顯示

    @Override
    public void addDisplayText(List<Component> textList) {
        if (!isFormed()) {
            textList.add(Component.translatable("gtceu.multiblock.invalid_structure").withStyle(ChatFormatting.RED));
        } else {
            addHostStatusDisplay(textList);
            GuixuVisionCoreMachine guixu = guixuHost();
            if (guixu == null) {
                textList.add(Component.literal("需安装在归墟视界枢核的模组位").withStyle(ChatFormatting.RED));
            } else if (guixu.getEffectiveContainment() != this) {
                textList.add(Component.literal("冗余（本机已有生效的遏制场）").withStyle(ChatFormatting.GRAY));
            } else {
                for (String line : GuixuContainmentText.moduleLines(field, guixu.getContainmentLockSeconds())) {
                    textList.add(Component.literal(line).withStyle(ChatFormatting.LIGHT_PURPLE));
                }
                guixu.addMatrixStatus(textList);
            }
        }
        textList.add(Component.translatable("gt_shanhai.machine.guixu_penrose_containment_field.name")
                .withStyle(ChatFormatting.GOLD));
    }
}
