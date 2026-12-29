// Build one instanced quad per exposed face from the current cells, ignoring saved links.
(() => {
  "use strict";
  globalThis.helioSurfaces = function helioSurfaces(cells, { family, frames, index }) {
    const min = [cells[0], cells[1], cells[2]], max = min.slice();
    for (let i = 4; i < cells.length; i += 4) {
      for (let axis = 0; axis < 3; axis++) {
        min[axis] = Math.min(min[axis], cells[i + axis]);
        max[axis] = Math.max(max[axis], cells[i + axis]);
      }
    }

    // A one-cell air border covers the whole 3x3x3 neighborhood, including
    // the voxel directly in front of a diagonal neighbor. X is contiguous.
    const sy = max[0] - min[0] + 3, sz = sy * (max[1] - min[1] + 3);
    const grid = new Uint8Array(sz * (max[2] - min[2] + 3));
    const offset = ([x, y, z]) => x + y * sy + z * sz;
    const origin = 1 + sy + sz - offset(min);
    const address = i => origin + cells[i] + cells[i + 1] * sy + cells[i + 2] * sz;

    // A pair of touching cells hides exactly two faces. Count it once
    // when placing its second member so the mesh allocation is exact.
    let visible = 0, hasGrid = false, hasRails = false;
    for (let i = 0; i < cells.length; i += 4) {
      const p = address(i);
      const adjacent = (grid[p - 1] > 0) + (grid[p + 1] > 0)
        + (grid[p - sy] > 0) + (grid[p + sy] > 0)
        + (grid[p - sz] > 0) + (grid[p + sz] > 0);
      visible += 6 - adjacent * 2;
      const material = family[cells[i + 3]];
      grid[p] = material;
      // Animated families in hull.frag. Plain panels never need an idle loop.
      if (material >= 11 && material <= 17) hasGrid = true;
      if (material === 6 || material === 7 || material === 10) hasRails = true;
    }

    // Builder matches the material ID, not the panel. An overlapping
    // trim of another material casts a shadow but does not break the seam.
    const directions = frames.map(frame => frame.map(offset));
    function joins(p, front, step, material) {
      return grid[p + step] === material && grid[front + step] !== material;
    }

    const mesh = new Int16Array(visible * 8);
    let cursor = 0, linked = 0;
    for (let i = 0; i < cells.length; i += 4) {
      const p = address(i), material = grid[p];
      let connected = false;
      for (let side = 0; side < directions.length; side++) {
        const axes = directions[side], front = p + axes[0];
        if (grid[front]) continue;
        const u = axes[1], v = axes[2];
        const occlusion = (grid[front - u] > 0) + (grid[front + u] > 0)
          + (grid[front - v] > 0) + (grid[front + v] > 0);

        // ctm.INDEX bits are L, U, R, D, LU, UR, RD, DL in face UVs.
        const left = joins(p, front, -u, material);
        const up = joins(p, front, v, material);
        const right = joins(p, front, u, material);
        const down = joins(p, front, -v, material);
        let mask = left | (up << 1) | (right << 2) | (down << 3);
        if (left && up && joins(p, front, v - u, material)) mask |= 16;
        if (right && up && joins(p, front, v + u, material)) mask |= 32;
        if (right && down && joins(p, front, u - v, material)) mask |= 64;
        if (left && down && joins(p, front, -v - u, material)) mask |= 128;
        const layout = index[mask];
        if (layout) connected = true;
        mesh[cursor++] = cells[i];
        mesh[cursor++] = cells[i + 1];
        mesh[cursor++] = cells[i + 2];
        mesh[cursor++] = side;
        mesh[cursor++] = cells[i + 3];
        mesh[cursor++] = layout;
        mesh[cursor++] = material;
        mesh[cursor++] = occlusion;
      }
      if (connected) linked++;
    }
    return { mesh, linked, visible, bounds: [min, max], grid: hasGrid, rails: hasRails };
  };
})();
