// Run only in the isolated central-control Forge fixture.
;(function () {
    var BlockPos = Java.loadClass('net.minecraft.core.BlockPos')
    var BlockTags = Java.loadClass('net.minecraft.tags.BlockTags')
    var BlockStateProperties = Java.loadClass('net.minecraft.world.level.block.state.properties.BlockStateProperties')
    var BlockHitResult = Java.loadClass('net.minecraft.world.phys.BlockHitResult')
    var UseOnContext = Java.loadClass('net.minecraft.world.item.context.UseOnContext')
    var Vec3 = Java.loadClass('net.minecraft.world.phys.Vec3')
    var Direction = Java.loadClass('net.minecraft.core.Direction')
    var Hand = Java.loadClass('net.minecraft.world.InteractionHand')
    var MetaMachine = Java.loadClass('com.gregtechceu.gtceu.api.machine.MetaMachine')
    var MultiblockWorldSavedData = Java.loadClass('com.gregtechceu.gtceu.api.pattern.MultiblockWorldSavedData')
    var OrbitalControllerMachine = Java.loadClass('com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalControllerMachine')
    var ArrayList = Java.loadClass('java.util.ArrayList')
    var controller = new BlockPos(5120, 166, 4096)
    var legacyController = new BlockPos(4608, 166, 4096)
    var gatedController = new BlockPos(5504, 70, 4096)
    var storage = new BlockPos(5108, 160, 4093)
    var capture = new BlockPos(5246, 117, 4096)
    var ladder = new BlockPos(5153, 135, 4095)
    var stair = new BlockPos(5120, 160, 4088)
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
                assert(cmd('shanhai chaos build orbital 5121 128 4096') === 1, 'old site registration')
                assert(cmd('execute positioned 5121 166 4096 run shanhai chaos pause') === 1, 'old site pause')
                assert(cmd('shanhai chaos build orbital 5122 128 4096') === 1, 'command rejected overlap with old site')
                assert(cmd('execute positioned 5122 166 4096 run shanhai chaos pause') === 1, 'second old site pause')
                assert(cmd('shanhai chaos build small 5120 128 4128') === 1, 'legacy command rejected overlap with old sites')
                assert(cmd('execute positioned 5120 128 4128 run shanhai chaos pause') === 1, 'legacy site pause')
                assert(cmd('execute positioned 5120 128 4128 run shanhai chaos mode dormant') === 1,
                    'legacy core selected an orbital site')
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
                for (var y = 119; y <= 144; y++) {
                    assert(String(shape[161][y][127].getBlockState().getBlock()) ===
                        'Block{gt_shanhai:chaos_service_ladder}', 'GT preview omitted a metal ladder at y=' + y)
                }
                for (var step = 0; step < 6; step++) {
                    for (var x = 127; x <= 129; x++) {
                        assert(String(shape[x][144 + step][120 + step].getBlockState().getBlock()) ===
                            'Block{gt_shanhai:chaos_industrial_stairs}', 'GT preview omitted an industrial stair')
                    }
                }
                console.info('[CHAOS-GT] PASS stable-id migration and full-sized GT pattern')
                cmd('item replace entity @a weapon.mainhand with gtceu:terminal')
                player.setShiftKeyDown(true)
                assert(player.getMainHandItem().useOn(new UseOnContext(player, Hand.MAIN_HAND, hit(gatedController)))
                    .consumesAction(), 'GT terminal did not handle the controller')
                player.setShiftKeyDown(false)
                cmd('item replace entity @a weapon.mainhand with gt_shanhai:ultimate_terminal')
                cmd('setblock 5108 160 4093 minecraft:stone')
                assert(terminal(player, controller).consumesAction(), 'ultimate terminal did not dispatch construction')
                phase = 5
            } else if (phase === 5 && age % 10 === 0) {
                var tag = level.getBlockEntity(controller).getUpdateTag()
                if (!tag.contains('faultPos')) return
                assert(BlockPos.of(tag.getLong('faultPos')).equals(storage), 'formation reported an unexpected obstruction')
                assert(String(level.getBlockState(storage).getBlock()) === 'Block{minecraft:stone}',
                    'construction overwrote the obstruction')
                assert(String(level.getBlockState(new BlockPos(5120, 179, 4096)).getBlock()) ===
                    'Block{gt_shanhai:chaos_vacuum_duct}', 'an occupied position stopped construction elsewhere')
                assert(!MetaMachine.getMachine(level, controller).isFormed(), 'occupied storage bay allowed formation')
                console.info('[CHAOS-GT] PASS construction skipped the occupied bay and built elsewhere; formation rejected the bay')
                cmd('setblock 5108 160 4093 minecraft:air')
                assert(terminal(player, controller).consumesAction(), 'ultimate terminal did not retry')
                phase = 1
                console.info('[CHAOS-GT] START retry after clearing the occupied bay')
            } else if (phase === 1 && age % 10 === 0) {
                var machine = MetaMachine.getMachine(level, controller)
                if (!machine.isFormed()) return
                if (!level.getBlockEntity(controller).getUpdateTag().getBoolean('formed')) return
                assert(level.getBlockState(new BlockPos(5120, 128, 4096)).isAir(), 'origin clearance was filled')
                assert(String(level.getBlockState(storage).getBlock()) ===
                    'Block{gt_shanhai:chaos_storage}', 'build rotated with console face or storage bay is missing')
                assert(MultiblockWorldSavedData.getOrCreate(level).mapping.containsKey(controller),
                    'formed orbital controller was not registered in the native GT mapping')
                console.info('[CHAOS-GT] PASS terminal built the orbital structure and GT registered formation')
                var ladderState = level.getBlockState(ladder)
                assert(String(ladderState.getBlock()) === 'Block{gt_shanhai:chaos_service_ladder}', 'access ladder missing')
                assert(ladderState.getTags().toList().contains(BlockTags.CLIMBABLE) && ladderState.canSurvive(level, ladder),
                    'metal ladder is not climbable or supported')
                assert(ladderState.getValue(BlockStateProperties.HORIZONTAL_FACING).equals(Direction.SOUTH),
                    'ladder direction changed')
                assert(String(level.getBlockState(stair).getBlock()) === 'Block{gt_shanhai:chaos_industrial_stairs}',
                    'industrial stairs missing')
                cmd('setblock 5120 160 4088 minecraft:polished_deepslate_stairs[facing=south]')
                cmd('setblock 5153 135 4095 minecraft:air')
                assert(level.getBlockState(ladder).isAir(), 'command could not remove the access ladder')
                phase = 2
            } else if (phase === 2 && age % 10 === 0) {
                if (MetaMachine.getMachine(level, controller).isFormed()) return
                var brokenTag = level.getBlockEntity(controller).getUpdateTag()
                if (!brokenTag.contains('faultPos')) return
                assert(BlockPos.of(brokenTag.getLong('faultPos')).equals(ladder),
                    'world block change did not invalidate the formed structure at the ladder')
                console.info('[CHAOS-GT] PASS GT invalidated the formed structure after setblock')
                cmd('tp @a 5120.5 168 4094.5')
                cmd('gamemode survival @a')
                cmd('item replace entity @a weapon.mainhand with gt_shanhai:ultimate_terminal')
                cmd('item replace entity @a hotbar.1 with gt_shanhai:chaos_service_ladder')
                assert(terminal(player, controller).consumesAction(), 'survival repair did not dispatch')
                phase = 3
            } else if (phase === 3 && age % 10 === 0) {
                if (!MetaMachine.getMachine(level, controller).isFormed()) return
                assert(player.getInventory().getItem(1).isEmpty(), 'survival repair did not consume the missing block')
                assert(String(level.getBlockState(stair).getBlock()) === 'Block{minecraft:polished_deepslate_stairs}',
                    'legacy stair was rewritten by terminal repair')
                console.info('[CHAOS-GT] PASS survival repair consumed one block and certified again')
                cmd('tp @a 5246.5 119 4096.5')
                cmd('item replace entity @a weapon.mainhand with minecraft:amethyst_shard')
                var port = level.getBlockState(capture)
                port.getBlock().use(port, level, capture, player, Hand.MAIN_HAND, hit(capture))
                assert(player.getMainHandItem().isEmpty(), 'capture port resolved to a neighboring site')
                console.info('[CHAOS-GT] PASS capture port accepted feed for its actual site')
                cmd('tp @a 5120.5 168 4094.5')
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
