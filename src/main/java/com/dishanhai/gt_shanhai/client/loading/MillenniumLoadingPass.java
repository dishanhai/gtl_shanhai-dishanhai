package com.dishanhai.gt_shanhai.client.loading;

import com.dishanhai.gt_shanhai.client.loading.StarHarvesterPass.Program;
import com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumMesh;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumRing;
import org.joml.Matrix4f;

import java.io.IOException;
import java.nio.FloatBuffer;

import static com.dishanhai.gt_shanhai.client.loading.StarHarvesterSettings.Control.*;
import static com.dishanhai.gt_shanhai.client.loading.StarHarvesterSettings.Layer.*;
import static org.lwjgl.opengl.GL33C.*;

/** The loading session has no level or block atlas. It shares the world shaders and physical mesh. */
final class MillenniumLoadingPass implements AutoCloseable {
    static final String SHADERS = "shaders/loading/millennium_stars/";
    private static final String[] TILES = {"Tile0", "Tile1", "Tile2", "Tile3", "Tile4", "Tile5"};
    private final MillenniumLoadingMesh mesh = new MillenniumLoadingMesh();
    private final Matrix4f model = new Matrix4f(), projection = new Matrix4f(), transform = new Matrix4f();
    private Program body, belt, cabin;
    private int guiWidth, guiHeight;
    private float inset;

    float centerX() { return .5f + .5f * inset; }

    boolean layout(int width, int height) {
        if (width == guiWidth && height == guiHeight) return false;
        guiWidth = width;
        guiHeight = height;
        inset = ShanhaiLoadingLayout.artworkInset(width, height);
        return true;
    }

    void initialize(StarHarvesterPass.Source source) throws IOException {
        body = modelProgram(source, "millennium_stars");
        belt = modelProgram(source, "millennium_ring");
        cabin = new Program("millennium-dock", source.read("shaders/core/millennium_ring.vsh"),
                source.read(SHADERS + "dock.fsh"), "color", "Position", "UV0", "Color");
        mesh.allocate(source);
    }

    private static Program modelProgram(StarHarvesterPass.Source source, String name) throws IOException {
        String path = "shaders/core/" + name;
        // Loading links raw GLSL before Minecraft's shader preprocessor is available.
        String fragment = source.read(path + ".fsh");
        String include = "#moj_import <gt_shanhai:millennium_light.glsl>";
        if (fragment.contains(include)) fragment = fragment.replace(include, source.read("shaders/include/millennium_light.glsl"));
        return new Program("loading-" + name, source.read(path + ".vsh"), fragment,
                "fragColor", "Position", "UV0", "Color");
    }

    void render(StarHarvesterSettings cfg, StarHarvesterMotion motion, int width, int height, FloatBuffer scratch) {
        glDepthFunc(GL_LESS);
        if (cfg.layer(STRUCTURE) == 0 && cfg.layer(SURFACE) == 0) return;
        mesh.bind();
        double tick = 3027. + motion.seconds * 20 * cfg.ratio(RING_SPEED);
        int animation = (int) (motion.seconds * 20);
        camera(cfg, motion, width, height);
        if (cfg.layer(STRUCTURE) > 0) {
            belt.use();
            mesh.sprite(belt, "Frame", 2, animation);
            belt.f("Sweep", motion.phase() * 20f);
            matrix(belt, "ProjMat", projection, scratch);
            matrix(belt, "ModelViewMat", model, scratch);
            mesh.station();
            matrix(belt, "ModelViewMat", transform.set(model).rotate(MillenniumRing.orientation(tick)), scratch);
            mesh.rotor();
            cabin.use();
            matrix(cabin, "ProjMat", projection, scratch);
            matrix(cabin, "ModelViewMat", model, scratch);
            mesh.cabin(cabin, animation);
        }
        body.use();
        matrix(body, "ProjMat", projection, scratch);
        matrix(body, "ModelViewMat", model, scratch);
        for (int i = 0; i < MillenniumGeometry.LAYERS.size(); i++) {
            matrix(body, MillenniumMesh.TRANSFORMS.get(i), transform.rotation(
                    MillenniumGeometry.LAYERS.get(i).orientation(tick)), scratch);
        }
        matrix(body, "Cage", transform.rotation(MillenniumGeometry.cageOrientation(tick)), scratch);
        for (int i = 0; i < TILES.length; i++) mesh.sprite(body, TILES[i], i, animation);
        body.f("Phase", motion.phase());
        body.f("StarRadius", MillenniumGeometry.CORE_RADIUS);
        if (cfg.layer(STRUCTURE) > 0) {
            mesh.plates();
            if (cfg.layer(ENGINEERING) > 0) mesh.cage();
        }
        if (cfg.layer(SURFACE) > 0) {
            mesh.core();
            glDepthMask(false);
            glEnable(GL_BLEND);
            glBlendEquation(GL_FUNC_ADD);
            glBlendFuncSeparate(GL_ONE, GL_ONE, GL_ZERO, GL_ONE);
            mesh.halo();
            glDisable(GL_BLEND);
        }
    }

    private void camera(StarHarvesterSettings cfg, StarHarvesterMotion motion, int width, int height) {
        float yaw = -.11f + motion.x * .20f + .38f * motion.orbit * (float) Math.sin(motion.phase() * 2);
        float pitch = -.27f + motion.y * .16f + .26f * motion.orbit * (float) Math.sin(motion.phase() * 3);
        float distance = 435f + (cfg.value(DISTANCE) - 340) * .60f;
        float radius = MillenniumRing.RADIUS;
        float fit = .462f * Math.min(height, width * (1f - inset));
        float zoom = Math.min(1f, 340f / cfg.value(DISTANCE));
        float focal = fit * zoom * (float) Math.sqrt(distance * distance - radius * radius) / radius;
        projection.setPerspective(2f * (float) Math.atan(height * .5f / focal), width / (float) height, 45f, 900f);
        projection.m20(-inset);
        model.translation(0f, 0f, -distance).rotateX(pitch).rotateY(-yaw);
    }

    private static void matrix(Program program, String name, Matrix4f matrix, FloatBuffer scratch) {
        scratch.clear().limit(16);
        matrix.get(0, scratch);
        glUniformMatrix4fv(program.location(name), false, scratch);
    }

    @Override public void close() {
        if (body != null) body.close();
        if (belt != null) belt.close();
        if (cabin != null) cabin.close();
        mesh.close();
    }
}
