package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.gregtechceu.gtceu.client.renderer.machine.MachineRenderer;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/** Installed part roles are independent of the seven socket symbols in the blueprint. */
public final class MillenniumPortSkins {
    private static final Map<Character, MachineRenderer> MODELS = Map.of(
            'K', model("input_bus"), 'L', model("dynamo"), 'M', model("output_bus"),
            'N', model("fuel_hatch"), 'O', model("product_hatch"),
            'P', model("transmitter"), 'Q', model("reagent_hatch"), 'R', model("miner_hatch"));

    private MillenniumPortSkins() {}

    private static MachineRenderer model(String name) {
        return new MachineRenderer(new ResourceLocation(GTDishanhaiMod.MOD_ID, "block/millennium_" + name));
    }

    public static @Nullable MachineRenderer renderer(char role) {
        return MODELS.get(role);
    }
}
