// Install only in the server_scripts directory of the disposable SHDT-TierRoundTrip fixture.
;(function () {
    var items = Java.loadClass('net.minecraft.world.item.Items')
    var phase = 0
    var elapsed = 0
    var materials = 0
    var prefix = 'shanhai stellar_evolution 602 204 514 '

    ServerEvents.tick(function (event) {
        if (phase >= 3 || event.server.getPlayerList().getPlayers().isEmpty()) return
        var server = event.server
        var player = server.getPlayerList().getPlayers().get(0)
        var commands = server.getCommands()
        var playerSource = player.createCommandSourceStack()
        function execute(command) {
            return commands.performPrefixedCommand(playerSource, prefix + command)
        }
        function check(condition, detail) {
            if (condition) return
            phase = 4
            throw new Error('[STELLAR-V2] FAIL ' + detail)
        }

        elapsed++
        if (elapsed < 100) return
        elapsed = 0
        if (phase === 0) {
            check(execute('status') === 1, 'open owner-authorized site')
            check(execute('queue_reserve 42') === 1, 'set the automatic SRP reserve')
            var before = player.getInventory().countItem(items.DRAGON_BREATH)
            commands.performPrefixedCommand(server.createCommandSourceStack(), 'give ' +
                player.getGameProfile().getName() + ' minecraft:dragon_breath 1')
            materials = player.getInventory().countItem(items.DRAGON_BREATH)
            check(materials === before + 1, 'seed exactly one unit of upgrade material')
            check(execute('project start controller') === 1, 'start the controller project')
            check(execute('project pause') === 1, 'pause before the next project pass')
        } else if (phase === 1) {
            check(player.getInventory().countItem(items.DRAGON_BREATH) === materials, 'paused project spends nothing')
            check(execute('project resume') === 1, 'resume the project')
        } else {
            check(player.getInventory().countItem(items.DRAGON_BREATH) === materials - 1, 'exactly one tier step was charged')
            check(execute('project status') === 1, 'project remains readable after completion')
            console.info('[STELLAR-V2] PASS pause, resume and one-step material debit')
        }
        phase++
    })
})()
