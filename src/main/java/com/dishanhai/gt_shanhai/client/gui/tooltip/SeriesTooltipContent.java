// Author: dishanhai
package com.dishanhai.gt_shanhai.client.gui.tooltip;

import com.dishanhai.gt_shanhai.api.DShanhaiAttributionAPI;
import com.dishanhai.gt_shanhai.client.branding.BrandInspection;
import com.dishanhai.gt_shanhai.client.jei.series.SeriesRegistry;
import com.dishanhai.gt_shanhai.common.engineering.EngineeringCatalog;
import com.mojang.datafixers.util.Either;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.inventory.tooltip.TooltipComponent;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static com.dishanhai.gt_shanhai.client.gui.tooltip.SeriesTooltipCatalog.TEXT;

/** Composes the project's own records. The remaining entries retain their provider and order. */
final class SeriesTooltipContent {
    private static final String GUIXU = "gt_shanhai.guixu.archive.";
    private static final String CHAOS = "gt_shanhai.chaos.orbital.";
    private static final String AETHER = "gt_shanhai.multiblock.aetherophasic_engine_preview.tooltip.";

    enum Section { CORE, PROPERTIES, ENGINEERING, TOPOLOGY, WORLDVIEW, ACTION, CREDIT, COMPATIBILITY }

    private final EnumMap<Section, List<Either<FormattedText, TooltipComponent>>> rows = new EnumMap<>(Section.class);
    private final Set<FormattedText> seen = new HashSet<>();

    private SeriesTooltipContent() {
        for (var section : Section.values()) rows.put(section, new ArrayList<>());
    }

    static SeriesTooltipContent compose(SeriesTooltipCatalog.Device device,
                                        List<Either<FormattedText, TooltipComponent>> source, boolean themed) {
        var result = new SeriesTooltipContent();
        var archive = EngineeringCatalog.archive(device.id());
        boolean details = SeriesTooltipInput.details(), topology = SeriesTooltipInput.topology();
        for (var row : source) {
            if (themed && row.right().orElse(null) instanceof BrandInspection.ItemPlate) continue;
            var text = row.left().orElse(null);
            var key = translationKey(text);
            var section = key == null ? Section.COMPATIBILITY : section(key, archive);
            if (section == null) continue;
            if (themed && ((AETHER + "2").equals(key) && !details && !topology
                    || (AETHER + "3").equals(key) && !details)) continue;
            if (themed && device.style().series().getId().equals(SeriesTooltipCatalog.STELLAR)
                    && "gt_shanhai.star_lifter.dossier.eyebrow".equals(key)) continue;
            if (themed && archive != null && (GUIXU + "code").equals(key)) continue;
            if (themed && identityKey(key) && device.classification().getContents() instanceof TranslatableContents title
                    && title.getKey().equals(key)) continue;
            if (!themed || section == Section.COMPATIBILITY || result.seen.add(text)) result.rows.get(section).add(row);
        }

        if (details) {
            result.add(Section.ENGINEERING, Component.translatable(TEXT + "registry", device.id().toString()));
        }
        if (topology) {
            for (var member : device.memberships()) {
                result.add(Section.TOPOLOGY, Component.translatable(TEXT + "topology", member.getSeries().getTitle(),
                        Component.translatable(SeriesRegistry.TEXT + "category." + member.getCategory())));
            }
        }

        if (!themed) result.addHints(details, topology);
        return result;
    }

    private void addHints(boolean details, boolean topology) {
        boolean detailsHint = !details && SeriesTooltipInput.detailsBound();
        boolean topologyHint = !topology && SeriesTooltipInput.topologyBound();
        if (detailsHint && topologyHint) {
            add(Section.ACTION, Component.translatable(TEXT + "expand", SeriesTooltipInput.detailsKey(), SeriesTooltipInput.topologyKey()));
        } else if (detailsHint) {
            add(Section.ACTION, Component.translatable(TEXT + "details_hint", SeriesTooltipInput.detailsKey()));
        } else if (topologyHint) {
            add(Section.ACTION, Component.translatable(TEXT + "topology_hint", SeriesTooltipInput.topologyKey()));
        }
    }

    List<Either<FormattedText, TooltipComponent>> rows(Section section) { return rows.get(section); }

    private void add(Section section, Component line) { rows.get(section).add(Either.left(line)); }

    static String translationKey(FormattedText text) {
        return text instanceof Component component && component.getContents() instanceof TranslatableContents translation
                ? translation.getKey() : null;
    }

    private static boolean identityKey(String key) { return key != null && key.startsWith(GUIXU + "class."); }

    private static Section section(String key, EngineeringCatalog.Archive archive) {
        if (key.equals(TEXT + "details_hint") || key.equals(TEXT + "topology_hint") || key.equals(GUIXU + "shift")) return null;
        if (key.equals(CHAOS + "manufacturer") || key.equals(GUIXU + "manufactured") || key.equals(GUIXU + "licensed")
                || key.equals(DShanhaiAttributionAPI.LANG_ADDED) || key.equals(DShanhaiAttributionAPI.LANG_MODIFIED)) return Section.CREDIT;
        if (key.equals(TEXT + "chaos.inscription") || archive != null && key.equals(archive.getQuote())) return Section.WORLDVIEW;
        if (key.equals(CHAOS + "device.controller") || key.equals(CHAOS + "detail.controller") || key.equals(CHAOS + "detail.capture")) return Section.ACTION;
        if (key.equals(TEXT + "chaos.structure")) return Section.TOPOLOGY;
        if (key.equals(CHAOS + "detail.module")) return Section.PROPERTIES;
        if (key.equals(TEXT + "chaos.specification") || key.startsWith(CHAOS + "detail.")) return Section.ENGINEERING;
        if (key.startsWith(CHAOS + "device.") || key.equals(TEXT + "chaos.purpose")) return Section.CORE;
        if (key.startsWith("block.gt_shanhai.star_lifter_") && key.endsWith(".dossier.overview")) return Section.CORE;
        if (key.startsWith("gt_shanhai.star_lifter.") || key.startsWith("gt_shanhai.engineering.")) return Section.ENGINEERING;
        if (key.startsWith(GUIXU)) return switch (key.substring(GUIXU.length())) {
            case "capacity", "seed", "base_supply", "field_peak", "link_requirements", "link_share" -> Section.CORE;
            default -> Section.ENGINEERING;
        };
        if (key.startsWith("gt_shanhai.multiblock.guixu_") || key.startsWith("gt_shanhai.item.guixu_")) return Section.CORE;
        if (key.startsWith(AETHER)) return key.equals(AETHER + "1") || key.equals(AETHER + "0") ? Section.CORE : Section.ENGINEERING;
        return Section.COMPATIBILITY;
    }

}
