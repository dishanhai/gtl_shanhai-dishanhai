// Run in an isolated Forge client with the Chaos-Verification save and native JEI.
;(function () {
    var MC = Java.loadClass('net.minecraft.client.Minecraft')
    var ItemStack = Java.loadClass('net.minecraft.world.item.ItemStack')
    var Resource = Java.loadClass('net.minecraft.resources.ResourceLocation')
    var Registries = Java.loadClass('net.minecraftforge.registries.ForgeRegistries')
    var Inventory = Java.loadClass('net.minecraft.client.gui.screens.inventory.InventoryScreen')
    var Font = Java.loadClass('net.minecraft.client.gui.Font')
    var Screen = Java.loadClass('net.minecraft.client.gui.screens.Screen')
    var Screenshot = Java.loadClass('net.minecraft.client.Screenshot')
    var GLFW = Java.loadClass('org.lwjgl.glfw.GLFW')
    var Plugin = Java.loadClass('com.dishanhai.gt_shanhai.client.ShanhaiJEIPlugin')
    var Overlay = Java.loadClass('com.dishanhai.gt_shanhai.client.jei.series.SeriesInputEvents')
    var Platform = Java.loadClass('com.dishanhai.gt_shanhai.client.jei.series.SeriesJeiPlatform')
    var Forge = Java.loadClass('net.minecraftforge.common.MinecraftForge')
    var Post = Java.loadClass('net.minecraftforge.client.event.ScreenEvent$Render$Post')
    var Press = Java.loadClass('net.minecraftforge.client.event.ScreenEvent$MouseButtonPressed$Pre')
    var Release = Java.loadClass('net.minecraftforge.client.event.ScreenEvent$MouseButtonReleased$Pre')
    var Key = Java.loadClass('net.minecraftforge.client.event.ScreenEvent$KeyPressed$Pre')
    var Priority = Java.loadClass('net.minecraftforge.eventbus.api.EventPriority')
    var Config = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig')
    var Profile = Java.loadClass('com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile')
    var BooleanFlag = Java.loadClass('java.lang.Boolean')
    var Integer = Java.loadClass('java.lang.Integer')
    var Long = Java.loadClass('java.lang.Long')
    var Double = Java.loadClass('java.lang.Double')
    var baseline = BooleanFlag.getBoolean('gt_shanhai.seriesTooltip.baseline')
    var motionOnly = BooleanFlag.getBoolean('gt_shanhai.seriesTooltip.motionOnly')
    var extended = BooleanFlag.getBoolean('gt_shanhai.seriesTooltip.extended')
    var ids = [
        'alloy','armor','beam','ceramic','shell_joint','ring_joint','deck','matrix','logic','parallel',
        'storage','sync','heat_sink','data_bus','vacuum_duct','matter_duct','switch','exchange',
        'shell_frame','node_hull','converter','confinement','stabilizer','extractor','phase_crystal',
        'controller','capture','decomposer'
    ].map(id => 'gt_shanhai:chaos_' + id)
    ids.push('minecraft:iron_ingot', 'gt_shanhai:guixu_vision_core', 'gt_shanhai:aetherophasic_engine_preview')
    var folders = ['star_harvester','guixu','aetherphase','chaos_computation','millennium','asteria','primordial','nyarlathotep']
    var seriesQuery = '摘星工程 | 归墟工程 | 以太相工程 | 混沌演算工程 | 千载星辰工程 | 裂陨工程 | 原初工程 | 奈亚工程'
    var stages = [], age = 0, due = 0, step = 0, shot = '', film = 0, lastFilm = 0, inventory, move
    var corner = -1, reload = null
    var ae2Screen, ae2Chest, ae2Error, drawItemTooltip, uiSettings

    function log(message) { console.info('[SERIES-TIP] ' + message) }
    function pointer(game, x, y) {
        var w = game.getWindow()
        var px = x * w.getScreenWidth() / w.getGuiScaledWidth(), py = y * w.getScreenHeight() / w.getGuiScaledHeight()
        if (GLFW.glfwGetWindowAttrib(w.getWindow(), 131073) === 1) GLFW.glfwSetCursorPos(w.getWindow(), px, py)
        if (!move) {
            move = game.mouseHandler.getClass().getDeclaredMethod('m_91561_', Long.TYPE, Double.TYPE, Double.TYPE)
            move.setAccessible(true)
        }
        move.invoke(game.mouseHandler, Long.valueOf(String(w.getWindow())), Double.valueOf(px), Double.valueOf(py))
    }
    function slot(game, number) {
        var i = number - 9
        var x = 15 + i % 9 * 18
        var y = i >= 27 ? 149 : 91 + Math.floor(i / 9) * 18
        pointer(game, inventory.getGuiLeft() + x, inventory.getGuiTop() + y)
    }
    function field(object, name) {
        var field = object.getClass().getDeclaredField(name)
        field.setAccessible(true)
        return field.get(object)
    }
    function virtual(id) {
        var grid = field(Plugin.getRuntime().getIngredientListOverlay(), 'contents')
        var iterator = grid.getSlots().iterator(), seen = []
        while (iterator.hasNext()) {
            var slot = iterator.next()
            var item = slot.getElement()
            if (item && String(item.getClass().getName()).endsWith('SeriesGridSource$SeriesSlot')) {
                var path = String(item.getDefinition().getId()).substring(5)
                if (seen.indexOf(path) < 0) seen.push(path)
                if (path === id) return [slot, item, Platform.controller(grid['gtShanhai$source']())]
            }
        }
        throw Error('No JEI slot for ' + id + '; visible ' + seen.join(','))
    }
    function hoverFolder(game, id) {
        var match = virtual(id)
        var r = match[0].getArea()
        pointer(game, r.getX() + r.getWidth() / 2, r.getY() + r.getHeight() / 2)
        return match
    }
    function click(game, x, y) {
        Forge.EVENT_BUS.post(new Press(game.screen, x, y, 0))
        Forge.EVENT_BUS.post(new Release(game.screen, x, y, 0))
    }
    function clickFolder(game, id) {
        var r = virtual(id)[0].getArea()
        click(game, r.getX() + r.getWidth() / 2, r.getY() + r.getHeight() / 2)
    }
    function capture(name) { shot = name }
    function save(game, name) {
        Screenshot.grab(game.gameDirectory, name + '.png', game.getMainRenderTarget(), unused => {})
    }
    function schedule(delay, fn) { stages.push([delay, fn]) }
    function scheduleItem(index) {
        schedule(3, game => slot(game, 9 + index))
        schedule(3, () => capture(ids[index].split(':')[1]))
    }
    function scheduleFolder(id) {
        schedule(10, game => {
            var match = hoverFolder(game, id)
            var matched = 0
            for (var count of match[1].getCounts().values()) matched += Number(count)
            if (matched !== match[1].getMatched() || matched > match[1].getTotal()) throw Error('Category sum for ' + id)
            log('COLLECTION ' + id + ' visible=' + match[1].getTotal() + ' matched=' + matched)
        })
        schedule(5, () => capture('jei-' + id))
    }
    function rapidFolder(id) { schedule(1, game => hoverFolder(game, id)) }
    function options() { return Config.SPEC.getValues().valueMap().get('tooltip').valueMap().get('series').valueMap() }
    function setupAe2(game) {
        var server = game.getSingleplayerServer()
        server.execute(() => {
            try {
                var player = server.getPlayerList().getPlayers().get(0)
                var level = player.serverLevel()
                var pos = player.blockPosition().below(2)
                var set = (where, id) => {
                    var block = Registries.BLOCKS.getValue(new Resource(id))
                    level.setBlockAndUpdate(where, block.defaultBlockState())
                }
                set(pos, 'ae2:chest')
                set(pos.east(), 'ae2:creative_energy_cell')
                ae2Chest = level.getBlockEntity(pos)
                ae2Chest.setCell(Item.of('ae2:item_storage_cell_4k'))
            } catch (error) { ae2Error = String(error) }
        })
    }
    function openAe2(game) {
        var server = game.getSingleplayerServer()
        server.execute(() => {
            try {
                var Key = Java.loadClass('appeng.api.stacks.AEItemKey')
                var Action = Java.loadClass('appeng.api.config.Actionable')
                var Source = Java.loadClass('appeng.api.networking.security.IActionSource')
                var key = Key['of(net.minecraft.world.item.ItemStack)'](Item.of('gt_shanhai:chaos_controller'))
                var player = server.getPlayerList().getPlayers().get(0)
                if (!ae2Chest.isPowered()) throw Error('ME Chest is not powered')
                var accepted = Number(ae2Chest.getCellInventory(0).insert(key, 12345, Action.MODULATE, Source.ofPlayer(player)))
                if (accepted !== 12345 || !ae2Chest.openGui(player)) throw Error('ME Chest insert/open: ' + accepted)
                log('AE2 server accepted=' + accepted)
            } catch (error) { ae2Error = String(error) }
        })
    }
    function scheduleModifiers(name, shift, ctrl) {
        schedule(3, game => { slot(game, 34); log('HOLD_' + (shift && ctrl ? 'SHIFT_CTRL' : shift ? 'SHIFT' : 'CTRL')) })
        schedule(12, () => {
            if (Screen.hasShiftDown() !== shift || Screen.hasControlDown() !== ctrl) {
                log('UNVERIFIED input for ' + name)
            }
            capture(name)
        })
        schedule(8, () => log('RELEASE_MODIFIERS'))
    }

    Forge.EVENT_BUS.addListener(Priority.LOWEST, false, Post, event => {
        if (!(event.getScreen() instanceof Inventory) && event.getScreen() !== ae2Screen) return
        var game = MC.getInstance()
        if (shot) {
            var hovered = ae2Screen === event.getScreen() ? null : inventory.getSlotUnderMouse()
            var subject = hovered && hovered.hasItem() ? String(Registries.ITEMS.getKey(hovered.getItem().getItem())) : '-'
            if (shot.startsWith('chaos_') && subject !== 'gt_shanhai:' + shot) {
                log('FAIL screenshot ' + shot + ' hovered ' + subject)
                shot = ''
                game.stop()
                return
            }
            if (corner >= 0) {
                var g = event.getGuiGraphics()
                try {
                    if (!drawItemTooltip) {
                        drawItemTooltip = g.getClass().getMethod('m_280153_', Font, ItemStack, Integer.TYPE, Integer.TYPE)
                    }
                    drawItemTooltip.invoke(g, game.font, game.player.inventoryMenu.getSlot(34).getItem(),
                        Integer.valueOf(String(corner % 2 ? g.guiWidth() - 2 : 2)),
                        Integer.valueOf(String(corner >= 2 ? g.guiHeight() - 2 : 2)))
                } catch (error) {
                    log('FAIL corner ' + corner + ': ' + error)
                    game.stop()
                }
                corner = -1
            }
            save(game, shot)
            log('FRAME ' + shot + ' scale=' + game.getWindow().getGuiScale() + ' slot=' + subject
                + ' shift=' + Screen.hasShiftDown() + ' ctrl=' + Screen.hasControlDown())
            shot = ''
        }
        var now = Date.now()
        if (film && now - lastFilm >= 43) {
            save(game, 'motion-' + ('0000' + film++).slice(-4))
            lastFilm = now
        }
    })

    schedule(15, (game, jei) => {
        game.options.guiScale().set(Integer.valueOf('2'))
        game.resizeDisplay()
        inventory = new Inventory(game.player)
        game.setScreen(inventory)
        jei.getIngredientFilter().setFilterText(seriesQuery)
        for (var i = 0; i < ids.length; i++) {
            var item = Registries.ITEMS.getValue(new Resource(ids[i]))
            if (item === null) throw Error('Missing registered item ' + ids[i])
            game.player.inventoryMenu.getSlot(9 + i).set(new ItemStack(item))
            if (String(Registries.ITEMS.getKey(game.player.inventoryMenu.getSlot(9 + i).getItem().getItem())) !== ids[i]) {
                throw Error('Wrong stack in fixture slot ' + (9 + i) + ': ' + ids[i])
            }
        }
        log('INVENTORY slots=' + ids.length)
    })
    if (baseline) {
        schedule(20, game => slot(game, 16))
        schedule(6, () => capture('baseline-matrix'))
        schedule(5, game => hoverFolder(game, 'chaos_computation'))
        schedule(6, () => capture('baseline-jei-chaos'))
    } else if (motionOnly) {
        schedule(20, game => slot(game, 9))
        schedule(10, () => capture('chaos_alloy'))
        schedule(10, game => slot(game, 10))
        schedule(10, () => capture('chaos_armor'))
        schedule(16, game => pointer(game, 2, 2))
        schedule(3, () => { film = 1; Profile.mark('Tooltip.QA.MotionStart') })
        schedule(6, game => hoverFolder(game, 'chaos_computation'))
        schedule(13, game => slot(game, 16))
        schedule(8, game => slot(game, 17))
        schedule(8, game => hoverFolder(game, 'aetherphase'))
        schedule(10, game => slot(game, 16))
        schedule(8, () => log('HOLD_SHIFT_CTRL'))
        schedule(8, game => slot(game, 16))
        schedule(6, () => capture('matrix-engineering'))
        schedule(13, () => log('RELEASE_MODIFIERS'))
        schedule(8, game => pointer(game, 2, 2))
        schedule(10, game => hoverFolder(game, 'chaos_computation'))
        schedule(10, game => clickFolder(game, 'chaos_computation'))
        schedule(10, () => capture('jei-chaos-expanded'))
        schedule(12, () => { log('FILM frames=' + (film - 1)); film = 0; Profile.mark('Tooltip.QA.MotionEnd') })
    } else {
        for (var i = 0; i < ids.length; i++) scheduleItem(i)
        schedule(4, () => log('HOLD_SHIFT_CTRL'))
        schedule(10, game => slot(game, 16))
        schedule(12, () => capture('matrix-engineering'))
        schedule(12, () => log('RELEASE_MODIFIERS'))
        schedule(8, (game, jei) => jei.getIngredientFilter().setFilterText(seriesQuery))
        for (var id of folders) scheduleFolder(id)
        schedule(7, game => pointer(game, 2, 2))
        schedule(4, () => { film = 1; Profile.mark('Tooltip.QA.MotionStart') })
        schedule(8, game => hoverFolder(game, 'chaos_computation'))
        schedule(11, game => slot(game, 16))
        schedule(4, game => slot(game, 17))
        schedule(4, game => slot(game, 18))
        schedule(4, game => hoverFolder(game, 'guixu'))
        schedule(13, () => log('HOLD_SHIFT_CTRL'))
        schedule(9, game => slot(game, 16))
        schedule(16, () => log('RELEASE_MODIFIERS'))
        schedule(10, game => pointer(game, 2, 2))
        schedule(7, () => { log('FILM frames=' + (film - 1)); film = 0; Profile.mark('Tooltip.QA.MotionEnd') })
        schedule(1, () => Profile.mark('Tooltip.QA.JeiRapidStart'))
        for (var i = 0; i < 32; i++) rapidFolder(folders[i % folders.length])
        schedule(1, () => { Profile.mark('Tooltip.QA.JeiRapidEnd'); log('RAPID 32 hover changes') })
        schedule(6, game => clickFolder(game, 'chaos_computation'))
        schedule(10, () => capture('jei-chaos-expanded'))
        schedule(7, game => {
            var overlay = Overlay.current()
            var active = overlay.getDrawer() || field(Plugin.getRuntime().getIngredientListOverlay(), 'contents')
            var iterator = active.getSlots().iterator()
            while (iterator.hasNext()) {
                var slot = iterator.next(), entry = slot.getElement()
                if (!entry || String(entry.getClass().getName()).endsWith('SeriesGridSource$SeriesSlot')) continue
                var stack = entry.getTypedIngredient().getItemStack().orElse(null)
                if (!stack || !String(Registries.ITEMS.getKey(stack.getItem())).includes(':chaos_')) continue
                var r = slot.getArea()
                pointer(game, r.getX() + r.getWidth() / 2, r.getY() + r.getHeight() / 2)
                log('EXPANDED_ITEM ' + Registries.ITEMS.getKey(stack.getItem()))
                return
            }
            throw Error('Expanded directory has no hovered chaos item')
        })
        schedule(6, () => capture('jei-expanded-device'))
        if (extended) {
            schedule(6, game => {
                var panel = field(Overlay.current(), 'panel')
                click(game, panel.getX() + panel.getWidth() - 10, panel.getY() + 36)
            })
            schedule(6, () => {
                var source = field(Overlay.current(), 'source')
                if (String(source.getCategory()) !== 'control' || source.directoryElements().size() !== 1) {
                    throw Error('Expected the single JEI control component')
                }
                capture('jei-series-control')
            })
            schedule(6, game => {
                var panel = field(Overlay.current(), 'panel')
                click(game, panel.getX() + 11, panel.getY() + 36)
            })
            schedule(6, game => {
                var overlay = Overlay.current()
                var local = field(overlay, 'local')
                if (local === null || !local.isVisible()) throw Error('Series search is missing')
                local.setValue('no_match_chaos_tooltip')
                log('LOCAL_SEARCH ' + local.getValue())
            })
            schedule(6, () => {
                if (!field(Overlay.current(), 'source').directoryElements().isEmpty()) {
                    throw Error('Series search should narrow the directory to zero matches')
                }
                capture('jei-series-search')
            })
            schedule(6, game => {
                var panel = field(Overlay.current(), 'panel')
                click(game, panel.getX() + panel.getWidth() - 11, panel.getY() + 8)
            })
            schedule(10, () => {
                if (field(Overlay.current(), 'source').getActive() !== null) throw Error('JEI series did not close')
                capture('jei-series-closed')
            })
            schedule(6, game => {
                GLFW.glfwSetWindowSize(game.getWindow().getWindow(), 720, 420)
                game.resizeDisplay()
                slot(game, 34)
            })
            schedule(8, () => capture('controller-narrow'))
            scheduleModifiers('controller-shift', true, false)
            scheduleModifiers('controller-ctrl', false, true)
            scheduleModifiers('controller-both', true, true)
            schedule(8, game => pointer(game, 2, 2))
            for (var i = 0; i < 4; i++) {
                let index = i
                schedule(4, () => { corner = index; capture('controller-corner-' + index) })
            }
            schedule(8, game => { slot(game, 34); game.options.advancedItemTooltips = true })
            schedule(8, () => capture('controller-advanced'))
            schedule(8, () => options().get('reducedMotion').set(BooleanFlag.TRUE))
            schedule(8, () => capture('controller-static'))
            schedule(8, () => options().get('reducedMotion').set(BooleanFlag.FALSE))
            schedule(8, () => {
                var Ui = Java.loadClass('com.dishanhai.sh_better_ui.ShBetterUi')
                var Settings = Java.loadClass('com.dishanhai.sh_better_ui.config.ClientUiSettings')
                var Dynamic = Java.loadClass('com.dishanhai.sh_better_ui.config.DynamicThemeSettings')
                uiSettings = Settings.current()
                var d = uiSettings.dynamicTheme()
                if (!Ui.saveClientUiSettings(uiSettings.withDynamicTheme(new Dynamic(d.fixedTheme(), d.animationPercent(), true)))) {
                    throw Error('Could not enable shared low-performance mode')
                }
                if (String(Config.SERIES_TOOLTIP.settings().quality()) !== 'STATIC') throw Error('Shared low-performance mode is not static')
                capture('controller-low-performance')
            })
            schedule(8, () => {
                var Ui = Java.loadClass('com.dishanhai.sh_better_ui.ShBetterUi')
                Ui.saveClientUiSettings(uiSettings)
            })
            schedule(8, game => {
                GLFW.glfwSetWindowSize(game.getWindow().getWindow(), 1440, 900)
                game.resizeDisplay()
                game.options.advancedItemTooltips = false
                slot(game, 34)
                Profile.mark('Tooltip.QA.SustainedStart')
            })
            schedule(600, () => Profile.mark('Tooltip.QA.SustainedEnd'))
            schedule(3, game => {
                game.getLanguageManager().setSelected('en_us')
                reload = game.reloadResourcePacks()
            })
            schedule(12, game => {
                if (String(game.getLanguageManager().getSelected()) !== 'en_us') throw Error('English not selected')
                slot(game, 34)
                capture('controller-en-us')
            })
        }
        schedule(8, game => {
            GLFW.glfwSetWindowSize(game.getWindow().getWindow(), 1600, 1000)
            game.options.guiScale().set(Integer.valueOf('4'))
            game.resizeDisplay()
        })
        schedule(10, game => slot(game, 16))
        schedule(6, () => capture('matrix-scale4'))
        schedule(10, game => {
            var Quality = Java.loadClass('com.dishanhai.gt_shanhai.client.gui.tooltip.SeriesTooltipOptions$Quality')
            Config.SPEC.getValues().valueMap().get('tooltip').valueMap().get('series').valueMap().get('quality').set(Quality.OFF)
        })
        schedule(8, () => capture('matrix-effects-off'))
        if (extended) {
            schedule(8, game => {
                var quality = Java.loadClass('com.dishanhai.gt_shanhai.client.gui.tooltip.SeriesTooltipOptions$Quality')
                options().get('quality').set(quality.LIGHT)
                game.options.advancedItemTooltips = true
                setupAe2(game)
            })
            schedule(60, game => openAe2(game))
            schedule(70, game => {
                if (ae2Error) throw Error('AE2 setup: ' + ae2Error)
                var screen = game.screen
                if (screen === inventory || screen === null) throw Error('AE2 screen did not open')
                for (var slot of screen.getMenu().slots) {
                    if (!String(slot.getClass().getName()).endsWith('.RepoSlot')) continue
                    var entry = slot.getEntry()
                    if (entry === null || Number(entry.getStoredAmount()) !== 12345) continue
                    ae2Screen = screen
                    pointer(game, screen.getGuiLeft() + slot.x + 8, screen.getGuiTop() + slot.y + 8)
                    log('AE2 client amount=' + entry.getStoredAmount() + ' screen=' + screen.getClass().getName())
                    capture('controller-ae2-stock')
                    return
                }
                throw Error('ME Chest did not synchronize the stored stack')
            })
            schedule(8, game => {
                Forge.EVENT_BUS.post(new Key(game.screen, GLFW.GLFW_KEY_PAGE_DOWN, 0, 0))
            })
            schedule(8, () => capture('controller-ae2-stock-page-2'))
        }
    }
    schedule(14, game => {
        log('PASS inventory and JEI sequence')
        game.stop()
    })

    ClientEvents.tick(() => {
        var game = MC.getInstance(), jei = Plugin.getRuntime()
        if (!game.level || !game.player || game.getOverlay() || reload !== null && !reload.isDone()) return
        if (++age > 3000) { log('FAIL timed out'); game.stop(); return }
        if (!jei || shot || step >= stages.length) return
        if (due === 0) due = age + stages[step][0]
        if (age < due) return
        try {
            stages[step++][1](game, jei)
            due = 0
        } catch (error) {
            log('FAIL stage=' + step + ' ' + error)
            save(game, 'series-tooltip-fixture-error')
            game.stop()
        }
    })
})()
