package com.dishanhai.gt_shanhai.client.gui.chaos

/** Opt-in bounded render-thread evidence; normal clients allocate no buffer and write no logs or files. */
internal class ChaosFrameEvidence(private val capacity:Int=2048) {
    private val rows=ArrayDeque<String>()
    private var sequence=0L
    private var dropped=0L
    init { require(capacity>0) }

    @Synchronized fun append(body:String) {
        if(rows.size==capacity){rows.removeFirst();dropped++}
        rows.addLast("${++sequence}\t$body")
    }
    @Synchronized fun drain():String {
        val header="# discardedBeforeDrain=$dropped\n"+COLUMNS+"\n"
        val result=buildString { append(header); for(row in rows)append(row).append('\n') }
        rows.clear();dropped=0
        return result
    }
    companion object {
        const val COLUMNS="frame\trenderEndNs\tframeMs\tpage\tdestination\tfull\treduced\trouteAlpha\t"+
            "opening\topeningMs\topeningLayers\tdrawerAlpha\ttoolsAlpha\tmodalAlpha\tviewport\tcamera\t"+
            "machineTick\ttelemetrySequence\tinputGeneration\tpresentedGeneration\tfocus\ttoastRect\tpaintedActionRects"
    }
}
