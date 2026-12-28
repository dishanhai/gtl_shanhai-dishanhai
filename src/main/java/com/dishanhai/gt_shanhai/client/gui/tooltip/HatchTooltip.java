package com.dishanhai.gt_shanhai.client.gui.tooltip;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.common.machine.part.HatchGuide;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipTheme;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipTypes;
import com.mojang.datafixers.util.Either;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.ForgeHooksClient;
import net.minecraftforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.minecraftforge.client.event.RenderTooltipEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

/** Inspection uses the actual stack and its native title. Only this mod's guide lines are folded. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class HatchTooltip {
    public static final int ACCENT = 0xffadcbf8;

    private HatchTooltip() {}

    @SubscribeEvent
    public static void register(RegisterClientTooltipComponentFactoriesEvent event) {
        event.register(Nameplate.class, plate -> plate);
        event.register(Instruction.class, instruction -> instruction);
    }

    public static TooltipTheme theme(TooltipTypes.Type type, int width, int height) {
        return SeriesTooltips.material(type, ACCENT, 0x101929, width, height);
    }

    public static boolean item(RenderTooltipEvent.Pre event, ResourceLocation id) {
        if (!ShanhaiUiClientConfig.SERIES_TOOLTIP.settings().themed()) return false;
        return SeriesTooltipSlot.item(event, id, theme(TooltipTypes.TECHNOLOGY, event.getScreenWidth(), event.getScreenHeight()));
    }

    public static void compose(RenderTooltipEvent.GatherComponents event, HatchGuide guide) {
        var options = ShanhaiUiClientConfig.SERIES_TOOLTIP.settings();
        var rows = event.getTooltipElements();
        if (!options.themed() || rows.isEmpty() || !(rows.getFirst().left().orElse(null) instanceof Component name)) return;
        int w = event.getScreenWidth(), h = event.getScreenHeight();
        var font = ForgeHooksClient.getTooltipFont(event.getItemStack(), Minecraft.getInstance().font);
        var base = theme(TooltipTypes.TECHNOLOGY, w, h);
        var layout = SeriesTooltipSlot.hovered(event.getItemStack(), w, h);
        var theme = layout == null ? base : layout.fit(base);
        int limit = Math.min(SeriesTooltips.width(theme, w), 206);
        if (event.getMaxWidth() > 0) limit = Math.min(limit, event.getMaxWidth());
        if (limit < 60) return;
        event.setMaxWidth(limit);

        var title = name.copy().withStyle(ChatFormatting.BOLD);
        var slot = guide.socket();
        var purpose = guide.purpose();
        var spec = guide.specification();
        boolean contrast = UiPreferences.configured().highContrast();
        boolean details = SeriesTooltipInput.details() || !SeriesTooltipInput.detailsBound();
        boolean fit = SeriesTooltipInput.topology() || !SeriesTooltipInput.topologyBound();
        var locale = Minecraft.getInstance().getLanguageManager().getSelected();
        var links = new ArrayList<>(guide.connection());
        for (var it = rows.listIterator(1); it.hasNext();) {
            var row = it.next();
            if (!(row.left().orElse(null) instanceof Component line)) continue;
            if (mountNote(guide.kind(), line)) {
                links.add(line);
                it.remove();
            } else {
                var styled = auxiliary(line, theme, locale);
                if (styled != line) it.set(Either.left(styled));
            }
        }
        int icon = options.proxy() && limit >= 110 ? 24 : 0;
        int inset = icon > 0 ? icon + 6 : 0;
        int preferred = Math.max(font.width(title), font.width(slot)) + inset;
        preferred = Math.max(preferred, Math.max(font.width(purpose), font.width(spec)));
        int width = details || fit ? limit : Math.min(limit, Math.max(148, preferred));
        var names = font.split(title, width - inset);
        var slots = font.split(slot, width - inset);
        var additions = new ArrayList<Either<FormattedText, TooltipComponent>>();
        // Oversized custom names remain ordinary native rows, so pagination can split them.
        if (names.size() + slots.size() <= 4) {
            int height = Math.max(icon, (names.size() + slots.size()) * font.lineHeight + 3) + 7;
            additions.add(Either.right(new Nameplate(event.getItemStack(), names, slots,
                    width, height, icon, theme, options.frame(), contrast)));
        } else {
            additions.add(rows.getFirst());
            additions.add(Either.left(ink(slot, theme.accent())));
        }
        additions.add(Either.left(ink(purpose, theme.body())));
        additions.add(Either.left(ink(spec, contrast ? theme.title() : 0xffd5cafa)));
        var use = SeriesTooltipInput.detailsBound() ? binding(SeriesTooltipInput.detailsCap(), "use", details, theme) : null;
        var connect = SeriesTooltipInput.topologyBound() ? binding(SeriesTooltipInput.topologyCap(), "fit", fit, theme) : null;
        if (use != null && connect != null && font.width(use) + font.width(connect) + font.width("   ") <= limit) {
            additions.add(Either.left(use.copy().append("   ").append(connect)));
        } else {
            if (use != null) additions.add(Either.left(use));
            if (connect != null) additions.add(Either.left(connect));
        }
        if (details) section(additions, guide.operation(), "use", theme, font, limit);
        if (fit) section(additions, links, "fit", theme, font, limit);
        if (details) {
            var mark = guide.inscription();
            if (mark != null) additions.add(Either.left(ink(mark, contrast ? theme.title() : theme.secondary())));
        }
        insert(rows, guide, additions);
    }

    // These GTSH notes refer to a specific host. Move them with the socket instructions only when supplied.
    static boolean mountNote(HatchGuide.Kind kind, Component line) {
        if (!line.getSiblings().isEmpty() || !(line.getContents() instanceof TranslatableContents t)
                || t.getArgs().length != 0) return false;
        return switch (kind) {
            case PATTERN, PROXY -> t.getKey().equals("tooltip.gt_shanhai.stellar_pattern_admission.allowed");
            case HUB -> t.getKey().equals("gt_shanhai.primordial.engine.associated_part")
                    || t.getKey().equals("gt_shanhai.primordial.engine.part.maintenance");
            default -> false;
        };
    }

    // Only restyle known idle hints. The hold progress indicator and arbitrary components must pass through intact.
    static Component auxiliary(Component line, TooltipTheme theme, String locale) {
        if (!line.getSiblings().isEmpty() || !(line.getContents() instanceof TranslatableContents t)
                || t.getFallback() != null) return line;
        boolean localized = "zh_cn".equals(locale) || "zh_tw".equals(locale) || "en_us".equals(locale);
        if (t.getArgs().length == 1 && t.getArgs()[0] instanceof Component binding) {
            // GuideME 20.1.15 provides only English for its idle prompt. Preserve the user's actual binding.
            if (localized && "guideme.guidebook.HoldToShow".equals(t.getKey())
                    && line.getStyle().equals(net.minecraft.network.chat.Style.EMPTY.applyFormat(ChatFormatting.DARK_GRAY))) {
                return ink(HatchGuide.text("action.guide", binding), theme.secondary());
            }
            if ((HatchGuide.TEXT + "action.shop").equals(t.getKey())) return ink(line, theme.secondary());
        }
        if (t.getArgs().length != 0) return line;
        var marker = switch (t.getKey()) {
            case "tooltip.gtlcore.socket_preview.available" -> ChatFormatting.AQUA;
            case "tooltip.gtlcore.socket_preview.occupied" -> ChatFormatting.GOLD;
            default -> null;
        };
        if (marker == null || !line.getStyle().equals(net.minecraft.network.chat.Style.EMPTY.applyFormat(marker))) return line;
        // GTLCore 1.2.3.3-fix5 has no zh_tw legend. Keep the actual socket colors and any other locale's text.
        var legend = localized ? HatchGuide.text(marker == ChatFormatting.AQUA ? "action.free" : "action.blocked") : line;
        return Component.literal("▏").withStyle(marker).append(ink(legend, theme.secondary()));
    }

    static void insert(List<Either<FormattedText, TooltipComponent>> rows, HatchGuide guide,
                       List<Either<FormattedText, TooltipComponent>> additions) {
        rows.removeFirst();
        // An addon can attach diagnostics to the same translation. Keep embellished lines and all native images.
        var owned = guide.nativeLines();
        rows.removeIf(row -> row.left().orElse(null) instanceof Component line && line.getSiblings().isEmpty()
                && owned.stream().anyMatch(nativeLine -> nativeLine.getContents().equals(line.getContents())));
        rows.addAll(0, additions);
    }

    private static Component ink(Component component, int color) {
        return component.copy().withStyle(s -> s.withColor(color & 0xffffff));
    }

    private static Component binding(Component key, String action, boolean held, TooltipTheme theme) {
        return Component.empty().append(key).append(" ")
                .append(ink(HatchGuide.text("action." + action), held ? theme.title() : theme.secondary()));
    }

    private static void section(List<Either<FormattedText, TooltipComponent>> rows, List<Component> lines,
                                String key, TooltipTheme theme, Font font, int width) {
        for (var line : font.split(HatchGuide.text("action." + key), width - 5)) {
            rows.add(Either.right(new SeriesTooltips.SectionHeading(line, theme.accent())));
        }
        for (var line : lines) {
            var id = SeriesTooltipContent.translationKey(line);
            boolean warning = (HatchGuide.TEXT + "fit.resize").equals(id) || (HatchGuide.TEXT + "use.dual").equals(id);
            int body = warning ? theme.warning() : theme.body();
            var wrapped = font.split(ink(line, body), width - 6);
            // Keep short instructions intact across pages. Long translations still break at line boundaries.
            for (int from = 0; from < wrapped.size(); from += 4) {
                int end = Math.min(wrapped.size(), from + 4);
                rows.add(Either.right(new Instruction(wrapped.subList(from, end), width, font.lineHeight,
                        from == 0, end == wrapped.size(), warning ? theme.warning() : theme.edge(), body)));
            }
        }
    }

    private record Instruction(List<FormattedCharSequence> lines, int width, int lineHeight, boolean start,
                               boolean last, int marker, int color) implements TooltipComponent, ClientTooltipComponent {
        @Override public int getWidth(Font font) { return width; }
        @Override public int getHeight() { return lines.size() * (lineHeight + 1) + (last ? 2 : 0); }

        @Override
        public void renderImage(Font font, int x, int y, GuiGraphics g) {
            if (start) g.fill(x, y + 3, x + 2, y + 5, marker);
            for (var line : lines) {
                g.drawString(font, line, x + 6, y, color, false);
                y += lineHeight + 1;
            }
        }
    }

    private record Nameplate(ItemStack stack, List<FormattedCharSequence> title, List<FormattedCharSequence> slot,
                             int width, int height, int icon, TooltipTheme theme, boolean frame, boolean contrast)
            implements TooltipComponent, ClientTooltipComponent {
        @Override public int getWidth(Font font) { return width; }
        @Override public int getHeight() { return height; }

        @Override
        public void renderImage(Font font, int x, int y, GuiGraphics g) {
            int content = height - 7;
            int start = x;
            if (icon > 0) {
                var pose = g.pose();
                pose.pushPose();
                try {
                    pose.translate(x, y + (content - icon) / 2, 0);
                    pose.scale(icon / 16f, icon / 16f, 1);
                    g.renderFakeItem(stack, 0, 0);
                } finally {
                    pose.popPose();
                }
                start += icon + 6;
            }
            int top = y + (content - (title.size() + slot.size()) * font.lineHeight - 3) / 2;
            for (var line : title) {
                g.drawString(font, line, start, top, theme.title(), false);
                top += font.lineHeight;
            }
            for (var line : slot) {
                g.drawString(font, line, start, top + 3, contrast ? theme.body() : theme.accent(), false);
                top += font.lineHeight;
            }
            if (frame) {
                int rule = y + content + 3;
                g.fill(x, rule, x + width, rule + 1, theme.edge());
                if (icon > 0) g.fill(x, rule, x + icon, rule + 1, theme.accent());
            }
        }
    }
}
