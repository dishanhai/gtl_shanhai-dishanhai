package com.dishanhai.gt_shanhai.common.machine.chaos;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;

enum OrbitalLayout {
    LEGACY("orbital", "chaos_orbital", "orbital-anchors.tsv", 86),
    RIFT("orbital_rift", "chaos_orbital_rift", "orbital-rift-anchors.tsv", 62),
    SEALED("orbital_rift_sealed", "chaos_orbital_rift_sealed", "orbital-rift-anchors.tsv", 62);

    static final OrbitalLayout DEFAULT = SEALED;
    static final String LEGACY_BUILD = "orbital_legacy";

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

    // "orbital" remains the persisted ID of the old structure, but is the default build command.
    static OrbitalLayout forBuild(String request, OrbitalLayout existing) {
        if (LEGACY.preset.equals(request)) return existing == null ? DEFAULT : existing;
        if (LEGACY_BUILD.equals(request)) return LEGACY;
        return find(request);
    }

    static OrbitalLayout recognizeUnregistered(BlockPos controller,
                                               java.util.function.BiPredicate<BlockPos, String> hasPart) {
        // Positive legacy evidence only. Missing roof blocks never downgrade a sealed site.
        return hasPart.test(controller.west(), "chaos_logic")
                && hasPart.test(controller.east(), "chaos_logic")
                && hasPart.test(controller.south(), "chaos_data_bus") ? LEGACY : DEFAULT;
    }

    OrbitalOrientation orientation(Direction front) { return rift() ? OrbitalOrientation.from(front) : OrbitalOrientation.NORTH; }
    boolean rift() { return this != LEGACY; }
    OrbitalTopology topology() { return OrbitalTopology.blueprint(this); }
    BlockPos controller() { return topology().anchors.get("controller").offset(); }
    BlockPos origin(BlockPos at) { return origin(at, OrbitalOrientation.NORTH); }
    BlockPos origin(BlockPos at, OrbitalOrientation orientation) { return at.subtract(orientation.rotate(controller())); }
}