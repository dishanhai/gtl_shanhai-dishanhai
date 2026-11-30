// Copy to kubejs/client_scripts in the Forge 2001.6.5 guide test instance.
ClientEvents.highPriorityAssets(event => {
    var magnets = String(GuideDocuments.registry('block', 'gt_shanhai'))
    if (!magnets.includes('gt_shanhai:star_lifter_magnet')) {
        throw new Error('UKD fixture cannot find the Star Lifter magnetic coupler')
    }
    GuideDocuments.json(event, 'kubejs:ukd_acceptance', 'en_us', {
        title: 'UKD generated guide',
        content: [{
            type: 'paragraph',
            children: [{type: 'text', text: 'UKD generated registry entry '},
                {type: 'uge:block', value: 'gt_shanhai:star_lifter_magnet'}]
        }]
    })
    GuideDocuments.markdown(event, 'kubejs:ukd_markdown', 'en_us',
        '# UKD generated Markdown {#fixture}\n\n[Generated guide](doc:kubejs:ukd_acceptance)')
    GuideDocuments.patch(event, 'kubejs:ukd_patch', 'kubejs:ukd_acceptance', 'en_us', {
        priority: 10,
        operations: [{op: 'append-markdown', markdown: '## Pack notes {#pack-notes}\n\nUKD patch evidence.'}]
    })
    console.info('[UKD-QA] GENERATED')
})

var UkdMinecraft = Java.loadClass('net.minecraft.client.Minecraft')
var UkdCommands = Java.loadClass('net.minecraftforge.client.ClientCommandHandler')
var UkdGuideResources = Java.loadClass('com.dishanhai.gt_shanhai.client.guide.GuideResources')
var UkdGuideId = Java.loadClass('com.dishanhai.uge.GuideId')
var ukdStep = 0
var ukdNext = 0

function ukdCheck(condition, name) {
    if (!condition) throw new Error(name)
    console.info('[UKD-QA] PASS ' + name)
}

function ukdHover(screen, expression) {
    for (var widget of screen.children()) {
        if (!String(widget.getClass().getName()).endsWith('ArchivePane')) continue
        for (var y = widget.getY(); y < widget.getY() + widget.getHeight(); y += 3) {
            for (var x = widget.getX(); x < widget.getX() + widget.getWidth(); x += 3) {
                var label = widget.hoverLabel(x, y)
                if (label != null && expression.test(String(label.getString()))) return [x, y]
            }
        }
    }
    return null
}

function ukdField(owner, name) {
    var field = owner.getClass().getDeclaredField(name)
    field.setAccessible(true)
    return field.get(owner)
}

function ukdClick(screen, point) {
    screen.mouseClicked(point[0], point[1], 0)
    screen.mouseReleased(point[0], point[1], 0)
}

function ukdButton(screen, expression) {
    for (var widget of screen.children()) {
        if (!String(widget.getClass().getName()).endsWith('Button')) continue
        if (!expression.test(String(widget.getMessage().getString()))) continue
        ukdClick(screen, [widget.getX() + 4, widget.getY() + 4])
        return true
    }
    return false
}

function ukdAction(screen, expression) {
    for (var widget of screen.children()) {
        if (!String(widget.getClass().getName()).endsWith('ArchivePane')) continue
        for (var block of ukdField(widget, 'blocks')) {
            for (var action of block.getActions()) {
                if (!expression.test(String(action.getLabel().getString()))) continue
                var point = [widget.getContentLeft() + action.getLeft() + 3,
                    widget.getY() + block.getTop() - widget.getOffset() + action.getTop() + 4]
                return [point, action.getLeft(), widget.getContentWidth(), block.getHeight()]
            }
        }
    }
    return null
}

ClientEvents.tick(() => {
    var client = UkdMinecraft.getInstance()
    if (!client.level || !client.player || ukdStep > 26) return
    var now = Date.now()
    if (ukdNext === 0) ukdNext = now + 7000
    if (now < ukdNext) return
    try {
        var screen = client.screen
        var archive = screen != null && String(screen.getClass().getName()).endsWith('StellarEngineeringArchive')
        if (ukdStep === 0) {
            ukdCheck(UkdCommands.runCommand('ukn gt_shanhai:star_lifter#magnetic-coupling'), 'open Markdown section')
        } else if (ukdStep === 1) {
            ukdCheck(archive, 'Markdown archive rendered')
            ukdCheck(ukdHover(screen, /结构模板中定义的位置|結構範本中定義的位置|defined positions/),
                'Markdown term tooltip resolved from native JSON')
            var link = ukdHover(screen, /摘星者部件档案|摘星者部件檔案|Star Lifter Components/)
            ukdCheck(link != null, 'included JSON link has a rendered preview')
            screen.mouseClicked(link[0], link[1], 0)
            screen.mouseReleased(link[0], link[1], 0)
        } else if (ukdStep === 2) {
            ukdCheck(archive, 'clicked JSON link rendered in archive')
            screen.onClose()
            ukdCheck(UkdCommands.runCommand('ukn kubejs:ukd_acceptance#pack-notes'), 'open KubeJS document at patched section')
        } else if (ukdStep === 3) {
            ukdCheck(archive, 'KubeJS JSON and Markdown patch are visible')
            screen.onClose()
            ukdCheck(UkdCommands.runCommand('ukn kubejs:ukd_markdown#fixture'), 'open KubeJS Markdown')
        } else if (ukdStep === 4) {
            ukdCheck(archive, 'KubeJS Markdown rendered')
            screen.onClose()
            ukdCheck(UkdCommands.runCommand('ukn gt_shanhai:star_lifter#magnetic-coupling'), 'open annotated example')
        } else if (ukdStep === 5) {
            var line = ukdAction(screen, /Engineering review|工程审阅|工程審閱/)
            ukdCheck(line != null, 'authored margin attached to heading')
            console.info('[UKD-QA] margin x=' + line[1] + ' width=' + line[2])
            if (line[1] === 0) ukdClick(screen, line[0])
            var term = ukdHover(screen, /结构模板中定义的位置|結構範本中定義的位置|defined positions/)
            ukdCheck(term != null, 'semantic term tooltip')
            ukdClick(screen, term)
        } else if (ukdStep === 6) {
            ukdCheck(String(screen.getClass().getName()).endsWith('KnowledgeConnectionsScreen'), 'open semantic destinations from text')
            ukdCheck(ukdButton(screen, /Engineering drawing|工程图|工程圖/), 'open engineering SVG')
        } else if (ukdStep === 7) {
            ukdCheck(String(screen.getClass().getName()).endsWith('GuideSvgScreen') && ukdField(screen, 'drawing') != null,
                'SVG texture and element callout rendered')
            ukdCheck(ukdButton(screen, /Related knowledge|关联知识|關聯知識/), 'SVG opens reverse connections')
        } else if (ukdStep === 8) {
            ukdCheck(ukdButton(screen, /3D model|三维模型|三維模型/), 'SVG selection opens model')
        } else if (ukdStep === 9) {
            var projection = ukdField(screen, 'projection')
            var part = ukdField(projection, 'guidePart')
            ukdCheck(part != null && String(part.surface()) === 'MAGNET', 'real magnet surface is selected')
            var hit = ukdField(projection, 'guideHit')
            ukdCheck(!hit.getFirst().isEmpty(), 'visible projected magnet callout has a click target')
            ukdClick(screen, [hit.getFirst().getFirst() + 2, hit.getSecond().getFirst() + 2])
        } else if (ukdStep === 10) {
            ukdCheck(String(screen.getClass().getName()).endsWith('KnowledgeConnectionsScreen'), 'model callout opens reverse connections')
            ukdCheck(ukdButton(screen, /Stellar engineering mind map|恒星工程思维导图|恆星工程心智圖|恆星工程思維導圖/),
                'model selection opens semantic graph node')
        } else if (ukdStep === 11) {
            ukdCheck(String(screen.getClass().getName()).endsWith('KnowledgeGraphScreen') && ukdField(screen, 'state').getSelected() >= 0,
                'mind map highlights selected node')
            ukdCheck(ukdButton(screen, /Related knowledge|关联知识|關聯知識/), 'mind map opens reverse connections')
        } else if (ukdStep === 12) {
            ukdCheck(ukdButton(screen, /Stellar deconstruction flow|恒星资源采集流程|恆星資源採集流程/),
                'mind map selection opens flow chart')
        } else if (ukdStep === 13) {
            ukdCheck(String(screen.getClass().getName()).endsWith('KnowledgeGraphScreen') && ukdField(screen, 'state').getSelected() >= 0,
                'flow chart highlights selected node')
            screen.onClose()
            client.screen.onClose()
            UkdCommands.runCommand('ukn gt_shanhai:star_lifter')
        } else if (ukdStep === 14) {
            var add = ukdAction(screen, /Add private note|添加私人笔记|新增私人筆記/)
            ukdCheck(add != null, 'private note control exposed')
            ukdClick(screen, add[0])
        } else if (ukdStep === 15) {
            ukdCheck(String(screen.getClass().getName()).endsWith('GuideNoteEditor'), 'private note opens editor')
            ukdField(screen, 'field').setValue('UKD private acceptance note')
            ukdCheck(ukdButton(screen, /^Save$|^保存$|^儲存$/), 'save private note')
        } else if (ukdStep === 16) {
            screen.onClose()
            UkdCommands.runCommand('ukn gt_shanhai:star_lifter')
        } else if (ukdStep === 17) {
            ukdCheck(ukdAction(screen, /^Private notes$|^私人笔记$|^私人筆記$/) != null, 'reopened guide exposes saved note')
            screen.onClose()
            ukdCheck(UkdCommands.runCommand('ugs inspect gt_shanhai:star_lifter'), 'open UGS Knowledge Inspector')
        } else if (ukdStep === 18) {
            ukdCheck(String(screen.getClass().getName()).endsWith('KnowledgeInspectorScreen'), 'UGS inspector rendered')
            ukdCheck(ukdButton(screen, /^(AST|语法树|語法樹)$/), 'open Markdown AST inspector tab')
        } else if (ukdStep === 19) {
            ukdCheck(ukdField(screen, 'lines').size() > 10, 'UGS displays parsed Markdown AST')
            screen.onClose()
            UkdCommands.runCommand('ugs inspect gt_shanhai:star_lifter_components')
        } else if (ukdStep === 20) {
            ukdCheck(ukdButton(screen, /^(AST|语法树|語法樹)$/), 'open JSON AST inspector tab')
        } else if (ukdStep === 21) {
            ukdCheck(String(ukdField(screen, 'lines').get(0)).includes('JSON Schema'), 'UGS displays JSON Schema validation')
            screen.onClose()
            UkdCommands.runCommand('ugs inspect kubejs:ukd_acceptance')
        } else if (ukdStep === 22) {
            ukdCheck(ukdButton(screen, /^(Sources|来源|來源)$/), 'open KubeJS source inspector tab')
        } else if (ukdStep === 23) {
            var source = String(ukdField(screen, 'lines'))
            ukdCheck(source.includes('ClientEvents.highPriorityAssets') && source.includes('GuideDocuments.json'),
                'UGS displays KubeJS event and registration API')
            screen.onClose()
            UkdCommands.runCommand('ukn gt_shanhai:star_lifter#magnetic-coupling')
        } else if (ukdStep === 24) {
            screen.resize(client, 420, 320)
            var compact = ukdAction(screen, /Engineering review|工程审阅|工程審閱/)
            ukdCheck(compact != null && compact[1] === 0, 'compact archive places margin in reading flow')
            var main = ukdField(screen, 'main')
            main.jumpTo('magnetic-coupling', 0)
        } else if (ukdStep === 25) {
            var margin = ukdAction(screen, /Engineering review|工程审阅|工程審閱/)
            ukdClick(screen, margin[0])
            var expanded = ukdAction(screen, /Engineering review|工程审阅|工程審閱/)
            ukdCheck(expanded[3] > margin[3], 'compact margin expands the existing card')
        } else {
            if (client.getResourcePackRepository().getSelectedIds().contains('file/ukd_acceptance_override')) {
                var build = UkdGuideResources.INSTANCE.getLatestBuild()
                var id = UkdGuideId.parse('gt_shanhai:star_lifter_components')
                var document = build.getLibrary().getDocuments().get(id)
                var stack = build.getOverrides().get(document.getOrigin().getResource())
                ukdCheck(String(document.getMetadata().get('subtitle')) === 'UGE resource pack precedence fixture',
                    'resource pack document overrides mod resource')
                ukdCheck(stack.size() >= 2 && String(stack.get(stack.size() - 1)).includes('ukd_acceptance_override'),
                    'runtime snapshot exposes ordered resource pack stack')
            }
            console.info('[UKD-QA] COMPLETE')
            client.stop()
        }
        ukdStep++
        ukdNext = now + 1200
    } catch (error) {
        console.error('[UKD-QA] FAIL step=' + ukdStep + ' ' + error)
        ukdStep = 99
        client.stop()
    }
})
