package com.dishanhai.gt_shanhai.client.gui;

import com.dishanhai.gt_shanhai.client.loading.ShanhaiLoadingPreferences;
import com.dishanhai.gt_shanhai.config.ShanhaiConfigPaths;
import com.dishanhai.sh_better_ui.client.api.UiScreen;
import com.dishanhai.sh_better_ui.client.api.UiFrame;
import com.dishanhai.sh_better_ui.client.gui.display.GraphicIcon;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiButton;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences;
import com.dishanhai.sh_better_ui.theme.token.ColorValue;
import com.dishanhai.sh_common_lib.api.client.announcement.AnnouncementCatalog;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

import java.util.Map;
import java.util.WeakHashMap;

import static com.dishanhai.sh_better_ui.theme.token.ThemeTokens.*;

/** Page-local style. The shared reader owns the catalog, navigation and input. */
public final class AnnouncementEdition {
    static final int NIGHT = 0xff262624, RULE = 0xff56534e;
    public static final int INK = 0xfffff8e8, CLAY = 0xfff19a71;

    // Keep only page state here. A value must never hold a reference back to its screen.
    private static final Map<UiScreen, AnnouncementEdition> pages = new WeakHashMap<>();
    private final boolean article;
    private final boolean specialEdition;
    private long started = -1;

    private AnnouncementEdition(AnnouncementCatalog.Document document) {
        article = document != null;
        specialEdition = article && special(document.version());
    }

    static boolean special(String version) {
        return "5.0.0".equals(version) || "5.0".equals(version);
    }

    static boolean specialSky(UiScreen page) {
        return pages.get(page).specialEdition;
    }

    public static boolean history(UiScreen page) {
        return owns(page) && page.getTitle().getContents() instanceof TranslatableContents title
                && "sh_common_lib.announcement.history".equals(title.getKey());
    }

    public static boolean owns(UiScreen page) {
        return pages.containsKey(page);
    }

    public static boolean reader(UiScreen page) {
        var state = pages.get(page);
        return state != null && state.article;
    }

    public static AnnouncementLayout.Mode mode(UiScreen page) {
        return AnnouncementLayout.of(AnnouncementPrint.layout(page.width, page.height)).mode();
    }

    public static int progress(UiScreen page) {
        if (!reader(page)) return 0;
        for (var child : page.children()) {
            if (child instanceof AnnouncementTextAccess text) {
                return percent(text.gtShanhai$offset(), text.gtShanhai$maxScroll());
            }
        }
        return 0;
    }

    static int percent(int offset, int max) {
        return max <= 0 ? 100 : Math.clamp(100L * offset / max, 0, 100);
    }

    /** Keep the percentage intact when a translated label cannot fit beside the outline title. */
    static void drawStatus(UiScreen page, UiFrame frame, int left, int right, int y) {
        int progress = progress(page);
        boolean done = progress == 100;
        Component state = Component.translatable(done
                ? "gui.gt_shanhai.announcement.status.complete"
                : "gui.gt_shanhai.announcement.status.reading", progress);
        var font = Minecraft.getInstance().font;
        if (font.width(state) > right - left) state = Component.literal(progress + "%");
        int x = right - font.width(state);
        if (x < left) return;
        GuiGraphics gui = frame.graphics();
        gui.drawString(font, state, x, y, done ? CLAY : 0xffd6cabb, false);
        if (x > left + 8) gui.fill(left, y + 4, x - 8, y + 5, 0x55e9d3ae);
    }

    static void follow(UiScreen next) {
        if (next.getTitle().getContents() instanceof TranslatableContents title) {
            switch (title.getKey()) {
                case "sh_common_lib.announcement.history", "sh_common_lib.announcement.quick_links",
                        "sh_common_lib.announcement.outline", "sh_common_lib.announcement.appearance" ->
                        pages.computeIfAbsent(next, ignored -> new AnnouncementEdition(null));
            }
        }
    }

    static long elapsed(UiScreen page, long now) {
        var state = pages.get(page);
        if (state.started < 0) state.started = now;
        return now - state.started;
    }

    public static void prepare(UiScreen page, AnnouncementCatalog.Document document) {
        var source = document.source();
        if (source == null || !source.normalize().startsWith(ShanhaiConfigPaths.changelog().normalize())) return;
        pages.computeIfAbsent(page, ignored -> new AnnouncementEdition(document));
        theme(page);
    }

    private static void theme(UiScreen page) {
        if (page.context().preferences().highContrast()) return;
        page.context().themeScope().configure(b -> b
                .override(LIGHT, false).override(LIQUID_GLASS, false).override(GLASS_ROOT_TINT, false)
                .override(BACKGROUND, ColorValue.argb(0xff10161e))
                .override(SURFACE, ColorValue.argb(NIGHT))
                .override(SURFACE_SECONDARY, ColorValue.argb(0xff282b30))
                .override(SURFACE_ELEVATED, ColorValue.argb(NIGHT))
                .override(SURFACE_OVERLAY, ColorValue.argb(0xfa1e2125))
                .override(TEXT, ColorValue.argb(INK)).override(TEXT_SECONDARY, ColorValue.argb(0xffd6cabb))
                .override(TEXT_DISABLED, ColorValue.argb(0xffaaa69e))
                .override(ACCENT, ColorValue.argb(CLAY)).override(BORDER_FOCUSED, ColorValue.argb(CLAY))
                .override(BORDER, ColorValue.argb(RULE)).override(RADIUS_SMALL, 3f)
                .override(HOVER, ColorValue.argb(0x20ffae7f)).override(PRESSED, ColorValue.argb(0x40ffae7f))
                .override(SELECTED, ColorValue.argb(0xffed976e)));
    }

    static boolean reduced(UiPreferences preferences) {
        return preferences.reducedMotion() || ShanhaiLoadingPreferences.reduceMotion()
                || !ShanhaiLoadingPreferences.announcementAnimation();
    }

    public static boolean reduceReaderMotion(UiScreen page, boolean original) {
        return original || owns(page) && (ShanhaiLoadingPreferences.reduceMotion()
                || !ShanhaiLoadingPreferences.announcementAnimation());
    }

    public static UiPreferences preferences(UiScreen page) {
        var prefs = page.context().preferences();
        return reduced(prefs) ? new UiPreferences(prefs.highContrast(), true, false, prefs.feedback()) : prefs;
    }

    static void controls(UiScreen page) {
        boolean article = reader(page);
        if (!article) theme(page);
        var prefs = preferences(page);
        UiButton previous = null;
        for (var child : page.children()) {
            if (!(child instanceof UiButton button)) continue;
            button.setPreferences(prefs);
            button.setCornerRadius(3);
            button.setSampleBackground(false);
            if (button.getMessage().getContents() instanceof TranslatableContents title) {
                switch (title.getKey()) {
                    case "sh_common_lib.announcement.appearance.liquid" ->
                            button.setMessage(Component.translatable("gui.gt_shanhai.announcement.night"));
                    case "sh_common_lib.announcement.appearance.clear" ->
                            button.setMessage(Component.translatable("gui.gt_shanhai.announcement.stars"));
                    case "sh_common_lib.announcement.previous" -> button.setLeadingIcon(GraphicIcon.PREVIOUS);
                    case "sh_common_lib.announcement.next" -> button.setTrailingIcon(GraphicIcon.NEXT);
                    case "gui.back" -> button.setLeadingIcon(GraphicIcon.BACK);
                }
            }
            // SHCLIB 0.4.1 maps both actions of a secondary two-column row to the left.
            if (article && previous != null && previous.getY() == button.getY() && previous.getX() == button.getX()
                    && previous.getWidth() == button.getWidth()) {
                int right = page.width - button.getX() - button.getWidth();
                if (right >= previous.getX() + previous.getWidth() + 4) button.setX(right);
            }
            previous = button;
        }
        var layout = AnnouncementLayout.forReader(page);
        if (layout != null) layout.arrange(page);
    }
}
