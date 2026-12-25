package com.dishanhai.gt_shanhai.integration.jade.provider;

import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipPositionResolver.Rect;
import org.jetbrains.annotations.Nullable;

/** Font measurements in GUI units, independent of Jade's final viewport scale. */
final class MillenniumJadeLayout {
    static final int GAP = 10;
    static final int GUTTER = 20;

    private MillenniumJadeLayout() {}

    /** Both rectangles already include their own GUI scaling, frame and padding. */
    static Rect place(Rect desired, @Nullable Rect info, int width, int height) {
        int w = desired.width(), h = desired.height();
        int x = StellarJadeLayout.x(desired.x(), w, width);
        int y = StellarJadeLayout.y(desired.y(), w, h, width, height, x);
        Rect best = new Rect(x, y, w, h);
        if (info == null) return best;
        int gap = 6;
        var margin = new Rect(info.x() - gap, info.y() - gap, info.width() + 2 * gap, info.height() + 2 * gap);
        long overlap = best.intersection(margin);
        if (overlap == 0) return best;
        var crosshair = new Rect(width / 2 - 5, height / 2 - 5, 10, 10);
        // Preserve the closest clear anchor. If no side fits, minimize the remaining overlap.
        int distance = 0;
        for (int side = 0; side < 4; side++) {
            int left = StellarJadeLayout.x(switch (side) {
                case 0 -> margin.right();
                case 1 -> margin.x() - w;
                default -> x;
            }, w, width);
            int top = StellarJadeLayout.y(switch (side) {
                case 2 -> margin.bottom();
                case 3 -> margin.y() - h;
                default -> y;
            }, w, h, width, height, left);
            var candidate = new Rect(left, top, w, h);
            if (candidate.intersection(crosshair) > 0) continue;
            int delta = Math.abs(left - x) + Math.abs(top - y);
            long covered = candidate.intersection(margin);
            if (covered < overlap || covered == overlap && delta < distance) {
                best = candidate;
                overlap = covered;
                distance = delta;
            }
        }
        return best;
    }

    static String partName(String full, String series) {
        if (series.isBlank() || !full.startsWith(series)) return full;
        String tail = full.substring(series.length());
        if (!tail.startsWith("·") && !tail.startsWith(" ")) return full;
        String part = tail.strip().replaceFirst("^·", "").strip();
        return part.isEmpty() ? full : part;
    }

    // A missing split means the whole row goes below, never that a value is hidden.
    record Columns(int outputWidth, int computeOffset, int batchOffset) {
        boolean paired() { return computeOffset > 0; }
        boolean inlineBatch() { return batchOffset > 0; }
    }

    static Columns columns(int width, int power, int compute, int batch) {
        int required = power + GAP + compute;
        int batchWidth = Math.max(batch, width * 27 / 100);
        boolean inline = batch > 0 && required + GUTTER + batchWidth <= width;
        int output = inline ? width - GUTTER - batchWidth : width;
        int split = required <= output ? Math.clamp((output + GAP) / 2, power + GAP, output - compute) : 0;
        return new Columns(output, split, inline ? output + GUTTER : 0);
    }
}
