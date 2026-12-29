package com.dishanhai.gt_shanhai.client.gui.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout;
import com.mojang.logging.LogUtils;
import org.joml.Matrix4f;
import org.slf4j.Logger;

import java.io.IOException;

import static com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftLens.*;

/** Render-thread owner of the formed structure's optical geometry and materials. */
public final class HelioliftWorldArt implements AutoCloseable {
    private static final Logger LOGGER = LogUtils.getLogger();
    private final HelioliftObservatory.Resources resources;
    private final HelioliftObservatory optics = new HelioliftObservatory(true);
    private boolean failed, rejectedTarget;

    public HelioliftWorldArt() {
        this(HelioliftArt.RESOURCES);
    }

    HelioliftWorldArt(HelioliftObservatory.Resources resources) {
        this.resources = resources;
    }

    // HLR1's eastern truss finishes at +1.931344 stellar radii. Leave the controller face free.
    static float radius(HelioliftLayout layout) {
        return (layout.controller().getX() - .5f) / 1.931344f;
    }

    /** A bad resource disables this instance. A missing level attachment only rejects one frame. */
    public boolean requiresReload() {
        return failed;
    }

    /** Use the completed O-type shell and its eight emitters without a live installation. */
    public boolean drawMiniature(Matrix4f view, Matrix4f projection, float scale, float seconds) {
        if (failed || !view.isFinite() || !projection.isFinite() || !Float.isFinite(seconds)
                || !(scale > 0 && scale <= 1)) return false;
        var layout = HelioliftLayout.expanded();
        var frame = new HelioliftObservatory.Frame(View.OVERVIEW, Spectrum.O, seconds, true, false,
                (1 << layout.beams().size()) - 1, -1, -128);
        try {
            optics.drawMiniature(resources, frame, view, projection, radius(layout) * scale);
            return true;
        } catch (IOException | RuntimeException error) {
            return unavailable(error);
        }
    }

    /** Draw the completed O-type station into the loading pass's existing color and depth target. */
    public void drawLoading(HelioliftLayout layout, Matrix4f view, Matrix4f projection, float seconds,
                            boolean structure, boolean surface, boolean streams) throws IOException {
        int channels = streams ? (1 << layout.beams().size()) - 1 : 0;
        var frame = new HelioliftObservatory.Frame(View.OVERVIEW, Spectrum.O, seconds, true, false,
                channels, -1, -128);
        optics.drawDisplay(resources, frame, view, projection, radius(layout), structure, surface);
    }

    /** Resolve all world resources and the current target before invalidating the first terrain mesh. */
    public boolean prepare() {
        if (failed) return false;
        try {
            return optics.prepareWorld(resources);
        } catch (IOException | RuntimeException error) {
            return unavailable(error);
        }
    }

    private boolean unavailable(Exception error) {
        optics.close();
        failed = true;
        LOGGER.error("Heliolift world model unavailable until resource reload", error);
        return false;
    }

    /** Draw into the bound world FBO. The caller supplies the view translated to the star's
     * block centre, the unmodified level projection and the live HLL1 channel mask. */
    public boolean draw(HelioliftLayout layout, Matrix4f view, Matrix4f projection, float seconds, int clearMask) {
        return draw(layout, view, projection, seconds, clearMask, null);
    }

    /** The optional foreground draws into the same level target after all shaders and depth
     * attachments have been checked. Its depth then rejects covered star and truss fragments. */
    public boolean draw(HelioliftLayout layout, Matrix4f view, Matrix4f projection, float seconds, int clearMask,
                        Runnable foreground) {
        if (failed || !Float.isFinite(seconds) || !view.isFinite() || !projection.isFinite() ||
                Math.abs(view.determinant()) < 1e-8f || projection.determinant() == 0) return false;
        var spectrum = switch (layout.tier()) {
            case STANDARD -> Spectrum.G;
            case AB -> Spectrum.B;
            case O -> Spectrum.O;
        };
        var frame = new HelioliftObservatory.Frame(View.OVERVIEW, spectrum, seconds, true, false,
                HelioliftProjection.lights(layout.beams().size(), clearMask), -1, -128);
        try {
            boolean drawn = optics.drawWorld(resources, frame, view, projection, radius(layout), foreground);
            if (!drawn && !rejectedTarget)
                LOGGER.warn("Heliolift world model needs a complete colour and depth target, retrying next frame");
            rejectedTarget = !drawn;
            return drawn;
        } catch (IOException | RuntimeException error) {
            return unavailable(error);
        }
    }

    @Override public void close() {
        optics.close();
        failed = rejectedTarget = false;
    }
}
