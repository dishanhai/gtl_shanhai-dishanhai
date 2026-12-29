// Local import only. Decode the saved geometry and panel, never the baked link.
(() => {
  "use strict";
  const MiB = 1024 * 1024;
  const MAX_BYTES = 24 * MiB, MAX_CELLS = 120000, MAX_SPAN = 384;
  const PREFIX = "gt_shanhai:heliolift_";
  const fail = message => { throw new Error(message); };

  async function unpack(file) {
    if (!(file instanceof Blob) || !file.size) fail("请选择非空的 .litematic 蓝图。");
    if (file.size > MAX_BYTES) fail("蓝图文件超过 24 MiB。");
    const [a, b] = new Uint8Array(await file.slice(0, 2).arrayBuffer());
    if (a === 10) return new Uint8Array(await file.arrayBuffer());
    const gzip = a === 31 && b === 139;
    if (!gzip && !(a === 120 && (a * 256 + b) % 31 === 0))
      fail("文件格式不符，请选择 .litematic 蓝图。");
    if (file.size > 8 * MiB) fail("压缩蓝图不能超过 8 MiB。");
    if (typeof DecompressionStream !== "function")
      fail("当前浏览器不支持读取压缩蓝图，请使用新版浏览器。");

    // Feed short chunks so one highly compressed run cannot inflate the entire
    // file before the reader can check the byte budget.
    const raw = new Uint8Array(await file.arrayBuffer());
    let cursor = 0;
    const stream = new ReadableStream({
      pull(controller) {
        if (cursor >= raw.length) return controller.close();
        controller.enqueue(raw.subarray(cursor, cursor + 4096));
        cursor += 4096;
      }
    });
    const reader = stream.pipeThrough(new DecompressionStream(gzip ? "gzip" : "deflate")).getReader();
    const chunks = [];
    let count = 0;
    while (true) {
      const { done, value } = await reader.read().catch(() => fail("蓝图压缩数据损坏或不完整。"));
      if (done) break;
      count += value.length;
      if (count > MAX_BYTES) {
        await reader.cancel().catch(() => {});
        fail("蓝图解压后超过 24 MiB。");
      }
      chunks.push(value);
    }
    const bytes = new Uint8Array(count);
    let offset = 0;
    for (const chunk of chunks) {
      bytes.set(chunk, offset);
      offset += chunk.length;
    }
    return bytes;
  }

  function readNBT(bytes) {
    const view = new DataView(bytes.buffer, bytes.byteOffset, bytes.byteLength);
    const decoder = new TextDecoder("utf-8", { ignoreBOM: true });
    let offset = 0, remaining = 350000;
    function take(length) {
      const start = offset;
      offset += length;
      if (offset > bytes.length) fail("蓝图的 NBT 数据不完整。");
      return start;
    }
    const byte = () => view.getUint8(take(1));
    const int = () => view.getInt32(take(4));
    function size() {
      const n = int();
      if (n < 0) fail("蓝图包含负数长度的 NBT 数组。");
      return n;
    }
    function text() {
      const n = view.getUint16(take(2));
      const start = take(n);
      return decoder.decode(bytes.subarray(start, offset));
    }
    function read(type, depth) {
      if (depth > 20 || --remaining < 0) fail("蓝图的 NBT 层级或字段数量过多。");
      switch (type) {
        case 3: return int();
        case 8: return text();
        case 9: {
          const item = byte(), n = size();
          if (item > 12 || (!item && n) || n > 65536) fail("NBT 列表类型或长度不正确。");
          const list = [];
          for (let i = 0; i < n; i++) list.push(read(item, depth + 1));
          return list;
        }
        case 10: {
          const record = Object.create(null);
          for (let tag; (tag = byte());) {
            const name = text();
            if (Object.hasOwn(record, name)) fail("蓝图中有重复的 NBT 字段。");
            record[name] = read(tag, depth + 1);
          }
          return record;
        }
        case 12: {
          const length = size() * 8;
          return new DataView(bytes.buffer, bytes.byteOffset + take(length), length);
        }
        // Unused numeric metadata, preview and other arrays have no geometry.
        case 1: take(1); break;
        case 2: take(2); break;
        case 5: take(4); break;
        case 4: case 6: take(8); break;
        case 7: take(size()); break;
        case 11: take(size() * 4); break;
        default: fail("蓝图包含无法识别的 NBT 类型。");
      }
      return null;
    }
    if (byte() !== 10) fail("缺少蓝图的 NBT 根节点。");
    text(); // root name
    const root = read(10, 0);
    if (offset !== bytes.length) fail("蓝图末尾含有额外数据。");
    return root;
  }

  function record(obj) {
    return obj !== null && typeof obj === "object" && Object.getPrototypeOf(obj) === null;
  }

  function makePalette(items, table) {
    if (!Array.isArray(items) || !items.length) fail("分区缺少方块调色板。");
    return items.map(item => {
      if (!record(item) || typeof item.Name !== "string") fail("分区中存在无效的方块名称。");
      if (item.Name === "minecraft:air") return 0;
      const props = item.Properties;
      if (props !== undefined && (!record(props) || Object.keys(props).some(k => k !== "panel" && k !== "link")))
        fail("方块属性不属于本套举星者。");
      const panels = table.get(item.Name);
      if (!panels) fail("仅支持缩小版举星者专用蓝图，请勿导入原版替换或其他结构。");
      const panel = props?.panel === undefined ? 0 : props.panel;
      const index = (typeof panel === "string" || Number.isInteger(panel)) && panels.get(String(panel));
      if (!index) fail("蓝图中的方块纹样编号无效。");
      return index;
    });
  }

  async function decode(root, faces) {
    if (![5, 6, 7].includes(root.Version) || !record(root.Regions))
      fail("请使用含有分区的 Litematic v5、v6 或 v7 蓝图。");
    const regions = Object.values(root.Regions);
    if (!regions.length || regions.length > 2048) fail("蓝图缺少分区或分区数量过多。");
    const table = new Map();
    faces.forEach(([key, panel], i) => {
      if (key === "jet" || key === "plasma") return;
      const name = PREFIX + key;
      if (!table.has(name)) table.set(name, new Map());
      table.get(name).set(String(panel), i + 1);
    });
    const cells = new Int32Array(MAX_CELLS * 4), occupied = new Set();
    const lo = [Infinity, Infinity, Infinity], hi = [-Infinity, -Infinity, -Infinity];
    let count = 0, scanned = 0, nextYield = 1000000;
    for (const region of regions) {
      if (!record(region) || !record(region.Position) || !record(region.Size))
        fail("分区缺少原点或尺寸。");
      const origin = [], dims = [];
      for (const [i, axis] of ["x", "y", "z"].entries()) {
        const pos = region.Position[axis], size = region.Size[axis];
        if (!Number.isInteger(pos) || !Number.isInteger(size) || !size || Math.abs(size) > MAX_SPAN)
          fail("分区原点或尺寸异常，单边最多 384 格。");
        // Negative sizes move the region's minimum. Indices still run +X, +Z, +Y.
        origin[i] = pos + Math.min(0, size + 1);
        dims[i] = Math.abs(size);
        lo[i] = Math.min(lo[i], origin[i]);
        hi[i] = Math.max(hi[i], origin[i] + dims[i] - 1);
        if (lo[i] < -511 || hi[i] > 511 || hi[i] - lo[i] >= MAX_SPAN)
          fail("蓝图超出坐标范围，单边最多 384 格，坐标须在 -511 到 511 之间。");
      }
      const [sx, sy, sz] = dims, [x0, y0, z0] = origin;
      const volume = sx * sy * sz;
      if (scanned + volume > 16000000) fail("蓝图分区体积总和超过 1600 万格。");
      const palette = makePalette(region.BlockStatePalette, table);
      const words = region.BlockStates;
      const bits = Math.max(2, 32 - Math.clz32(palette.length - 1)), mask = (1 << bits) - 1;
      if (!(words instanceof DataView) || words.byteLength !== Math.ceil(volume * bits / 64) * 8)
        fail("分区的方块位流与尺寸不符。");

      for (let i = 0, bit = 0; i < volume; i++, bit += bits) {
        if (scanned + i >= nextYield) {
          await new Promise(resolve => setTimeout(resolve, 0));
          nextYield += 1000000;
        }
        // Each big-endian long is packed low bit first. Read 32-bit halves in
        // reversed pairs, including entries crossing either a half or a long.
        const lane = bit >>> 5, shift = bit & 31;
        let index = words.getUint32((lane ^ 1) * 4) >>> shift;
        if (shift + bits > 32)
          index |= words.getUint32(((lane + 1) ^ 1) * 4) << (32 - shift);
        const face = palette[index & mask];
        if (face === undefined) fail("分区使用了不存在的调色板编号。");
        if (!face) continue;
        const yz = Math.floor(i / sx);
        const x = x0 + i % sx, y = y0 + Math.floor(yz / sz), z = z0 + yz % sz;
        const key = ((x + 511) * 1024 + y + 511) * 1024 + z + 511;
        if (occupied.has(key)) fail("不同分区在同一位置重复放置了方块。");
        if (count === MAX_CELLS) fail("蓝图方块数超过 12 万。");
        occupied.add(key);
        cells[count * 4] = x;
        cells[count * 4 + 1] = y;
        cells[count * 4 + 2] = z;
        cells[count * 4 + 3] = face;
        count++;
      }
      scanned += volume;
    }
    if (!count) fail("蓝图中没有可显示的举星者方块。");
    const meta = root.Metadata;
    if (meta !== undefined && (!record(meta) ||
        (meta.TotalBlocks !== undefined && meta.TotalBlocks !== count) ||
        (meta.RegionCount !== undefined && meta.RegionCount !== regions.length)))
      fail("蓝图记录的方块数或分区数与实际数据不符。");
    return { cells: cells.slice(0, count * 4) };
  }

  globalThis.readHeliolift = async function readHeliolift(file, faces) {
    return decode(readNBT(await unpack(file)), faces);
  };
})();
