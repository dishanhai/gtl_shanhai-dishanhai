package com.dishanhai.gt_shanhai.client.gui.chaos;

import com.dishanhai.gt_shanhai.network.OrbitalTerminalPacket.Action;
import com.dishanhai.gt_shanhai.network.OrbitalTerminalPacket.Request;
import com.dishanhai.gt_shanhai.network.OrbitalTerminalPacket.Result;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;

/** One authoritative controller session. Receipt history concerns settings, never observed machine state. */
final class TerminalControl {
    private static final int HISTORY_LIMIT = 16;
    private record Intent(Action target, long revision) {}
    record Entry(long id, Action action, String state, boolean late, long receivedAt) {
        String key() {
            return "ack." + ("applied".equals(state) ?
                (action == Action.STOP ? "stop_applied" : "start_applied") : state);
        }
        boolean unresolved() { return "pending".equals(state) || "timeout".equals(state); }
    }

    private final LinkedHashMap<Long, Entry> entries = new LinkedHashMap<>();
    private Intent confirming;
    private long sequence, deadline, displayedId;
    private boolean closed;
    String outcome = "";
    boolean armed(){return confirming!=null;}
    boolean confirmingStop(){return armed()&&confirming.target()==Action.STOP;}
    long sequence(){return sequence;}
    boolean pending(){return "pending".equals(outcome);}
    List<Entry> history(){return List.copyOf(entries.values());}
    Entry displayedReceipt(){return entries.get(displayedId);}
    String receiptKey(){
        var entry=displayedReceipt();
        return entry!=null && outcome.equals(entry.state()) ? entry.key() : "ack."+outcome;
    }
    boolean matches(long id){var e=entries.get(id);return !closed && e!=null && e.unresolved();}
    void disarm(){confirming=null;}
    void arm(boolean enabled,long revision){
        if(!closed&&!pending())confirming=new Intent(enabled?Action.STOP:Action.START,revision);
    }
    void observe(boolean allowed,boolean enabled,long revision){
        if(armed() && (!allowed||confirming.revision()!=revision||(confirming.target()==Action.START)==enabled)){
            // An invalidated confirmation has no request ID. Keep prior receipts in history only.
            confirming=null;displayedId=0;outcome=allowed?"conflict":"stale";
        }
    }
    Request submit(long session,long now){
        if(!armed()||pending()||closed)return null;
        var intent=confirming;confirming=null;
        if(entries.size()==HISTORY_LIMIT)entries.remove(entries.keySet().iterator().next());
        entries.put(++sequence,new Entry(sequence,intent.target(),"pending",false,-1));
        displayedId=sequence;
        deadline=now+5000;outcome="pending";
        return new Request(session,intent.target(),sequence,intent.revision());
    }
    Entry receipt(long id,Result result,long now){
        if(!matches(id)||result==Result.NONE)return null;
        var entry=entries.get(id);
        var state=result.name().toLowerCase(Locale.ROOT);
        var replacement=new Entry(id,entry.action(),state,"timeout".equals(entry.state()) ||
                (id==sequence && now>=deadline),now);
        entries.put(id,replacement);
        if(id==sequence && ("pending".equals(outcome)||"timeout".equals(outcome)))outcome=state;
        return replacement;
    }
    void tick(long now){
        if(!pending()||now<deadline)return;
        var entry=entries.get(sequence);
        entries.put(sequence,new Entry(sequence,entry.action(),"timeout",false,-1));
        outcome="timeout";
    }
    void close(){closed=true;confirming=null;entries.clear();outcome="";}
}
