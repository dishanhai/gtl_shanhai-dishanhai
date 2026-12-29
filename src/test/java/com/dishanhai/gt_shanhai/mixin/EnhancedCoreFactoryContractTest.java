package com.dishanhai.gt_shanhai.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.*;

import java.util.ArrayList;
import java.util.List;
import java.util.jar.JarFile;

import static org.junit.jupiter.api.Assertions.*;

/** Reads the supplied EnhancedCore directly, without adding the optional mod to the test classpath. */
class EnhancedCoreFactoryContractTest {
    private static final String COMMON = "com/gtl/enhancedcore/common/";
    private static final String PATTERN = "com/gregtechceu/gtceu/api/pattern/";
    private static final String PREDICATE = "L" + PATTERN + "TraceabilityPredicate;";
    private static final String CASING = "gtlcore:multi_functional_casing";

    @Test void fixedCasingIsOutsideTheLegacyBufferHook() throws Exception {
        var handler = EnhancedCoreIntegratedFactoryStructureMixin.class.getDeclaredMethod(
                "gtShanhai$patternBufferPredicate", String.class, Operation.class);
        var hook = handler.getAnnotation(WrapOperation.class);
        assertNotNull(hook);
        assertArrayEquals(new String[]{"create"}, hook.method());
        assertEquals(0, hook.require());
        assertEquals(1, hook.at().length);
        assertEquals(1, hook.slice().length);
        var at = hook.at()[0];
        var stop = hook.slice()[0].to();
        assertEquals("INVOKE", at.value());
        assertEquals("L" + COMMON + "registration/MachineRegistrationSupport;requiredBlock(Ljava/lang/String;)" + PREDICATE,
                at.target());
        assertEquals("INVOKE", stop.value());
        assertEquals("L" + PATTERN + "FactoryBlockPattern;where(C" + PREDICATE + ")L" + PATTERN + "FactoryBlockPattern;",
                stop.target());
        assertEquals(0, stop.ordinal());

        try (var jar = new JarFile(System.getProperty("gtsh.enhancedCoreJar"))) {
            var version = jar.getManifest().getMainAttributes().getValue("Implementation-Version");
            assertTrue(List.of("6.9.5", "7.5.2").contains(version), version);
            var factory = new ClassNode();
            try (var in = jar.getInputStream(jar.getJarEntry(COMMON + "structure/IntegratedFactoryStructure.class"))) {
                new ClassReader(in).accept(factory, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            }
            var create = factory.methods.stream().filter(m -> m.name.equals("create")).findFirst().orElseThrow();
            var matches = new ArrayList<String>();
            boolean beforeWhere = true;
            int sharedPort = -1;
            var slots = new ArrayList<Character>();
            for (var insn : create.instructions) {
                if (!(insn instanceof MethodInsnNode call)) continue;
                if (beforeWhere && at.target().equals(signature(call))) {
                    matches.add((String) assertInstanceOf(LdcInsnNode.class, call.getPrevious()).cst);
                }
                if (!stop.target().equals(signature(call))) continue;
                beforeWhere = false;
                if (call.getPrevious() instanceof VarInsnNode port && port.getPrevious() instanceof IntInsnNode key
                        && (key.operand == 'X' || key.operand == 'Q')) {
                    if (sharedPort == -1) sharedPort = port.var;
                    assertEquals(sharedPort, port.var);
                    slots.add((char) key.operand);
                } else if (call.getPrevious() instanceof MethodInsnNode block && at.target().equals(signature(block))
                        && block.getPrevious() instanceof LdcInsnNode id && CASING.equals(id.cst)) {
                    assertEquals((int) 'A', assertInstanceOf(IntInsnNode.class, id.getPrevious()).operand);
                    slots.add('A');
                }
            }
            assertEquals(List.of('X', 'Q', 'A'), slots);
            assertEquals(version.equals("6.9.5") ? List.of(CASING) : List.of(), matches);
        }
    }

    @Test void unrelatedBlocksUseTheOriginalOperation() throws Exception {
        var handler = EnhancedCoreIntegratedFactoryStructureMixin.class.getDeclaredMethod(
                "gtShanhai$patternBufferPredicate", String.class, Operation.class);
        handler.setAccessible(true);
        var calls = new ArrayList<Object>();
        Operation<?> original = args -> { calls.addAll(List.of(args)); return null; };
        assertNull(handler.invoke(null, "other:panel", original));
        assertEquals(List.of("other:panel"), calls);
    }

    private static String signature(MethodInsnNode call) {
        return "L" + call.owner + ";" + call.name + call.desc;
    }
}
