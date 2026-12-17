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
            Motion.CONVERGE, 6.3, ""),
    MILLENNIUM("stars", 0xA5E8D2, Motion.ORBIT),
    OUTER_ARMOR("armor", 0xC8CAFF, Motion.ASSEMBLE),
    RIM("rim", 0x9CC5EF, Motion.ASSEMBLE),
    REFLECTOR("reflector", 0xD8E9FF, Motion.ASSEMBLE),
    SIGNAL("signal", 0xFF9B92, Motion.ASSEMBLE),
    JOINT("joint", 0xE6B7F4, Motion.ASSEMBLE),
    LATTICE("lattice", 0xB5ADFF, Motion.FIELD),
    CORE("core", 0xF6C68F, Motion.FIELD),
    CORONA("corona", 0xFFDFA3, Motion.FIELD),
    DOCK("dock", 0xCCDBF3, Motion.ROUTE),
    FUEL_HATCH("fuel_hatch", 0xFFAD82, Motion.ROUTE),
    TRANSMITTER("transmitter", 0x89E4EF, Motion.SIGNAL),
    RESEARCH_HATCH("research_hatch", 0xCEB0FF, Motion.SIGNAL);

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

    StarLifterTooltipProfile(String part, int accent, Motion motion) {
        this(new ResourceLocation("gt_shanhai", "millennium_" + part), '\0', accent, motion, 0, "");
    }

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

    boolean millennium() { return item.getPath().startsWith("millennium_"); }
    boolean controller() { return this == CONTROLLER || this == MILLENNIUM; }
    boolean tiered() { return symbol >= 'B' && symbol <= 'M'; }

    String nameKey() { return (this == RESONANCE ? "item." : "block.") + item.getNamespace() + "." + item.getPath(); }
}
