package com.dishanhai.gt_shanhai.client.gui.starlifter;

import net.minecraft.resources.ResourceLocation;

import java.util.Arrays;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

enum StarLifterTooltipProfile {
    CONTROLLER("", '~', 0xFFD080, Motion.ORBIT, 8.4, ""),
    BEAM("beam", 'B', 0xB2A4DB, Motion.ASSEMBLE, 7.5, ""),
    ARMOR("armor", 'C', 0xAE96C0, Motion.ASSEMBLE, 9.2, ""),
    CERAMIC("ceramic", 'D', 0xBAC9EC, Motion.FIELD, 8.7, ""),
    SOCKET("socket", 'E', 0xF8AC67, Motion.CONVERGE, 5.4, "energy"),
    CONDUIT("conduit", 'F', 0x6ED8DE, Motion.ROUTE, 6.7, "transfer"),
    MAGNET("magnet", 'G', 0xD6A2FB, Motion.FIELD, 7.8, "synergy"),
    EXTRACTOR("extractor", 'H', 0xFDB47D, Motion.CONVERGE, 6.3, "research"),
    STELLAR("stellar", 'I', 0xF6D194, Motion.FIELD, 10.6, ""),
    TERMINAL("terminal", 'J', 0x9AB1FF, Motion.SIGNAL, 5.7, "parallel"),
    INTERFACE("interface", 'K', 0x83C9FF, Motion.ROUTE, 5.3, "network"),
    MANIFOLD("manifold", 'L', 0x80DFBF, Motion.SIGNAL, 6.2, "parallel"),
    INNER_LATCH("inner_latch", 'M', 0xDD9EC0, Motion.ASSEMBLE, 8.1, "synergy"),
    RESONANCE(new ResourceLocation("gt_shanhai", "stellar_abyss_resonance_core"), '\0', 0x6ED8DE,
            Motion.CONVERGE, 6.3, "");

    static final String RESONANCE_TEXT = "gt_shanhai.item.stellar_abyss_resonance_core.tooltip.";

    enum Motion { ORBIT, ASSEMBLE, FIELD, CONVERGE, ROUTE, SIGNAL }

    private static final Map<ResourceLocation, StarLifterTooltipProfile> BY_ITEM = Arrays.stream(values())
            .collect(Collectors.toUnmodifiableMap(profile -> profile.item, Function.identity()));

    final ResourceLocation item;
    final char symbol;
    final int accent;
    final Motion motion;
    final double period;
    final String researchEffect;

    StarLifterTooltipProfile(String suffix, char symbol, int accent, Motion motion, double period, String researchEffect) {
        this(new ResourceLocation("gt_shanhai", suffix.isEmpty() ? "star_lifter" : "star_lifter_" + suffix),
                symbol, accent, motion, period, researchEffect);
    }

    StarLifterTooltipProfile(ResourceLocation item, char symbol, int accent, Motion motion, double period, String researchEffect) {
        this.item = item;
        this.symbol = symbol;
        this.accent = accent;
        this.motion = motion;
        this.period = period;
        this.researchEffect = researchEffect;
    }

    static StarLifterTooltipProfile find(ResourceLocation item) {
        return item == null ? null : BY_ITEM.get(item);
    }

    String nameKey() { return (this == RESONANCE ? "item." : "block.") + item.getNamespace() + "." + item.getPath(); }
}
