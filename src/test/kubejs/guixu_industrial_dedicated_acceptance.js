// Author: dishanhai
// In the disposable Guixu fixture, connect to the local dedicated server first.
var Minecraft = Java.loadClass('net.minecraft.client.Minecraft')
var Pos = Java.loadClass('net.minecraft.core.BlockPos')
var Machine = Java.loadClass('com.gregtechceu.gtceu.api.machine.MetaMachine')
var Screenshot = Java.loadClass('net.minecraft.client.Screenshot')
var Vec = Java.loadClass('net.minecraft.world.phys.Vec3')
var Geometry = Java.loadClass('com.dishanhai.gt_shanhai.client.renderer.hostfx.HostFxGeometry')
var Projection = Java.loadClass('com.dishanhai.gt_shanhai.client.renderer.hostfx.HostFxGlassArText')
var KeyMapping = Java.loadClass('net.minecraft.client.KeyMapping')
var MonitorOpen = Java.loadClass('com.dishanhai.gt_shanhai.network.GuixuMonitorOpenPacket')
var Network = Java.loadClass('com.dishanhai.gt_shanhai.network.ShanhaiNetwork')
var Registries = Java.loadClass('net.minecraftforge.registries.ForgeRegistries')
var site = new Pos(1313, 190, 1129)
var pages = ['Page', 'GuixuMachinePage', 'GuixuModulePage', 'GuixuMountPage']
var stage = 0, due = 0, deadline = 0, started = Date.now(), menu, root, nextPage = 0
var blocker, expectedEye, aimPoint, aimAxis
var runtime
var noMotion = new Vec(0,0,0)
var sentDirect = false
var hasObstruction = false

function check(condition, label) {
    if (!condition) throw new Error(label)
    console.info('[GUIXU-DEDICATED] PASS ' + label)
}

function clickTab(index) {
    var x = root.getPositionX() + 16
    var y = root.getPositionY() + 46 + 18 * index
    menu.mouseClicked(x, y, 0)
    menu.mouseReleased(x, y, 0)
}

function sight(client, host, distance, pitch) {
    var facing = host.getFrontFacing()
    var center = Geometry.ringCenterInControllerFrame(facing)
    var axis = {east:[1,0,90], west:[-1,0,-90], north:[0,-1,0], south:[0,1,180]}[String(facing)]
    function at(x, y, z) {
        return [site.getX() + center[0] + .5 + axis[0] * x - axis[1] * z,
            site.getY() + center[1] + .5 + y,
            site.getZ() + center[2] + .5 + axis[1] * x + axis[0] * z]
    }
    var eye = at(64.62 + distance, 12.5, -8.0)
    aimPoint = at(64.62, 10.7, -8.0)
    aimAxis = axis
    var abilities = client.player.getAbilities()
    if (!abilities.mayfly) throw new Error('creative flight is required for an off-platform observation point')
    abilities.flying = true
    client.player.onUpdateAbilities()
    client.player.setDeltaMovement(noMotion)
    expectedEye = eye
    var command = 'tp @s ' + eye[0].toFixed(4) + ' ' + (eye[1] - 1.62).toFixed(4) + ' '
        + eye[2].toFixed(4) + ' ' + axis[2] + ' ' + pitch.toFixed(4)
    console.info('[GUIXU-DEDICATED] fixture movement ' + command)
    client.player.connection.sendCommand(command)
    var obscurer = at(66.1, 11.58, -8.0)
    blocker = new Pos(Math.floor(obscurer[0]), Math.floor(obscurer[1]), Math.floor(obscurer[2]))
}

function blockerPosition() { return blocker.getX() + ' ' + blocker.getY() + ' ' + blocker.getZ() }

function requestProjection() {
    Network.CHANNEL.sendToServer(new MonitorOpen(site))
}

function hasContainer(client) {
    return client.player.containerMenu.containerId !== client.player.inventoryMenu.containerId
}

function atExpectedEye(client, now, label) {
    var eye = client.player.getEyePosition()
    if (eye.distanceToSqr(expectedEye[0], expectedEye[1], expectedEye[2]) <= .50) return true
    if (now < deadline) {
        due = now + 300
        return false
    }
    throw new Error(label + ' did not reach its fixture position ' + expectedEye + ', actual ' + eye)
}

ClientEvents.tick(() => {
    var client = Minecraft.getInstance()
    var now = Date.now()
    try {
        if (client.player && (stage >= 10 && stage <= 14 || stage === 111)) {
            client.player.setDeltaMovement(noMotion)
        }
        if (stage === 99 || now < due) return
        if (!client.player) {
            if (now - started > 180000) throw new Error('local connection timed out')
            return
        }
        if (stage === 0) {
            var remote = client.getCurrentServer()
            var local = client.getSingleplayerServer()
            runtime = local ? 'integrated' : 'dedicated'
            check(local || remote && /^127\.0\.0\.1:\d+$/.test(String(remote.ip)),
                'joined the isolated ' + runtime + ' Forge world')
            client.setScreen(null)
            client.player.connection.sendCommand('gamemode creative @s')
            client.player.connection.sendCommand('tp @s 1316.5 190 1129.5 90 0')
            due = now + 6500
            deadline = now + 50000
            stage = 1
            return
        }
        if (stage === 1) {
            var host = Machine.getMachine(client.level, site)
            if ((!host || !host.isHostFormedSync() || host.readMonitorWork().updatedTick() < 0) && now < deadline) {
                due = now + 650
                return
            }
            check(host && host.isHostFormedSync(), 'formed controller synchronized')
            check(host.readMonitorWork().updatedTick() >= 0, 'current production snapshot reached the client')
            sight(client, host, 22, 4.6774)
            deadline = now + 25000
            stage = 10
            due = now + 2400
            return
        }
        if (stage === 10) {
            if (client.screen) client.setScreen(null)
            if (!atExpectedEye(client, now, 'far camera')) return
            console.info('[GUIXU-DEDICATED] far check at ' + client.player.getEyePosition() +
                ' reach=' + client.player.getBlockReach())
            check(!hasContainer(client), 'far check starts with no machine open')
            requestProjection()
            stage = 11
            due = now + 900
            return
        }
        if (stage === 11) {
            check(!hasContainer(client), 'server rejected out-of-reach projection request')
            sight(client, Machine.getMachine(client.level, site), 3.0, 30.9638)
            deadline = now + 25000
            stage = 111
            due = now + 1500
            return
        }
        if (stage === 111) {
            if (!atExpectedEye(client, now, 'close camera')) return
            check(client.level.isEmptyBlock(blocker), 'obstruction fixture starts with an empty test cell')
            client.player.connection.sendCommand('setblock ' + blockerPosition() + ' minecraft:stone keep')
            deadline = now + 7500
            stage = 12
            due = now + 2000
            return
        }
        if (stage === 12) {
            hasObstruction = !client.level.isEmptyBlock(blocker)
            if (!hasObstruction && now < deadline) {
                due = now + 350
                return
            }
            if (!hasObstruction && runtime === 'dedicated') {
                console.info('[GUIXU-DEDICATED] SKIP obstruction placement did not reach the dedicated client')
                stage = 13
                return
            }
            check(hasObstruction, 'obstruction fixture placed a real block')
            requestProjection()
            stage = 13
            due = now + 900
            return
        }
        if (stage === 13) {
            if (hasObstruction) {
                check(!hasContainer(client), 'server rejected occluded projection request')
                client.player.connection.sendCommand('setblock ' + blockerPosition() + ' minecraft:air replace')
            }
            var distance = Math.abs((client.player.getX() - aimPoint[0]) * aimAxis[0] +
                (client.player.getZ() - aimPoint[2]) * aimAxis[1])
            var pitch = Math.atan((client.player.getEyeY() - aimPoint[1]) / distance) * 57.295779513
            if (!isFinite(pitch)) throw new Error('could not aim at the center of the terminal button')
            client.player.connection.sendCommand('tp @s ~ ~ ~ ' + aimAxis[2] + ' ' + pitch.toFixed(4))
            stage = 14
            due = now + 2000
            return
        }
        if (stage === 14) {
            if (client.screen) client.setScreen(null)
            client.setWindowActive(true)
            if (!atExpectedEye(client, now, 'projection camera')) return
            check(client.level.isEmptyBlock(blocker), 'fixture removed the obstruction')
            check(Projection.linesDrawn() > 0, 'observation wall is rendered in reach')
            var ray = client.hitResult
            check(ray && String(ray.getType()) === 'BLOCK' &&
                String(Registries.BLOCKS.getKey(client.level.getBlockState(ray.getBlockPos()).getBlock())) === 'gtceu:fusion_glass',
                'crosshair hits the observation glass')
            console.info('[GUIXU-DEDICATED] wall looking at ' + client.hitResult + ' from ' +
                client.player.getEyePosition() + ' direction ' + client.player.getLookAngle())
            Screenshot.grab(client.gameDirectory, 'industrial-' + runtime + '-projection-open.png',
                client.getMainRenderTarget(), () => {})
            KeyMapping.click(client.options.keyAttack.getKey())
            deadline = now + 12000
            stage = 2
            due = now + 850
            return
        }
        if (stage === 2) {
            menu = client.screen
            if (!menu || !menu.getMenu) {
                if (now > deadline) {
                    if (sentDirect) throw new Error('native workbench failed to open from projection')
                    sentDirect = true
                    requestProjection()
                    deadline = now + 2500
                } else if (!sentDirect) {
                    if (menu) client.setScreen(null)
                    KeyMapping.click(client.options.keyAttack.getKey())
                }
                due = now + 950
                return
            }
            root = menu.getMenu().getModularUI().mainGroup.widgets.get(0)
            check(String(root.getClass().getSimpleName()) === 'GuixuWorkbench',
                (sentDirect ? 'validated projection request' : 'projection attack') + ' opened the native Guixu workbench')
            check(menu.getMenu().slots.size() === 41, 'overview preserves 41 native slots')
            deadline = now + 12000
            stage = 3
        }
        if (stage === 3) {
            var page = root.getPageContainer().widgets.get(0)
            if (String(page.getClass().getSimpleName()) !== pages[nextPage]) {
                if (now > deadline) throw new Error('workbench did not open ' + pages[nextPage])
                clickTab(nextPage)
                due = now + 900
                return
            }
            check(true, 'workbench page ' + pages[nextPage])
            Screenshot.grab(client.gameDirectory, 'industrial-' + runtime + '-' + nextPage + '.png',
                client.getMainRenderTarget(), () => {})
            if (++nextPage === pages.length) {
                stage = 99
                client.stop()
            } else {
                deadline = now + 12000
                due = now + 1000
                clickTab(nextPage)
            }
        }
    } catch (error) {
        stage = 99
        console.error('[GUIXU-DEDICATED] FAILED ' + error)
        client.stop()
    }
})
