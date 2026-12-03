// Author: dishanhai
// Run in an isolated Forge fixture with the UKN VNext test document in kubejs/assets.
var resumeFromSavedNote = false
var MC = Java.loadClass('net.minecraft.client.Minecraft')
var Commands = Java.loadClass('net.minecraftforge.client.ClientCommandHandler')
var Screenshot = Java.loadClass('net.minecraft.client.Screenshot')
var GLFW = Java.loadClass('org.lwjgl.glfw.GLFW')
var Config = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig')
var Layout = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig$KnowledgeLayout')
var Notes = Java.loadClass('com.dishanhai.gt_shanhai.client.guide.GuidePrivateNotes')
var Profile = Java.loadClass('com.dishanhai.gt_shanhai.client.guide.ArchivePerformance')
var List = Java.loadClass('java.util.ArrayList')
var Set = Java.loadClass('java.util.HashSet')
var Map = Java.loadClass('java.util.HashMap')
var stage = 0, after = 0, archive, clipboard, baseNotes
var clipboardBefore = null, fixtureClipboard = null
var revisionReload = null, revisionDeadline = 0, revisionPatch = null, beforeLocation = null
var toolbarDeadline = 0
var searchDeadline = 0

function check(value, label) {
    if (!value) throw new Error(label)
    console.info('[UKN-VNEXT] PASS ' + label)
}
function field(object, name) {
    var f = object.getClass().getDeclaredField(name)
    f.setAccessible(true)
    return f.get(object)
}
function click(screen, x, y, button) {
    button = button || 0
    return screen.mouseClicked(x,y,button) && (button === 1 || screen.mouseReleased(x,y,button))
}
function widget(screen, suffix) {
    for (var w of screen.children()) {
        var message = w.getMessage && w.getMessage()
        var key = message && message.getContents().getKey && message.getContents().getKey()
        if (key && String(key).endsWith(suffix) && w.visible && w.active) return w
    }
    throw new Error('missing widget ' + suffix)
}
function clickWidget(screen, suffix) {
    var w = widget(screen, suffix)
    return click(screen, w.getX()+w.getWidth()/2, w.getY()+w.getHeight()/2)
}
function screenIs(screen, name) { return screen && String(screen.getClass().getName()).endsWith(name) }
function selectPoint(pane, label, end) {
    for (var block of field(pane,'blocks')) for (var area of field(block,'text')) {
        var content = field(area, 'content')
        if (!String(content.text()).startsWith(label)) continue
        var row = new List(content.layout().lines()).get(0)
        var fragment = new List(row.fragments()).get(0), box = fragment.bounds(), scale = Number(field(area,'scale'))
        return [pane.getContentLeft() + Number(field(block,'left')) + Number(field(area,'left')) +
            (box.x() + (end ? box.width() - 1 : 1))*scale,
            pane.getY() + Number(field(block,'top')) + Number(field(area,'top')) -
            Math.round(pane.getOffset() - Number(field(pane,'pageOffset'))) + (box.y() + 3)*scale]
    }
    throw new Error('missing paragraph ' + label)
}
function paneAction(screen, pane, predicate) {
    for (var block of field(pane,'blocks')) for (var action of field(block,'actions')) {
        var id = field(action, 'id')
        if (!predicate(id)) continue
        var localY = Number(field(block,'top')) + Number(field(action,'top')) + Number(field(action,'height')) / 2
        if (localY >= pane.getOffset() + pane.getHeight() || localY < pane.getOffset()) {
            pane.jump(Math.max(0, localY - pane.getHeight() / 2))
        }
        return click(screen,
            pane.getContentLeft() + Number(field(block,'left')) + Number(field(action,'left')) + Number(field(action,'width')) / 2,
            pane.getY() + localY - Math.round(pane.getOffset() - Number(field(pane,'pageOffset'))))
    }
    return false
}
function toolbar(screen, index) {
    var layer = field(screen,'selectionToolbar'), bounds = field(layer, 'bounds')
    if (!bounds) throw new Error('selection toolbar is outside the visible viewport')
    var w = Math.floor((bounds.width()-4)/5)
    return click(screen,bounds.x()+2+w*(index+.5),bounds.y()+12)
}
function toolbarReady(screen) {
    var layer = field(screen,'selectionToolbar'), bounds = field(layer,'bounds')
    return bounds && Number(field(layer,'visibleHeight')) === bounds.height()
}
function shot(client, label) { Screenshot.grab(client.gameDirectory,'ukn-vnext-' + label + '.png',client.getMainRenderTarget(),()=>{}) }
function restoreClipboard(client) {
    if (clipboardBefore !== null && fixtureClipboard === String(client.keyboardHandler.getClipboard())) {
        client.keyboardHandler.setClipboard(clipboardBefore)
    }
}
function resize(client, w, h, scale) {
    var win = client.getWindow()
    GLFW.glfwSetWindowAttrib(win.getWindow(),131077,0)
    win.setWindowed(w,h)
    GLFW.glfwSetWindowSize(win.getWindow(),w,h)
    client.resizeDisplay()
    win.setGuiScale(scale)
    if (client.screen) client.screen.resize(client, win.getGuiScaledWidth(), win.getGuiScaledHeight())
}

ClientEvents.tick(() => {
    var client = MC.getInstance(), now = Date.now()
    if (!client.player || stage === 99) return
    if (!after) after = now + 1500
    if (after > now) return
    var screen = client.screen, delay = 650
    try {
        switch (stage) {
        case 0:
            if (screen) screen.onClose()
            Config.setKnowledgeLayout(Layout.STANDARD)
            Config.setKnowledgeUiScale(100)
            Config.setKnowledgeTextScale(100)
            Config.setKnowledgeReadingZoom(100)
            Config.setKnowledgePane(Layout.STANDARD,false,0)
            Config.setKnowledgePane(Layout.STANDARD,true,0)
            resize(client,1280,720,2)
            clipboardBefore = String(client.keyboardHandler.getClipboard())
            baseNotes = new List(Notes.INSTANCE.all()).size()
            check(Commands.runCommand('ukn profile start'),'performance sampling starts through command')
            check(Commands.runCommand('ukn gt_shanhai:vnext_acceptance'),'fixture opens through /ukn')
            if (resumeFromSavedNote) {
                stage = 19
            }
            delay = 6000
            break
        case 1:
            archive = screen
            var stats = Array.from(client.getFrameTimer().getLog(), sample => Number(sample)/1e6).filter(sample=>sample>0).sort((a,b)=>a-b)
            if (stats.length > 0) {
                var percentiles = [.50,.95,.99].map(fraction => stats[Math.ceil(stats.length*fraction)-1].toFixed(2))
                console.info('[UKN-COMPARE] reading n=' + stats.length + ' P50=' + percentiles[0] + ' P95=' + percentiles[1] + ' P99=' + percentiles[2])
            }
            var main = field(archive,'main')
            var start = selectPoint(main,'跨段选择',false), end = selectPoint(main,'第二段',true)
            click(archive,start[0],start[1],0)
            click(archive,start[0],start[1],0)
            check(String(main.selectedText()).length > 0 && !String(main.selectedText()).includes('Emoji'),'double-click selects a word')
            click(archive,start[0],start[1],0)
            check(String(main.selectedText()).includes('Emoji 👩‍💻'),'triple-click selects the paragraph')
            check(archive.mouseClicked(start[0],start[1],0),'pointer starts logical selection')
            check(archive.mouseDragged(end[0],end[1],0,end[0]-start[0],end[1]-start[1]),'drag crosses paragraphs')
            check(archive.mouseReleased(end[0],end[1],0),'release completes selection')
            clipboard = String(main.selectedText())
            check(clipboard.includes('跨段选择') && clipboard.includes('\n第二段') && clipboard.includes('👩‍💻'),'plain selection preserves Chinese and emoji across blocks')
            toolbarDeadline = Date.now() + 10000
            break
        case 2:
            if (!toolbarReady(archive) && now < toolbarDeadline) { after = now + 150; return }
            shot(client,'selection')
            check(toolbar(archive,0) && String(client.keyboardHandler.getClipboard()) === clipboard,'toolbar copies plain text')
            fixtureClipboard = clipboard
            check(toolbar(archive,1) && String(client.keyboardHandler.getClipboard()).startsWith('{'),'rich copy preserves component JSON')
            fixtureClipboard = String(client.keyboardHandler.getClipboard())
            resize(client,1500,850,3)
            toolbarDeadline = Date.now() + 10000
            break
        case 3:
            if (!toolbarReady(archive) && now < toolbarDeadline) { after = now + 150; return }
            check(String(field(archive,'main').selectedText()) === clipboard,'GUI Scale reflows the same selection')
            check(toolbar(archive,3) && screenIs(client.screen,'GuideNoteEditor'),'toolbar opens anchored note editor')
            break
        case 4:
            field(screen,'field').setValue('VNext fixture note\n中文 ë 👩‍🔬 observation')
            field(screen,'tags').setValue('fixture, 中文')
            field(screen,'explanation').setValue('Unique observation from the private annotation')
            var draft = widget(screen,'notes.preview')
            var first = selectPoint(draft,'VNext fixture note',false), last = selectPoint(draft,'中文 ë',true)
            check(screen.mouseClicked(first[0],first[1],0),'note preview captures its pointer')
            check(screen.mouseDragged(last[0],last[1],0,last[0]-first[0],last[1]-first[1]),'note preview accepts cross-paragraph drag')
            screen.mouseReleased(last[0],last[1],0)
            check(String(draft.selectedText()).includes('\n中文 ë 👩‍🔬'),'note preview selects mixed-script graphemes')
            delay = 300
            stage = 39
            break
        case 40:
            check(clickWidget(screen,'notes.mark_body'),'mark private note selection')
            check(clickWidget(screen,'notes.style.underline'),'change permanent mark style')
            check(clickWidget(screen,'notes.mark_body'),'add overlapping marks to the same glyphs')
            check(clickWidget(screen,'notes.save'),'save note from editor')
            stage = 4
            break
        case 5:
            check(client.screen === archive,'asynchronous save returns to reading workspace')
            var savedNotes = new List(Notes.INSTANCE.all())
            check(savedNotes.size() === baseNotes + 1,'note is persisted once')
            var saved = savedNotes.get(baseNotes)
            check(new List(saved.getRanges()).size() === 2 && new List(saved.getTags()).size() === 2,'two anchor ranges and tags saved in one note')
            check(new List(saved.getBodyMarks()).size() === 4,'two styles persisted over both private paragraphs')
            shot(client,'annotated')
            archive.onClose()
            check(Commands.runCommand('ukn gt_shanhai:vnext_acceptance'),'reopen saved dossier')
            break
        case 6:
            archive = screen
            check(new Map(field(field(archive,'guide'),'noteLocations')).size() === 1,'reopened document resolves both segments and the notebook jump')
            var reader = field(archive,'main'), point = selectPoint(reader,'跨段选择',false)
            check(click(archive,point[0],point[1],0),'inline annotation opens editor')
            check(screenIs(client.screen,'GuideNoteEditor'),'inline annotation owns click input')
            check(new List(field(client.screen,'marks')).size() === 4,'reopened editor restores the overlapping marks')
            client.screen.onClose()
            check(clickWidget(archive,'archive.products'),'open product page')
            delay = 1600
            break
        case 7:
            check(paneAction(archive,field(archive,'index'),id=>String(id)==='filters'),'open real product candidates')
            check(screenIs(client.screen,'ArchiveFacets$Picker'),'facet picker gets its own input layer')
            break
        case 8:
            check(paneAction(screen,field(screen,'list'),id=>String(id).includes('dimension=department')),'queue department filter')
            check(new Set(field(field(screen,'draft'),'conditions')).size()===1 &&
                new Set(field(field(screen,'applied'),'conditions')).size()===0,'pending selection is isolated from applied filters')
            shot(client,'facets')
            check(clickWidget(screen,'facet.apply_count'),'apply filter selection')
            check(new Set(field(field(archive,'pages'),'productFilters')).size()===1,'archive receives the committed filter')
            break
        case 9:
            check(paneAction(archive,field(archive,'index'),id=>String(id)==='filters-reset'),'reset filter in the catalog')
            var model = String(field(archive,'controller').getModel())
            check(paneAction(archive,field(archive,'index'),id=>String(id).startsWith('UUHI-') && String(id)!==model),'switch to a different product model')
            delay = 1300
            break
        case 10:
            var projection = field(archive,'projection')
            var target = field(field(projection,'itemViewport'),'target')
            check(target != null && target.getDepthTextureId() > 0,'ordinary item preview has a dedicated depth attachment')
            var x = projection.getX()+projection.getWidth()/2, y = projection.getY()+projection.getHeight()/2
            check(archive.mouseScrolled(x,y,1),'product viewport accepts zoom input')
            check(archive.keyPressed(70,0,0),'product viewport enters fullscreen')
            delay = 1000
            break
        case 11:
            shot(client,'product-fullscreen')
            check(archive.keyPressed(256,0,0) && client.screen === archive,'fullscreen returns to the same workspace')
            for (var line of Profile.report()) console.info('[UKN-VNEXT] FRAME ' + line)
            archive.onClose()
            resize(client,1280,720,2)
            check(Commands.runCommand('ukn gt_shanhai:vnext_acceptance'),'open source for notebook smoke test')
            delay = 900
            break
        case 12:
            archive = screen
            check(paneAction(archive,field(archive,'index'),id=>String(id)==='notebook'),'open private notebook from the reading index')
            check(screenIs(client.screen,'GuideNotebookScreen'),'notebook is an independent workspace')
            break
        case 13:
            shot(client,'notebook')
            check(clickWidget(screen,'notes.export'),'export the versioned notebook through the clipboard')
            break
        case 14:
            fixtureClipboard = String(client.keyboardHandler.getClipboard())
            check(JSON.parse(fixtureClipboard).version === 3,'notebook backup declares the note-body mark format')
            check(clickWidget(screen,'notes.import'),'queue import of existing backup')
            break
        case 15:
            check(new List(Notes.INSTANCE.all()).size() === baseNotes + 1,'reimport of the same backup preserves one copy')
            screen.onClose()
            var input = field(archive,'search')
            archive.mouseClicked(input.getX()+5,input.getY()+8,0)
            archive.mouseReleased(input.getX()+5,input.getY()+8,0)
            for (var c of 'Unique observation') archive.charTyped(c,0)
            check(field(archive,'commandSearch'),'entering text opens global search')
            searchDeadline = Date.now() + 30000
            break
        case 16:
            var hits = new List(field(field(archive,'guide'),'visibleHits'))
            var privateIndex = -1
            for (var hitIndex = 0; hitIndex < hits.size(); hitIndex++) {
                if (field(hits.get(hitIndex),'note') !== null) { privateIndex = hitIndex; break }
            }
            if (privateIndex < 0 && now < searchDeadline) { after = now + 150; return }
            check(privateIndex >= 0,'global search finds explanation stored inside a private note')
            var arrowsHandled = true
            for (var arrow = 0; arrow <= privateIndex; arrow++)
                arrowsHandled = archive.keyPressed(GLFW.GLFW_KEY_DOWN,0,0) && arrowsHandled
            check(arrowsHandled,'arrow key chooses a result while search has text focus')
            check(archive.keyPressed(GLFW.GLFW_KEY_ENTER,0,0),'Enter opens the private note source')
            check(archive.getFocused() === field(archive,'main'),'search navigation restores reading focus')
            check(clickWidget(archive,'navigation.workspace_mode'),'open workspace modes from reading view')
            break
        case 17:
            check(clickWidget(screen,'layout.split'),'switch to split reading mode')
            var primary = field(archive,'main'), comparison = field(archive,'comparison')
            check(archive.children().contains(primary) && archive.children().contains(comparison),
                'both rich readers are visible and addressable at windowed GUI scale')
            check(primary.getX()+primary.getWidth() < comparison.getX(),'reader clips do not overlap')
            var divider = (primary.getX()+primary.getWidth()+comparison.getX())/2
            var dividerY = primary.getY()+primary.getHeight()/2
            check(archive.mouseClicked(divider,dividerY,0) && archive.mouseDragged(divider+15,dividerY,0,15,0),
                'grab and drag the divider between the reading panes')
            check(archive.mouseReleased(divider+15,dividerY,0) && Config.knowledgeSplitPercent() > 50,
                'releasing the divider saves its width')
            stage = 49
            break
        case 50:
            shot(client,'split')
            check(clickWidget(archive,'navigation.workspace_mode'),'open workspace modes from split view')
            stage = 17
            break
        case 18:
            check(clickWidget(screen,'layout.fullscreen'),'select native fullscreen from split reader')
            break
        case 19:
            check(client.getWindow().isFullscreen(),'native window entered fullscreen')
            check(archive.keyPressed(GLFW.GLFW_KEY_ESCAPE,0,0),'Esc exits fullscreen mode')
            break
        case 20:
            if (resumeFromSavedNote) {
                check(screenIs(screen,'StellarEngineeringArchive') && new List(Notes.INSTANCE.all()).size() === 1,
                    'restart restores the persisted note in the reading workspace')
                archive = screen
            }
            check(!client.getWindow().isFullscreen() && client.screen === archive,'windowed archive retains the document')
            var docPane = field(archive,'main')
            for (var sw = 0; sw < 3; sw++) {
                if (!clickWidget(archive,'navigation.space')) throw new Error('navigation toggle lost pointer ownership')
                if (!clickWidget(archive,'navigation.space')) throw new Error('navigation toggle could not reverse')
            }
            check(archive.children().contains(docPane),'rapid sidebar reversal keeps the reader attached')
            archive.onClose()
            check(client.screen === null && client.mouseHandler.isMouseGrabbed(),'closing UKN restores world input')
            check(Commands.runCommand('ukn gt_shanhai:ukn_stress/long_reader'),'open the long dossier from the normal command')
            stage = 23
            break
        case 60:
            archive = screen
            beforeLocation = String(new List(new Map(field(field(archive,'guide'),'noteLocations')).values()).get(0))
            var locale = String(client.getLanguageManager().getSelected())
            revisionPatch = client.gameDirectory.toPath()['resolve(java.lang.String)']('kubejs/assets/gt_shanhai/guide/patches/' +
                locale + '/gt_shanhai/vnext_acceptance/workbench.json')
            JsonIO.write(revisionPatch, JsonIO.parseRaw('{"schemaVersion":1,"operations":[{"op":"insert-after","target":"source",' +
                '"content":[{"type":"paragraph","text":"新增档案说明段落。"}]}]}'))
            revisionReload = client.reloadResourcePacks()
            revisionDeadline = now + 60000
            stage = 20
            break
        case 21:
            if ((!revisionReload.isDone() || client.overlay !== null) && now < revisionDeadline) {
                after = now + 500
                return
            }
            var locations = new Map(field(field(archive,'guide'),'noteLocations'))
            var currentLocation = locations.size() === 1 ? String(new List(locations.values()).get(0)) : ''
            if ((!currentLocation || currentLocation === beforeLocation) && now < revisionDeadline) {
                after = now + 500
                return
            }
            check(revisionReload.isDone() && !revisionReload.isCompletedExceptionally() && client.overlay === null,
                'client reloaded modified dossier resources and returned to the reader')
            check(currentLocation && beforeLocation !== currentLocation,
                'old note resolves into the moved content block after revision (' + beforeLocation + ' → ' + currentLocation + ')')
            check(archive.children().contains(field(archive,'contents')) || clickWidget(archive,'navigation.contents'),
                'open the current research pane')
            break
        case 22:
            check(paneAction(archive,field(archive,'contents'),id=>String(id)==='revision'),'open actual authored revision comparison')
            break
        case 23:
            check(screenIs(screen,'GuideRevisionScreen') && new List(field(screen,'shown')).size() > 0,
                'prior and current document publish a rendered textual difference')
            shot(client,'revision')
            screen.onClose()
            JsonIO.write(revisionPatch, null)
            revisionPatch = null
            archive.onClose()
            console.info('[UKN-VNEXT] COMPLETE')
            restoreClipboard(client)
            stage = 99
            client.stop()
            return
        case 24:
            archive = screen
            var longReader = field(archive,'main'), largeTree = field(archive,'index')
            check(new List(field(longReader,'blocks')).size() > 400,'stress dossier creates more than 400 rich blocks')
            check(new List(field(largeTree,'blocks')).size() >= 1200,'the knowledge tree shows all indexed stress dossiers')
            check(paneAction(archive,longReader,id=>String(id)==='details'),'expand the authored rich-content fold')
            var mathFound = false, pictureFound = false
            for (var readerBlock of field(longReader,'blocks')) for (var readerArea of field(readerBlock,'text')) {
                var richBlock = field(readerArea,'content')
                if (String(richBlock.text()).includes('E = mc²')) mathFound = true
                for (var readerLine of richBlock.layout().lines()) for (var run of readerLine.fragments()) {
                    if (String(run.node().getClass().getSimpleName()) === 'ImageNode') pictureFound = true
                }
            }
            check(mathFound && pictureFound,'fold renders a Unicode formula and a texture-backed rich image')
            for (var pulse = 0; pulse < 16; pulse++) {
                archive.mouseScrolled(longReader.getX()+10,longReader.getY()+12,-3)
                archive.mouseScrolled(largeTree.getX()+10,largeTree.getY()+12,-3)
            }
            break
        case 25:
            var reading = field(archive,'main'), tree = field(archive,'index')
            check(reading.getOffset() > 0 && tree.getOffset() > 0,'rapid scroll moves the long document and large tree independently')
            var stressInput = field(archive,'search')
            archive.mouseClicked(stressInput.getX()+5,stressInput.getY()+8,0)
            archive.mouseReleased(stressInput.getX()+5,stressInput.getY()+8,0)
            for (var wordUnit of 'target 1199') archive.charTyped(wordUnit,0)
            check(field(field(archive,'guide'),'searching') && archive.mouseScrolled(reading.getX()+10,reading.getY()+12,-2),
                'the reader accepts scrolling while a large-index search is pending')
            searchDeadline = Date.now() + 30000
            break
        case 26:
            if (new List(field(field(archive,'guide'),'visibleHits')).size() === 0 && now < searchDeadline) {
                after = now + 150
                return
            }
            check(new List(field(field(archive,'guide'),'visibleHits')).size() > 0,'stress query returns results from the live index')
            for (var sampled of Profile.report()) console.info('[UKN-VNEXT] STRESS ' + sampled)
            check(archive.keyPressed(GLFW.GLFW_KEY_ESCAPE,0,0),'Esc closes search without closing the current dossier')
            break
        case 27:
            check(paneAction(archive,field(archive,'index'),id=>String(id)==='facets'),'open archive filter previews')
            break
        case 28:
            check(paneAction(screen,field(screen,'list'),id=>String(id).includes('dimension=department') &&
                String(id).includes('heavy_industries')),'preview filter by department')
            check(paneAction(screen,field(screen,'list'),id=>String(id).includes('dimension=knowledge_level') &&
                String(id).includes('value=K3')),'combine with technology level')
            check(new Set(field(field(screen,'draft'),'conditions')).size() === 2 &&
                new Set(field(field(screen,'applied'),'conditions')).size() === 0 &&
                field(field(screen,'preview'),'matches').size() >= 1200,'combined preview counts real dossiers before applying')
            check(clickWidget(screen,'facet.apply_count'),'apply the combined filters')
            break
        case 29:
            check(new Set(field(field(archive,'guide'),'filters')).size() === 2,'the expanded tree retains both constraints')
            archive.onClose()
            check(Commands.runCommand('ukn gt_shanhai:vnext_acceptance'),'reopen the original dossier for hot reload')
            stage = 59
            break
        }
        stage++
        after = now + delay
    } catch (error) {
        if (revisionPatch !== null) {
            try { JsonIO.write(revisionPatch, null) } catch (cleanup) { console.warn(String(cleanup)) }
        }
        console.error('[UKN-VNEXT] FAIL stage=' + stage + ' ' + error)
        restoreClipboard(client)
        shot(client,'failed-' + stage)
        stage = 99
        client.stop()
    }
})
