// Use only in the disposable SHDT-TierRoundTrip Forge instance with its Ω controller set to III.
;(function () {
    var Pos = Java.loadClass('net.minecraft.core.BlockPos')
    var ItemTypes = Java.loadClass('net.minecraft.world.item.Items')
    var MetaMachine = Java.loadClass('com.gregtechceu.gtceu.api.machine.MetaMachine')
    var AeItem = Java.loadClass('appeng.api.stacks.AEItemKey')
    var Actionable = Java.loadClass('appeng.api.config.Actionable')
    var ActionSource = Java.loadClass('appeng.api.networking.security.IActionSource')
    var material = AeItem['of(net.minecraft.world.item.ItemStack)'](Item.of('minecraft:dragon_breath'))
    var state = 0, elapsed = 0
    var shop, quest
    var controller = new Pos(602, 204, 514)
    var shopPos = new Pos(610, 204, 520)
    var questPos = new Pos(610, 204, 524)

    function check(result, detail) {
        if (!result) {
            state = 99
            throw new Error('[STC-CERT-SERVER] FAIL ' + detail)
        }
        console.info('[STC-CERT-SERVER] PASS ' + detail)
    }

    ServerEvents.tick(event => {
        if (state === 99 || event.server.getPlayerList().getPlayers().isEmpty()) return
        var server = event.server
        var player = server.getPlayerList().getPlayers().get(0)
        var level = player.serverLevel()
        var source = server.createCommandSourceStack()
        var commands = server.getCommands()
        var machine = MetaMachine.getMachine(level, controller)
        if (machine == null) return
        function stock(host) {
            return Number(host.storage().extract(material, 1, Actionable.SIMULATE, ActionSource.ofPlayer(player, host)))
        }
        function put(pos, block) {
            commands.performPrefixedCommand(source,
                'setblock ' + pos.getX() + ' ' + pos.getY() + ' ' + pos.getZ() + ' ' + block)
        }

        if (++elapsed === 70 && state === 0) {
            check(machine.stellarEvolutionSummary(level).getInt('tier') === 3, 'old world loaded the Ω site with controller III')
            machine.setWorkingEnabled(false)
            check(!machine.isWorkingEnabled(), 'modernization is exercised with production suspended')
            check(player.getInventory().countItem(ItemTypes.DRAGON_BREATH) === 0, 'player has no dragon breath')
            put(shopPos, 'gt_shanhai:shop_terminal')
            put(shopPos.east(), 'ae2:drive')
            put(shopPos.east(2), 'ae2:creative_energy_cell')
            put(questPos, 'ftb_quest_nexus:ftbq_ae_checker')
            put(questPos.east(), 'ae2:drive')
            put(questPos.east(2), 'ae2:creative_energy_cell')
            elapsed = 0
            state = 1
        } else if (elapsed === 20 && state === 1) {
            shop = MetaMachine.getMachine(level, shopPos)
            quest = level.getBlockEntity(questPos)
            check(shop != null && quest != null, 'placed both binding providers')
            shop.onMachinePlaced(player, Item.of('gt_shanhai:shop_terminal'))
            quest.bindPlacer(player)
            for (var pos of [shopPos, questPos]) {
                var drive = level.getBlockEntity(pos.east())
                drive.getInternalInventory().setItemDirect(0, Item.of('ae2:item_storage_cell_1k'))
            }
            elapsed = 0
            state = 2
        } else if (state === 2 && elapsed >= 35 && shop.storage() != null && quest.storage() != null) {
            check(shop.isOnline() && quest.isOnline(), 'two distinct powered provider grids')
            check(shop.servesPlayer(player) && quest.servesPlayer(player), 'owner and checker team each authorize this player')
            check(shop.grid() !== quest.grid(), 'provider grids remain physically distinct')
            check(Number(quest.storage().insert(material, 1, Actionable.MODULATE,
                ActionSource.ofPlayer(player, quest))) === 1, 'one dragon breath in the FTBQ task checker grid')
            check(stock(shop) === 0, 'empty shop grid does not supply this material')
            console.info('[STC-CERT-SERVER] READY for actual client project button')
            elapsed = 0
            state = 3
        } else if (state === 3 && machine.stellarEvolutionSummary(level).getInt('tier') === 4) {
            check(stock(shop) === 0 && stock(quest) === 0, 'upgrade debited exactly one dragon breath from linked AE')
            check(player.getInventory().countItem(ItemTypes.DRAGON_BREATH) === 0, 'upgrade left the player inventory untouched')
            state = 99
        } else if (state < 3 && elapsed > 380) check(false, 'AE providers did not become active')
    })
})()
