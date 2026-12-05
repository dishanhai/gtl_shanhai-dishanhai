// Run only in the isolated central-control Forge fixture.
;(function () {
    var BlockPos = Java.loadClass('net.minecraft.core.BlockPos')
    var BlockHitResult = Java.loadClass('net.minecraft.world.phys.BlockHitResult')
    var UseOnContext = Java.loadClass('net.minecraft.world.item.context.UseOnContext')
    var Vec3 = Java.loadClass('net.minecraft.world.phys.Vec3')
    var Direction = Java.loadClass('net.minecraft.core.Direction')
    var Hand = Java.loadClass('net.minecraft.world.InteractionHand')
    var MetaMachine = Java.loadClass('com.gregtechceu.gtceu.api.machine.MetaMachine')
    var OrbitalControllerMachine = Java.loadClass('com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalControllerMachine')
    var ArrayList = Java.loadClass('java.util.ArrayList')
    var controller = new BlockPos(5120, 166, 4096)
    var legacyController = new BlockPos(4608, 166, 4096)
    var gatedController = new BlockPos(5504, 70, 4096)
    var age = 0, phase = 0, verifiedAt = 0, stopped = false

    function assert(condition, message) {
        if (!condition) throw new Error(message)
    }

    function hit(pos) {
        return new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false)
    }

    function terminal(player, pos) {
        var context = new UseOnContext(player, Hand.MAIN_HAND, hit(pos))
        return player.getMainHandItem().onItemUseFirst(context)
    }

    ServerEvents.tick(event => {
        if (stopped) return
        var server = event.server
        var players = server.getPlayerList().getPlayers()
        if (players.isEmpty()) return
        var player = players.get(0)
        var level = server.overworld()
        var cmd = raw => server.runCommandSilent('execute in minecraft:overworld run ' + raw)
        age++
        try {
            if (age === 10) {
                cmd('forceload add 4608 4096')
                cmd('forceload add 4992 3968 5248 4080')
                cmd('forceload add 4992 4096 5248 4224')
                cmd('forceload add 5504 4096')
                cmd('gamemode creative @a')
                cmd('tp @a 5120.5 168 4094.5')
            } else if (age === 140) {
                cmd('setblock 5120 166 4096 gt_shanhai:chaos_controller[facing=east]')
                cmd('setblock 5504 70 4096 gt_shanhai:chaos_controller')
                assert(MetaMachine.getMachine(level, legacyController) instanceof OrbitalControllerMachine,
                    'legacy controller block entity did not load under the stable ID')
                var machine = MetaMachine.getMachine(level, controller)
                assert(machine instanceof OrbitalControllerMachine, 'controller not registered as a GT multiblock')
                assert(!machine.isFormed(), 'a single controller self-certified')
                assert(machine.getPattern().aisleRepetitions.length === 257, 'GT pattern does not contain the full grid')
                var definition = machine.getDefinition()
                assert(definition.isRenderWorldPreview() && definition.isRenderXEIPreview(), 'GT previews are disabled')
                var shape = new ArrayList(definition.getMatchingShapes()).get(0).getBlocks()
                assert(String(shape[128][150][128].getBlockState().getBlock()) ===
                    'Block{gt_shanhai:chaos_controller}', 'GT preview omits the central controller anchor')
                assert(String(shape[116][144][125].getBlockState().getBlock()) ===
                    'Block{gt_shanhai:chaos_storage}', 'GT preview changed the world-aligned data vault anchor')
                console.info('[CHAOS-GT] PASS stable-id migration and full-sized GT pattern')
                cmd('item replace entity @a weapon.mainhand with gtceu:terminal')
                player.setShiftKeyDown(true)
                assert(player.getMainHandItem().useOn(new UseOnContext(player, Hand.MAIN_HAND, hit(gatedController)))
                    .consumesAction(), 'GT terminal did not handle the controller')
                assert(player.getMainHandItem().useOn(new UseOnContext(player, Hand.MAIN_HAND, hit(controller)))
                    .consumesAction(), 'GT terminal did not dispatch construction at a valid controller')
                player.setShiftKeyDown(false)
                phase = 1
                console.info('[CHAOS-GT] START GT terminal creative construction')
            } else if (phase === 1 && age % 10 === 0) {
                var machine = MetaMachine.getMachine(level, controller)
                if (!machine.isFormed()) return
                assert(level.getBlockEntity(controller).getUpdateTag().getBoolean('formed'), 'GT and orbital telemetry disagree')
                assert(level.getBlockState(new BlockPos(5120, 128, 4096)).isAir(), 'origin clearance was filled')
                assert(String(level.getBlockState(new BlockPos(5108, 160, 4093)).getBlock()) ===
                    'Block{gt_shanhai:chaos_storage}', 'build rotated with console face or storage bay is missing')
                assert(machine.getPattern().checkPatternAt(machine.getMultiblockState(), false),
                    'native GT pattern rejected the certified orbital structure')
                console.info('[CHAOS-GT] PASS terminal built and certified the orbital structure')
                cmd('setblock 5108 160 4093 minecraft:air')
                phase = 2
            } else if (phase === 2 && age % 10 === 0) {
                if (MetaMachine.getMachine(level, controller).isFormed()) return
                cmd('gamemode survival @a')
                cmd('item replace entity @a weapon.mainhand with gt_shanhai:ultimate_terminal')
                cmd('item replace entity @a hotbar.1 with gt_shanhai:chaos_storage')
                assert(terminal(player, controller).consumesAction(), 'survival repair did not dispatch')
                phase = 3
            } else if (phase === 3 && age % 10 === 0) {
                if (!MetaMachine.getMachine(level, controller).isFormed()) return
                assert(player.getInventory().getItem(1).isEmpty(), 'survival repair did not consume the missing block')
                console.info('[CHAOS-GT] PASS survival repair consumed one block and certified again')
                cmd('item replace entity @a weapon.mainhand with minecraft:air')
                player.setShiftKeyDown(true)
                var state = level.getBlockState(controller)
                state.getBlock().use(state, level, controller, player, Hand.MAIN_HAND, hit(controller))
                player.setShiftKeyDown(false)
                cmd('tp @a 5123 166 4096.5 90 23')
                verifiedAt = age
                phase = 4
            } else if (phase === 4 && age > verifiedAt + 60) {
                var tag = level.getBlockEntity(controller).getUpdateTag()
                assert(tag.getString('state') !== 'dormant' && tag.getString('state') !== 'unformed',
                    'certified GT controller did not start orbital operation')
                console.info('[CHAOS-GT] COMPLETE operation=' + tag.getString('state'))
                stopped = true
                server.saveEverything(false, true, true)
            }
            if (age > 3200 && verifiedAt === 0) throw new Error('construction did not certify')
        } catch (failure) {
            stopped = true
            console.error('[CHAOS-GT] FAILED ' + failure)
        }
    })
}())
