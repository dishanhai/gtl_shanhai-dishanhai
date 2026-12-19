package com.dishanhai.gt_shanhai.client.renderer.asteria;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.renderer.DeckContacts;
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

import java.io.IOException;

import static org.lwjgl.opengl.GL30.*;

/** The projected surface follows the fixed bridge. Player positions come from the local level, never a custom packet. */
final class AsteriaDeck {
    private static ShaderInstance field;
    private final AsteriaLayout layout;
    final AABB bounds;
    private final DeckContacts contacts = new DeckContacts();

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
            contacts.bind(field);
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
