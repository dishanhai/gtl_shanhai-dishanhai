package com.dishanhai.gt_shanhai.client.gui.heliolift;

import static org.lwjgl.opengl.GL32C.*;

/** Hit-test only the actual glowing core, using its original depth buffer and shader. */
final class HelioliftBeamPicker implements AutoCloseable {
    private final int[] scissor = new int[4];
    private int query;
    private boolean pending, visible;
    private int candidate = -1, last = -1;
    private int x, y, radius, lastX, lastY;
    private int width, height;
    private float yaw, pitch, zoom;

    /** A projected segment only nominates a ribbon. It does not establish visibility. */
    static int nearest(HelioliftLens lens, int count, int mask, int width, int height, int x, int y, int radius) {
        int found = -1;
        double best = radius * (double) radius;
        for (int i = 0; i < count; i++) {
            if ((mask & (1 << i)) == 0) continue;
            int outlet = HelioliftProjection.outlet(count, i);
            var a = HelioliftProjection.axis(lens, outlet, 1.061, 0);
            var b = HelioliftProjection.axis(lens, outlet, 1.061, 1);
            double dx = (b.x - a.x) * width, dy = (b.y - a.y) * height;
            double px = x + .5 - a.x * width, py = y + .5 - a.y * height;
            double t = Math.clamp((px * dx + py * dy) / Math.max(.001, dx * dx + dy * dy), 0, 1);
            px -= t * dx;
            py -= t * dy;
            double distance = px * px + py * py;
            if (distance < best) {
                found = i;
                best = distance;
            }
        }
        return found;
    }

    void clear() {
        candidate = last = -1;
        visible = false;
    }

    /** Poll the last rendered frame. No glFinish, readback or blocking query on the input path. */
    int hover(HelioliftLens lens, HelioliftDesk desk, HelioliftCamera camera, int count, int mask, int mx, int my) {
        int w = desk.getSplit() - desk.getViewportX(), h = desk.getDock() - desk.getHead();
        if (width != w || height != h || zoom != camera.getZoom() || pitch != camera.getPitch() ||
                Math.abs(yaw - camera.getYaw()) > .006f) clear();
        width = w;
        height = h;
        zoom = camera.getZoom();
        pitch = camera.getPitch();
        yaw = camera.getYaw();
        x = mx - desk.getViewportX();
        y = my - desk.getHead();
        radius = desk.u(3);
        int channel = nearest(lens, count, mask, w, h, x, y, radius + Math.round(.01f * h * zoom));
        candidate = HelioliftProjection.outlet(count, channel);
        if (last != candidate || Math.abs(lastX - x) > 1 || Math.abs(lastY - y) > 1) {
            visible = false;
            last = -1;
        }
        if (pending && glGetQueryObjecti(query, GL_QUERY_RESULT_AVAILABLE) != GL_FALSE) {
            visible = last >= 0 && glGetQueryObjectui(query, GL_QUERY_RESULT) != 0;
            pending = false;
        }
        return visible ? channel : -1;
    }

    /** Called inside the observatory state scope. Do not nest another mod's occlusion query. */
    void test(HelioliftAssembly mesh, HelioliftFramebuffer targets, int program) {
        int outlet = candidate;
        candidate = -1;
        if (outlet < 0 || pending || glGetQueryi(GL_SAMPLES_PASSED, GL_CURRENT_QUERY) != 0) return;
        if (query == 0) query = glGenQueries();
        glGetIntegerv(GL_SCISSOR_BOX, scissor);
        targets.probe(x, y, radius, width, height);
        glUseProgram(program);
        glEnable(GL_SCISSOR_TEST);
        glEnable(GL_DEPTH_TEST);
        glDepthMask(false);
        glColorMask(false, false, false, false);
        glBeginQuery(GL_SAMPLES_PASSED, query);
        try {
            mesh.drawCore(outlet);
        } finally {
            glEndQuery(GL_SAMPLES_PASSED);
            glColorMask(true, true, true, true);
            glDisable(GL_DEPTH_TEST);
            glDisable(GL_SCISSOR_TEST);
            glScissor(scissor[0], scissor[1], scissor[2], scissor[3]);
        }
        last = outlet;
        lastX = x;
        lastY = y;
        pending = true;
    }

    @Override public void close() {
        clear();
        pending = false;
        if (query != 0) glDeleteQueries(query);
        query = 0;
    }
}
