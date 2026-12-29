package com.dishanhai.gt_shanhai.common.machine.millennium;

import com.gregtechceu.gtceu.api.capability.recipe.EURecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.FluidRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.gui.fancy.FancyMachineUIWidget;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiPart;
import com.gregtechceu.gtceu.api.machine.trait.NotifiableFluidTank;
import com.gregtechceu.gtceu.api.machine.trait.NotifiableItemStackHandler;
import com.gregtechceu.gtceu.api.machine.trait.RecipeLogic;
import com.gregtechceu.gtceu.api.pattern.MultiblockState;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.RecipeHelper;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.api.recipe.ingredient.SizedIngredient;
import com.gregtechceu.gtceu.common.machine.multiblock.part.DualHatchPartMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.EnergyHatchPartMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.FluidHatchPartMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.ItemBusPartMachine;
import com.gregtechceu.gtceu.integration.ae2.machine.feature.IGridConnectedMachine;
import com.lowdragmc.lowdraglib.gui.widget.Widget;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.gtlcore.gtlcore.api.machine.trait.IRecipeStatus;
import org.gtlcore.gtlcore.api.recipe.ingredient.LongIngredient;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Bound to one native machine menu. Research requests identify an operation, never a machine,
 * player, price, inventory or resulting state.
 */
public final class MillenniumTelemetry extends Widget {
    public record Snapshot(long tick, boolean formed, boolean enabled, String phase, int mode, boolean canControl,
                           @Nullable Job job, List<Job> recipes, long available, long capacity, long maxVoltage,
                           @Nullable Component reason, @Nullable BlockPos failedPos, boolean unloaded,
                           List<Port> ports, boolean detailed, boolean complete, Research research, CompoundTag mining) {
        public Snapshot(long tick, boolean formed, boolean enabled, String phase, int mode, boolean canControl,
                        @Nullable Job job, List<Job> recipes, long available, long capacity, long maxVoltage,
                        @Nullable Component reason, @Nullable BlockPos failedPos, boolean unloaded,
                        List<Port> ports, boolean detailed, boolean complete, Research research) {
            this(tick, formed, enabled, phase, mode, canControl, job, recipes, available, capacity, maxVoltage,
                    reason, failedPos, unloaded, ports, detailed, complete, research, new CompoundTag());
        }

        public Snapshot(long tick, boolean formed, boolean enabled, String phase, int mode, boolean canControl,
                        @Nullable Job job, List<Job> recipes, long available, long capacity, long maxVoltage,
                        @Nullable Component reason, @Nullable BlockPos failedPos, boolean unloaded,
                        List<Port> ports, boolean detailed, boolean complete) {
            this(tick, formed, enabled, phase, mode, canControl, job, recipes, available, capacity, maxVoltage,
                    reason, failedPos, unloaded, ports, detailed, complete,
                    new Research(MillenniumTech.empty(), MillenniumTech.empty(), "read", 0, ""));
        }

        public long ratedCwu() {
            var fuel = job == null || job.mode != 0 ? null : MillenniumFuel.find(job.id);
            return fuel == null ? research.active.cwu((job == null ? mode : job.mode) == 1)
                    : fuel.cwu(research.active.cwu(false));
        }
    }
    public record Research(MillenniumTech current, MillenniumTech active, String access, int request, String result,
                           MillenniumWork work) {
        public Research(MillenniumTech current, MillenniumTech active, String access, int request, String result) {
            this(current, active, access, request, result,
                    MillenniumWork.idle(MillenniumWork.gradeFor(Integer.bitCount(current.mask())), current.profile()));
        }
    }
    public record Job(ResourceLocation id, int mode, int progress, int duration, long eut,
                      List<Flow> inputs, List<Flow> outputs) {
        public boolean computing() { return mode == 0 && MillenniumProduction.computation(id); }
        public boolean wireless() {
            var fuel = MillenniumFuel.find(id);
            return mode == 0 && eut == 0 && fuel != null && fuel.wireless() && !fuel.strategy(duration).isEmpty();
        }
        public java.math.BigInteger rate() {
            if (!wireless()) return java.math.BigInteger.valueOf(eut);
            var fuel = MillenniumFuel.find(id);
            return fuel.rate(fuel.strategy(duration));
        }
    }
    /** Amounts are per batch. Available is observed input stock, not a verdict on admitting another batch. */
    public record Flow(String kind, ResourceLocation id, long amount, long available) {}
    public record Port(BlockPos pos, ResourceLocation id, Direction facing, int tier, List<String> roles,
                       boolean accessible, List<Slot> slots, long stored, long capacity, long voltage, long amperage) {}
    public record Slot(String kind, boolean output, int index, @Nullable ResourceLocation id, long amount, long capacity,
                       @Nullable ResourceLocation locked) {
        public Slot(String kind, boolean output, int index, @Nullable ResourceLocation id, long amount, long capacity) {
            this(kind, output, index, id, amount, capacity, null);
        }
    }

    private static final int SUBSCRIPTION = 80, DATA = 81, RESEARCH = 82, MAX_PORTS = 8, MAX_SLOTS = 128, MAX_RECIPES = 128;
    private static final int BUILD_REQUEST = 83, BUILD_DATA = 84;
    private static final int MINING_REQUEST = 85;
    private int miningIssued, miningAnswered;
    private String miningResult = "";
    private final MillenniumControllerMachine machine;
    private final MillenniumBuildOrders build;
    private int buildIssued;
    private MillenniumOrderFrame buildReply;
    private int depth, fence;
    private long nextSample;
    private Snapshot received;
    private int receivedFence;
    private int issued, answered;
    private String result = "";
    private String awaiting = "";
    private long orderId;

    MillenniumTelemetry(MillenniumControllerMachine machine) {
        super(0, 0, 0, 0);
        this.machine = machine;
        build = new MillenniumBuildOrders(machine, reply -> writeUpdateInfo(BUILD_DATA, out -> {
            out.writeInt(fence);
            reply.write(out);
        }));
        setVisible(false);
    }

    public @Nullable Snapshot received() { return received; }
    public int receivedFence() { return receivedFence; }
    public @Nullable MillenniumOrderFrame buildReply() { return buildReply; }

    public boolean requestBuild(int action, int stage, @Nullable UUID plan) {
        if (depth == 0 || !validBuild(action, stage, plan)) return false;
        int number = ++buildIssued;
        writeClientAction(BUILD_REQUEST, out -> {
            out.writeInt(fence).writeInt(number).writeByte(action).writeByte(stage);
            if (plan != null) out.writeUUID(plan);
        });
        return true;
    }

    static boolean validBuild(int action, int stage, @Nullable UUID plan) {
        return stage >= 2 && (action == MillenniumBuildOrders.CREATIVE ? stage <= 6 : stage <= 4)
                && action >= MillenniumBuildOrders.PREVIEW && action <= MillenniumBuildOrders.CREATIVE
                && (action == MillenniumBuildOrders.SUBMIT) == (plan != null);
    }

    public int subscribe(boolean open, boolean details) {
        depth = !open ? 0 : details ? 2 : 1;
        if (!open) received = null;
        buildReply = null;
        fence++;
        writeClientAction(SUBSCRIPTION, buf -> buf.writeByte(depth).writeInt(fence));
        return fence;
    }

    record Request(int fence, int number, long revision, String action, String target) {
        boolean valid() {
            return fence > 0 && number > 0 && revision >= 0 && switch (action) {
                case "research", "pause", "resume" -> MillenniumTech.node(target) != null;
                case "tune" -> MillenniumTech.validProfile(target);
                case "bind" -> target.isEmpty();
                default -> false;
            };
        }

        void write(FriendlyByteBuf out) {
            out.writeByte(MillenniumTech.RULES_VERSION).writeInt(fence).writeInt(number).writeLong(revision);
            out.writeUtf(action, 8);
            out.writeUtf(target, 3);
        }

        static @Nullable Request read(FriendlyByteBuf in) {
            // Both identifiers are short ASCII strings with a closed vocabulary.
            if (in.readableBytes() < 23 || in.readableBytes() > 29
                    || in.readUnsignedByte() != MillenniumTech.RULES_VERSION) return null;
            try {
                var request = new Request(in.readInt(), in.readInt(), in.readLong(), in.readUtf(8), in.readUtf(3));
                return !in.isReadable() && request.valid() ? request : null;
            } catch (RuntimeException malformed) {
                return null;
            }
        }
    }

    public int submit(String action, String target, long revision) {
        var request = new Request(fence, issued + 1, revision, action, target);
        if (depth == 0 || !request.valid()) return 0;
        issued = request.number;
        writeClientAction(RESEARCH, request::write);
        return issued;
    }

    record MiningRequest(int fence, int number, long revision, String action, int value) {
        boolean valid() {
            return fence > 0 && number > 0 && revision >= 0 && MillenniumMining.valid(action, value);
        }

        void write(FriendlyByteBuf out) {
            out.writeInt(fence).writeInt(number).writeLong(revision);
            out.writeUtf(action, 12);
            out.writeInt(value);
        }

        static @Nullable MiningRequest read(FriendlyByteBuf in) {
            if (in.readableBytes() < 22 || in.readableBytes() > 33) return null;
            try {
                var request = new MiningRequest(in.readInt(), in.readInt(), in.readLong(), in.readUtf(12), in.readInt());
                return !in.isReadable() && request.valid() ? request : null;
            } catch (RuntimeException malformed) {
                return null;
            }
        }
    }

    public int submitMining(String action, int value, long revision) {
        var request = new MiningRequest(fence, miningIssued + 1, revision, action, value);
        if (depth == 0 || !request.valid()) return 0;
        miningIssued = request.number;
        writeClientAction(MINING_REQUEST, request::write);
        return miningIssued;
    }

    private boolean bound(ServerPlayer player) {
        var gui = getGui();
        var level = player.serverLevel();
        BlockPos pos = machine.getPos();
        return gui.holder == machine && gui.entityPlayer == player && gui.getModularUIContainer() == player.containerMenu
                && player.isAlive() && player.level() == machine.getLevel() && !machine.isInValid()
                && player.distanceToSqr(Vec3.atCenterOf(pos)) <= 64 && level.hasChunkAt(pos)
                && level.getBlockEntity(pos) == machine.getHolder() && MetaMachine.getMachine(level, pos) == machine
                && level.mayInteract(player, pos);
    }

    @Override
    public void handleClientAction(int id, FriendlyByteBuf buf) {
        if (!(getGui().entityPlayer instanceof ServerPlayer player)) return;
        if (id == MINING_REQUEST) {
            var request = MiningRequest.read(buf);
            if (depth == 0 || request == null || request.fence != fence || request.number <= miningAnswered || !bound(player)) return;
            miningAnswered = request.number;
            miningResult = machine.mining().command(player, request.action, request.value, request.revision);
            nextSample = 0;
            return;
        }
        if (id == BUILD_REQUEST) {
            int length = buf.readableBytes();
            if (depth == 0 || length != 10 && length != 26 || !bound(player)) return;
            int expected = buf.readInt(), number = buf.readInt();
            int action = buf.readUnsignedByte(), stage = buf.readUnsignedByte();
            var plan = length == 26 ? buf.readUUID() : null;
            if (expected == fence && validBuild(action, stage, plan) && build.accept(number))
                build.handle(player, () -> depth != 0 && fence == expected && bound(player), action, stage, plan);
            return;
        }
        if (id == RESEARCH) {
            var request = Request.read(buf);
            if (depth == 0 || request == null || request.fence != fence || request.number <= answered || !bound(player)) return;
            var archive = machine.archive();
            answered = request.number;
            result = MillenniumCreativeBuild.active(machine) && ("research".equals(request.action) || "resume".equals(request.action)) ? "busy"
                    : !machine.canResearch() && ("research".equals(request.action) || "resume".equals(request.action))
                    ? "offline" : archive.apply(player.getUUID(), archive.access(player, machine), request.action,
                    request.target, request.revision);
            awaiting = "accepted".equals(result) ? request.target : "";
            orderId = archive.work().id();
            if ("success".equals(result) || "accepted".equals(result) || "paused".equals(result)) {
                // Claiming a legacy controller can unblock wireless generation without any inventory change.
                if ("bind".equals(request.action)) machine.getRecipeLogic().updateTickSubscription();
                else machine.researchChanged();
            }
            nextSample = 0;
            return;
        }
        if (id != SUBSCRIPTION || buf.readableBytes() != 5) return;
        int requested = buf.readUnsignedByte();
        int sequence = buf.readInt();
        if (requested > 2 || sequence <= fence || requested != 0 && !bound(player)) return;
        build.reset(player);
        depth = requested;
        fence = sequence;
        nextSample = 0;
    }

    @Override
    public void detectAndSendChanges() {
        if (depth == 0 || !(getGui().entityPlayer instanceof ServerPlayer player)) return;
        long tick = player.level().getGameTime();
        if (tick < nextSample) return;
        nextSample = tick + (machine.archive().work().running() ? 2 : depth == 2 ? 10 : 5);
        if (!bound(player)) {
            writeUpdateInfo(DATA, out -> out.writeInt(fence).writeBoolean(false));
            return;
        }
        if (!awaiting.isEmpty()) {
            var ledger = machine.archive();
            if (ledger.current().has(awaiting)) result = "success";
            else if (ledger.work().id() != orderId) result = "stale";
            else if (ledger.work().state().equals("paused")) result = "paused";
            if (!"accepted".equals(result)) awaiting = "";
        }
        Snapshot state = new Sample(player, depth == 2).capture(tick);
        writeUpdateInfo(DATA, out -> {
            out.writeInt(fence).writeBoolean(true);
            write(out, state);
        });
    }

    @Override
    public void readUpdateInfo(int id, FriendlyByteBuf buf) {
        if (id == BUILD_DATA) {
            if (buf.readInt() == fence && depth != 0) buildReply = MillenniumOrderFrame.read(buf);
            return;
        }
        if (id != DATA) return;
        int sequence = buf.readInt();
        if (sequence != fence || depth == 0) return;
        received = buf.readBoolean() ? read(buf) : null;
        receivedFence = sequence;
    }

    static String phase(boolean formed, boolean enabled, RecipeLogic.Status status) {
        if (!formed) return "unformed";
        if (enabled == (status == RecipeLogic.Status.SUSPEND)) return "pending";
        return switch (status) {
            case WORKING -> "working";
            case WAITING -> "waiting";
            case SUSPEND -> "suspended";
            default -> "idle";
        };
    }

    private @Nullable Component reason(RecipeLogic logic) {
        var status = machine.planDiagnostic();
        var plan = status == null ? null : Component.translatable("gt_shanhai.production.reason." + status);
        var reasons = new LinkedHashSet<Component>();
        if (plan != null) reasons.add(plan);
        reasons.addAll(logic.getFancyTooltip());
        if (logic instanceof IRecipeStatus statuses) {
            var working = statuses.getWorkingStatus();
            var recipe = statuses.getRecipeStatus();
            if (working != null && !working.isSuccess() && working.reason() != null) reasons.add(working.reason());
            if (recipe != null && !recipe.isSuccess() && recipe.reason() != null) reasons.add(recipe.reason());
        }
        if (reasons.isEmpty()) return null;
        var result = Component.empty();
        for (var message : reasons) {
            if (!result.getSiblings().isEmpty()) result.append(" · ");
            result.append(message.plainCopy());
        }
        // Do not forward large rich-text/hover payloads sent by unrelated integrations.
        return Component.Serializer.toJson(result).length() <= 1024 ? result : plan;
    }

    /** One bounded, server-thread observation; no simulated recipes, extraction, network queries or pattern scans. */
    private final class Sample {
        private final ServerPlayer player;
        private final boolean detailed;
        private final boolean canControl;
        private final Map<ResourceLocation, Long> items = new HashMap<>(), fluids = new HashMap<>();
        private boolean complete = true;
        private boolean knownItems, knownFluids;

        private Sample(ServerPlayer player, boolean detailed) {
            this.player = player;
            this.detailed = detailed;
            canControl = player.mayBuild() && !player.isSpectator();
            knownItems = knownFluids = machine.isFormed() && canControl;
        }

        private Snapshot capture(long tick) {
            boolean formed = machine.isFormed(), enabled = machine.isShowEnabled();
            var state = machine.getMultiblockState();
            var logic = machine.getRecipeLogic();
            boolean unloaded = state.error == MultiblockState.UNLOAD_ERROR;
            var ports = formed ? ports() : List.<Port>of();
            var recipe = logic.getLastRecipe();
            // LastRecipe by itself can be GT's lookup cache. Duration distinguishes the already paid batch.
            Job current = recipe != null && logic.getDuration() > 0
                    ? job(recipe, logic.getProgress(), logic.getDuration()) : null;
            List<Job> catalog = new ArrayList<>();
            if (detailed) {
                for (var type : machine.getRecipeTypes()) {
                    var entries = player.server.getRecipeManager().getAllRecipesFor(type);
                    if (entries.size() > MAX_RECIPES) complete = false;
                    // Keep automatic recipes ahead of opt-in computation in the mode's default selection.
                    entries.stream().filter(r -> !MillenniumProduction.generator(r.id)
                                    || MillenniumFuel.standardRecipe(r) != null)
                            .sorted(Comparator
                                    .comparingInt((GTRecipe r) -> MillenniumFuel.displayOrder(r.id))
                                    .thenComparing(r -> MillenniumProduction.identify(type.registryName, r.id).isEmpty())
                                    .thenComparing(r -> r.id)).limit(MAX_RECIPES)
                            .map(machine::previewRecipe).forEach(r -> catalog.add(job(r, -1, r.duration)));
                }
            }
            return new Snapshot(tick, formed, enabled, phase(formed, enabled, logic.getStatus()),
                    machine.getActiveRecipeType(), canControl, current, List.copyOf(catalog),
                    formed ? machine.gtlcore$availableComputation() : -1,
                    formed ? machine.gtlcore$computationCapacity() : -1,
                    formed ? machine.getMaxVoltage() : -1, formed ? reason(logic) : null,
                    formed || unloaded ? null : machine.lastFailedPosition(), unloaded, ports, detailed, complete,
                    new Research(machine.archive().current(), machine.activeProductionTech(),
                            machine.archive().access(player, machine), answered, result, machine.researchView()),
                    machine.mining().view(player, miningAnswered, miningResult));
        }

        private List<Port> ports() {
            var list = new ArrayList<Port>();
            var level = player.serverLevel();
            var frame = getGui().mainGroup.widgets.stream().filter(FancyMachineUIWidget.class::isInstance)
                    .map(FancyMachineUIWidget.class::cast).filter(f -> f.getMainPage() == machine).findFirst().orElse(null);
            var positions = machine.getPartPositions();
            if (positions.length > MAX_PORTS) knownItems = knownFluids = complete = false;
            for (int i = 0; i < Math.min(MAX_PORTS, positions.length); i++) {
                var pos = positions[i];
                // Use GT's cached membership and the exact pages granted at menu creation, never world discovery.
                if (!level.hasChunkAt(pos) || !MillenniumStructure.port(MillenniumStructure.symbolAt(
                        machine.getPos(), machine.getFrontFacing(), pos))
                        || !(MetaMachine.getMachine(level, pos) instanceof IMultiPart part)) {
                    knownItems = knownFluids = complete = false;
                    continue;
                }
                var port = part.self();
                boolean accessible = canControl && frame != null && !port.isInValid()
                        && frame.getAllPages().stream().anyMatch(page -> page == port)
                        && player.distanceToSqr(Vec3.atCenterOf(pos)) <= 64 && level.mayInteract(player, pos);
                list.add(port(part, port, accessible));
            }
            return List.copyOf(list);
        }

        private Port port(IMultiPart part, MetaMachine port, boolean accessible) {
            var slots = new ArrayList<Slot>();
            var roles = new LinkedHashSet<String>();
            if (MillenniumComputation.TRANSMITTERS.contains(port.getDefinition().getBlock())) roles.add("transmitter");
            if (port instanceof MillenniumMinerHatch) roles.add("mining");
            for (var handler : part.getRecipeHandlers()) {
                var cap = handler.getCapability();
                var io = handler.getHandlerIO();
                if (io == IO.IN || io == IO.BOTH) {
                    if (cap == ItemRecipeCapability.CAP && !(port instanceof FluidHatchPartMachine)) roles.add("item_in");
                    if (cap == FluidRecipeCapability.CAP) roles.add("fluid_in");
                }
                if (io == IO.OUT || io == IO.BOTH) {
                    if (cap == ItemRecipeCapability.CAP) roles.add("item_out");
                    if (cap == FluidRecipeCapability.CAP) roles.add("fluid_out");
                    if (cap == EURecipeCapability.CAP) roles.add("energy_out");
                }
            }
            // Only the local material handlers shown by the corresponding native pages count as stock.
            // In particular never resolve a remote ME storage view, or count a programming circuit as stock.
            boolean local = accessible && !(port instanceof IGridConnectedMachine);
            if (local && port instanceof ItemBusPartMachine bus) {
                readItems(bus.getInventory(), slots, roles);
            } else if (roles.contains("item_in")) {
                knownItems = complete = false;
            } else if (roles.contains("item_out")) complete = false;
            NotifiableFluidTank tank = port instanceof DualHatchPartMachine dual ? dual.tank
                    : port instanceof FluidHatchPartMachine hatch ? hatch.tank : null;
            if (local && tank != null) readFluids(tank, slots, roles);
            else if (roles.contains("fluid_in")) knownFluids = complete = false;
            else if (roles.contains("fluid_out")) complete = false;
            var energy = accessible && port instanceof EnergyHatchPartMachine hatch ? hatch.energyContainer : null;
            if (energy != null && energy.getHandlerIO() == IO.OUT) roles.add("energy_out");
            if (roles.isEmpty()) roles.add("other");
            var def = port.getDefinition();
            return new Port(port.getPos(), def.getId(), port.getFrontFacing(), def.getTier(), List.copyOf(roles),
                    accessible && roles.stream().anyMatch(r -> r.startsWith("item_") || r.startsWith("fluid_")),
                    List.copyOf(slots), energy == null ? -1 : energy.getEnergyStored(),
                    energy == null ? -1 : energy.getEnergyCapacity(), energy == null ? -1 : energy.getOutputVoltage(),
                    energy == null ? -1 : energy.getOutputAmperage());
        }

        private void readItems(NotifiableItemStackHandler inventory, List<Slot> slots, LinkedHashSet<String> roles) {
            boolean output = inventory.getHandlerIO() == IO.OUT;
            if (inventory.getHandlerIO() != IO.IN && !output) {
                knownItems = complete = false;
                return;
            }
            roles.add(output ? "item_out" : "item_in");
            int count = inventory.getSlots();
            if (count > MAX_SLOTS) knownItems = complete = false;
            for (int i = 0; i < Math.min(MAX_SLOTS, count); i++) {
                var stack = inventory.getStackInSlot(i);
                var id = stack.isEmpty() ? null : BuiltInRegistries.ITEM.getKey(stack.getItem());
                long amount = stack.isEmpty() ? 0 : stack.getCount();
                if (!output && id != null) items.merge(id, amount, Long::sum);
                if (detailed) slots.add(new Slot("item", output, i, id, amount, stack.isEmpty()
                        ? inventory.getSlotLimit(i) : Math.min(stack.getMaxStackSize(), inventory.getSlotLimit(i))));
            }
        }

        private void readFluids(NotifiableFluidTank tank, List<Slot> slots, LinkedHashSet<String> roles) {
            boolean output = tank.getHandlerIO() == IO.OUT;
            if (tank.getHandlerIO() != IO.IN && !output) {
                knownFluids = complete = false;
                return;
            }
            roles.add(output ? "fluid_out" : "fluid_in");
            int count = tank.getTanks();
            int limit = MAX_SLOTS - slots.size();
            if (count > limit) knownFluids = complete = false;
            for (int i = 0; i < Math.min(limit, count); i++) {
                var stack = tank.getFluidInTank(i);
                var id = stack.isEmpty() ? null : BuiltInRegistries.FLUID.getKey(stack.getFluid());
                long amount = stack.isEmpty() ? 0 : stack.getAmount();
                if (!output && id != null) fluids.merge(id, amount, Long::sum);
                if (detailed) {
                    var lock = tank.isLocked() ? tank.getLockedFluid().getFluid() : null;
                    slots.add(new Slot("fluid", output, i, id, amount, tank.getTankCapacity(i),
                            lock == null || lock.isEmpty() ? null : BuiltInRegistries.FLUID.getKey(lock.getFluid())));
                }
            }
        }

        private Job job(GTRecipe recipe, int progress, int duration) {
            var inputs = new ArrayList<Flow>();
            var outputs = new ArrayList<Flow>();
            flows(recipe.getInputContents(ItemRecipeCapability.CAP), false, false, inputs);
            flows(recipe.getInputContents(FluidRecipeCapability.CAP), true, false, inputs);
            flows(recipe.getOutputContents(ItemRecipeCapability.CAP), false, true, outputs);
            flows(recipe.getOutputContents(FluidRecipeCapability.CAP), true, true, outputs);
            return new Job(recipe.id, Arrays.asList(machine.getRecipeTypes()).indexOf(recipe.recipeType),
                    progress, duration, RecipeHelper.getOutputEUt(recipe), List.copyOf(inputs), List.copyOf(outputs));
        }

        private void flows(List<Content> contents, boolean fluid, boolean output, List<Flow> target) {
            if (contents == null) return;
            for (var entry : contents) {
                // A tag with alternatives, a catalyst, or a chance result is not a guaranteed, single-ID quantity.
                if (target.size() >= 8 || entry.chance <= 0 || entry.chance != entry.maxChance) {
                    complete = false;
                    continue;
                }
                var content = entry.getContent();
                if (fluid) {
                    var ingredient = FluidRecipeCapability.CAP.of(content);
                    var stacks = ingredient.getStacks();
                    if (stacks.length != 1 || stacks[0].isEmpty() || stacks[0].hasTag()) {
                        complete = false;
                        continue;
                    }
                    var id = BuiltInRegistries.FLUID.getKey(stacks[0].getFluid());
                    target.add(new Flow("fluid", id, ingredient.getAmount(),
                            !output && knownFluids ? fluids.getOrDefault(id, 0L) : -1));
                } else {
                    var stacks = ItemRecipeCapability.CAP.of(content).getItems();
                    if (stacks.length != 1 || stacks[0].isEmpty() || stacks[0].hasTag()) {
                        complete = false;
                        continue;
                    }
                    var id = BuiltInRegistries.ITEM.getKey(stacks[0].getItem());
                    long amount = content instanceof LongIngredient wide ? wide.getActualAmount()
                            : content instanceof SizedIngredient sized ? sized.getAmount() : stacks[0].getCount();
                    target.add(new Flow("item", id, amount, !output && knownItems ? items.getOrDefault(id, 0L) : -1));
                }
            }
        }
    }

    // Numeric registry IDs are confined to this live session. No ItemStack/FluidStack or their NBT crosses the wire.
    private static void material(FriendlyByteBuf buf, String kind, @Nullable ResourceLocation id) {
        boolean fluid = "fluid".equals(kind);
        buf.writeBoolean(fluid);
        buf.writeVarInt(id == null ? 0 : 1 + (fluid
                ? BuiltInRegistries.FLUID.getId(BuiltInRegistries.FLUID.get(id))
                : BuiltInRegistries.ITEM.getId(BuiltInRegistries.ITEM.get(id))));
    }

    private static ResourceLocation material(FriendlyByteBuf buf, boolean fluid) {
        int index = buf.readVarInt() - 1;
        return index < 0 ? null : fluid
                ? BuiltInRegistries.FLUID.getKey(BuiltInRegistries.FLUID.byId(index))
                : BuiltInRegistries.ITEM.getKey(BuiltInRegistries.ITEM.byId(index));
    }

    static void write(FriendlyByteBuf b, Snapshot s) {
        b.writeLong(s.tick).writeBoolean(s.formed).writeBoolean(s.enabled);
        b.writeUtf(s.phase, 16);
        b.writeByte(s.mode).writeBoolean(s.canControl);
        b.writeNullable(s.job, MillenniumTelemetry::writeJob);
        b.writeCollection(s.recipes, MillenniumTelemetry::writeJob);
        b.writeLong(s.available).writeLong(s.capacity).writeLong(s.maxVoltage);
        b.writeNullable(s.reason, FriendlyByteBuf::writeComponent);
        b.writeNullable(s.failedPos, FriendlyByteBuf::writeBlockPos);
        b.writeBoolean(s.unloaded);
        b.writeCollection(s.ports, (buf, port) -> {
            buf.writeBlockPos(port.pos);
            buf.writeResourceLocation(port.id);
            buf.writeEnum(port.facing);
            buf.writeVarInt(port.tier);
            buf.writeCollection(port.roles, (out, role) -> out.writeUtf(role, 16));
            buf.writeBoolean(port.accessible);
            buf.writeCollection(port.slots, (out, slot) -> {
                material(out, slot.kind, slot.id);
                out.writeBoolean(slot.output).writeByte(slot.index);
                out.writeVarLong(slot.amount);
                out.writeVarLong(slot.capacity);
                out.writeNullable(slot.locked, FriendlyByteBuf::writeResourceLocation);
            });
            buf.writeLong(port.stored).writeLong(port.capacity).writeLong(port.voltage).writeLong(port.amperage);
        });
        b.writeBoolean(s.detailed).writeBoolean(s.complete);
        var state = s.research;
        state.current.write(b);
        boolean locked = !state.current.equals(state.active);
        b.writeBoolean(locked);
        if (locked) state.active.write(b);
        b.writeUtf(state.access, 8);
        b.writeVarInt(state.request);
        b.writeUtf(state.result, 8);
        state.work.write(b);
        b.writeNbt(s.mining);
    }

    private static void writeJob(FriendlyByteBuf b, Job job) {
        b.writeResourceLocation(job.id);
        b.writeByte(job.mode).writeInt(job.progress).writeInt(job.duration).writeLong(job.eut);
        b.writeCollection(job.inputs, MillenniumTelemetry::writeFlow);
        b.writeCollection(job.outputs, MillenniumTelemetry::writeFlow);
    }

    private static void writeFlow(FriendlyByteBuf b, Flow flow) {
        material(b, flow.kind, flow.id);
        b.writeVarLong(flow.amount);
        b.writeLong(flow.available);
    }

    static Snapshot read(FriendlyByteBuf b) {
        return new Snapshot(b.readLong(), b.readBoolean(), b.readBoolean(), b.readUtf(16), b.readByte(), b.readBoolean(),
                b.readNullable(MillenniumTelemetry::readJob), List.copyOf(b.readList(MillenniumTelemetry::readJob)),
                b.readLong(), b.readLong(), b.readLong(), b.readNullable(FriendlyByteBuf::readComponent),
                b.readNullable(FriendlyByteBuf::readBlockPos), b.readBoolean(), List.copyOf(b.readList(buf ->
                new Port(buf.readBlockPos(), buf.readResourceLocation(), buf.readEnum(Direction.class), buf.readVarInt(),
                        List.copyOf(buf.readList(in -> in.readUtf(16))), buf.readBoolean(), List.copyOf(buf.readList(in -> {
                            boolean fluid = in.readBoolean();
                            var id = material(in, fluid);
                            return new Slot(fluid ? "fluid" : "item", in.readBoolean(), in.readUnsignedByte(), id,
                                    in.readVarLong(), in.readVarLong(), in.readNullable(FriendlyByteBuf::readResourceLocation));
                        })), buf.readLong(), buf.readLong(), buf.readLong(), buf.readLong()))), b.readBoolean(), b.readBoolean(),
                readResearch(b), java.util.Objects.requireNonNull(b.readNbt()));
    }

    private static Research readResearch(FriendlyByteBuf b) {
        var current = MillenniumTech.read(b);
        var active = b.readBoolean() ? MillenniumTech.read(b) : current;
        return new Research(current, active, b.readUtf(8), b.readVarInt(), b.readUtf(8), MillenniumWork.read(b));
    }

    private static Job readJob(FriendlyByteBuf b) {
        return new Job(b.readResourceLocation(), b.readByte(), b.readInt(), b.readInt(), b.readLong(),
                List.copyOf(b.readList(MillenniumTelemetry::readFlow)), List.copyOf(b.readList(MillenniumTelemetry::readFlow)));
    }

    private static Flow readFlow(FriendlyByteBuf b) {
        boolean fluid = b.readBoolean();
        return new Flow(fluid ? "fluid" : "item", material(b, fluid), b.readVarLong(), b.readLong());
    }
}
