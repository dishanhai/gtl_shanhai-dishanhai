package com.dishanhai.gt_shanhai.common.machine.starlifter;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.api.recipe.DShanhaiRecipeTypes;
import com.dishanhai.gt_shanhai.client.culture.TerminalPersonality;
import com.dishanhai.gt_shanhai.client.gui.TooltipNumberDetails;
import com.dishanhai.gt_shanhai.client.gui.starlifter.EngineeringTooltip;
import com.dishanhai.gt_shanhai.client.loading.BrandLoading;
import com.dishanhai.gt_shanhai.client.personnel.PersonnelArchiveRoute;
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterTerminalPreview;
import com.dishanhai.gt_shanhai.common.engineering.EngineeringCatalog;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.StarLifterLight;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.StarLifterMotion;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.StarLifterVisual;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences;
import com.dishanhai.sh_better_ui.client.gui.tooltip.NumericValue;
import com.gregtechceu.gtceu.integration.jei.recipe.GTRecipeTypeCategory;
import com.lowdragmc.lowdraglib.LDLib;
import com.lowdragmc.lowdraglib.gui.modular.ModularUIGuiContainer;
import com.lowdragmc.lowdraglib.gui.widget.Widget;
import com.lowdragmc.lowdraglib.jei.JEIPlugin;
import com.lowdragmc.lowdraglib.side.fluid.FluidStack;
import mezz.jei.api.recipe.RecipeIngredientRole;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterTerminal.*;
import static com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterTerminalSounds.*;
import static com.dishanhai.gt_shanhai.common.machine.starlifter.StellarTerminalPresentation.*;
import static com.dishanhai.sh_better_ui.client.api.ShBetterUiApi.motion;

/** Client state tied to the native GT page. StellarWorkbench owns the visible controls. */
public final class StarLifterTerminalView extends Widget {
    private static final EngineeringCatalog.Product CONTROLLER =
            EngineeringCatalog.product(new ResourceLocation(GTDishanhaiMod.MOD_ID, "star_lifter"));
    private static final Component CONTROLLER_PLATE = EngineeringTooltip.plate(CONTROLLER);
    private static final Component SKIP = Component.translatable(EngineeringCatalog.TEXT + "boot.skip");
    private static final int SKIP_INSET = 9, SKIP_WIDTH = 76, SKIP_HEIGHT = 18;

    private final StarLifterControllerMachine machine;
    private final StarLifterTerminalSync sync;
    private final Frame frame;
    private final StarLifterBootLog bootLog = new StarLifterBootLog();
    private final StellarBrandBoot brandBoot = new StellarBrandBoot();
    private final TerminalPersonality personality = new TerminalPersonality();
    private final StellarOperatingHistory operatingHistory;
    private final StellarTerminalHistory telemetry = new StellarTerminalHistory();
    private final StellarResearchCanvas researchCanvas = new StellarResearchCanvas();
    private final StellarResearchWorkspace researchWorkspace;
    private final StellarPlasmaSpectrum.Selection plasma = new StellarPlasmaSpectrum.Selection();
    private final String controllerName;
    private BigInteger reserveAmount = BigInteger.ZERO, accessibleReserve = BigInteger.ZERO, energyPerJob = BigInteger.ZERO;
    private String exactReserve = "", exactAccessible = "", exactEnergyPerJob = "";
    private boolean observedLegacy, hasLegacy;
    private boolean observedStatus, previousFault, previousConnection;
    private boolean paused, independentTime;
    private double modelTick, modelOffset, modelRingTick;
    private double modelGameTick;
    private long modelStart = Long.MIN_VALUE;
    private long observationFrame;
    private boolean modelMoving;
    private long ringScanStart;
    private long bootCameraStart = -1;

    StarLifterTerminalView(StarLifterControllerMachine machine, StarLifterTerminalSync sync, Frame frame) {
        super(0, 0, 0, 0);
        this.machine = machine;
        controllerName = "controller:" + machine.getPos().asLong();
        this.sync = sync;
        this.frame = frame;
        operatingHistory = StellarOperatingHistory.of(machine);
        researchWorkspace = new StellarResearchWorkspace(sync, researchCanvas, this, this::openResearchReference);
        frame.attach(this);
        sync.onFeedback(response -> {
            if (StellarResearchOverlay.isActive(Minecraft.getInstance().screen)) {
                researchWorkspace.researchFeedback(response);
            } else if (response.successful() && response.command() == StarLifterTerminalSync.Command.EVOLUTION_UPGRADE) {
                TREE_UPGRADE.play();
            } else {
                (response.successful() ? SUCCESS : REJECT).play();
            }
        });
        setClientSideWidget();
    }

    static boolean reducedMotion() {
        return StarLifterMotion.current() == StarLifterMotion.REDUCED
                || !StarLifterVisual.TERMINAL_MOTION.enabled() || UiPreferences.configured().reducedMotion()
                || BrandLoading.reducedMotion();
    }

    private static Component operationState(CompoundTag status, StarLifterLifecycle.Stage stage) {
        return switch (stage) {
            case STANDBY, ACTIVE -> t("state." + status.getString("state"));
            case HIGH_LOAD -> t("state.high_load");
            case DEPLETED -> t("state.depleted");
            default -> t("lifecycle." + stage.name().toLowerCase(Locale.ROOT));
        };
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        sync.tickFeedback();
        var level = Minecraft.getInstance().level;
        if (!sync.ready() || level == null) return;
        var status = sync.group("status");
        var structure = sync.group("structure");
        var link = sync.group("link");
        var evolution = sync.group("evolution");
        var progress = sync.group("progress");
        operatingHistory.observe(level.getGameTime(), status, structure, link, evolution, progress,
                sync.group("evolutionResearch"));
        // A configured duration alone is not an observed zero-percent cycle.
        boolean measured = status.getBoolean("formed") && progress.getInt("total") > 0
                && (progress.getInt("current") > 0 || status.getBoolean("work") && "working".equals(status.getString("state")))
                && sync.lastServerPacket() > 0 && net.minecraft.Util.getMillis() - sync.lastServerPacket() < 5_000;
        telemetry.observe(level.getGameTime(), progress.getInt("current"), measured ? progress.getInt("total") : 0,
                measured && sync.recipe() != null ? StarLifterTerminalSync.displayedParallel(sync.group("recipe")) : 0);
        updateAmounts(evolution);
        observeStatus(status, structure, link.getString("state"));
        openPersonnelRoute(level.dimension().location());
        observeLegacy(evolution.getBoolean("legacy"));
    }

    private void updateAmounts(CompoundTag evolution) {
        String remaining = evolution.getString("remaining");
        if (!remaining.equals(exactReserve)) {
            exactReserve = remaining;
            if (!remaining.isEmpty()) reserveAmount = new BigInteger(remaining);
        }
        if (remaining.isEmpty()) {
            long amount = sync.group("reserve").getLong("remaining");
            if (reserveAmount.longValue() != amount || reserveAmount.bitLength() > 63) reserveAmount = BigInteger.valueOf(amount);
        }
        String accessible = evolution.getString("accessible");
        if (!accessible.equals(exactAccessible)) {
            exactAccessible = accessible;
            accessibleReserve = accessible.isEmpty() ? BigInteger.ZERO : new BigInteger(accessible);
        }
        String cost = evolution.getString("energyPerJob");
        if (!cost.equals(exactEnergyPerJob)) {
            exactEnergyPerJob = cost;
            energyPerJob = cost.isEmpty() ? BigInteger.ZERO : new BigInteger(cost);
        }
    }

    private void observeStatus(CompoundTag status, CompoundTag structure, String link) {
        boolean fault = structure.contains("pos") || structure.getBoolean("unloaded")
                || sync.group("reserve").getBoolean("depleted")
                || StarLifterVisualState.load(status).mode() == StarLifterVisualState.Mode.FAULT;
        boolean connected = "online".equals(link) || "working".equals(link);
        if (observedStatus && fault && !previousFault) REJECT.play();
        if (observedStatus && connected && !previousConnection) ENABLE.play();
        previousFault = fault;
        previousConnection = connected;
        observedStatus = true;
    }

    private void observeLegacy(boolean claimed) {
        if (observedLegacy && claimed && !hasLegacy) {
            var owner = getGui().getModularUIGui();
            // Keep a new receipt pending while JEI, an archive, or a native slot drag owns the input.
            if (Minecraft.getInstance().screen != owner || !frame.canHideInventory()
                    || TooltipNumberDetails.isActive(owner) || StellarResearchOverlay.isActive(owner)
                    || !openResearchWorkspace(true)) return;
        }
        observedLegacy = true;
        hasLegacy = claimed;
    }

    void researchObservedLegacy() {
        observedLegacy = hasLegacy = true;
    }

    ResearchArea researchDock() {
        var owner = getGui().getModularUIGui();
        var dock = StarLifterTerminalDisplay.researchDock(owner);
        if (dock != null) return dock;
        // A personnel route can open research before the workbench has drawn its first action bar.
        double x = owner.width * .5, y = owner.height * .5;
        return new ResearchArea(x - 1, y - 1, x + 1, y + 1);
    }

    void refreshEvolutionSubscription() {
        var screen = getGui().getModularUIGui();
        var workbench = StarLifterTerminalDisplay.workbench(screen);
        if (StellarResearchOverlay.isActive(screen)) sync.evolutionPage(1);
        else sync.evolutionPage(workbench != null && workbench.showsStellarNetwork() ? 4 : 0);
    }

    boolean openResearchWorkspace(boolean replay) {
        if (!frame.checkInventoryIdle()) return false;
        var screen = getGui().getModularUIGui();
        var controller = new StellarResearchOverlay.Controller(Minecraft.getInstance().level.dimension(), machine.getPos());
        if (!StellarResearchOverlay.open(screen, this, researchWorkspace, controller, replay)) return false;
        interruptEntrance();
        return true;
    }

    void openCertification(String id) {
        if (openResearchWorkspace(false)) researchWorkspace.openCertification(id);
    }

    void openResearchReference(String anchor) {
        if (!frame.checkInventoryIdle()) return;
        StellarEngineeringArchive.open(sync, CONTROLLER, operatingHistory, anchor, () -> {
            if (openResearchWorkspace(false)) researchWorkspace.resumeFromKnowledge();
        }, this::openOrientation);
    }

    void openEventLog() {
        if (!frame.checkInventoryIdle()) return;
        StellarEngineeringArchive.openRecords(sync, CONTROLLER, operatingHistory);
    }

    private void openPersonnelRoute(ResourceLocation dimension) {
        var target = PersonnelArchiveRoute.forTerminal(dimension, machine.getPos());
        if (target == null || !frame.checkInventoryIdle() || Minecraft.getInstance().screen != getGui().getModularUIGui()) {
            return;
        }
        if (target.getKind().equals("terminal")) {
            PersonnelArchiveRoute.consume(target);
        } else if (target.getKind().equals("archive")) {
            PersonnelArchiveRoute.consume(target);
            openEventLog();
        } else if (openResearchWorkspace(false)) {
            PersonnelArchiveRoute.consume(target);
            if (target.getKind().equals("training")) researchWorkspace.openOrientation();
            else if (target.getKind().equals("certification")) researchWorkspace.openCertification(target.getNode());
            else if (!target.getNode().isEmpty()) researchWorkspace.focusTrainingNode(target.getNode());
        }
    }

    void openOrientation() {
        if (openResearchWorkspace(false)) researchWorkspace.openOrientation();
    }

    boolean openReserveDetails() {
        var owner = getGui().getModularUIGui();
        if (!sync.ready() || Minecraft.getInstance().screen != owner || !frame.checkInventoryIdle()) return false;
        updateAmounts(sync.group("evolution"));
        var values = new ArrayList<NumericValue>(2);
        var unit = Component.translatable("gt_shanhai.tooltip.reserve_unit");
        if (!exactAccessible.isEmpty()) {
            values.add(NumericValue.measured(Component.translatable("gt_shanhai.tooltip.accessible"), accessibleReserve, unit));
        }
        if (!exactReserve.isEmpty()) {
            values.add(NumericValue.measured(Component.translatable("gt_shanhai.tooltip.reserve"), reserveAmount, unit));
        } else if (!sync.evolvedCapture() && sync.group("reserve").contains("remaining")) {
            values.add(NumericValue.measured(t("capture.reserve"), reserveAmount, t("capture.tick_unit")));
        }
        if (values.isEmpty()) return false;
        TooltipNumberDetails.open(owner, values);
        return true;
    }

    static boolean recipesAvailable() {
        return LDLib.isJeiLoaded() && JEIPlugin.jeiRuntime != null;
    }

    static void openRecipes() {
        if (!recipesAvailable() || !(Minecraft.getInstance().screen instanceof ModularUIGuiContainer owner)) return;
        StarLifterTerminalDisplay.openRecipeOverlay(owner, () -> {
            JEIPlugin.jeiRuntime.getRecipesGui().showTypes(List.of(
                    GTRecipeTypeCategory.TYPES.apply(DShanhaiRecipeTypes.STELLAR_DECONSTRUCTION),
                    GTRecipeTypeCategory.TYPES.apply(DShanhaiRecipeTypes.STELLAR_PLASMA_SPECTROSCOPY)));
            return Minecraft.getInstance().screen != owner;
        });
    }

    void openWorkbenchIngredient(ItemStack item, FluidStack fluid, boolean source) {
        if (!frame.checkInventoryIdle() || !recipesAvailable()) return;
        var owner = getGui().getModularUIGui();
        StarLifterTerminalDisplay.openRecipeOverlay(owner, () -> {
            var jei = JEIPlugin.jeiRuntime;
            var role = source ? RecipeIngredientRole.OUTPUT : RecipeIngredientRole.INPUT;
            if (item != null) {
                jei.getRecipesGui().show(jei.getJeiHelpers().getFocusFactory().createFocus(role,
                        mezz.jei.api.constants.VanillaTypes.ITEM_STACK, item));
            } else if (fluid != null) {
                var helper = jei.getJeiHelpers().getPlatformFluidHelper();
                showWorkbenchFluid(jei, helper, fluid, role);
            }
            return Minecraft.getInstance().screen != owner;
        });
    }

    private static <T> void showWorkbenchFluid(mezz.jei.api.runtime.IJeiRuntime jei, mezz.jei.api.helpers.IPlatformFluidHelper<T> helper,
                                                 FluidStack fluid, RecipeIngredientRole role) {
        jei.getRecipesGui().show(jei.getJeiHelpers().getFocusFactory().createFocus(role, helper.getFluidIngredientType(),
                helper.create(fluid.getFluid(), fluid.getAmount(), fluid.getTag())));
    }

    void focusCertification(StarLifterCamera observer, CompoundTag position, ResearchArea bounds) {
        var aspect = (float) (bounds.getWidth() / bounds.getHeight());
        observer.aim(observer.yaw(), observer.pitch(), 1.55f, faultPoint(position),
                aspect, StarLifterTerminalPreview.fitSpan(aspect, 0), motion().nowMs());
    }

    void drawCertificationPreview(GuiGraphics graphics, StarLifterCamera observer, ResearchArea bounds, int ring,
                                  CompoundTag position, int mouseX, int mouseY) {
        if (!sync.ready() || !StarLifterVisual.PREVIEW.enabled()) return;
        var aspect = (float) (bounds.getWidth() / bounds.getHeight());
        var view = observation(0, observer, ring, ring >= 0, 0, aspect, true);
        var fault = position == null ? null : faultPoint(position);
        float width = (float) bounds.getWidth(), height = (float) bounds.getHeight();
        StarLifterTerminalPreview.draw(graphics, (float) bounds.getLeft(), (float) bounds.getTop(), width, height,
                view, fault, (float) ((mouseX - bounds.getLeft()) / width), (float) ((mouseY - bounds.getTop()) / height),
                true, width, height, width, height);
    }

    StarLifterTerminalPreview.View workbenchObservation(float partial, StarLifterCamera observer, int selectedRing,
                                                        boolean stellarOnly, boolean isolated, float aspect) {
        return observation(partial, observer, selectedRing, isolated, stellarOnly ? 1 : 0, aspect, false);
    }

    private StarLifterTerminalPreview.View observation(float partial, StarLifterCamera observer, int observedRing,
                                                       boolean isolated, float stellar, float aspect, boolean certification) {
        long now = motion().nowMs();
        boolean reduced = reducedMotion();
        var status = sync.group("status");
        var visual = StarLifterVisualState.load(status);
        var level = Minecraft.getInstance().level;
        long start = sync.ready() ? status.getLong("start") : -1;
        var installed = level == null || start < 0 ? null : StarLifterWorld.findController(level, controllerName, start);
        if (installed != null) visual = installed.visual();
        double worldTick = level == null ? modelGameTick : level.getGameTime() + (double) partial;
        boolean animate = StarLifterVisual.PREVIEW_MOTION.enabled() && !paused && !reduced;
        if (level != null && (animate || observationFrame == 0)) modelGameTick = worldTick;
        if (animate && start >= 0 && level != null) {
            double clock = worldTick - start;
            if (independentTime) {
                if (observationFrame != 0 && modelMoving) modelTick += Math.min(100, now - observationFrame) * .02;
            } else {
                if (modelStart != Long.MIN_VALUE && (modelStart != start || !modelMoving)) modelOffset = modelTick - clock;
                modelTick = clock + modelOffset;
            }
            modelRingTick = independentTime ? modelTick
                    : installed == null ? visual.ringTicks(modelGameTick) : installed.ringTicks(modelGameTick);
            modelStart = start;
            modelMoving = true;
        } else {
            modelMoving = false;
        }
        observationFrame = now;
        float scan = certification || reduced || bootCameraStart < 0 || !frame.playingBoot() ? 1
                : Mth.clamp((now - bootCameraStart) / (float) StarLifterBootTimeline.DURATION, 0, 1);
        float fov = certification ? Minecraft.getInstance().options.fov().get() * Mth.DEG_TO_RAD : 0;
        return new StarLifterTerminalPreview.View(observer.yaw(), observer.pitch(), observer.zoom(), observer.panX(), observer.panY(),
                sync.ready() ? status.getFloat("heading") : StarLifterStructure.heading(machine.getFrontFacing()),
                modelTick, observedRing, isolated, stellar, 0, StarLifterMotion.current(),
                visual, modelRingTick, modelGameTick, StarLifterTerminalPreview.fitSpan(aspect, stellar),
                StarLifterLight.current().exposure, 1, scan, fov, observedRing < 0 ? 0 : 1,
                reduced || paused ? 1 : Mth.clamp((now - ringScanStart) / 820f, 0, 1),
                0, certification ? 1 : 0, installed, 1);
    }

    private Vec3 faultPoint(CompoundTag structure) {
        return Vec3.atCenterOf(BlockPos.of(structure.getLong("pos")))
                .subtract(StarLifterStructure.center(machine.getPos(), machine.getFrontFacing()))
                .scale(1.0 / StarLifterGeometry.DEFAULT_RADIUS);
    }

    static double frameTick(float partialTick) {
        var level = Minecraft.getInstance().level;
        return level == null ? 0 : level.getGameTime() + (double) partialTick;
    }

    boolean observationPaused() { return paused; }
    void toggleObservationPause() { paused = !paused; }
    boolean independentTime() { return independentTime; }
    void toggleObservationTime() {
        independentTime = !independentTime;
        modelMoving = false;
    }

    void restartRingScan() { ringScanStart = motion().nowMs(); }
    StellarPlasmaSpectrum.Selection plasmaSelection() { return plasma; }
    StarLifterTerminalSync workbenchSync() { return sync; }
    TerminalPersonality workbenchPersonality() { return personality; }
    Component workbenchDevice() { return CONTROLLER_PLATE; }
    BigInteger workbenchReserve() { return reserveAmount; }
    BigInteger workbenchAccessible() { return accessibleReserve; }
    BigInteger workbenchEnergy() { return energyPerJob; }
    Component workbenchLatestEvent() {
        var event = operatingHistory.latest();
        return event == null ? null : event.getText();
    }
    void workbenchProgressHistory(GuiGraphics graphics, int x, int y, int width, int height) {
        telemetry.draw(graphics, x, y, width, height, CYAN);
    }
    long workbenchPeakParallel() { return telemetry.peakParallel(); }
    boolean workbenchHasProgressSamples() { return telemetry.hasSamples(); }
    Vec3 workbenchFault(CompoundTag structure) { return faultPoint(structure); }
    boolean captureBlocked() {
        return sync.ready() && sync.group("status").getBoolean("formed") && sync.group("reserve").getBoolean("depleted");
    }

    Component workbenchRecipeName() {
        var active = sync.recipe();
        var harvestId = sync.group("evolution").getString("harvestId");
        if (StellarPlasmaSpectrum.isPlasma(ResourceLocation.tryParse(harvestId))) return StellarPlasmaSpectrum.name(harvestId);
        if (active != null && active.data.contains("channel")) {
            return Component.translatable(active.data.getString("channel"));
        }
        var recipe = sync.group("recipe");
        if (!recipe.contains("id")) return t("recipe.none");
        var id = ResourceLocation.tryParse(recipe.getString("id"));
        return Component.literal(id == null ? recipe.getString("id") : id.getPath().replace('_', ' '));
    }

    @javax.annotation.Nullable static Component joinWorkbenchReasons(List<Component> reasons) {
        if (reasons.isEmpty()) return null;
        var joined = Component.empty();
        for (var reason : reasons) {
            if (!joined.getSiblings().isEmpty()) joined.append("\n");
            joined.append(reason);
        }
        return joined;
    }

    List<Component> workbenchReasons() {
        var status = sync.group("status");
        if (!sync.ready() || !status.getBoolean("formed")) return List.of();
        var evolution = sync.group("evolution");
        var reasons = new ArrayList<Component>();
        if (StellarCaptureSupply.millenniumBlocked(evolution)) {
            reasons.add(Component.translatable("gt_shanhai.star_lifter.evolution.limit.millennium"));
        }
        if (captureBlocked()) reasons.add(StellarCaptureSupply.recoveryHint(sync.evolvedCapture()));
        if (evolution.getBoolean("missingEnergyHatch")) reasons.add(t("recipe.missing_energy_hatch"));
        if (evolution.getBoolean("missingFluidHatch")) reasons.add(t("recipe.missing_fluid_hatch"));
        if (evolution.getBoolean("missingItemBus")) reasons.add(t("recipe.missing_item_bus"));
        if (evolution.getBoolean("catalystMismatch")) reasons.add(t("recipe.catalyst_mismatch"));
        if (status.getBoolean("work")) {
            String blocker = status.getString("captureBlocker");
            boolean detailed = switch (blocker) {
                case "energy" -> evolution.getBoolean("missingEnergyHatch");
                case "input" -> evolution.getBoolean("missingFluidHatch") || evolution.getBoolean("missingItemBus");
                case "millennium" -> evolution.contains("millenniumRequired");
                default -> false;
            };
            var limit = detailed ? null : StellarCaptureSupply.currentLimitHint(blocker);
            if (limit != null && !reasons.contains(limit)) reasons.add(limit);
            if (reasons.isEmpty()) {
                var legacy = legacySettlementHint(status, evolution);
                if (legacy != null) reasons.add(legacy);
            }
        }
        if (reasons.isEmpty()) {
            var json = status.getString("reason");
            if (!json.isEmpty()) {
                var reason = Component.Serializer.fromJson(json);
                if (reason != null) reasons.add(reason);
            }
        }
        return reasons;
    }

    Component fullObservationStatus(double tick) {
        var status = sync.group("status");
        if (!sync.ready()) return t("sync");
        if (!status.getBoolean("formed")) {
            return t(sync.group("structure").getBoolean("unloaded") ? "diagnostic.unloaded" : "state.unformed");
        }
        var stage = StarLifterVisualState.load(status).stage(tick);
        if (stage == StarLifterLifecycle.Stage.EMERGENCY || stage == StarLifterLifecycle.Stage.OVERLOAD
                || stage == StarLifterLifecycle.Stage.SHUTDOWN) return operationState(status, stage);
        var evolution = sync.group("evolution");
        if (sync.evolvedCapture()) {
            if (captureBlocked()) return t("capture.network_short");
            if (!status.getBoolean("work")) return t("state.stopped");
            if (StellarCaptureSupply.millenniumBlocked(evolution) || !status.getString("captureBlocker").isEmpty()
                    || evolution.getBoolean("missingEnergyHatch")
                    || evolution.getBoolean("missingFluidHatch") || evolution.getBoolean("missingItemBus")
                    || evolution.getBoolean("catalystMismatch")
                    || !status.contains("captureBlocker") && awaitingSettlement(evolution)) {
                return t("state.waiting");
            }
            return operationState(status, stage);
        }
        return sync.group("reserve").getBoolean("depleted") ? t("state.depleted")
                : !status.getBoolean("work") ? t("state.stopped") : operationState(status, stage);
    }

    @javax.annotation.Nullable static Component legacySettlementHint(CompoundTag status, CompoundTag evolution) {
        // A current snapshot with an empty blocker is not a repeat of the previous failed settlement.
        if (status.contains("captureBlocker") || !awaitingSettlement(evolution)) return null;
        if (evolution.getLong("parallel") == 0) {
            switch (evolution.getString("limit")) {
                case "input", "output", "energy", "reserve", "sequence", "budget", "capacity", "millennium":
                    return t("recipe.last_settlement_limit", Component.translatable("gt_shanhai.star_lifter.evolution.limit."
                            + evolution.getString("limit")));
            }
        }
        return t("recipe.awaiting_settlement");
    }

    private static boolean awaitingSettlement(CompoundTag evolution) {
        int duration = evolution.getInt("harvestDuration");
        return duration > 0 && evolution.getInt("progress") >= duration;
    }

    void startBoot(long time, boolean full) {
        bootLog.start();
        bootCameraStart = full ? time : -1;
    }

    void cancelBootCamera() { bootCameraStart = -1; }

    private void interruptEntrance() {
        if (frame.skipEntrance()) cancelBootCamera();
    }

    /** Overlay the live workbench, sampling the model actually presented by its single observation pass. */
    void drawEntrance(GuiGraphics g, int mouseX, int mouseY, float partialTicks, float opening) {
        boolean full = frame.fullEntrance();
        if (opening >= 1 || !full && !frame.quickEntrance()) return;
        long now = motion().nowMs();
        int elapsed = frame.bootElapsed(now);
        if (elapsed < 0) return;
        float opacity = frame.bootOpacity(now);
        int x = (g.guiWidth() - (full ? WIDTH : 247)) / 2;
        int y = (g.guiHeight() - (full ? HEIGHT : 127)) / 2;
        try (var profile = StarLifterTerminalPreview.profile("BootLog")) {
            var preview = StarLifterTerminalPreview.workbenchView();
            bootLog.sample(sync, elapsed, StarLifterVisual.PREVIEW.enabled(), preview != null,
                    preview == null ? 0 : preview.ringTicks(), now, full);
            float fade = opacity * (1 - phase(opening, full ? .89f : .77f, 1));
            g.pose().pushPose();
            try {
                g.pose().translate(0, 0, 250);
                g.fill(0, 0, g.guiWidth(), g.guiHeight(), Math.round((full ? 180 : 96) * fade) << 24 | SPACE & 0xffffff);
                // BrandBoot owns the same corner button until the brand hands over to the workbench.
                if (frame.playingBoot() && (!full || opening >= .82f)) {
                    int left = g.guiWidth() - SKIP_INSET - SKIP_WIDTH;
                    boolean hovered = overBootSkip(mouseX, mouseY);
                    g.fill(left, SKIP_INSET, left + SKIP_WIDTH, SKIP_INSET + SKIP_HEIGHT, CHROME);
                    g.renderOutline(left, SKIP_INSET, SKIP_WIDTH, SKIP_HEIGHT, hovered ? CYAN : MUTED);
                    g.drawCenteredString(Minecraft.getInstance().font, SKIP, left + SKIP_WIDTH / 2, SKIP_INSET + 5, INK);
                }
                g.pose().translate(x, y, 0);
                if (full) {
                    bootLog.draw(g, x, y, fade, now);
                    bootLog.drawOrbit(g, 177, 94, 90, fade);
                    bootLog.drawResonance(g, 175, 94, 96, fade);
                    brandBoot.submit(5, 5, (float) elapsed / StarLifterBootTimeline.DURATION,
                            opacity, sync, this::interruptEntrance);
                }
                bootLog.drawSummary(g, full ? opacity * (1 - phase(opening, .976f, 1)) : opacity, !full, opening);
                g.flush();
            } finally {
                g.pose().popPose();
            }
        }
    }

    boolean overBootSkip(double x, double y) {
        int right = getGui().getModularUIGui().width - SKIP_INSET;
        return frame.playingBoot() && x >= right - SKIP_WIDTH && x < right
                && y >= SKIP_INSET && y < SKIP_INSET + SKIP_HEIGHT;
    }

    void scrollBoot(double x, double y, double delta) {
        if (frame.fullEntrance() && frame.playingBoot()) {
            var owner = getGui().getModularUIGui();
            bootLog.scroll(x - (owner.width - WIDTH) / 2, y - (owner.height - HEIGHT) / 2, delta, motion().nowMs());
        }
    }

    void closeMotion() {
        brandBoot.releaseBackground();
        researchWorkspace.dispose();
    }

    private static Component t(String key, Object... args) { return Component.translatable(TEXT + key, args); }
}
