package com.dishanhai.gt_shanhai.client.renderer.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout;
import net.minecraft.core.BlockPos;

import javax.annotation.Nullable;
import java.util.function.Predicate;

/** The bit number is the permanent channel number, even while another port is obstructed. */
public final class HelioliftOptics {
    static final int BEAM = 0, CONTACT = 1, GRID = 2, NODE = 3, RAIL = 4, RED = 5, PORT = 6, CORONA = 7,
            REFLECTION = 8;

    private HelioliftOptics() {}

    // Derive the limb from the installed honeycomb, including odd half-block radii.
    static int diameter(HelioliftLayout layout) {
        double radius = 0;
        int count = 0;
        for (int i = 0; i < layout.size(); i++) {
            if (role(layout.material(i)) != GRID) continue;
            int x = layout.x(i), y = layout.y(i), z = layout.z(i);
            radius += Math.sqrt(x * x + y * y + z * z);
            count++;
        }
        return count == 0 ? 0 : (int) Math.round(2 * radius / count);
    }

    static int role(String material) {
        return switch (material) {
            case "amber", "ice", "violet" -> GRID;
            case "node" -> NODE;
            case "circuit" -> RAIL;
            case "red" -> RED;
            case "port" -> PORT;
            default -> -1;
        };
    }

    static int channels(HelioliftLayout layout, Predicate<BlockPos> lens, Predicate<BlockPos> clear) {
        int mask = 0;
        for (int i = 0; i < layout.beams().size(); i++) {
            if (firstIssue(layout.beams().get(i), lens, clear) == null) mask |= 1 << i;
        }
        return mask;
    }

    /** Same test and fault order for the optical mesh, inspection screen and Jade. */
    @Nullable
    public static BlockPos firstIssue(HelioliftLayout.Beam beam, Predicate<BlockPos> lens, Predicate<BlockPos> clear) {
        if (!lens.test(beam.source())) return beam.source();
        if (!lens.test(beam.sink())) return beam.sink();
        for (var cell : beam.path()) {
            if (!clear.test(cell)) return cell;
        }
        return null;
    }

    /** ClientLevel includes rain and thunder in its 0.2 (night) to 1.0 (clear noon) sky factor. */
    static float daylight(boolean normalSky, float sky) {
        return normalSky ? Math.clamp((sky - .2f) * 1.25f, 0f, 1f) : 0f;
    }

    static float phase(long tick, float partialTick, boolean reduced) {
        return reduced ? 0 : (Math.floorMod(tick, 360) + partialTick) * ((float) Math.TAU / 360);
    }
}
