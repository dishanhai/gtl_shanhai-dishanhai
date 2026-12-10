package com.dishanhai.gt_shanhai.common.machine.chaos;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;

enum OrbitalLayout {
    LEGACY("orbital", "chaos_orbital", "orbital-anchors.tsv", 86),
    RIFT("orbital_rift", "chaos_orbital_rift", "orbital-rift-anchors.tsv", 62),
    SEALED("orbital_rift_sealed", "chaos_orbital_rift_sealed", "orbital-rift-anchors.tsv", 62);

    final String preset;
    final ResourceLocation resource;
    final String anchors;
    final int anchorCount;

    OrbitalLayout(String preset, String resource, String anchors, int anchorCount) {
        this.preset = preset;
        this.resource = new ResourceLocation("gt_shanhai", resource);
        this.anchors = anchors;
        this.anchorCount = anchorCount;
    }

    static OrbitalLayout find(String name) {
        if (LEGACY.preset.equals(name)) return LEGACY;
        if (RIFT.preset.equals(name)) return RIFT;
        if (SEALED.preset.equals(name)) return SEALED;
        return null;
    }

    boolean rift() { return this != LEGACY; }
    OrbitalTopology topology() { return OrbitalTopology.blueprint(this); }
    BlockPos controller() { return topology().anchors.get("controller").offset(); }
    BlockPos origin(BlockPos at) { return at.subtract(controller()); }
}