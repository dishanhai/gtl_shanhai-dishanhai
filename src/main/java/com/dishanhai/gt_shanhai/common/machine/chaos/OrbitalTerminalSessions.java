package com.dishanhai.gt_shanhai.common.machine.chaos;

import com.dishanhai.gt_shanhai.network.OrbitalTerminalPacket;
import com.dishanhai.gt_shanhai.network.ShanhaiNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.PacketDistributor;
import java.util.Map;
import com.dishanhai.gt_shanhai.network.OrbitalTerminalPacket.Result;
import java.util.WeakHashMap;

/** Per-player, main-thread subscription; weak keys never retain disconnected players. */
public final class OrbitalTerminalSessions {
    private static final Map<ServerPlayer, OrbitalTerminalSessions> ACTIVE = new WeakHashMap<>();
    private final ResourceLocation dimension;
    private final BlockPos position;
    private final long id;
    private final OrbitalControllerBlockEntity owner;
    private static final boolean TRACE=Boolean.getBoolean("gt_shanhai.terminal.trace");
    private long lastSeen,lastControlId;private Result lastResult=Result.NONE;
    private long sequence,lastRequest=Long.MIN_VALUE,lastAction=Long.MIN_VALUE;
    private CompoundTag last=new CompoundTag();
    private final ChaosSkyObservation sky = new ChaosSkyObservation();
    private OrbitalTerminalSessions(ServerPlayer p,BlockPos pos) {
        this.dimension=p.serverLevel().dimension().location();this.position=pos.immutable();
        owner=p.serverLevel().getBlockEntity(pos) instanceof OrbitalControllerBlockEntity be?be:null;lastSeen=p.serverLevel().getGameTime();
        id=p.getRandom().nextLong();
    }
    static void open(ServerPlayer p, BlockPos pos) {
        var w=new OrbitalTerminalSessions(p,pos);
        if(!w.canObserve(p))return;
        ACTIVE.put(p,w);w.send(p,true,true,0,Result.NONE);
    }
    private boolean canObserve(ServerPlayer p){
        var l=p.serverLevel();
        return p.isAlive() && !p.isSpectator() && l.dimension().location().equals(dimension)
              && p.canReach(position,0) && l.hasChunkAt(position) && l.mayInteract(p,position)
              && owner!=null && !owner.isRemoved() && l.getBlockEntity(position)==owner && l.getGameTime()-lastSeen<=600;
    }
    public static void request(ServerPlayer p,OrbitalTerminalPacket.Request r){
        var w=ACTIVE.get(p);if(w==null || w.id!=r.session())return;
        if(r.action()==OrbitalTerminalPacket.Action.CLOSE){ACTIVE.remove(p);return;}
        long tick=p.serverLevel().getGameTime();
        if(!w.canObserve(p)){w.send(p,false,false,r.id(),Result.DENIED);ACTIVE.remove(p);return;}
        w.lastSeen=tick;
        if(r.action()!=OrbitalTerminalPacket.Action.REFRESH){
            if(r.id()<=0 || r.id()<w.lastControlId){w.send(p,false,true,r.id(),Result.CONFLICT);return;}
            if(r.id()==w.lastControlId){w.send(p,false,true,r.id(),w.lastResult);return;}
            w.lastControlId=r.id();
            w.lastResult=tick==w.lastAction?Result.THROTTLED:ChaosConstruction.setTerminalEnabled(p,w.position,r.action()==OrbitalTerminalPacket.Action.START,r.expectedRevision());
            if(TRACE)com.dishanhai.gt_shanhai.GTDishanhaiMod.LOGGER.info("[TERMINAL-CONTROL] server session={} request={} expectedRevision={} target={} result={}",w.id,r.id(),r.expectedRevision(),r.action(),w.lastResult);
            w.lastAction=tick;w.send(p,false,true,r.id(),w.lastResult);return;
        }
        if(w.lastRequest!=Long.MIN_VALUE && tick-w.lastRequest<10)return;
        w.lastRequest=tick;w.send(p,false,true,0,Result.NONE);
    }
    public static Result checkChange(long expected,long revision,boolean current,boolean desired,long sample,long now){
        if(sample<0 || now<sample || now-sample>100)return Result.STALE;
        return expected==revision && current!=desired?Result.APPLIED:Result.CONFLICT;
    }
    private void send(ServerPlayer p,boolean opening,boolean connected,long reply,Result result){
        var snapshot=connected?ChaosConstruction.terminalSnapshot(p,position,sky):new CompoundTag();
        long sample=snapshot.contains("sampleTick")?snapshot.getLong("sampleTick"):-1L;
        snapshot.remove("sampleTick");
        var delta=new CompoundTag();
        for(String key:snapshot.getAllKeys()) if(!snapshot.get(key).equals(last.get(key)))delta.put(key,snapshot.get(key));
        for(String key:last.getAllKeys()) if(!snapshot.contains(key)){var rm=delta.getCompound("_removed");rm.putBoolean(key,true);delta.put("_removed",rm);}
        last=snapshot;
        ShanhaiNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(()->p),
                new OrbitalTerminalPacket(dimension,position,id,++sequence,sample,p.serverLevel().getGameTime(),opening,connected,reply,result,delta));
    }
}
