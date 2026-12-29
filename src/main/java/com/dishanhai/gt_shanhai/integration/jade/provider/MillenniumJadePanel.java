package com.dishanhai.gt_shanhai.integration.jade.provider;

import com.dishanhai.gt_shanhai.client.gui.ShanhaiTooltips;
import com.dishanhai.gt_shanhai.client.gui.millennium.MillenniumWorkspaceKt;
import com.dishanhai.gt_shanhai.client.gui.starlifter.MillenniumDossier;
import com.dishanhai.gt_shanhai.client.gui.starlifter.StellarEngineeringArt;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumFuel;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences;
import com.dishanhai.sh_better_ui.client.gui.tooltip.TooltipSurface;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipPositionResolver.Rect;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipTheme;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipTypes;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.phys.Vec2;
import net.minecraftforge.registries.ForgeRegistries;
import snownee.jade.JadeClient;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.ITooltip;
import snownee.jade.api.Identifiers;
import snownee.jade.api.config.IWailaConfig;
import snownee.jade.api.ui.Element;
import snownee.jade.api.ui.IElement;
import snownee.jade.impl.ui.TextElement;
import snownee.jade.overlay.OverlayRenderer;
import snownee.jade.overlay.WailaTickHandler;

import java.util.ArrayList;
import java.util.List;

import static com.dishanhai.gt_shanhai.integration.jade.provider.MillenniumJadeArt.GOLD;
import static com.dishanhai.gt_shanhai.integration.jade.provider.MillenniumJadeArt.IVORY;

/** A solar plate with a live instrument strip for the controller. Jade owns the remaining providers. */
final class MillenniumJadePanel extends Element {
    static final int MIN_WIDTH = 96;
    static final int ICON_WIDTH = 158;
    private static final String UI = "gt_shanhai.millennium.ui.";
    private static final String TELEMETRY = "gt_shanhai.tooltip.millennium.telemetry.";
    private static final String WORK = UI + "work.";
    private static final String READINGS = UI + "readings.";
    private static final ResourceLocation STRUCTURE = new ResourceLocation("gtceu", "multiblock_structure");
    private static final ResourceLocation MODE = new ResourceLocation("gtceu", "machine_mode");
    private static final ResourceLocation WORKABLE = new ResourceLocation("gtceu", "workable_provider");
    private static final ResourceLocation RECIPE = new ResourceLocation("gtceu", "recipe_logic_provider");
    private static final ResourceLocation CONTROL = new ResourceLocation("gtceu", "controllable_provider");
    private static final ResourceLocation LATENCY = new ResourceLocation("gtlcore", "tick_time_provider");
    private static final ResourceLocation MULTIPLIER = new ResourceLocation("gtlcore", "recipe_multiplier_provider");
    private static final List<String> GRADES = List.of("", "Ⅰ", "Ⅱ", "Ⅲ", "Ⅳ", "Ⅴ", "Ⅵ");
    private static final int INSET = 4;

    private record Text(int x, int y, float scale, FormattedCharSequence value, int color) {}
    private final List<Text> lines = new ArrayList<>();
    private final StringBuilder narration = new StringBuilder();
    private final Font font = Minecraft.getInstance().font;
    private final MillenniumJadeData.Reading reading;
    private final TooltipTheme theme;
    private final int right, headingEnd;
    private final int motif;
    private final boolean detailed, motion;
    private final int skyMotif;
    private final float intensity;
    private float scale = 1;
    private record Dot(int x, int y, int ink) {}
    private Dot status;
    private int y = 6, divider = -1, columnRule = -1, meter = -1, meterEnd, footerRule = -1, footerStar;

    MillenniumJadePanel(BlockAccessor block, MillenniumDossier dossier, int budget) {
        var options = ShanhaiUiClientConfig.SERIES_TOOLTIP.settings();
        var window = Minecraft.getInstance().getWindow();
        var base = ShanhaiTooltips.material(TooltipTypes.TELEMETRY, GOLD, window.getGuiScaledWidth(), window.getGuiScaledHeight());
        boolean contrast = UiPreferences.configured().highContrast();
        motion = IWailaConfig.get().getOverlay().getAnimation() && options.animated(false);
        intensity = contrast ? 0 : options.intensity() * options.opacity();
        skyMotif = dossier.jadeMotif();
        theme = contrast ? base : new TooltipTheme(
                Math.round(255 * options.opacity()) << 24 | 0x0e1b2c, 0xff445467, GOLD, base.shadow(), base.highlight(),
                IVORY, 0xffd4dfea, 0xffbacde0, 0xff718ca4, 0xffabdacc, 0xffffbd89, base.fault(),
                1, 1, base.padding(), base.gap(), base.minimumWidth(), base.maximumWidth(), base.enterMs(), base.exitMs());
        detailed = block.showDetails() || !options.compactJade();
        var tag = block.getServerData().getCompound(MillenniumJadeData.DATA);
        String dimension = block.getLevel().dimension().location().toString();
        reading = dossier.controller() ? MillenniumJadeData.read(tag, dimension) : null;
        var picked = block.getPickedResult();
        var name = picked.isEmpty() ? block.getBlock().getName() : picked.getHoverName();
        var series = Component.translatable("block.gt_shanhai.millennium_stars");
        var title = name;
        if (!dossier.controller() && !picked.hasCustomHoverName() && name.getStyle().isEmpty()
                && name.getSiblings().isEmpty() && name.getString().equals(block.getBlock().getName().getString())) {
            String part = MillenniumJadeLayout.partName(name.getString(), series.getString());
            if (!part.equals(name.getString())) title = Component.literal(part);
        }
        motif = options.proxy() && IWailaConfig.get().getOverlay().shouldShowIcon()
                && budget >= ICON_WIDTH && MillenniumJadeArt.available() ? skyMotif : -1;
        int preferred = dossier.controller() ? (detailed ? 254 : 214) : (detailed ? 208 : 198);
        right = Math.min(budget, preferred) - INSET;

        speak(name);
        heading(motif >= 0 ? 55 : INSET, title, dossier);
        headingEnd = y = Math.max(y, motif >= 0 ? 41 : 0);
        if (reading != null && reading.formed()) {
            if (table()) measurements(reading);
            else instruments(reading);
            if (reading.issue() != null) {
                paragraph(INSET, Component.translatable("gt_shanhai.production.reason." + reading.issue()), theme.warning());
            } else if (Boolean.FALSE.equals(reading.transmitter()) && (detailed || reading.hasBatch())) {
                paragraph(INSET, telemetry("no_transmitter"), theme.secondary());
            }
        } else if (!dossier.controller() && tag.contains("Port")) {
            var port = MillenniumJadeData.port(tag, dimension, String.valueOf(ForgeRegistries.BLOCKS.getKey(block.getBlock())));
            if (port != null) {
                Component state = telemetry(port.installed() ? "installed" : "detached");
                if (port.pairing() != null) state = summary(state, telemetry(port.pairing()));
                paragraph(INSET, state, "invalid_link".equals(port.pairing()) ? theme.warning()
                        : port.installed() ? theme.good() : theme.secondary());
            }
        }
        footer(dossier, title == name ? null : series);
        size = new Vec2(right + INSET, y + 1);
    }

    private void heading(int left, Component title, MillenniumDossier dossier) {
        var label = dossier.controller() ? Component.translatable(READINGS + (reading == null ? "pending" : reading.phase()))
                : dossier.subtitle();
        int ink = reading == null ? theme.secondary() : switch (reading.phase()) {
            case "working" -> theme.good();
            case "waiting", "awaiting_output", "suspended", "unformed" -> theme.warning();
            default -> theme.body();
        };
        int labelX = right - font.width(label);
        int span = labelX - left - (dossier.controller() ? 15 : 9);
        boolean inline = span >= font.width(title) * 1.2f;
        float zoom = fit(title, inline ? span : right - left, 1.55f);
        if (inline) {
            int labelY = y + Math.round(5 * (zoom - 1));
            put(labelX, labelY, label, ink, 1);
            if (dossier.controller()) status = new Dot(labelX - 6, labelY + 4, ink);
        }
        wrap(left, title, theme.title(), zoom);
        speak(label);
        if (!inline) wrap(left, label, ink, 1);
        y += 2;
        if (reading == null) {
            paragraph(left, dossier.purpose(), theme.body());
        } else {
            var mode = mode(reading.hasBatch() ? reading.batch() : reading.mode());
            if (reading.formed()) {
                speak(Component.translatable(READINGS + "formed"));
                var stage = Component.translatable(UI + "research.step." + reading.grade(), GRADES.get(reading.grade()));
                var caption = summary(stage, mode);
                if (!detailed && reading.rating() != null && reading.rating().fuel() != null) {
                    var route = summary(caption, route(reading.rating().fuel()));
                    if (font.width(route) <= right - left) caption = route;
                }
                paragraph(left, caption, theme.body());
            } else paragraph(left, mode, theme.body());
            if (reading.hasBatch() && reading.batch() != reading.mode()) {
                paragraph(left, Component.translatable(WORK + "mode_short", mode(reading.mode())), theme.secondary());
            }
        }
        y += 2;
    }

    private boolean table() {
        return detailed && reading != null && reading.formed() && (reading.rating() != null || reading.totals() != null);
    }

    private void footer(MillenniumDossier dossier, Component series) {
        if (meter < 0 || table()) {
            footerRule = y + 1;
            y += 7;
        }
        var inscription = dossier.inscription();
        var signature = series == null ? inscription : Component.translatable(READINGS + "summary", series, inscription);
        speak(inscription);
        Component hint = null;
        if (detailed) {
            hint = Component.translatable("gt_shanhai.tooltip.series.section.details");
            speak(hint);
        } else if (!JadeClient.showDetails.isUnbound()) {
            var key = JadeClient.showDetails.getTranslatedKeyMessage();
            hint = Component.translatable("gt_shanhai.tooltip.series.details_hint",
                    key.copy().withStyle(style -> style.withColor(theme.body() & 0xffffff)));
            speak(Component.translatable("gt_shanhai.star_lifter.jade.details_hint", key));
        }
        footerStar = y + 4;
        int start = INSET + 10;
        if (hint != null && start + font.width(signature) + 8 + font.width(hint) <= right) {
            put(right - font.width(hint), y, hint, theme.secondary(), 1);
            hint = null;
        }
        wrap(start, signature, GOLD, 1);
        if (hint != null) wrap(INSET, hint, theme.secondary(), 1);
        if (detailed && !table()) {
            y += 2;
            paragraph(INSET, dossier.details(), theme.body());
        }
    }

    private static Component telemetry(String key, Object... args) {
        return Component.translatable(TELEMETRY + key, args);
    }

    private static Component summary(Component first, Component second) {
        return Component.translatable(READINGS + "summary", first, second);
    }

    private static Component route(MillenniumFuel fuel) {
        return telemetry(fuel.wireless() ? "wireless" : "wired");
    }

    private static String grouped(long value) {
        return MillenniumWorkspaceKt.grouped(value);
    }

    private void instruments(MillenniumJadeData.Reading data) {
        if (data.power() == null && data.cwu() < 0 && !data.hasBatch()) return;
        divider = y;
        y += 6;
        int width = right - INSET;
        int batchX = INSET;
        int rowTop = y;
        if (data.power() != null || data.cwu() >= 0) {
            var energy = telemetry("power");
            var computation = telemetry("compute");
            var power = data.power() != null ? quantity("eut", MillenniumFuel.format(data.power())) : unknown();
            var compute = data.cwu() >= 0 ? quantity("cwu", grouped(data.cwu())) : unknown();
            var columns = MillenniumJadeLayout.columns(width, Math.max(font.width(energy), power.minimum()),
                    Math.max(font.width(computation), compute.minimum()), data.hasBatch() ? batchWidth(data.duration()) : 0);
            speak(Component.translatable("gt_shanhai.tooltip.millennium.output"));
            speak(power.full());
            speak(compute.full());
            if (columns.paired()) {
                int split = columns.computeOffset();
                int first = split - MillenniumJadeLayout.GAP;
                int second = columns.outputWidth() - split;
                put(INSET, y, energy, theme.secondary(), 1);
                put(INSET + split, y, computation, theme.secondary(), 1);
                y += 12;
                float zoom = Math.min(power.fit(first), compute.fit(second));
                drawQuantity(INSET, power, GOLD, zoom);
                drawQuantity(INSET + split, compute, theme.title(), zoom);
                y += Math.round(9 * zoom) + 4;
            } else {
                pair(energy, power.full(), GOLD);
                pair(computation, compute.full(), theme.title());
            }
            if (columns.inlineBatch()) {
                batchX += columns.batchOffset();
                columnRule = batchX - MillenniumJadeLayout.GUTTER / 2;
            }
        }
        if (!data.hasBatch()) return;
        int end = y;
        if (batchX != INSET) y = rowTop;
        if (batchX == INSET && batchLine(data)) return;
        batch(data, batchX);
        y = Math.max(y, end);

        var remaining = telemetry("remaining", grouped(data.remaining()));
        meterEnd = right - 2;
        int reserve = font.width(telemetry("remaining", grouped(data.duration())));
        if (width >= reserve + 58) {
            meterEnd -= reserve + 6;
            put(right - font.width(remaining), y, remaining, theme.body(), 1);
        } else wrap(INSET, remaining, theme.body(), 1);
        meter = y + 4;
        y += 14;
    }

    private int batchWidth(int duration) {
        String count = grouped(duration);
        return Math.max(font.width(Component.translatable(WORK + "progress", count, count)),
                font.width(Component.translatable(WORK + "batch")) + 5 + font.width(Component.translatable(WORK + "percent", "100.0")));
    }

    private void batch(MillenniumJadeData.Reading data, int x) {
        var label = Component.translatable(WORK + "batch");
        var progress = Component.translatable(WORK + "progress", grouped(data.progress()), grouped(data.duration()));
        var percent = Component.translatable(WORK + "percent", data.percent());
        narrateBatch(data, label, progress, percent);
        int percentX = right - font.width(percent);
        if (x + font.width(label) + 5 <= percentX) {
            put(x, y, label, theme.secondary(), 1);
            put(percentX, y, percent, GOLD, 1);
            y += 12;
        } else wrap(x, summary(label, percent), GOLD, 1);
        if (x != INSET) y += 3;
        wrap(x, progress, theme.body(), 1);
    }

    private void narrateBatch(MillenniumJadeData.Reading data, Component label, Component progress, Component percent) {
        speak(label);
        // A changing count restarts Jade's automatic narration before the rest of the panel can be read.
        if (!IWailaConfig.get().getGeneral().shouldEnableTextToSpeech()) {
            speak(percent);
            speak(progress);
            speak(telemetry("remaining", grouped(data.remaining())));
        }
    }

    // Reserve both counters at the duration's width to keep the row stable between ticks.
    private boolean batchLine(MillenniumJadeData.Reading data) {
        var label = Component.translatable(WORK + "batch");
        var percent = Component.translatable(WORK + "percent", data.percent());
        var count = grouped(data.duration());
        var progress = Component.translatable(WORK + "progress", grouped(data.progress()), count);
        var remaining = telemetry("remaining", grouped(data.remaining()));
        int pct = INSET + font.width(label) + 5;
        int start = pct + font.width(Component.translatable(WORK + "percent", "100.0"));
        int stop = right - font.width(telemetry("remaining", count));
        int span = font.width(Component.translatable(WORK + "progress", count, count));
        if (stop - start < span + 10) return false;
        narrateBatch(data, label, progress, percent);
        put(INSET, y, label, theme.secondary(), 1);
        put(pct, y, percent, GOLD, 1);
        put((start + stop - font.width(progress)) / 2, y, progress, theme.title(), 1);
        put(right - font.width(remaining), y, remaining, theme.body(), 1);
        meterEnd = right - 2;
        meter = y + 15;
        y += 23;
        return true;
    }

    private void pair(Component label, Component value, int ink) {
        if (font.width(label) + 6 + font.width(value) <= right - INSET) {
            put(INSET, y, label, theme.secondary(), 1);
            put(right - font.width(value), y, value, ink, 1);
            y += 12;
        } else {
            wrap(INSET, label, theme.secondary(), 1);
            wrap(INSET, value, ink, 1);
        }
    }

    private record Row(Component label, Component energy, Component compute) {}

    /** Compare measured and nominal values on the same two right-aligned axes. */
    private void measurements(MillenniumJadeData.Reading data) {
        divider = y;
        y += 5;
        var rows = new ArrayList<Row>(3);
        var rating = data.rating();
        var totals = data.totals();
        if (data.power() != null || data.cwu() >= 0) {
            rows.add(new Row(Component.translatable("gt_shanhai.tooltip.millennium.output"),
                    data.power() == null ? unknown().full() : Component.translatable(WORK + "eut", MillenniumFuel.format(data.power())),
                    data.cwu() < 0 ? unknown().full() : Component.translatable(WORK + "cwu", grouped(data.cwu()))));
        }
        if (rating != null) {
            rows.add(new Row(telemetry("rated"), Component.translatable(WORK + "eut", MillenniumFuel.format(rating.power())),
                    Component.translatable(WORK + "cwu", grouped(rating.cwu()))));
        }
        Row history = null;
        if (totals != null) {
            history = new Row(telemetry("window", totals.ticks()), Component.translatable(WORK + "eu", MillenniumFuel.format(totals.energy())),
                    telemetry("cwu", MillenniumFuel.format(totals.computation())));
            rows.add(history);
        }
        int labelWidth = 0, powerWidth = 0, computeWidth = 0;
        for (var row : rows) {
            labelWidth = Math.max(labelWidth, font.width(row.label()));
            powerWidth = Math.max(powerWidth, font.width(row.energy()));
            computeWidth = Math.max(computeWidth, font.width(row.compute()));
        }
        int available = right - INSET - labelWidth;
        float zoom = Math.clamp((available - 16f) / Math.max(1, powerWidth + computeWidth), 1f, 1.25f);
        int gap = (available - Math.round((powerWidth + computeWidth) * zoom)) / 2;
        int axis = right - Math.round(computeWidth * zoom) - gap;
        for (var row : rows) {
            if (row != history || !IWailaConfig.get().getGeneral().shouldEnableTextToSpeech()) {
                speak(row.label());
                speak(row.energy());
                speak(row.compute());
            }
            if (gap >= 5) {
                boolean live = row == rows.getFirst() && (data.power() != null || data.cwu() >= 0);
                float size = live ? zoom : 1;
                put(INSET, y + Math.round((size - 1) * 7), row.label(), live ? theme.title() : theme.secondary(), 1);
                put(axis - Math.round(font.width(row.energy()) * size), y, row.energy(), live ? GOLD : theme.body(), size);
                put(right - Math.round(font.width(row.compute()) * size), y, row.compute(), live ? theme.title() : theme.body(), size);
                y += Math.round(9 * size) + (live ? 4 : 3);
            } else {
                wrap(INSET, row.label(), theme.secondary(), 1);
                wrap(INSET, summary(row.energy(), row.compute()), theme.body(), 1);
            }
        }
        if (data.hasBatch()) {
            y += 3;
            if (!batchLine(data)) {
                batch(data, INSET);
                paragraph(INSET, telemetry("remaining", grouped(data.remaining())), theme.body());
                meterEnd = right - 2;
                meter = y + 3;
                y += 12;
            }
        }
        if (rating != null && rating.fuel() != null) {
            var fuel = rating.fuel();
            var material = telemetry("fuel", GRADES.get(fuel.tier()), MillenniumWorkspaceKt.materialName(fuel));
            var strategy = Component.translatable("gt_shanhai.production." + fuel.strategy(data.duration()));
            var settings = summary(strategy, route(fuel));
            speak(material);
            speak(settings);
            pair(material, settings, theme.body());
        }
    }

    private Quantity unknown() {
        var value = Component.translatable(WORK + "unknown");
        return new Quantity(value, value, null, font.width(value), 0);
    }

    // Split only translations beginning with the displayed number. Other locales keep the entire phrase.
    private record Quantity(Component full, Component value, Component unit, int digits, int suffix) {
        int minimum() { return digits + suffix; }
        float fit(int width) { return Math.min(1.45f, (width - suffix) / (float) Math.max(1, digits)); }
    }

    private Quantity quantity(String key, String number) {
        var full = Component.translatable(WORK + key, number);
        String text = full.getString();
        if (!text.startsWith(number)) return new Quantity(full, full, null, font.width(full), 0);
        var unit = Component.literal(text.substring(number.length()).replace('\u00a0', ' ').strip());
        return new Quantity(full, Component.literal(number), unit, font.width(number), font.width(unit) + 3);
    }

    private void drawQuantity(int x, Quantity q, int ink, float zoom) {
        put(x, y, q.value(), ink, zoom);
        if (q.unit() != null) {
            put(x + Math.round(q.digits() * zoom) + 3, y + Math.round(8 * (zoom - 1)), q.unit(), theme.secondary(), 1);
        }
    }

    private static Component mode(int value) {
        return Component.translatable(switch (value) {
            case 0 -> WORK + "generation";
            case 1 -> WORK + "synthesis";
            default -> "gt_shanhai.millennium.compute.output";
        });
    }

    void replaceReadings(ITooltip tooltip) {
        // Leave faults, material requirements and third-party actions in place even in the short view.
        if (!detailed && !JadeClient.showDetails.isUnbound()) {
            tooltip.remove(Identifiers.CORE_DISTANCE);
            tooltip.remove(LATENCY);
            tooltip.remove(MULTIPLIER);
        } else {
            alignDiagnostics(tooltip);
        }
        if (reading == null) return;
        tooltip.remove(STRUCTURE);
        tooltip.remove(MODE);
        if (reading.phase().equals("suspended")) removeDuplicate(tooltip, CONTROL, "gtceu.top.working_disabled");
        if (reading.issue() != null) {
            switch (reading.issue()) {
                case "missing" -> removeDuplicate(tooltip, RECIPE, "gtceu.recipe.fail.Input");
                case "output" -> removeDuplicate(tooltip, RECIPE, "gtceu.recipe.fail.Output");
                case "voltage" -> removeDuplicate(tooltip, RECIPE, "gtceu.recipe.fail.voltage.tier");
            }
        }
        if (reading.hasBatch()) {
            tooltip.remove(WORKABLE);
            tooltip.remove(Identifiers.UNIVERSAL_PROGRESS);
        }
    }

    /** Only suppress a single matching translation. GTL can also supply material names or unrelated diagnostics. */
    private static void removeDuplicate(ITooltip tooltip, ResourceLocation provider, String key) {
        var parts = tooltip.get(provider);
        if (parts.size() == 1 && parts.getFirst() instanceof TextElement element
                && element.text instanceof Component message && matchesMessage(message, key)) tooltip.remove(provider);
    }

    static boolean matchesMessage(Component message, String key) {
        if (!message.getSiblings().isEmpty() || !(message.getContents() instanceof TranslatableContents text)) return false;
        if (text.getKey().equals("gtceu.recipe.fail.reason") && text.getArgs().length == 1
                && text.getArgs()[0] instanceof Component cause && cause.getSiblings().isEmpty()
                && cause.getContents() instanceof TranslatableContents detail) text = detail;
        return text.getKey().equals(key) && text.getArgs().length == 0;
    }

    /** Keep native elements, tags and narration. Leave long or specially aligned rows to Jade. */
    private void alignDiagnostics(ITooltip tooltip) {
        var tags = List.of(Identifiers.CORE_DISTANCE, LATENCY, MULTIPLIER);
        var row = new ArrayList<IElement>();
        float width = 0;
        for (var tag : tags) {
            var group = tooltip.get(tag);
            if (group.isEmpty()) continue;
            int gap = row.isEmpty() ? INSET : 7;
            row.add(tooltip.getElementHelper().spacer(gap, 0));
            width += gap;
            for (var part : group) {
                if (part.getAlignment() != IElement.Align.LEFT) return;
                width += part.getCachedSize().x;
                if (width > right) return;
                row.add(part);
            }
        }
        if (!row.isEmpty()) {
            tags.forEach(tooltip::remove);
            tooltip.add(0, row);
        }
    }

    private void speak(Component value) { narration.append(value.getString()).append('\n'); }

    private void put(int x, int top, Component value, int color, float zoom) {
        lines.add(new Text(x, top, zoom, value.getVisualOrderText(), color));
    }

    private void paragraph(int x, Component text, int ink) {
        speak(text);
        wrap(x, text, ink, 1);
    }

    private float fit(Component text, int width, float preferred) {
        return Math.clamp(width / (float) Math.max(1, font.width(text)), 1, preferred);
    }

    private void wrap(int x, Component text, int ink, float zoom) {
        for (var line : font.split(text, right - x)) {
            lines.add(new Text(x, y, zoom, line, ink));
            y += Math.round(9 * zoom) + 3;
        }
    }

    @Override public Vec2 getSize() { return size; }
    @Override public String getMessage() { return narration.toString().stripTrailing(); }

    // Jade 11.13 invokes the before-render callback in screen coordinates, before applying the real scale.
    static float place(ITooltip tooltip, GuiGraphics g, Rect2i area, float scale) {
        var renderer = WailaTickHandler.instance().tooltipRenderer;
        var measured = area;
        if (renderer != null && renderer.getTooltip() == tooltip) {
            // Jade draws the new text immediately even while its frame is still growing from the previous block.
            measured = renderer.getRealRect();
            area.setWidth(measured.getWidth());
            area.setHeight(measured.getHeight());
            scale = renderer.getRealScale();
        }
        var anchor = new Rect(measured.getX(), measured.getY(), area.getWidth(), area.getHeight());
        var placed = MillenniumJadeLayout.place(anchor, PlayerInfoHudBounds.visible(), g.guiWidth(), g.guiHeight());
        area.setX(placed.x());
        area.setY(placed.y());
        return scale;
    }

    void background(ITooltip tooltip, GuiGraphics g, Rect2i area) {
        scale = place(tooltip, g, area, scale);
        var pose = g.pose();
        pose.pushPose();
        try {
            pose.translate(area.getX(), area.getY(), Minecraft.getInstance().screen == null ? 1 : 100);
            pose.scale(scale, scale, 1);
            int w = Math.round(area.getWidth() / scale), h = Math.round(area.getHeight() / scale);
            TooltipSurface.panel(g, new Rect(0, 0, w, h), theme, OverlayRenderer.alpha);
            MillenniumJadeArt.sky(g, w, h, skyMotif, motion, intensity * OverlayRenderer.alpha);
        } finally {
            pose.popPose();
        }
    }

    @Override
    public void render(GuiGraphics g, float x, float top, float rightEdge, float bottom) {
        var pose = g.pose();
        float[] previous = OverlayRenderer.alpha < 1 ? RenderSystem.getShaderColor().clone() : null;
        pose.pushPose();
        try {
            if (previous != null) g.setColor(previous[0], previous[1], previous[2], previous[3] * OverlayRenderer.alpha);
            pose.translate(Math.round(x), Math.round(top), 0);
            if (motif >= 0) {
                MillenniumJadeArt.draw(g, motif, 25, headingEnd * .5f, motion, OverlayRenderer.alpha);
            }
            var pen = StellarEngineeringArt.vector(g);
            if (status != null) pen.diamond(status.x(), status.y(), 2, status.ink());
            if (divider >= 0) pen.line(INSET, divider, right, divider, theme.edge(), .75f);
            if (columnRule >= 0) pen.line(columnRule, divider + 6, columnRule, meter - 7, theme.edge(), .7f);
            if (meter >= 0) MillenniumJadeArt.scale(pen, INSET + 2, meterEnd, meter,
                    reading.progress() / (float) reading.duration(), theme.muted());
            if (footerRule >= 0) pen.line(INSET, footerRule, right, footerRule, theme.edge(), .7f);
            pen.diamond(INSET + 3, footerStar, 2.6f, GOLD);
            pen.diamond(INSET + 3, footerStar, 1.2f, theme.background());
            g.flush();
            for (var line : lines) {
                pose.pushPose();
                pose.translate(line.x(), line.y(), 0);
                pose.scale(line.scale(), line.scale(), 1);
                g.drawString(font, line.value(), 0, 0, line.color(), false);
                pose.popPose();
            }
        } finally {
            if (previous != null) g.setColor(previous[0], previous[1], previous[2], previous[3]);
            pose.popPose();
        }
    }
}
