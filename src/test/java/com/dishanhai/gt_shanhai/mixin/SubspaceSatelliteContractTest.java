package com.dishanhai.gt_shanhai.mixin;

// Author: dishanhai
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.Arrays;
import java.util.List;

import static com.dishanhai.gt_shanhai.mixin.RecipeThreadTimingMixinCompatibilityTest.*;
import static org.junit.jupiter.api.Assertions.*;

class SubspaceSatelliteContractTest {
    private static final String MODULE = "com/gtladd/gtladditions/common/machine/multiblock/controller/module/"
            + "SubspaceCorridorHubIndustrialArrayModuleBase";
    private static final String LOGIC = MODULE + "$Companion$SubspaceCorridorHubIndustrialArrayModuleBaseLogic";

    @Test void standaloneHooksArePairedAndConfinedToSubspaceSatelliteFactories() throws Exception {
        var mixin = read("com/dishanhai/gt_shanhai/mixin/SubspaceSatelliteLogicMixin");
        var annotations = annotations(mixin.visibleAnnotations, mixin.invisibleAnnotations);
        assertTrue(annotations.stream().anyMatch(a -> a.desc.endsWith("/Pseudo;")));
        var target = annotations.stream().filter(a -> a.desc.endsWith("/Mixin;")).findFirst().orElseThrow();
        assertEquals(List.of(LOGIC.replace('/', '.')), value(target, "targets"));
        var resource = getClass().getClassLoader().getResource(LOGIC + ".class");
        if (!System.getProperty("gtsh.gtl40Add", "").contains("SubSpace")) {
            assertNull(resource, "The old Light Hunter satellite logic must not be targeted");
            return;
        }

        var logic = read(LOGIC);
        assertEquals(logic.superName, mixin.superName);
        var gate = mixin.methods.stream().filter(m -> m.name.equals("gtShanhai$satelliteGate")).findFirst().orElseThrow();
        assertTrue((gate.access & Opcodes.ACC_STATIC) != 0, "The constructor hook runs before super()");
        var hook = annotation(gate, "ModifyArg");
        assertEquals(List.of("<init>"), value(hook, "method"));
        assertEquals(1, value(hook, "index"));
        assertEquals(1, value(hook, "require"));
        var at = (AnnotationNode) value(hook, "at");
        assertEquals("INVOKE", value(at, "value"));
        var constructor = logic.methods.stream().filter(m -> m.name.equals("<init>")).findFirst().orElseThrow();
        assertEquals(1, calls(constructor).stream().filter(c -> c.owner.equals(logic.superName)
                && ("L" + c.owner + ";" + c.name + c.desc).equals(value(at, "target"))).count());

        var parallel = logic.methods.stream().filter(m -> m.name.equals("calculateParallels")).findFirst().orElseThrow();
        var fallback = mixin.methods.stream().filter(m -> m.name.equals("gtShanhai$satelliteParallels")).findFirst().orElseThrow();
        var inject = annotation(fallback, "Inject");
        assertEquals(List.of(parallel.name), value(inject, "method"));
        assertEquals(true, value(inject, "cancellable"));
        assertEquals(1, value(inject, "require"));
        assertEquals("HEAD", value((AnnotationNode) ((List<?>) value(inject, "at")).getFirst(), "value"));
        assertTrue(calls(parallel).stream().anyMatch(c -> c.name.equals("unlockParadoxical")));
        for (var path : List.of(parallel, fallback)) {
            assertEquals(1, calls(path).stream().filter(c -> c.getOpcode() == Opcodes.INVOKESPECIAL
                    && c.owner.equals(logic.superName) && c.name.equals(parallel.name) && c.desc.equals(parallel.desc)).count());
        }
    }

    private static AnnotationNode annotation(MethodNode method, String name) {
        return annotations(method.visibleAnnotations, method.invisibleAnnotations).stream()
                .filter(a -> a.desc.endsWith("/" + name + ";")).findFirst().orElseThrow();
    }

    private static List<MethodInsnNode> calls(MethodNode method) {
        return Arrays.stream(method.instructions.toArray()).filter(MethodInsnNode.class::isInstance)
                .map(MethodInsnNode.class::cast).toList();
    }
}
