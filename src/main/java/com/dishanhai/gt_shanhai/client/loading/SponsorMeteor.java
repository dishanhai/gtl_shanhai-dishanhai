package com.dishanhai.gt_shanhai.client.loading;

import com.dishanhai.sh_better_ui.kernel.api.richtext.RichTextLayout;
import com.dishanhai.gt_shanhai.client.loading.SponsorCredits.Credit;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.locale.Language;

import java.util.List;
import java.util.stream.Collectors;

import static com.dishanhai.gt_shanhai.client.loading.BrandLoading.ink;
import static com.dishanhai.gt_shanhai.client.loading.ShanhaiLoadingText.translated;

/** Keep the original meteor timeline, even when the public roster is refreshed. */
final class SponsorMeteor {
    static final int PERIOD = 5400;
    private static final int MIN_COLUMN = 156;
    private static final Caption[] CAPTIONS = new Caption[3];
    private static final Timeline TIMELINE = new Timeline();

    private SponsorMeteor() {}

    static void clearCaptions() {
        java.util.Arrays.fill(CAPTIONS, null);
    }

    record Pass(int index, float travel, float opacity) {}
    record Ambient(int x, int y, float scale, float opacity, long clock) {}
    private record Caption(Credit credit, Language language, int room, String name, String summary,
                           SponsorIllustration art, int strength) {}

    static final class Timeline {
        private long session = Long.MIN_VALUE;
        private long origin;

        long elapsed(long id, long now) {
            // World preparation can block long before the first drawable frame.
            if (session != id || now < origin) {
                session = id;
                origin = now;
            }
            return now - origin;
        }
    }

    static int lanes(int width, int height, ShanhaiLoadingLayout.GlassPanel panel, int count) {
        int room = width - panel.x() - panel.width();
        if (room >= ShanhaiLoadingLayout.CREDIT_WIDTH) {
            if (height < 72) return 0;
            int columns = room >= 2 * MIN_COLUMN ? 2 : 1;
            return Math.min(count, columns + (height >= 180 ? 1 : 0));
        }
        if (width < ShanhaiLoadingLayout.CREDIT_WIDTH || panel.y() < ShanhaiLoadingLayout.CREDIT_HEIGHT) return 0;
        return Math.min(count, Math.min(CAPTIONS.length, width / MIN_COLUMN));
    }

    static Pass pass(long elapsed, boolean reduced, int count, int lanes, int lane) {
        if (count == 0) return null;
        if (reduced || lanes == count) return new Pass(lane, 0, 1);
        int index = (int) ((elapsed / PERIOD * lanes + lane) % count);
        long age = elapsed % PERIOD;
        long incoming = Math.max(0, age - lane * 140L);
        long outgoing = Math.max(0, PERIOD - age - (lanes - 1 - lane) * 140L);
        float enter = Math.max(0, 1 - incoming / 950f);
        float exit = Math.max(0, 1 - outgoing / 750f);
        float opacity = Math.min(1, Math.min(incoming / 390f, outgoing / 520f));
        return new Pass(index, enter * enter * enter - exit * exit, opacity);
    }

    static void draw(GuiGraphics graphics, Font font, ShanhaiLoadingLayout.GlassPanel panel,
                     ShanhaiLoadingState.Frame frame, float opacity, boolean reduced) {
        List<Credit> credits = SponsorRoster.INSTANCE.session(frame.sessionId());
        int width = graphics.guiWidth(), height = graphics.guiHeight();
        if (credits.isEmpty()) {
            clearCaptions();
            if (ShanhaiLoadingPreferences.sponsorMeteors()) {
                drawAmbient(graphics, panel, frame.elapsedMs(), opacity, reduced);
            }
            return;
        }
        int lanes = lanes(width, height, panel, credits.size());
        java.util.Arrays.fill(CAPTIONS, lanes, CAPTIONS.length, null);
        if (lanes == 0) return;
        long elapsed = TIMELINE.elapsed(frame.sessionId(), frame.elapsedMs());
        int edge = panel.x() + panel.width();
        boolean beside = width - edge >= ShanhaiLoadingLayout.CREDIT_WIDTH;
        int left = beside ? edge : 0;
        int columns = Math.min(lanes, (width - left) / MIN_COLUMN);
        for (int lane = 0; lane < lanes; lane++) {
            var pass = pass(elapsed, reduced, credits.size(), lanes, lane);
            float alpha = pass.opacity() * opacity;
            if (alpha < .03f) continue;
            // Keep the star's centre clear. Only the last lane can occupy the lower right.
            boolean bottom = lane >= columns;
            int column = bottom ? columns - 1 : lane;
            int start = left + column * (width - left) / columns;
            int end = left + (column + 1) * (width - left) / columns;
            float scale = Math.min(beside ? 1f : .875f, (end - start) / 190f);
            int room = (int) ((end - start) / scale);
            int top = bottom ? height - 77 : beside ? Math.min(12, (height - 72) / 6) : 0;
            if (beside && !bottom && column == 1) top /= 3;
            var pose = graphics.pose();
            pose.pushPose();
            try {
                pose.translate(start, top, 0);
                pose.scale(scale, scale, 1);
                drawLane(graphics, font, lane, credits.get(pass.index()), room, beside, pass.travel(), alpha,
                        reduced ? 0 : elapsed + lane * 420L);
            } finally {
                pose.popPose();
            }
        }
    }

    // Independent of the roster, including its size and ordering. Keep the centre clear for the artwork.
    static Ambient ambient(int width, int height, ShanhaiLoadingLayout.GlassPanel panel,
                           long elapsed, boolean reduced, boolean lower) {
        int edge = panel.x() + panel.width();
        boolean beside = width - edge >= ShanhaiLoadingLayout.CREDIT_WIDTH;
        if (lower && (!beside || height < 180)) return null;
        if (lanes(width, height, panel, 1) == 0) return null;

        float scale = lower ? .65f : beside ? 1f : .75f;
        // Stagger the two trails by half a pass. Show ink even on a short first load.
        long age = (elapsed % PERIOD + (lower ? 3 : 1) * PERIOD / 4) % PERIOD;
        float t = reduced ? (lower ? .28f : .64f) : age / (float) PERIOD;
        float fade = reduced ? 1 : Math.min(1, Math.min(age / 520f, (PERIOD - age) / 680f));
        int left = beside ? edge : 0;
        int x = width - Math.round(80 * scale + (width - left - 102 * scale) * t);
        int y = (lower ? height - 64 : 0) + Math.round((29 + 19 * t) * scale);
        return new Ambient(x, y, scale, fade * (lower ? .58f : .86f), reduced ? 0 : age);
    }

    private static void drawAmbient(GuiGraphics graphics, ShanhaiLoadingLayout.GlassPanel panel,
                                    long elapsed, float opacity, boolean reduced) {
        var pose = graphics.pose();
        for (int i = 0; i < 2; i++) {
            var star = ambient(graphics.guiWidth(), graphics.guiHeight(), panel, elapsed, reduced, i == 1);
            if (star == null) break;
            float alpha = opacity * star.opacity();
            if (alpha < .03f) continue;
            pose.pushPose();
            try {
                // The illustration measures the available trail rise from its local top edge.
                int localY = 40;
                pose.translate(star.x(), star.y() - localY * star.scale(), 0);
                pose.scale(star.scale(), star.scale(), 1);
                SponsorIllustration.STAR.draw(graphics, 0, localY, 80, 0, alpha, star.clock());
            } finally {
                pose.popPose();
            }
        }
    }

    private static void drawLane(GuiGraphics graphics, Font font, int lane, Credit credit, int room,
                                 boolean beside, float travel, float alpha, long clock) {
        Language language = Language.getInstance();
        Caption caption = CAPTIONS[lane];
        if (caption == null || caption.credit() != credit || caption.language() != language || caption.room() != room) {
            String tier = credit.tiers().stream().map(t -> t.label() != null ? t.label()
                    : translated("gt_shanhai.sponsor.tier." + t.key())).collect(Collectors.joining(" / "));
            boolean showAmount = !credit.amount().isEmpty();
            int available = room - 50 - (showAmount
                    ? font.width(translated("gt_shanhai.sponsor.summary", "", credit.amount())) : 0);
            if (font.width(tier) > available) {
                tier = RichTextLayout.ellipsize(tier, ShanhaiLoadingText.text("brand.ellipsis"), Math.max(0, available), font::width);
            }
            String summary = tier;
            if (showAmount) {
                summary = tier.isBlank() ? translated("gt_shanhai.sponsor.amount", credit.amount())
                        : translated("gt_shanhai.sponsor.summary", tier, credit.amount());
            } else if (tier.isBlank()) {
                summary = translated("gt_shanhai.sponsor.thanks");
            }
            caption = new Caption(credit, language, room, translated("gt_shanhai.sponsor.name", credit.name()),
                    summary, motif(credit), intensity(credit));
            CAPTIONS[lane] = caption;
        }
        String name = caption.name(), summary = caption.summary();
        int span = Math.max(font.width(name), Math.max(font.width(summary), font.width(credit.dates())));
        int limit = Math.min(span, room - 50);
        int range = room - limit - 50;
        int x = 42 + Math.round(range * (.5f + .48f * travel));
        int y = 18 + Math.round((beside ? 9 : 3) * (1 - travel));
        caption.art().draw(graphics, x - 22, y + 10, room, caption.strength(), alpha, clock);
        graphics.flush();
        RenderSystem.disableDepthTest();
        line(graphics, font, name, x, y + 1, limit, ink(caption.art().paper, alpha));
        line(graphics, font, summary, x, y + 13, limit, ink(0xf0f9ff, alpha));
        if (!credit.dates().isEmpty()) line(graphics, font, credit.dates(), x, y + 25, limit, ink(0xb5daef, alpha));
        graphics.flush();
    }

    static SponsorIllustration motif(Credit credit) {
        return credit.effect().isEmpty() ? SponsorIllustration.STAR
                : SponsorIllustration.of(new SponsorCredits.Tier(credit.effect(), null));
    }

    static int intensity(Credit credit) {
        return credit.effect().isEmpty() || credit.amount().isEmpty() ? 0 : SponsorIllustration.strength(credit.amount());
    }

    private static void line(GuiGraphics graphics, Font font, String value, int x, int y, int limit, int color) {
        if (font.width(value) > limit) {
            value = RichTextLayout.ellipsize(value, ShanhaiLoadingText.text("brand.ellipsis"), limit, font::width);
        }
        font.drawInBatch(value, x, y, color, true, graphics.pose().last().pose(), graphics.bufferSource(),
                Font.DisplayMode.SEE_THROUGH, 0, 0xf000f0);
    }
}
