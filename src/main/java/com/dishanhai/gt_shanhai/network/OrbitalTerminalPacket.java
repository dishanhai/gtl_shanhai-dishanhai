package com.dishanhai.gt_shanhai.network;

import com.dishanhai.gt_shanhai.client.gui.chaos.OrbitalTerminalScreen;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalTerminalSessions;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkEvent;
import java.util.function.Supplier;

/** Authoritative, player-addressed snapshots. No client-supplied coordinates are accepted by requests. */
public record OrbitalTerminalPacket(ResourceLocation dimension, BlockPos host, long session, long sequence,
                                    long sampledAt, long serverTick, boolean open, boolean connected, long replyTo, Result result, CompoundTag changes) {
    public OrbitalTerminalPacket(FriendlyByteBuf b) {
        this(b.readResourceLocation(),b.readBlockPos(),b.readLong(),b.readVarLong(),b.readLong(),
                b.readLong(),b.readBoolean(),b.readBoolean(),b.readVarLong(),b.readEnum(Result.class),b.readNbt());
    }
    public void encode(FriendlyByteBuf b) {
        b.writeResourceLocation(dimension); b.writeBlockPos(host); b.writeLong(session); b.writeVarLong(sequence);
        b.writeLong(sampledAt); b.writeLong(serverTick); b.writeBoolean(open); b.writeBoolean(connected); b.writeVarLong(replyTo);b.writeEnum(result); b.writeNbt(changes);
    }
    public void handle(Supplier<NetworkEvent.Context> supplier) {
        var ctx=supplier.get();
        ctx.enqueueWork(()-> OrbitalTerminalScreen.receive(this));ctx.setPacketHandled(true);
    }
    public enum Result { NONE, APPLIED, CONFLICT, STALE, DENIED, THROTTLED }
    public enum Action { REFRESH, START, STOP, CLOSE }
    public record Request(long session, Action action, long id, long expectedRevision) {
        public Request(long session, Action action){this(session,action,0,0);}
        public Request(FriendlyByteBuf b) { this(b.readLong(),b.readEnum(Action.class),b.readVarLong(),b.readLong()); }
        public void encode(FriendlyByteBuf b) { b.writeLong(session);b.writeEnum(action);b.writeVarLong(id);b.writeLong(expectedRevision); }
        public void handle(Supplier<NetworkEvent.Context> supplier) {
            var ctx=supplier.get();var player=ctx.getSender();
            if(player!=null) ctx.enqueueWork(()->OrbitalTerminalSessions.request(player,this));
            ctx.setPacketHandled(true);
        }
    }
}
