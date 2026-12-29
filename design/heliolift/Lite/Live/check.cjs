// Run with Node.js 22+. Read only the local bundle and exercise the viewer's pure JS.
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
require("./litematic.js");
require("./ports.js");
require("./surface.js");

const read = file => fs.readFileSync(path.join(__dirname, "..", file));
const json = read("Heliolift.html").toString().match(/<script id="assets" type="application\/json">([\s\S]*?)<\/script>/);
assert(json, "找不到离线预览中的蓝图数据");
const data = JSON.parse(json[1]);
const baseline = {
  // Blocks, visible faces, blocks with at least one connected face, beams, shell
  Standard:           [29130,  98380, 21152, 6, true],
  AB:                 [45141, 151084, 34029, 8, true],
  O:                  [60662, 201498, 48059, 8, true],
  "Parts/Shield":     [28334,  97996, 22847, 0, true],
  "Parts/Rings":      [26216,  85016, 19831, 0, false],
  "Parts/Collectors": [ 6112,  19520,  5392, 0, false]
};

function checkBeams(cells, positions, spec) {
  const active = sample => helioPorts(sample, data).beams;
  const full = spec.beams.map(({ start, end }) => ({ start, end }));
  const trial = new Int32Array(cells.length + 4);
  trial.set(cells);
  const original = trial.subarray(0, cells.length);
  const armor = data.faces.findIndex(([key]) => key === "armor") + 1;
  assert(armor > 0);
  for (const [i, beam] of spec.beams.entries()) {
    const missing = full.filter((_, j) => i !== j);
    const at = positions.get(beam.sources[0].slice(0, 3).join());
    assert.equal(data.faces[cells[at + 3] - 1][0], "flare");
    original.set(original.subarray(-4), at);
    assert.deepEqual(active(original.subarray(0, -4)), missing, "拆除聚焦孔");
    original.set(cells.subarray(at, at + 4), at);
    assert.deepEqual(active(original), full, "复原聚焦孔");

    const middle = beam.path[Math.floor(beam.path.length / 2)];
    assert(!positions.has(middle.join()), "原光路应为空");
    trial.set([...middle, armor], cells.length);
    assert.deepEqual(active(trial), missing, "阻断光路");
    assert.deepEqual(active(original), full, "移开遮挡物");
  }
}

async function check() {
  // Mixed finishes of one metal must still join when a neighbor moves back.
  const [a, b] = data.faces.flatMap(([key], i) => key === "armor" ? [i + 1] : []);
  const pair = Int32Array.of(0, 0, 0, a, 1, 0, 0, b);
  for (const [x, expected] of [[1, 2], [2, 0], [1, 2]]) {
    pair[4] = x;
    assert.equal(helioSurfaces(pair, data).linked, expected, "移动相邻异纹钛甲");
  }

  const packed = {};
  for (const [name, spec] of Object.entries(data.tiers))
    packed[name] = Buffer.from(spec.cells, "base64");
  let offset = 0;
  ["Shield", "Rings", "Collectors"].forEach((name, i) => {
    const end = offset + data.tiers.O.parts[i] * 4;
    packed["Parts/" + name] = packed.O.subarray(offset, end);
    offset = end;
  });
  assert.equal(offset, packed.O.length);

  for (const [name, expected] of Object.entries(baseline)) {
    const { cells } = await readHeliolift(new Blob([read(name + ".litematic")]), data.faces);
    const bytes = packed[name], positions = new Map();
    assert.equal(bytes.length, cells.length, name);
    // O is stored in part order, whereas the Litematic uses spatial regions.
    for (let i = 0; i < cells.length; i += 4)
      positions.set(cells.subarray(i, i + 3).join(), i);
    if (expected[3]) checkBeams(cells, positions, data.tiers[name]);
    for (let i = 0; i < bytes.length; i += 4) {
      const xyz = [bytes[i] - 128, bytes[i + 1] - 128, bytes[i + 2] - 128].join();
      assert(positions.has(xyz), name + " 坐标 " + xyz);
      assert.equal(cells[positions.get(xyz) + 3], bytes[i + 3], name + " 纹样 " + xyz);
      positions.delete(xyz);
    }
    assert.equal(positions.size, 0, name);
    const { visible, linked } = helioSurfaces(cells, data);
    const { tier, origin, beams, shell } = helioPorts(cells, data);
    assert.equal(tier, name.startsWith("Parts/") ? "O" : name);
    assert.deepEqual(origin, [0, 0, 0]);
    assert.deepEqual([cells.length / 4, visible, linked, beams.length, shell], expected, name);
    console.log(name, cells.length / 4, "格", visible, "面", linked, "格连接", beams.length, "束");
  }
}

check().catch(error => { console.error(error); process.exitCode = 1; });
