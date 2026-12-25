package com.dishanhai.gt_shanhai.client.renderer.asteria;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import java.io.IOException;

import static java.lang.Math.*;
import static org.lwjgl.opengl.GL11.*;

/** One depth-tested batch for the eight cutters, grains, capture funnels and paired induction channels. */
final class AsteriaFlux {
    private static final int COMPUTATION = 0x39eaff;
    // Same render-thread ownership as the tessellator. Both vertex strides divide this capacity.
    private static final ByteBuffer STAGING = ByteBuffer.allocateDirect(1536 * 4 * 24).order(ByteOrder.nativeOrder());
    private static final Vector3f[] PATH = new Vector3f[73];
    private static final float[] INTENSITY = new float[PATH.length];
    private static final float[] CIRCLE = new float[80];
    private static final double[] TRACK_X = new double[4 * 57], TRACK_Z = new double[4 * 57];
    static {
        for (int i = 0; i < PATH.length; i++) PATH[i] = new Vector3f();
        for (int i = 0; i < CIRCLE.length; i++) CIRCLE[i] = (float) sin(i * PI / 32);
        for (int side = 0; side < 2; side++) for (int branch = 0; branch < 2; branch++) {
            int sign = side == 0 ? -1 : 1;
            for (int k = 0; k <= 56; k++) {
                double az = toRadians(15 + sign*(24 + (branch == 0 ? -24 : 22.4)*(k / 56f)));
                int index = (side * 2 + branch) * 57 + k;
                TRACK_X[index] = sin(az);
                TRACK_Z[index] = cos(az);
            }
        }
    }
    private static ShaderInstance glow;
    private final BufferBuilder buffer;
    private final Matrix4f pose;
    private final AsteriaBeams scene;
    private final AsteriaCycle.Frame frame;
    private final float t;
    private final boolean orthographic;
    // One scratch path for the longest (72 segment) stream, reused across all lanes.
    private final Vector3f[] path = PATH;
    private final float[] intensity = INTENSITY;

    static void register(RegisterShadersEvent event) {
        glow = null;
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation(GTDishanhaiMod.MOD_ID, "asteria_flux"),
                    DefaultVertexFormat.POSITION_COLOR_TEX), loaded -> glow = loaded);
        } catch (IOException | RuntimeException error) {
            GTDishanhaiMod.LOGGER.warn("ASTERIA flux shader unavailable, using narrow beams", error);
        }
    }

    private AsteriaFlux(BufferBuilder buffer, Matrix4f pose, Matrix4f projection, AsteriaBeams scene) {
        this.buffer = buffer;
        this.pose = pose;
        orthographic = projection.m33() == 1;
        this.scene = scene;
        frame = scene.frame;
        t = frame.reduced() ? 0 : (frame.clock() + Math.min(1.2f, frame.drain()) * 24) * .05f;
    }

    static void draw(AsteriaBody body, AsteriaBeams scene, Matrix4f pose, Matrix4f projection,
                     boolean cutters, boolean transfer) {
        var shader = glow != null ? glow : GameRenderer.getPositionColorShader();
        if (shader == null || scene.frame.power() <= 0 && scene.frame.gate() <= 0 && scene.frame.reception() <= 0) return;
        var builder = Tesselator.getInstance().getBuilder();
        builder.begin(VertexFormat.Mode.QUADS, glow != null ? DefaultVertexFormat.POSITION_COLOR_TEX
                : DefaultVertexFormat.POSITION_COLOR);
        STAGING.clear();
        try {
            var fx = new AsteriaFlux(builder, pose, projection, scene);
            if (cutters) fx.cutters();
            if (transfer && scene.frame.gate() > 0) {
                fx.transfer(body, 0);
                fx.transfer(body, 1);
            } else if (transfer && scene.frame.reception() > 0) {
                // Even a one-tick payment reaches the retracted lenses. Never restart the mineral stream.
                for (var mouth : scene.intakes) fx.focus(mouth, 7.1f, 16, -1);
            }
            if (STAGING.position() != 0) fx.flushVertices();
            var data = builder.endOrDiscardIfEmpty();
            if (data == null) return;
            shader.safeGetUniform("ModelViewMat").set(new Matrix4f());
            shader.safeGetUniform("ProjMat").set(projection);
            if (glow == null) shader.safeGetUniform("ColorModulator").set(1f, 1f, 1f, 1f);
            else shader.safeGetUniform("FluxTime").set(scene.frame.reduced() ? -1f : fx.t);
            shader.apply();
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.enableBlend();
            RenderSystem.blendFuncSeparate(GL_SRC_ALPHA, GL_ONE, GL_ZERO, GL_ONE);
            BufferUploader.draw(data);
        } finally {
            if (builder.building()) {
                var unused = builder.endOrDiscardIfEmpty();
                if (unused != null) unused.release();
            }
            shader.clear();
            VertexBuffer.unbind();
        }
    }

    private void cutters() {
        for (var beam : scene.beams) {
            if (beam == null || beam.hit() == null) continue;
            var start = pose.transformPosition(beam.source(), path[0]);
            var end = pose.transformPosition(beam.hit().point(), path[1]);
            float q = beam.weight();
            intensity[0] = intensity[1] = .93f*q;
            ribbon(1, 1.92f + 1.32f * frame.parallel(), 0x9556ff, false);
            flare(start, 4.7f + 1.6f * frame.parallel(), 0xad65ff, .83f*q);
            flare(end, 3.1f + 1.4f * frame.parallel(), 0xff862c, .74f*q);
            if (!frame.reduced()) ejecta(beam);
        }
    }

    // Ejecta follow the cutter axis in model space. Moving the camera must not
    // rotate the sparks around the hit or change their direction of fall.
    private void ejecta(AsteriaBeams.Beam beam) {
        var hit = beam.hit().point();
        var axis = new Vector3f(beam.source()).sub(hit).normalize();
        // Active sockets are above/below the mineral field, never parallel to X.
        var side = new Vector3f(axis).cross(1, 0, 0).normalize();
        var up = new Vector3f(axis).cross(side);
        for (int k = 0; k < 8; k++) {
            float age = (t*1.5f + k*.618f) % 1;
            float reach = age*(1-.38f*age);
            var p = path[2].set(hit).fma((4 + k%3)*reach, axis)
                    .fma(4*reach*(float) cos(k*2.4), side).fma(4*reach*(float) sin(k*2.4), up);
            p.y -= age*age*2;
            float gain = AsteriaCycle.smooth(0,.09f,age)*(1-AsteriaCycle.smooth(.36f,1,age));
            flare(pose.transformPosition(p), .68f-.36f*age, k%3 == 0 ? 0xffdc92 : 0xff893a, gain*beam.weight());
        }
    }

    private void transfer(AsteriaBody body, int side) {
        int sign = side == 0 ? -1 : 1;
        var mouth = scene.intakes[side];
        focus(mouth, 5.1f, 17 + 12 * frame.gate(), 1);
        focus(mouth, 7.1f, 16 + 6 * frame.gate(), -1);
        var hit = scene.aim(body, mouth, side);
        var from = hit != null ? hit.point() : new Vector3f();
        var start = new Vector3f(from).add(11*sign, 10, 23);
        var control = new Vector3f(mouth).add(0, 13, 0);
        int mineral = hit == null ? 0 : hit.material();
        int color = mineral == 28 ? 0xac7af9 : mineral == 1 ? 0xd4ddef : 0xffbc69;
        // Flow crosses both moving focus planes, then sinks to the fixed throat.
        for (int lane = 0; lane < 3; lane++) {
            for (int i = 0; i <= 72; i++) {
                float u = i / 72f;
                float gain = frame.flow(.62f*u);
                float h = min(1, u*1.25f), a = 1-h;
                var p = path[i].set(from).mul(a*a*a).fma(3*a*a*h, start)
                        .fma(3*a*h*h, control).fma(h*h*h, mouth);
                if (u > .8f) p.y -= (u-.8f)*97;
                double phase = lane*2.094 + u*14 - t*4.4;
                float spread = .96f*(float) sin(u*PI);
                p.add(spread*(float) cos(phase), spread*(float) sin(phase), .5f*spread*(float) sin(phase));
                pose.transformPosition(p);
                intensity[i] = gain * AsteriaCycle.smooth(.025f, .23f, u) * (lane == 0 ? .63f : .43f);
            }
            ribbon(72, 1.56f + .8f * frame.parallel(), lane == 0 ? 0xc69dff : 0x8d55ff, false);
        }
        if (hit != null) for (int k = 0; k < 9; k++) {
            float u = ((t*.92f + k*.618f) % 1) * .3f, a = 1-u;
            var p = new Vector3f(from).mul(a*a*a).fma(3*a*a*u, start)
                    .fma(3*a*u*u, control).fma(u*u*u, mouth);
            p.add((float) sin(k*2.7)*u*6, (float) cos(k*3.6)*u*5, 0);
            flare(eye(p), 1.14f*(1-u*3.2f), color, .87f*frame.flow(.496f*u));
        }
        var throat = new Vector3f(mouth);
        throat.y = 9.6f;
        var feed = eye(throat);
        flare(feed, 4.7f, 0xb36dff, .65f*frame.flow(.62f));
        for (int branch = 0; branch < 2; branch++) for (int lane = 0; lane < 2; lane++) {
            // Reuse one of the two winding tracks for incoming CWU. Reverse its vertex order so
            // the shader's packet phase travels towards the intake, against the outgoing ore.
            boolean inbound = lane == 1 && frame.reception() > 0;
            int throatIndex = inbound ? 57 : 0;
            path[throatIndex].set(feed);
            intensity[throatIndex] = .18f * (inbound ? frame.reception() : frame.flow(.62f));
            for (int k = 0; k <= 56; k++) {
                float v = k / 56f;
                int track = (side * 2 + branch) * 57 + k;
                double phase = v*9.4 - t*3.9 + lane*PI + branch;
                double r = 119 + 1.45*cos(phase);
                int index = inbound ? 56 - k : k + 1;
                pose.transformPosition(scene.equator.transformPosition(path[index].set((float) (r*TRACK_X[track]),
                        9.92f + 2.1f*(float) sin(phase), (float) (r*TRACK_Z[track]))));
                float gain = inbound ? .48f + .88f * frame.reception()
                        : frame.flow(.62f+.38f*v) * (.84f+.16f*(float) sin(v*24-t*14));
                // The four feeds share a short throat before they separate.
                intensity[index] = gain * (.18f + .53f*AsteriaCycle.smooth(0, .13f, v));
            }
            ribbon(57, 2.2f, inbound ? COMPUTATION : lane == 0 ? 0xb984ff : 0x8847ff, false);
        }
    }

    private void focus(Vector3f mouth, float radius, float height, int direction) {
        boolean inbound = direction < 0 && frame.reception() > 0;
        float gain = inbound ? .6f + frame.reception() : frame.gate();
        for (int i = 0; i < 64; i++) {
            double angle = i * PI / 32;
            pose.transformPosition(path[i].set(mouth.x + radius * CIRCLE[i + 16], height,
                    mouth.z + radius * CIRCLE[i]));
            double wave = .5 + .5*cos(4*angle - direction*t*3.2);
            float crest = (float) ((wave * wave) * (wave * wave));
            intensity[i] = gain*(.35f + .29f*crest);
        }
        ribbon(64, inbound ? 1.48f : .94f, inbound ? COMPUTATION : 0xae77ff, true);
    }

    private Vector3f eye(Vector3f p) { return pose.transformPosition(p, new Vector3f()); }

    private void flare(Vector3f p, float r, int color, float gain) {
        if (gain <= .003f || r <= .001f) return;
        if (glow != null) {
            // The second UV range identifies a circular sprite in the same batch as the ribbons.
            vertex(p,-r,-r,color,gain,-1,2);
            vertex(p,-r, r,color,gain,-1,4);
            vertex(p, r, r,color,gain, 1,4);
            vertex(p, r,-r,color,gain, 1,2);
            return;
        }
        r *= .6f;
        for (int i = 0; i < 12; i++) {
            double a = i*PI/6, b = (i+1)*PI/6;
            vertex(p,0,0,color,gain);
            vertex(p,(float) cos(a)*r,(float) sin(a)*r,color,0);
            vertex(p,(float) cos(b)*r,(float) sin(b)*r,color,0);
            vertex(p,0,0,color,gain);
        }
    }

    private void ribbon(int segments, float r, int rgb, boolean closed) {
        if (glow == null) r *= .095f;
        if (closed) {
            path[segments].set(path[0]);
            intensity[segments] = intensity[0];
        }
        // A projected tangent at each sample gives both quads exactly the same edge.
        // Computing a separate normal per segment left dark wedges at bends.
        float lastX = 0, lastY = 0;
        for (int i = 0; i <= segments; i++) {
            var a = path[i > 0 ? i-1 : closed ? segments-1 : 0];
            var b = path[i < segments ? i+1 : closed ? 1 : segments];
            float dx = orthographic ? a.y-b.y : b.y*a.z - a.y*b.z;
            float dy = orthographic ? b.x-a.x : a.x*b.z - b.x*a.z;
            float scale = r / max(.0001f, (float) sqrt(dx*dx + dy*dy));
            dx *= scale;
            dy *= scale;
            if (i > 0 && max(intensity[i-1], intensity[i]) > .003f) {
                float u = (i-1f)/segments, v = (float) i/segments;
                vertex(path[i-1], lastX, lastY, rgb, intensity[i-1], 1, u);
                vertex(path[i-1], -lastX, -lastY, rgb, intensity[i-1], -1, u);
                vertex(path[i], -dx, -dy, rgb, intensity[i], -1, v);
                vertex(path[i], dx, dy, rgb, intensity[i], 1, v);
            }
            lastX = dx;
            lastY = dy;
        }
    }

    private void vertex(Vector3f p, float x, float y, int rgb, float alpha) {
        vertex(p,x,y,rgb,alpha,0,0);
    }

    private void vertex(Vector3f p, float x, float y, int rgb, float alpha, float u, float v) {
        if (!STAGING.hasRemaining()) flushVertices();
        putVertex(STAGING, p.x+x, p.y+y, p.z, rgb, alpha, u, v, glow != null);
    }

    // Forge's POSITION_COLOR and POSITION_COLOR_TEX store native floats and RGBA bytes.
    static void putVertex(ByteBuffer dst, float x, float y, float z, int rgb, float alpha,
                          float u, float v, boolean textured) {
        dst.putFloat(x).putFloat(y).putFloat(z);
        dst.put((byte) (rgb >> 16)).put((byte) (rgb >> 8)).put((byte) rgb).put((byte) min(255, (int) (alpha*255)));
        if (textured) dst.putFloat(u).putFloat(v);
    }

    private void flushVertices() {
        buffer.putBulkData(STAGING.flip());
        STAGING.clear();
    }
}
