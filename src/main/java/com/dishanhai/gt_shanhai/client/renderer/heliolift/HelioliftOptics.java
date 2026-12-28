package com.dishanhai.gt_shanhai.client.renderer.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout;
import net.minecraft.core.BlockPos;

import javax.annotation.Nullable;
import java.util.function.Predicate;

/** Client survey of the physical source, receiver and beam path. */
public final class HelioliftOptics {
    private HelioliftOptics() {}

    @Nullable
    public static BlockPos firstIssue(HelioliftLayout.Beam beam, Predicate<BlockPos> lens, Predicate<BlockPos> clear) {
        if (!lens.test(beam.source())) return beam.source();
        if (!lens.test(beam.sink())) return beam.sink();
        for (var cell : beam.path()) {
            if (!clear.test(cell)) return cell;
        }
        return null;
    }
}
