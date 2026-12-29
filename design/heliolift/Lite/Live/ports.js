// Match the current lens blocks and air paths, in the same integer-centred
// coordinates as the visible mesh. No bounding-box or filename assumptions.
(() => {
  "use strict";
  // materials.BASE indices: flare, then the two shell tiles, rim, lines and nodes.
  const FLARE = 9, isShell = f => f >= 11 && f <= 17;
  const key = (x, y, z) => (x * 1024 + y) * 1024 + z;

  function median(bins, n, min) {
    let i = 0, count = 0;
    while (count < n / 2) count += bins[i++];
    const low = i - 1;
    while (count <= n / 2) count += bins[i++];
    return min + Math.round((low + i - 1) / 2);
  }

  globalThis.helioPorts = function helioPorts(cells, { family, tiers }) {
    if (!cells.length) return { tier: "Standard", origin: [0, 0, 0], beams: [], shell: false };
    let panels = 0;
    const min = [cells[0], cells[1], cells[2]];
    for (let i = 0; i < cells.length; i += 4) {
      if (isShell(family[cells[i + 3]])) panels++;
      for (let j = 0; j < 3; j++) min[j] = Math.min(min[j], cells[i + j]);
    }

    // Only the honeycomb determines the centre of a complete structure.
    // A moved tower or a stray distant block must not displace every beam.
    const sphere = panels >= 1024;
    const bins = min.map(() => new Uint32Array(384)); // same span limit as the importer
    for (let i = 0; i < cells.length; i += 4) {
      if (sphere && !isShell(family[cells[i + 3]])) continue;
      for (let j = 0; j < 3; j++) bins[j][cells[i + j] - min[j]]++;
    }
    const n = sphere ? panels : cells.length / 4;
    const origin = bins.map((hist, j) => median(hist, n, min[j]));
    const [cx, cy, cz] = origin;
    const options = Object.entries(tiers).map(([tier, info]) => ({
      tier, radius: sphere ? info.ball : info.belt, matches: 0, octants: 0
    }));
    const plane = new Map();
    for (let i = 0; i < cells.length; i += 4) {
      const x = cells[i] - cx, y = cells[i + 1] - cy, z = cells[i + 2] - cz;
      const block = family[cells[i + 3]];
      // Every traced beam lies on the equator or on the polar axis.
      if (!y || (!x && !z)) plane.set(key(x, y, z), block);
      if (sphere && !isShell(block)) continue;
      const r = Math.sqrt(x * x + y * y + z * z);
      for (const choice of options) {
        if (Math.abs(r - choice.radius) > (sphere ? 2 : 6)) continue;
        choice.matches++;
        choice.octants |= 1 << ((x < 0) | (y < 0) << 1 | (z < 0) << 2);
      }
    }
    const { tier, matches, octants } = options.sort((a, b) => b.matches - a.matches)[0];
    const shell = sphere && matches >= 1024 && octants === 255;

    // Opposite axes are symmetric. Resolve quarter turns by actual lenses,
    // never by how many beam paths happen to be unblocked after an edit.
    function inspect(turned) {
      const sample = ([x, y, z]) => plane.get(turned ? key(-z, y, x) : key(x, y, z));
      const lens = p => p[3] === "flare" && sample(p) === FLARE;
      const point = ([x, y, z]) => turned ? [cx - z, cy + y, cz + x] : [cx + x, cy + y, cz + z];
      const beams = [];
      let score = 0;
      for (const beam of tiers[tier].beams) {
        const source = beam.sources.some(lens), sink = beam.sinks.some(lens);
        score += Number(source) + Number(sink);
        if (source && sink && !beam.path.some(sample))
          beams.push({start: point(beam.start), end: point(beam.end)});
      }
      return { score, beams };
    }
    const straight = inspect(false), turned = inspect(true);
    const beams = (turned.score > straight.score ? turned : straight).beams;
    return { tier, origin, beams, shell };
  };
})();
