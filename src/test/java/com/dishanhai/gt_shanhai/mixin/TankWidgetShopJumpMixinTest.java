package com.dishanhai.gt_shanhai.mixin;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.*;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;

import static org.junit.jupiter.api.Assertions.*;

/** Read classes without bootstrapping Minecraft. LDLib 1.0.33.b no longer stores the list in a local. */
class TankWidgetShopJumpMixinTest {
    @Test
    void usesTheTooltipArgumentOfTheActualHoverCall() throws IOException {
        var calls = new ArrayList<String>();
        read("com/lowdragmc/lowdraglib/gui/widget/TankWidget", new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] exceptions) {
                if (!name.equals("drawInForeground")) return null;
                return new MethodVisitor(api) {
                    @Override
                    public void visitMethodInsn(int opcode, String owner, String method, String descriptor, boolean itf) {
                        if (method.equals("setHoverTooltip")) {
                            assertEquals("Ljava/util/List;", Type.getArgumentTypes(descriptor)[0].getDescriptor());
                            calls.add("L" + owner + ";" + method + descriptor);
                        }
                    }
                };
            }
        });
        assertEquals(1, calls.size());

        var target = new HashMap<String, Object>();
        read("com/dishanhai/gt_shanhai/mixin/TankWidgetShopJumpMixin", new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] exceptions) {
                if (!name.equals("gtShanhai$offerFluidShop")) return null;
                assertEquals("(Ljava/util/List;)Ljava/util/List;", desc);
                return new MethodVisitor(api) {
                    @Override
                    public AnnotationVisitor visitAnnotation(String annotation, boolean visible) {
                        if (!annotation.equals("Lorg/spongepowered/asm/mixin/injection/ModifyArg;")) return null;
                        return new AnnotationVisitor(api) {
                            @Override public AnnotationVisitor visitAnnotation(String key, String type) { return this; }
                            @Override public AnnotationVisitor visitArray(String key) { return this; }
                            @Override public void visit(String key, Object value) {
                                target.put(key == null ? "method" : key, value);
                            }
                        };
                    }
                };
            }
        });
        assertEquals("drawInForeground", target.get("method"));
        assertEquals("INVOKE", target.get("value"));
        assertEquals(calls.get(0), target.get("target"));
        assertEquals(0, target.get("index"));
        assertEquals(false, target.get("remap"));
    }

    private static void read(String name, ClassVisitor visitor) throws IOException {
        try (var stream = TankWidgetShopJumpMixinTest.class.getResourceAsStream("/" + name + ".class")) {
            assertNotNull(stream, name);
            new ClassReader(stream).accept(visitor, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
    }
}
