package com.dishanhai.gt_shanhai.client.gui.chaos

import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.Tag
import net.minecraft.network.chat.Component

/** An engineering certificate describes measured site operation. It never consents to a machine action. */
internal object ChaosEngineeringResearch {
    private fun say(key:String, vararg args:Any)=chaosText("manual.research.$key", *args)
    private fun CompoundTag.flag(key:String):Boolean? =
        if(contains(key,Tag.TAG_BYTE.toInt())) getBoolean(key) else null
    private fun stamp(value:Boolean?)=say(when(value){true->"yes";false->"unrecorded";null->"unavailable"})

    data class Proof(val first:Boolean?,val tail:Boolean?=null,val wide:Boolean?=null,val full:Boolean?=null,
                     val mastered:Boolean?=null,val partialHistory:Boolean=false,val recording:Boolean=false)
    internal fun proof(snapshot:CompoundTag, controllerCurrent:Boolean):Proof {
        if(!controllerCurrent)return Proof(null)
        val fallback=snapshot.takeIf { it.contains("completed",Tag.TAG_LONG.toInt()) }
            ?.getLong("completed")?.takeIf { it>=0 }?.let { it>0 }
        if(!snapshot.contains("researchProof",Tag.TAG_COMPOUND.toInt()))return Proof(fallback)
        val info=snapshot.getCompound("researchProof")
        if(!info.contains("v",Tag.TAG_INT.toInt()) || info.getInt("v")!=1)return Proof(fallback)
        val first=info.flag("first") ?: fallback
        if(info.getString("status")!="recording")return Proof(first)
        val tail=info.flag("tailWindow")
        val wide=info.flag("wideWindow")
        val full=info.flag("fullWindow")
        val mastered=info.flag("mastered")?.takeIf { flag ->
            !flag || first==true && tail==true && wide==true && full==true
        }
        return Proof(first,tail,wide,full,mastered,info.flag("partialHistory")==true,true)
    }

    fun page(live:TerminalTelemetry, now:Long):ChaosFieldPage {
        val p=proof(live.data,live.controllerCurrent(now))
        val rows=buildList<Component> {
            add(say("graph"))
            add(say("branchA",stamp(p.first),stamp(p.tail)))
            add(say("branchB",stamp(p.wide),stamp(p.full)))
            if(!p.recording) {
                add(say("unknown"));return@buildList
            }
            if(p.partialHistory)add(say("partial"))
            add(say(when {p.first==null || p.tail==null || p.wide==null || p.full==null -> "unknown"
                !p.first -> "next.first";!p.tail -> "next.tail";!p.wide -> "next.wide"
                !p.full -> "next.full";p.mastered==true -> "mastered";else -> "unknown"}))
            // Knowledge lenses only. Basic controls, fault diagnosis and all chapters remain available at every rank.
            if(p.first==true) add(say("lens.first"))
            if(p.first==true && p.tail==true && live.valid(now)) {
                val depth=live.number("pending");val cursor=live.number("branchCursor")
                if(depth==0L) add(say("lens.empty"))
                else if(depth!=null && depth>0 && cursor!=null && cursor in 0L..63L)
                    add(say("lens.tail",64L-cursor))
            }
            val window=ChaosWindowReadings.from(live,now)
            if(p.first==true && p.wide==true) {
                val ask=window.quantity("requestedBranches");val worked=window.quantity("processedBranches")
                if(ask!=null && worked!=null) add(say("lens.wide",ask,worked))
            }
            if(p.first==true && p.tail==true && p.wide==true) {
                val per=live.number("perWorker")?.takeIf { it in 1L..16L }
                if(per!=null && live.valid(now))add(say("lens.queue",(64L+per-1)/per))
                val capacity=window.quantity("capacityBranches");val supply=window.quantity("supplyBranches")
                if(capacity!=null && supply!=null && (capacity<64 || supply<64))
                    add(say("lens.ceiling",capacity,supply))
                else if(p.mastered==true && capacity!=null && supply!=null)
                    add(say("lens.capacity",capacity,supply))
            }
        }
        return ChaosFieldPage(say("title"),rows)
    }
}
