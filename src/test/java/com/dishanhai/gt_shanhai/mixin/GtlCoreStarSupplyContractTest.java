package com.dishanhai.gt_shanhai.mixin;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;

import java.util.ArrayList;
import java.util.List;

import static com.dishanhai.gt_shanhai.mixin.RecipeThreadTimingMixinCompatibilityTest.read;
import static org.junit.jupiter.api.Assertions.*;

class GtlCoreStarSupplyContractTest {
    private static final String MACHINE = "org/gtlcore/gtlcore/common/machine/VirtualIngredientSupplyMachine";
    private static final String HELPER = "org/gtlcore/gtlcore/common/machine/virtual/VirtualSupplyPatternHelper";
    private static final String FLAG = "gtlcoreVirtualSupply";

    @Test
    void onlyMarkedCoreTokensUseNativePayment() throws Exception {
        var check = AEProcessingPatternVirtualProviderMixin.class.getDeclaredMethod(
                "gtShanhai$isCoreSupplyBridge", CompoundTag.class, ResourceLocation.class);
        check.setAccessible(true);
        var token = ResourceLocation.tryParse("gtlcore:virtual_ingredient");
        var tag = new CompoundTag();
        assertEquals(false, check.invoke(null, null, token));
        assertEquals(false, check.invoke(null, tag, token));
        tag.putBoolean(FLAG, false);
        assertEquals(false, check.invoke(null, tag, token));
        tag.putBoolean(FLAG, true);
        assertEquals(true, check.invoke(null, tag, token));
        assertEquals(false, check.invoke(null, tag, null));
        assertEquals(false, check.invoke(null, tag, ResourceLocation.tryParse("gt_shanhai:virtual_item_provider")));
        assertEquals(false, check.invoke(null, tag, ResourceLocation.tryParse("minecraft:iron_ingot")));
    }

    @Test
    void coreTagsTheGeneratedPatternBeforeDecodeAndChecksPhysicalDelivery() throws Exception {
        var machine = read(MACHINE);
        boolean hasBridge = machine.methods.stream().anyMatch(m -> m.name.equals("countDeliveredInput"));
        var helper = getClass().getClassLoader().getResource(HELPER + ".class");
        if (!hasBridge) {
            assertNull(helper, "A new bridge implementation needs its payment contract checked");
            return;
        }
        var generation = read(HELPER).methods.stream().filter(m -> m.name.equals("getOrCreatePattern"))
                .findFirst().orElseThrow();
        var steps = new ArrayList<String>();
        for (var instruction : generation.instructions) {
            if (instruction instanceof MethodInsnNode call
                    && call.owner.equals("appeng/api/crafting/PatternDetailsHelper")) steps.add(call.name);
            if (instruction instanceof LdcInsnNode key && FLAG.equals(key.cst)) steps.add(FLAG);
        }
        assertEquals(List.of("encodeProcessingPattern", FLAG, "decodePattern"), steps);
        var push = machine.methods.stream().filter(m -> m.name.equals("pushPattern")).findFirst().orElseThrow();
        for (var instruction : push.instructions) {
            if (instruction instanceof MethodInsnNode call && call.owner.equals(MACHINE)
                    && call.name.equals("countDeliveredInput")) return;
        }
        fail("The supply bridge no longer verifies delivered inputs at dispatch");
    }
}
