// Author: dishanhai
package com.dishanhai.gt_shanhai.client.gui.tooltip;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.gui.ShanhaiTooltips;
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftArt;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences;
import com.dishanhai.sh_better_ui.client.gui.tooltip.TooltipSurface;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipPositionResolver;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipPositionResolver.Rect;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipTheme;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipTypes;
import com.mojang.datafixers.util.Either;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.ForgeHooksClient;
import net.minecraftforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.minecraftforge.client.event.RenderTooltipEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.Vector2i;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** The inventory describes the blueprint. Live observations are available only at a placed part. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class HelioliftTooltip {
    private static final String TEXT = "gt_shanhai.heliolift.tooltip.";
    private static final Tier[] TIERS = Tier.values();
    private static final int CELL_INSET = 3, CELL_GAP = 2;

    private HelioliftTooltip() {}

    @SubscribeEvent
    public static void register(RegisterClientTooltipComponentFactoriesEvent event) {
        event.register(Header.class, row -> row);
        event.register(Quantities.class, row -> row);
    }

    public static Component description(String material) {
        return Component.translatable("gt_shanhai.heliolift.part." + material);
    }

    /** Fold panel variants once, on the first inspection. Never scan a world from an item tooltip. */
    private static final class Blueprints {
        static final Map<String, int[]> COUNTS = index();

        private static Map<String, int[]> index() {
            var counts = new HashMap<String, int[]>();
            for (Tier tier : TIERS) {
                var layout = HelioliftLayout.of(tier);
                for (int i = 0; i < layout.size(); i++) {
                    counts.computeIfAbsent(layout.material(i), unused -> new int[TIERS.length])[tier.ordinal()]++;
                }
            }
            return Map.copyOf(counts);
        }
    }

    public static int count(String material, Tier tier) {
        var counts = Blueprints.COUNTS.get(material);
        return counts == null ? 0 : counts[tier.ordinal()];
    }

    private static final class Stations {
        static final Map<String, Integer> BASE = index(HelioliftLayout.unified());
        static final Map<String, Integer> EXPANDED = index(HelioliftLayout.expanded());

        private static Map<String, Integer> index(HelioliftLayout layout) {
            var counts = new HashMap<String, Integer>();
            for (int i = 0; i < layout.buildSize(); i++) counts.merge(layout.material(i), 1, Integer::sum);
            return Map.copyOf(counts);
        }
    }

    /** Nominal panel quantities, before the builder replaces service panels with GT parts. */
    public static int count(String material, HelioliftLayout layout) {
        if (!layout.universal()) return count(material, layout.tier());
        return (layout == HelioliftLayout.expanded() ? Stations.EXPANDED : Stations.BASE).getOrDefault(material, 0);
    }

    @Nullable
    static Tier specificTier(String material) {
        Tier only = null;
        for (Tier tier : TIERS) {
            if (count(material, tier) == 0) continue;
            if (only != null) return null;
            only = tier;
        }
        return only;
    }

    private static TooltipTheme theme(@Nullable Tier tier, int width, int height) {
        return SeriesTooltips.material(TooltipTypes.ARCHIVE, HelioliftArt.accent(tier), 0x0b1022, width, height);
    }

    /** Exclude sidebars before Forge wraps text. Reserve the slot frame, not just the pointer pixel. */
    record SlotLayout(Rect slot, Rect area, List<Rect> exclusions) {
        static SlotLayout of(Rect slot, Rect viewport, List<Rect> exclusions) {
            int left = viewport.x(), right = viewport.right();
            for (Rect rect : exclusions) {
                if (rect.height() < viewport.height() / 2 || rect.intersection(viewport) == 0) continue;
                if (rect.right() <= slot.x()) left = Math.max(left, rect.right());
                if (rect.x() >= slot.right()) right = Math.min(right, rect.x());
            }
            return new SlotLayout(slot, new Rect(left, viewport.y(), right - left, viewport.height()), exclusions);
        }

        TooltipTheme fit(TooltipTheme base) {
            int room = Math.max(slot.x() - area.x(), area.right() - slot.right()) - 4;
            // In extremely tight spaces let UUK consider above/below instead of splitting words into letters.
            int width = Math.min(base.maximumWidth(), room >= 74 ? room : area.width());
            if (width >= base.maximumWidth() || width < 74) return base;
            int pad = Math.min(base.padding(), width < 180 ? 5 : 8);
            return new TooltipTheme(base.background(), base.edge(), base.accent(), base.shadow(), base.highlight(),
                    base.title(), base.body(), base.secondary(), base.muted(), base.good(), base.warning(), base.fault(),
                    base.border(), base.cut(), pad, base.gap(), Math.min(base.minimumWidth(), width), width,
                    base.enterMs(), base.exitMs());
        }

        Rect place(Rect viewport, int width, int height) {
            // A third-party image may be wider than the wrapped text. Keep its native size.
            var available = width <= area.width() ? area : viewport;
            var box = TooltipPositionResolver.resolve(available, slot, width, height, exclusions, null).bounds();
            if (box.intersection(slot) == 0) return box;
            // The resolver scores exclusions by area. A large sidebar can outweigh the entire 18px slot.
            if (slot.x() - available.x() >= width + 4) return new Rect(slot.x() - width - 4, box.y(), width, height);
            if (available.right() - slot.right() >= width + 4) return new Rect(slot.right() + 4, box.y(), width, height);
            if (slot.y() - available.y() >= height + 4) return new Rect(box.x(), slot.y() - height - 4, width, height);
            if (available.bottom() - slot.bottom() >= height + 4) return new Rect(box.x(), slot.bottom() + 4, width, height);
            return box;
        }
    }

    @Nullable
    private static SlotLayout hovered(ItemStack stack, int width, int height) {
        if (!(Minecraft.getInstance().screen instanceof AbstractContainerScreen<?> screen)
                || !screen.getMenu().getCarried().isEmpty()) return null;
        var slot = screen.getSlotUnderMouse();
        if (slot == null || !ItemStack.isSameItemSameTags(stack, slot.getItem()) || ShanhaiTooltips.hasJeiHover()) return null;
        var frame = new Rect(screen.getGuiLeft() + slot.x - 1, screen.getGuiTop() + slot.y - 1, 18, 18);
        var viewport = TooltipSurface.viewport(width, height);
        if (frame.intersection(viewport) == 0) return null;
        return SlotLayout.of(frame, viewport, ShanhaiTooltips.exclusions(screen, width, height));
    }

    public static boolean item(RenderTooltipEvent.Pre event, String material) {
        if (!ShanhaiUiClientConfig.SERIES_TOOLTIP.settings().themed()) return false;
        var id = ForgeRegistries.ITEMS.getKey(event.getItemStack().getItem());
        if (id == null) return false;
        int width = event.getScreenWidth(), height = event.getScreenHeight();
        var base = theme(specificTier(material), width, height);
        var layout = hovered(event.getItemStack(), width, height);
        if (layout == null || event.getTooltipPositioner() != DefaultTooltipPositioner.INSTANCE
                || layout.slot().intersection(new Rect(event.getX(), event.getY(), 1, 1)) == 0) {
            return SeriesTooltips.item(event, id, base);
        }
        var theme = layout.fit(base);
        var rows = SeriesTooltipPages.visible(event, id, theme, layout.exclusions(), layout.area(), layout.slot());
        return SeriesTooltips.draw(event.getGraphics(), event.getFont(), rows, event.getX(), event.getY(),
                (w, h, x, y, bodyWidth, bodyHeight) -> {
                    int pad = theme.padding();
                    var bounds = layout.place(TooltipSurface.viewport(w, h),
                            Math.max(theme.minimumWidth(), bodyWidth + pad * 2), bodyHeight + pad * 2);
                    return new Vector2i(bounds.x() + pad, bounds.y() + pad);
                }, theme);
    }

    public static void compose(RenderTooltipEvent.GatherComponents event, String material) {
        var rows = event.getTooltipElements();
        if (rows.isEmpty()) return;
        var client = Minecraft.getInstance();
        var font = ForgeHooksClient.getTooltipFont(event.getItemStack(), client.font);
        var options = ShanhaiUiClientConfig.SERIES_TOOLTIP.settings();
        var tier = specificTier(material);
        var base = theme(tier, event.getScreenWidth(), event.getScreenHeight());
        var layout = options.themed() ? hovered(event.getItemStack(), event.getScreenWidth(), event.getScreenHeight()) : null;
        var theme = layout == null ? base : layout.fit(base);
        int limit = SeriesTooltips.width(theme, event.getScreenWidth());
        if (event.getMaxWidth() > 0) limit = Math.min(limit, event.getMaxWidth());
        boolean themed = options.themed() && limit >= 64;
        if (options.themed()) event.setMaxWidth(limit);
        boolean contrast = UiPreferences.configured().highContrast();
        boolean current = count(material, HelioliftLayout.unified()) > 0;
        var fit = current ? Component.translatable(TEXT + "station")
                : Component.translatable(TEXT + "only", HelioliftArt.tier(tier));
        var purpose = description(material);
        var use = client.options.keyUse;
        var open = use.isUnbound() ? Component.translatable(TEXT + "bind_use")
                : Component.translatable(TEXT + "use", key(use.getTranslatedKeyMessage(), theme));
        open.withStyle(style -> style.withColor((use.isUnbound() ? theme.warning() : theme.secondary()) & 0xffffff));
        boolean expanded = SeriesTooltipInput.details() || !SeriesTooltipInput.detailsBound();
        var compare = expanded ? null : Component.translatable(TEXT + "compare", key(SeriesTooltipInput.detailsKey(), theme))
                .withStyle(style -> style.withColor(theme.body() & 0xffffff));
        var table = expanded ? quantities(material, font) : null;

        var additions = new ArrayList<Either<FormattedText, TooltipComponent>>();
        Header header = null;
        int width = limit;
        if (themed && rows.getFirst().left().orElse(null) instanceof Component name) {
            int size = options.proxy() ? badgeSize(limit) : 0;
            var bold = name.copy().withStyle(ChatFormatting.BOLD);
            int body = Math.max(font.width(purpose), font.width(open));
            if (compare != null) body = Math.max(body, font.width(compare));
            if (table != null && table.minimumWidth() <= limit) body = Math.max(body, table.minimumWidth());
            for (int i = 1; i < rows.size(); i++) {
                var extra = rows.get(i).left().orElse(null);
                if (extra != null) body = Math.max(body, font.width(extra));
            }
            width = contentWidth(limit, theme, Math.max(font.width(bold), font.width(fit)), size, body);
            int space = width - labelStart(size);
            var title = font.split(bold, space);
            var model = font.split(fit, space);
            // A long custom name should wrap like vanilla and remain eligible for pagination.
            if (title.size() + model.size() <= (width < 115 ? 7 : 4)) {
                int height = Math.max(size, (title.size() + model.size()) * font.lineHeight + 5) + 5;
                boolean motion = size > 0 && !contrast && options.animated(ShanhaiTooltips.hasJeiHover());
                header = new Header(title, model, tier, width, height, size, theme, contrast, motion,
                        options.frame(), contrast ? 0 : Math.round(options.intensity() * 104));
            }
        }
        if (header == null) additions.add(Either.left(fit));
        additions.add(Either.left(purpose));
        if (compare != null) additions.add(Either.left(compare));
        if (table != null) {
            if (current) {
                additions.add(Either.left(Component.translatable(TEXT + "panels",
                        String.format(Locale.ROOT, "%,d", count(material, HelioliftLayout.unified())),
                        String.format(Locale.ROOT, "%,d", count(material, HelioliftLayout.expanded())))
                        .withStyle(style -> style.withColor(theme.title() & 0xffffff))));
            }
            table.appendTo(additions, font, width, themed, contrast, theme);
        }
        additions.add(Either.left(open));
        insert(rows, header, additions);
    }

    private static Component key(Component name, TooltipTheme theme) {
        return name.copy().withStyle(style -> style.withColor(theme.accent() & 0xffffff));
    }

    // The Forge wrapping limit is a ceiling. A custom image reporting that width forces the entire frame open.
    static int contentWidth(int limit, TooltipTheme theme, int label, int badge, int body) {
        int minimum = theme.minimumWidth() - theme.padding() * 2;
        return Math.min(limit, Math.max(minimum, Math.max(label + labelStart(badge), body)));
    }

    private static int labelStart(int badge) {
        return badge == 0 ? 0 : badge + 6;
    }

    static int badgeSize(int width) {
        return width >= 115 ? 26 : 18;
    }

    static void insert(List<Either<FormattedText, TooltipComponent>> rows, @Nullable TooltipComponent header,
                       List<Either<FormattedText, TooltipComponent>> additions) {
        // Keep the original lens instructions and every other provider's rows in their native order.
        if (header != null) rows.set(0, Either.right(header));
        rows.addAll(1, additions);
    }

    private static Table quantities(String material, Font font) {
        var cells = new ArrayList<Cell>(TIERS.length);
        int longest = 0;
        for (Tier tier : TIERS) {
            int n = count(material, tier);
            var name = HelioliftArt.tier(tier);
            var amount = n == 0 ? Component.translatable(TEXT + "unused")
                    : Component.literal(String.format(Locale.ROOT, "%,d", n));
            longest = Math.max(longest, Math.max(font.width(name), font.width(amount)));
            cells.add(new Cell(name, amount, HelioliftArt.accent(tier), n != 0));
        }
        return new Table(cells, gridWidth(longest));
    }

    static int gridWidth(int longest) {
        return TIERS.length * (longest + 2 * CELL_INSET) + (TIERS.length - 1) * CELL_GAP;
    }

    private record Table(List<Cell> cells, int minimumWidth) {
        void appendTo(List<Either<FormattedText, TooltipComponent>> rows, Font font,
                      int width, boolean themed, boolean contrast, TooltipTheme theme) {
            var heading = Component.translatable(TEXT + "blocks");
            if (themed && font.width(heading) + 5 <= width) {
                rows.add(Either.right(new SeriesTooltips.SectionHeading(heading.getVisualOrderText(), theme.secondary())));
            } else rows.add(Either.left(heading));
            if (themed && minimumWidth <= width) {
                rows.add(Either.right(new Quantities(cells, width, font.lineHeight * 2 + 9, theme, contrast)));
            } else {
                for (var cell : cells) rows.add(Either.left(cell.name().copy().append("  ").append(cell.amount())));
            }
        }
    }

    private record Header(List<FormattedCharSequence> name, List<FormattedCharSequence> model, @Nullable Tier tier,
                          int width, int height, int size, TooltipTheme theme, boolean contrast, boolean motion,
                          boolean frame, int wash)
            implements ClientTooltipComponent, TooltipComponent {
        @Override public int getWidth(Font font) { return width; }
        @Override public int getHeight() { return height; }

        @Override
        public void renderImage(Font font, int x, int y, GuiGraphics g) {
            int bottom = y + height - 3;
            if (wash > 0) g.fillGradient(x, y, x + width, bottom, wash << 24 | 0x2c356a, wash / 4 << 24 | 0x141939);
            g.fill(x, bottom, x + width, bottom + 1, contrast ? theme.edge() : 0x8054608c);
            if (frame) g.fill(x, bottom, x + 14, bottom + 1, contrast ? theme.title() : theme.accent());
            if (size > 0) HelioliftArt.badge(g, x, y + (height - size - 5) / 2, size, tier, motion);
            int left = x + labelStart(size);
            int lineY = y + (height - 5 - (name.size() + model.size()) * font.lineHeight - 3) / 2;
            for (var line : name) {
                g.drawString(font, line, left, lineY, theme.title(), false);
                lineY += font.lineHeight;
            }
            for (var line : model) {
                g.drawString(font, line, left, lineY + 3, contrast ? theme.body() : theme.accent(), false);
                lineY += font.lineHeight;
            }
        }
    }

    private record Cell(Component name, Component amount, int accent, boolean used) {}

    private record Quantities(List<Cell> cells, int width, int height, TooltipTheme theme, boolean contrast)
            implements ClientTooltipComponent, TooltipComponent {
        @Override public int getWidth(Font font) { return width; }
        @Override public int getHeight() { return height; }

        @Override
        public void renderImage(Font font, int x, int y, GuiGraphics g) {
            for (int i = 0; i < cells.size(); i++) {
                var cell = cells.get(i);
                int left = x + i * (width + CELL_GAP) / cells.size();
                int end = x + (i + 1) * (width + CELL_GAP) / cells.size() - CELL_GAP;
                int accent = contrast ? theme.title() : cell.accent();
                if (!contrast) g.fill(left, y, end, y + height - 3, 0x10000000 | accent & 0xffffff);
                g.fill(left, y, end, y + 1, accent);
                g.drawString(font, cell.name(), left + CELL_INSET, y + 4, accent, false);
                g.drawString(font, cell.amount(), left + CELL_INSET, y + 5 + font.lineHeight,
                        cell.used() || contrast ? theme.title() : theme.secondary(), false);
            }
        }
    }
}
