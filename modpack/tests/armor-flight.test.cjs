const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const { test } = require('node:test')
const vm = require('node:vm')

const source = fs.readFileSync(path.join(__dirname, '../overrides/kubejs/server_scripts/armor_abilities.js'), 'utf8')
const slots = ['boots', 'leggings', 'chestplate', 'helmet']
const suits = {
  magneto: slots.map(name => 'magnetohydrodynamicallyconstrainedstarmatter_' + name),
  fermium: slots.map(name => 'fermium_' + name),
  spaceFermium: slots.map(name => 'space_fermium_' + name),
  quarktech: slots.map(name => 'quarktech_' + name),
  quarktechAdv: slots.map(name => (name === 'chestplate' ? 'advanced_' : '') + 'quarktech_' + name),
  infinity: ['infinity_boots', 'infinity_pants', 'infinity_chestplate', 'infinity_helmet']
}

function fixture(set = 'fermium') {
  let speed = Math.fround(.05), updates = 0, mutationCount = 0, message = null
  let sneak = false
  let items = suits[set].map(id => ({ getId: () => (set === 'infinity' ? 'avaritia:' : 'kubejs:') + id, isEmpty: () => false }))
  const values = { fspeed: 1 }
  let tick, hurt
  const registrations = []
  const listeners = {}
  const player = {
    age: 20,
    abilities: { mayfly: true, getFlyingSpeed: () => speed, setFlyingSpeed: x => { speed = Math.fround(x); mutationCount++ } },
    persistentData: {
      getInt: name => values[name] || 0,
      putInt: (name, value) => { values[name] = value },
      getBoolean: name => values[name] === true,
      putBoolean: (name, value) => { values[name] = value }
    },
    potionEffects: { add() {} },
    onUpdateAbilities: () => { updates++ },
    setStatusMessage: text => { message = text },
    isSteppingCarefully: () => sneak,
    getName: () => ({ getString: () => 'Fixture' }),
    getLevel: () => ({ getDimension: () => 'minecraft:overworld' }),
    getHeldItem: () => null,
    getArmorSlots: () => ({
      // Do not rely on a Java stack-list display representation.
      toString: () => 'armor with damage/NBT or a different serialization',
      iterator: () => { let i = 0; return { hasNext: () => i < items.length, next: () => items[i++] } }
    })
  }
  vm.runInNewContext(source, {
    global: { gtlPlayer: {
      armorSets: suits,
      isWearing(player, ids) {
        const iterator = player.getArmorSlots().iterator()
        for (let i = 0; i < 4; i++) {
          if (!iterator.hasNext()) return false
          const stack = iterator.next()
          if (stack.isEmpty() || stack.getId().split(':').pop() !== ids[i]) return false
        }
        return true
      }
    } },
    PlayerEvents: { tick: cb => { registrations.push('tick'); tick = cb } },
    NetworkEvents: { dataReceived: (name, cb) => { registrations.push(name); listeners[name] = cb } },
    EntityEvents: { hurt: (type, cb) => { registrations.push('hurt:' + type); hurt = cb } }
  })
  return {
    player, values, press: () => listeners['global.flyingspeedKey.consumeClick']({ player }),
    registrations, nightVision: () => listeners['global.nightvisionKey.consumeClick']({ player }),
    hurt: (kind, eventPlayer = player) => {
      let cancelled = false
      hurt({
        entity: player, player: eventPlayer, cancel: () => { cancelled = true },
        getSource: () => ({ type: () => ({ msgId: () => kind }) })
      })
      return cancelled
    },
    tick: () => tick({ player, getServer: () => player.getServer() }), read: () => ({ speed, updates, mutationCount, message }),
    sneak: (value = true) => { sneak = value }, emptySlot: () => { items[3] = { isEmpty: () => true } },
    otherNamespace: () => { items[3] = { isEmpty: () => false, getId: () => 'foreign:' + suits[set][3] } },
    setLiveSpeed: value => { speed = Math.fround(value) }
  }
}

test('full armor matches item IDs and a stale saved counter cannot stall the first step', () => {
  const f = fixture()
  f.values.fspeed = 99
  f.press()
  assert.deepEqual(f.read(), { speed: Math.fround(.1), updates: 1, mutationCount: 1, message: '飞行速度x2' })
  assert.equal(f.values.fspeed, 2)
})

test('every suit reaches but never exceeds its own cap, including Float rounding', () => {
  for (const [suit, count] of Object.entries({ magneto: 8, fermium: 4, spaceFermium: 4, infinity: 6 })) {
    const f = fixture(suit)
    for (let i = 1; i < count; i++) f.press()
    assert.equal(f.read().speed, Math.fround(count * .05))
    assert.equal(f.values.fspeed, count)
    f.press()
    assert.equal(f.read().mutationCount, count - 1)
    assert.equal(f.read().message, '达到极限')
  }
})

test('Shift resets, then the next ordinary key responds to the live speed', () => {
  const f = fixture()
  f.setLiveSpeed(.15)
  f.sneak()
  f.press()
  assert.equal(f.read().speed, Math.fround(.05))
  assert.equal(f.values.fspeed, 1)
  assert.equal(f.read().updates, 1)
  f.sneak(false)
  f.press()
  assert.equal(f.read().speed, Math.fround(.1))
})

test('partial set and ungranted flight cannot change speed via the server event', () => {
  const partial = fixture()
  partial.emptySlot()
  partial.press()
  assert.equal(partial.read().mutationCount, 0)
  const grounded = fixture()
  grounded.player.abilities.mayfly = false
  grounded.press()
  assert.equal(grounded.read().mutationCount, 0)
  grounded.tick()
  assert.equal(grounded.player.abilities.mayfly, true)
  grounded.press()
  assert.equal(grounded.read().speed, Math.fround(.10))
})

test('changing to a lower-cap suit clamps a higher inherited speed on the next press', () => {
  const f = fixture('fermium')
  f.setLiveSpeed(.4)
  f.values.fspeed = 8
  f.press()
  assert.deepEqual(f.read(), { speed: Math.fround(.2), updates: 1, mutationCount: 1, message: '达到极限' })
  assert.equal(f.values.fspeed, 4)
  f.press()
  assert.equal(f.read().mutationCount, 1)
})

test('a foreign item with the same path is not part of the registered suit', () => {
  const f = fixture()
  f.otherNamespace()
  f.press()
  assert.equal(f.read().mutationCount, 0)
})

test('registers each server listener once in pack order', () => {
  assert.deepEqual(fixture().registrations, [
    'tick', 'global.flyingspeedKey.consumeClick', 'global.nightvisionKey.consumeClick', 'hurt:player'
  ])
})

test('each ability check walks the current equipment once, never a cached suit', () => {
  const f = fixture('spaceFermium')
  const getSlots = f.player.getArmorSlots
  let reads = 0
  f.player.getArmorSlots = () => { reads++; return getSlots() }
  f.tick()
  assert.equal(reads, 1)
  f.press()
  assert.equal(reads, 2)
  f.emptySlot()
  f.nightVision()
  assert.equal(reads, 3)
  assert.equal(f.values.nv, undefined)
})

test('one-second suit effects revoke only flight granted by this script', () => {
  const f = fixture('spaceFermium')
  const effects = []
  f.player.abilities.mayfly = false
  f.player.potionEffects.add = (...args) => effects.push(args)
  f.player.removeEffect = id => effects.push(['remove', id])
  f.player.age = 19
  f.tick()
  assert.equal(f.read().updates, 0)
  assert.equal(f.values.tt, undefined)
  f.nightVision()
  assert.equal(f.read().message, '夜视开启')
  f.player.age = 20
  f.tick()
  assert.equal(f.values.fly, 1)
  assert.equal(f.read().updates, 2)
  f.nightVision()
  assert.equal(f.values.nv, false)
  assert.equal(f.read().message, '夜视关闭')
  assert.deepEqual(effects, [
    ['minecraft:saturation', 200, 0, false, false],
    ['minecraft:night_vision', 300, 0, false, false],
    ['remove', 'minecraft:night_vision']
  ])
  f.press()
  f.emptySlot()
  f.tick()
  assert.equal(f.player.abilities.mayfly, false)
  assert.equal(f.values.fly, 0)
  assert.equal(f.values.fspeed, 1)
  assert.equal(f.read().speed, Math.fround(.05))

  const external = fixture('infinity')
  external.nightVision()
  external.tick()
  assert.equal(external.values.nv, undefined)
  assert.equal(external.values.fly, undefined)
  assert.equal(external.player.abilities.mayfly, true)
  external.player.abilities.mayfly = false
  external.tick()
  assert.equal(external.player.abilities.mayfly, false)
})

test('creation dimension keeps teleport, death, cleanup order and magneto exception', () => {
  for (const set of ['fermium', 'magneto']) {
    const f = fixture(set)
    const calls = []
    f.player.getLevel = () => ({ getDimension: () => 'kubejs:create' })
    f.player.getServer = () => ({ runCommandSilent: command => calls.push(command) })
    f.player.kill = () => calls.push('kill')
    f.tick()
    const cleanup = 'execute at Fixture run kill @e[distance=..100,name=!Fixture,type=!item]'
    assert.deepEqual(calls, set === 'magneto' ? [cleanup] : [
      'execute in minecraft:overworld as Fixture run tp 0 100 0', 'kill', cleanup
    ])
  }
})

test('time twister increments at 20, then displays 20 without rewriting the stored count', () => {
  const f = fixture()
  f.player.getHeldItem = hand => hand === 'main_hand' ? 'kubejs:time_twister' : null
  f.values.tt = 20
  f.tick()
  assert.equal(f.values.tt, 21)
  assert.equal(f.read().message, '可使用次数：21')
  f.tick()
  assert.equal(f.values.tt, 21)
  assert.equal(f.read().message, '可使用次数：20')
})

test('damage protection keeps the pack helper and distinguishes entity from event.player', () => {
  const magneto = fixture('magneto')
  magneto.otherNamespace()
  assert.equal(magneto.hurt('fire'), true)
  for (const set of ['quarktech', 'quarktechAdv', 'spaceFermium']) {
    const f = fixture(set)
    assert.equal(f.hurt('oxygen'), true)
    assert.equal(f.hurt('drown'), true)
    assert.equal(f.hurt('fire'), false)
  }
  const space = fixture('spaceFermium'), other = fixture('fermium')
  assert.equal(space.hurt('drown', other.player), false)
  assert.equal(other.hurt('oxygen', space.player), true)
})
