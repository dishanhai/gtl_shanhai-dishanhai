// Offline authoring tool. Pass the unpacked red StarLifter-Source project (three 0.188.0).
// Only geometry is baked. Radiance, camera, magnetic paths and exposure are evaluated in GLSL.
import {readFileSync, writeFileSync} from 'node:fs';
import {resolve} from 'node:path';
import {pathToFileURL} from 'node:url';
import {createHash} from 'node:crypto';
import {gzipSync} from 'node:zlib';
import assert from 'node:assert/strict';

const [project, output, flag] = process.argv.slice(2);
assert(project && output && (!flag || flag === '--check'),
    'node bake_observatory.mjs <source dir> <mesh.bin.gz> [--check]');
const file = name => resolve(project, name);
const digest = data => createHash('sha256').update(data).digest('hex');
const inputs = {
    assembly: 'ea404959990fb4545e9c9d2f6f5447f834cacdd795af2057536a40ce3eb35db9',
    cosmos: 'bd1fa688bdb88b98031881d2d0ba38157f92943c3a54f79c85cd4c8530c19fd9',
    flows: '99318452d406b98d67eecbe10c908bbf46ca9cced66a2997b42d42bc1d6200c0',
    glsl: 'ac7f717a7f116e0f93c37992878d121287464c9f0c5af7dc19838ffc4d1cf397',
    lights: 'c40238bdfda59eb7de689018783fbf53cb64addcda3c2ca2a226319d851e21c2',
    math: 'b8caf8a3d339b564e130af572f13b0680f23848aa8ba002e13a3172d4bd2b465',
    parts: '53d9751a3b8469ea5b89916dbf06dc9362347b4b3ffb48c62651824440ca8148',
    rings: 'a9450a1f1ef69603ee7556e0c5a1c87cb3fa0a79b54081c54c33255bcec1e8b9',
    shell: '4432a9f560c8118f6d9e2b404f47c5b15ee97b49a236849af19685ac604c2e82',
    structure: '6ca16e65eb0b69b4c9f77c39bf8dfa2ca30d926e700bf10bf134a425d2556230'
};
assert.equal(JSON.parse(readFileSync(file('node_modules/three/package.json'))).version, '0.188.0');
for (const [name, sha] of Object.entries(inputs)) {
    assert.equal(digest(readFileSync(file('src/' + name + '.mjs'))), sha, name);
}
const load = name => import(pathToFileURL(file('src/' + name + '.mjs')));
const {makeStructure} = await load('structure');
const {makeSky, makeStar} = await load('cosmos');
const {makeFlows} = await load('flows');
const {placeBeacons} = await load('lights');
const {outlets} = await load('assembly');
const rig = {children: [], add(part) { this.children.push(part.geometry); }};
makeSky(rig, {});
makeStar(rig, {});
makeFlows(rig, {});
placeBeacons(rig, {});
const [, stars, sun, corona, paths, motes, beacons] = rig.children;
const solids = makeStructure().filter(layer => layer.stage > 0);
const chunks = [Buffer.from('HLR1')];
const numbers = (...values) => {
    const bytes = Buffer.alloc(values.length * 4);
    values.forEach((v,i) => bytes.writeUInt32LE(v, i * 4));
    chunks.push(bytes);
};
// Preserve every index and float32 attribute. Merging layers sharing a material
// takes the completed assembly from nineteen solid draws to two.
function batch(name, meshes, keys) {
    const widths = keys.map(key => meshes[0].attributes[key].itemSize);
    const stride = widths.reduce((sum,n) => sum + n, 0);
    const count = meshes.reduce((sum,m) => sum + m.attributes.position.count, 0);
    const elements = meshes.reduce((sum,m) => sum + (m.index?.count ?? 0), 0);
    const data = Buffer.alloc(count * stride * 4), indices = Buffer.alloc(elements * 4);
    let base = 0, i = 0, p = 0;
    for (const m of meshes) {
        for (let j = 0; j < m.attributes.position.count; j++) {
            for (const [k,key] of keys.entries()) {
                const attribute = m.attributes[key];
                assert.equal(attribute.itemSize, widths[k]);
                for (let v = 0; v < widths[k]; v++) {
                    const value = attribute.array[j * widths[k] + v];
                    assert(Number.isFinite(value));
                    data.writeFloatLE(value, p);
                    p += 4;
                }
            }
        }
        if (m.index) for (const index of m.index.array) {
            assert(index < m.attributes.position.count);
            indices.writeUInt32LE(base + index, i);
            i += 4;
        }
        base += m.attributes.position.count;
    }
    numbers(count, stride, elements);
    chunks.push(data, indices);
    console.log(name, count, stride, elements, digest(data), digest(indices));
}
for (const shell of [false,true]) {
    batch(shell ? 'shield' : 'rig', solids.filter(p => (p.kind === 'shell') === shell).map(p => p.geometry),
        ['position','detail']);
}
batch('sun', [sun], ['position']);
batch('corona', [corona], ['position']);
batch('stars', [stars], ['position','stellar']);
// Stage is fixed at five in the terminal. Replace its per-vertex authoring tag
// with the outlet index. Free arches and track beacons have no channel.
function tag(geometry, key, active) {
    const {attributes: a} = geometry;
    for (let i = 0; i < a.position.count; i++) {
        let outlet = -1;
        if (active(i,a)) {
            const x = a.position.getX(i), y = a.position.getY(i), z = a.position.getZ(i);
            outlet = outlets.findIndex(({axis: d}) => (d.x*x+d.y*y+d.z*z) / Math.hypot(x,y,z) > .99999);
            assert(outlet >= 0);
        }
        a[key].setX(i, outlet);
    }
}
tag(paths,'spec',(i,a) => a.path.getW(i) < 2.5);
tag(motes,'spec',() => true);
tag(beacons,'info',(i,a) => i >= a.position.count - 3 * outlets.length);
batch('streams', [paths], ['position','tangent0','path','spec']);
batch('motes', [motes], ['position','spec','terminal']);
batch('beacons', [beacons], ['position','info']);
const packed = gzipSync(Buffer.concat(chunks), {level:9});
if (flag === '--check') assert(readFileSync(output).equals(packed), 'Mesh does not match the study');
else writeFileSync(output, packed, {flag:'wx'});
console.log(packed.length, digest(packed));
