package com.dishanhai.gt_shanhai.common.machine.asteria;

import com.dishanhai.gt_shanhai.api.recipe.DShanhaiRecipeTypes;
import com.dishanhai.gt_shanhai.common.machine.MachineEditAccess;
import com.dishanhai.gt_shanhai.common.recipe.AsteriaCollectionRecipes;
import com.gregtechceu.gtceu.api.capability.recipe.FluidRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.trait.RecipeLogic;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.RecipeHelper;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.api.recipe.ingredient.SizedIngredient;
import com.gregtechceu.gtceu.common.data.GTItems;
import com.gregtechceu.gtceu.common.item.IntCircuitBehaviour;
import com.lowdragmc.lowdraglib.gui.widget.Widget;
import io.netty.handler.codec.DecoderException;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.gtlcore.gtlcore.api.machine.ISuspendableMachine;
import org.gtlcore.gtlcore.api.machine.trait.IRecipeStatus;
import org.gtlcore.gtlcore.api.recipe.ingredient.LongIngredient;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/** One widget per open GT menu. No position, inventory or recipe contents are accepted from clients. */
public final class AsteriaTelemetry extends Widget {
    public record Snapshot(long tick, boolean formed, boolean enabled, boolean after, boolean canControl, String phase,
                           int mode, Direction front, long miningTicks, long maxVoltage, @Nullable Component reason,
                           @Nullable Job job, List<Job> recipes, List<Receipt> receipts, int request, boolean success,
                           int checked, int chunks, @Nullable BlockPos fault, boolean unloaded, Parallel parallel) {}
    public record Parallel(long delivered, long base, long available, long lanes, long cost) {
        public Parallel {
            if (delivered < 0 || base < 1 || available < 0 || lanes < 0 || cost < 0 || lanes == 0 && cost != 0)
                throw new DecoderException("Invalid ASTERIA parallel state");
        }
        public long capacity() { return AsteriaParallel.capacity(base, available); }
        public long next() { return AsteriaParallel.next(delivered); }
    }
    public record Job(ResourceLocation id, int mode, int progress, int duration, long eut,
                      List<Flow> inputs, List<Flow> outputs, boolean complete) {
        public Job(ResourceLocation id, int mode, int progress, int duration, long eut,
                   List<Flow> inputs, List<Flow> outputs) {
            this(id, mode, progress, duration, eut, inputs, outputs, true);
        }
    }
    public record Flow(String kind, ResourceLocation id, long amount, boolean consumed, int circuit) {
        public Flow(String kind, ResourceLocation id, long amount, boolean consumed) {
            this(kind, id, amount, consumed, -1);
        }
    }

    /** A receipt identifies a delivered batch, not the quantities predicted by a later version of its recipe. */
    public record Receipt(long tick, ResourceLocation id, int mode, int duration, long eut) {
        private boolean valid() {
            return tick >= 0 && id != null && id.toString().length() <= 256 && (mode == 0 || mode == 1)
                    && duration > 0 && eut >= 0;
        }

        static List<Receipt> load(@Nullable CompoundTag source) {
            if (source == null) return List.of();
            var rows = source.getList("Batches", Tag.TAG_COMPOUND);
            var receipts = new ArrayList<Receipt>();
            for (int i = 0; i < Math.min(rows.size(), HISTORY); i++) {
                var row = rows.getCompound(i);
                if (!row.contains("Tick", Tag.TAG_LONG) || !row.contains("Mode", Tag.TAG_BYTE)
                        || !row.contains("Duration", Tag.TAG_INT) || !row.contains("EUt", Tag.TAG_LONG)) continue;
                var id = row.getString("Recipe");
                if (id.length() > 256 || !id.contains(":")) continue;
                var receipt = new Receipt(row.getLong("Tick"), ResourceLocation.tryParse(id), row.getByte("Mode"),
                        row.getInt("Duration"), row.getLong("EUt"));
                if (receipt.valid()) receipts.add(receipt);
            }
            return List.copyOf(receipts);
        }

        private CompoundTag save() {
            var row = new CompoundTag();
            row.putLong("Tick", tick);
            row.putString("Recipe", id.toString());
            row.putByte("Mode", (byte) mode);
            row.putInt("Duration", duration);
            row.putLong("EUt", eut);
            return row;
        }

        CompoundTag prependTo(CompoundTag previous) {
            var rows = new ListTag();
            if (valid()) rows.add(save());
            for (Receipt old : load(previous)) {
                if (rows.size() >= HISTORY) break;
                rows.add(old.save());
            }
            var result = new CompoundTag();
            result.put("Batches", rows);
            return result;
        }
    }

    private static final int DATA = 80, COMMAND = 81, HISTORY = 8, RECIPES_PER_MODE = 16, MAX_FLOWS = 16;
    private static final List<String> ACTIONS = List.of("pause", "resume", "after", "cancel", "core", "miner");
    // Separate opt-in widget update: legacy DATA/COMMAND shapes and six original action IDs stay intact.
    private static final int RESEARCH = 82;
    private static final int NO_RESEARCH = -2;
    private int researchMask = NO_RESEARCH, publishedResearch = NO_RESEARCH;
    private long legacyBase;
    public int researchMask() { return researchMask; }
    public long legacyBase() { return legacyBase; }
    private final AsteriaMachine machine;
    private Snapshot received;
    private int issued, answered, revision;
    private boolean success;
    private long nextSample, nextCatalog, publishedPlan;
    private Controls published;
    private List<Job> catalog = List.of();

    AsteriaTelemetry(AsteriaMachine machine) {
        super(0, 0, 0, 0);
        this.machine = machine;
        setVisible(false);
    }

    public @Nullable Snapshot received() { return received; }

    record Request(int number, int revision, int action) {
        void write(FriendlyByteBuf b) {
            b.writeInt(number).writeInt(revision).writeByte(action);
        }

        static @Nullable Request read(FriendlyByteBuf b) {
            if (b.readableBytes() != 9) return null;
            var request = new Request(b.readInt(), b.readInt(), b.readUnsignedByte());
            return request.number > 0 && request.revision > 0 && request.action < ACTIONS.size() + AsteriaResearch.NODES.size() ? request : null;
        }
    }

    public int submit(String action) {
        if (action == null) return 0;
        int index = ACTIONS.indexOf(action);
        if (index < 0 && researchMask >= 0) {
            for (int i = 0; i < AsteriaResearch.NODES.size(); i++) {
                if (("research:" + AsteriaResearch.NODES.get(i).id()).equals(action)) index = ACTIONS.size() + i;
            }
        }
        if (received == null || !received.canControl || index < 0 || revision <= 0 || issued == Integer.MAX_VALUE) return 0;
        var request = new Request(++issued, revision, index);
        writeClientAction(COMMAND, request::write);
        return issued;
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

    private boolean canControl(ServerPlayer player) {
        return !player.isSpectator() && MachineEditAccess.allowed(player, machine.getPos());
    }

    record Controls(boolean formed, boolean enabled, boolean after, boolean paid, int mode, long completed) {
        boolean allows(String action) {
            return switch (action) {
                case "pause" -> enabled;
                case "resume" -> !enabled;
                case "after" -> formed && enabled && paid && !after;
                case "cancel" -> after;
                case "core" -> mode == 1;
                case "miner" -> mode == 0;
                default -> false;
            };
        }
    }

    private Controls controls() {
        MetaMachine owner = machine;
        return new Controls(machine.isFormed(), machine.isWorkingEnabled(),
                owner instanceof ISuspendableMachine stop && stop.gtlcore$isSuspendAfterFinish(),
                machine.miningDuration() > 0 && machine.getRecipeLogic().getLastRecipe() != null,
                machine.getActiveRecipeType(), machine.lastCompletionTick());
    }

    private boolean apply(String action) {
        if (!published.allows(action)) return false;
        switch (action) {
            case "pause", "resume" -> {
                boolean enabled = action.equals("resume");
                machine.setWorkingEnabled(enabled);
                return machine.isWorkingEnabled() == enabled;
            }
            case "after", "cancel" -> {
                MetaMachine owner = machine;
                if (!(owner instanceof ISuspendableMachine stop)) return false;
                boolean after = action.equals("after");
                stop.gtlcore$setSuspendAfterFinish(after);
                return stop.gtlcore$isSuspendAfterFinish() == after;
            }
            case "core", "miner" -> {
                int mode = action.equals("miner") ? 1 : 0;
                machine.setActiveRecipeType(mode);
                return machine.getActiveRecipeType() == mode;
            }
            default -> { return false; }
        }
    }

    @Override
    public void handleClientAction(int id, FriendlyByteBuf buf) {
        if (id != COMMAND || !(getGui().entityPlayer instanceof ServerPlayer player)) return;
        var request = Request.read(buf);
        if (request == null || request.number != answered + 1) return;
        answered = request.number;
        // The revision changes on completion even if GT immediately starts an identical recipe.
        success = published != null && request.revision == revision && bound(player) && canControl(player)
                && publishedPlan == machine.productionRevision() && published.equals(controls())
                && (request.action < ACTIONS.size() ? apply(ACTIONS.get(request.action))
                    : publishedResearch == machine.researchMask() && machine.unlockResearch(request.action - ACTIONS.size()));
        if (success) machine.markDirty();
        nextSample = 0;
    }

    @Override
    public void detectAndSendChanges() {
        if (!(getGui().entityPlayer instanceof ServerPlayer player)) return;
        long tick = player.level().getGameTime();
        if (tick < nextSample && tick >= nextSample - 4) return;
        nextSample = tick + 4;
        if (!bound(player)) {
            published = null;
            writeUpdateInfo(DATA, out -> out.writeInt(0));
            return;
        }
        var current = controls();
        int mask = machine.researchMask();
        boolean changedResearch = mask != publishedResearch;
        if (changedResearch || !current.equals(published) || publishedPlan != machine.productionRevision()) {
            published = current;
            publishedResearch = mask;
            publishedPlan = machine.productionRevision();
            revision++;
        }
        boolean sendCatalog = tick >= nextCatalog || tick < nextCatalog - 100;
        if (sendCatalog) {
            // LDLib skips widget updates while JEI owns the screen. Periodically refresh even unchanged catalogs.
            catalog = recipes(player);
            nextCatalog = tick + 100;
        }
        if (sendCatalog || changedResearch || legacyBase != machine.legacyParallel()) {
            legacyBase = machine.legacyParallel();
            writeUpdateInfo(RESEARCH, b -> b.writeInt(mask).writeLong(legacyBase));
        }
        var snapshot = capture(tick, player, current);
        writeUpdateInfo(DATA, out -> {
            out.writeInt(revision);
            write(out, snapshot, sendCatalog);
        });
    }

    @Override
    public void readUpdateInfo(int id, FriendlyByteBuf buf) {
        if (id == RESEARCH) {
            researchMask = -1;
            if (buf.readableBytes() != 12) return;
            int candidate = buf.readInt();
            legacyBase = buf.readLong();
            if (AsteriaResearch.coherent(candidate) && legacyBase > 0) researchMask = candidate;
            return;
        }
        if (id != DATA) return;
        revision = buf.readInt();
        received = revision == 0 ? null : read(buf, catalog);
        if (received != null) catalog = received.recipes;
    }

    private Snapshot capture(long tick, ServerPlayer player, Controls current) {
        var logic = machine.getRecipeLogic();
        var scan = AsteriaShell.inspect(machine);
        var job = current.paid ? job(logic.getLastRecipe(), machine.miningProgress(), machine.miningDuration()) : null;
        return new Snapshot(tick, current.formed, current.enabled, current.after, canControl(player),
                phase(current.formed, logic.getStatus()), current.mode, machine.getFrontFacing(), machine.miningTicks(),
                current.formed ? machine.getMaxVoltage() : -1, current.formed ? reason(logic) : null, job,
                catalog, machine.receipts(), answered, success, scan.checked(), scan.chunks(), scan.fault(), scan.unloaded(),
                new Parallel(machine.deliveredBatches(), machine.baseParallel(), machine.computationAvailable(),
                        machine.activeParallel(), machine.activeCwu()));
    }

    static String phase(boolean formed, RecipeLogic.Status status) {
        if (!formed) return "unformed";
        return switch (status) {
            case WORKING -> "working";
            case WAITING -> "waiting";
            case SUSPEND -> "suspended";
            default -> "idle";
        };
    }

    private static @Nullable Component reason(RecipeLogic logic) {
        if (!logic.isIdle() && !logic.isWaiting()) return null;
        var messages = logic.getFancyTooltip();
        Component reason = messages.isEmpty() ? null : messages.get(0);
        if (reason == null && logic instanceof IRecipeStatus statuses) {
            var status = logic.isWaiting() ? statuses.getWorkingStatus() : statuses.getRecipeStatus();
            if (status != null && !status.isSuccess()) reason = status.reason();
        }
        if (reason == null) return null;
        var plain = reason.plainCopy();
        return Component.Serializer.toJson(plain).length() <= 1024 ? plain : null;
    }

    private List<Job> recipes(ServerPlayer player) {
        var result = new ArrayList<Job>();
        for (var type : machine.getRecipeTypes()) {
            AsteriaCollectionRecipes.catalog(player.server.getRecipeManager(), type, RECIPES_PER_MODE)
                    .map(r -> job(r, -1, r.duration)).forEach(result::add);
        }
        return List.copyOf(result);
    }

    private static Job job(GTRecipe recipe, int progress, int duration) {
        var inputs = new ArrayList<Flow>();
        var outputs = new ArrayList<Flow>();
        boolean complete = flows(recipe.getInputContents(ItemRecipeCapability.CAP), false, false, inputs);
        complete &= flows(recipe.getInputContents(FluidRecipeCapability.CAP), true, false, inputs);
        complete &= flows(recipe.getOutputContents(ItemRecipeCapability.CAP), false, true, outputs);
        complete &= flows(recipe.getOutputContents(FluidRecipeCapability.CAP), true, true, outputs);
        // Both dedicated recipes and borrowed GTL jobs keep their own ID under the collection tab.
        return new Job(recipe.id, recipe.recipeType == DShanhaiRecipeTypes.ASTERIA_MINING ? 0 : 1,
                progress, duration, RecipeHelper.getInputEUt(recipe), List.copyOf(inputs), List.copyOf(outputs), complete);
    }

    private static boolean flows(@Nullable List<Content> contents, boolean fluid, boolean output, List<Flow> target) {
        if (contents == null) return true;
        boolean complete = true;
        for (var entry : contents) {
            if (target.size() >= MAX_FLOWS) return false;
            if (entry.chance != entry.maxChance && (output || entry.chance != 0)) {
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
                target.add(new Flow("fluid", BuiltInRegistries.FLUID.getKey(stacks[0].getFluid()),
                        ingredient.getAmount(), entry.chance > 0));
            } else {
                var stacks = ItemRecipeCapability.CAP.of(content).getItems();
                if (stacks.length != 1 || stacks[0].isEmpty()) {
                    complete = false;
                    continue;
                }
                var stack = stacks[0];
                // GT initialises missing circuit tags during lookup. Never change the recipe's ingredient.
                int circuit = GTItems.INTEGRATED_CIRCUIT.isIn(stack)
                        ? IntCircuitBehaviour.getCircuitConfiguration(stack.copy()) : -1;
                if (stack.hasTag() && circuit < 0) {
                    complete = false;
                    continue;
                }
                long amount = content instanceof LongIngredient wide ? wide.getActualAmount()
                        : content instanceof SizedIngredient sized ? sized.getAmount() : stack.getCount();
                target.add(new Flow("item", BuiltInRegistries.ITEM.getKey(stack.getItem()),
                        amount, entry.chance > 0, circuit));
            }
        }
        return complete;
    }

    static void write(FriendlyByteBuf b, Snapshot s, boolean sendCatalog) {
        b.writeLong(s.tick).writeBoolean(s.formed).writeBoolean(s.enabled).writeBoolean(s.after).writeBoolean(s.canControl);
        b.writeUtf(s.phase, 16);
        b.writeByte(s.mode);
        b.writeEnum(s.front);
        b.writeLong(s.miningTicks).writeLong(s.maxVoltage);
        b.writeNullable(s.reason, FriendlyByteBuf::writeComponent);
        b.writeNullable(s.job, AsteriaTelemetry::writeJob);
        b.writeBoolean(sendCatalog);
        if (sendCatalog) b.writeCollection(s.recipes, AsteriaTelemetry::writeJob);
        b.writeCollection(s.receipts, (buf, receipt) -> {
            buf.writeLong(receipt.tick);
            buf.writeResourceLocation(receipt.id);
            buf.writeByte(receipt.mode).writeInt(receipt.duration).writeLong(receipt.eut);
        });
        b.writeInt(s.request).writeBoolean(s.success).writeInt(s.checked).writeInt(s.chunks);
        b.writeNullable(s.fault, FriendlyByteBuf::writeBlockPos);
        b.writeBoolean(s.unloaded);
        var p = s.parallel;
        b.writeLong(p.delivered).writeLong(p.base).writeLong(p.available).writeLong(p.lanes).writeLong(p.cost);
    }

    static Snapshot read(FriendlyByteBuf b, List<Job> catalog) {
        return new Snapshot(b.readLong(), b.readBoolean(), b.readBoolean(), b.readBoolean(), b.readBoolean(),
                b.readUtf(16), b.readByte(), b.readEnum(Direction.class), b.readLong(), b.readLong(),
                b.readNullable(FriendlyByteBuf::readComponent), b.readNullable(AsteriaTelemetry::readJob),
                b.readBoolean() ? entries(b, 2 * RECIPES_PER_MODE, AsteriaTelemetry::readJob) : catalog,
                entries(b, HISTORY, in -> new Receipt(in.readLong(), in.readResourceLocation(),
                        in.readByte(), in.readInt(), in.readLong())), b.readInt(), b.readBoolean(), b.readInt(),
                b.readInt(), b.readNullable(FriendlyByteBuf::readBlockPos), b.readBoolean(),
                new Parallel(b.readLong(), b.readLong(), b.readLong(), b.readLong(), b.readLong()));
    }

    private static <T> List<T> entries(FriendlyByteBuf b, int limit, Function<FriendlyByteBuf, T> decoder) {
        int count = b.readVarInt();
        if (count < 0 || count > limit) throw new DecoderException("Invalid ASTERIA entry count " + count);
        var result = new ArrayList<T>(count);
        for (int i = 0; i < count; i++) result.add(decoder.apply(b));
        return List.copyOf(result);
    }

    private static void writeJob(FriendlyByteBuf b, Job job) {
        b.writeResourceLocation(job.id);
        b.writeByte(job.mode).writeInt(job.progress).writeInt(job.duration).writeLong(job.eut);
        b.writeCollection(job.inputs, AsteriaTelemetry::writeFlow);
        b.writeCollection(job.outputs, AsteriaTelemetry::writeFlow);
        b.writeBoolean(job.complete);
    }

    private static Job readJob(FriendlyByteBuf b) {
        return new Job(b.readResourceLocation(), b.readByte(), b.readInt(), b.readInt(), b.readLong(),
                entries(b, MAX_FLOWS, AsteriaTelemetry::readFlow), entries(b, MAX_FLOWS, AsteriaTelemetry::readFlow),
                b.readBoolean());
    }

    private static void writeFlow(FriendlyByteBuf b, Flow flow) {
        b.writeBoolean(flow.kind.equals("fluid"));
        b.writeResourceLocation(flow.id);
        b.writeVarLong(flow.amount);
        b.writeBoolean(flow.consumed).writeByte(flow.circuit);
    }

    private static Flow readFlow(FriendlyByteBuf b) {
        return new Flow(b.readBoolean() ? "fluid" : "item", b.readResourceLocation(), b.readVarLong(),
                b.readBoolean(), b.readByte());
    }
}
