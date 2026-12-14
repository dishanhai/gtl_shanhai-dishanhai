package com.dishanhai.gt_shanhai.mixin;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Check the GT render call site without constructing a Minecraft client or registering machines. */
class MillenniumPortSkinMixinTest {
    private static final String MIXIN = "MillenniumPortSkinMixin";

    @Test
    void registeredOnlyForTheClient() throws IOException {
        var config = JsonParser.parseString(Files.readString(
                Path.of("src/main/resources/gt_shanhai.gtceu.mixin.json"))).getAsJsonObject();
        assertTrue(config.getAsJsonArray("mixins").asList().stream().noneMatch(e -> MIXIN.equals(e.getAsString())));
        assertEquals(1, config.getAsJsonArray("client").asList().stream().filter(e -> MIXIN.equals(e.getAsString())).count());
    }

    @Test
    void replacesOnlyTheWorldBodyBeforeGtRendersCovers() throws IOException {
        var gt = read("com/gregtechceu/gtceu/client/renderer/machine/MachineRenderer");
        var world = gt.methods.stream().filter(m -> m.name.equals("renderModel")).findFirst().orElseThrow();
        var mixin = read("com/dishanhai/gt_shanhai/mixin/" + MIXIN);
        var handler = mixin.methods.stream().filter(m -> m.name.endsWith("$renderOriginalPort")).findFirst().orElseThrow();
        var wrapper = handler.visibleAnnotations.stream()
                .filter(a -> a.desc.endsWith("/WrapWithCondition;")).findFirst().orElseThrow();
        assertEquals(List.of(world.name), value(wrapper, "method"));
        var at = (AnnotationNode) ((List<?>) value(wrapper, "at")).getFirst();

        boolean seenBody = false, seenCover = false;
        for (var instruction : world.instructions) {
            if (!(instruction instanceof MethodInsnNode call)) continue;
            if (call.name.equals("renderMachine") && call.owner.equals(gt.name)) {
                assertFalse(seenBody);
                assertEquals("L" + gt.name + ";" + call.name + call.desc, value(at, "target"));
                assertEquals("(L" + gt.name + ";" + call.desc.substring(1, call.desc.length() - 1) + "Z", handler.desc);
                seenBody = true;
            }
            if (call.name.equals("renderCovers")) {
                assertTrue(seenBody);
                seenCover = true;
            }
        }
        assertTrue(seenCover);
    }

    private static Object value(AnnotationNode annotation, String key) {
        return annotation.values.get(annotation.values.indexOf(key) + 1);
    }

    private static ClassNode read(String path) throws IOException {
        try (var in = MillenniumPortSkinMixinTest.class.getResourceAsStream("/" + path + ".class")) {
            assertNotNull(in, path);
            var node = new ClassNode();
            new ClassReader(in).accept(node, 0);
            return node;
        }
    }
}
