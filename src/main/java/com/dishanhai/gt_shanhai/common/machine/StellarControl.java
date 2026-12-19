package com.dishanhai.gt_shanhai.common.machine;

import com.dishanhai.gt_shanhai.common.machine.asteria.AsteriaMachine;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumControllerMachine;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.lowdragmc.lowdraglib.gui.widget.Widget;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.gtlcore.gtlcore.api.machine.computation.ComputationNetwork;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** The production editor stays in the controller's GT menu. Only a bounded command crosses from client to server. */
public final class StellarControl extends Widget {
    private static final int WATCH = 1, EDIT = 2, STATE = 3;
    private static final List<String> ACTIONS = List.of("add", "remove", "start", "stop", "clear", "loop",
            "strategy", "dispatch", "apply", "reset");
    private final MetaMachine controller;
    private final long nonce = ThreadLocalRandom.current().nextLong();
    private long nextSample;
    private boolean watching;
    private int answered;
    private boolean accepted;
    private int issued;
    private CompoundTag state;
    private long updated;

    public StellarControl(MetaMachine controller) {
        super(0, 0, 0, 0);
        this.controller = controller;
        setVisible(false);
    }

    public void watch(boolean open) {
        state = null;
        writeClientAction(WATCH, b -> b.writeBoolean(open));
    }

    public CompoundTag state() {
        return state == null || System.nanoTime() - updated > 5_000_000_000L ? null : state;
    }

    public boolean submit(CompoundTag command, long revision, long rules) {
        var view = state();
        if (view == null || !view.getBoolean("Edit") || issued != view.getInt("Ack")
                || issued == Integer.MAX_VALUE || !ACTIONS.contains(command.getString("Action"))) return false;
        int sequence = ++issued;
        writeClientAction(EDIT, b -> {
            b.writeLong(view.getLong("Nonce")).writeInt(sequence).writeLong(revision).writeLong(rules);
            encode(b, command);
        });
        return true;
    }

    static void encode(FriendlyByteBuf b, CompoundTag data) {
        String action = data.getString("Action");
        b.writeByte(ACTIONS.indexOf(action));
        switch (action) {
            case "add" -> b.writeUtf(data.getString("Recipe"), 256).writeUtf(data.getString("Strategy"), 16)
                    .writeLong(data.getLong("Count")).writeLong(data.getLong("Stock")).writeBoolean(data.getBoolean("Skip"));
            case "remove" -> b.writeInt(data.getInt("Index"));
            case "loop" -> b.writeBoolean(data.getBoolean("Loop"));
            case "strategy" -> b.writeUtf(data.getString("Strategy"), 16);
            case "dispatch" -> b.writeUtf(data.getString("Address"), 256)
                    .writeLong(data.getLong("Reserve")).writeLong(data.getLong("Limit"));
            case "apply" -> b.writeUtf(data.getString("Recipe"), 256).writeUtf(data.getString("Policy"), 16)
                    .writeUtf(data.getString("Product"), 256).writeLong(data.getLong("Min")).writeLong(data.getLong("Max"))
                    .writeLong(data.getLong("Cwu")).writeLong(data.getLong("Target"));
        }
    }

    static CompoundTag decode(FriendlyByteBuf b) {
        if (!b.isReadable() || b.readableBytes() > 2048) return null;
        int index = b.readUnsignedByte();
        if (index >= ACTIONS.size()) return null;
        var data = new CompoundTag();
        String action = ACTIONS.get(index);
        data.putString("Action", action);
        try {
            switch (action) {
                case "add" -> {
                    data.putString("Recipe", b.readUtf(256));
                    data.putString("Strategy", b.readUtf(16));
                    data.putLong("Count", b.readLong());
                    data.putLong("Stock", b.readLong());
                    data.putBoolean("Skip", b.readBoolean());
                }
                case "remove" -> data.putInt("Index", b.readInt());
                case "loop" -> data.putBoolean("Loop", b.readBoolean());
                case "strategy" -> data.putString("Strategy", b.readUtf(16));
                case "dispatch" -> {
                    data.putString("Address", b.readUtf(256));
                    data.putLong("Reserve", b.readLong());
                    data.putLong("Limit", b.readLong());
                }
                case "apply" -> {
                    data.putString("Recipe", b.readUtf(256));
                    data.putString("Policy", b.readUtf(16));
                    data.putString("Product", b.readUtf(256));
                    for (String field : List.of("Min", "Max", "Cwu", "Target")) data.putLong(field, b.readLong());
                }
            }
            return b.isReadable() ? null : data;
        } catch (IndexOutOfBoundsException | io.netty.handler.codec.DecoderException malformed) {
            return null;
        }
    }

    private boolean bound(ServerPlayer player) {
        var level = player.serverLevel();
        var gui = getGui();
        var pos = controller.getPos();
        return gui.holder == controller && gui.entityPlayer == player && gui.getModularUIContainer() == player.containerMenu
                && player.isAlive() && controller.getLevel() == level && !controller.isInValid()
                && player.distanceToSqr(Vec3.atCenterOf(pos)) <= 64 && level.hasChunkAt(pos)
                && level.getBlockEntity(pos) == controller.getHolder() && MetaMachine.getMachine(level, pos) == controller
                && level.mayInteract(player, pos);
    }

    private boolean mayEdit(ServerPlayer player) {
        return !player.isSpectator() && MachineEditAccess.allowed(player, controller.getPos())
                && (!(controller instanceof MillenniumControllerMachine star) || star.canSchedule(player));
    }

    private boolean apply(CompoundTag command, long revision, long rules) {
        String action = command.getString("Action");
        if (controller instanceof MillenniumControllerMachine star) {
            if (revision != star.productionRevision() || rules != star.dispatch().revision()) return false;
            if ("dispatch".equals(action)) return star.dispatch().configure(command.getString("Address"),
                    command.getLong("Reserve"), command.getLong("Limit"), star.gtlcore$computationCapacity());
            return !"apply".equals(action) && !"reset".equals(action) && star.productionCommand(command);
        }
        return controller instanceof AsteriaMachine array && revision == array.productionRevision()
                && ("apply".equals(action) || "reset".equals(action)) && array.productionCommand(command);
    }

    @Override public void handleClientAction(int id, FriendlyByteBuf b) {
        if (!(getGui().entityPlayer instanceof ServerPlayer player)) return;
        if (id == WATCH && b.readableBytes() == 1) {
            watching = b.readBoolean() && bound(player);
            nextSample = 0;
            return;
        }
        if (id != EDIT || !watching || b.readableBytes() < 29 || b.readLong() != nonce) return;
        int seq = b.readInt();
        if (seq <= 0 || seq != answered + 1) return;
        answered = seq;
        long revision = b.readLong(), rules = b.readLong();
        var command = decode(b);
        accepted = command != null && bound(player) && mayEdit(player) && apply(command, revision, rules);
        if (accepted) controller.markDirty();
        nextSample = 0;
    }

    @Override public void detectAndSendChanges() {
        if (!watching || !(getGui().entityPlayer instanceof ServerPlayer player)) return;
        long tick = player.serverLevel().getGameTime();
        if (tick < nextSample && nextSample - tick <= 5) return;
        nextSample = tick + 5;
        if (!bound(player)) {
            watching = false;
            writeUpdateInfo(STATE, b -> b.writeNbt(null));
            return;
        }
        boolean editable = mayEdit(player);
        CompoundTag data;
        if (controller instanceof MillenniumControllerMachine star) {
            data = star.productionView();
            data.putLong("Revision", star.productionRevision());
            data.putLong("Rules", star.dispatch().revision());
            data.putLong("Capacity", star.gtlcore$computationCapacity());
            data.putLong("Shared", star.gtlcore$availableComputation());
            if (editable) data.put("Consumers", star.dispatch().view(ComputationNetwork.tick(star.getLevel())));
            else {
                data.putLong("Fuel", -1);
                data.putLong("FuelRate", -1);
                data.putLong("JobsLeft", -1);
            }
        } else if (controller instanceof AsteriaMachine array) {
            data = array.productionView();
            data.putLong("Revision", array.productionRevision());
        } else return;
        data.putLong("Tick", tick);
        data.putLong("Nonce", nonce);
        data.putBoolean("Edit", editable);
        data.putInt("Ack", answered);
        data.putBoolean("Accepted", accepted);
        writeUpdateInfo(STATE, b -> b.writeNbt(data));
    }

    @Override public void readUpdateInfo(int id, FriendlyByteBuf b) {
        if (id != STATE) return;
        state = b.readNbt();
        if (state != null) issued = Math.max(issued, state.getInt("Ack"));
        updated = System.nanoTime();
    }
}
