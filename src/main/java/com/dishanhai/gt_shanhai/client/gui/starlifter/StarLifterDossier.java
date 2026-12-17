package com.dishanhai.gt_shanhai.client.gui.starlifter;

import com.dishanhai.gt_shanhai.common.branding.BrandRegistry;
import com.dishanhai.gt_shanhai.api.DShanhaiAttributionAPI;
import com.dishanhai.gt_shanhai.common.machine.DShanhaiMachines;
import com.dishanhai.gt_shanhai.common.engineering.EngineeringCatalog;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterGeometry;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterItemSpecifications;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterStructure;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarTierBlock;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarMaterialTier;
import com.dishanhai.sh_better_ui.client.visual.RichTextComponents;
import com.dishanhai.sh_better_ui.kernel.api.UiId;
import com.dishanhai.sh_better_ui.kernel.api.richtext.ImageNode;
import com.dishanhai.sh_better_ui.kernel.api.richtext.RichStyle;
import com.dishanhai.sh_better_ui.kernel.api.richtext.RichText;
import com.dishanhai.sh_better_ui.kernel.api.richtext.RichTextLayout;
import com.dishanhai.sh_better_ui.kernel.api.richtext.TextRun;
import net.minecraft.client.gui.Font;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class StarLifterDossier {
    static final String KEY = "gt_shanhai.star_lifter.dossier.";
    static final int CORE = 0xFFF3D6, GOLD = 0xFFD080, ORANGE = 0xE9A044, VIOLET = 0xB99AFA,
            BLUE = 0x87C8FF, BODY = 0xBBC5D4, MUTED = 0x8291A8;
    static final int ART = 1, RING = 2, GLOW = 3, CORNER = 4, RULE = 5,
            STAR = 6, ARRAY = 7, EXTRACT = 8, ROUTE = 9, BUILD = 10, POWER = 11,
            SHIFT = 12, CTRL = 13, ARCHIVE = 14, PAGE = 15;
    static final int CONTROL_TILE = 16;
    static final int MATERIAL_MARK = 40;
    static final List<String> CONTROL_SVGS = List.of("key_page_up", "key_page_down", "mouse_wheel");
    private static final List<UiId> CONTROL_IMAGES = CONTROL_SVGS.stream()
            .map(name -> new UiId("sh_better_ui", "visual_icons/" + name + ".svg")).toList();
    static final int HEADER = 62, PAD = 10;
    static final int OVERVIEW = 0, ENGINEERING = 1, PROJECT = 2;

    record Span(int x, int y, int icon, int iconSize, FormattedCharSequence text, int color, boolean heading) {}
    record Page(Span[] spans, Span[] footer, int footerY, int metadataY, int height) {}
    record Row(String text, int icon, int color, boolean heading, int gap, boolean pagination) {
        Row(String text, int icon, int color, boolean heading, int gap) {
            this(text, icon, color, heading, gap, false);
        }
    }
    record Controls(String previous, boolean defaultPrevious, String next, boolean defaultNext, boolean wheel,
                    String details, String research, boolean defaultDetails) {
        Controls(String previous, boolean defaultPrevious, String next, boolean defaultNext, boolean wheel) {
            this(previous, defaultPrevious, next, defaultNext, wheel,
                    Component.translatable("key.keyboard.left.shift").getString(),
                    Component.translatable("key.keyboard.left.control").getString(), false);
        }

        static Controls defaults() {
            return new Controls(Component.translatable("key.keyboard.page.up").getString(), true,
                    Component.translatable("key.keyboard.page.down").getString(), true, true);
        }
    }
    private record Line(List<Span> spans, int height) {}

    final Font font;
    final StarLifterTooltipProfile profile;
    final Language language = Language.getInstance();
    final String locale, nameKey;
    final int width, viewportHeight, tier, attribution, footerHeight;
    final Page[][] pages = new Page[3][];
    final FormattedCharSequence titleText;
    final float titleScale;
    final boolean fitsViewport;
    final FormattedCharSequence subtitle;
    final FormattedCharSequence wordmark, label;
    final int textWidth;
    final boolean preview;
    private final String departmentDetails;
    private final RichTextLayout.FontMetrics metrics;
    private final NumberFormat numbers;
    final Controls controls;

    StarLifterDossier(Font font, int width, int height, String locale, String nameKey, String partKey, int tier) {
        this(font, width, height, locale, StarLifterTooltipProfile.find(
                new ResourceLocation("gt_shanhai", nameKey.substring("block.gt_shanhai.".length()))), tier, null, 0, 0);
    }

    StarLifterDossier(Font font, int width, int height, String locale, StarLifterTooltipProfile profile,
                     int tier, StarLifterItemSpecifications reference, int attribution, int footerHeight) {
        this(font, width, height, locale, profile, tier, reference, attribution, footerHeight, Controls.defaults());
    }

    StarLifterDossier(Font font, int width, int height, String locale, StarLifterTooltipProfile profile,
                     int tier, StarLifterItemSpecifications reference, int attribution, int footerHeight, Controls controls) {
        this.font = font;
        this.controls = controls;
        this.profile = profile;
        this.width = width;
        viewportHeight = height;
        this.locale = locale;
        nameKey = profile.nameKey();
        this.tier = tier;
        this.attribution = attribution;
        this.footerHeight = footerHeight;
        boolean resonance = profile == StarLifterTooltipProfile.RESONANCE;
        String partKey = profile == StarLifterTooltipProfile.CONTROLLER ? null : nameKey + ".dossier.";
        var product = EngineeringCatalog.product(profile.item);
        numbers = NumberFormat.getIntegerInstance(Locale.forLanguageTag(locale.replace('_', '-')));
        metrics = new RichTextLayout.FontMetrics() {
            @Override public int ascent() { return font.lineHeight - 2; }
            @Override public int descent() { return 3; }
            @Override public int width(String value) { return font.width(value); }
            @Override public int width(TextRun run, String value) {
                return font.width(Component.literal(value).setStyle(RichTextComponents.nativeStyle(run.style())));
            }
        };
        titleText = Component.translatable(nameKey).getVisualOrderText();
        int titleWidth = font.width(titleText);
        textWidth = width - 2 * PAD - 4;
        if (profile.millennium()) {
            var content = new MillenniumDossier(profile);
            departmentDetails = "";
            wordmark = content.inscription().getVisualOrderText();
            subtitle = content.subtitle().getVisualOrderText();
            label = FormattedCharSequence.EMPTY;
            int headerWidth = Math.max(font.width(wordmark), font.width(subtitle));
            int beside = width - MillenniumTooltipArt.TITLE_X - PAD;
            preview = height >= 148 && beside >= Math.max(headerWidth, titleWidth);
            int titleColumn = preview ? beside : textWidth;
            titleScale = Math.min(profile.controller() ? 1.60f : 1.30f, (float) titleColumn / Math.max(1, titleWidth));
            var overview = content.overview();
            var engineering = content.engineering(controls.defaultDetails ? overview : List.of());
            pages[OVERVIEW] = paginate(overview, OVERVIEW);
            pages[ENGINEERING] = paginate(engineering, ENGINEERING);
            pages[PROJECT] = paginate(content.research(), PROJECT);
            fitsViewport = headerWidth <= titleColumn && titleScale >= .72f && fitsViewport(pages, height);
            return;
        }
        var english = Component.translatable(nameKey + ".dossier.english");
        subtitle = (english.getString().equals(Component.translatable(nameKey).getString())
                ? Component.translatable(KEY + "series") : english).getVisualOrderText();
        boolean terminal = profile == StarLifterTooltipProfile.TERMINAL;
        var brandName = terminal ? Component.translatable(partKey + "department") : UuhiIdentity.name();
        String localBrand = brandName.getString();
        String englishBrand = terminal ? Component.translatable(partKey + "department_english").getString()
                : BrandRegistry.STELLAR.getEn();
        String departmentCode = BrandRegistry.STELLAR.getCode();
        var shortBrand = brandName.copy().append(" · ").append(departmentCode);
        label = resonance ? Component.translatable("gt_shanhai.jei.series.category.resonance").getVisualOrderText()
                : product == null ? Component.translatable(KEY + "series").getVisualOrderText()
                : EngineeringTooltip.plate(product).getVisualOrderText();
        int headerWidth = Math.max(font.width(label), Math.max(titleWidth, font.width(subtitle)));
        preview = !resonance && height >= 148 && width >= headerWidth + 94;
        int titleColumn = width - (preview ? 88 : 2 * PAD + 4);
        boolean compactMark = font.width(shortBrand) > titleColumn - 16;
        var bilingualBrand = Component.literal(localBrand + "  /  " + englishBrand);
        if (terminal && !localBrand.equals(englishBrand) && font.width(bilingualBrand) <= titleColumn - 16) {
            wordmark = bilingualBrand.getVisualOrderText();
        } else {
            wordmark = (compactMark ? Component.literal(departmentCode) : shortBrand).getVisualOrderText();
        }
        departmentDetails = compactMark ? localBrand
                : localBrand.equals(englishBrand) ? "" : englishBrand;
        titleScale = Math.min(partKey == null ? 1.60f : 1.30f, (float) titleColumn / Math.max(1, titleWidth));

        if (resonance) {
            pages[OVERVIEW] = paginate(List.of(
                    partRow(StarLifterTooltipProfile.RESONANCE_TEXT, "0", ROUTE, BODY, false, 4),
                    partRow(StarLifterTooltipProfile.RESONANCE_TEXT, "1", 0, BODY, false, 4),
                    partRow(StarLifterTooltipProfile.RESONANCE_TEXT, "2", 0, BODY, false, 0)), OVERVIEW);
            pages[ENGINEERING] = pages[PROJECT] = pages[OVERVIEW];
            fitsViewport = titleScale >= .82f && fitsViewport(pages, viewportHeight);
            return;
        }

        if (partKey != null) {
            var material = StellarMaterialTier.of(tier);
            pages[OVERVIEW] = paginate(List.of(
                    partRow(partKey, "role", STAR, profile.accent, true, 4),
                    partRow(partKey, "overview", 0, BODY, false, 5),
                    partRow("", StellarTierBlock.TIER_TOOLTIP_KEY, MATERIAL_MARK + tier, material.color, false, 0,
                            material.title())), OVERVIEW);
            var engineering = new ArrayList<Row>();
            engineering.add(row("part.engineering", BUILD, profile.accent, true, 4));
            engineering.add(partRow(partKey, "engineering", ROUTE, BODY, false, 4));
            if (profile == StarLifterTooltipProfile.INTERFACE) {
                engineering.add(row("compatible_ports", ROUTE, BODY, false, 3));
            }
            if (reference != null) {
                engineering.add(row("template", BUILD, BODY, false, 2, profile.symbol,
                        n(StarLifterStructure.templateCount(profile.symbol))));
                if (product != null) engineering.add(new Row(EngineeringTooltip.classification(product).getString(),
                        ARCHIVE, MUTED, false, 2));
                addTier(engineering, reference, tier);
                if (tier < 4) addTier(engineering, reference, tier + 1);
            }
            pages[ENGINEERING] = paginate(engineering, ENGINEERING);
            var project = new ArrayList<Row>();
            project.add(row("archive", ARCHIVE, VIOLET, true, 4));
            project.add(partRow(partKey, "archive", 0, GOLD, false, 4));
            if (reference != null) {
                project.add(row("reference", ARCHIVE, MUTED, false, 3));
                for (int index = 0; index < reference.stageCount(); index++) {
                    var stage = reference.stage(index);
                    if (stage.tier() != tier && stage.tier() != tier + 1) continue;
                    if (index > 0 && reference.stage(index - 1).tier() == stage.tier()) continue;
                    addStage(project, stage);
                }
                for (var tech : reference.technologies()) {
                    if (profile.researchEffect.equals(tech.effect())) addTechnology(project, tech);
                }
            }
            pages[PROJECT] = paginate(project, PROJECT);
            fitsViewport = titleScale >= .82f && fitsViewport(pages, viewportHeight);
            return;
        }

        pages[OVERVIEW] = paginate(List.of(
                row("class", STAR, GOLD, true, 4), row("motto", 0, CORE, false, 6),
                row("intro", STAR, BODY, false, 5), row("purpose", EXTRACT, BODY, false, 6),
                row("quote", 0, GOLD, false, 1)), OVERVIEW);

        var engineering = new ArrayList<Row>();
        engineering.add(row("engineering", ARCHIVE, BLUE, true, 1));
        engineering.add(row("fiction", 0, MUTED, false, 5));
        var spec = reference == null ? null : StarLifterStructure.specifications();
        engineering.add(row("specs", BUILD, GOLD, true, 2));
        if (spec != null) {
            engineering.add(row("dimensions", BUILD, BODY, false, 0,
                n(spec.front()), n(spec.up()), n(spec.right())));
            engineering.add(row("blocks", BUILD, BODY, false, 0, n(spec.blocks())));
            engineering.add(row("ports", ROUTE, BODY, false, 0, n(spec.interfaces())));
        }
        engineering.add(row("rings", ARRAY, BODY, false, 0, n(StarLifterGeometry.RINGS.size())));
        for (var type : DShanhaiMachines.STAR_LIFTER.getRecipeTypes()) {
            engineering.add(row("recipe", EXTRACT, BODY, false, 0,
                    Component.translatable("gtceu.recipe_type." + type.registryName.getPath())));
        }
        engineering.add(row("formation", BUILD, BODY, false, 2));
        engineering.add(row("recipe.details", POWER, MUTED, false, 6));
        engineering.add(row("parallel_model", ARRAY, BODY, false, 5));
        section(engineering, "definitions", "def", BUILD, new int[]{ARCHIVE, STAR, EXTRACT, ARRAY, STAR, ROUTE});
        section(engineering, "systems", "sys", ARRAY,
                new int[]{ARRAY, EXTRACT, RING, ROUTE, ROUTE, EXTRACT, POWER, BUILD, ARCHIVE});
        section(engineering, "sequence", "seq", ROUTE,
                new int[]{BUILD, ARCHIVE, ARRAY, EXTRACT, RING, POWER, EXTRACT, ROUTE});
        engineering.add(row("engineering.quote", 0, GOLD, false, 0));
        pages[ENGINEERING] = paginate(engineering, ENGINEERING);

        var project = new ArrayList<>(List.of(row("project", STAR, GOLD, true, 1),
                row("archive", ARCHIVE, VIOLET, false, 6), row("project.1", STAR, BODY, false, 5),
                row("project.2", EXTRACT, BODY, false, 5), row("project.3", ARRAY, BODY, false, 5),
                row("project.4", 0, CORE, false, 5), row("project.quote", 0, GOLD, false, 0)));
        if (reference != null) {
            project.add(row("reference", ARCHIVE, MUTED, true, 3));
            project.add(row("reserve", STAR, BODY, false, 4, reference.reserveDepths().stream()
                    .map(this::n).collect(java.util.stream.Collectors.joining(" / "))));
            for (int index = 0; index < reference.stageCount(); index++) addStage(project, reference.stage(index));
            project.add(row("research", ARCHIVE, BLUE, true, 2));
            for (var tech : reference.technologies()) addTechnology(project, tech);
        }
        pages[PROJECT] = paginate(project, PROJECT);
        fitsViewport = titleScale >= .82f && fitsViewport(pages, viewportHeight);
    }

    private String n(long value) { return numbers.format(value); }

    boolean canRead(int mode) {
        if (!fitsViewport) return false;
        if (!profile.millennium() || pages[mode].length == 1) return true;
        return !controls.previous.isEmpty() && !controls.next.isEmpty()
                || mode == ENGINEERING && controls.wheel && !controls.details.isEmpty();
    }
    private String n(java.math.BigInteger value) { return numbers.format(value); }

    private void addTier(List<Row> rows, StarLifterItemSpecifications reference, int tier) {
        var value = reference.tier(profile.symbol, tier);
        if (value.capacity() > 0) rows.add(row("tier_capacity", ARRAY, CORE, false, 1, tier, n(value.capacity())));
        if (value.energyPermille() > 0) rows.add(row("tier_energy", POWER, CORE, false, 1, tier, n(value.energyPermille())));
        if (value.researchPermille() > 0) rows.add(row("tier_research", ARCHIVE, CORE, false, 1, tier, n(value.researchPermille())));
    }

    private void addStage(List<Row> rows, StarLifterItemSpecifications.Stage stage) {
        rows.add(row("stage", BUILD, profile.accent, true, 1, stage.index(), stage.tier(), stage.coverage()));
        rows.add(row("stage_limits", ARRAY, CORE, false, 1, n(stage.parallel()), stage.connections()));
        if (!stage.prerequisite().isEmpty()) rows.add(row("requirement", ARCHIVE, BODY, false, 3,
                technologyName(stage.prerequisite()), n(stage.points())));
    }

    private void addTechnology(List<Row> rows, StarLifterItemSpecifications.Technology tech) {
        rows.add(row("technology", ARCHIVE, BODY, false, 2, technologyName(tech.id()), tech.stage(),
                tech.tier(), n(tech.points())));
        if (tech.effect().equals("parallel")) {
            rows.add(row("technology_parallel", ARRAY, CORE, false, 1, n(tech.bonus())));
        }
        if (!tech.prerequisites().isEmpty()) rows.add(row("dependencies", ROUTE, MUTED, false, 3,
                tech.prerequisites().stream().map(StarLifterDossier::technologyName)
                        .collect(java.util.stream.Collectors.joining(", "))));
    }

    private static String technologyName(String id) {
        return Component.translatableWithFallback("gt_shanhai.star_lifter.terminal.evolution.tech." + id, id).getString();
    }

    private static Row row(String key, int icon, int color, boolean heading, int gap, Object... args) {
        return new Row(Component.translatable(KEY + key, args).getString(), icon, color, heading, gap);
    }

    static Row partRow(String prefix, String key, int icon, int color, boolean heading, int gap, Object... args) {
        return new Row(Component.translatable(prefix + key, args).getString(), icon, color, heading, gap);
    }

    private static boolean fitsViewport(Page[][] pages, int height) {
        for (var mode : pages) for (var page : mode) if (page.height() > height) return false;
        return true;
    }

    private static void section(List<Row> rows, String heading, String prefix, int icon, int[] icons) {
        rows.add(row(heading, icon, BLUE, true, 2));
        for (int i = 0; i < icons.length; i++) {
            rows.add(row(prefix + "." + i, icons[i], BODY, false, i == icons.length - 1 ? 6 : 0));
        }
    }

    private List<Line> wrap(Row row) {
        return wrap(row, false);
    }

    private List<Line> wrap(Row row, boolean wheel) {
        var doc = RichText.document(new UiId("gt_shanhai", "star_lifter/dossier"));
        if (row.icon != 0) doc.image(new UiId("gt_shanhai", "star_lifter/icon_" + row.icon), 12, 9, "");
        var style = new RichStyle(null, row.heading, false, false, false, false, null);
        doc.text(row.text, style);
        if (row.pagination) addPageControls(doc, style, wheel);
        int hangingIndent = row.icon == 0 ? 0 : 12;
        var boxes = RichTextLayout.layout(doc.build(), width - 2 * PAD - hangingIndent, metrics).lines();
        var lines = new ArrayList<Line>(boxes.size());
        for (int i = 0; i < boxes.size(); i++) {
            var box = boxes.get(i);
            var spans = new ArrayList<Span>(box.fragments().size());
            for (var fragment : box.fragments()) {
                int x = PAD + fragment.bounds().x() + (i == 0 ? 0 : hangingIndent);
                if (fragment.node() instanceof ImageNode image) {
                    int control = CONTROL_IMAGES.indexOf(image.texture());
                    int tile = control < 0 ? row.icon : CONTROL_TILE + control;
                    int size = control < 0 ? 9 : fragment.bounds().height();
                    spans.add(new Span(x, fragment.bounds().y() - box.y(), tile, size, null, row.color, false));
                } else if (fragment.node() instanceof TextRun run) {
                    var text = Component.literal(fragment.text()).setStyle(RichTextComponents.nativeStyle(run.style()));
                    spans.add(new Span(x, box.baseline() - metrics.ascent() - box.y(),
                            0, 0, text.getVisualOrderText(), row.color, row.heading && i == 0));
                }
            }
            int spacing = i == boxes.size() - 1 ? row.gap + (row.heading ? 3 : 0) : 0;
            lines.add(new Line(spans, box.height() + spacing));
        }
        return lines;
    }

    private void addPageControls(RichText.Builder doc, RichStyle style, boolean wheel) {
        addKey(doc, style, controls.previous, controls.defaultPrevious, 0);
        addKey(doc, style, controls.next, controls.defaultNext, 1);
        if (wheel) {
            doc.text(Component.translatable(KEY + "wheel_modifier", controls.details).getString(), style);
            int side = metrics.ascent() + metrics.descent();
            doc.image(CONTROL_IMAGES.get(2), side, side, Component.translatable(KEY + "pages.wheel").getString());
        }
    }

    private void addKey(RichText.Builder doc, RichStyle style, String label, boolean defaultBinding, int icon) {
        if (label.isEmpty()) return;
        if (defaultBinding) {
            int side = metrics.ascent() + metrics.descent();
            doc.image(CONTROL_IMAGES.get(icon), side, side, label);
        } else {
            doc.text(Component.translatable(KEY + "bound_key", label).getString(), style);
        }
    }

    private static Row pageRow(String current, String total) {
        return new Row(Component.translatable(KEY + "page_index", current, total).getString(), PAGE, MUTED, false, 0, true);
    }

    static MutableComponent terminalAffiliation() {
        return Component.translatable("gt_shanhai.brand.affiliation",
                Component.translatable("block.gt_shanhai.star_lifter_terminal.dossier.department"),
                BrandRegistry.STELLAR.getCode());
    }

    private Page[] paginate(List<Row> rows, int mode) {
        var hints = new ArrayList<Row>();
        if (profile == StarLifterTooltipProfile.TERMINAL && mode == OVERVIEW) {
            hints.add(new Row(terminalAffiliation().getString(), 0, MUTED, false, 0));
        }
        if (mode == PROJECT && viewportHeight >= 160 && !departmentDetails.isEmpty()) {
            hints.add(new Row(departmentDetails, 0, MUTED, false, 0));
        }
        Row source = attribution != 0 && viewportHeight >= 150 ? new Row(
                attribution == 1 ? DShanhaiAttributionAPI.addedText() : DShanhaiAttributionAPI.modifiedText(),
                0, MUTED, false, 0) : null;
        if (source != null && !profile.millennium()) hints.add(source);
        if (profile.millennium()) {
            if (mode == OVERVIEW && !controls.details.isEmpty()) {
                hints.add(partRow(MillenniumDossier.KEY, "shift", 0, MillenniumTooltipArt.JADE, false, 1, controls.details));
            }
            if ((mode == OVERVIEW || mode == ENGINEERING && controls.defaultDetails) && !controls.research.isEmpty()) {
                hints.add(partRow(MillenniumDossier.KEY, "ctrl", 0, MillenniumTooltipArt.JADE, false, 1, controls.research));
            }
            if (hints.size() == 2) {
                String inline = hints.getFirst().text + "    " + hints.getLast().text;
                if (font.width(inline) <= textWidth) {
                    hints.clear();
                    hints.add(new Row(inline, 0, MillenniumTooltipArt.JADE, false, 2));
                }
            }
            if (source != null) hints.add(source);
        } else if (mode == OVERVIEW && profile != StarLifterTooltipProfile.RESONANCE) {
            hints.add(row("shift", SHIFT, MUTED, false, 0));
            hints.add(row("ctrl", CTRL, MUTED, false, 0));
        }
        boolean allowWheel = controls.wheel && mode == ENGINEERING && !controls.details.isEmpty();
        int hintHeight = footerHeight;
        for (var hint : hints) for (var line : wrap(hint)) hintHeight += line.height;
        int available = viewportHeight - HEADER - hintHeight - 2 * PAD;
        int pageHintHeight = wrap(pageRow("000", "000"), allowWheel).stream()
                .mapToInt(Line::height).sum();
        var sections = new ArrayList<List<Line>>();
        var section = new ArrayList<Line>();
        int totalHeight = 0;
        for (var row : rows) {
            if (row.heading && !section.isEmpty()) {
                sections.add(section);
                section = new ArrayList<>();
            }
            var lines = wrap(row);
            section.addAll(lines);
            totalHeight += lines.stream().mapToInt(Line::height).sum();
        }
        sections.add(section);
        boolean multiple = totalHeight > available;
        int capacity = Math.max(font.lineHeight + 1, available - (multiple ? pageHintHeight : 0));
        var chunks = new ArrayList<List<Line>>();
        var current = new ArrayList<Line>();
        int used = 0;
        for (var group : sections) {
            int sectionHeight = group.stream().mapToInt(Line::height).sum();
            if (!current.isEmpty() && sectionHeight <= capacity && used + sectionHeight > capacity) {
                chunks.add(current);
                current = new ArrayList<>();
                used = 0;
            }
            for (var line : group) {
                if (!current.isEmpty() && used + line.height > capacity) {
                    chunks.add(current);
                    current = new ArrayList<>();
                    used = 0;
                }
                current.add(line);
                used += line.height;
            }
        }
        chunks.add(current);
        Page[] result = new Page[chunks.size()];
        for (int i = 0; i < result.length; i++) {
            var spans = new ArrayList<Span>();
            int y = append(spans, chunks.get(i), HEADER);
            var footer = new ArrayList<Span>();
            int footerY = y + 5;
            y = footerY;
            for (var hint : hints) y = append(footer, wrap(hint), y);
            if (result.length > 1) {
                y = append(footer, wrap(pageRow(n(i + 1), n(result.length)), allowWheel), y);
            }
            result[i] = new Page(spans.toArray(Span[]::new), footer.toArray(Span[]::new),
                    footerY, y, y + footerHeight + PAD);
        }
        return result;
    }

    private static int append(List<Span> out, List<Line> lines, int y) {
        for (var line : lines) {
            for (var span : line.spans) {
                out.add(new Span(span.x, y + span.y, span.icon, span.iconSize, span.text, span.color, span.heading));
            }
            y += line.height;
        }
        return y;
    }
}
