package com.dishanhai.gt_shanhai.mixin;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;

import java.util.ArrayList;
import java.util.List;

import static com.dishanhai.gt_shanhai.mixin.RecipeThreadTimingMixinCompatibilityTest.*;
import static org.junit.jupiter.api.Assertions.*;

/** Follow the actual push lambda on the selected Core classpath, including the Star edition. */
class GtlCoreStarGraphContractTest {
    private static final String ADAPTER = "org/gtlcore/gtlcore/integration/ae2/graph/GtlExecutionAdapter";
    private static final String PROVIDER = "Lappeng/api/networking/crafting/ICraftingProvider;pushPattern"
            + "(Lappeng/api/crafting/IPatternDetails;[Lappeng/api/stacks/KeyCounter;)Z";

    @Test
    void orderHookWrapsTheSingleProviderCallReachedFromPush() throws Exception {
        var mixin = read("com/dishanhai/gt_shanhai/mixin/GtlCoreGraphStellarOrderMixin");
        var target = annotations(mixin.visibleAnnotations, mixin.invisibleAnnotations).stream()
                .filter(a -> a.desc.endsWith("/Mixin;")).findFirst().orElseThrow();
        assertEquals(List.of(ADAPTER.replace('/', '.')), value(target, "targets"));
        var hook = mixin.methods.stream()
                .flatMap(m -> annotations(m.visibleAnnotations, m.invisibleAnnotations).stream())
                .filter(a -> a.desc.endsWith("/WrapOperation;")).findFirst().orElseThrow();
        assertEquals(1, value(hook, "require"));
        assertEquals(1, value(hook, "allow"));
        var at = (AnnotationNode) ((List<?>) value(hook, "at")).getFirst();
        assertEquals("INVOKE", value(at, "value"));
        assertEquals(PROVIDER, value(at, "target"));

        var adapter = read(ADAPTER);
        var handlers = new ArrayList<String>();
        var dispatches = new ArrayList<String>();
        for (var method : adapter.methods) {
            for (var insn : method.instructions) {
                if (method.name.equals("push") && insn instanceof InvokeDynamicInsnNode indy) {
                    for (var arg : indy.bsmArgs) {
                        if (arg instanceof Handle handle && handle.getOwner().equals(ADAPTER)) {
                            handlers.add(handle.getName() + handle.getDesc());
                        }
                    }
                }
                if (insn instanceof MethodInsnNode call && call.getOpcode() == Opcodes.INVOKEINTERFACE
                        && PROVIDER.equals("L" + call.owner + ";" + call.name + call.desc)) {
                    dispatches.add(method.name + method.desc);
                }
            }
        }
        assertEquals(1, dispatches.size(), dispatches.toString());
        assertTrue(handlers.contains(dispatches.getFirst()), handlers.toString());
        var selectors = (List<?>) value(hook, "method");
        assertTrue(selectors.contains(dispatches.getFirst()), () -> dispatches + " not covered by " + selectors);
    }
}
