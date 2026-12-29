package com.dishanhai.gt_shanhai.mixin;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.*;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class GtlCoreInputContractTest {
    private static final String MATCH = "org/gtlcore/gtlcore/api/recipe/RecipeRunner$InputMatch";
    private static final String GRID = "Lappeng/api/networking/IGrid;";
    private static final String MIXIN = "com/dishanhai/gt_shanhai/mixin/GtlCoreVirtualInputMatchMixin";

    private static ClassNode read(String name) throws IOException {
        try (InputStream in = GtlCoreInputContractTest.class.getClassLoader().getResourceAsStream(name + ".class")) {
            if (in == null) return null;
            ClassNode out = new ClassNode();
            new ClassReader(in).accept(out, ClassReader.SKIP_FRAMES | ClassReader.SKIP_DEBUG);
            return out;
        }
    }

    @Test void captureConstructorAlwaysProvidesOneGridWithoutAPrivateFieldContract() throws IOException {
        var capture = read("org/gtlcore/gtlcore/integration/ae2/graph/GtlPatternCatalog$Capture");
        assertNotNull(capture);
        var constructors = capture.methods.stream().filter(m -> m.name.equals("<init>")).toList();
        assertFalse(constructors.isEmpty());
        for (var ctor : constructors) {
            assertEquals(1L, java.util.Arrays.stream(Type.getArgumentTypes(ctor.desc))
                    .filter(t -> t.getDescriptor().equals(GRID)).count());
        }
        var mixin = read("com/dishanhai/gt_shanhai/mixin/GtlCoreGraphVirtualPresenceMixin");
        assertNotNull(mixin);
        assertFalse(mixin.fields.stream().anyMatch(f -> f.name.equals("grid")));
    }

    @Test void virtualPaymentHooksFollowValidationAndNeverConsumeAnythingThemselves() throws IOException {
        var c = read(MATCH);
        if (c == null && System.getProperty("gtsh.gtl40Mods") == null) { // Legacy Core only has the helper path.
            assertNotNull(read("org/gtlcore/gtlcore/api/recipe/RecipeRunnerHelper"));
            return;
        }
        assertNotNull(c, MATCH);
        var m = c.methods.stream().filter(x -> x.name.equals("consume")).findFirst().orElseThrow();
        List<String> order = new ArrayList<>();
        for (var i : m.instructions) {
            if (i instanceof FieldInsnNode f && f.name.equals("used") && f.getOpcode() == 180) order.add("used");
            if (i.getOpcode() == 165 || i.getOpcode() == 166) order.add("same-inputs");
            if (i instanceof MethodInsnNode k && k.name.equals("usesNativeIO")) order.add("route");
            if (i instanceof MethodInsnNode k && k.name.equals("handleRecipeInput")) order.add("native");
            if (i instanceof MethodInsnNode k && k.name.equals("run") && k.owner.equals(MATCH)) {
                assertEquals(org.objectweb.asm.Opcodes.ICONST_0, i.getPrevious().getOpcode());
                order.add("virtual");
            }
        }
        assertEquals(List.of("used", "same-inputs", "route", "native", "virtual"), order);
        var mixin = read(MIXIN);
        assertNotNull(mixin);
        for (var callback : mixin.methods) for (var i : callback.instructions) {
            if (i instanceof MethodInsnNode k)
                assertFalse(k.name.equals("consume") || k.name.equals("run") || k.name.equals("handleRecipeInput"),
                        "An observer must never run another physical payment");
        }
    }
}
