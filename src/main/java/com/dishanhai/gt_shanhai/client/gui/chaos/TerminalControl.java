package com.dishanhai.gt_shanhai.client.gui.chaos;

import com.dishanhai.gt_shanhai.network.OrbitalTerminalPacket.Action;
import com.dishanhai.gt_shanhai.network.OrbitalTerminalPacket.Request;
import com.dishanhai.gt_shanhai.network.OrbitalTerminalPacket.Result;

/** A confirmation is an immutable intent. A heartbeat is not a command receipt. */
final class TerminalControl {
    private record Intent(Action target,long revision) {}
    private Intent confirming;
    private long sequence,pending,deadline;
    String outcome="";
    boolean armed(){return confirming!=null;}
    boolean pending(){return pending!=0;}
    boolean matches(long id){return pending()&&id==pending;}
    void disarm(){confirming=null;}
    void arm(boolean enabled,long revision){if(!pending())confirming=new Intent(enabled?Action.STOP:Action.START,revision);}
    void observe(boolean allowed,boolean enabled,long revision){
        if(armed() && (!allowed||confirming.revision()!=revision||(confirming.target()==Action.START)==enabled)){
            confirming=null;outcome=allowed?"conflict":"stale";
        }
    }
    Request submit(long session,long now){
        if(!armed()||pending())return null;
        var intent=confirming;confirming=null;pending=++sequence;deadline=now+5000;outcome="pending";
        return new Request(session,intent.target(),pending,intent.revision());
    }
    void receipt(long id,Result result){
        if(!pending()||id!=pending||result==Result.NONE)return;
        pending=0;outcome=result.name().toLowerCase(java.util.Locale.ROOT);
    }
    void tick(long now){if(pending()&&now>=deadline){pending=0;outcome="timeout";}}
}
