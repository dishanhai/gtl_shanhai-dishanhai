// Author: dishanhai
package com.dishanhai.gt_shanhai.client.gui.tooltip;

import com.dishanhai.gt_shanhai.client.branding.BrandClient;
import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.gui.ShanhaiTooltips;
import com.dishanhai.gt_shanhai.client.gui.starlifter.StarLifterTooltip;
import com.dishanhai.gt_shanhai.client.gui.tooltip.SeriesTooltipCatalog.Device;
import com.dishanhai.gt_shanhai.client.gui.tooltip.SeriesTooltipCatalog.Level;
import com.dishanhai.gt_shanhai.client.gui.tooltip.SeriesTooltipCatalog.Style;
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences;
import com.dishanhai.sh_better_ui.client.gui.tooltip.TooltipSurface;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipTheme;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipTypes;
import com.mojang.datafixers.util.Either;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.minecraftforge.client.event.RenderTooltipEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

import static com.dishanhai.gt_shanhai.client.gui.tooltip.SeriesTooltipCatalog.TEXT;

/** Composes native components on the shared UUK surface. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class SeriesTooltips {
    private static final int MAX_HEADER_LAYOUTS = 32;
    private static final java.util.Map<HeaderKey, HeaderText> HEADER_LAYOUTS =
            new java.util.LinkedHashMap<>(MAX_HEADER_LAYOUTS, .75f, true) {
                @Override protected boolean removeEldestEntry(java.util.Map.Entry<HeaderKey, HeaderText> entry) {
                    return size() > MAX_HEADER_LAYOUTS;
                }
            };

    private SeriesTooltips() {}

    @SubscribeEvent
    public static void register(RegisterClientTooltipComponentFactoriesEvent event) {
        event.register(Header.class, row -> row);
        event.register(SectionHeading.class, row -> row);
    }

    static void clearLayouts() { HEADER_LAYOUTS.clear(); }

    public static void compose(RenderTooltipEvent.GatherComponents event, Device device, TooltipTheme theme) {
        var content = event.getTooltipElements();
        if (content.isEmpty() || StarLifterTooltip.hasDossier(event.getItemStack())
                && ShanhaiUiClientConfig.SERIES_TOOLTIP.settings().themed()) return;
        var first = content.getFirst();
        var title = first.left().orElse(null);
        if (!(title instanceof Component name)) return;
        var options = ShanhaiUiClientConfig.SERIES_TOOLTIP.settings();
        var font = Minecraft.getInstance().font;
        int width = width(theme, event.getScreenWidth());
        if (event.getMaxWidth() > 0) width = Math.min(width, event.getMaxWidth());
        width = Math.min(width, tierWidth(device.level()));
        var model = SeriesTooltipContent.compose(device, content.subList(1, content.size()), options.themed());
        content.clear();
        if (options.themed()) {
            var registration = event.getItemStack().getItem();
            var header = header(font, device.style(), device.art(), device.level(),
                    name.copy().withStyle(ChatFormatting.BOLD), device.english(registration), device.classification(), device.identity(),
                    width, event.getScreenHeight(), theme, ShanhaiTooltips.hasJeiHover(), false);
            content.add(Either.right(header));
            event.setMaxWidth(width);
        } else {
            content.add(first);
            content.add(Either.left(device.classification()));
        }
        for (var section : SeriesTooltipContent.Section.values()) {
            var group = model.rows(section);
            if (options.themed() && section == SeriesTooltipContent.Section.ACTION) {
                addBindings(content, font, width, theme);
            }
            if (group.isEmpty()) continue;
            if (options.themed() && (section == SeriesTooltipContent.Section.ENGINEERING
                    || section == SeriesTooltipContent.Section.TOPOLOGY)) {
                String key = section == SeriesTooltipContent.Section.ENGINEERING ? "details" : "membership";
                var label = Component.translatable(TEXT + "section." + key);
                for (var line : font.split(label, Math.max(1, width - 5))) {
                    content.add(Either.right(new SectionHeading(line, theme.secondary())));
                }
            }
            if (options.themed() && section == SeriesTooltipContent.Section.CREDIT) {
                for (var row : group) {
                    content.add(row.mapLeft(text -> text instanceof Component line
                            ? line.copy().withStyle(style -> style.withColor(device.style().light() & 0xffffff)) : text));
                }
            } else content.addAll(group);
        }
    }

    static int tierWidth(Level level) {
        return switch (level) {
            case T0 -> 148;
            case T1 -> 176;
            case T2 -> 212;
            case T3 -> 288;
        };
    }

    private static void addBindings(List<Either<FormattedText, TooltipComponent>> content,
                                    Font font, int width, TooltipTheme theme) {
        var details = SeriesTooltipInput.detailsBound() ? binding(theme, SeriesTooltipInput.detailsCap(),
                "details", SeriesTooltipInput.details()) : null;
        var structure = SeriesTooltipInput.topologyBound() ? binding(theme, SeriesTooltipInput.topologyCap(),
                "membership", SeriesTooltipInput.topology()) : null;
        if (details != null && structure != null) {
            var combined = Component.empty().append(details).append("   ").append(structure);
            if (font.width(combined) <= width) {
                content.add(Either.left(combined));
                return;
            }
        }
        if (details != null) content.add(Either.left(details));
        if (structure != null) content.add(Either.left(structure));
    }

    private static Component binding(TooltipTheme theme, Component cap, String label, boolean held) {
        return Component.empty().append(cap).append(" ").append(Component.translatable(TEXT + "section." + label))
                .withStyle(style -> style.withColor((held ? theme.title() : theme.secondary()) & 0xffffff));
    }

    static int width(TooltipTheme theme, int viewportWidth) {
        return Math.max(1, Math.min(theme.maximumWidth(), viewportWidth - TooltipSurface.SAFE_MARGIN * 2) - theme.padding() * 2);
    }

    public static TooltipTheme material(Style style, int width, int height) {
        return material(style, TooltipTypes.TECHNOLOGY, width, height);
    }

    public static TooltipTheme material(Style style, TooltipTypes.Type type, int width, int height) {
        return material(type, style.accent(), style.backdrop(), width, height);
    }

    static TooltipTheme material(TooltipTypes.Type type, int accent, int background, int width, int height) {
        var opts = ShanhaiUiClientConfig.SERIES_TOOLTIP.settings();
        var base = ShanhaiTooltips.material(type, accent, width, height);
        int max = Math.max(1, Math.min(Math.min(opts.width(), base.maximumWidth()), width * 65 / 100));
        if (!opts.themed() || UiPreferences.configured().highContrast()) return narrow(base, base.background(), max);
        int backdrop = Math.round(255 * opts.opacity()) << 24 | background;
        int edge = net.minecraft.util.FastColor.ARGB32.lerp(.36f, accent, 0xff26394d);
        return new TooltipTheme(backdrop, edge, base.accent(), base.shadow(), base.highlight(), base.title(),
                base.body(), base.secondary(), base.muted(), base.good(), base.warning(), base.fault(), base.border(),
                Math.max(base.cut(), 4), base.padding(), base.gap(), Math.min(base.minimumWidth(), max), max, 110, 80);
    }

    private static TooltipTheme narrow(TooltipTheme base, int background, int max) {
        return new TooltipTheme(background, base.edge(), base.accent(), base.shadow(), base.highlight(), base.title(),
                base.body(), base.secondary(), base.muted(), base.good(), base.warning(), base.fault(), base.border(),
                base.cut(), base.padding(), base.gap(), Math.min(base.minimumWidth(), max), max, 110, 80);
    }

    public static ClientTooltipComponent collectionHeader(Font font, Style style, Component title,
                                                           Component description, int width, int height, TooltipTheme theme) {
        return header(font, style, style.path() + "/series", Level.T2, title, null, description, null,
                width, height, theme, true, true);
    }

    public static void component(GuiGraphics g, Font font, List<Component> lines, int x, int y,
                                 String series, TooltipTypes.Type type) {
        if (lines.isEmpty()) return;
        if (!ShanhaiUiClientConfig.SERIES_TOOLTIP.settings().themed()) {
            g.renderComponentTooltip(font, lines, x, y);
            return;
        }
        var style = SeriesTooltipCatalog.style(series);
        var theme = material(style, g.guiWidth(), g.guiHeight());
        int width = width(theme, g.guiWidth());
        var rows = new ArrayList<ClientTooltipComponent>();
        rows.add(header(font, style, style.path() + "/series", Level.T0, lines.getFirst(), null,
                Component.translatable(TEXT + (type.equals(TooltipTypes.DIAGNOSTIC) ? "diagnostic" : "component")),
                null, Math.min(width, 160), g.guiHeight(), theme, false, false));
        for (var line : lines.subList(1, lines.size())) {
            for (var wrapped : font.split(line, width)) rows.add(ClientTooltipComponent.create(wrapped));
        }
        if (!draw(g, font, rows, x, y, DefaultTooltipPositioner.INSTANCE, theme)) {
            g.renderComponentTooltip(font, lines, x, y);
        }
    }

    private static Header header(Font font, Style style, String art, Level level, Component title, Component english,
                                 Component category, Component identity, int width, int guiHeight,
                                 TooltipTheme theme, boolean jei, boolean collection) {
        int desiredArt = switch (level) {
            case T0 -> 27;
            case T1 -> 32;
            case T2 -> collection ? 44 : 52;
            case T3 -> Math.max(58, Math.min(94, (guiHeight - 190) * 2));
        };
        int artWidth = Math.min(desiredArt, width - 79);
        if (artWidth < 23 || !ShanhaiUiClientConfig.SERIES_TOOLTIP.settings().proxy()) artWidth = 0;
        int labelWidth = Math.max(1, width - artWidth - 6);
        HeaderText layout;
        try (var profile = StarLifterProfile.begin("Tooltip.Layout", false)) {
            var department = collection && style.mark() == com.dishanhai.gt_shanhai.common.branding.BrandRegistry.GROUP
                    ? Component.translatable(style.series().getKey() + ".department") : style.department();
            var key = new HeaderKey(font, Language.getInstance(), department, title, english, category, identity, labelWidth);
            layout = HEADER_LAYOUTS.computeIfAbsent(key, unused -> new HeaderText(
                    font.split(key.department(), Math.max(1, labelWidth - 14)), font.split(key.title(), labelWidth),
                    split(font, key.english(), labelWidth), split(font, key.label(), labelWidth), split(font, key.identity(), labelWidth)));
        }
        int textHeight = (layout.department().size() + layout.title().size() + layout.english().size()
                + layout.label().size() + layout.identity().size()) * font.lineHeight + 2;
        int height = Math.max(textHeight + (collection ? 11 : 7), artWidth * 3 / 4 + 6);
        return new Header(style, art, level, theme, layout, width, height, artWidth, jei, collection);
    }

    private static List<FormattedCharSequence> split(Font font, Component text, int width) {
        return text == null ? List.of() : font.split(text, width);
    }

    public static boolean item(RenderTooltipEvent.Pre event, Device device, TooltipTheme theme) {
        return item(event, device.id(), theme);
    }

    static boolean item(RenderTooltipEvent.Pre event, ResourceLocation id, TooltipTheme theme) {
        var graphics = event.getGraphics();
        var exclusions = ShanhaiTooltips.exclusions(Minecraft.getInstance().screen, graphics.guiWidth(), graphics.guiHeight());
        var rows = SeriesTooltipPages.visible(event, id, theme, exclusions);
        try (var profile = StarLifterProfile.begin("Tooltip.Composition", false)) {
            return TooltipSurface.renderNative(graphics, event.getFont(), rows, graphics.guiWidth(), graphics.guiHeight(),
                    event.getX(), event.getY(), event.getTooltipPositioner(), theme, exclusions);
        }
    }

    public static boolean draw(GuiGraphics g, Font font, List<ClientTooltipComponent> rows, int x, int y,
                                ClientTooltipPositioner positioner,
                                TooltipTheme theme) {
        try (var profile = StarLifterProfile.begin("Tooltip.Composition", false)) {
            return TooltipSurface.renderNative(g, font, rows, g.guiWidth(), g.guiHeight(), x, y,
                    positioner, theme, ShanhaiTooltips.exclusions(Minecraft.getInstance().screen, g.guiWidth(), g.guiHeight()));
        }
    }

    private record HeaderKey(Font font, Language language, Component department, Component title, Component english,
                             Component label, Component identity, int width) {}
    private record HeaderText(List<FormattedCharSequence> department, List<FormattedCharSequence> title,
                              List<FormattedCharSequence> english, List<FormattedCharSequence> label,
                              List<FormattedCharSequence> identity) {}

    record SectionHeading(FormattedCharSequence label, int color) implements ClientTooltipComponent, TooltipComponent {
        @Override public int getWidth(Font font) { return font.width(label) + 5; }
        @Override public int getHeight() { return 12; }
        @Override public void renderImage(Font font, int x, int y, GuiGraphics graphics) {
            graphics.fill(x, y + 3, x + 2, y + 10, color);
            graphics.drawString(font, label, x + 4, y + 2, color, false);
        }
    }

    private record Header(Style style, String art, Level level, TooltipTheme theme, HeaderText layout,
                          int width, int height, int artwork, boolean jei, boolean collection) implements ClientTooltipComponent, TooltipComponent {
        @Override public int getWidth(Font font) { return width; }
        @Override public int getHeight() { return height; }

        @Override
        public void renderImage(Font font, int x, int y, GuiGraphics g) {
            var options = ShanhaiUiClientConfig.SERIES_TOOLTIP.settings();
            long now = Util.getMillis();
            boolean animated = options.animated(jei);
            var motion = SeriesTooltipMotion.show(style.path(), style.accent(), art, x, y, width, getHeight(),
                    artwork, jei, animated && options.entrance(), now);
            g.enableScissor(x, y, x + width, y + getHeight());
            try {
                try (var profile = StarLifterProfile.begin("Tooltip.Effects", false)) {
                    g.fill(x, y, x + width, y + getHeight() - 4, 0x60050812);
                    g.fill(x, y + getHeight() - 4, x + width, y + getHeight() - 3, 0x55536d87);
                    if (options.frame() && options.intensity() > 0) {
                        int trace = Math.max(1, Math.round(width * motion.entrance()));
                        int alpha = Math.round(75 * options.intensity());
                        int accent = net.minecraft.util.FastColor.ARGB32.lerp(motion.seriesMix(), motion.previousAccent(), style.accent());
                        g.fill(x, y + getHeight() - 4, x + trace, y + getHeight() - 3,
                                alpha << 24 | accent & 0x00ffffff);
                        int expanded = Math.round((width - 14) * motion.expansion());
                        if (expanded > 0) g.fill(x + 14, y, x + 14 + expanded, y + 1, alpha << 24 | accent & 0xffffff);
                    }
                }
                if (artwork > 0) {
                    boolean depth = options.quality() == SeriesTooltipOptions.Quality.THREE_DIMENSIONAL;
                    boolean light = options.quality() == SeriesTooltipOptions.Quality.LIGHT
                            || options.quality() == SeriesTooltipOptions.Quality.ADAPTIVE && artwork < 50;
                    float activity = light ? .72f : 1;
                    float fade = (.68f + .32f * motion.entrance()) * (.72f + .28f * motion.seriesMix());
                    int artX = x + width - artwork;
                    g.enableScissor(artX, y, x + width, y + getHeight() - 4);
                    try {
                        SeriesTooltipArt.draw(g, art, style.backgroundArt(), artX, y + 1,
                                artwork, getHeight() - 6, animated ? now / 1000.0 : 0, activity, fade,
                                options.intensity() * (level == Level.T0 ? .16f : .39f), depth);
                    } finally {
                        g.disableScissor();
                    }
                }
                BrandClient.draw(g, style.mark(), x + 1, y + 2, 11);
                try (var profile = StarLifterProfile.begin("Tooltip.Text", false)) {
                    int line = lines(g, font, layout.department(), x + 15, y + 2, theme.secondary()) + 2;
                    line = lines(g, font, layout.title(), x, line + (collection ? 2 : 0), theme.title());
                    line = lines(g, font, layout.english(), x, line, theme.secondary());
                    line = lines(g, font, layout.label(), x, line + (collection ? 2 : 0), collection ? theme.body() : style.light());
                    lines(g, font, layout.identity(), x, line, theme.secondary());
                }
            } finally {
                g.disableScissor();
            }
        }

        private static int lines(GuiGraphics g, Font font, List<FormattedCharSequence> rows, int x, int y, int color) {
            for (var text : rows) {
                g.drawString(font, text, x, y, color, false);
                y += font.lineHeight;
            }
            return y;
        }
    }
}
