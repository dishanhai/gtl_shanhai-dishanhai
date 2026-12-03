// Author: dishanhai
// Disposable world only. Both host structures and the remote engine are imported from a real formation fixture.
var Machine = Java.loadClass('com.gregtechceu.gtceu.api.machine.MetaMachine')
var Pos = Java.loadClass('net.minecraft.core.BlockPos')
var EngineLink = Java.loadClass('com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuEngineLink')
var Telemetry = Java.loadClass('com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuEngineeringTelemetry')
var Tag = Java.loadClass('net.minecraft.nbt.CompoundTag')
var phase = 0, next = 0, deadline = 0
var overworldHost = new Pos(1313, 190, 1129), secondHost = new Pos(25, 69, -72), remoteEngine = new Pos(-5, -2, -5)

function assertQa(test, label) {
    if (!test) throw new Error(label)
    console.info('[GUIXU-SERVER-QA] PASS ' + label)
}
function hostLink(host) {
    var payload = new Tag()
    Telemetry.write(payload, host)
    return String(payload.getCompound('gtShanhaiGuixuEngineering').getString('link'))
}
ServerEvents.tick(event => {
    var server = event.server
    var tick = server.getTickCount()
    if (phase >= 99 || tick < next) return
    try {
        var world = server.overworld(), remote = null
        for (var level of server.getAllLevels()) {
            if (String(EngineLink.dimensionOf(level)) === 'kubejs:flat') { remote = level; break }
        }
        if (phase === 0) {
            if (!remote || tick < 120) return
            server.runCommandSilent('execute in minecraft:overworld run forceload add 1279 1095 1343 1167')
            server.runCommandSilent('execute in minecraft:overworld run forceload add -16 -112 63 -32')
            server.runCommandSilent('execute in kubejs:flat run forceload add -47 -47 47 47')
            deadline = tick + 1200
        } else {
            var host = Machine.getMachine(world, overworldHost)
            var other = Machine.getMachine(world, secondHost)
            var engine = remote.hasChunkAt(remoteEngine) ? Machine.getMachine(remote, remoteEngine) : null
            if (phase === 1) {
                if ((!host || !host.isFormed() || !other || !other.isFormed() || !engine || !engine.isFormed()) && tick < deadline) {
                    next = tick + 20
                    return
                }
                assertQa(host && host.isFormed() && other && other.isFormed(), 'two formed Guixu controllers loaded')
                assertQa(engine && engine.isFormed(), 'real Omega Engine formed in an independent dimension')
                host.linkEngine(engine)
            } else if (phase === 2) {
                assertQa(host.isEngineLinkReady() && hostLink(host) === 'ready', 'cross-dimension authority acquired')
                assertQa(String(host.getLinkedEngineDim()) === 'kubejs:flat', 'actual remote dimension preserved')
                assertQa(engine.getModuleScanPositions().length === 16, 'remote address list uses the Omega pattern')
                other.linkEngine(engine)
                host.getRecipeLogic().setWorkingEnabled(false)
            } else if (phase === 3) {
                assertQa(hostLink(other) === 'conflict' && hostLink(host) === 'ready', 'second instance cannot take over claimed engine')
                other.unlinkEngine()
                host.getRecipeLogic().setWorkingEnabled(true)
                server.runCommandSilent('execute in kubejs:flat run forceload remove all')
                deadline = tick + 1200
            } else if (phase === 4) {
                if (remote.hasChunkAt(remoteEngine) && tick < deadline) { next = tick + 20; return }
                assertQa(!remote.hasChunkAt(remoteEngine) && hostLink(host) === 'unloaded', 'remote unload is observed without relinking or forcing chunks')
                assertQa(host.hasEngineLink(), 'remote address survives chunk unload')
                server.runCommandSilent('execute in kubejs:flat run forceload add -47 -47 47 47')
                deadline = tick + 1200
            } else if (phase === 5) {
                if ((!engine || hostLink(host) !== 'ready') && tick < deadline) { next = tick + 20; return }
                assertQa(hostLink(host) === 'ready' && engine.getLinkedGuixuHost() === host, 'exact owner recovered after remote chunk reload')
                server.runCommandSilent('save-all')
                console.info('[GUIXU-SERVER-QA] COMPLETE')
                phase = 99
                return
            }
        }
        phase++
        next = tick + 100
    } catch (error) {
        console.error('[GUIXU-SERVER-QA] FAILED ' + phase + ': ' + error)
        phase = 99
    }
})
