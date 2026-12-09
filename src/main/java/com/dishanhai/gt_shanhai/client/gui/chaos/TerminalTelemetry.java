package com.dishanhai.gt_shanhai.client.gui.chaos;

import com.dishanhai.gt_shanhai.network.OrbitalTerminalPacket;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/** One bounded session history; machine samples are distinct from transport acknowledgements. */
public final class TerminalTelemetry {
    public enum Link { CONNECTING, LIVE, STALE, DISCONNECTED }
    public record Sample(long tick,int load) {}
    public record Event(long tick,String state,Long fault) {}
    public final CompoundTag data=new CompoundTag();
    final ArrayDeque<Sample> samples=new ArrayDeque<>();
    final ArrayDeque<Event> events=new ArrayDeque<>();
    long sequence, sampled=-1, receipt=-1, snapshotReceipt=-1, serverTick=-1;
    boolean connected=true, gap;
    public boolean accept(OrbitalTerminalPacket p,long now) {
        if(p.sequence()<=sequence || gap)return false;
        if(p.sequence()!=sequence+1){gap=true;connected=false;return false;}
        sequence=p.sequence();receipt=now;serverTick=p.serverTick();connected=p.connected();
        if(!connected || p.changes()==null)return true;
        snapshotReceipt=now;
        var oldState=data.getString("state");Long oldFault=number("faultPos");
        var delta=p.changes();
        if(delta.contains("_removed"))delta.getCompound("_removed").getAllKeys().forEach(data::remove);
        for(String k:delta.getAllKeys()) if(!k.equals("_removed"))data.put(k,delta.get(k).copy());
        if(p.sampledAt()!=sampled && p.sampledAt()>=0 && number("load")!=null){
            push(samples,new Sample(p.sampledAt(),data.getInt("load")),90);
        }
        sampled=p.sampledAt();String state=data.getString("state");Long fault=number("faultPos");
        if(!state.isEmpty() && (!oldState.equals(state)||!java.util.Objects.equals(oldFault,fault)))push(events,new Event(sampled>=0?sampled:p.serverTick(),state,fault),64);
        return true;
    }
    private static <T> void push(ArrayDeque<T> q,T v,int max){if(q.size()>=max)q.removeFirst();q.addLast(v);}
    public Long number(String key){return data.contains(key,Tag.TAG_ANY_NUMERIC)?data.getLong(key):null;}
    record Power(Long extracted,Long stored,Long routed,Long routeFee){}
    Power power(){return new Power(number("extracted"),number("bufferEnergy"),number("dysonDelivered"),number("dysonSpent"));}
    public String numberText(String key){Long n=number(key);return n==null?"—":Long.toString(n);}
    public String count(String key){return number(key)==null?"—":Integer.toString(Integer.bitCount(data.getInt(key)));}
    public Link link(long now){return !connected?Link.DISCONNECTED:receipt<0?Link.CONNECTING:now-receipt>6500?Link.STALE:Link.LIVE;}
    static int nextInterval(int ticks){return ticks==20?40:ticks==40?60:20;}
    boolean fresh(long now){return sampled>=0 && serverTick>=sampled && serverTick-sampled<=100 && (serverTick-sampled)*50+Math.max(0,now-receipt)<=5000;}
    /** Formation and permission are recomputed for each server snapshot, even when machine sampling stops. */
    boolean controllerCurrent(long now){return link(now)==Link.LIVE && snapshotReceipt>=0 && now-snapshotReceipt<=6500;}
    boolean valid(long now){return controllerCurrent(now) && fresh(now) && data.getBoolean("formed");}
    /** Mirror the server's actual branch, not a guessed power diagnosis from a zero reading. */
    String operatorEvidence(long now){
        var link=link(now);
        if(link==Link.DISCONNECTED||link==Link.STALE)return "link";
        if(!controllerCurrent(now)||!data.contains("formed"))return "unknown";
        boolean formed=data.getBoolean("formed");
        if(sampled>=0&&!fresh(now))return formed?"stale":"structure";
        if(number("faultPos")!=null||"fault".equals(state()))return "fault";
        if(!formed)return "structure";
        if(!fresh(now))return "unknown";
        return switch(state()){
            case "local_offline"->"offline";
            case "shutdown"->"stopping";
            case "dormant"->data.contains("enabled")&&!data.getBoolean("enabled")?"disabled":"unknown";
            case "initializing","confinement"->"calibrating";
            case "protected"->!data.contains("energized")?"protect":data.getBoolean("energized")?"partial":"supply";
            case "extraction","dyson_sync","causal_sync","computation_sync","expansion_sync","cluster_sync","stable","high","limit"->"none";
            default->"unknown";
        };
    }
    public String state(){return data.getString("state");}
}
