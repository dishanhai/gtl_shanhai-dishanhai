package com.dishanhai.gt_shanhai.client.loading;

import com.dishanhai.gt_shanhai.client.renderer.heliolift.HelioliftRenderer;
import com.dishanhai.gt_shanhai.client.renderer.machine.StellarFoundryRenderer;
import com.dishanhai.gt_shanhai.client.renderer.starfall.StarfallSpearRenderer;
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallSpearLayout;
import org.joml.Matrix4f;

import static com.dishanhai.gt_shanhai.client.loading.StarHarvesterSettings.Control.DISTANCE;
import static com.dishanhai.gt_shanhai.client.loading.StarHarvesterSettings.Control.RING_SPEED;
import static com.dishanhai.gt_shanhai.client.loading.StarHarvesterSettings.Layer.STRUCTURE;
import static com.dishanhai.gt_shanhai.client.loading.StarHarvesterSettings.Layer.SURFACE;
import static com.dishanhai.gt_shanhai.client.loading.StarHarvesterSettings.Layer.TRANSPORT;

/** Camera and demonstration clock for the loading versions of the three stellar installations. */
final class StellarLoadingPass implements AutoCloseable {
    private final WorldLoadingScene.Model model;
    private final StarfallSpearRenderer.Loading spear;
    private final HelioliftRenderer.Loading heliolift;
    private final StellarFoundryRenderer.Loading foundry;

    StellarLoadingPass(WorldLoadingScene.Model model) {
        this.model = model;
        spear = model == WorldLoadingScene.Model.STARFALL_SPEAR ? new StarfallSpearRenderer.Loading() : null;
        heliolift = model == WorldLoadingScene.Model.HELIOLIFT ? new HelioliftRenderer.Loading() : null;
        foundry = model == WorldLoadingScene.Model.STELLAR_FOUNDRY ? new StellarFoundryRenderer.Loading() : null;
    }

    void camera(StarHarvesterSettings cfg, StarHarvesterMotion motion, int width, int height, float inset,
                Matrix4f view, Matrix4f projection) {
        float yaw, pitch, radius, pivotX = 0, pivotY = 0, aspect = 1, insetY = 0;
        switch (model) {
            case STARFALL_SPEAR -> {
                yaw = .28f;
                pitch = .16f;
                radius = StarfallSpearLayout.WIDTH / (2 * StarfallSpearLayout.SCALE);
                pivotX = (StarfallSpearLayout.CONTROL_X - (StarfallSpearLayout.WIDTH - 1) * .5f)
                        / StarfallSpearLayout.SCALE;
                aspect = 1.55f;
            }
            case HELIOLIFT -> {
                yaw = .64f;
                pitch = .31f;
                radius = heliolift.radius();
            }
            case STELLAR_FOUNDRY -> {
                yaw = .45f;
                pitch = .22f;
                radius = foundry.radius();
                pivotY = .12f * radius;
                // Leave room around the broad corona for the upper and lower meteor captions.
                aspect = .65f;
                insetY = .04f;
            }
            default -> throw new IllegalStateException("No stellar loading camera for " + model);
        }
        float phase = motion.phase();
        yaw += .22f * motion.x + .24f * motion.orbit * (float) Math.sin(2 * phase);
        pitch += .16f * motion.y + .19f * motion.orbit * (float) Math.sin(3 * phase);
        float zoom = Math.max(1, cfg.value(DISTANCE) / 340f);
        float fit = .45f * Math.min(aspect * height, width * (1 - inset)) / zoom;
        float distance = 3.8f * radius;
        float focal = fit * (float) Math.sqrt(distance * distance - radius * radius) / radius;
        projection.setPerspective(2 * (float) Math.atan(.5f * height / focal), width / (float) height,
                .1f * radius, distance + 3 * radius).m20(-inset).m21(insetY);
        view.identity().translate(0, 0, -distance).rotateX(pitch).rotateY(yaw).translate(pivotX, pivotY, 0);
    }

    void render(StarHarvesterSettings cfg, StarHarvesterMotion motion, Matrix4f view, Matrix4f projection,
                boolean reduced) {
        boolean structure = cfg.layer(STRUCTURE) > 0, star = cfg.layer(SURFACE) > 0;
        if (!structure && !star) return;
        boolean transport = structure && star && cfg.layer(TRANSPORT) > 0;
        double seconds = reduced ? 0 : motion.seconds * cfg.ratio(RING_SPEED);
        switch (model) {
            case STARFALL_SPEAR -> spear.draw(view, projection, 40 + seconds * 20,
                    reduced, structure, star, transport);
            case HELIOLIFT -> heliolift.draw(view, projection, (float) (seconds % 3600), structure, star, transport);
            // In the world one full material phase spans 24000 ticks. Use a 16-second showcase cycle.
            case STELLAR_FOUNDRY -> foundry.draw(view, projection, (float) ((seconds % 16) * 1500), structure, star);
            default -> throw new IllegalStateException("No stellar loading renderer for " + model);
        }
    }

    @Override public void close() {
        if (spear != null) spear.close();
        if (heliolift != null) heliolift.close();
        if (foundry != null) foundry.close();
    }
}
