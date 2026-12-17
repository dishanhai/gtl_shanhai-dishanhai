package com.dishanhai.gt_shanhai.client.renderer.asteria;

import org.joml.Vector3f;

import java.io.DataInputStream;
import java.io.IOException;

/** The same unsigned depletion thresholds drive GPU visibility and first-contact ray traversal. */
final class AsteriaBody {
    private static final int SIDE = 96, HALF = SIDE / 2;
    private final char[] removal = new char[SIDE * SIDE * SIDE];
    private final byte[] mineral = new byte[removal.length];

    private static int index(int x, int y, int z) {
        return ((x + HALF) * SIDE + y + HALF) * SIDE + z + HALF;
    }

    static AsteriaBody read(DataInputStream input) throws IOException {
        int magic = input.readInt(), count = input.readInt();
        var body = new AsteriaBody();
        if (magic != 0x41534431 || count <= 0 || count > body.removal.length)
            throw new IOException("Invalid ASTERIA depletion header");
        for (int i = 0; i < count; i++) {
            int x = input.readByte(), y = input.readByte(), z = input.readByte();
            byte ore = input.readByte();
            char value = input.readChar();
            if (Math.max(Math.abs(x), Math.max(Math.abs(y), Math.abs(z))) >= HALF || value == 0 || ore < 0 || ore > 31)
                throw new IOException("Invalid ASTERIA voxel");
            int n = index(x, y, z);
            if (body.removal[n] != 0) throw new IOException("Duplicate ASTERIA voxel");
            body.removal[n] = value;
            body.mineral[n] = ore;
        }
        if (input.read() != -1 || body.removal[index(0, 0, 0)] != 65535)
            throw new IOException("Invalid ASTERIA core");
        return body;
    }

    record Hit(Vector3f point, int material, int end) {
        boolean vein() {
            return material == 1 || material == 3 || material == 16 || material == 17 || material == 28;
        }
    }

    /** Grid cell (0,0,0) has bounds [-.5,.5]. Starts may be outside the grid. */
    Hit first(Vector3f source, float ax, float ay, float az, int cut) {
        double dx = ax - source.x, dy = ay - source.y, dz = az - source.z;
        int x = cell(source.x), y = cell(source.y), z = cell(source.z);
        int sx = dx < 0 ? -1 : 1, sy = dy < 0 ? -1 : 1, sz = dz < 0 ? -1 : 1;
        double tx = boundary(x, source.x, sx, dx), ty = boundary(y, source.y, sy, dy), tz = boundary(z, source.z, sz, dz);
        double ux = Math.abs(1 / dx), uy = Math.abs(1 / dy), uz = Math.abs(1 / dz);
        double t = 0;
        for (int steps = 0; steps < 480 && t <= 1.5; steps++) {
            if (Math.abs(x) < HALF && Math.abs(y) < HALF && Math.abs(z) < HALF) {
                int i = index(x, y, z);
                if (removal[i] > cut)
                    return new Hit(new Vector3f((float) (source.x + dx * t), (float) (source.y + dy * t),
                            (float) (source.z + dz * t)), mineral[i], removal[i]);
            }
            t = Math.min(tx, Math.min(ty, tz));
            if (tx <= t) { x += sx; tx += ux; }
            if (ty <= t) { y += sy; ty += uy; }
            if (tz <= t) { z += sz; tz += uz; }
        }
        return null;
    }

    private static int cell(float f) { return (int) Math.floor(f + .5); }

    private static double boundary(int cell, float position, int sign, double delta) {
        return delta == 0 ? Double.POSITIVE_INFINITY : (cell + .5 * sign - position) / delta;
    }
}
