package com.dishanhai.gt_shanhai.common.machine.starlifter;

import com.dishanhai.gt_shanhai.client.branding.BrandClient;
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry;
import com.dishanhai.gt_shanhai.client.gui.starlifter.CivilizationArchives;
import com.dishanhai.gt_shanhai.client.gui.starlifter.EngineeringTooltip;
import com.dishanhai.gt_shanhai.client.loading.BrandLoading;
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterTerminalSky;
import com.dishanhai.gt_shanhai.common.engineering.EngineeringCatalog;
import com.dishanhai.gt_shanhai.common.engineering.EngineeringCatalog.Product;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences;
import com.dishanhai.sh_better_ui.kernel.api.layout.SmoothVerticalScroll;
import com.dishanhai.sh_better_ui.kernel.api.layout.VerticalScroll;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.stats.Stats;
import net.minecraft.util.FormattedCharSequence;
import net.minecraftforge.client.ForgeHooksClient;
import net.minecraftforge.registries.ForgeRegistries;
import org.lwjgl.glfw.GLFW;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;

import static com.dishanhai.gt_shanhai.client.gui.starlifter.EngineeringMarks.*;
import static com.dishanhai.gt_shanhai.common.engineering.EngineeringCatalog.TEXT;
import static com.dishanhai.sh_better_ui.client.api.ShBetterUiApi.motion;

/** Full-screen archive over the live GT menu. All achievements and telemetry come from its existing snapshot. */
final class StellarEngineeringArchive extends Screen {
    private enum Page { GROUP, PRODUCTS, RECORDS, CIVILIZATION }
    private record Snapshot(boolean ready, boolean formed, long batches, int stage, int operating,
                            String link, boolean legacy, boolean omega) {}
    private record Row(FormattedCharSequence value, int color, int y) {}

    private static final int MARGIN = 10, TOP = 59, ROW = 12;
    private final StarLifterTerminalSync sync;
    private final Product controller;
    private final StellarOperatingHistory history;
    private final VerticalScroll scroll = new VerticalScroll();
    private final SmoothVerticalScroll motion = new SmoothVerticalScroll(scroll);
    private final List<Row> rows = new ArrayList<>();
    private List<Product> products = List.of();
    private List<CivilizationArchives.Chapter> chapters = List.of();
    private Button previous, next, civilization;
    private Language language;
    private Snapshot snapshot;
    private Page page = Page.GROUP;
    private int productIndex, chapterIndex, cursor, contentWidth, diagramSpace, footer;
    private long historyRevision;

    private StellarEngineeringArchive(StarLifterTerminalSync sync, Product controller, StellarOperatingHistory history) {
        super(Component.translatable(TEXT + "archive"));
        this.sync = sync;
        this.controller = controller;
        this.history = history;
    }

    static void open(StarLifterTerminalSync sync, Product controller, StellarOperatingHistory history) {
        var client = Minecraft.getInstance();
        if (client.screen != null && client.player != null) {
            ForgeHooksClient.pushGuiLayer(client, new StellarEngineeringArchive(sync, controller, history));
        }
    }

    @Override
    protected void init() {
        int column = Math.max(1, (width - 2 * MARGIN) / 5);
        addRenderableWidget(Button.builder(text("archive.group"), b -> select(Page.GROUP))
                .bounds(MARGIN, 35, column - 2, 18).build());
        addRenderableWidget(Button.builder(text("archive.products"), b -> select(Page.PRODUCTS))
                .bounds(MARGIN + column, 35, column - 2, 18).build());
        addRenderableWidget(Button.builder(text("archive.records"), b -> select(Page.RECORDS))
                .bounds(MARGIN + 2 * column, 35, column - 2, 18).build());
        civilization = addRenderableWidget(Button.builder(civilizationText("tab"), b -> select(Page.CIVILIZATION))
                .bounds(MARGIN + 3 * column, 35, column - 2, 18).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.back"), b -> onClose())
                .bounds(MARGIN + 4 * column, 35, column - 2, 18).build());
        previous = addRenderableWidget(Button.builder(Component.literal("‹"), b -> turn(-1))
                .bounds(MARGIN, height - 25, 22, 18).build());
        next = addRenderableWidget(Button.builder(Component.literal("›"), b -> turn(1))
                .bounds(width - MARGIN - 22, height - 25, 22, 18).build());
        snapshot = read();
        discover();
        refreshChapters();
        layout();
    }

    private Snapshot read() {
        var evolution = sync.group("evolution");
        return new Snapshot(sync.ready(), sync.group("status").getBoolean("formed"),
                Math.max(sync.group("progress").getLong("completed"), evolution.getLong("batch")),
                StellarEngineering.readStage(evolution, "stage"), StellarEngineering.readStage(evolution, "operating"),
                sync.group("link").getString("state"), evolution.getBoolean("legacy"), evolution.getBoolean("legacyOmega"));
    }

    private void discover() {
        var player = minecraft.player;
        products = EngineeringCatalog.products().stream().filter(product -> {
            if (product.equals(controller)) return true;
            if (snapshot.formed && controller.getProject().equals(product.getProject())) return true;
            var item = ForgeRegistries.ITEMS.getValue(product.getItemKey());
            return item != null && player != null && (player.getInventory().contains(item.getDefaultInstance())
                    || player.getStats().getValue(Stats.ITEM_CRAFTED.get(item)) > 0
                    || player.getStats().getValue(Stats.ITEM_USED.get(item)) > 0);
        }).toList();
        productIndex = Math.clamp(productIndex, 0, products.size() - 1);
    }

    @Override
    public void tick() {
        var latest = read();
        if (latest.ready && minecraft.level != null) {
            history.observe(minecraft.level.getGameTime(), sync.group("status"), sync.group("structure"),
                    sync.group("link"), sync.group("evolution"), sync.group("progress"));
        }
        boolean reloaded = chapters != CivilizationArchives.getChapters();
        if (reloaded) refreshChapters();
        if (reloaded || !latest.equals(snapshot) || language != Language.getInstance()
                || page == Page.RECORDS && historyRevision != history.getRevision()) {
            if (latest.formed != snapshot.formed) {
                snapshot = latest;
                discover();
            } else {
                snapshot = latest;
            }
            layout();
        }
    }

    private void select(Page target) {
        page = target;
        if (target == Page.PRODUCTS) discover();
        resetScroll();
        layout();
    }

    private void turn(int delta) {
        if (page == Page.CIVILIZATION) chapterIndex = Math.clamp(chapterIndex + delta, 0, chapters.size() - 1);
        else productIndex = Math.clamp(productIndex + delta, 0, products.size() - 1);
        resetScroll();
        layout();
    }

    private void refreshChapters() {
        var selected = chapters.isEmpty() ? null : chapters.get(chapterIndex).getResource();
        chapters = CivilizationArchives.getChapters();
        civilization.active = !chapters.isEmpty();
        chapterIndex = 0;
        for (int i = 0; i < chapters.size(); i++) {
            if (chapters.get(i).getResource().equals(selected)) {
                chapterIndex = i;
                break;
            }
        }
        if (chapters.isEmpty() && page == Page.CIVILIZATION) page = Page.GROUP;
    }

    private void resetScroll() {
        motion.scrollTo(0, motion().nowMs(), true);
    }

    private void layout() {
        language = Language.getInstance();
        historyRevision = history.getRevision();
        rows.clear();
        cursor = 0;
        footer = paginated() ? 32 : 8;
        diagramSpace = page == Page.PRODUCTS && width >= 330 && height >= 158 ? Math.min(150, width / 3) : 0;
        contentWidth = Math.max(1, width - 2 * MARGIN - 12 - diagramSpace);
        switch (page) {
            case GROUP -> {
                add(BrandRegistry.GROUP.affiliation(), BLUE, 4);
                add(text("organization.uug.history"), SILVER, 6);
                add(text("organization.uug.motto"), GOLD, 9);
                add(text("archive.statement.1"), SILVER, 5);
                add(text("archive.statement.2"), SILVER, 9);
                for (var brand : BrandRegistry.all()) {
                    if (brand.getParent() == null) continue;
                    add(brand.affiliation(), 0xff000000 | brand.getHighlight(), 2);
                    add(Component.literal(brand.getEn()), SILVER, 7);
                }
            }
            case PRODUCTS -> {
                var product = products.get(productIndex);
                var item = ForgeRegistries.ITEMS.getValue(product.getItemKey());
                add(item == null ? EngineeringTooltip.plate(product) : Component.translatable(item.getDescriptionId()), BLUE, 3);
                add(EngineeringTooltip.plate(product), GOLD, 4);
                add(EngineeringTooltip.classification(product), SILVER, 4);
                add(text("license." + product.getLicense()), SILVER, 7);
                add(Component.translatable(product.getTextKey()), SILVER, 7);
                if (product.equals(controller)) {
                    var spec = StarLifterStructure.specifications();
                    add(Component.translatable("gt_shanhai.star_lifter.dossier.dimensions", spec.front(), spec.up(), spec.right()), SILVER, 3);
                    add(Component.translatable("gt_shanhai.star_lifter.dossier.rings", StarLifterGeometry.RINGS.size()), SILVER, 3);
                }
                var related = EngineeringCatalog.related(product).stream().filter(products::contains)
                        .map(Product::getModel).toList();
                if (!related.isEmpty()) add(Component.translatable(TEXT + "archive.related", String.join(" / ", related)), BLUE, 4);
            }
            case RECORDS -> {
                if (!snapshot.ready) {
                    add(text("probe.pending"), GOLD, 0);
                    break;
                }
                add(Component.translatable(TEXT + "archive.batches", number(snapshot.batches)), SILVER, 4);
                add(Component.translatable(TEXT + "archive.stage", stage(snapshot.stage), stage(snapshot.operating)), SILVER, 4);
                if (snapshot.legacy) add(text(snapshot.omega ? "archive.omega_legacy" : "archive.legacy"), GOLD, 8);
                var grants = StellarEngineering.certifications(snapshot.formed, snapshot.batches, snapshot.stage,
                        snapshot.operating, snapshot.link, snapshot.omega);
                if (grants.isEmpty()) add(text("archive.no_certification"), SILVER, 0);
                for (var grant : grants) add(StellarEngineering.certification(grant), BLUE, 3);
                add(text("archive.log"), GOLD, 3);
                for (var entry : history.newestFirst()) {
                    add(Component.translatable(TEXT + "archive.event", number(entry.getWorldTick()), entry.getText()), SILVER, 3);
                }
            }
            case CIVILIZATION -> layoutCivilization();
        }
        previous.visible = next.visible = paginated();
        previous.active = pageIndex() > 0;
        next.active = pageIndex() + 1 < pageCount();
        scroll.resize(Math.max(0, height - TOP - footer), cursor);
    }

    private void layoutCivilization() {
        var chapter = chapters.get(chapterIndex);
        var locked = EnumSet.noneOf(CivilizationArchives.Gate.class);
        add(Component.translatable(chapter.getTextKey()), GOLD, 7);
        for (var entry : chapter.getEntries()) {
            if (!entry.getGate().isOpen(snapshot.formed, snapshot.batches > 0, "working".equals(snapshot.link), snapshot.legacy)) {
                locked.add(entry.getGate());
                continue;
            }
            var key = chapter.entryKey(entry);
            add(Component.translatable(key), BLUE, 2);
            add(Component.translatable(CivilizationArchives.TEXT + "record", entry.getCode(),
                    civilizationText("status." + entry.getStatus().getTextKey())), GOLD, 2);
            for (var paragraph : Component.translatable(key + ".body").getString().split("\n\n")) {
                add(Component.literal(paragraph), SILVER, 6);
            }
        }
        for (var gate : locked) add(civilizationText("gate." + gate.getTextKey()), SILVER, 3);
    }

    private boolean paginated() { return page == Page.PRODUCTS || page == Page.CIVILIZATION; }
    private int pageIndex() { return page == Page.CIVILIZATION ? chapterIndex : productIndex; }
    private int pageCount() { return page == Page.CIVILIZATION ? chapters.size() : products.size(); }

    private void add(Component line, int color, int gap) {
        for (var wrapped : font.split(line, contentWidth)) {
            rows.add(new Row(wrapped, color, cursor));
            cursor += ROW;
        }
        cursor += gap;
    }

    @Override
    public void render(GuiGraphics g, int x, int y, float tick) {
        boolean group = page == Page.GROUP || page == Page.CIVILIZATION;
        var surface = group ? StarLifterTerminalSky.Surface.GROUP : StarLifterTerminalSky.Surface.HEAVY_INDUSTRIES;
        StarLifterTerminalSky.engineering(g, 0, 0, width, height, 1, 1, surface, 0);
        g.fill(MARGIN, TOP - 3, width - MARGIN, height - footer + 2, 0xe5080e17);
        g.fill(MARGIN, TOP - 4, width - MARGIN, TOP - 3, TITANIUM);
        BrandClient.draw(g, group ? BrandRegistry.GROUP : BrandRegistry.STELLAR, MARGIN, 8, 21);
        g.drawString(font, title, MARGIN + 27, 15, SILVER, false);
        if (!snapshot.ready) BrandLoading.draw(g, BrandLoading.Style.DATA_SCAN, BrandLoading.Theme.ENGINEERING,
                MARGIN, TOP - 4, width - 2 * MARGIN, 2, BrandLoading.UNKNOWN, 1,
                UiPreferences.configured().reducedMotion());
        int bottom = Math.max(TOP, height - footer);
        motion.advance(motion().nowMs(), UiPreferences.configured().reducedMotion());
        int offset = (int) Math.round(scroll.offset());
        g.enableScissor(MARGIN, TOP, Math.max(MARGIN, width - MARGIN), bottom);
        try {
            for (var row : rows) {
                int rowY = TOP + row.y - offset;
                if (rowY >= bottom) break;
                if (rowY + ROW > TOP) g.drawString(font, row.value, MARGIN + 5, rowY, row.color, false);
            }
            if (diagramSpace != 0 && products.get(productIndex).getProject().equals(controller.getProject())) {
                int size = Math.min(diagramSpace - 8, bottom - TOP - 6);
                STAR_LIFTER.draw(g, width - MARGIN - 6 - size, TOP + 3, size, 1, .8f);
            }
        } finally {
            g.disableScissor();
        }
        if (scroll.maxOffset() > 0) {
            int top = TOP + scroll.thumbTop(bottom - TOP);
            g.fill(width - MARGIN - 3, top, width - MARGIN - 1, top + scroll.thumbHeight(bottom - TOP), BLUE);
        }
        if (paginated()) {
            g.drawCenteredString(font, Component.translatable(TEXT + "archive.position", pageIndex() + 1, pageCount()),
                    width / 2, height - 20, SILVER);
        }
        super.render(g, x, y, tick);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double amount) {
        if (scroll.maxOffset() <= 0 || x < MARGIN || x >= width - MARGIN || y < TOP || y >= height - footer) return false;
        motion.scrollBy(-amount * ROW * 3, motion().nowMs(), UiPreferences.configured().reducedMotion());
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int flags) {
        if (key == GLFW.GLFW_KEY_PAGE_UP || key == GLFW.GLFW_KEY_PAGE_DOWN) {
            motion.scrollBy((key == GLFW.GLFW_KEY_PAGE_UP ? -1 : 1) * (height - TOP - footer),
                    motion().nowMs(), UiPreferences.configured().reducedMotion());
            return true;
        }
        return super.keyPressed(key, scan, flags);
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() { ForgeHooksClient.popGuiLayer(minecraft); }

    private String number(long value) {
        return NumberFormat.getIntegerInstance(Locale.forLanguageTag(minecraft.getLanguageManager().getSelected().replace('_', '-')))
                .format(value);
    }

    private static String stage(int value) { return value < 0 ? "—" : value == 14 ? "Ω" : "T" + value; }
    private static Component text(String key) { return Component.translatable(TEXT + key); }
    private static Component civilizationText(String key) { return Component.translatable(CivilizationArchives.TEXT + key); }
}
