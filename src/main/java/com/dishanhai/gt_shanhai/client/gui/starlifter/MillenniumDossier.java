package com.dishanhai.gt_shanhai.client.gui.starlifter;

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumHazard;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumOrbit;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumResearch;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTech;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipPositionResolver;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipPositionResolver.Placement;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipPositionResolver.Rect;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

import static com.dishanhai.gt_shanhai.client.gui.starlifter.StarLifterDossier.*;

/** Shared component identity and instructions. Live readings belong to the controller. */
public final class MillenniumDossier {
    static final String KEY = "gt_shanhai.millennium.dossier.";
    private static final String MACHINE = "gt_shanhai.multiblock.millennium_stars.";
    private static final String RECEIVER = "gt_shanhai.millennium_research_hatch.";
    private static final String TREE = "gt_shanhai.millennium.ui.research.";
    private final StarLifterTooltipProfile profile;
    private final String part;

    MillenniumDossier(StarLifterTooltipProfile profile) {
        this.profile = profile;
        part = "gt_shanhai.tooltip.millennium." + profile.item.getPath().substring("millennium_".length()) + ".";
    }

    // At large GUI scales neither side of the inventory can fit the dossier.
    // In that case keep the focused slot visible even if a sidebar must be covered.
    static Placement avoidSlot(Rect viewport, Placement placement, Rect slot) {
        var bounds = placement.bounds();
        if (slot.width() <= 1 || bounds.intersection(slot) == 0) return placement;
        var alternate = TooltipPositionResolver.resolve(viewport, slot, bounds.width(), bounds.height(),
                List.of(), placement.side());
        return alternate.bounds().intersection(slot) == 0 ? alternate : placement;
    }

    static boolean replaces(StarLifterTooltipProfile profile, String key) {
        return switch (profile) {
            case MILLENNIUM -> key.equals(MACHINE + "tooltip") || key.equals(MACHINE + "ports")
                    || key.equals(MACHINE + "compute") || key.equals(KEY + "hazard");
            case RESEARCH_HATCH -> key.equals(RECEIVER + "connection") || key.equals(RECEIVER + "bonus");
            default -> false;
        };
    }

    public static @Nullable MillenniumDossier forBlock(ResourceLocation id) {
        var profile = StarLifterTooltipProfile.find(id);
        return profile != null && profile.millennium() ? new MillenniumDossier(profile) : null;
    }

    public boolean controller() { return profile.controller(); }
    /** Stable motif numbers in millennium_jade.fsh, independent of the shared profile enum's order. */
    public int jadeMotif() {
        return switch (profile) {
            case MILLENNIUM -> 0;
            case OUTER_ARMOR -> 1;
            case RIM -> 2;
            case REFLECTOR -> 3;
            case SIGNAL -> 4;
            case JOINT -> 5;
            case LATTICE -> 6;
            case CORE -> 7;
            case CORONA -> 8;
            case DOCK -> 9;
            case FUEL_HATCH -> 10;
            case TRANSMITTER -> 11;
            case RESEARCH_HATCH -> 12;
            default -> throw new IllegalStateException("Not a Millennium block: " + profile);
        };
    }

    public Component inscription() { return Component.translatable(part + "inscription"); }
    public Component purpose() { return Component.translatable(part + "purpose"); }
    public Component details() {
        return controller() ? Component.translatable(MACHINE + "ports") : Component.translatable(part + "detail");
    }

    public Component subtitle() {
        return Component.translatable(KEY + (profile.controller() ? "controller" : group()));
    }

    private String group() {
        return switch (profile.motion) {
            case ASSEMBLE -> "panels";
            case FIELD -> "core";
            case SIGNAL -> "link";
            default -> "dock";
        };
    }

    private Row hazard() {
        return partRow(KEY, "hazard", STAR, MillenniumTooltipArt.CAUTION, false, 5, MillenniumHazard.HEAT_RADIUS);
    }

    List<Row> overview() {
        if (profile.controller()) {
            return List.of(partRow(KEY, "class", STAR, GOLD, true, 4),
                    partRow(KEY, "purpose", POWER, CORE, false, 5),
                    hazard(), partRow(MACHINE, "tooltip", ROUTE, BODY, false, 0));
        }
        return List.of(partRow(part, "purpose", STAR, profile.accent, true, 4),
                partRow(part, "detail", BUILD, BODY, false, 0));
    }

    List<Row> engineering(List<Row> introduction) {
        var rows = new ArrayList<>(introduction);
        boolean shell = profile.motion == StarLifterTooltipProfile.Motion.ASSEMBLE
                || profile.motion == StarLifterTooltipProfile.Motion.FIELD;
        if (profile.controller() || shell) {
            rows.add(partRow(KEY, "placement", BUILD, BLUE, true, 3));
            rows.add(partRow(KEY, "clearance", ARRAY, BODY, false, 3,
                    MillenniumGeometry.SWEEP_RADIUS, MillenniumGeometry.CONTROLLER_OFFSET));
            rows.add(partRow(KEY, "expansion", RING, BODY, false, 5, MillenniumOrbit.REACH));
            if (shell) rows.add(hazard());
        }
        if (profile.controller() || profile.motion == StarLifterTooltipProfile.Motion.ROUTE) {
            rows.add(partRow(KEY, "dock", BUILD, BLUE, true, 3));
            rows.add(partRow(MACHINE, "ports", ROUTE, BODY, false, 3));
            rows.add(partRow(KEY, "outputs", POWER, BODY, false, 4));
            rows.add(partRow(KEY, "batch", EXTRACT, CORE, false, 0));
        }
        if (profile.controller() || profile.motion == StarLifterTooltipProfile.Motion.SIGNAL) {
            rows.add(partRow(KEY, "link", ROUTE, BLUE, true, 3));
            rows.add(partRow(MACHINE, "compute", POWER, BODY, false, 3, MillenniumTech.BASE_CWU));
            rows.add(partRow(RECEIVER, "connection", ROUTE, BODY, false, 3, MillenniumResearch.CWU_PER_TICK));
        }
        return rows;
    }

    List<Row> research() {
        var rows = new ArrayList<Row>();
        rows.add(partRow(TREE, "title", ARCHIVE, GOLD, true, 3));
        rows.add(partRow(KEY, "upgrade", STAR, BODY, false, 4));
        rows.add(partRow(TREE, "rule.work", POWER, BODY, false, 3, MillenniumTech.UNITS_PER_POINT));
        rows.add(partRow(TREE, "rule.jobs", EXTRACT, BODY, false, 5));
        if (profile.motion == StarLifterTooltipProfile.Motion.SIGNAL) {
            rows.add(partRow(KEY, "harvester", ROUTE, VIOLET, true, 3));
            rows.add(partRow(RECEIVER, "bonus", STAR, CORE, false, 0,
                    MillenniumResearch.bonusPercent(8), MillenniumResearch.bonusPercent(10),
                    MillenniumResearch.bonusPercent(12)));
        } else {
            rows.add(partRow(TREE, "stages", BUILD, VIOLET, true, 3));
            rows.add(partRow(KEY, "stages", ARRAY, BODY, false, 0));
        }
        return rows;
    }
}
