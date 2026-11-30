package com.dishanhai.gt_shanhai.common.machine.primordial;

import com.dishanhai.gt_shanhai.api.structure.GTStructure;
import com.dishanhai.gt_shanhai.api.structure.GTStructureResources;
import com.gregtechceu.gtceu.api.pattern.FactoryBlockPattern;
import com.gregtechceu.gtceu.api.pattern.util.RelativeDirection;
import net.minecraft.resources.ResourceLocation;

import static com.dishanhai.gt_shanhai.GTDishanhaiMod.MOD_ID;

/** Shares immutable layouts. Each machine binds its predicates to a fresh builder. */
public final class PrimordialStructureTemplates {
    private PrimordialStructureTemplates() {}

    public static FactoryBlockPattern hostPattern() {
        return appendAisles(Layouts.HOST, FactoryBlockPattern.start(
                RelativeDirection.LEFT, RelativeDirection.DOWN, RelativeDirection.BACK));
    }

    public static FactoryBlockPattern modulePattern() {
        return appendAisles(Layouts.MODULE, FactoryBlockPattern.start());
    }

    private static FactoryBlockPattern appendAisles(GTStructure layout, FactoryBlockPattern builder) {
        for (int aisle = 0; aisle < layout.depth(); aisle++) {
            builder.aisle(layout.aisle(aisle));
        }
        return builder;
    }

    private static final class Layouts {
        private static final GTStructure HOST = GTStructureResources.load(
                new ResourceLocation(MOD_ID, "primordial_omega_engine"));
        private static final GTStructure MODULE = GTStructureResources.load(
                new ResourceLocation(MOD_ID, "primordial_omega_engine_module"));
    }
}
