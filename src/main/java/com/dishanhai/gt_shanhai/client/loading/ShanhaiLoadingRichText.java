package com.dishanhai.gt_shanhai.client.loading;

import com.dishanhai.sh_better_ui.client.glass.GlassPalette;
import com.dishanhai.sh_better_ui.client.visual.NativeRichTextBlock;
import com.dishanhai.sh_better_ui.kernel.api.UiId;
import com.dishanhai.sh_better_ui.kernel.api.richtext.BindingText;
import com.dishanhai.sh_better_ui.kernel.api.richtext.RichDocument;
import com.dishanhai.sh_better_ui.kernel.api.richtext.RichStyle;
import com.dishanhai.sh_better_ui.kernel.api.richtext.RichText;
import com.dishanhai.sh_better_ui.kernel.api.richtext.RichTextContext;
import com.dishanhai.sh_better_ui.kernel.api.richtext.RichTextValues;
import com.dishanhai.sh_better_ui.kernel.api.richtext.TextRun;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.locale.Language;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static com.dishanhai.gt_shanhai.client.loading.ShanhaiLoadingText.text;

/** 山海：同一富文本契约服务于随包字形与游戏字体。任务变化只重新排版受影响的行。 */
final class ShanhaiLoadingRichText {
    private static final UiId PRIMARY = id("text.primary"), SECONDARY = id("text.secondary");
    private static final UiId ACTIVE = id("state.active"), SUCCESS = id("state.success");
    private static final UiId CURRENT = id("loading.current"), TOTAL = id("loading.total");
    private static final UiId PROGRESS = id("loading.progress");
    private static final BindingText STARTUP_READING = new BindingText(id("startup/reading"), PROGRESS,
            "percent_1", "", RichStyle.EMPTY.withToken(ACTIVE));
    private static final Map<UiId, RichStyle> STARTUP_THEME = Map.of(ACTIVE, ink(GenesisTheme.ORIGIN));
    private static final Map<UiId, RichStyle> WORLD_THEME = Map.of(PRIMARY, ink(GlassPalette.TEXT),
            SECONDARY, ink(GlassPalette.TEXT_MUTED), ACTIVE, ink(GlassPalette.ACCENT), SUCCESS, ink(GlassPalette.OK));
    private static final long REVEAL_MS = 160;
    private static TextRun lastReading;
    private static int lastTenths = -1;

    private final List<TaskPresentation> tasks = new ArrayList<>();
    private List<ShanhaiLoadingState.Task> source;
    private List<Row> rows = List.of();
    private Font font;
    private Language language;
    private int width;
    private boolean technical;
    private final DurationReading elapsed = new DurationReading();
    private final DurationReading activeStage = new DurationReading();

    static TextRun startupReading(float progress, boolean complete) {
        if (progress < 0) {
            return new TextRun(STARTUP_READING.id(), text("brand.unknown"), STARTUP_THEME.get(ACTIVE));
        }
        int tenths = complete ? 1000 : Math.min(999, (int) (progress * 1000));
        if (lastTenths != tenths) {
            lastReading = new RichTextContext(Locale.ROOT, Map.of(PROGRESS, BigDecimal.valueOf(tenths, 3)), STARTUP_THEME)
                    .resolve(STARTUP_READING);
            lastTenths = tenths;
        }
        return lastReading;
    }

    List<Row> prepare(List<ShanhaiLoadingState.Task> input, Font currentFont, int maxWidth, long now, boolean showDetails) {
        var currentLanguage = Language.getInstance();
        boolean reflow = font != currentFont || width != maxWidth || language != currentLanguage || technical != showDetails;
        if (!reflow && source == input) return rows;
        font = currentFont;
        language = currentLanguage;
        width = maxWidth;
        technical = showDetails;
        var locale = locale();
        var result = new ArrayList<Row>();
        if (input.isEmpty()) {
            var doc = RichText.document(id("loading/preparing")).text(text("preparing"), WORLD_THEME.get(PRIMARY)).build();
            result.addAll(layout(doc, now - REVEAL_MS));
        }
        for (int i = 0; i < input.size(); i++) {
            var task = input.get(i);
            var previous = i < tasks.size() ? tasks.get(i) : null;
            if (reflow || previous == null || !previous.task().equals(task)) {
                boolean sameTask = previous != null && previous.task().label().equals(task.label());
                long appeared = sameTask && previous.task().done() == task.done() ? previous.appeared() : now;
                String detail = technical ? task.detail() : "";
                var detailRows = !reflow && sameTask && previous.task().detail().equals(detail)
                        ? previous.detail() : detail.isBlank() ? List.<Row>of() : layout(RichText.document(id("loading/detail"))
                        .text(detail, WORLD_THEME.get(SECONDARY)).build(), appeared - REVEAL_MS);
                var headingRows = !reflow && sameTask && previous.task().done() == task.done()
                        && previous.task().current() == task.current() && previous.task().total() == task.total()
                        ? previous.heading() : heading(task, locale, appeared);
                previous = new TaskPresentation(task, headingRows, detailRows, appeared);
                if (i == tasks.size()) tasks.add(previous);
                else tasks.set(i, previous);
            }
            result.addAll(previous.heading());
            result.addAll(previous.detail());
        }
        tasks.subList(input.size(), tasks.size()).clear();
        source = input;
        rows = List.copyOf(result);
        return rows;
    }

    void clear() {
        tasks.clear();
        rows = List.of();
        source = null;
        font = null;
        language = null;
    }

    private List<Row> heading(ShanhaiLoadingState.Task task, Locale locale, long appeared) {
        var doc = RichText.document(id("loading/task")).text(task.label(), RichStyle.EMPTY.withToken(PRIMARY));
        var status = RichStyle.EMPTY.withToken(task.done() ? SUCCESS : ACTIVE);
        doc.text("  ", status);
        if (task.done()) {
            doc.text(text("done"), status);
            if (task.total() >= 0) doc.text(" ", status).binding(CURRENT, "integer", "", status);
        } else if (task.total() > 0) {
            doc.binding(CURRENT, "integer", "", status).text(" / ", status)
                    .binding(TOTAL, "integer", "", status);
        } else {
            doc.text(text("brand.ellipsis"), status);
        }
        return layout(new RichTextContext(locale, Map.of(CURRENT, task.current(), TOTAL, task.total()), WORLD_THEME)
                .resolve(doc.build()), appeared);
    }

    private List<Row> layout(RichDocument document, long appeared) {
        var block = NativeRichTextBlock.prepare(document, null, font, Math.max(1, width), NativeRichTextBlock.Align.LEFT);
        var rows = new ArrayList<Row>(block.layout().lines().size());
        for (int index = 0; index < block.layout().lines().size(); index++) rows.add(new Row(block, index, appeared));
        return List.copyOf(rows);
    }

    String duration(long millis) {
        return elapsed.format(millis);
    }

    String stageDuration(long millis) { return activeStage.format(millis); }

    private static Locale locale() {
        return Locale.forLanguageTag(Minecraft.getInstance().options.languageCode.replace('_', '-'));
    }

    private static UiId id(String path) { return new UiId("cosmos", path); }
    private static RichStyle ink(int color) { return new RichStyle(color & 0xffffff, false, false, false, false, false, null); }
    private record TaskPresentation(ShanhaiLoadingState.Task task, List<Row> heading, List<Row> detail, long appeared) {}

    private static final class DurationReading {
        private long tick = -1;
        private Locale previousLocale;
        private String value;

        String format(long millis) {
            long timestamp = millis / 100;
            var language = locale();
            if (timestamp != tick || !language.equals(previousLocale)) {
                value = RichTextValues.format(millis, "duration", language);
                tick = timestamp;
                previousLocale = language;
            }
            return value;
        }
    }

    record Row(NativeRichTextBlock block, int index, long appeared) {
        void draw(GuiGraphics graphics, int x, int y, long now, float opacity, boolean reduced) {
            float reveal = reduced ? 1 : .72f + .28f * Math.clamp((float) (now - appeared) / REVEAL_MS, 0f, 1f);
            int alpha = Math.round(255 * opacity * reveal);
            if (alpha < 4) return;
            int color = (alpha << 24) | 0xffffff;
            block.drawLine(graphics, index, x, y, color);
        }
    }
}
