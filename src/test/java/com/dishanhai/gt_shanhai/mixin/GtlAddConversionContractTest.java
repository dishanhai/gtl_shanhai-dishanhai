package com.dishanhai.gt_shanhai.mixin;

// Author: dishanhai
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.dishanhai.gt_shanhai.mixin.RecipeThreadTimingMixinCompatibilityTest.*;
import static org.junit.jupiter.api.Assertions.*;

/** Read the selected ADD artifact without bootstrapping Minecraft. */
class GtlAddConversionContractTest {
    private static final String MACHINE = "com/gtladd/gtladditions/common/machine/multiblock/controller/ConversationMachine";

    @Test void paidOutputsReportExactlyOneRealCellInsertionPerRow() throws Exception {
        var machine = read(MACHINE);
        var mixin = read("com/dishanhai/gt_shanhai/mixin/RecipeThreadConversationMachineMixin");
        var receipt = mixin.methods.stream().filter(m -> m.name.equals("shanhai$cellReceipt")).findFirst().orElseThrow();
        var hook = annotations(receipt.visibleAnnotations, receipt.invisibleAnnotations).stream()
                .filter(a -> a.desc.endsWith("/WrapOperation;")).findFirst().orElseThrow();
        assertEquals(List.of("flushPendingOutputs"), value(hook, "method"));
        assertEquals(0, value(hook, "require"));
        int records = 0;
        for (var insn : receipt.instructions) {
            if (insn instanceof MethodInsnNode call && call.owner.endsWith("/NativeRecipeThreadRuntime")
                    && call.name.equals("recordCellInsertion")) records++;
        }
        assertEquals(1, records);
        var at = (AnnotationNode) ((List<?>) value(hook, "at")).getFirst();
        var flush = machine.methods.stream().filter(m -> m.name.equals("flushPendingOutputs")).findFirst();
        if (machine.methods.stream().noneMatch(m -> m.name.equals("prepareConversionRecipe"))) {
            assertTrue(flush.isEmpty());
            return;
        }
        int inserts = 0;
        boolean modulate = false;
        var nativeFlush = flush.orElseThrow();
        for (var step : nativeFlush.instructions) {
            if (step instanceof FieldInsnNode f && f.name.equals("MODULATE")) modulate = true;
            if (step instanceof MethodInsnNode m && m.name.equals("insertCell")) {
                assertTrue(modulate);
                assertEquals("L" + m.owner + ";" + m.name + m.desc, value(at, "target"));
                int index = nativeFlush.instructions.indexOf(step);
                assertEquals(1, nativeFlush.localVariables.stream()
                        .filter(v -> v.desc.equals("Lorg/gtlcore/gtlcore/api/recipe/ingredient/LongIngredient;"))
                        .filter(v -> nativeFlush.instructions.indexOf(v.start) <= index
                                && index < nativeFlush.instructions.indexOf(v.end)).count(),
                        "A receipt must belong to one unambiguous output row");
                var next = step.getNext();
                // ASM keeps labels, line numbers and frames alongside executable instructions.
                while (next != null && next.getOpcode() < 0) next = next.getNext();
                assertNotNull(next);
                assertEquals(Opcodes.POP2, next.getOpcode());
                inserts++;
            }
        }
        assertEquals(1, inserts);
    }

    @Test void afterWorkingIsGuardedAtTheSingleNativeFinishCall() throws Exception {
        var logic = read(MACHINE + "$Companion$ConversationRecipeLogic");
        var finish = logic.methods.stream().filter(m -> m.name.equals("onRecipeFinish")).findFirst().orElseThrow();
        var mixin = read("com/dishanhai/gt_shanhai/mixin/RecipeThreadConversationLogicMixin");
        var guard = mixin.methods.stream().filter(m -> m.name.equals("shanhai$finishConversionOnce")).findFirst().orElseThrow();
        var hook = annotations(guard.visibleAnnotations, guard.invisibleAnnotations).stream()
                .filter(a -> a.desc.endsWith("/WrapWithCondition;")).findFirst().orElseThrow();
        assertEquals(List.of("onRecipeFinish"), value(hook, "method"));
        assertEquals(1, value(hook, "require"));
        assertEquals(1, value(hook, "allow"));
        Object point = value(hook, "at");
        var at = (AnnotationNode) (point instanceof List<?> list ? list.getFirst() : point);
        int calls = 0;
        for (var step : finish.instructions) {
            if (step instanceof MethodInsnNode m && m.name.equals("afterWorking")) {
                assertEquals("L" + m.owner + ";" + m.name + m.desc, value(at, "target"));
                calls++;
            }
        }
        assertEquals(1, calls);
    }

    @Test void conversionUsesTheLaneShareWhereTheNativeMachineDebitsInput() throws Exception {
        var machine = read(MACHINE);
        var mixin = read("com/dishanhai/gt_shanhai/mixin/RecipeThreadConversationMachineMixin");
        var callback = mixin.methods.stream().filter(m -> m.name.equals("shanhai$limitTransaction")).findFirst().orElseThrow();
        var hook = annotations(callback.visibleAnnotations, callback.invisibleAnnotations).stream()
                .filter(a -> a.desc.endsWith("/ModifyExpressionValue;")).findFirst().orElseThrow();
        var selectors = (List<?>) value(hook, "method");
        Object point = value(hook, "at");
        var at = (AnnotationNode) (point instanceof List<?> list ? list.getFirst() : point);
        assertEquals("FIELD", value(at, "value"));
        assertEquals(Opcodes.GETFIELD, value(at, "opcode"));
        assertEquals("L" + MACHINE + ";parallel:J", value(at, "target"));
        assertEquals(2, value(hook, "require"));

        boolean upfront = machine.methods.stream().anyMatch(m -> m.name.equals("prepareConversionRecipe"));
        String debit = upfront ? "prepareConversionRecipe" : "afterWorking";
        Map<String, Integer> reads = new HashMap<>();
        boolean limitedAtInsert = false;
        for (var method : machine.methods) {
            if (!selectors.contains(method.name)) continue;
            boolean bounded = false;
            for (var insn : method.instructions) {
                if (insn instanceof FieldInsnNode f && f.getOpcode() == Opcodes.GETFIELD && f.owner.equals(MACHINE)
                        && f.name.equals("parallel") && f.desc.equals("J")) {
                    reads.merge(method.name, 1, Integer::sum);
                }
                if (!method.name.equals(debit) || !(insn instanceof MethodInsnNode call)) continue;
                if (call.owner.equals("java/lang/Math") && call.name.equals("min") && call.desc.equals("(JJ)J")) {
                    bounded = reads.containsKey(debit);
                }
                if (call.owner.endsWith("/MEBlockConversationHatch") && call.name.equals("insertCell")) {
                    limitedAtInsert = bounded;
                }
            }
        }
        assertEquals(upfront ? Map.of(debit, 2) : Map.of("beforeWork", 2, debit, 1), reads);
        assertTrue(limitedAtInsert, "Missing per-lane cap before " + debit + " inserts into the cell");
    }
}
