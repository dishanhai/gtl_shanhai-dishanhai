package com.dishanhai.gt_shanhai.client.gui.asteria

import com.dishanhai.gt_shanhai.client.gui.millennium.plate
import com.dishanhai.gt_shanhai.client.gui.millennium.seam
import com.dishanhai.gt_shanhai.client.gui.terminal.StellarStyle
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalActionStyle
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalIcons
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography.Role
import com.dishanhai.gt_shanhai.common.machine.asteria.AsteriaLayout
import com.dishanhai.gt_shanhai.common.machine.asteria.AsteriaParallel
import com.dishanhai.gt_shanhai.common.machine.asteria.AsteriaResearch
import com.dishanhai.gt_shanhai.common.machine.asteria.AsteriaTelemetry.Flow
import com.dishanhai.gt_shanhai.common.machine.asteria.AsteriaTelemetry.Job
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea as Box
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.util.FastColor.ARGB32
import net.minecraft.world.item.ItemStack
import net.minecraftforge.fluids.FluidStack
import org.lwjgl.glfw.GLFW.GLFW_KEY_PAGE_DOWN
import org.lwjgl.glfw.GLFW.GLFW_KEY_PAGE_UP
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

private val style = StellarStyle.MINE
private val WHITE = style.text
private val VIOLET = style.accent
private val GOLD = style.warm
private val GREEN = style.good
private const val LINE = 0x547797b5
private enum class Face { PLAIN, NAV, SOFT, PRIMARY }
private fun tint(rgb: Int, alpha: Int) = (rgb and 0xffffff) or (alpha shl 24)
private val STAGES = doubleArrayOf(.05,.42,.67,.90,.97)
private fun literal(v: Any) = Component.literal(v.toString())
// Render-thread labels include BigInteger energy totals. Keep exact grouping without a Formatter per readout.
private val integers = NumberFormat.getIntegerInstance(Locale.ROOT)
private fun num(v: Number) = integers.format(v)
private fun jobName(id: ResourceLocation): Component = when (id.toString()) {
    "gt_shanhai:asteria_mining/auriferous_asteroid" -> tr("gold")
    "gt_shanhai:asteria_mining/platinum_core" -> tr("platinum")
    else -> if (id.namespace == "gt_shanhai" && id.path.startsWith("asteria_mining/"))
        com.dishanhai.gt_shanhai.client.gui.terminal.planRecipe(id.toString())
        else literal(id.path.substringAfterLast('/').replace('_', ' '))
}

/** Retain translatable components for the current menu sample, never baked text or a translated string. */
internal class CatalogLabel(job: Job) {
    val id = "r" + job.id()
    val name = jobName(job.id())
    val modeName = mode(job.mode())
    private val watts = num(job.eut())
    val power = literal("$watts EU/t")
    val duration = literal("${job.duration()} t")
    val entry = tr("entry",name,watts,job.duration())
    val hint = entry.copy().append("\n").append(literal(job.id()))
}

internal class ConsoleFrame(private val s: MiningConsole, private val l: ConsoleLayout, private val g: GuiGraphics,
                            private val mx: Double, private val my: Double) {
    private val font = Minecraft.getInstance().font
    private val high = s.contrast || UiPreferences.configured().highContrast()
    private val muted = if (high) WHITE else style.muted
    private val d = s.data
    private val job = s.observed
    private val phase = tr(d?.phase() ?: "sync")
    private val partIcons = listOf("ring","main","tilt","mine","bridge")
    private val main = l.main
    private val motion = s.motion
    private val reduced = s.frozen
    private var inDialog = false
    var tip: Component? = null

    private fun panel(b: Box) {
        // A single fill preserves the sky. Stacking a second full-size shadow darkens it twice.
        style.panel(g,b,high)
        if (!high) g.fill(b.x+6,b.y,b.right-6,b.y+1,0x40e2edff)
    }

    private fun rule(b: Box, y: Int) = g.fill(b.x+10,y,b.right-10,y+1,LINE)

    private fun signal() = when (d?.phase()) {
        "working" -> GREEN
        "idle" -> if (d.reason() == null) VIOLET else GOLD
        "unformed" -> style.alert
        else -> GOLD
    }

    private fun text(b: Box, label: Component, em: Int = 11, color: Int = WHITE,
                     center: Boolean = false, bold: Boolean = false, right: Boolean = false) {
        val role = if (bold) Role.ACTION else Role.BODY
        var size = em
        while (size > 10 && s.letters.width(font, label, size, role) > b.width) size--
        val spare = if (center || right) maxOf(0, b.width - s.letters.width(font, label, size, role)) else 0
        val x = b.x + if (right) spare else spare / 2
        if (s.letters.draw(g,font,label,x,b.y+(b.height-size)/2,b.right-x,size,color,role) &&
            b.contains(mx,my)) tip = label
    }

    private fun icon(id: String, b: Box, color: Int, size: Int = 13) {
        val x = b.x + (b.width-size)/2
        val y = b.y + (b.height-size)/2
        if (!TerminalIcons.drawIfPresent(g,"asteria/$id",x,y,size,color,l.scale) &&
            !TerminalIcons.drawIfPresent(g,"millennium/$id",x,y,size,color,l.scale))
            TerminalIcons.drawIfPresent(g,id,x,y,size,color,l.scale)
    }

    /** Keep the unit visible. For an oversized integer use the terminal's scientific notation
     * with its exact, grouped value on hover. No conversion through floating point. */
    private fun reading(b: Box, value: Number?, unit: String, size: Int, ink: Int, center: Boolean = false) {
        if (value == null) return text(b,literal("—"),size,muted,center,true,!center)
        val number = literal(num(value))
        val suffix = literal(unit)
        val tail = if (unit.isEmpty()) 0 else s.letters.width(font,suffix,10,Role.BODY) + 4
        val width = b.width - tail
        var em = size
        while (em > 10 && s.letters.width(font,number,em,Role.ACTION) > width) em--
        val digits = s.letters.width(font,number,em,Role.ACTION)
        val compact = digits > width
        val end = b.right - tail - if (center && !compact) (width-digits)/2 else 0
        val y = b.y + (b.height-em)/2
        if (compact) s.letters.draw(g,font,literal(value),b.x,y,width,em,ink,Role.FIGURE)
        else s.letters.draw(g,font,number,end-digits,y,digits,em,ink,Role.ACTION)
        if (tail > 0) text(Box(end+4,y+em-10,tail-4,10),suffix,10,muted)
        if (compact && b.contains(mx,my)) tip = if (unit.isEmpty()) number else number.copy().append(" $unit")
    }

    private fun button(b: Box, id: String, label: Component = tr(id), glyph: String? = null,
                       selected: Boolean = false, only: Boolean = false, active: Boolean = true,
                       color: Int = WHITE, intent: String = id, face: Face = Face.PLAIN, em: Int = 11,
                       run: () -> Unit) {
        val enabled = active && (s.dialog == null || inDialog) && b.right <= l.w
        val hover = b.contains(mx,my) && (s.dialog == null || inDialog)
        val focus = enabled && s.keyboard == id
        val down = enabled && hover && s.pressed == id
        val feedback = motion.touch.value(id, enabled && hover || focus, down)
        val pulse = if (enabled) motion.impulse(id) else 0f
        val light = if (enabled) maxOf(pulse, feedback.coerceAtMost(1f)) else 0f
        val primary = face == Face.PRIMARY && active
        val ink = when {
            primary -> style.base
            selected && !active && face != Face.PRIMARY -> GREEN
            !active -> if (high) muted else 0xffb7c6d9.toInt()
            selected -> if (face == Face.NAV) WHITE else VIOLET
            light > .5f && color == muted -> WHITE
            else -> color
        }
        if (enabled) s.targets += MiningConsole.Target(id,b,label,run,intent)
        val fill = when {
            primary && down -> GOLD
            primary -> ARGB32.lerp(pulse, ARGB32.lerp(light,VIOLET,WHITE), GOLD)
            down -> 0xe241416b.toInt()
            selected && face != Face.NAV && face != Face.PRIMARY -> tint(0x414465,155+(58*light).roundToInt())
            // Keep the resting face even on the last non-zero spring sample.
            face == Face.SOFT && active -> ARGB32.lerp(light,0x98323d57.toInt(),0xe54b547c.toInt())
            light > 0 -> tint(0x373e5c,(182*light).roundToInt())
            face == Face.SOFT || face == Face.PRIMARY -> 0x88040a12.toInt()
            else -> 0
        }
        val edge = when {
            focus -> GOLD
            high && (selected || face == Face.SOFT) -> WHITE
            down && !primary -> VIOLET
            face == Face.SOFT && active -> ARGB32.lerp(light,0x376e8eab, tint(VIOLET,180))
            light > 0 && !primary -> tint(VIOLET,(150*light).roundToInt())
            else -> 0
        }
        if (fill != 0 || edge != 0) b.plate(g,fill,edge)
        if (!primary && (light > .03f || down)) {
            // Spread from the contact point, including keyboard activation at the centre.
            val anchor = if (hover && !focus) mx.toFloat().coerceIn(b.x+5f,b.right-5f) else b.x+b.width*.5f
            val extent = if (down || pulse>0f) 1f else light*.72f
            val left = (anchor + (b.x+5-anchor)*extent).roundToInt()
            val right = (anchor + (b.right-5-anchor)*extent).roundToInt()
            g.fill(left,b.y+1,right,b.y+2,tint(if (down || pulse>0f) GOLD else WHITE,
                if (down) 235 else (light*155).roundToInt()))
        }
        val pressure = if (down && motion.touch.animatePress) 1f else pulse
        val lift = if (motion.touch.animateHover) feedback.coerceAtMost(1f) else 0f
        val shift = pressure - lift * (1f - pressure) * .8f
        val strong = selected || primary
        val group = glyph != null && !only && (primary || face == Face.SOFT) && b.width < 230
        val inset = if (!group) 0 else maxOf(0,(b.width-20-s.letters.width(font,label,em,
            if (strong) Role.ACTION else Role.BODY))/2-6)
        val pad = if (glyph == null) 4 else if (face == Face.NAV) 30 else 26
        if (shift != 0f) g.pose().pushPose()
        try {
            if (shift != 0f) g.pose().translate(0f,shift,0f)
            if (glyph != null) icon(glyph,if (only) b else b.moved(inset,0).copy(width=pad),ink,
                if (face == Face.NAV) 14 else 13)
            if (!only) text(Box(b.x+inset+pad,b.y,b.width-inset-pad-4,b.height),label,em,ink,glyph == null,strong)
        } finally {
            if (shift != 0f) g.pose().popPose()
        }
        if (hover && only) tip = label
        if (focus) TerminalActionStyle.focus(g, b.x, b.y, b.width, b.height, 5f)
    }

    private fun title(b: Box, key: String, glyph: String) {
        icon(glyph,Box(b.x+11,b.y+2,15,28),VIOLET,14)
        text(Box(b.x+31,b.y+2,b.width-41,28),tr(key),12,WHITE,bold=true)
    }

    fun paint(model: Boolean, ringPhase: Float) {
        if (!s.wide) {
            chrome()
            if (s.observing) observation()
            else {
                if (motion.drawer.value > 0) {
                    inspector()
                    l.side.seam(g,true,motion.drawer.value)
                }
                if (s.page.scene) meters() else if (s.page == Page.PARALLEL) research() else details()
            }
        }
        if (s.wide || s.page.scene) {
            tools()
            if (!model || s.focus == 3 && ringPhase >= .855f) {
                val message = Box(main.x+main.width/2-89,l.scene.y+l.scene.height/2-14,178,29)
                if (!model) {
                    panel(message)
                    text(message,tr("no_model"),12,GOLD,true)
                } else button(message,"depleted",face=Face.PRIMARY) { job?.let { s.preview(it,.42) } }
            }
        }
        if (s.dialog != null || motion.dialogReveal > 0f) {
            // Item models and bold glyphs write depth above the page. Keep the scrim and
            // dialog together above them, below the native tooltip at z=400.
            g.flush()
            g.pose().translate(0f, 0f, 300f)
            g.fill(0,0,l.w,l.h,tint(style.base,((if (high) 235 else 171) * motion.dialogReveal).roundToInt()))
            s.dialog?.let(::modal)
        }
        s.note?.let(::notice)
    }

    private fun notice(label: Component) {
        val color = when (s.noteKey) {
            "accepted" -> GREEN
            "pending" -> VIOLET
            "rejected" -> style.alert
            else -> GOLD
        }
        val glyph = when (s.noteKey) {
            "accepted" -> "yes"
            "pending", "timeout" -> "clock"
            else -> "diagnostics"
        }
        val reveal = motion.notice.frame(s.noteSequence,motion.millis,reduced)
        val w = (s.letters.width(font,label,11,Role.BODY)+46).coerceIn(182,l.w-32)
        val bottom = if (s.page.scene && !s.wide) main.bottom-82 else l.h-56
        val box = Box((l.w-w)/2,bottom-30+(6*(1f-reveal)).roundToInt(),w,30)
        box.plate(g,style.base,if (high) color else tint(color,140))
        icon(glyph,box.copy(x=box.x+7,width=20),color)
        text(box.copy(x=box.x+30,width=box.width-39),label,11,if (high) WHITE else color,true)
    }

    private fun chrome() {
        val top = Box(12,10,l.w-24,44)
        panel(top)
        if (!s.entrance.active) icon("ring",l.emblem,GOLD,l.emblem.width)
        val statusX = l.w - 366
        val width = statusX-69
        val name = Component.translatable("block.gt_shanhai.asteria")
        val titleWidth = minOf(width*2/3,s.letters.width(font,name,15,Role.ACTION)+3)
        text(Box(59,13,titleWidth,21),name,15,WHITE,bold=true)
        val mark = 59 + titleWidth
        g.fill(mark+5,18,mark+6,29,LINE)
        text(Box(mark+14,13,width-titleWidth-14,21),s.page.label,12,VIOLET,bold=true)
        text(Box(59,34,49,15),literal("ASTERIA"),10,GOLD,bold=true)
        text(Box(110,34,width-51,15),literal(s.machine.pos.toShortString()+"    ·    ").append(
            tr(d?.front()?.serializedName ?: "sync")),10,muted)
        val state = Box(statusX,18,220,28)
        val signal = signal()
        val changed = motion.phase.frame(d?.phase(),motion.millis,reduced)
        state.plate(g,tint(style.base,85),tint(signal,90+(changed*120).roundToInt()))
        val current = d?.let { mode(it.job()?.mode() ?: it.mode()) } ?: tr("sync")
        button(state,"status",phase.copy().append("   ·   ").append(current),
            "control",color=signal,em=12) { s.open(Page.CONTROL) }
        // This control always describes the machine, even while the inspector plays a local example.
        d?.job()?.takeIf { it.duration() > 0 && it.progress() >= 0 }?.let { live ->
            val left = state.x + 9
            val right = state.right - 9
            val head = left + ((right-left).toLong()*minOf(live.progress(),live.duration())/live.duration()).toInt()
            g.fill(left,state.bottom-3,right,state.bottom-2,LINE)
            if (head>left) g.fill(left,state.bottom-3,head,state.bottom-2,signal)
        }
        g.fill(l.w-141,22,l.w-140,42,LINE)
        listOf("prefs" to "settings","panel" to "terminal","wide" to "fullscreen","close" to "close").forEachIndexed { i,(key,ic) ->
            button(Box(l.w-135+i*29,18,28,28),key,glyph=ic,only=true) {
                when (i) { 0 -> s.dialog="prefs"; 1 -> s.shown=false; 2 -> s.wide=true; else -> s.host.onClose() }
            }
        }
        val rail = l.navigation
        panel(rail)
        title(rail,"nav","menu")
        if (s.letters.width(font,tr("nav"),12,Role.ACTION) <= rail.width-65) text(Box(rail.right-32,rail.y+2,22,28),
            literal("0${s.page.ordinal+1}"),11,GOLD,right=true)
        for (i in intArrayOf(2,5)) rule(rail,l.tab(i).y-5)
        val selected = l.tab(s.page.ordinal)
        val lens = motion.nav.frame(selected, reduced, motion.now)
        // Only the narrow marker may cross unrelated pages. The destination owns the label immediately.
        if (!motion.nav.moving) style.selection(g,selected,high)
        else {
            for (i in Page.entries.indices) {
                val cell = l.tab(i)
                val weight = motion.nav.weight(cell)
                if (weight > 0f) cell.plate(g,tint(VIOLET,(35*weight).roundToInt()),
                    if (high && cell == selected) VIOLET else 0)
            }
            style.marker(g,lens)
        }
        Page.entries.forEachIndexed { i,page ->
            val b = l.tab(i)
            button(b,"nav$i",page.label,page.icon,page==s.page,color=muted,face=Face.NAV,
                em=12) { s.open(page) }
        }
        if (s.observing) return
        val dock = l.dock
        panel(dock)
        val local = s.replay != null
        val running = if (local) s.playing else d?.enabled()==true
        val action = if (running) "pause" else "resume"
        val keys = listOf(action, "recipes", "log", "mode")
        keys.forEachIndexed { i,key ->
            val playback = i==0 && local
            val label = if (playback) tr(if (s.playing) "stop" else "continue") else tr(key)
            val id = if (playback) "dockReplay" else "dock$i"
            button(l.dockAction(i),id,
                label,listOf(action,"recipe","log","io")[i],selected=i==0,active=i!=0 || playback || canSend(),
                intent=if (i==0) "$id:$action" else id,face=if (i==0) Face.PRIMARY else Face.PLAIN) {
                when(i) { 0 -> if (playback) { if (s.replay != null && s.playing == running) s.play() }
                              else if (s.data?.enabled() == running) s.send(action)
                    1 -> { s.selected=null; s.open(Page.MINING) }
                    2 -> s.open(Page.LOG); else -> s.dialog="mode" }
            }
        }
        val help = Box(12,dock.y,32,32)
        val inspect = Box(l.w-44,dock.y,32,32)
        panel(help)
        panel(inspect)
        button(help,"help",glyph="key",only=true) { s.dialog="help" }
        button(inspect,"inspector",glyph=if(s.inspector)"inspector_hide" else "inspector_show",only=true) {
            s.inspector=!s.inspector
        }
        if (s.replay!=null) {
            val back = Box(49,dock.y,86,32)
            panel(back)
            button(back,"live",glyph="back",color=GOLD) { s.live() }
        }
    }

    private fun tools() {
        val x=main.x
        val y=main.y
        val left=Box(x,y,if (s.observing) main.width-136 else if (main.width>=391) minOf(310,main.width-136) else 181,27)
        panel(left)
        button(Box(x+2,y+1,24,24),"reset",glyph="reset_view",only=true) { s.focusPart(s.focus) }
        button(Box(x+27,y+1,24,24),"spin",glyph="orbit",only=true,selected=s.camera.spin && !reduced,active=!reduced) {
            s.camera.spin=!s.camera.spin
        }
        fun cell(i: Int) = if (s.observing) l.observationPart(i) else l.part(i)
        val lens = motion.part.frame(cell(s.focus), reduced, motion.now)
        partIcons.forEachIndexed { i,ic ->
            button(cell(i),if (s.observing) "obsPart$i" else "part$i",tr("part$i"),ic,
                only=!s.observing,selected=i==s.focus) { s.focusPart(i) }
        }
        g.fill(lens.x+4,lens.bottom-1,lens.right-4,lens.bottom,GOLD)
        if (!s.observing && left.width >= 255) {
            g.fill(left.x+181,y+5,left.x+182,y+22,LINE)
            text(Box(left.x+187,y+1,left.width-192,25),tr("part${s.focus}"),11,WHITE,true,true)
        }
        val r=main.right-128
        panel(Box(r,y,128,26))
        button(Box(r+2,y+1,24,24),"minus",glyph="zoom_out",only=true) { s.changeZoom(-.1f) }
        button(Box(r+27,y+1,45,24),"zoom",literal("${(s.camera.shown.zoom*100).roundToInt()}%")) { s.camera.resetZoom() }
        button(Box(r+73,y+1,24,24),"plus",glyph="zoom_in",only=true) { s.changeZoom(.1f) }
        button(Box(r+99,y+1,26,24),"immersive",tr(if(s.wide)"back" else "wide"),
            if (s.wide) "exit_fullscreen" else "observe",only=true) { s.wide=!s.wide }
        val guide = Box(main.x,main.bottom - if (s.wide || s.observing) 24 else 73,main.width,22)
        val active = s.pressed == "@model"
        if (s.wide || active || (if (s.observing) s.inspector else l.gesture.contains(mx,my) && s.dialog == null)) {
            val label = if (active) literal("${s.camera.shown.yaw.roundToInt()}°  /  ${s.camera.shown.pitch.roundToInt()}°")
                else tr(if (s.focus == 3) "restore_array" else "gesture")
            val strip = guide.copy(width=minOf(guide.width, s.letters.width(font,label,10,Role.BODY)+22))
            strip.plate(g,tint(style.base,215),LINE)
            text(strip,label,10,if (active) GOLD else muted,true)
        }
    }

    private fun observation() {
        val scene = l.scene
        val eye = s.camera.shown
        val presets = Box(scene.x,scene.y+10,78,84)
        panel(presets)
        for (i in 0..2) {
            button(Box(presets.x+3,presets.y+3+i*26,72,25),"angle$i",selected=s.camera.angle==i) {
                s.camera.preset(i)
            }
        }
        if (s.inspector) {
            val pose = Box(scene.right-116,scene.y+10,116,26)
            panel(pose)
            text(pose,literal("${eye.yaw.roundToInt()}°  /  ${eye.pitch.roundToInt()}°"),11,GOLD,true)
            // Five stage shortcuts remain independent of GT's live batch.
            val guide = Box(scene.right-106,scene.y+47,106,135)
            val source = job ?: s.sample(s.samples())
            if (source != null) {
                panel(guide)
                STAGES.forEachIndexed { i,at ->
                    val b = Box(guide.x+3,guide.y+3+26*i,100,25)
                    button(b,"jump$i",tr("jump$i"),selected=s.replay!=null && kotlin.math.abs(s.fraction-at)<.005) {
                        s.preview(source,at)
                    }
                    if (b.contains(mx,my)) tip=tr("step$i")
                }
            }
        }
        val b = l.timeline
        panel(b)
        val source = job ?: s.sample(s.samples())
        val play = Box(b.x+6,b.y+9,32,32)
        button(play,"play",tr(if(s.playing)"stop" else "play"),if(s.playing)"pause" else "resume",
            selected=true,only=true,active=source!=null,face=Face.PRIMARY) { s.play(source) }
        val seek = l.seek
        if (source == null) {
            text(Box(seek.x,b.y,seek.width,b.height),tr(if (d==null) "sync" else "no_recipe"),12,muted)
            button(Box(b.right-105,b.y+11,98,29),"viewBack",tr("home"),"back") { s.open(Page.HOME) }
            return
        }
        val head = tr(if (s.replay != null) "preview" else if (job != null) "batch" else "example")
        head.append("    ·    ").append(jobName(source.id()))
        text(Box(seek.x,b.y+3,seek.width-178,19),head,11,if (s.replay!=null) GOLD else VIOLET,bold=true)
        val ticks = source.duration()
        text(Box(seek.right-176,b.y+3,176,19),literal("${(s.fraction*ticks).roundToInt()} / $ticks t"),11,WHITE,true)
        val bar = seek.y+7
        g.fill(seek.x,bar,seek.right,bar+3,LINE)
        val cursor = seek.x + (seek.width*s.fraction).roundToInt()
        g.fill(seek.x,bar,cursor,bar+3,VIOLET)
        for (i in 0..40) {
            val x = seek.x + (seek.width*i/40f).roundToInt()
            g.fill(x,bar+4,x+1,bar+if (i%4==0) 10 else 6,if (x<=cursor) VIOLET else LINE)
        }
        for (stage in STAGES) {
            val at = seek.x + (seek.width*stage).roundToInt()
            g.fill(at-1,bar-2,at+1,bar+5,if (at<=cursor) WHITE else VIOLET)
        }
        g.fill(cursor-2,bar-3,cursor+2,bar+6,GOLD)
        if (seek.contains(mx,my) || s.pressed=="@seek") {
            val x = mx.roundToInt().coerceIn(seek.x,seek.right)
            g.fill(x-1,bar-4,x+1,bar+11,WHITE)
            tip=tr("scrub").append("  ${(l.fraction(mx)*ticks).roundToInt()} t")
        }
        button(Box(b.right-105,b.y+11,98,29),"viewBack",tr(if(s.replay!=null)"live" else "home"),"back") {
            if (s.replay!=null) s.live() else s.open(Page.HOME)
        }
    }

    private fun meters() {
        val b = Box(main.x,main.bottom-46,main.width,46)
        panel(b)
        val local = s.replay != null
        val progress = job?.let { (s.fraction*it.duration()).roundToInt() } ?: 0
        val power = when {
            local -> job?.eut()
            d == null -> null
            d.phase() != "working" -> 0L
            else -> d.job()?.eut()
        }
        fun meter(i: Int, key: String, glyph: String, value: Number?, unit: String, ink: Int) {
            val x = b.x+i*b.width/4
            val title = tr(key)
            val tw = s.letters.width(font,title,10,Role.BODY)
            val badge = tw+19 <= b.width/4
            if (i!=0) g.fill(x,b.y+8,x+1,b.bottom-8,LINE)
            if (badge) icon(glyph,Box(x+(b.width/4-tw-15)/2,b.y+5,12,16),ink,11)
            val pad = if (badge) 15 else 0
            text(Box(x+pad,b.y+4,b.width/4-pad,16),title,10,muted,true)
            reading(Box(x+4,b.y+20,b.width/4-8,22),value,unit,16,ink,true)
        }
        meter(0,if (local) "replay_power" else "power","bolt",power,"EU/t",GOLD)
        if (job == null) {
            meter(1,"work_ticks","clock",d?.miningTicks(),"t",VIOLET)
            meter(2,"deliveries","box",d?.parallel()?.delivered(),"",GREEN)
        } else {
            meter(1,if (local) "replay_left" else "remain","clock",job.duration()-progress,"t",VIOLET)
            meter(2,if (local) "replay_cost" else "cost","resources",
                job.eut().toBigInteger()*progress.toBigInteger(),"EU",WHITE)
        }
        val points = d?.parallel()?.delivered()?.let { delivered ->
            s.researchMask.takeIf { it >= 0 }?.let { mask ->
                AsteriaResearch.points(delivered,mask).takeIf { it >= 0 }
            }
        }
        meter(3,"research_points","bolt",points,"",GOLD)
    }

    private fun inspector() {
        val b=l.side
        val x=b.x+10
        val w=b.width-20
        if (s.page==Page.STRUCTURE) {
            panel(b)
            title(b,"structure","structure")
            partIcons.forEachIndexed { i,ic ->
                button(Box(x,b.y+34+i*32,w,30),"partRow$i",tr("part$i"),ic,selected=i==s.focus) { s.focusPart(i) }
            }
            text(Box(x,b.y+193,w,22),tr("size${s.focus}",AsteriaLayout.PORT_COUNT),12,GOLD)
            wiring(b)
            return
        }
        val top = b.copy(height=146)
        val middle = b.copy(y=b.y+154,height=104)
        val rings = b.copy(y=b.y+266,height=b.height-266)
        panel(top)
        panel(middle)
        panel(rings)
        if (s.page == Page.IO) {
            // A selected example may have nothing in common with the active batch.
            title(top,"batch","target")
            text(Box(x,b.y+33,w,23),d?.job()?.let { jobName(it.id()) } ?: phase,15,signal(),bold=true)
            text(Box(x,b.y+58,w,20),d?.reason() ?: d?.let { mode(it.job()?.mode() ?: it.mode()) } ?: tr("sync"),11,muted)
            button(Box(x,b.y+86,w,29),"io-play",tr("play"),"resume",face=Face.SOFT,
                active=s.detail!=null,color=VIOLET) { s.playDetail() }
            text(Box(x,b.y+119,w,20),tr("local_only"),10,muted,true)
            title(middle,"parallel","bolt")
            val p = d?.parallel()
            for (i in 0..1) {
                val slot = Box(x+w*i/2,middle.y+31,w/2,18)
                if (i>0) g.fill(slot.x,slot.y,slot.x+1,slot.y+41,LINE)
                text(slot,tr(if (i==0) "base_parallel" else "paid_parallel"),10,muted,true)
                reading(slot.moved(0,18),if (i==0) p?.base() else p?.lanes()?.takeIf { it>0 },"",15,
                    if (i==0) WHITE else GOLD,true)
            }
            button(Box(x,middle.bottom-29,w,25),"io-research",tr("all"),"next",color=VIOLET) { s.open(Page.PARALLEL) }
        } else {
            title(top,if (s.replay!=null) "preview" else "batch","target")
            if (job == null) idle(b) else batch(b,job)
        }
        title(rings,"rings","ring")
        for (i in 0..1) {
            val row = Box(x-4,rings.y+30+i*27,w+8,25)
            button(row,"ring$i",glyph=partIcons[i+1],selected=s.focus==i+1 && s.page.scene,color=muted) {
                if (!s.page.scene) s.open(Page.VIEW)
                s.focusPart(i+1)
            }
        }
        val diagnostic = Box(x,rings.bottom-34,w,26)
        button(diagnostic,"diagnose",phase,"diagnostics",color=signal(),face=Face.SOFT) { s.open(Page.DIAG) }
        icon("next",diagnostic.copy(x=diagnostic.right-24,width=20),signal(),11)
    }

    private fun wiring(b: Box) {
        val x = b.x+10
        val w = b.width-20
        text(Box(x,b.y+219,w,20),tr("schematic",AsteriaLayout.PORT_COUNT),12,WHITE,bold=true)
        val cols = AsteriaLayout.PANEL_WIDTH
        val rows = AsteriaLayout.PANEL_HEIGHT
        val step = w/cols
        for (row in 0 until rows) for (col in 0 until cols) {
            val cell = Box(x+col*step+(w-step*cols)/2,b.y+244+row*14,step-2,12)
            val controller = col==cols/2 && row==rows/2
            val raised = AsteriaLayout.panelOffset(col,row)>0
            val color = if (controller) GOLD else if (raised) GREEN else VIOLET
            cell.plate(g, (color and 0xffffff) or 0x30000000, color)
            if (controller) icon("target",cell,color,10)
            if (raised) g.fill(cell.x+5,cell.y+3,cell.right-5,cell.y+5,color)
            if (cell.contains(mx,my)) tip = if (controller) Component.translatable("block.gt_shanhai.asteria")
                else tr(if (raised) "raised" else "socket")
        }
        listOf("sides","vertical","fill","deck").forEachIndexed { i,key ->
            text(Box(x,b.y+289+i*22,w,21),tr(key),11,if (i==3) GOLD else muted)
        }
    }

    private fun idle(b: Box) {
        val x = b.x+10
        val w = b.width-20
        val samples = s.samples()
        val sample = s.sample(samples)
        text(Box(x,b.y+32,w,22),if (d == null || !d.formed()) phase else tr("none"),15,WHITE,bold=true)
        text(Box(x,b.y+55,w,19),d?.reason() ?: tr("local_only"),11,if (d?.reason()!=null) GOLD else muted)
        button(Box(x,b.y+81,w,29),"play",tr("play"),"resume",active=sample!=null,
            color=VIOLET,face=Face.SOFT,intent="play:${sample?.id()}") { s.play(sample) }
        val sampleName = sample?.let { jobName(it.id()) } ?: tr(if (d==null) "sync" else "no_recipe")
        text(Box(x,b.y+115,w,21),sampleName,11,muted,true)
        val out = Box(b.x,b.y+154,b.width,104)
        title(out,"sample","box")
        if (sample!=null) {
            val index = samples.indexOf(sample)+1
            val flash = motion.sample.frame(index,motion.millis,reduced)
            if (flash > 0f) {
                val reach = ((w-8)*(1f-flash)).roundToInt()
                g.fill(x+4,out.y+29,x+4+reach,out.y+30,tint(GOLD,(flash*210).roundToInt()))
            }
            text(Box(out.right-57,out.y+2,47,28),literal("$index / ${samples.size}"),10,GOLD,right=true)
        }
        if (sample!=null && sample.outputs().isNotEmpty()) {
            sample.outputs().take(2).forEachIndexed { i,f -> flow(Box(x+i*96,out.y+32,92,37),f) }
        } else text(Box(x,out.y+31,w,38),tr(if (d==null) "sync" else if (sample==null) "no_recipe" else "partial"),10,muted,true)
        button(Box(x,out.y+73,28,24),"samplePrev",tr("prev"),"back",only=true,active=samples.size>1,face=Face.SOFT) { s.cycle(-1) }
        button(Box(x+30,out.y+73,w-60,24),"all",tr(if (sample==null) "recipes" else "all"),
            color=VIOLET,intent="all:${sample?.id()}") {
            s.selected=sample
            s.open(if (sample==null) Page.MINING else Page.IO)
        }
        button(Box(b.right-38,out.y+73,28,24),"sampleNext",tr("more"),"next",only=true,active=samples.size>1,face=Face.SOFT) { s.cycle(1) }
    }

    private fun batch(b: Box, job: Job) {
        val x=b.x+10
        val w=b.width-20
        button(Box(x,b.y+31,w,29),"details",jobName(job.id()),"mine",color=VIOLET,em=13) {
            s.open(Page.VIEW); s.focusPart(3)
        }
        val queued = s.replay == null && d != null && job.mode() != d.mode()
        val batch = if (queued) tr("next",mode(d!!.mode())) else mode(job.mode())
        text(Box(x,b.y+60,w,16),batch,10,if (queued) GOLD else muted)
        text(Box(x,b.y+78,w-64,18),tr(when { s.fraction>=.855f -> "transport"; s.fraction>.08f -> "breakup"; else -> "cut" }),11,WHITE)
        text(Box(b.right-73,b.y+75,62,20),literal(String.format(Locale.ROOT,"%.1f%%",s.fraction*100)),16,VIOLET,bold=true,right=true)
        val seek=l.seek
        button(Box(x-4,seek.y-2,25,21),"play",tr(if(s.playing)"stop" else "play"),
            if(s.playing)"pause" else "resume",only=true) { s.play() }
        val bar=seek.y+7
        g.fill(seek.x,bar,seek.right,bar+4,LINE)
        val cursor=seek.x+(s.fraction*seek.width).roundToInt()
        g.fill(seek.x,bar,cursor,bar+4,VIOLET)
        g.fill(cursor-2,bar-2,cursor+2,bar+6,WHITE)
        if (seek.contains(mx,my) || s.pressed=="@seek") {
            val hover = l.fraction(mx)
            val mark = seek.x + (hover * seek.width).roundToInt()
            g.fill(mark-1,bar-4,mark+1,bar+8,GOLD)
            tip=tr("scrub").append("  ${(hover*job.duration()).roundToInt()} t")
        }
        text(Box(x,b.y+116,w,21),literal("${(s.fraction*job.duration()).roundToInt()} / ${job.duration()} t"),11,muted)
        val out=Box(b.x,b.y+154,b.width,104)
        title(out,"output","box")
        job.outputs().take(2).forEachIndexed { i,f -> flow(Box(x+i*96,out.y+32,92,37),f) }
        button(Box(x,out.y+73,w,24),"all",glyph="io") { s.selected=null; s.open(Page.IO) }
    }

    private fun flow(b: Box, f: Flow) {
        b.plate(g,tint(style.base,if (b.contains(mx,my)) 162 else 87))
        val fluid=if (f.kind()=="fluid") FluidStack(BuiltInRegistries.FLUID.get(f.id()),1000) else null
        val stack=ItemStack(fluid?.fluid?.bucket ?: BuiltInRegistries.ITEM.get(f.id()))
        val name=fluid?.displayName ?: stack.hoverName
        if (!stack.isEmpty) g.renderItem(stack,b.x+5,b.y+(b.height-16)/2)
        val amount=if(fluid!=null) num(f.amount())+" mB" else "× "+num(f.amount())
        val label=literal(amount)
        if (!f.consumed()) label.append("  ").append(tr("kept"))
        if (f.circuit()>=0) label.append(" #${f.circuit()}")
        text(Box(b.x+25,b.y+3,b.width-29,14),name,10,muted)
        text(Box(b.x+25,b.y+17,b.width-29,15),label,12,WHITE,bold=true)
        if (b.contains(mx,my)) tip=name.copy().append("  ").append(label)
    }

    private fun canSend() = d?.canControl()==true && s.pending==0

    private fun research() {
        panel(main)
        val p = d?.parallel() ?: return text(main,tr("sync"),12,muted,true)
        val content = main.inset(12)
        val x = content.x
        val y = content.y
        val w = content.width
        val mask = s.researchMask
        if (mask < 0) return text(main,tr("research.unavailable"),12,muted,true)
        val nodes = AsteriaResearch.NODES
        val delivered = p.delivered()
        val points = AsteriaResearch.points(delivered,mask)
        val selected = s.researchNode.takeIf { it in nodes.indices }
            ?: nodes.indices.firstOrNull { AsteriaResearch.available(mask,delivered,it) }
            ?: nodes.indices.firstOrNull { !AsteriaResearch.active(mask,it) } ?: nodes.lastIndex
        val n = nodes[selected]
        fun title(i: Int) = tr("research." + nodes[i].id())
        val owned = AsteriaResearch.active(mask,selected)
        val available = AsteriaResearch.available(mask,delivered,selected)
        val nodeTint = if (owned) GREEN else if (available) GOLD else muted
        val safePoints = maxOf(0,points)
        val spent = (delivered-safePoints).coerceAtLeast(0)
        val researched = nodes.indices.count { AsteriaResearch.active(mask,it) }

        // The balance card keeps the upgrade currency visible before the graph is inspected.
        text(Box(x,y,w-110,24),tr("research.title"),15,WHITE,bold=true)
        text(Box(x+w-108,y,108,24),tr("research.progress",researched,nodes.size),11,VIOLET,right=true)
        val wallet=Box(x,y+29,w,54)
        wallet.plate(g,tint(style.base,150),tint(GOLD,105))
        icon("bolt",wallet.copy(width=26),GOLD,15)
        text(Box(wallet.x+29,wallet.y+5,112,15),tr("research.available"),10,muted,bold=true)
        reading(Box(wallet.x+29,wallet.y+18,112,27),safePoints,"",22,GOLD)
        val statWidth=(wallet.width-150)/3
        listOf(
            Triple("research.spent",spent,VIOLET),
            Triple("research.delivered",delivered,GREEN),
            Triple("research.base",s.researchBase,WHITE)
        ).forEachIndexed { i,(key,value,ink) ->
            val stat=Box(wallet.x+150+i*statWidth,wallet.y+7,statWidth,40)
            if (i>0) g.fill(stat.x-1,stat.y+2,stat.x,stat.bottom-2,LINE)
            text(stat.copy(height=15),tr(key),9,muted,true)
            reading(stat.copy(y=stat.y+15,height=22),value,"",13,ink,true)
        }
        val frontier = nodes.withIndex().filter { !AsteriaResearch.active(mask,it.index) &&
            (mask and it.value.parents()) == it.value.parents() }.minByOrNull { it.value.cost() }
        val required = frontier?.let { maxOf(0,it.value.cost()-safePoints) } ?: 0
        val progress = frontier?.let { (safePoints.toDouble()/it.value.cost()).coerceIn(0.0,1.0) } ?: 1.0
        val milestone=Box(x,y+88,w,18)
        val milestoneText = frontier?.let { tr("research.next",title(it.index),num(required)) } ?: tr("research.complete")
        text(milestone,milestoneText,10,if(frontier==null) GREEN else muted)
        g.fill(x,milestone.bottom-2,x+w,milestone.bottom,LINE)
        g.fill(x,milestone.bottom-2,x+(w*progress).roundToInt(),milestone.bottom,GOLD)

        val graph=Box(x,y+112,w,92)
        text(Box(graph.x,graph.y,graph.width,14),tr("research.graph"),10,muted,bold=true)
        // Two specialist tracks converge, then split into late specialization before the resonance bus.
        fun cell(i: Int): Box {
            val gap=4
            val span=(graph.width-gap*4)/5
            val column=when(i){0,1->0;2,3->1;4,5->2;6,7->3;else->4}
            val row=when(i){0,2,4,6->0;1,3,5,7->1;else->0}
            val top=graph.y+17+row*42+if(i==8)21 else 0
            return Box(graph.x+column*(span+gap),top,span,34)
        }
        for (i in nodes.indices) for (parent in 0 until i) {
            if (nodes[i].parents() and (1 shl parent) == 0) continue
            val a=cell(parent); val b=cell(i); val mid=(a.right+b.x)/2
            val ay=a.y+a.height/2; val by=b.y+b.height/2
            val ink=if (AsteriaResearch.active(mask,parent)) VIOLET else LINE
            g.fill(a.right,ay,mid+1,ay+1,ink)
            g.fill(mid,minOf(ay,by),mid+1,maxOf(ay,by)+1,ink)
            g.fill(mid,by,b.x,by+1,ink)
        }
        for (i in nodes.indices) {
            val learned=AsteriaResearch.active(mask,i)
            val ready=AsteriaResearch.available(mask,delivered,i)
            val state=tr(if(learned)"research.done" else if(ready)"research.ready" else "research.locked")
            val b=cell(i)
            val ink=if(learned)GREEN else if(ready)GOLD else muted
            button(b,"research-${nodes[i].id()}",literal(""),selected=i==selected,
                color=ink,face=if(i==selected)Face.PRIMARY else Face.SOFT) {
                s.researchNode=i
                s.researchConfirm=-1
                Minecraft.getInstance().narrator.sayNow(title(i).copy().append(" · ").append(state))
            }
            text(Box(b.x+5,b.y+3,b.width-10,14),title(i),9,ink,bold=true)
            text(Box(b.x+5,b.y+18,b.width-10,11),literal("${nodes[i].cost()} · ").append(state),8,if(learned)GREEN else if(ready)GOLD else muted)
            if(b.contains(mx,my))tip=title(i).copy().append(" · ").append(state)
        }

        val detail=Box(x,y+212,w,content.bottom-(y+212))
        val detailEdge=(nodeTint and 0xffffff) or ((if(owned) 145 else 105) shl 24)
        detail.plate(g,tint(style.base,112),detailEdge)
        text(Box(detail.x+9,detail.y+6,detail.width-100,20),title(selected),13,nodeTint,bold=true)
        text(Box(detail.right-91,detail.y+6,82,20),tr("research.cost",num(n.cost())),10,GOLD,right=true)
        val parents=nodes.indices.filter { n.parents() and (1 shl it) != 0 }
        val requires=if(parents.isEmpty())tr("research.independent")
            else tr("research.requires",parents.joinToString(" + "){title(it).string})
        text(Box(detail.x+9,detail.y+28,detail.width-18,17),requires,9,muted)
        for(m in 0..1){
            val before=AsteriaResearch.capacity(s.researchBase,mask,m)
            val exponent=if(m==0)n.miningShift() else n.collectionShift()
            val gain=if(owned)before else if(before>(Long.MAX_VALUE shr exponent))Long.MAX_VALUE else before shl exponent
            val card=Box(detail.x+8+m*(detail.width-20)/2,detail.y+48,(detail.width-20)/2,30)
            card.plate(g,tint(if(m==0)GOLD else VIOLET,18),tint(if(m==0)GOLD else VIOLET,90))
            text(card.copy(y=card.y+2,height=11),mode(m),8,muted,true)
            text(card.copy(y=card.y+13,height=14),literal(if(gain==before)"× "+num(before) else num(before)+" → "+num(gain)),11,
                if(gain!=before)GOLD else WHITE,true,true)
        }
        text(Box(detail.x+9,detail.y+80,detail.width-18,15),tr("research.cwu",num(p.available()),num(p.cost())),9,muted)
        val canInvest=available && d?.formed()==true && canSend()
        val confirm=s.researchConfirm==selected && canInvest
        val actionY=detail.bottom-31
        if(confirm){
            button(Box(detail.x+8,actionY,detail.width/2-11,27),"research-yes",tr("research.confirm",n.cost()),"bolt",face=Face.PRIMARY){
                s.researchConfirm=-1;s.send("research:"+n.id())
            }
            button(Box(detail.x+detail.width/2+3,actionY,detail.width/2-11,27),"research-no",tr("research.cancel"),face=Face.SOFT){s.researchConfirm=-1}
        }else{
            val label=when{
                owned->tr("research.done")
                parents.any{!AsteriaResearch.active(mask,it)}->tr("research.wait_parent")
                safePoints<n.cost()->tr("research.need",num(n.cost()-safePoints))
                else->tr("research.invest",num(n.cost()))
            }
            button(Box(detail.x+8,actionY,detail.width-16,27),"research-invest",label,"bolt",active=canInvest,
                color=if(owned)GREEN else GOLD,face=Face.SOFT){s.researchConfirm=selected}
        }
        val linksY=detail.bottom-63
        button(Box(detail.x+8,linksY,detail.width/2-11,23),"research-ports",tr("wire"),"bridge",face=Face.SOFT,em=9){
            s.open(Page.STRUCTURE);s.focusPart(4)
        }
        button(Box(detail.x+detail.width/2+3,linksY,detail.width/2-11,23),"research-io",tr("io"),"io",face=Face.SOFT,em=9){s.live();s.open(Page.IO)}
    }

    /** Draw the entering row under a scissor. Never arm an action on a clipped fragment. */
    private inline fun scrollSlice(area: Box, count: Int, pitch: Int, paint: (Int, Box) -> Unit) {
        val list = s.list
        val offset = list.offset(pitch,motion.millis,reduced)
        val clip = area.copy(height=list.visible*pitch-3)
        val start = maxOf(0,list.first - if (offset>0) 1 else 0)
        val end = minOf(count,list.first+list.visible+if (offset<0) 1 else 0)
        if (offset != 0) g.enableScissor((clip.x*l.scale).roundToInt(),(clip.y*l.scale).roundToInt(),
            (clip.right*l.scale).roundToInt(),(clip.bottom*l.scale).roundToInt())
        try {
            for (i in start until end) {
                val b = area.copy(y=area.y+(i-list.first)*pitch+offset,height=pitch-3)
                if (!b.overlaps(clip)) continue
                val armed = s.targets.size
                val hint = tip
                paint(i,b)
                if (!clip.contains(b)) {
                    while (s.targets.size > armed) s.targets.removeAt(s.targets.lastIndex)
                    tip = hint
                }
            }
        } finally {
            if (offset != 0) g.disableScissor()
        }
    }

    private inline fun visibleRows(top: Int, count: Int, pitch: Int, paint: (Int, Box) -> Unit) {
        val list = s.list
        val area = Box(main.x+10, top, main.width-16, main.bottom-top-35)
        list.layout(area, count, pitch)
        val width = area.width - if (list.limit > 0) 12 else 4
        val end = minOf(list.first + list.visible, count)
        scrollSlice(area.copy(width=width),count,pitch,paint)
        if (list.limit == 0) return
        list.track.draw(g, list.track.hit(mx,my), LINE, VIOLET, GOLD)
        pager(Box(main.x+8,main.bottom-32,main.width-16,26),count,end)
    }

    private fun pager(b: Box, count: Int, end: Int) {
        val list = s.list
        button(b.copy(width=80),"prev",active=list.first>0,color=VIOLET) { list.key(GLFW_KEY_PAGE_UP) }
        text(Box(b.x+81,b.y,b.width-162,b.height),literal("${list.first+1} – $end  /  $count"),11,muted,true)
        button(b.copy(x=b.right-80,width=80),"more",active=list.first<list.limit,color=VIOLET) { list.key(GLFW_KEY_PAGE_DOWN) }
    }

    private fun catalog(live: Job?) {
        val x = main.x + 10
        var y = main.y + 8
        val w = main.width - 20
        for (i in 0..1) {
            val b = Box(x+i*(w+4)/2,y,(w-4)/2,27)
            button(b,"jei$i",tr("catalog",mode(i)),"recipe",color=if (i==0) GOLD else VIOLET,face=Face.SOFT) {
                s.recipes(i)
            }
        }
        y += 32
        if (live != null) {
            text(Box(x,y,w,21),tr("current",jobName(live.id()),num(live.eut()),live.duration()),11,GOLD)
            y += 22
            for (i in STAGES.indices) {
                val box = Box(x+w*i/5,y,w/5-2,24)
                button(box,"stage$i",tr("jump$i"),color=VIOLET) {
                    s.preview(live,STAGES[i]); s.open(Page.VIEW); s.focusPart(0)
                }
                if (box.contains(mx,my)) tip = tr("step$i")
            }
            y += 29
        }
        text(Box(x+3,y,w-6,24),tr("browse"),12,WHITE,bold=true)
        y += 26
        Box(x,y,w,25).plate(g,tint(style.base,82))
        fun filterBox(index: Int) = Box(x+w*index/3,y,w/3-2,25)
        val lens = motion.filter.frame(filterBox(s.catalog.filter+1),reduced,motion.now)
        for (i in 0..2) {
            val filter = i-1
            val label = if (filter<0) tr("all_modes") else mode(filter)
            button(filterBox(i),"filter$i",label,selected=s.catalog.filter==filter,color=muted) {
                s.filter(filter)
            }
        }
        g.fill(lens.x+11,y+24,lens.right-11,y+25,VIOLET)
        y += 30
        val samples = s.catalog.rows(d?.recipes().orEmpty())
        if (samples.isEmpty()) text(Box(x,y,w,40), tr(if (d==null) "sync" else "no_samples"),11,muted,true)
        val arrival = motion.catalog.frame(s.catalog.filter,motion.millis,reduced)
        visibleRows(y,samples.size,37) { index,b ->
            val r = samples[index]
            val item = s.catalog.label(r)
            val tone = if (r.mode()==0) GOLD else VIOLET
            if (live != null && r.id()==live.id() && r.mode()==live.mode()) {
                b.plate(g,tint(GREEN,20))
                g.fill(b.x+1,b.y+6,b.x+3,b.bottom-6,GREEN)
            } else if (index % 2 == 0) b.plate(g,tint(style.base,69))
            button(b,item.id,item.entry,only=true) { s.inspect(r,item.id,index) }
            val t = (arrival*1.45f - (index-s.list.first).coerceIn(0,9)*.05f).coerceIn(0f,1f)
            val accent = 4*t*(1f-t)
            if (accent>.01f) b.plate(g,tint(tone,(accent*31).roundToInt()))
            val iconX = ((1f-t)*6).roundToInt()
            icon(if (r.mode()==0) "mine" else "tilt",b.copy(x=b.x-iconX,width=28),tone,15)
            val duration = minOf(72,b.width/5)
            val watts = minOf(132,b.width/3)
            val right = b.right-7-duration
            val left = Box(b.x+29,b.y+2,right-watts-b.x-35,16)
            text(left,item.name,12,WHITE,bold=true)
            text(left.copy(y=b.y+17,height=14),item.modeName,10,tone)
            val power = Box(right-watts,b.y,watts,b.height)
            if (s.letters.width(font,item.power,11,Role.ACTION) > watts)
                reading(power,r.eut(),"EU/t",11,WHITE)
            else text(power,item.power,11,WHITE,bold=true,right=true)
            text(Box(right+3,b.y,duration-3,b.height),item.duration,11,muted,right=true)
            if (b.contains(mx,my)) tip=item.hint
        }
    }

    private fun recipe() {
        val recipe = s.detail
        val head = l.recipeHeader
        if (recipe == null) {
            s.list.reset()
            return emptyState(if (d == null) "sync" else "no_recipe","recipe")
        }
        val sample = s.selected != null || job == null
        val role = if (sample) "sample_recipe" else if (s.replay != null) "preview" else "batch"
        val tone = if (sample) VIOLET else if (s.replay != null) GOLD else GREEN
        val seal = Box(head.x,head.y+3,40,40)
        seal.plate(g,tint(tone,25),tint(tone,68))
        icon(if (recipe.mode()==0) "mine" else "tilt",seal,tone,24)
        val name = Box(head.x+50,head.y,head.width-50,24)
        val tag = tr(role)
        val tagWidth = minOf(name.width/2,s.letters.width(font,tag,10,Role.ACTION)+18)
        val badge = Box(name.right-tagWidth,name.y+2,tagWidth,20)
        badge.plate(g,tint(tone,26))
        text(badge,tag,10,tone,true,true)
        text(name.copy(width=name.width-tagWidth-6),jobName(recipe.id()),16,WHITE,bold=true)
        text(name.moved(0,21),literal(recipe.id()),10,muted)

        val energy = l.energy
        energy.plate(g,tint(style.base,115),LINE)
        val third = energy.width/3
        fun column(index: Int, width: Int) =
            Box(energy.x+index*third,energy.y,width,energy.height)
        reading(column(0,third-7),recipe.eut(),"EU/t",14,GOLD,true)
        text(column(1,16).moved(-8,0),literal("×"),12,muted,true)
        reading(column(1,third-20).moved(10,0),recipe.duration(),"t",14,WHITE,true)
        text(column(2,16).moved(-8,0),literal("="),12,muted,true)
        reading(column(2,third-14).moved(10,0),recipe.eut().toBigInteger()*recipe.duration().toBigInteger(),
            "EU",14,VIOLET,true)
        flows(recipe)
        val id = "${recipe.mode()}:${recipe.id()}"
        button(l.recipeAction(2),"simulate",tr("simulate"),"observe",face=Face.PRIMARY,
            intent="simulate:$id",em=12) {
            s.preview(recipe,.42)
            s.open(Page.VIEW)
            s.focusPart(0)
        }
        button(l.recipeAction(0),"browse",tr("recipes"),"back",face=Face.SOFT) { s.open(Page.MINING) }
        button(l.recipeAction(1),"jei",tr("catalog",mode(recipe.mode())),"recipe",
            color=VIOLET,face=Face.SOFT,intent="jei:$id") { s.recipes(recipe.mode()) }
    }

    /** Keep both column headings and the partial-list warning outside the scrolling rows. */
    private fun flows(recipe: Job) {
        val box = l.flowList
        val count = maxOf(recipe.inputs().size,recipe.outputs().size)
        val rows = s.list
        val warning = if (recipe.complete()) 0 else 20
        val available = box.height-28-warning
        val paging = count*38 > available
        val area = Box(box.x,box.y+26,box.width,available-if (paging) 26 else 0)
        rows.layout(area,count,38)
        val width = (area.width-8-if (paging) 13 else 0)/2
        val end = minOf(count, rows.first+rows.visible)
        fun column(x: Int, label: String, glyph: String, ink: Int, items: List<Flow>) {
            icon(glyph,Box(x,box.y,17,22),ink,14)
            text(Box(x+21,box.y,width-49,22),tr(label),12,ink,bold=true)
            text(Box(x+width-27,box.y,24,22),literal(items.size),11,muted,right=true)
            g.fill(x,box.y+22,x+width,box.y+23,tint(ink,95))
            scrollSlice(area.copy(x=x,width=width),items.size,38) { i,b -> flow(b,items[i]) }
        }
        column(box.x,"input","io",VIOLET,recipe.inputs())
        column(box.x+width+8,"output","box",GREEN,recipe.outputs())
        if (paging) {
            rows.track.draw(g,rows.track.hit(mx,my),LINE,VIOLET,GOLD)
            pager(box.copy(y=area.bottom,height=24),count,end)
        }
        if (warning>0) text(Box(box.x,box.bottom-warning,box.width,warning),tr("partial"),11,GOLD,true)
    }

    private fun emptyState(label: String, glyph: String) {
        val mid = main.y + main.height/2
        val x = main.x+main.width/2
        icon(glyph,Box(x-25,mid-79,50,50),VIOLET,38)
        text(Box(main.x+12,mid-22,main.width-24,28),tr(label),14,WHITE,true,true)
        button(Box(x-85,mid+23,170,32),"browse",tr("recipes"),"recipe",face=Face.SOFT,color=VIOLET) {
            s.open(Page.MINING)
        }
    }

    private fun diagnostics() {
        val snapshot = d ?: return emptyState("sync","diagnostics")
        val area = main.inset(16)
        val x = area.x
        val y = area.y
        val w = area.width
        val tone = signal()
        icon("diagnostics",Box(x,y,22,29),tone,18)
        text(Box(x+29,y,w-110,29),phase,17,tone,bold=true)
        val ratio = (snapshot.checked().toDouble()/AsteriaLayout.SHELL).coerceIn(0.0,1.0)
        text(Box(x+w-80,y,80,29),literal(String.format(Locale.ROOT,"%.1f%%",ratio*100)),16,WHITE,bold=true,right=true)
        text(Box(x,y+36,w,21),tr("checked",num(snapshot.checked()),snapshot.chunks(),num(AsteriaLayout.SHELL)),11,muted)
        g.fill(x,y+65,x+w,y+69,LINE)
        g.fill(x,y+65,x+(w*ratio).toInt(),y+69,if (snapshot.formed()) GREEN else GOLD)

        fun measure(index: Int, key: String, iconId: String, value: Long?, unit: String, ink: Int) {
            val b = Box(x,y+87+index*41,w,37)
            b.plate(g,tint(style.base,98))
            icon(iconId,b.copy(width=30),ink,14)
            val span = minOf(w/2,145)
            text(Box(x+30,b.y,span-30,37),tr(key),11,muted)
            reading(Box(x+span+4,b.y,w-span-14,37),value,unit,15,ink)
        }
        measure(0,"max_voltage","bolt",snapshot.maxVoltage().takeIf { snapshot.formed() },"EU/t",GOLD)
        measure(1,"work_ticks","clock",snapshot.miningTicks(),"t",VIOLET)
        measure(2,"deliveries","box",snapshot.parallel().delivered(),"",GREEN)
        val fault = snapshot.fault()
        val reason = when {
            fault!=null -> tr(if (snapshot.unloaded()) "unloaded" else "fault",fault.toShortString())
            !snapshot.formed() -> tr("verify")
            else -> snapshot.reason()
        }
        if (reason != null) {
            val warn = Box(x,y+221,w,40)
            warn.plate(g,tint(GOLD,20))
            text(warn.inset(9),reason,12,GOLD,bold=true)
        }
        button(Box(x,area.bottom-34,w,34),"bridge",tr("ports",AsteriaLayout.PORT_COUNT),"bridge",
            face=Face.SOFT,color=VIOLET,em=12) { s.open(Page.STRUCTURE); s.focusPart(4) }
    }

    private fun controls() {
        val b = main.inset(14)
        val x = b.x
        val y = b.y
        val w = b.width
        val live = d?.job()
        val now = if (d==null) tr("sync") else live?.let { mode(it.mode()) } ?: tr("none")
        icon("target",Box(x,y,22,29),signal(),16)
        text(Box(x+26,y,w-26,29),tr("this_mode",now),14,WHITE,bold=true)
        icon("next",Box(x,y+31,22,26),VIOLET)
        text(Box(x+26,y+31,w-26,26),tr("next",d?.let { mode(it.mode()) } ?: tr("sync")),12,VIOLET)
        button(Box(x,y+66,w,32),"mode",glyph="io",active=canSend(),face=Face.SOFT) { s.dialog="mode" }
        button(Box(x,y+104,w,36),"production",com.dishanhai.gt_shanhai.client.gui.terminal.planText("open"),
            "recipe",face=Face.PRIMARY,em=13) { s.production.open() }
        val toggle = if (d?.enabled()==true) "pause" else "resume"
        button(Box(x,y+153,w/2-3,35),toggle,glyph=toggle,active=canSend(),face=Face.SOFT,
            color=if (toggle=="pause") GOLD else GREEN) { s.send(toggle) }
        val stop = if (d?.after()==true) "cancel" else "after"
        button(Box(x+w/2+3,y+153,w-w/2-3,35),stop,glyph="clock",selected=d?.after()==true,
            active=canSend() && (d?.after()==true || live!=null && d?.formed()==true && d.enabled()),
            face=Face.SOFT) { s.send(stop) }
        rule(main,y+208)
        button(Box(x,y+225,w,34),"control-prefs",tr("prefs"),"settings",face=Face.SOFT) { s.dialog="prefs" }
        button(Box(x,y+265,w,34),"control-panel",tr("panel"),"structure",face=Face.SOFT) { s.shown=false }
        button(Box(x,y+305,w,34),"control-help",tr("help"),"key",face=Face.SOFT) { s.dialog="help" }
    }

    private fun history() {
        title(main,"history","log")
        val entries = d?.receipts().orEmpty()
        if (entries.isEmpty()) return emptyState(if (d==null) "sync" else "empty","log")
        visibleRows(main.y+39,entries.size,39) { index,b ->
            val entry = entries[index]
            val receipt = tr("delivered",num(entry.tick()),jobName(entry.id()),entry.duration())
            val metadata = mode(entry.mode()).append("   ·   ${num(entry.eut())} EU/t   ·   ").append(literal(entry.id()))
            b.plate(g,tint(style.base,if(index%2==0) 102 else 40))
            icon("box",b.copy(width=30),GREEN)
            text(Box(b.x+31,b.y+1,b.width-37,17),receipt,12,WHITE,bold=true)
            text(Box(b.x+31,b.y+18,b.width-37,15),metadata,10,muted)
            if (b.contains(mx,my)) tip=receipt.copy().append("\n").append(metadata)
        }
    }

    private fun details() {
        panel(main)
        when (s.page) {
            Page.MINING -> catalog(d?.job())
            Page.IO -> recipe()
            Page.DIAG -> diagnostics()
            Page.CONTROL -> controls()
            Page.LOG -> history()
            else -> Unit
        }
    }

    private fun modal(id: String) {
        inDialog=true
        s.targets.clear()
        tip=null
        val box=l.sheet(motion.dialogLift)
        // The scene remains visible around the sheet, never through a second layer of labels.
        box.plate(g,if (high) style.base else style.panel,if (high) WHITE else tint(VIOLET,150))
        rule(box,box.y+37)
        box.seam(g,false,motion.dialogReveal)
        val symbol = when (id) { "mode" -> "io"; "help" -> "key"; else -> "settings" }
        icon(symbol,Box(box.x+16,box.y+8,18,29),VIOLET,17)
        text(Box(box.x+42,box.y+8,box.width-58,29),tr(id),15,WHITE,bold=true)
        fun row(i: Int)=Box(box.x+16,box.y+41+i*33,box.width-32,28)
        when(id) {
            "mode" -> {
                text(row(0),tr("promise"),12,WHITE)
                for (i in 0..1) button(row(i+1),"choice$i",mode(i),"recipe",d?.mode()==i,
                    active=canSend() && d?.mode()!=i,face=Face.SOFT,em=12) { s.send(if(i==0)"core" else "miner") }
                text(row(3),tr("mode_hint"),11,muted)
                val warning = row(4).copy(height=47)
                warning.plate(g,tint(GOLD,18))
                text(warning.inset(8),com.dishanhai.gt_shanhai.client.gui.terminal.planText("modeWarning"),11,GOLD)
            }
            "prefs" -> {
                text(row(0),tr("sky"),12,VIOLET)
                for (i in 1..SKY_COUNT) button(l.skyChoice(box,i),"sky$i",literal(i),
                    selected=s.sky==i,face=if (s.sky==i) Face.PRIMARY else Face.SOFT) { s.sky=i }
                val chosen = motion.sky.frame(l.skyChoice(box,s.sky),reduced,motion.now)
                g.fill(chosen.x+5,box.y+103,chosen.right-5,box.y+104,GOLD)
                fun toggle(i: Int, key: String, glyph: String, on: Boolean, locked: Boolean, change: () -> Unit) {
                    val r = row(i)
                    val value = if (key=="contrast") motion.contrast.frame(on,reduced,motion.now)
                        else if (on) 1f else 0f
                    val color = ARGB32.lerp(value,muted,GREEN)
                    val state = tr(if (on) "on" else "off")
                    val label = tr(key).append(" · ").append(state)
                    button(r,key,label,only=true,active=!locked,face=Face.SOFT,run=change)
                    icon(glyph,r.copy(width=30),color)
                    text(Box(r.x+31,r.y,r.width-115,r.height),tr(key),12,WHITE)
                    text(Box(r.right-80,r.y,36,r.height),state,11,color,right=true)
                    val track = Box(r.right-36,r.y+7,27,14)
                    track.plate(g,tint(color,45),color)
                    Box(track.x+2+(13*value).roundToInt(),track.y+2,10,10).plate(g,color)
                }
                toggle(2,"still","orbit",s.frozen,UiPreferences.configured().reducedMotion()) { s.still=!s.still }
                toggle(3,"contrast","observe",high,UiPreferences.configured().highContrast()) { s.contrast=!s.contrast }
                button(row(4),"defaults",glyph="reset_view",color=muted) {
                    s.camera.spin=true; s.still=false; s.contrast=false; s.sky=RINGED_SKY; s.focusPart(0); s.inspector=true; s.live()
                }
                button(row(5),"opening",glyph="ring",color=GOLD,active=!s.frozen) { s.replayOpening() }
            }
            else -> repeat(6) {
                val b = row(it)
                if (it%2==0) b.plate(g,tint(style.base,122))
                text(b.inset(6),tr("key$it"),11,muted)
            }
        }
        button(Box(box.right-106,box.bottom-41,90,27),"back",face=Face.PRIMARY) { s.dialog=null; s.keyboard=null }
    }
}
