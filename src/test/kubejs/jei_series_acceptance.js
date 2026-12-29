// Run only as a client script in an isolated Forge test instance using zh_cn and native JEI.
// This fixture changes local test preferences, saves screenshots, and closes the test client.
;(function() {
var expectedGame = "" // The isolated launcher fills this with its own game directory.
var MC = Java.loadClass("net.minecraft.client.Minecraft")
var Inventory = Java.loadClass("net.minecraft.client.gui.screens.inventory.InventoryScreen")
var CreativeInventory = Java.loadClass("net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen")
var Shot = Java.loadClass("net.minecraft.client.Screenshot")
var Plugin = Java.loadClass("com.dishanhai.gt_shanhai.client.ShanhaiJEIPlugin")
var Platform = Java.loadClass("com.dishanhai.gt_shanhai.client.jei.series.SeriesJeiPlatform")
var Events = Java.loadClass("com.dishanhai.gt_shanhai.client.jei.series.SeriesInputEvents")
var Resource = Java.loadClass("net.minecraft.resources.ResourceLocation")
var Long = Java.loadClass("java.lang.Long")
var Double = Java.loadClass("java.lang.Double")
var Option = Java.loadClass("com.dishanhai.gt_shanhai.config.JeiSeriesConfig$Option")
var Forge = Java.loadClass("net.minecraftforge.common.MinecraftForge")
var Press = Java.loadClass("net.minecraftforge.client.event.ScreenEvent$MouseButtonPressed$Pre")
var Release = Java.loadClass("net.minecraftforge.client.event.ScreenEvent$MouseButtonReleased$Pre")
var Key = Java.loadClass("net.minecraftforge.client.event.ScreenEvent$KeyPressed$Pre")
var KeyUp = Java.loadClass("net.minecraftforge.client.event.ScreenEvent$KeyReleased$Pre")
var RenderPre = Java.loadClass("net.minecraftforge.client.event.ScreenEvent$Render$Pre")
var RenderPost = Java.loadClass("net.minecraftforge.client.event.ScreenEvent$Render$Post")
var Priority = Java.loadClass("net.minecraftforge.eventbus.api.EventPriority")
var Items = Java.loadClass("net.minecraftforge.registries.ForgeRegistries")
var Sys = Java.loadClass("net.minecraft.Util")
var ids = ["star_harvester","guixu","aetherphase","chaos_computation","millennium","asteria","primordial","nyarlathotep"]
var aliases = ["摘星工程","归墟工程","以太相工程","混沌演算工程","千载星辰工程","裂陨工程","原初工程","奈亚工程"]
// Shared items keep their native slot and are not guaranteed to match a series alias.
var all = aliases.concat(["星渊共鸣核心"]).join(" | ")
var sizes = {star_harvester:15,guixu:10,aetherphase:9,chaos_computation:30,millennium:16,asteria:25,nyarlathotep:3}
// Use separate alias queries so the search box never truncates the combined string.
var pack = [
    ["matter_modules","物质模块系列",17], ["parallel_threads","线程并行系列",11],
    ["worldline_circuits","世线电路系列",20], ["worldline_materials","世线材料系列",8],
    ["gt_coins","GT币系列",22], ["proxy_cores","代理核心系列",18],
    ["endings","结局系列",5], ["space_mining","太空采集系列",6],
    ["gravity","引力波系列",6], ["taixu","太虚材料系列",6], ["light_voyage","逐光系列",5]
]
var expected = {}
function itemId(stack) { return String(Items.ITEMS.getKey(stack.getItem())) }
function indexPack(j) {
    // JEI's unfiltered native list excludes hidden ingredients. Optional script registrations
    // can be absent even when the grouping manifest declares a full series.
    var visible = {}, definitions = {}
    ok(String(j.getIngredientFilter().getFilterText())==="", "expected an unfiltered JEI list")
    for (var stack of j.getIngredientFilter().getFilteredItemStacks()) visible[itemId(stack)] = true
    for (var slot of source.getSlots().values()) {
        var def = slot.getDefinition()
        definitions[String(def.getId()).substring(5)] = def
    }
    for (var group of pack) {
        var id = group[0], definition = definitions[id], members = [], missing = [], hidden = []
        ok(definition, "missing definition "+id)
        for (var category of definition.getCategories()) {
            for (var list of [category.getItems(), category.getOptional()]) {
                if (!list) continue
                for (var key of list) {
                    var name = String(key)
                    if (!Items.ITEMS.containsKey(new Resource(name))) missing.push(name)
                    else if (!visible[name]) hidden.push(name)
                    else members.push(name)
                }
            }
        }
        ok(members.length+missing.length+hidden.length===group[2], "declaration mismatch "+id)
        expected[id] = members.sort()
        sizes[id] = members.length
        console.info("[ESC-QA] PACK "+id+" visible="+sizes[id]+" missing="+missing.join(",")+" hidden="+hidden.join(","))
    }
}
function isSeries(element) {
    return element.getClass().getName().endsWith("SeriesGridSource$SeriesSlot")
}
function exactItemId() {
    // Iteration works with JEI's immutable lists without reflecting on the private list implementation.
    var count=0, item=null
    for (var result of source.getElements()) { count++; item=result }
    ok(count===1 && item && !isSeries(item),"unique precise result was not a real item")
    return itemId(item.getTypedIngredient().getItemStack().get())
}
var step = 0, due = 0, begins = 0, waited = 0, nativeGrid = null, source = null
function ok(value, message) { if (!value) throw new Error(message) }
function shot(c,name) { Shot.grab(c.gameDirectory,name+".png",c.getMainRenderTarget(),msg=>{}) }
function ref(obj, key) { var field = obj.getClass().getDeclaredField(key); field.setAccessible(true); return field.get(obj) }
// Send a client-local movement to MouseHandler. Do not move the desktop cursor.
var move = null
function pointer(c,slot) {
    var win = c.getWindow(), r = slot && slot.getArea()
    var x = r ? r.getX()+r.getWidth()/2 : 3, y = r ? r.getY()+r.getHeight()/2 : 3
    var px = x*win.getScreenWidth()/win.getGuiScaledWidth(), py = y*win.getScreenHeight()/win.getGuiScaledHeight()
    if (!move) {
        move = c.mouseHandler.getClass().getDeclaredMethod("m_91561_",Long.TYPE,Double.TYPE,Double.TYPE)
        move.setAccessible(true)
    }
    move.invoke(c.mouseHandler,Long.valueOf(String(win.getWindow())),Double.valueOf(px),Double.valueOf(py))
}
function click(c, slot, button) {
    var r = slot.getArea(), x = r.getX()+r.getWidth()/2, y=r.getY()+r.getHeight()/2
    var a = Forge.EVENT_BUS.post(new Press(c.screen,x,y,button))
    var b = Forge.EVENT_BUS.post(new Release(c.screen,x,y,button))
    return [a,b]
}
function locate(grid, matching) {
    var it = grid.getSlots().iterator()
    while (it.hasNext()) { var s=it.next(); if (s.getElement() && matching(s.getElement())) return s }
    return null
}
function virtual(id) {
    var iterator=nativeGrid.getSlots().iterator()
    var seen=[]
    while (iterator.hasNext()) {
        var slot=iterator.next(), e=slot.getElement()
        if (e == null || !isSeries(e)) continue
        var value=String(e.getDefinition().getId()).substring(5)
        seen.push(value)
        if (value == String(id)) return slot
    }
    console.info("[ESC-QA] slot locator expected="+id+" seen="+seen.join(",")
        +" page="+nativeGrid.getPageDelegate().getPageNumber()+" filter="+Plugin.getRuntime().getIngredientFilter().getFilterText())
    return null
}
function key(c,code,mod) {
    var screen=c.screen
    var result=Forge.EVENT_BUS.post(new Key(screen,code,0,mod||0))
    Forge.EVENT_BUS.post(new KeyUp(screen,code,0,mod||0))
    return result
}
function pending(f) { due = Date.now()+f }
var sampling = false, sampleScreen=null, renderStart=0, lastFrame=0, durations=[], frameTimes=[]
Forge.EVENT_BUS.addListener(Priority.HIGHEST,false,RenderPre,event=>{
    if (sampling && sampleScreen.equals(event.getScreen())) renderStart=Sys.getNanos()
})
Forge.EVENT_BUS.addListener(Priority.LOWEST,false,RenderPost,event=>{
    if (!sampling || !sampleScreen.equals(event.getScreen()) || !renderStart) return
    var now=Sys.getNanos()
    durations.push((now-renderStart)/1000000)
    renderStart=0
    if (lastFrame) frameTimes.push((now-lastFrame)/1000000)
    lastFrame=now
})
function measureStart(enabled) {
    // InventoryScreen redirects creative players to CreativeModeInventoryScreen during init.
    var screen = MC.getInstance().screen
    ok(screen instanceof Inventory || screen instanceof CreativeInventory, "expected inventory, got "+screen)
    if (sampleScreen) ok(sampleScreen.equals(screen), "inventory changed between measurements")
    sampleScreen=screen
    console.info("[ESC-QA] SAMPLE "+enabled+" "+screen.getClass().getName())
    Option.ENABLED.set(enabled)
    durations=[]; frameTimes=[]; renderStart=0; lastFrame=0; sampling=true
}
function measureEnd(enabled) {
    sampling=false
    if (durations.length<2) throw new Error("No screen render samples")
    console.info("[ESC-QA] RENDER "+enabled+" n="+durations.length+" "+stats(durations))
    console.info("[ESC-QA] FRAME "+enabled+" n="+frameTimes.length+" "+stats(frameTimes))
}
function stats(values) {
    var a=values.slice().sort((x,y)=>x-y)
    return "median="+a[Math.floor(a.length/2)].toFixed(3)+" p95="+a[Math.min(a.length-1,Math.floor(a.length*.95))].toFixed(3)
}
function bench(jei, enabled) {
    Option.ENABLED.set(enabled)
    var q=aliases.concat(["@gt_shanhai","",all,"aetherophasic casing"])
    var ms=[]
    for (var j=0;j<3;j++) for (var word of q) {
        var at=Sys.getNanos()
        jei.getIngredientFilter().setFilterText(word)
        source.getElements()
        if (j>0) ms.push((Sys.getNanos()-at)/1000000)
    }
    console.info("[ESC-QA] SEARCH "+enabled+" n="+ms.length+" "+stats(ms))
}
var steps = [
    (c,j) => { c.setScreen(new Inventory(c.player)); j.getIngredientFilter().setFilterText(all); pending(1200) },
    (c,j) => {
        if (!j.getIngredientListOverlay().isListDisplayed()) {
            if (!waited++) {
                console.info("[ESC-QA] waiting; screen="+c.screen+" bridge="+Events.current()
                    +" native results="+j.getIngredientFilter().getFilteredItemStacks().size())
                shot(c,"waiting-for-overlay")
            }
            if (waited > 12) {
                console.error("[ESC-QA] displayed=false screen="+c.screen+" overlay="+j.getIngredientListOverlay()
                    +" grid="+ref(j.getIngredientListOverlay(),"contents").hasRoom()
                    +" bridge="+Events.current()+" native="+j.getIngredientFilter().getFilteredItemStacks().size())
                shot(c,"overlay-failed")
                throw new Error("JEI item overlay did not display")
            }
            if (!(c.screen instanceof Inventory)) c.setScreen(new Inventory(c.player))
            step--; pending(1000); return
        }
        ok(Events.current(),"ESC overlay missing")
        nativeGrid=ref(j.getIngredientListOverlay(),"contents")
        source=Platform.controller(nativeGrid["gtShanhai$source"]())
        ok(source, "missing ESC list source")
        var visible=source.getElements()
        var folders=[]
        for (var e of visible) if (isSeries(e)) folders.push(String(e.getDefinition().getId())+":"+e.getMatched())
        console.info("[ESC-QA] PROBE text="+j.getIngredientFilter().getFilterText()+" visible="+visible.size()
            +" original="+j.getIngredientFilter().getFilteredItemStacks().size()+" enabled="+source.available())
        if (folders.length!==ids.length) {
            var slotIt=source.getSlots().values().iterator()
            while (slotIt.hasNext()) {
                var slot=slotIt.next()
                console.info("[ESC-QA] probe "+slot.getDefinition().getId()+" match="+slot.getMatched()+" total="+slot.getTotal()
                    +" name="+slot.getDefinition().getTitle().getString())
            }
            var candidates = [all,"摘星者","@gt_shanhai",""]
            for (var i=0;i<candidates.length;i++) {
                j.getIngredientFilter().setFilterText(candidates[i])
                var list=source.getElements()
                console.info("[ESC-QA] PROBE '"+candidates[i]+"' text='"+j.getIngredientFilter().getFilterText()
                    +"' result="+list.size()+" native="+j.getIngredientFilter().getFilteredItemStacks().size())
            }
            shot(c,"projection-diagnostic")
            throw new Error("expected "+ids.length+" projected entries, got "+folders.length)
        }
        var shared = 0
        for (var result of visible) {
            if (isSeries(result)) continue
            var stack = result.getTypedIngredient().getItemStack().orElse(null)
            if (stack && String(Items.ITEMS.getKey(stack.getItem())) === "gt_shanhai:stellar_abyss_resonance_core") shared++
        }
        ok(shared===1,"expected one independent resonance core, got "+shared)
        console.info("[ESC-QA] COLLAPSED "+folders.join(" ")+" native="+j.getIngredientFilter().getFilteredItemStacks().size())
        shot(c,"folded")
        pending(600)
    }
]
function testDirectory(id, alias) {
    var hoverRetries = 0
    if (alias) steps.push((c,j) => {
        j.getIngredientFilter().setFilterText(alias)
        pending(450)
    })
    steps.push((c,j) => {
        if (alias) {
            var projected = 0
            for (var entry of source.getElements()) {
                if (isSeries(entry)) {
                    if (String(entry.getDefinition().getId())==="gtsh:"+id) projected++
                } else {
                    var real = entry.getTypedIngredient().getItemStack().orElse(null)
                    ok(!real || expected[id].indexOf(itemId(real))===-1,"duplicate real item outside "+id)
                }
            }
            ok(projected===(sizes[id] ? 1 : 0), "wrong projection count "+id+" "+projected)
            if (!sizes[id]) return
        }
        var slot = virtual(id)
        ok(slot,"missing slot "+id)
        pointer(c,slot)
        pending(550)
    })
    steps.push((c,j) => {
        if (alias && !sizes[id]) return
        var v=virtual(id); ok(v,"missing slot "+id)
        var folder=v.getElement(), sum=0
        if (id==="primordial") {
            sizes.primordial = Items.ITEMS.containsKey(new Resource("gt_shanhai:primordial_coin_forge")) ? 35 : 34
        }
        var summary=ref(Events.current(),"summary")
        if (!summary || String(summary.getState().getSeries().getId())!=="gtsh:"+id || !folder.equals(ref(Events.current(),"hover"))) {
            ok(++hoverRetries<=8,"missing hover card "+id)
            pointer(c,v)
            step--
            pending(300)
            return
        }
        shot(c,"hover-"+id)
        for (var count of folder.getCounts().values()) sum+=Number(count)
        ok(sum===folder.getMatched() && sum===sizes[id] && sum===folder.getTotal(),
            "category mismatch "+id+" sum="+sum+" matched="+folder.getMatched()+" total="+folder.getTotal())
        ok(!v.getClickableIngredient().isPresent() && !v.getDraggableIngredient().isPresent(),"virtual slot leaked into JEI actions")
        var consumed=click(c,v,0)
        ok(consumed[0] && consumed[1],"ESC click dispatch failed "+consumed)
        pointer(c,null)
        pending(650)
    })
    steps.push((c,j) => {
        if (alias && !sizes[id]) return
        ok(source.getActive()!=null && String(source.getActive().getId())==="gtsh:"+id,"wrong directory "+id)
        var ls=source.directoryElements()
        ok(ls.size()===sizes[id],"incorrect native directory size "+id+" "+ls.size())
        if (alias || id==="star_harvester") {
            var found=[]
            for (var row of ls) found.push(itemId(row.getTypedIngredient().getItemStack().get()))
            if (alias) ok(found.sort().join(",")===expected[id].join(","),"different directory members "+id+" "+found.join(","))
            if (id==="star_harvester") {
                ok(found.filter(name => name==="gt_shanhai:star_lifter_miniature").length===1,"expected one Star Harvester miniature")
            }
        }
        console.info("[ESC-QA] EXPANDED "+id+" members="+ls.size()+" drawer="+(Events.current().getDrawer()!=null))
        shot(c,id)
        if (alias && Option.ENABLE_LOCAL_SEARCH.enabled() && source.getFiltersAvailable()) {
            var search=ref(Events.current(),"local")
            ok(search,"missing local search "+id)
            search.setValue("no_such_item_in_jei_series")
            ok(source.directoryElements().size()===0,"unexpected local match "+id)
            search.setValue("")
            ok(source.directoryElements().size()===sizes[id],"clear search did not restore "+id)
        }
        ok(key(c,256) && source.getActive()==null,"ESC did not close "+id)
        pending(500)
    })
}
ids.forEach(id => testDirectory(id,null))
steps.push((c,j)=>{
    j.getIngredientFilter().setFilterText("")
    pending(550)
})
steps.push((c,j)=>{
    indexPack(j)
    j.getIngredientFilter().setFilterText("@dishanhai")
    pending(650)
})
steps.push((c,j)=>{
    var win=c.getWindow(), count=0
    for (var element of source.getElements()) if (isSeries(element)) count++
    console.info("[ESC-QA] LIST "+win.getWidth()+"x"+win.getHeight()+" gui="+win.getGuiScale()+
        " locale="+c.getLanguageManager().getSelected()+" @dishanhai native="+j.getIngredientFilter().getFilteredItemStacks().size()+
        " projected="+source.getElements().size()+" folders="+count)
    shot(c,"dishanhai-folded")
    Option.ENABLED.set(false)
    pending(750)
})
steps.push((c,j)=>{
    console.info("[ESC-QA] UNFOLDED @dishanhai grid="+source.getElements().size())
    shot(c,"dishanhai-unfolded")
    Option.ENABLED.set(true)
    pending(600)
})
pack.forEach(group => testDirectory(group[0],group[1]))
steps.push((c,j)=>{
    if (expected.matter_modules.indexOf("dishanhai:wzjc")<0) return
    j.getIngredientFilter().setFilterText("基础物质模块")
    pending(450)
})
steps.push((c,j)=>{
    if (expected.matter_modules.indexOf("dishanhai:wzjc")>=0) {
        ok(exactItemId()==="dishanhai:wzjc", "exact module lookup failed")
        console.info("[ESC-QA] EXACT dishanhai:wzjc")
        shot(c,"exact-matter-module")
    }
    j.getIngredientFilter().setFilterText(all)
    pending(550)
})
steps.push((c,j)=>{
    var v=virtual("guixu"); ok(v,"Guixu slot disappeared")
    ok(click(c,v,1)[0],"right click did not open menu")
    pending(400)
})
steps.push((c,j)=>{
    shot(c,"context-menu")
    ok(key(c,256) && source.getActive()==null,"menu Esc incorrectly activated directory")
    j.getIngredientFilter().setFilterText("以太相装甲外壳")
    pending(500)
})
steps.push((c,j)=>{
    ok(exactItemId()==="gt_shanhai:aetherophasic_casing", "exact casing lookup failed")
    console.info("[ESC-QA] exact native="+j.getIngredientFilter().getFilteredItemStacks().size()+" real projection=1")
    j.getIngredientFilter().setFilterText(all)
    c.setScreen(new (Java.loadClass("com.dishanhai.gt_shanhai.client.jei.series.SeriesSettingsScreen"))(c.screen,null))
    pending(700)
})
steps.push((c,j)=>{
    shot(c,"bindings")
    c.screen.onClose()
    pending(700)
})
steps.push((c,j)=>{
    var config=Java.loadClass("com.dishanhai.gt_shanhai.config.JeiSeriesConfig")
    var layout=Java.loadClass("com.dishanhai.gt_shanhai.config.JeiSeriesConfig$Layout")
    config.LAYOUT.set(layout.INLINE)
    j.getIngredientFilter().setFilterText(all)
    pending(450)
})
steps.push((c,j)=>{
    var v=virtual("aetherphase")
    ok(v && click(c,v,0)[0],"could not open inline directory")
    pending(500)
})
steps.push((c,j)=>{
    ok(source.getActive()!=null && Events.current().getDrawer()==null,"inline did not use the primary grid")
    shot(c,"inline-aetherphase")
    var field=ref(Events.current(),"local")
    if (field) {
        field.setValue("装甲外壳")
        ok(source.directoryElements().size()===1,"local search failed to restrict the native result")
        field.setFocused(true)
        ok(key(c,256) && !field.isFocused() && source.getActive()!=null, "Esc did not clear only the local text focus")
        field.setValue("")
        console.info("[ESC-QA] LOCAL search and Esc focus layer")
    }
    var casing=locate(nativeGrid,e=>!isSeries(e) && e.getTypedIngredient().getItemStack().isPresent() &&
        String(Items.ITEMS.getKey(e.getTypedIngredient().getItemStack().get().getItem())).endsWith(":aetherophasic_casing"))
    ok(casing && casing.getDraggableIngredient().isPresent(),"real casing has no native drag source")
    var bookmarkKey=null
    for (var mapping of c.options.keyMappings) {
        if (String(mapping.getName()) == "key.jei.bookmark") { bookmarkKey=mapping; break }
    }
    if (bookmarkKey) {
        var KeyMap=Java.loadClass("net.minecraft.client.KeyMapping")
        var Buttons=Java.loadClass("com.mojang.blaze3d.platform.InputConstants$Type")
        var Modifier=Java.loadClass("net.minecraftforge.client.settings.KeyModifier")
        var bookmarkList=ref(j.getBookmarkOverlay(),"bookmarkList")
        var before=bookmarkList.getElements().size()
        var oldKey=bookmarkKey.getKey(), oldModifier=bookmarkKey.getKeyModifier()
        bookmarkKey.setKeyModifierAndCode(Modifier.NONE,Buttons.MOUSE.getOrCreate(4))
        KeyMap.resetMapping()
        try {
            click(c,casing,4)
            var after=bookmarkList.getElements().size()
            console.info("[ESC-QA] BOOKMARK remapped mouse binding before="+before+" after="+after)
        } finally {
            bookmarkKey.setKeyModifierAndCode(oldModifier,oldKey)
            KeyMap.resetMapping()
        }
    }
    click(c,casing,0)
    console.info("[ESC-QA] RECIPE native GUI open="+j.getRecipesGui().isOpen())
    pending(600)
})
steps.push((c,j)=>{ if (j.getRecipesGui().isOpen()) { shot(c,"recipe"); c.screen.onClose() }; pending(550) })
steps.push((c,j)=>{
    var casing=locate(nativeGrid,e=>!isSeries(e) && e.getTypedIngredient().getItemStack().isPresent() &&
        String(Items.ITEMS.getKey(e.getTypedIngredient().getItemStack().get().getItem())).endsWith(":aetherophasic_casing"))
    ok(casing,"item missing after closing recipe GUI, screen="+c.screen+" active="+source.getActive()
        +" projection="+source.getElements().size())
    click(c,casing,1)
    console.info("[ESC-QA] USES native GUI open="+j.getRecipesGui().isOpen())
    pending(500)
})
steps.push((c,j)=>{
    if (j.getRecipesGui().isOpen()) { shot(c,"uses"); c.screen.onClose() }; Option.ENABLED.set(false); pending(600)
})
steps.push((c,j)=>{
    bench(j,false); bench(j,true)
    j.getIngredientFilter().setFilterText("@gt_shanhai")
    Option.ENABLED.set(false)
    pending(800)
})
steps.push((c,j)=>{ measureStart(false); pending(2600) })
steps.push((c,j)=>{ measureEnd(false); shot(c,"native-unfolded"); Option.ENABLED.set(true); pending(800) })
steps.push((c,j)=>{ measureStart(true); pending(2600) })
steps.push((c,j)=>{ measureEnd(true); shot(c,"native-folded-full"); console.info("[ESC-QA] COMPLETE"); pending(800) })
steps.push((c,j)=>c.stop())
ClientEvents.tick(()=>{
    var c=MC.getInstance(), jei=Plugin.getRuntime(), now=Date.now()
    if (!c.player || !jei || step>=steps.length || c.getOverlay()) return
    if (expectedGame && String(c.gameDirectory).split(String.fromCharCode(92)).join("/").replace(/\/$/,"")!==expectedGame) return
    var server=c.getSingleplayerServer()
    if (!server || server.getPlayerList().getPlayers().size()!==1) return
    var published
    try { published=server.isPublished() } catch(e) { published=server.m_6992_() }
    if (published) return
    if (!begins) begins=now+1600
    if (now<begins || now<due) return
    try { steps[step++](c,jei) }
    catch(e) { console.error("[ESC-QA] FAILED step="+step+" "+e); step=steps.length; c.stop() }
})
})()
