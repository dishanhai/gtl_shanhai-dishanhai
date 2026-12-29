package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.testutil.MixinConfigs;
import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GTLCorePatternPreviewCompatibilityMixinTest {

    private static final Path SOURCE = Path.of("src", "main", "java", "com", "dishanhai",
            "gt_shanhai", "mixin", "GTLCorePatternPreviewCompatibilityMixin.java");

    @Test
    void skipsOnlyPreviewSearchesThatExceedSafeBounds() throws Exception {
        assertFalse(shouldSkip(fixedAisles(128)));
        // .mb 结构動輒 180~250 層，全部是固定層（線性匹配），不能因為層數多就被跳過
        assertFalse(shouldSkip(fixedAisles(186)));
        assertFalse(shouldSkip(fixedAisles(247)));

        assertFalse(shouldSkip(repeatableAisles(6, 1, 4)));
        assertTrue(shouldSkip(repeatableAisles(7, 1, 4)));
        assertTrue(shouldSkip(new int[][] { { 3, 2 } }));
        // 只有「可重複層」才需要受層數上限約束
        assertTrue(shouldSkip(repeatableAisles(129, 1, 2)));
        assertTrue(shouldSkip(repeatableAisles(200, 1, 2)));
    }

    @Test
    void fixedAislePreviewSearchIsNeverSkippedForMbStructures() throws Exception {
        for (int layers : new int[] { 9, 13, 15, 29, 31, 50, 73, 82, 186, 247 }) {
            assertFalse(shouldSkip(fixedAisles(layers)),
                    layers + " 層固定 .mb 結構的預覽不能被跳過，否則控制器不會成型且 JEI 清理時會 NPE");
        }
    }

    @Test
    void redirectsOnlyGtlCoreControllerPreviewFormationCheck() throws Exception {
        String source = Files.readString(SOURCE);
        String config = MixinConfigs.readAll();

        assertTrue(source.contains("org.gtlcore.gtlcore.api.gui.PatternPreviewWidget"));
        assertTrue(source.contains("@Redirect(method = \"loadControllerFormed\""));
        assertTrue(source.contains("BlockPattern;checkPatternAt(Lcom/gregtechceu/gtceu/api/pattern/MultiblockState;Z)Z"));
        assertTrue(source.contains("PatternPreviewSearchGuard.shouldSkip(pattern.aisleRepetitions)"));
        assertTrue(source.contains("return pattern.checkPatternAt(state, savePredicate);"));
        assertTrue(config.contains("GTLCorePatternPreviewCompatibilityMixin"));
    }

    @Test
    void helioliftCameraRedirectIsOptionalAndLimitedToTheFocusButton() throws Exception {
        var handler = GTLCorePatternPreviewCompatibilityMixin.class.getDeclaredMethod(
                "gtShanhai$focusControllerFacing", MultiblockControllerMachine.class);
        var redirect = handler.getAnnotation(Redirect.class);
        assertNotNull(redirect);
        assertArrayEquals(new String[] {"focusController()V"}, redirect.method());
        assertEquals(0, redirect.require());
        assertEquals(0, redirect.expect());
        assertFalse(redirect.remap());
        assertEquals("INVOKE", redirect.at().value());
        assertEquals(0, redirect.at().ordinal());
        assertEquals("Lcom/gregtechceu/gtceu/api/machine/multiblock/MultiblockControllerMachine;" +
                "getFrontFacing()Lnet/minecraft/core/Direction;", redirect.at().target());

        // Both supported GTLCore releases expose one facing read in this camera action.
        var widget = new ClassNode();
        try (var input = getClass().getResourceAsStream("/org/gtlcore/gtlcore/api/gui/PatternPreviewWidget.class")) {
            assertNotNull(input);
            new ClassReader(input).accept(widget, 0);
        }
        long matches = widget.methods.stream()
                .filter(method -> (method.name + method.desc).equals(redirect.method()[0]))
                .flatMap(method -> Arrays.stream(method.instructions.toArray()))
                .filter(MethodInsnNode.class::isInstance).map(MethodInsnNode.class::cast)
                .filter(call -> redirect.at().target().equals("L" + call.owner + ";" + call.name + call.desc))
                .count();
        assertEquals(1, matches);
        assertTrue(Files.readString(SOURCE).contains(
                "controller instanceof HelioliftControllerMachine ? Direction.EAST : controller.getFrontFacing()"));
    }

    private static boolean shouldSkip(int[][] aisleRepetitions) throws Exception {
        Class<?> guard = Class.forName("com.dishanhai.gt_shanhai.integration.gtlcore.PatternPreviewSearchGuard");
        Method method = guard.getDeclaredMethod("shouldSkip", int[][].class);
        method.setAccessible(true);
        return (boolean) method.invoke(null, (Object) aisleRepetitions);
    }

    private static int[][] fixedAisles(int count) {
        return repeatableAisles(count, 1, 1);
    }

    private static int[][] repeatableAisles(int count, int min, int max) {
        int[][] repetitions = new int[count][2];
        for (int i = 0; i < count; i++) {
            repetitions[i][0] = min;
            repetitions[i][1] = max;
        }
        return repetitions;
    }
}
