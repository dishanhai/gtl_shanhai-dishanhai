// Author: dishanhai
package com.dishanhai.gt_shanhai.mixin;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static com.dishanhai.gt_shanhai.mixin.RecipeThreadTimingMixinCompatibilityTest.*;
import static org.junit.jupiter.api.Assertions.*;

/** Inspect the actual meshing paths without loading an optional rendering engine into the test JVM. */
class HelioliftMaskCompatibilityTest {
    private static final String MC = "net/minecraft/client/renderer/";
    private static final String SODIUM = "me/jellysquid/mods/sodium/client/";
    private static final String STATE = "Lnet/minecraft/world/level/block/state/BlockState;";

    private static ClassNode target(String suffix, String module) throws Exception {
        String name = "Heliolift" + suffix + "Mixin";
        String config = "/gt_shanhai." + module + ".mixin.json";
        try (var stream = HelioliftMaskCompatibilityTest.class.getResourceAsStream(config)) {
            assertNotNull(stream, config);
            var json = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            assertTrue(json.getAsJsonArray("client").asList().stream().anyMatch(e -> name.equals(e.getAsString())));
            assertFalse(json.getAsJsonArray("mixins").asList().stream().anyMatch(e -> name.equals(e.getAsString())));
            var mixin = read(json.get("package").getAsString().replace('.', '/') + "/" + name);
            var declaration = annotations(mixin.visibleAnnotations, mixin.invisibleAnnotations).stream()
                    .filter(a -> a.desc.endsWith("/Mixin;")).findFirst().orElseThrow();
            var target = value(declaration, "value") instanceof List<?> types
                    ? ((Type) types.getFirst()).getInternalName()
                    : ((List<?>) value(declaration, "targets")).getFirst().toString().replace('.', '/');
            var owner = read(target);
            for (var method : mixin.methods) {
                for (var hook : annotations(method.visibleAnnotations, method.invisibleAnnotations)) {
                    if (!(value(hook, "method") instanceof List<?> selectors)) continue;
                    assertTrue(owner.methods.stream().anyMatch(m -> selectors.contains(m.name + m.desc)
                            || selectors.contains(m.name)), () -> target + " " + selectors);
                }
            }
            return owner;
        }
    }

    private static void calls(String caller, ClassNode target, String method, String descriptor) throws Exception {
        for (var function : read(caller).methods) {
            for (var insn : function.instructions) {
                if (insn instanceof MethodInsnNode call && target.name.equals(call.owner)
                        && method.equals(call.name) && descriptor.equals(call.desc)) return;
            }
        }
        fail(caller + " does not call " + target.name + "." + method + descriptor);
    }

    @Test
    void forgeMeshingAndWorldOnlyOverlaysUseTheseTargets() throws Exception {
        var region = target("ChunkRegion", "minecraft");
        calls(MC + "chunk/ChunkRenderDispatcher$RenderChunk$RebuildTask", region, "getBlockState",
                "(Lnet/minecraft/core/BlockPos;)" + STATE);
        calls(MC + "LevelRenderer", target("BlockEntity", "minecraft"), "render",
                "(Lnet/minecraft/world/level/block/entity/BlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;" +
                        "Lnet/minecraft/client/renderer/MultiBufferSource;)V");
        var cracks = target("BreakingTexture", "minecraft");
        String forge = cracks.methods.stream().filter(m -> m.name.equals("renderBreakingTexture")
                && m.desc.endsWith("Lnet/minecraftforge/client/model/data/ModelData;)V")).findFirst().orElseThrow().desc;
        calls(MC + "LevelRenderer", cracks, "renderBreakingTexture", forge);
    }

    @Test
    void vanillaRechecksTheActualVisibilityAndCompileBoundaries() throws Exception {
        var renderer = target("VanillaFrustum", "minecraft");
        calls(MC + "LevelRenderer", renderer, "applyFrustum", "(L" + MC + "culling/Frustum;)V");
        assertEquals(MC + "chunk/ChunkRenderDispatcher$RenderChunk", target("VanillaSection", "minecraft").name);
    }

    @Test
    void pendingRendererResetSkipsBothSectionSchedulingAndMaskReplacement() throws Exception {
        // A formation packet can arrive before a replacement terrain manager is ready.
        // The old station still has to be removed. Its mesh must not be requeued.
        String base = "com/dishanhai/gt_shanhai/client/renderer/heliolift/Heliolift";
        for (var step : List.of(List.of("BlockMask", "refresh", "setSectionDirty"),
                List.of("Renderer", "update", "set"))) {
            var code = read(base + step.get(0)).methods.stream().filter(m -> m.name.equals(step.get(1)))
                    .findFirst().orElseThrow().instructions;
            JumpInsnNode suspended = null;
            int protectedCall = -1;
            for (var insn : code) {
                if (!(insn instanceof MethodInsnNode call)) continue;
                if (call.name.equals("terrainSuspended") && call.owner.equals(base + "MaskTransition"))
                    suspended = assertInstanceOf(JumpInsnNode.class, call.getNext());
                if (call.name.equals(step.get(2)) &&
                        (call.owner.equals(MC + "LevelRenderer") || call.owner.equals(base + "BlockMask")))
                    protectedCall = code.indexOf(call);
            }
            assertNotNull(suspended);
            assertTrue(code.indexOf(suspended) < protectedCall);
            if (suspended.getOpcode() == Opcodes.IFNE) {
                assertTrue(code.indexOf(suspended.label) > protectedCall);
            } else {
                assertEquals(Opcodes.IFEQ, suspended.getOpcode());
                var next = suspended.getNext();
                while (next.getOpcode() < 0) next = next.getNext();
                assertEquals(Opcodes.RETURN, next.getOpcode());
            }
        }
    }

    @Test
    void embeddiumUsesTheCapturedWorldSliceForTheActualMesh() throws Exception {
        var slice = target("EmbeddiumSlice", "optional");
        assertTrue(slice.fields.stream().anyMatch(f -> f.name.equals("world")
                && f.desc.equals("Lnet/minecraft/client/multiplayer/ClientLevel;")));
        calls(SODIUM + "render/chunk/compile/pipeline/BlockRenderCache", slice, "copyData",
                "(L" + SODIUM + "world/cloned/ChunkRenderContext;)V");
        calls(SODIUM + "render/chunk/compile/tasks/ChunkBuilderMeshingTask", slice, "getBlockState", "(III)" + STATE);
    }
}
