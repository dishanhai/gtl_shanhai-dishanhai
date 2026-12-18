package com.dishanhai.gt_shanhai.client.renderer.asteria;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.common.machine.asteria.AsteriaLayout;
import com.dishanhai.gt_shanhai.common.machine.asteria.AsteriaPlatform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

import static org.lwjgl.opengl.GL30.*;

/** The projected surface follows the fixed bridge. Player positions come from the local level, never a custom packet. */
final class AsteriaDeck {
    private static ShaderInstance field;
    private final AsteriaLayout layout;
    final AABB bounds;
    private final Contacts contacts = new Contacts();

    AsteriaDeck(AsteriaLayout layout) {
        this.layout = layout;
        bounds = AsteriaPlatform.bounds(layout);
    }

    static void register(RegisterShadersEvent event) {
        field = null;
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation(GTDishanhaiMod.MOD_ID, "asteria_deck"), DefaultVertexFormat.POSITION),
                    shader -> field = shader);
        } catch (IOException | RuntimeException e) {
            GTDishanhaiMod.LOGGER.warn("ASTERIA field shader unavailable, using plain deck", e);
        }
    }

    static final class Contacts {
        private record Step(float x, float z, double time, float strength) {}
        private final Map<Integer, Step> previous = new HashMap<>();
        private final ArrayDeque<Step> waves = new ArrayDeque<>();
        private final Matrix4f feet = new Matrix4f(), pulses = new Matrix4f();
        private double now = -1;
        private int count;
        private boolean reduced;

        void begin(double time, boolean reduced) {
            if (time < now || time - now > 32 || reduced) {
                previous.clear();
                waves.clear();
            }
            this.reduced = reduced;
            now = time;
            count = 0;
            feet.zero();
            pulses.zero();
        }

        void touch(int id, float x, float z) {
            if (count >= 4) return;
            feet.setColumn(count++, new Vector4f(x, z, 1, 0));
            if (reduced) return;
            Step old = previous.get(id);
            if (old == null || Math.hypot(x - old.x, z - old.z) >= .61 && now - old.time >= 3) {
                var step = new Step(x, z, now, old == null ? 1 : .42f);
                pulse(step);
                previous.put(id, step);
            }
        }

        private void pulse(Step step) {
            if (waves.size() == 4) waves.removeFirst();
            waves.addLast(step);
        }

        void finish(java.util.Set<Integer> grounded) {
            previous.entrySet().removeIf(entry -> {
                if (grounded.contains(entry.getKey())) return false;
                var last = entry.getValue();
                pulse(new Step(last.x, last.z, now, .54f));
                return true;
            });
            while (!waves.isEmpty() && now - waves.getFirst().time >= 31.4) waves.removeFirst();
            int column = 0;
            for (var wave : waves) {
                float age = (float) ((now - wave.time) / 20.);
                float fade = (float) Math.pow(Math.max(0, 1-age/1.57f), 1.35);
                pulses.setColumn(column++, new Vector4f(wave.x, wave.z, .24f+age*(wave.strength == 1 ? 2.94f : 1.93f),
                        wave.strength * fade));
            }
        }

        int waveCount() { return waves.size(); }
        int footCount() { return count; }
    }

    private final java.util.Set<Integer> grounded = new java.util.HashSet<>();

    void draw(ClientLevel level, Matrix4f pose, Matrix4f projection, float partial, boolean reduced, int vao) {
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL_LEQUAL);
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        if (field == null || vao == 0) {
            plain(pose, projection);
            return;
        }
        double time = level.getGameTime() + (double) partial;
        contacts.begin(time, reduced);
        grounded.clear();
        var front = layout.front();
        var center = bounds.getCenter();
        for (var player : level.players()) {
            if (!AsteriaPlatform.touches(layout, player)) continue;
            double x = Mth.lerp(partial, player.xOld, player.getX()) - center.x;
            double z = Mth.lerp(partial, player.zOld, player.getZ()) - center.z;
            contacts.touch(player.getId(), (float) (x * front.getStepZ() - z * front.getStepX()),
                    (float) (x * front.getStepX() + z * front.getStepZ()));
            grounded.add(player.getId());
        }
        contacts.finish(grounded);
        try {
            field.safeGetUniform("ModelViewMat").set(pose);
            field.safeGetUniform("ProjMat").set(projection);
            field.safeGetUniform("Seconds").set(reduced ? 0f : (float) ((time % 160) / 20.));
            field.safeGetUniform("Feet").set(contacts.feet);
            field.safeGetUniform("Waves").set(contacts.pulses);
            field.apply();
            glBindVertexArray(vao);
            // The other three edges abut opaque bridge faces. Coplanar skirts would fight their depth.
            glDrawArrays(GL_TRIANGLES, 0, 12);
        } finally {
            field.clear();
            VertexBuffer.unbind();
        }
    }

    // A resource reload or a shader pack must not turn a solid surface invisible.
    private static void plain(Matrix4f pose, Matrix4f projection) {
        var shader = GameRenderer.getPositionColorShader();
        if (shader == null) return;
        var b = Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < 4; i++) {
            b.vertex(pose, i == 0 || i == 3 ? -4.5f : 4.5f, -13.5f, i < 2 ? 142.5f : 150.5f)
                    .color(152, 131, 226, 160).endVertex();
        }
        var data = b.end();
        try {
            shader.safeGetUniform("ModelViewMat").set(new Matrix4f());
            shader.safeGetUniform("ProjMat").set(projection);
            shader.safeGetUniform("ColorModulator").set(1f, 1f, 1f, 1f);
            shader.apply();
            BufferUploader.draw(data);
        } finally {
            shader.clear();
            VertexBuffer.unbind();
        }
    }
}
