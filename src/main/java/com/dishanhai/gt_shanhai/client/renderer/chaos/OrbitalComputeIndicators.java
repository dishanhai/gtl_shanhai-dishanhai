// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalEffectTopology;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalEffectTopology.Surface;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Highlight regions recovered from installed device types and their exported 16px face-mask samples. */
final class OrbitalComputeIndicators {
    private record Rect(double u, double v, double halfWidth, double halfHeight) {}
    private record Basis(Vec3 u, Vec3 v, Vec3 n) {
        Basis(Direction direction) {
            this(direction.getAxis() == Direction.Axis.Y ? new Vec3(1, 0, 0)
                            : new Vec3(direction.getStepZ(), 0, -direction.getStepX()),
                    direction.getAxis() == Direction.Axis.Y ? new Vec3(0, 0, -direction.getStepY()) : new Vec3(0, 1, 0),
                    Vec3.atLowerCornerOf(direction.getNormal()));
        }
    }

    private static final Map<Direction, Basis> BASES = new EnumMap<>(Direction.class);
    private static final Map<String, Map<Direction, List<Rect>>> MASKS = new HashMap<>();

    static {
        for (Direction dir : Direction.values()) BASES.put(dir, new Basis(dir));
        var samples = new HashMap<String, Map<Direction, int[]>>();
        for (var tile : OrbitalEffectTopology.get().surfaces(OrbitalEffectTopology.Kind.COMPUTE_CLUSTER)) {
            if (tile.material().equals("matrix") || tile.material().equals("heat_sink")) continue;
            var rows = samples.computeIfAbsent(tile.material(), k -> new EnumMap<>(Direction.class))
                    .computeIfAbsent(tile.normal(), key -> new int[16]);
            var basis = BASES.get(tile.normal());
            rows[pixel(tile.position().dot(basis.v))] |= 1 << pixel(tile.position().dot(basis.u));
        }
        samples.forEach((name, faces) -> faces.forEach((direction, rows) -> MASKS
                .computeIfAbsent(name, key -> new EnumMap<>(Direction.class)).put(direction, rectangles(rows))));
    }

    private static int pixel(double world) {
        return (int) Math.floor((world - Math.rint(world) + .5) * 16);
    }

    private static List<Rect> rectangles(int[] rows) {
        var result = new ArrayList<Rect>();
        for (int y = 0; y < 16; y++) while (rows[y] != 0) {
            int x = Integer.numberOfTrailingZeros(rows[y]);
            int width = Integer.numberOfTrailingZeros(~(rows[y] >> x));
            int mask = ((1 << width) - 1) << x;
            int end = y;
            while (end < rows.length && (rows[end] & mask) == mask) rows[end++] &= ~mask;
            result.add(new Rect((x + width * .5) / 16 - .5, (y + end) / 32d - .5,
                    width / 32d, (end - y) / 32d));
        }
        return List.copyOf(result);
    }

    static void draw(Surface tile, int color, float strength) {
        var b = BASES.get(tile.normal());
        Vec3 p = tile.position();
        double u = p.dot(b.u), v = p.dot(b.v);
        double du = u - Math.rint(u), dv = v - Math.rint(v);
        Vec3 center = p.add(b.u.scale(-du)).add(b.v.scale(-dv));
        if (tile.material().equals("matrix")) {
            // A CTM edge exists only when this face's own exported pixel belongs to that arm.
            // The central 2×2 socket and edges belonging to other CTM variants stay untouched.
            if (Math.abs(du) >= 5 / 32d && Math.abs(dv) == 1 / 32d)
                OrbitalInstallationEffects.face(center.add(b.u.scale(Math.copySign(5 / 16d, du))), b.n,
                        3 / 16d, 1 / 16d, color, strength);
            else if (Math.abs(dv) >= 5 / 32d && Math.abs(du) == 1 / 32d)
                OrbitalInstallationEffects.face(center.add(b.v.scale(Math.copySign(5 / 16d, dv))), b.n,
                        1 / 16d, 3 / 16d, color, strength);
            else OrbitalInstallationEffects.face(p, b.n, 1 / 32d, 1 / 32d, color, strength);
            return;
        }
        // Non-CTM devices use the same topology-verified mask for every occurrence of a given face.
        for (var rect : MASKS.get(tile.material()).get(tile.normal())) {
            OrbitalInstallationEffects.face(center.add(b.u.scale(rect.u)).add(b.v.scale(rect.v)), b.n,
                    rect.halfWidth, rect.halfHeight, color, strength);
        }
    }
}
