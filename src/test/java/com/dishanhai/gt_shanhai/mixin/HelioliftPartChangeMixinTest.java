package com.dishanhai.gt_shanhai.mixin;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.TypeInsnNode;

import java.util.List;

import static com.dishanhai.gt_shanhai.mixin.RecipeThreadTimingMixinCompatibilityTest.*;
import static org.junit.jupiter.api.Assertions.*;

/** Ensure the Heliolift branch runs before GTL can discard a new bus as an ordinary update. */
class HelioliftPartChangeMixinTest {
    @Test void cancellableHeadHookGuardsTheRealGtlUpdateEntry() throws Exception {
        var mixin = read("com/dishanhai/gt_shanhai/mixin/StarLifterPatternChangeMixin");
        var callback = mixin.methods.stream().filter(m -> m.name.equals("shanhai$checkStarLifterCell"))
                .findFirst().orElseThrow();
        var hook = annotations(callback.visibleAnnotations, callback.invisibleAnnotations).stream()
                .filter(a -> a.desc.endsWith("/Inject;")).findFirst().orElseThrow();
        assertEquals(List.of("onBlockStateChanged"), value(hook, "method"));
        assertEquals(true, value(hook, "cancellable"));
        var at = (AnnotationNode) ((List<?>) value(hook, "at")).getFirst();
        assertEquals("HEAD", value(at, "value"));
        String descriptor = "(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)V";
        for (var owner : List.of("com/gregtechceu/gtceu/api/pattern/MultiblockState",
                "org/gtlcore/gtlcore/mixin/gtm/api/machine/MultiblockStateMixin")) {
            assertTrue(read(owner).methods.stream().anyMatch(m ->
                    m.name.equals("onBlockStateChanged") && m.desc.equals(descriptor)), owner);
        }

        boolean heliolift = false, handled = false, cancelled = false;
        for (var insn : callback.instructions) {
            if (insn instanceof TypeInsnNode test && test.getOpcode() == Opcodes.INSTANCEOF
                    && test.desc.endsWith("/heliolift/HelioliftControllerMachine")) heliolift = true;
            if (insn instanceof MethodInsnNode call) {
                if (call.owner.endsWith("/heliolift/HelioliftPartChange") && call.name.equals("handle")) {
                    assertTrue(heliolift);
                    handled = true;
                }
                if (handled && call.owner.endsWith("/CallbackInfo") && call.name.equals("cancel")) cancelled = true;
            }
        }
        assertTrue(cancelled);
    }
}
