package com.dishanhai.gt_shanhai.client.gui.terminal;

import com.dishanhai.gt_shanhai.client.gui.shop.ShopUiSounds;
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile;
import com.dishanhai.gt_shanhai.common.item.DShanhaiItems;
import com.dishanhai.gt_shanhai.common.item.ShanhaiUltimateTerminalConfig;
import com.dishanhai.gt_shanhai.network.ShanhaiNetwork;
import com.dishanhai.gt_shanhai.network.UltimateTerminalConfigPacket;
import com.dishanhai.gt_shanhai.network.UltimateTerminalConfigPacket.Field;
import com.dishanhai.gt_shanhai.network.UltimateTerminalNetworkStatus;
import com.dishanhai.gt_shanhai.network.UltimateTerminalNetworkStatus.Access;
import com.dishanhai.sh_better_ui.client.blur.GaussBlur;
import com.dishanhai.sh_better_ui.client.gui.scaled.Spring;
import com.dishanhai.sh_better_ui.kernel.api.layout.SmoothVerticalScroll;
import com.dishanhai.sh_better_ui.kernel.api.layout.VerticalScroll;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import org.gtlcore.gtlcore.api.gui.BlockMapSelectorWidget;
import org.gtlcore.gtlcore.common.block.BlockMap;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.BooleanSupplier;

import static com.dishanhai.gt_shanhai.client.gui.terminal.TerminalGlassUi.now;
import static com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTheme.*;
import static com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTheme.Ink.*;
import static org.lwjgl.glfw.GLFW.*;

public final class UltimateTerminalScreen extends Screen {
    enum Page {
        BUILD("build"), COMPONENTS("parts"), NETWORK("network"), ADVANCED("warning"), GUIDE("guide");
        final String icon;
        Page(String icon) { this.icon = icon; }
        String key() { return name().toLowerCase(Locale.ROOT); }
    }

    private enum Kind { LABEL, SECTION, ACTION, TOGGLE, ITEM, FIELD, SLIDER }
    private static final String PREFIX = "gui.gt_shanhai.ultimate_terminal.";
    private static final String TOOLTIP = "tooltip.gt_shanhai.ultimate_terminal.";
    private static final int GAP = 4, PAD = 8, ROW = 24;
    private static final List<String> FAMILY_ORDER = List.of("sc", "sepm", "cal", "coil");
    private static final Page[] PAGES = Page.values();
    private static final Material[] MATERIALS = Material.values();
    private static Material preferredMaterial = Material.FULL;
    private static long nextProbe;

    private final InteractionHand hand;
    private final Screen previous;
    private GlobalPos bound;
    private final EnumMap<Field, Boolean> flags = new EnumMap<>(Field.class);
    private final List<String> families;
    private final Map<String, Integer> rememberedTiers = new HashMap<>();
    private final Map<String, Double> offsets = new HashMap<>();
    private final Map<String, String> rememberedFocus = new HashMap<>();
    private final TerminalTheme theme = new TerminalTheme();
    private final TerminalIcons icons = TerminalIcons.INSTANCE;
    private final VerticalScroll viewport = new VerticalScroll();
    private final SmoothVerticalScroll smooth = new SmoothVerticalScroll(viewport);
    private final Spring opening = new Spring(Spring.PANEL);
    private final Spring transition = new Spring(Spring.HOVER, 1f);
    private final Spring indicator = new Spring(Spring.PANEL);
    private final Spring displayedRepeat = new Spring(Spring.SCROLL);
    private final Spring riskReveal = new Spring(Spring.PANEL);
    private final Spring tooltipReveal = new Spring(Spring.HOVER);
    private final List<Row> chrome = new ArrayList<>();
    private final List<Row> content = new ArrayList<>();
    private final List<Row> controls = new ArrayList<>();

    private Page page;
    private String activeFamily, browse, query = "";
    private int repeat;
    private int left, top, panelW, panelH, bodyX, bodyY, bodyW, bodyH, footerY, headerY;
    private int cursor, holdDelta, holdCount, statusTop, statusBottom, tallestRow, maxNumberWidth, stepNumberWidth;
    private long holdAt, invalidUntil, closingAt;
    private long probeId, probeAt, statusAt;
    private boolean side, draggingSlider, syncing, sortedByName, showOrderDetails, networkLayoutChanged;
    private Row focus, pressed, tooltipRow;
    private EditBox number, search;
    private UltimateTerminalNetworkStatus.Reply networkStatus;
    private static final String MAX_NUMBER = Integer.toString(ShanhaiUltimateTerminalConfig.MAX_REPEAT_COUNT);
    private String stepReadout;
    private List<FormattedCharSequence> heading, riskLines, sourceLines;

    private static final class Row {
        final String id;
        final Kind kind;
        final Component label;
        Spring hot = new Spring(Spring.HOVER);
        Spring state = new Spring(Spring.HOVER);
        List<FormattedCharSequence> title = List.of(), description = List.of();
        int[] lineWidths;
        boolean nav;
        boolean connectFlow;
        int x, y, w, h, step;
        boolean scrolls;
        Ink tone = PRIMARY;
        Runnable action;
        BooleanSupplier selected = () -> false;
        String icon;
        ItemStack stack = ItemStack.EMPTY;
        EditBox box;

        Row(String id, Kind kind, Component label, int x, int y, int w, int h) {
            this.id = id;
            this.kind = kind;
            this.label = label;
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
        }

        boolean interactive() { return kind != Kind.LABEL && kind != Kind.SECTION; }
    }

    public UltimateTerminalScreen(InteractionHand hand) {
        this(hand, Page.BUILD, Minecraft.getInstance().player.getItemInHand(hand), null);
    }

    static UltimateTerminalScreen guide(ItemStack stack, Screen previous) {
        return new UltimateTerminalScreen(null, Page.GUIDE, stack, previous);
    }

    private UltimateTerminalScreen(InteractionHand hand, Page initialPage, ItemStack stack, Screen previous) {
        super(tr("title"));
        this.hand = hand;
        this.previous = previous;
        page = initialPage;
        // 读取用副本。Config.get 会补写 Version 和 UUID。
        ItemStack config = stack.copy();
        repeat = ShanhaiUltimateTerminalConfig.getRepeatCount(config);
        stepReadout = Integer.toString(repeat);
        displayedRepeat.snap(repeat);
        flags.put(Field.MIRROR, ShanhaiUltimateTerminalConfig.isMirrored(config));
        flags.put(Field.REPLACE, ShanhaiUltimateTerminalConfig.isReplaceMode(config));
        flags.put(Field.ABSOLUTE_REPLACE, ShanhaiUltimateTerminalConfig.isAbsoluteReplaceMode(config));
        flags.put(Field.AE_MODE, ShanhaiUltimateTerminalConfig.isAeMode(config));
        flags.put(Field.ORDER_MODE, ShanhaiUltimateTerminalConfig.isOrderMode(config));
        flags.put(Field.NO_CHAMBER, ShanhaiUltimateTerminalConfig.isNoChamberMode(config));
        flags.put(Field.DISMANTLE, ShanhaiUltimateTerminalConfig.isDismantleMode(config));
        flags.put(Field.MODULE_CHECK, ShanhaiUltimateTerminalConfig.isModuleCheckMode(config));
        activeFamily = ShanhaiUltimateTerminalConfig.getReplacementFamily(config);
        var keys = new ArrayList<>(BlockMap.tierBlockMap.keySet());
        keys.sort(Comparator.comparingInt(UltimateTerminalScreen::familyOrder).thenComparing(Comparator.naturalOrder()));
        families = List.copyOf(keys);
        browse = families.contains(activeFamily) ? activeFamily : families.stream().findFirst().orElse("");
        for (String family : families) {
            if (ShanhaiUltimateTerminalConfig.hasReplacementTier(config, family))
                rememberedTiers.put(family, ShanhaiUltimateTerminalConfig.getReplacementTier(config, family));
        }
        bound = ShanhaiUltimateTerminalConfig.getBoundAe(config);
        indicator.snap(page.ordinal());
        riskReveal.snap(risky() ? 1 : 0);
        opening.setTarget(1, now());
    }

    private static MutableComponent tr(String key, Object... args) { return Component.translatable(PREFIX + key, args); }
    private static int familyOrder(String key) {
        int position = FAMILY_ORDER.indexOf(key);
        return position < 0 ? FAMILY_ORDER.size() : position;
    }

    private static Block[] tiers(String family) {
        var entry = BlockMap.tierBlockMap.get(family);
        return entry == null ? new Block[0] : entry.get();
    }
    private static Component familyName(String key) {
        try { return BlockMapSelectorWidget.getBlock(key); }
        catch (IllegalStateException unknown) { return Component.literal(key); }
    }
    private boolean enabled(Field field) { return flags.get(field); }
    private boolean risky() { return enabled(Field.DISMANTLE) || enabled(Field.ABSOLUTE_REPLACE); }

    private void send(Field field, int value, String text) {
        ShanhaiNetwork.CHANNEL.sendToServer(new UltimateTerminalConfigPacket(hand, field, value, text));
    }

    private void setRepeat(int value, boolean updateBox) {
        int next = Mth.clamp(value, 0, ShanhaiUltimateTerminalConfig.MAX_REPEAT_COUNT);
        if (updateBox && number != null) {
            syncing = true;
            number.setValue(Integer.toString(next));
            syncing = false;
        }
        if (next == repeat) return;
        repeat = next;
        stepReadout = Integer.toString(next);
        stepNumberWidth = font.width(stepReadout);
        send(Field.REPEAT, next, "");
    }

    private void toggle(Field field) {
        boolean next = !enabled(field);
        flags.put(field, next);
        send(field, next ? 1 : 0, "");
        if (next && (field == Field.DISMANTLE || field == Field.ABSOLUTE_REPLACE)) ShopUiSounds.warn();
        if (field == Field.DISMANTLE || field == Field.ABSOLUTE_REPLACE) rebuild(true, true);
        if (field == Field.AE_MODE || field == Field.ORDER_MODE) {
            probeId = 0;
            probeAt = 0;
            networkStatus = null;
            rebuild(true, true);
        }
    }

    private void selectTier(int tier) {
        rememberedTiers.put(browse, tier);
        activeFamily = browse;
        send(Field.REPLACEMENT, tier, browse);
        rebuild(true);
    }

    @Override protected void init() {
        cancelCapture();
        maxNumberWidth = font.width(MAX_NUMBER);
        stepNumberWidth = font.width(stepReadout);
        number = new EditBox(font, 0, 0, 32, 20, tr("repeat"));
        number.setBordered(false);
        number.setMaxLength(3);
        number.setValue(Integer.toString(repeat));
        number.setFilter(value -> {
            boolean valid = value.chars().allMatch(c -> c >= '0' && c <= '9');
            if (!valid) invalidUntil = now() + 500;
            return valid;
        });
        number.setResponder(value -> {
            if (syncing || value.isEmpty()) return;
            int parsed = Integer.parseInt(value);
            if (parsed > ShanhaiUltimateTerminalConfig.MAX_REPEAT_COUNT) invalidUntil = now() + 650;
            setRepeat(parsed, parsed > ShanhaiUltimateTerminalConfig.MAX_REPEAT_COUNT);
        });
        search = new EditBox(font, 0, 0, 100, 20, tr("search"));
        search.setBordered(false);
        search.setMaxLength(48);
        search.setHint(tr("search"));
        search.setValue(query);
        search.setResponder(value -> {
            if (syncing) return;
            query = value.strip().toLowerCase(Locale.ROOT);
            viewport.scrollTo(0);
            rebuild(true);
        });
        rebuild(true, true);
    }

    private String locationKey() { return page == Page.COMPONENTS ? page.key() + "/" + browse : page.key(); }

    private void savePosition() {
        offsets.put(locationKey(), viewport.offset());
        if (focus != null && focus.scrolls) rememberedFocus.put(locationKey(), focus.id);
    }

    private void showPage(Page next) {
        if (page == next || hand == null) return;
        savePosition();
        page = next;
        cancelCapture();
        transition.snap(0);
        probeAt = 0;
        rebuild(false);
    }

    private void browse(String next) {
        if (next.equals(browse)) return;
        savePosition();
        browse = next;
        query = "";
        syncing = true;
        search.setValue("");
        syncing = false;
        rebuild(false);
    }

    private void rebuild(boolean preserve) {
        rebuild(preserve, false);
    }

    private void rebuild(boolean preserve, boolean chromeChanged) {
        String focused = preserve && focus != null ? focus.id : rememberedFocus.get(locationKey());
        double offset = preserve ? viewport.offset() : offsets.getOrDefault(locationKey(), 0d);
        var previousRows = new HashMap<String, Row>();
        if (preserve) for (Row row : content) if (row.interactive()) previousRows.put(row.id, row);
        if (focus != null && focus.box != null) focus.box.setFocused(false);
        focus = null;
        controls.clear();
        content.clear();
        if (chrome.isEmpty() || chromeChanged) {
            chrome.clear();
            layout();
        }
        cursor = PAD;
        statusTop = statusBottom = 0;
        label("page.title", tr("page." + page.key()).withStyle(ChatFormatting.BOLD), ACTION, PAD);
        switch (page) {
            case BUILD -> buildPage();
            case COMPONENTS -> componentsPage();
            case NETWORK -> networkPage();
            case ADVANCED -> advancedPage();
            case GUIDE -> guidePage();
        }
        viewport.resize(bodyH, cursor + PAD);
        viewport.scrollTo(offset);
        smooth.synchronize();
        for (Row row : chrome) if (row.interactive()) controls.add(row);
        tallestRow = 0;
        for (Row row : content) {
            tallestRow = Math.max(tallestRow, row.h);
            if (row.interactive()) {
                controls.add(row);
                Row old = previousRows.get(row.id);
                if (old != null) {
                    row.hot = old.hot;
                    row.state = old.state;
                } else row.state.snap(row.selected.getAsBoolean() ? 1 : 0);
            }
        }
        for (Row row : controls) if (row.id.equals(focused)) { setControlFocus(row, false); break; }
    }

    private void layout() {
        int margin = width < 360 || height < 250 ? 4 : 10;
        panelW = Math.min(640, width - margin * 2);
        panelH = Math.min(388, height - margin * 2);
        left = (width - panelW) / 2;
        top = (height - panelH) / 2;
        theme.layout(left, top, panelW, panelH);
        side = hand != null && panelW >= 470 && panelH >= 231;
        int innerW = panelW - 2 * PAD;
        int innerX = left + PAD;
        int right = innerX + innerW;
        int railW = 0;
        if (side) {
            int longest = 0;
            for (Page tab : PAGES) longest = Math.max(longest, font.width(tr("nav." + tab.key())));
            railW = Mth.clamp(longest + 33 + PAD, Math.round(panelW * .16f), Math.round(panelW * .19f));
        }
        heading = lines(tr("title").withStyle(ChatFormatting.BOLD), innerW - 61);
        headerY = top + PAD + Math.max(20, textHeight(heading) + 4);
        String risk = enabled(Field.DISMANTLE) ? "risk_dismantle.desc" : "risk_absolute.desc";
        riskLines = risky() ? lines(tr(risk), innerW - 20) : List.of();
        if (risky()) headerY += textHeight(riskLines) + PAD * 2;
        action(chrome, "close", tr("close"), right - 23, top + PAD, 23, 20, "close", this::onClose);

        int navY = headerY + GAP;
        int navW = side ? railW - PAD : innerW;
        int columnWidth = side ? navW : (navW - (PAGES.length - 1) * GAP) / PAGES.length;
        int tabHeight = ROW;
        if (hand != null) for (Page tab : PAGES) {
            var text = lines(tr("nav." + tab.key()), columnWidth - (side ? 30 : 4));
            tabHeight = Math.max(tabHeight, (side ? PAD : 18) + textHeight(text));
        }
        for (Page tab : PAGES) {
            if (hand == null) break;
            int x = side ? innerX : innerX + tab.ordinal() * (columnWidth + GAP);
            int y = side ? navY + tab.ordinal() * (tabHeight + GAP) : navY;
            Row button = action(chrome, "nav." + tab.key(), tr("nav." + tab.key()), x, y,
                    columnWidth, tabHeight, tab.icon, () -> showPage(tab));
            button.selected = () -> page == tab;
            button.nav = true;
            button.title = lines(button.label, side ? columnWidth - 30 : columnWidth - 4);
            if (!side) button.lineWidths = button.title.stream().mapToInt(font::width).toArray();
        }
        bodyX = side ? innerX + railW + GAP : innerX;
        bodyY = side || hand == null ? headerY + GAP : navY + tabHeight + GAP;
        bodyW = right - bodyX;
        sourceLines = lines(tr(enabled(Field.AE_MODE) ? "source_ae" : "source_inventory"), innerW - 80);
        int footerHeight = Math.max(19, textHeight(sourceLines) + 4);
        footerY = top + panelH - PAD - footerHeight;
        bodyH = Math.max(1, footerY - bodyY - GAP);
        action(chrome, "back", tr("back"), right - 68, footerY, 68, footerHeight,
                "back", () -> { if (page == Page.BUILD || hand == null) onClose(); else showPage(Page.BUILD); });
    }

    private void buildPage() {
        section("repeat.heading", tr("repeat"));
        note("repeat.desc", tr("repeat.desc"), SECONDARY, "repeat");
        int editW = Mth.clamp((contentWidth() - 4 * GAP) / 5, 30, 54);
        int stepW = Math.min(42, (contentWidth() - editW - 4 * GAP) / 4);
        int x = contentLeft();
        for (int delta : new int[]{-10, -1, 0, 1, 10}) {
            if (delta == 0) {
                row("repeat.field", Kind.FIELD, tr("repeat"), x, cursor, editW, ROW).box = number;
                x += editW + GAP;
            } else {
                Row row = contentAction("repeat." + delta, Component.literal(delta > 0 ? "+" + delta : Integer.toString(delta)),
                        x, cursor, stepW, ROW, null, () -> step(delta));
                row.step = delta;
                row.lineWidths = row.title.stream().mapToInt(font::width).toArray();
                x += stepW + GAP;
            }
        }
        cursor += ROW + GAP;
        row("repeat.slider", Kind.SLIDER, tr("repeat"), contentLeft(), cursor, editW + 4 * (stepW + GAP), ROW + 6);
        cursor += ROW + 14;
        section("build.options", tr("build_options"));
        toggleRow(Field.MIRROR, "mirror", "mirror");
        toggleRow(Field.REPLACE, "replace", "replace");
        toggleRow(Field.NO_CHAMBER, "no_chamber", "chambers");
        toggleRow(Field.MODULE_CHECK, "module_check", "scan");
    }

    private void componentsPage() {
        label("parts.intro", tr("parts_intro"), SECONDARY, GAP);
        int x = contentLeft(), tabHeight = 0;
        for (String key : families) {
            Component name = familyName(key);
            int w = Math.min(contentWidth(), Math.max(48, font.width(name) + 30));
            int h = Math.max(22, textHeight(lines(name, w - 29)) + GAP * 2);
            if (x + w > contentLeft() + contentWidth()) {
                x = contentLeft();
                cursor += tabHeight + GAP;
                tabHeight = 0;
            }
            Row row = contentAction("family." + key, name, x, cursor, w, h, FAMILY_ORDER.contains(key) ? key : "parts", () -> browse(key));
            row.selected = () -> key.equals(browse);
            x += w + GAP;
            tabHeight = Math.max(tabHeight, h);
        }
        cursor += tabHeight + PAD;
        Block[] active = tiers(activeFamily);
        Integer activeIndex = rememberedTiers.get(activeFamily);
        Component target = active.length == 0 || activeIndex == null ? tr("replacement_none")
                : tr("active_part", active[Math.min(activeIndex, active.length - 1)].getName());
        section("parts.replacement", tr("replacement_heading"));
        note("parts.target", target, PRIMARY, "parts");
        toggleRow(Field.REPLACE, "replace", "replace");

        Block[] options = tiers(browse);
        if (options.length > 12) {
            int sortW = Math.min(contentWidth() / 2, Math.max(60, font.width(tr(sortedByName ? "sort_tier" : "sort_name")) + 16));
            Row searchRow = row("parts.search", Kind.FIELD, tr("search"), contentLeft(), cursor, contentWidth() - sortW - GAP, ROW);
            searchRow.box = search;
            contentAction("parts.sort", tr(sortedByName ? "sort_tier" : "sort_name"), searchRow.x + searchRow.w + GAP, cursor,
                    sortW, ROW, null, () -> { sortedByName = !sortedByName; rebuild(true); });
            cursor += ROW + GAP;
        }
        var order = new ArrayList<Integer>();
        for (int i = 0; i < options.length; i++)
            if (query.isEmpty() || options[i].getName().getString().toLowerCase(Locale.ROOT).contains(query)) order.add(i);
        if (sortedByName) order.sort(Comparator.comparing(i -> options[i].getName().getString(), String.CASE_INSENSITIVE_ORDER));
        for (int index : order) {
            Component name = options[index].getName();
            int w = contentWidth();
            int h = Math.max(28, textHeight(lines(name, w - 48)) + font.lineHeight + PAD);
            Row row = row("tier." + browse + "." + index, Kind.ITEM, name, contentLeft(), cursor, w, h);
            row.stack = new ItemStack(options[index]);
            row.title = lines(name, w - 48);
            boolean chosen = Objects.equals(rememberedTiers.get(browse), index);
            row.selected = () -> chosen && activeFamily.equals(browse);
            row.description = lines(tr(row.selected.getAsBoolean() ? "part_selected" : chosen ? "part_remembered" : "part_index", index + 1), w - 48);
            row.action = () -> selectTier(index);
            cursor += h + GAP;
        }
        if (order.isEmpty()) label("parts.empty", tr("parts_empty"), SECONDARY, GAP);
    }

    private void networkPage() {
        statusTop = cursor;
        cursor += PAD;
        var access = networkStatus == null ? null : networkStatus.access();
        boolean hasBinding = bound != null;
        note("network.bound", tr(hasBinding ? "binding_saved" : "binding_missing"), ACTION, "binding");
        String accessKey = hasBinding ? access == null ? "access_pending" : switch (access) {
            case AVAILABLE -> "access_available";
            case UNAVAILABLE -> "access_unavailable";
            case UNLOADED -> "access_unloaded";
            case UNBOUND -> "access_unbound";
        } : "access_unbound";
        Ink accessInk = access == Access.AVAILABLE && hasBinding ? SUCCESS : hasBinding ? WARNING : SECONDARY;
        label("network.access", tr(accessKey), accessInk, GAP);
        if (hasBinding) {
            label("network.dimension", tr("binding_dimension", bound.dimension().location()), SECONDARY, GAP);
            int w = contentWidth() / 3;
            int[] coordinates = {bound.pos().getX(), bound.pos().getY(), bound.pos().getZ()};
            int h = 0;
            for (int i = 0; i < coordinates.length; i++) {
                Component axis = tr("axis." + i, coordinates[i]).withStyle(ChatFormatting.BOLD);
                var text = lines(axis, w - PAD);
                Row row = row("network.axis." + i, Kind.LABEL, axis, contentLeft() + i * w, cursor, w, textHeight(text));
                row.title = text;
                row.tone = ACTION;
                h = Math.max(h, row.h);
            }
            cursor += h + PAD;
        }
        String source = networkStatus == null ? "source_unverified"
                : networkStatus.aeMode() && access == Access.AVAILABLE ? "source_ae_ready" : "source_inventory_now";
        label("network.source", tr(source), SECONDARY, PAD);
        statusBottom = cursor;
        cursor += PAD;
        section("network.config", tr("network_settings"));
        toggleRow(Field.AE_MODE, "ae_mode", "network");
        toggleRow(Field.ORDER_MODE, "order_mode", "order");
        cursor += PAD;
        section("network.sequence", tr("order_flow"));
        note("network.bind", tr("flow_bind"), PRIMARY, "binding").connectFlow = true;
        note("network.material", tr("flow_plan"), PRIMARY, "materials").connectFlow = true;
        note("network.order", tr("flow_submit"), PRIMARY, "order").connectFlow = true;
        note("network.build", tr("flow_build"), PRIMARY, "build");
        Component details = tr(showOrderDetails ? "flow_hide" : "flow_show");
        int h = Math.max(ROW, textHeight(lines(details, contentWidth() - 12)) + PAD);
        contentAction("network.flow", details, contentLeft(), cursor, contentWidth(), h, null, () -> {
            showOrderDetails = !showOrderDetails;
            rebuild(true);
        });
        cursor += h + GAP;
        if (showOrderDetails) {
            for (String key : List.of("guide_bind", "guide_material", "guide_order", "guide_confirm"))
                label("network." + key, tr(key), SECONDARY, PAD);
        }
    }

    private void advancedPage() {
        section("advanced.operations", tr("operation_settings"));
        toggleRow(Field.DISMANTLE, "dismantle", "dismantle");
        toggleRow(Field.ABSOLUTE_REPLACE, "absolute_replace", "force");
        if (!enabled(Field.DISMANTLE)) note("advanced.confirm", tr("guide_confirm"), SECONDARY, "confirm");
    }

    private void guidePage() {
        note("guide.open", tr("guide_open"), PRIMARY, "terminal");
        note("guide.scan", tr("guide_scan"), PRIMARY, "scan");
        if (!enabled(Field.DISMANTLE)) note("guide.build", tr("guide_confirm"), PRIMARY, "build");
        note("guide.bind", tr("guide_bind"), PRIMARY, "binding");
        if (!enabled(Field.DISMANTLE)) {
            note("guide.order", tr("guide_order"), PRIMARY, "order");
            note("guide.risk", tr("risk_dismantle.desc"), WARNING, "warning");
        }
        section("guide.material", tr("material"));
        Component material = tr("material." + preferredMaterial.name().toLowerCase(Locale.ROOT));
        int h = Math.max(ROW, textHeight(lines(material, contentWidth() - 2 * PAD)) + PAD);
        contentAction("material", material, contentLeft(), cursor, contentWidth(), h, null, () -> {
            preferredMaterial = MATERIALS[(preferredMaterial.ordinal() + 1) % MATERIALS.length];
            rebuild(true);
        });
        cursor += h + GAP;
    }

    private int contentLeft() { return bodyX + PAD; }
    private int contentWidth() { return Math.max(1, bodyW - 2 * PAD - 5); }
    private int textHeight(List<FormattedCharSequence> lines) { return lines.size() * font.lineHeight; }
    private List<FormattedCharSequence> lines(Component text, int w) { return font.split(text, Math.max(1, w)); }

    private Row row(String id, Kind kind, Component label, int x, int y, int w, int h) {
        var row = new Row(id, kind, label, x, y, w, h);
        row.scrolls = true;
        content.add(row);
        return row;
    }

    private Row action(List<Row> target, String id, Component label, int x, int y, int w, int h, String icon, Runnable action) {
        var row = new Row(id, Kind.ACTION, label, x, y, w, h);
        row.title = lines(label, w - (icon == null ? 12 : 28));
        row.icon = icon;
        row.action = action;
        target.add(row);
        return row;
    }

    private Row contentAction(String id, Component label, int x, int y, int w, int h, String icon, Runnable action) {
        Row row = action(content, id, label, x, y, w, h, icon, action);
        row.scrolls = true;
        return row;
    }

    private void label(String id, Component text, Ink tone, int gap) {
        var wrapped = lines(text, contentWidth());
        Row row = row(id, Kind.LABEL, text, contentLeft(), cursor, contentWidth(), textHeight(wrapped));
        row.title = wrapped;
        row.tone = tone;
        cursor += row.h + gap;
    }

    private void section(String id, Component text) {
        var wrapped = lines(text.copy().withStyle(ChatFormatting.BOLD), contentWidth());
        Row row = row(id, Kind.SECTION, text, contentLeft(), cursor, contentWidth(), textHeight(wrapped) + PAD);
        row.title = wrapped;
        cursor += row.h + GAP;
    }

    private Row note(String id, Component text, Ink tone, String icon) {
        var wrapped = lines(text, contentWidth() - 30);
        Row row = row(id, Kind.LABEL, text, contentLeft(), cursor, contentWidth(), Math.max(24, textHeight(wrapped) + PAD));
        row.title = wrapped;
        row.icon = icon;
        row.tone = tone;
        cursor += row.h + GAP;
        return row;
    }

    private void toggleRow(Field field, String key, String icon) {
        int textW = contentWidth() - 68;
        Component title = tr(key);
        var head = lines(title, textW);
        var desc = lines(field == Field.ORDER_MODE ? orderStatus()
                : field == Field.AE_MODE && networkStatus != null && enabled(field) != networkStatus.aeMode()
                    ? tr("config_pending")
                : field == Field.DISMANTLE && enabled(field) ? tr("risk_disable_dismantle")
                : field == Field.ABSOLUTE_REPLACE && enabled(field) && !enabled(Field.DISMANTLE) ? tr("risk_disable_absolute")
                : tr(key + ".desc"), textW);
        int h = Math.max(34, textHeight(head) + textHeight(desc) + PAD + GAP);
        Row row = row("toggle." + key, Kind.TOGGLE, title, contentLeft(), cursor, contentWidth(), h);
        row.title = head;
        row.description = desc;
        row.icon = icon;
        row.tone = field == Field.DISMANTLE || field == Field.ABSOLUTE_REPLACE ? DANGER
                : field == Field.ORDER_MODE && enabled(field)
                    && (networkStatus == null || !networkStatus.aeMode() || networkStatus.access() != Access.AVAILABLE)
                    ? WARNING : ACCENT;
        row.selected = () -> enabled(field);
        row.action = () -> toggle(field);
        cursor += h + GAP;
    }

    private Component orderStatus() {
        if (!enabled(Field.ORDER_MODE)) return tr("order_config_off");
        if (enabled(Field.DISMANTLE)) return tr("order_config_dismantle");
        if (!enabled(Field.AE_MODE)) return tr("order_config_ae_off");
        if (networkStatus == null || !networkStatus.orderMode() || !networkStatus.aeMode())
            return tr("order_config_pending");
        return tr(networkStatus.access() == Access.AVAILABLE ? "order_config_ready" : "order_config_dependency");
    }

    public void acceptNetworkStatus(UltimateTerminalNetworkStatus.Reply reply) {
        if (page != Page.NETWORK || reply.sequence() != probeId || closingAt != 0) return;
        statusAt = now();
        boolean changed = networkStatus == null || networkStatus.access() != reply.access()
                || networkStatus.aeMode() != reply.aeMode() || networkStatus.orderMode() != reply.orderMode()
                || !Objects.equals(bound, reply.bound());
        bound = reply.bound();
        networkStatus = reply;
        networkLayoutChanged |= changed;
    }

    @Override public void render(GuiGraphics g, int mx, int my, float partial) {
        if (!minecraft.isRunning()) return;
        theme.frame();
        long at = now();
        float opened = advance(opening, 1, at);
        float switched = advance(transition, 1, at);
        smooth.advance(at, theme.reduced);
        var material = theme.effective(preferredMaterial);
        try (var stage = StarLifterProfile.begin("UltimateTerminal.Backdrop", true)) {
            g.fill(0, 0, width, height, alpha(theme.color(BACKGROUND), 117));
            theme.panel(g, left, top, panelW, panelH, mx, my, material, opened);
        }
        g.fillGradient(bodyX + 3, bodyY + 3, bodyX + bodyW - 3, bodyY + Math.max(3, Math.min(48, bodyH)),
                alpha(theme.color(ACCENT), Math.round(8 + (1 - switched) * 36)), 0);
        line(g, left + PAD, headerY, panelW - 2 * PAD);
        line(g, left + PAD, footerY - GAP, panelW - 2 * PAD);
        icons.draw(g, "terminal", left + PAD, top + PAD - 1, 20, theme.color(ACCENT));
        write(g, heading, left + 35, top + PAD + 3, ACTION);
        float warning = advance(riskReveal, risky() ? 1 : 0, at);
        if (risky()) {
            int y = headerY - PAD - textHeight(riskLines);
            theme.surface(g, TerminalTheme.Surface.RISK, left + PAD - 3, y - 4, panelW - 2 * PAD + 6,
                    textHeight(riskLines) + 8, DANGER, warning, 0f, false, material, mx, false);
            icons.draw(g, "warning", left + PAD, y - 1, 12, theme.color(DANGER));
            write(g, riskLines, left + 24, y, DANGER);
        }
        if (page != Page.NETWORK) write(g, sourceLines, left + PAD, footerY + 4, SECONDARY);
        for (Row row : chrome) paintRow(g, row, mx, my, partial, at, material);
        if (hand != null) {
            Row first = chrome.get(1), second = chrome.get(2);
            float position = Mth.clamp(advanceRange(indicator, page.ordinal(), at), 0, PAGES.length - 1);
            int x = first.x + Math.round((second.x - first.x) * position);
            int y = first.y + Math.round((second.y - first.y) * position);
            if (side) g.fill(x + 1, y + 6, x + 3, y + first.h - 6, theme.color(ACCENT));
            else g.fill(x + 6, y + first.h - 3, x + first.w - 6, y + first.h - 1, theme.color(ACCENT));
        }
        Row hovered = null;
        g.enableScissor(bodyX, bodyY, bodyX + bodyW, bodyY + bodyH);
        try {
            int base = paintedOrigin();
            if (statusBottom > statusTop) {
                theme.surface(g, TerminalTheme.Surface.INSET, contentLeft() - 4, base + statusTop,
                        contentWidth() + 8, statusBottom - statusTop, ACCENT, 0f, 0f, false, material, mx, false);
            }
            for (int i = firstVisible(base); i < content.size(); i++) {
                Row row = content.get(i);
                int y = base + row.y;
                if (y >= bodyY + bodyH) break;
                if (y + row.h <= bodyY) continue;
                paintRow(g, row, mx, my, partial, at, material);
                if (row.kind == Kind.ITEM && hit(row, mx, my)) hovered = row;
            }
            if (viewport.maxOffset() > 0) {
                int track = bodyX + bodyW - 6;
                int thumb = bodyY + viewport.thumbTop(bodyH);
                int opacity = mx >= track - 3 && my >= bodyY && my < bodyY + bodyH ? 255 : 132;
                g.fill(track, bodyY + 1, track + 2, bodyY + bodyH - 1, theme.color(RAISED));
                g.fill(track, thumb, track + 3, thumb + viewport.thumbHeight(bodyH), alpha(theme.color(ACCENT), opacity));
            }
        } finally {
            g.disableScissor();
        }
        if (hovered != tooltipRow) {
            tooltipRow = hovered;
            tooltipReveal.snap(0);
        }
        if (hovered != null) try (var stage = StarLifterProfile.begin("UltimateTerminal.ItemTooltip", true)) {
            int offset = Math.round(3 * (1 - advance(tooltipReveal, 1, at)));
            g.renderTooltip(font, hovered.stack, mx, my + offset);
        }
        if (closingAt > 0 || opened < .996f) {
            float fade = closingAt > 0 ? Math.min(1f, (at - closingAt) / 180f) : 1 - opened;
            g.fill(0, 0, width, height, alpha(theme.color(BACKGROUND), Mth.clamp(Math.round(fade * 179), 0, 179)));
        }
    }

    private int firstVisible(int origin) {
        int low = 0, high = content.size();
        while (low < high) {
            int mid = (low + high) >>> 1;
            if (content.get(mid).y + tallestRow <= bodyY - origin) low = mid + 1;
            else high = mid;
        }
        return low;
    }

    private void paintRow(GuiGraphics g, Row row, int mx, int my, float pt, long at, Material material) {
        int y = screenY(row);
        boolean over = hit(row, mx, my);
        boolean narrowTab = !side && row.nav;
        int textX = row.x + (row.icon == null ? 6 : 26);
        int textY = y + (row.h - textHeight(row.title) - textHeight(row.description)) / 2;
        boolean chosen = row.selected.getAsBoolean();
        float on = row.interactive() ? advance(row.state, chosen ? 1 : 0, at) : 0;
        if (row.interactive()) {
            float hover = advance(row.hot, over ? 1 : 0, at);
            boolean plain = row.kind == Kind.TOGGLE || row.kind == Kind.ITEM || row.kind == Kind.SLIDER || !row.scrolls;
            boolean focusRing = focus == row;
            Ink tint = row.box == number && at < invalidUntil ? DANGER
                    : row.tone == DANGER || row.tone == WARNING ? row.tone : ACCENT;
            var surface = row.kind == Kind.FIELD ? TerminalTheme.Surface.INSET
                    : plain ? TerminalTheme.Surface.FLAT : TerminalTheme.Surface.FLOAT;
            theme.surface(g, surface, row.x, y, row.w, row.h, tint,
                    row.kind == Kind.TOGGLE ? 0 : on, hover, focusRing, material, mx, pressed == row);
            if ((row.kind == Kind.TOGGLE || row.kind == Kind.ITEM) && row.scrolls) line(g, row.x, y + row.h, row.w);
        }
        if (row.connectFlow) {
            g.fill(row.x + 11, y + (row.h + 12) / 2 + 2, row.x + 12, y + row.h + GAP + 4,
                    alpha(theme.color(ACCENT), 103));
        }
        if (row.icon != null) {
            int ix = narrowTab ? row.x + (row.w - 12) / 2 : row.x + 6;
            int iy = narrowTab ? y + 4 : y + (row.h - 12) / 2;
            if (row.id.equals("close")) ix = row.x + (row.w - 12) / 2;
            Ink ink = row.tone == DANGER ? DANGER : chosen ? ACCENT : PRIMARY;
            icons.draw(g, row.icon, ix, iy, 12, theme.color(ink));
        }
        switch (row.kind) {
            case LABEL -> write(g, row.title, row.icon == null ? row.x : textX, textY, row.tone);
            case SECTION -> {
                write(g, row.title, row.x, y, ACTION);
                line(g, row.x, y + row.h - 3, row.w);
            }
            case ACTION -> {
                if (row.id.equals("close")) return;
                if (narrowTab) {
                    int pos = y + 17;
                    for (int i = 0; i < row.title.size(); i++) {
                        g.drawString(font, row.title.get(i), row.x + (row.w - row.lineWidths[i]) / 2, pos, theme.color(ACTION), false);
                        pos += font.lineHeight;
                    }
                } else if (row.step != 0) {
                    write(g, row.title, row.x + (row.w - row.lineWidths[0]) / 2, textY, ACTION);
                } else write(g, row.title, textX, textY, ACTION);
            }
            case TOGGLE -> {
                write(g, row.title, textX, textY, ACTION);
                write(g, row.description, textX, textY + textHeight(row.title), SECONDARY);
                int x = row.x + row.w - 35, mid = y + (row.h - 12) / 2;
                box(g, x, mid, 28, 12, 6, blend(theme.color(SURFACE), theme.color(row.tone), on * .68f), 0);
                box(g, x + 2 + Math.round(16 * on), mid + 2, 8, 8, 4,
                        blend(theme.color(SECONDARY), theme.color(ACTION), on), 0);
            }
            case ITEM -> {
                try (var stage = StarLifterProfile.begin("UltimateTerminal.Item", true)) {
                    g.renderItem(row.stack, row.x + 6, y + (row.h - 16) / 2);
                }
                write(g, row.title, row.x + 28, textY, ACTION);
                write(g, row.description, row.x + 28, textY + textHeight(row.title), on > .5f ? ACCENT : SECONDARY);
                if (chosen) icons.draw(g, "confirm", row.x + row.w - 17, y + (row.h - 12) / 2, 12, theme.color(ACCENT));
            }
            case FIELD -> {
                positionBox(row);
                row.box.setTextColor(theme.color(ACTION));
                row.box.render(g, mx, my, pt);
            }
            case SLIDER -> {
                int start = row.x + 12, end = row.x + row.w - 12;
                float display = draggingSlider ? repeat : advanceRange(displayedRepeat, repeat, at);
                if (draggingSlider) displayedRepeat.snap(repeat);
                int knob = start + Math.round((end - start) * Mth.clamp(display, 0, ShanhaiUltimateTerminalConfig.MAX_REPEAT_COUNT)
                        / ShanhaiUltimateTerminalConfig.MAX_REPEAT_COUNT);
                int track = y + 10;
                g.fill(start, track, end, track + 2, theme.color(RAISED));
                g.fill(start, track, knob, track + 2, theme.color(ACCENT));
                box(g, knob - 3, track - 3, 7, 8, 3, theme.color(ACTION), 0);
                g.drawString(font, "0", start, y + 18, theme.color(SECONDARY), false);
                g.drawString(font, MAX_NUMBER, end - maxNumberWidth, y + 18, theme.color(SECONDARY), false);
                g.drawString(font, stepReadout, row.x + (row.w - stepNumberWidth) / 2, y + 18, theme.color(ACTION), false);
            }
        }
    }

    private float advance(Spring spring, float target, long at) {
        return Mth.clamp(advanceRange(spring, target, at), 0f, 1f);
    }

    private float advanceRange(Spring spring, float target, long at) {
        if (theme.reduced) spring.snap(target);
        else { spring.setTarget(target, at); spring.update(at); }
        return spring.value();
    }

    private void line(GuiGraphics g, int x, int y, int w) {
        g.fill(x, y, x + w, y + 1, alpha(theme.color(SECONDARY), 47));
    }

    private void write(GuiGraphics g, List<FormattedCharSequence> text, int x, int y, Ink ink) {
        int color = theme.color(ink);
        for (var line : text) {
            g.drawString(font, line, x, y, color, false);
            y += font.lineHeight;
        }
    }

    private int paintedOrigin() { return bodyY - (int) Math.round(viewport.offset()); }
    private int screenY(Row row) { return row.scrolls ? row.y + paintedOrigin() : row.y; }

    private boolean hit(Row row, double mx, double my) {
        if (row.scrolls && !inBody(mx, my)) return false;
        return TerminalGlassUi.hit(mx, my, row.x, screenY(row), row.w, row.h);
    }

    private boolean inBody(double x, double y) {
        return TerminalGlassUi.hit(x, y, bodyX, bodyY, bodyW, bodyH);
    }

    private void positionBox(Row row) {
        int x = row.x + 6, y = screenY(row) + (row.h - 14) / 2;
        row.box.setX(x);
        row.box.setY(y);
        row.box.setWidth(row.w - 12);
    }

    @Override public void tick() {
        if (minecraft.player == null || hand != null && !minecraft.player.getItemInHand(hand).is(DShanhaiItems.ULTIMATE_TERMINAL.get())) {
            finishClose();
            return;
        }
        long at = now();
        if (closingAt != 0) {
            if (at - closingAt >= 180) finishClose();
            return;
        }
        if (page == Page.NETWORK && hand != null) {
            if (networkStatus != null && at - statusAt > 7000) {
                networkStatus = null;
                networkLayoutChanged = true;
            }
            if (networkLayoutChanged && pressed == null && !viewport.dragging()) {
                networkLayoutChanged = false;
                rebuild(true);
            }
            if (at >= probeAt) {
                probeAt = at + 3000;
                probeId = ++nextProbe;
                ShanhaiNetwork.CHANNEL.sendToServer(new UltimateTerminalNetworkStatus.Request(hand, probeId));
            }
        }
        if (focus != null && focus.box != null) focus.box.tick();
        if (!minecraft.isWindowActive()) {
            cancelCapture();
            return;
        }
        if (holdDelta != 0 && at >= holdAt) {
            step(holdDelta);
            holdAt = at + Math.max(85, 175 - ++holdCount * 12L);
        }
    }

    private void step(int delta) {
        int before = repeat;
        setRepeat(repeat + delta, true);
        if (repeat != before) ShopUiSounds.step(holdCount);
        else if (holdCount == 0) ShopUiSounds.limit();
    }

    private void slide(double x, boolean fine) {
        if (pressed == null) return;
        double length = Math.max(1, pressed.w - 24);
        int max = ShanhaiUltimateTerminalConfig.MAX_REPEAT_COUNT;
        int value = fine ? dragRepeat + (int) Math.round((x - dragX) * max / length / 10)
                : (int) Math.round((x - pressed.x - 12) * max / length);
        setRepeat(value, true);
    }

    private double dragX;
    private int dragRepeat;

    @Override public boolean mouseClicked(double x, double y, int button) {
        if (button != 0 || closingAt != 0) return false;
        if (inBody(x, y) && x >= bodyX + bodyW - 8 && viewport.beginDrag(y - bodyY, bodyH)) {
            smooth.synchronize();
            return true;
        }
        for (Row row : controls) {
            if (!hit(row, x, y)) continue;
            setControlFocus(row, false);
            pressed = row;
            if (row.box != null) {
                positionBox(row);
                row.box.mouseClicked(x, y, button);
            } else if (row.kind == Kind.SLIDER) {
                draggingSlider = true;
                dragX = x;
                dragRepeat = repeat;
                slide(x, hasShiftDown());
            } else if (row.step != 0) {
                holdDelta = row.step;
                holdCount = 0;
                holdAt = now() + 370;
                step(holdDelta);
            }
            return true;
        }
        setControlFocus(null, false);
        return false;
    }

    @Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (button != 0) return false;
        if (draggingSlider) { slide(x, hasShiftDown()); return true; }
        if (viewport.dragging()) {
            viewport.dragTo(y - bodyY, bodyH);
            smooth.synchronize();
            return true;
        }
        return pressed != null && pressed.box != null && pressed.box.mouseDragged(x, y, button, dx, dy);
    }

    @Override public boolean mouseReleased(double x, double y, int button) {
        if (button != 0) return false;
        Row row = pressed;
        boolean dragging = draggingSlider || viewport.endDrag();
        cancelCapture();
        if (row != null && !dragging && row.step == 0 && row.action != null && hit(row, x, y)) activate(row);
        return dragging || row != null;
    }

    private void cancelCapture() {
        pressed = null;
        holdDelta = 0;
        holdCount = 0;
        draggingSlider = false;
        if (viewport.cancelDrag()) smooth.synchronize();
    }

    @Override public boolean mouseScrolled(double x, double y, double amount) {
        if (!inBody(x, y) || closingAt != 0) return false;
        smooth.scrollBy(-amount * 31, now(), theme.reduced);
        return true;
    }

    private void activate(Row row) {
        if (row.step == 0) ShopUiSounds.click();
        if (row.action != null) row.action.run();
    }

    private void setControlFocus(Row row, boolean reveal) {
        if (focus != null && focus.box != null && focus != row) {
            focus.box.setFocused(false);
            if (focus.box == number) setRepeat(repeat, true);
        }
        focus = row;
        if (row == null) return;
        if (row.box != null) row.box.setFocused(true);
        if (reveal && row.scrolls) {
            double offset = viewport.offset();
            if (row.y < offset) viewport.scrollTo(row.y);
            else if (row.y + row.h > offset + bodyH) viewport.scrollTo(Math.min(row.y, row.y + row.h - bodyH));
            smooth.synchronize();
        }
    }

    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        if (closingAt != 0) return true;
        if (key == GLFW_KEY_ESCAPE) {
            if (pressed != null || viewport.dragging()) cancelCapture();
            else if (focus != null && focus.box != null) setControlFocus(null, false);
            else if (page != Page.BUILD && hand != null) showPage(Page.BUILD);
            else onClose();
            return true;
        }
        if (key == GLFW_KEY_TAB) {
            int index = controls.indexOf(focus);
            int next = index < 0 ? (hasShiftDown() ? controls.size() - 1 : 0)
                    : Math.floorMod(index + (hasShiftDown() ? -1 : 1), controls.size());
            setControlFocus(controls.get(next), true);
            return true;
        }
        if (focus != null && focus.box != null) {
            if (key == GLFW_KEY_ENTER || key == GLFW_KEY_KP_ENTER) { setControlFocus(null, false); return true; }
            return focus.box.keyPressed(key, scan, modifiers);
        }
        if (key == GLFW_KEY_G) { showPage(Page.GUIDE); return true; }
        if (focus != null && focus.kind == Kind.SLIDER) {
            switch (key) {
                case GLFW_KEY_LEFT -> step(hasShiftDown() ? -10 : -1);
                case GLFW_KEY_RIGHT -> step(hasShiftDown() ? 10 : 1);
                case GLFW_KEY_HOME -> setRepeat(0, true);
                case GLFW_KEY_END -> setRepeat(ShanhaiUltimateTerminalConfig.MAX_REPEAT_COUNT, true);
                default -> { return navigate(key); }
            }
            return true;
        }
        if (focus != null && (key == GLFW_KEY_ENTER || key == GLFW_KEY_KP_ENTER || key == GLFW_KEY_SPACE)) {
            activate(focus);
            return true;
        }
        return navigate(key);
    }

    private boolean navigate(int key) {
        int move = switch (key) {
            case GLFW_KEY_UP, GLFW_KEY_LEFT -> -1;
            case GLFW_KEY_DOWN, GLFW_KEY_RIGHT -> 1;
            default -> 0;
        };
        if (move == 0) return false;
        int current = controls.indexOf(focus);
        setControlFocus(controls.get(current < 0 ? 0 : Mth.clamp(current + move, 0, controls.size() - 1)), true);
        return true;
    }

    @Override public boolean charTyped(char character, int modifiers) {
        return closingAt == 0 && focus != null && focus.box != null && focus.box.charTyped(character, modifiers);
    }

    @Override protected void updateNarratedWidget(NarrationElementOutput output) {
        if (focus == null) return;
        output.add(NarratedElementType.TITLE, focus.label);
        if (focus.kind == Kind.TOGGLE || focus.kind == Kind.ITEM)
            output.add(NarratedElementType.HINT, Component.translatable(TOOLTIP + (focus.selected.getAsBoolean() ? "state_on" : "state_off")));
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override public void onClose() {
        cancelCapture();
        setControlFocus(null, false);
        if (theme.reduced) finishClose();
        else if (closingAt == 0) { closingAt = now(); ShopUiSounds.click(); }
    }

    private void finishClose() { minecraft.setScreen(previous); }

    @Override public void removed() {
        cancelCapture();
        GaussBlur.clear();
        GaussBlur.clearTopLayer();
        super.removed();
    }
}
