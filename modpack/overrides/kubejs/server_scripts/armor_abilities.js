// priority: 1
// 玩家状态：高级套装飞行、夜视、创世维度检查、伤害防护和扭曲器次数恢复。
// 秒级状态先处理，随后由回血奖励模块统计同一刻的生命变化。
;(() => {
    const helpers = global.gtlPlayer
    const baseFlyingSpeed = 0.05
    const flightSpeedEpsilon = 0.00001
    const flightLimits = { magneto: 8, fermium: 4, spaceFermium: 4, infinity: 6 }
    const speedSets = Object.keys(flightLimits)
    // 无尽套只调节已有的飞行能力，不授予飞行、饱和或夜视。
    const abilitySets = speedSets.filter(set => set != "infinity")

    function nextArmorId(slots) {
        if (!slots.hasNext()) return null
        const stack = slots.next()
        return stack.isEmpty() ? null : String(stack.getId())
    }

    // 四套的靴子 ID 各不相同；只遍历一次当前装备，忽略耐久和 NBT，不跨事件保存结果。
    function wornSet(player, sets) {
        const slots = player.getArmorSlots().iterator()
        const boots = nextArmorId(slots)
        if (!boots) return null
        for (const set of sets) {
            // 整合包的 Rhino 在循环体内需用 let 刷新逐次绑定。
            let namespace = set == "infinity" ? "avaritia:" : "kubejs:"
            let ids = helpers.armorSets[set]
            if (boots != namespace + ids[0]) continue
            for (let i = 1; i < ids.length; i++) {
                if (nextArmorId(slots) != namespace + ids[i]) return null
            }
            return set
        }
        return null
    }

    function checkCreationDimension(event, set) {
        const player = event.player
        if (player.getLevel().getDimension() != "kubejs:create") return
        const name = player.getName().getString()
        // 创世维度只允许磁流体星物质套装；仍按原顺序传送、击杀并清理周围实体。
        if (set != "magneto") {
            player.getServer().runCommandSilent(`execute in minecraft:overworld as ${name} run tp 0 100 0`)
            player.kill()
        }
        event.getServer().runCommandSilent(`execute at ${name} run kill @e[distance=..100,name=!${name},type=!item]`)
    }

    function updateSuitAbilities(player, set) {
        if (set) {
            player.potionEffects.add("minecraft:saturation", 200, 0, false, false)
            if (player.persistentData.getBoolean("nv")) player.potionEffects.add("minecraft:night_vision", 300, 0, false, false)
            if (!player.abilities.mayfly) {
                player.abilities.mayfly = true
                player.persistentData.putInt("fly", 1)
                player.persistentData.putInt("fspeed", 1)
                player.onUpdateAbilities()
            }
        } else if (player.persistentData.getInt("fly") == 1) {
            player.abilities.mayfly = false
            player.persistentData.putInt("fly", 0)
            player.abilities.setFlyingSpeed(baseFlyingSpeed)
            player.persistentData.putInt("fspeed", 1)
            player.onUpdateAbilities()
        }
    }

    function rechargeTwister(player) {
        // 保留原次数判断：每秒加一；超过二十时仅将提示显示为二十。
        const uses = player.persistentData.getInt("tt")
        const held = player.getHeldItem("main_hand") == "kubejs:time_twister"
        if (uses <= 20) player.persistentData.putInt("tt", uses + 1)
        if (held) player.setStatusMessage("可使用次数：" + (uses > 20 ? 20 : uses + 1))
    }

    function flyingSpeed(player, maxMultiplier) {
        const abilities = player.abilities
        if (player.isSteppingCarefully()) {
            abilities.setFlyingSpeed(baseFlyingSpeed)
            player.setStatusMessage("飞行速度重置")
            player.persistentData.putInt("fspeed", 1)
            player.onUpdateAbilities()
            return
        }
        const liveSpeed = abilities.getFlyingSpeed()
        const maxSpeed = baseFlyingSpeed * maxMultiplier
        if (liveSpeed >= maxSpeed - flightSpeedEpsilon) {
            if (liveSpeed > maxSpeed + flightSpeedEpsilon) {
                abilities.setFlyingSpeed(maxSpeed)
                player.persistentData.putInt("fspeed", maxMultiplier)
                player.onUpdateAbilities()
            }
            player.setStatusMessage("达到极限")
            return
        }
        // Read the authoritative ability, not a counter that can outlive equipment changes.
        const next = Math.min(maxMultiplier, Math.max(1, Math.floor((liveSpeed + flightSpeedEpsilon) / baseFlyingSpeed)) + 1)
        abilities.setFlyingSpeed(baseFlyingSpeed * next)
        player.persistentData.putInt("fspeed", next)
        player.setStatusMessage("飞行速度x" + next)
        player.onUpdateAbilities()
    }

    PlayerEvents.tick(event => {
        const player = event.player
        if (player.age % 20 != 0) return
        player.onUpdateAbilities()
        const set = wornSet(player, abilitySets)
        checkCreationDimension(event, set)
        updateSuitAbilities(player, set)
        rechargeTwister(player)
    })

    NetworkEvents.dataReceived("global.flyingspeedKey.consumeClick", event => {
        const player = event.player
        if (!player || !player.abilities.mayfly) return
        const set = wornSet(player, speedSets)
        if (set) flyingSpeed(player, flightLimits[set])
    })

    NetworkEvents.dataReceived("global.nightvisionKey.consumeClick", event => {
        const player = event.player
        if (!wornSet(player, abilitySets)) return
        const enabled = !player.persistentData.getBoolean("nv")
        player.persistentData.putBoolean("nv", enabled)
        if (!enabled) player.removeEffect("minecraft:night_vision")
        player.setStatusMessage(enabled ? "夜视开启" : "夜视关闭")
    })

    EntityEvents.hurt("player", event => {
        const sets = helpers.armorSets
        if (helpers.isWearing(event.entity, sets.magneto)) event.cancel()
        // 太空服和空间镄保留氧气、溺水免伤条件及原事件对象。
        const source = event.getSource().type().msgId()
        if (source != "oxygen" && source != "drown") return
        if (helpers.isWearing(event.entity, sets.quarktech) ||
            helpers.isWearing(event.entity, sets.quarktechAdv) ||
            helpers.isWearing(event.player, sets.spaceFermium)) event.cancel()
    })
})()
