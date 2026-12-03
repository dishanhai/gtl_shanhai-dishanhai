// Use only with the disposable SHDT-TierRoundTrip world and an Ω site starting at controller tier III.
// Attach a debugger and stop in writeVirtualCellsAfterImage before its atomic write.
// Terminate that Java process and reopen the same world normally to verify startup recovery.
;(function () {
    var Pos = Java.loadClass('net.minecraft.core.BlockPos')
    var Items = Java.loadClass('net.minecraft.world.item.Items')
    var MetaMachine = Java.loadClass('com.gregtechceu.gtceu.api.machine.MetaMachine')
    var AeItem = Java.loadClass('appeng.api.stacks.AEItemKey')
    var Actionable = Java.loadClass('appeng.api.config.Actionable')
    var ActionSource = Java.loadClass('appeng.api.networking.security.IActionSource')
    var material = AeItem['of(net.minecraft.world.item.ItemStack)'](Item.of('minecraft:dragon_breath'))
    var controller = new Pos(602, 204, 514)
    var checker = new Pos(610, 204, 524)
    var state = 0, ticks = 0

    function check(result, detail) {
        if (!result) {
            state = 99
            throw new Error('[STELLAR-SDA-RECOVERY] FAIL ' + detail)
        }
        console.info('[STELLAR-SDA-RECOVERY] PASS ' + detail)
    }

    ServerEvents.tick(event => {
        if (state === 99 || event.server.getPlayerList().getPlayers().isEmpty()) return
        var server = event.server
        var player = server.getPlayerList().getPlayers().get(0)
        var level = player.serverLevel()
        var machine = MetaMachine.getMachine(level, controller)
        if (machine == null || ++ticks < 60) return
        var quest = level.getBlockEntity(checker)
        if (quest == null || !quest.isOnline() || quest.storage() == null) {
            if (ticks > 380) check(false, 'linked checker grid never came online')
            return
        }
        var tier = machine.stellarEvolutionSummary(level).getInt('tier')
        var source = ActionSource.ofPlayer(player, quest)
        var stock = () => Number(quest.storage().extract(material, 64, Actionable.SIMULATE, source))
        if (state === 0 && tier === 4) {
            check(stock() === 1, 'reopened linked array contains exactly one dragon breath')
            check(player.getInventory().countItem(Items.DRAGON_BREATH) === 0, 'player inventory remained empty')
            state = 99
            console.info('[STELLAR-SDA-RECOVERY] COMPLETE controller IV and exactly one durable debit')
        } else if (state === 0) {
            state = 99
            check(tier === 3, 'starting controller tier III')
            check(player.getInventory().countItem(Items.DRAGON_BREATH) === 0, 'player has no dragon breath')
            check(quest.servesPlayer(player), 'task checker grid authorizes the engineer')
            machine.setWorkingEnabled(false)
            var drive = level.getBlockEntity(checker.east())
            drive.getInternalInventory().setItemDirect(0, Item.of('gt_shanhai:super_disk_array'))
            ticks = 0
            state = 1
        } else if (state === 1) {
            state = 99
            check(stock() === 0, 'fresh super disk array is empty')
            check(Number(quest.storage().insert(material, 2, Actionable.MODULATE, source)) === 2, 'seeded the linked array')
            var array = level.getBlockEntity(checker.east()).getOriginalCellInventory(0)
            array.persist()
            check(array.recoverableStorageId() != null, 'world-owned mounted array has a recoverable UUID')
            check(server.saveEverything(true, true, false), 'saved the fixture before starting construction')
            check(stock() === 2, 'fixture persisted with two dragon breaths')
            ticks = 0
            state = 2
        } else if (state === 2) {
            state = 99
            var command = 'shanhai stellar_evolution 602 204 514 project start ae'
            check(server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), command) === 1,
                'started the real AE construction command')
            state = 3
        } else if (state === 3 && ticks > 380) {
            check(false, 'construction did not reach the recovery breakpoint')
        }
    })
})()
