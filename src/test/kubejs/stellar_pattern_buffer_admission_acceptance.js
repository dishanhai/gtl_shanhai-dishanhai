;(function () {
    var MetaMachine = Java.loadClass('com.gregtechceu.gtceu.api.machine.MetaMachine')
    var Pos = Java.loadClass('net.minecraft.core.BlockPos')
    var Config = Java.loadClass('com.dishanhai.gt_shanhai.config.DShanhaiConfig')
    var controller = new Pos(8, 80, 8)
    var left = new Pos(7, 80, 8)
    var right = new Pos(9, 80, 8)
    var age = 0
    var step = 0
    var waiting = 0
    var done = false

    function check(condition, message) {
        if (!condition) throw new Error(message)
    }

    function place(server, pos, block) {
        check(server.runCommandSilent('setblock ' + pos.getX() + ' ' + pos.getY() + ' ' + pos.getZ() + ' ' + block) > 0,
            'could not place ' + block + ' at ' + pos)
    }

    function checkBlocked(machine, count, pos) {
        check(!machine.isFormed(), 'incompatible parts left the controller formed')
        check(!machine.checkPatternWithLock(), 'explicit structure recheck admitted incompatible parts')
        var error = machine.getMultiblockState().error
        check(error !== null && error.getPos().equals(pos), 'unexpected structure error at ' + (error === null ? 'unknown' : error.getPos()))
        var text = error.getErrorInfo().getContents()
        check(String(text.getKey()) === 'message.gt_shanhai.stellar_pattern_admission.blocked', 'missing admission diagnostic')
        check(Number(text.getArgs()[0]) === count, 'incorrect incompatible part count')
    }

    function waitForState(machine, formed, message) {
        check(machine !== null, 'test controller is missing')
        if (machine.isFormed() === formed) {
            waiting = 0
            return true
        }
        if (++waiting < 10) {
            step--
            return false
        }
        var matched = machine.checkPatternWithLock()
        var error = machine.getMultiblockState().error
        throw new Error(message + '; matched=' + matched + '; facing=' + machine.getFrontFacing()
            + (error === null ? '' : '; ' + error.getPos() + ' ' + error.getErrorInfo().getString()))
    }

    ServerEvents.tick(function (event) {
        if (done || ++age < 100 || age % 20 !== 0) return
        var server = event.server
        var level = server.overworld()
        try {
            switch (step++) {
                case 0:
                    server.runCommandSilent('forceload add 8 8')
                    server.runCommandSilent('fill 7 79 6 9 81 10 gt_shanhai:casing_zero_photon')
                    place(server, controller, 'gt_shanhai:zero_photon_condenser[facing=north]')
                    place(server, left, 'gtceu:lv_input_bus')
                    return
                case 1:
                    if (!waitForState(MetaMachine.getMachine(level, controller), true, 'ordinary input bus did not form')) return
                    place(server, left, 'gtceu:me_mini_pattern_buffer')
                    place(server, right, 'gtceu:me_stocking_pattern_buffer')
                    return
                case 2:
                    if (!waitForState(MetaMachine.getMachine(level, controller), false, 'foreign buffers did not stop the machine')) return
                    checkBlocked(MetaMachine.getMachine(level, controller), 2, left)
                    place(server, left, 'gt_shanhai:recipe_type_pattern_buffer')
                    place(server, right, 'gtladditions:me_super_pattern_buffer_proxy')
                    return
                case 3:
                    checkBlocked(MetaMachine.getMachine(level, controller), 1, right)
                    place(server, right, 'gt_shanhai:recipe_type_pattern_buffer_proxy')
                    return
                case 4:
                    if (!waitForState(MetaMachine.getMachine(level, controller), true, 'stellar pair did not restore formation')) return
                    Config.COMMON.requireStellarPatternBuffer.set(false)
                    place(server, left, 'gtceu:me_mini_pattern_buffer')
                    return
                case 5:
                    if (!waitForState(MetaMachine.getMachine(level, controller), true, 'config did not restore legacy admission')) return
                    Config.COMMON.requireStellarPatternBuffer.set(true)
                    done = true
                    console.info('[GTSH-PATTERN-ADMISSION] PASS ordinary bus, foreign buffers, foreign proxy, stellar pair, config bypass')
                    return
            }
        } catch (error) {
            done = true
            console.error('[GTSH-PATTERN-ADMISSION] FAIL ' + error)
        }
    })
}())
