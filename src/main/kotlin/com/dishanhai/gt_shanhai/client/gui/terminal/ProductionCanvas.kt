package com.dishanhai.gt_shanhai.client.gui.terminal

import com.dishanhai.gt_shanhai.client.gui.millennium.fittedEm
import com.dishanhai.gt_shanhai.client.gui.millennium.plate
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography.Role
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea as Box
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component
import java.math.BigInteger
import kotlin.math.roundToInt

/** Keep measured text, hover, pressed state and keyboard indication inside the same hit area. */
internal class ProductionCanvas(
    private val g: GuiGraphics, private val type: TerminalTypography, private val style: StellarStyle,
    private val scale: Float, private val mx: Double, private val my: Double, private val high: Boolean,
    private val pressed: String, private val focus: String, private val editing: String,
    private val motion: ProductionMotion
) {
    private val font = Minecraft.getInstance().font
    private val ink = style.text
    private val accent = style.accent
    private val muted = if (high) ink else style.muted
    private val line = if (high) muted else style.line
    private var tip: Component? = null

    private fun text(b: Box, value: Component, color: Int = ink, em: Int = 11,
                     role: Role = Role.BODY, align: Int = 0) {
        val size = type.fittedEm(font, value, b.width, role, em, minOf(10,em))
        val run = type.width(font, value, size, role).coerceAtMost(b.width)
        val left = b.x + (b.width-run) * align / 2
        if (type.draw(g,font,value,left,b.y+(b.height-size)/2,run,size,color,role) &&
            b.contains(mx,my)) tip = value
    }

    private fun paragraph(b: Box, value: Component, color: Int, em: Int) {
        val rows = type.wrap(font,value,b.width,em)
        val pitch = em + 3
        val count = minOf(rows.size, (b.height+3)/pitch)
        val start = b.y + (b.height-count*pitch+3)/2
        for (i in 0 until count) type.row(g,font,rows[i],b.x,start+i*pitch,color,em)
        if (count < rows.size && b.contains(mx,my)) tip = value
    }

    private fun glyph(id: String, x: Int, y: Int, size: Int, color: Int) {
        TerminalIcons.drawIfPresent(g,id,x,y,size,color,scale)
    }

    private fun outline(b: Box, id: String) {
        if (id == focus) TerminalActionStyle.focus(g,b.x,b.y,b.width,b.height,5f)
    }

    private fun light(id: String, hot: Boolean) =
        motion.touch.value(id, hot || id == focus, hot && pressed == id)

    private fun bevel(b: Box, amount: Float, primary: Boolean = false) {
        if (amount <= 0f || high) return
        val strength = amount.coerceAtMost(1f)
        val inset = 5 + ((b.width - 10) * .5f * (1f - strength)).roundToInt()
        val color = if (primary) 0xffffff else accent and 0xffffff
        g.fill(b.x+inset,b.y+1,b.right-inset,b.y+2, color or ((strength*135).roundToInt() shl 24))
        if (amount > 1f) g.fill(b.x+5,b.bottom-2,b.right-5,b.bottom-1,
            color or (((amount-1f)*180).roundToInt() shl 24))
    }

    fun shell(title: Component, name: Component, state: String) {
        // The sky is exposed below the navigation. Reading and editing surfaces have their own backing.
        if (style == StellarStyle.MINE) {
            val surface = style.surface(high)
            g.fill(0,0,147,180,surface)
            g.fillGradient(0,180,147,267,surface,if (high) surface else 0x0c091020)
            g.fill(0,267,147,342,if (high) surface else 0x0c091020)
            g.fill(147,0,590,342,surface)
        } else {
            g.fillGradient(0,0,147,180,0xf3091020.toInt(),0xcb091020.toInt())
            g.fillGradient(0,180,147,267,0xcb091020.toInt(),0x0c091020)
            g.fill(0,267,147,342,0x0c091020)
            g.fill(147,0,590,342,if (high) style.base else 0xee091120.toInt())
        }
        g.fill(146,0,147,342,line)
        g.fill(165,46,572,47,line)
        glyph(if (style == StellarStyle.STAR) "millennium/overview" else "asteria/ring",16,14,22,accent)
        text(Box(45,10,96,30),planText("title"),ink,14,Role.TITLE)
        text(Box(165,7,194,20),title,ink,16,Role.TITLE)
        text(Box(165,27,194,15),name,muted,10,Role.LABEL)
        val color = when (state) {
            "edit", "accepted" -> style.good
            "rejected", "invalid" -> style.alert
            "sync", "pending" -> style.warm
            else -> muted
        }
        val mark = when (state) {
            "accepted" -> "millennium/yes"
            "read" -> "millennium/locked"
            "pending", "sync" -> "millennium/clock"
            "invalid", "rejected" -> "millennium/warning"
            else -> "millennium/parameters"
        }
        val label = planText(state)
        val w = minOf(79,type.width(font,label,10,Role.LABEL))
        val response = motion.receipt(state)
        if (response > 0f) Box(440-w,14,w+25,22).plate(g,
            (color and 0xffffff) or ((response*64).roundToInt() shl 24))
        glyph(mark,445-w,19,12,color)
        text(Box(461-w,13,w,24),label,color,10,Role.LABEL,2)
    }

    fun rail() = style.marker(g,motion.rail.lens)

    fun tab(b: Box, id: String, active: Boolean, enabled: Boolean) {
        val hot = enabled && b.contains(mx,my)
        val tone = if (active) accent else if (hot) ink else muted
        val weight = motion.rail.weight(b)
        val intensity = light(id,hot)
        if (active && high) style.selection(g,b,true)
        else if (weight > 0f || intensity > 0f)
            b.plate(g,style.tint((35*weight+20*intensity).roundToInt()))
        bevel(b,intensity)
        val icon = when (id) {
            "compose" -> "millennium/recipe"
            "queue" -> "millennium/data"
            "dispatch" -> "network"
            "history" -> "asteria/log"
            "mine" -> "asteria/pick"
            "diagnose" -> "millennium/diagnostics"
            else -> "asteria/box"
        }
        glyph(icon,b.x+10,b.y+7,15,tone)
        text(Box(b.x+32,b.y,b.width-36,b.height),planText(id),tone,12,if (active) Role.ACTION else Role.BODY)
        outline(b,id)
    }

    fun button(b: Box, id: String, label: Component, primary: Boolean = false, enabled: Boolean = true,
               icon: String? = null, detail: Component? = null) {
        val hot = enabled && b.contains(mx,my)
        val down = hot && pressed == id
        val filled = primary && enabled
        val intensity = if (enabled) light(id,hot) else 0f
        val color = when {
            filled -> style.base
            !enabled -> muted
            hot -> accent
            id == "clear" || id == "reset" -> style.alert
            else -> ink
        }
        val face = when {
            filled -> if (down) muted else net.minecraft.util.FastColor.ARGB32.lerp(
                intensity.coerceAtMost(1f)*.6f, accent, ink)
            down -> style.tint(58)
            hot -> style.tint(34)
            !enabled -> style.base
            else -> style.panel
        }
        b.plate(g,face,if (filled) 0 else if (hot) accent else line)
        bevel(b,maxOf(intensity,if (filled) motion.sheen(7) else 0f),filled)
        val dy = if (down && motion.touch.animatePress) 1 else 0
        val iconOnly = id == "sky"
        val side = if (icon != null) 14 else 0
        val available = b.width-10-if (side==0) 0 else 19
        val em = if (b.height<25) 10 else 12
        val width = if (iconOnly) 0 else minOf(available,type.width(font,label,em,Role.ACTION))
        val start = b.x + (b.width-width-side-if (width>0 && side>0) 5 else 0)/2
        if (icon != null) glyph(icon,start,b.y+(b.height-side)/2+dy,side,color)
        if (!iconOnly) text(Box(b.x+5+side,b.y+dy,b.width-10-side,b.height),label,color,em,Role.ACTION,1)
        if ((hot || focus == id) && iconOnly) tip = label
        if (detail != null && b.contains(mx,my)) tip = detail
        outline(b,id)
    }

    fun field(b: Box, id: String, title: Component, value: Component, editable: Boolean, numeric: Boolean) {
        val hot = editable && b.contains(mx,my)
        val chosen = editing == id
        val intensity = if (editable) light(id,hot) else 0f
        val face = when {
            hot && pressed == id -> style.tint(64)
            chosen || hot -> style.tint(36)
            editable -> 0xff17263e.toInt()
            else -> 0x7c112138
        }
        b.plate(g,face,if (chosen || hot) accent else if (editable || high) line else 0)
        bevel(b,maxOf(intensity,motion.sheen((b.y-ProductionLayout.content.y)/30)*.72f))
        val hero = b.y == ProductionLayout.content.y
        val icon = hero && id != "jobGroup"
        val lead = if (icon) 34 else 11
        val room = b.width - lead - if (editable) 26 else 9
        if (icon) {
            val mark = when (id) {
                "recipe" -> if (style == StellarStyle.STAR) "millennium/work" else "asteria/pick"
                "strategyPick" -> "asteria/bolt"
                "grade" -> "millennium/overview"
                else -> "millennium/data"
            }
            glyph(mark,b.x+9,b.y+(b.height-17)/2,17,accent)
        }
        val fieldInk = if (chosen || id == "excess") style.warm else if (hero) accent else ink
        if (b.height>=42) {
            text(Box(b.x+lead,b.y+5,room,14),title,muted,10,Role.LABEL)
            text(Box(b.x+lead,b.y+19,room,b.height-23),value,fieldInk,if (hero) 14 else 12,Role.ACTION)
        } else {
            val label = minOf(room/2, type.width(font,title,10,Role.LABEL))
            text(Box(b.x+lead,b.y,label,b.height),title,muted,10,Role.LABEL)
            text(Box(b.x+lead+label+5,b.y,room-label-5,b.height),value,fieldInk,11,Role.ACTION,2)
        }
        if (editable) glyph(if (numeric) "millennium/parameters" else "asteria/next",
            b.right-21,b.y+(b.height-12)/2,12,if (hot || chosen) accent else muted)
        outline(b,id)
    }

    fun summary(value: Component, valid: Boolean) {
        text(Box(166,224,405,22),value,if (valid) muted else style.alert)
    }

    fun line(b: Box, id: String, title: Component, value: Component, enabled: Boolean, index: Int) {
        val hot = enabled && b.contains(mx,my)
        val metric = id == "state" || id == "Fit" || id == "energy"
        if (hot || metric || enabled) b.plate(g,when {
            hot && pressed == id -> style.tint(65)
            hot -> style.tint(36)
            metric -> style.tint(21)
            else -> style.panel
        },if (hot) accent else if (high) line else 0)
        else if (index % 2 == 1) b.plate(g,0x52172942)
        bevel(b,maxOf(if (enabled) light(id,hot) else 0f,motion.sheen(index)*.54f))
        val split = if (id == "compute" || id == "power") 86 else 155
        text(Box(b.x+9,b.y,split-14,b.height),title,if (metric) ink else muted,11)
        text(Box(b.x+split,b.y,b.width-split-if (enabled) 29 else 10,b.height),
            value,if (metric) accent else ink,if (metric) 12 else 11,if (metric) Role.ACTION else Role.BODY,2)
        if (enabled) glyph(if (id.startsWith("remove")) "millennium/close" else "asteria/next",
            b.right-21,b.y+(b.height-13)/2,13,if (id.startsWith("remove")) style.alert else accent)
        outline(b,id)
    }

    fun graph(samples: Collection<Pair<BigInteger?, Long>>) {
        // Both tracks share one timestamp. Hovering either compares the same pair of actual samples.
        val selected = ProductionLayout.sampleAt(mx,my,samples.size)
        if (selected >= 0) {
            val (power,compute) = samples.elementAt(selected)
            tip = powerText(power).append("  ·  ").append(count(compute)).append(" CWU/t")
        }
        for (index in 0..1) {
            val top = 200+index*45
            val points = samples.map { if (index == 0) it.first ?: BigInteger.ZERO else it.second.toBigInteger() }
            val peak = maxOf(BigInteger.ONE, points.maxOrNull() ?: BigInteger.ZERO).toDouble()
            val color = if (index == 0) style.warm else style.good
            style.panel(g,Box(165,top,407,40),high)
            val unit = if (index==0) "EU/t" else "CWU/t"
            text(Box(175,top,57,40),Component.literal(unit),color,11,Role.ACTION)
            g.fill(241,top+32,562,top+33,line)
            for (x in 260..560 step 60) g.fill(x,top+30,x+1,top+34,line)
            points.forEachIndexed { i, value ->
                val x = 558 - (points.lastIndex-i)*5
                if (i == selected) {
                    g.fill(x,top+4,x+4,top+34,style.tint(94))
                }
                if (value.signum() > 0) {
                    val height = (value.toDouble()/peak*25).roundToInt().coerceIn(1,25)
                    val light = if (i == selected) 1f else if (i == points.lastIndex) motion.sampleLight*.45f else 0f
                    val edge = net.minecraft.util.FastColor.ARGB32.lerp(light,color,ink)
                    g.fillGradient(x,top+32-height,x+4,top+32,edge,if (high) edge else (color and 0xffffff) or 0x55000000)
                }
            }
        }
    }

    fun review(detail: Component, note: Component, parameters: Component?) {
        val sheet = Box(165,58,407,231)
        if (style == StellarStyle.MINE) sheet.plate(g,0,line) else style.panel(g,sheet,high)
        bevel(sheet,motion.sheen(0))
        glyph("millennium/verify_input",180,76,22,accent)
        paragraph(Box(213,67,342,40),detail,ink,13)
        g.fill(179,114,558,115,line)
        if (parameters != null) paragraph(Box(181,121,376,45),parameters,style.good,11)
        paragraph(Box(181,172,376,61),note,muted,11)
    }

    fun footer(hint: Component?) {
        g.fill(165,294,572,295,line)
        if (hint != null) paragraph(Box(165,297,407,23),hint,ink,10)
        text(Box(165,321,407,16),planText("keys"),muted,9,Role.LABEL)
    }

    fun tooltip() = tip
}
