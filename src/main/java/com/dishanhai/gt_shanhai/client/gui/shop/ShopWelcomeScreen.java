package com.dishanhai.gt_shanhai.client.gui.shop;

import com.dishanhai.sh_better_ui.client.api.MaterialsApi.ThemeChoice;
import com.dishanhai.sh_better_ui.client.glass.GlassPalette;
import com.dishanhai.sh_better_ui.client.gui.scaled.GuiMotion;
import com.dishanhai.sh_better_ui.client.gui.scaled.GuiRenderUtil;
import com.dishanhai.sh_better_ui.client.gui.scaled.Spring;
import com.dishanhai.gt_shanhai.client.shop.ClientShopUiSettings;
import com.dishanhai.gt_shanhai.client.shop.ClientShopAvailability;
import com.dishanhai.gt_shanhai.network.ShanhaiNetwork;
import com.dishanhai.gt_shanhai.network.ShopAvailabilityPacket;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.function.Supplier;

/**
 * 商店初始化向导（山海署名，客户端）：三页功能介绍、商店启用页与偏好设置页。
 *
 * <p>偏好页只放最影响观感的几项：界面主题（点选即刻整页预览）、减少动效、商店音效、记住选取与搜索。
 * 「完成」把选择存进 {@link ClientShopUiSettings} 并记下已完成；「跳过」/ESC 只记已完成，不改任何设置。
 * 之后可在「商店设置」底栏的「商店导览」重看。</p>
 */
public class ShopWelcomeScreen extends ShopScaledScreen {

    private static final int GOLD = -22016;
    private static final int GRAY = -5592406;
    private static final int WHITE = -1;

    private static final int TARGET_W = 380;
    private static final int TARGET_H = 320;
    private static final int HEADER_H = 22;
    private static final int FOOTER_H = 30;
    private static final int PAD = 14;
    private static final int BTN_H = 16;
    private static final int CARD_H = 64;
    private static final int THEMES_PER_PAGE = 3;
    private static final int THEME_NAV_W = 28;

    private static final String TEXT = "gt_shanhai.shop.welcome.";
    private static final String[] PAGE_TITLES = {"browse", "wallet", "settings"};
    private static final String[][] PAGE_ITEMS = {
            {"purchase", "cart", "favorites", "limits"},
            {"currency", "exchange", "membership", "deposit"},
            {"backpack", "ae", "options"},
    };
    private static final int PAGE_ACCESS = PAGE_ITEMS.length;
    private static final int PAGE_SETUP = PAGE_ITEMS.length + 1;
    private static final int PAGE_COUNT = PAGE_ITEMS.length + 2;

    private static final String[] TOGGLES = {"motion", "sounds", "remember"};

    private final Supplier<Screen> next;
    /** 预览（测试命令）：结束时不写「已完成」标记，其余照常。 */
    private final boolean preview;
    private final Spring openMotion = Spring.opening(Spring.PANEL);
    private int page;
    private String shopTheme = ClientShopUiSettings.shopTheme();
    private int themePage;
    private boolean themeEdited;
    private boolean reduceMotion = ClientShopUiSettings.localReduceMotion();
    private boolean uiSounds = ClientShopUiSettings.uiSounds();
    private boolean rememberView = ClientShopUiSettings.rememberShopView();
    private boolean personalDisabled = ClientShopUiSettings.shopDisabled();
    private boolean globalDisabled = ClientShopAvailability.globalDisabled();
    private boolean globalEdited;
    private boolean awaitingGlobalSave;
    private boolean availabilityOnly;
    private boolean focusGlobalSetting;
    private int left, top, panelWidth, panelHeight;
    private ShopNativeButton operationGuideButton;
    private final ShopControlInput footerInput = new ShopControlInput();

    /** @param next 向导结束后要去的界面（首次打开=商店本体，从设置页重看=回设置页）。 */
    public ShopWelcomeScreen(Supplier<Screen> next) {
        this(next, false);
    }

    public ShopWelcomeScreen(Supplier<Screen> next, boolean preview) {
        super(Component.translatable(TEXT + "title"));
        this.next = next;
        this.preview = preview;
        this.targetWidth = TARGET_W;
        this.targetHeight = TARGET_H;
        this.useOffset = false;
        this.minScale = 0.1f;
        this.maxScale = Float.MAX_VALUE;
        if (Minecraft.getInstance().getConnection() != null) {
            ShanhaiNetwork.CHANNEL.sendToServer(ShopAvailabilityPacket.query());
        }
    }

    /** 已禁用时仍提供恢复入口，跳过介绍，直接打开启用页。 */
    public static ShopWelcomeScreen availability(Supplier<Screen> next) {
        ShopWelcomeScreen screen = new ShopWelcomeScreen(next);
        screen.page = PAGE_ACCESS;
        screen.availabilityOnly = true;
        return screen;
    }

    public void onAvailabilitySynced(boolean updateResult) {
        if (!globalEdited) globalDisabled = ClientShopAvailability.globalDisabled();
        if (awaitingGlobalSave && updateResult) {
            awaitingGlobalSave = false;
            globalDisabled = ClientShopAvailability.globalDisabled();
            complete();
        }
    }

    public static ShopWelcomeScreen availability(Supplier<Screen> next, boolean focusGlobal) {
        ShopWelcomeScreen screen = availability(next);
        screen.focusGlobalSetting = focusGlobal;
        return screen;
    }

    @Override
    protected ShopTheme screenTheme() {
        return themeEdited ? ShopTheme.of(shopTheme) : super.screenTheme();
    }

    @Override
    protected void initScaled() {
        if (!globalEdited) globalDisabled = ClientShopAvailability.globalDisabled();
        panelWidth = Math.min(TARGET_W, vWidth - 12);
        panelHeight = Math.min(TARGET_H, vHeight - 16);
        left = (vWidth - panelWidth) / 2;
        top = (vHeight - panelHeight) / 2;
        Component practice = Component.translatable("gt_shanhai.shop.operation_guide.start");
        operationGuideButton = addWidget(new ShopNativeButton(practice,
                () -> Minecraft.getInstance().setScreen(new ShopOperationGuideScreen(this)),
                (button, graphics, mx, my) -> drawBtn(graphics, screenTheme(),
                        button.getX(), button.getY(), button.getWidth(), button.getHeight(),
                        button.getMessage().getString(), mx, my)));
        int practiceX = skipX() + 66;
        int practiceW = Math.min(nextX() - practiceX - 6, Math.max(76, this.font.width(practice) + 12));
        operationGuideButton.sync(practiceX, footerY(), Math.max(0, practiceW), BTN_H,
                practice, false, false, left, left + panelWidth);
        setPage(page);
        long window = Minecraft.getInstance().getWindow().getWindow();
        footerInput.reset(GLFW.glfwGetKey(window, GLFW.GLFW_KEY_ENTER) == GLFW.GLFW_PRESS,
                GLFW.glfwGetKey(window, GLFW.GLFW_KEY_KP_ENTER) == GLFW.GLFW_PRESS,
                GLFW.glfwGetKey(window, GLFW.GLFW_KEY_SPACE) == GLFW.GLFW_PRESS);
    }

    @Override
    public void renderBackground(GuiGraphics g) {
        if (!screenTheme().renderBackdropDim(g, this.width, this.height)) super.renderBackground(g);
    }

    // ===== 几何 =====
    private int contentX() { return left + PAD; }
    private int contentW() { return panelWidth - PAD * 2; }
    private int contentTop() { return top + HEADER_H + 10; }
    private int footerY() { return top + panelHeight - FOOTER_H + 6; }
    private int skipX() { return left + PAD; }
    private int nextW() { return 70; }
    private int nextX() { return left + panelWidth - PAD - nextW(); }
    private int prevX() { return nextX() - 6 - 60; }
    private int cardW() { return (contentW() - 8 * (THEMES_PER_PAGE - 1)) / THEMES_PER_PAGE; }
    private int cardX(int i) { return contentX() + i * (cardW() + 8); }
    private int cardY() { return contentTop() + 12; }
    private int themeNavY() { return cardY() + CARD_H + 4; }
    private int themeNavRight() { return contentX() + contentW() - THEME_NAV_W; }

    private String visibleThemeId() {
        return themeEdited ? shopTheme : ShopTheme.visibleId(shopTheme, screenAppearance().materialId());
    }

    private static int themePageCount(List<ThemeChoice> choices) {
        return Math.max(1, (choices.size() + THEMES_PER_PAGE - 1) / THEMES_PER_PAGE);
    }

    private List<ThemeChoice> visibleThemes(List<ThemeChoice> choices) {
        themePage = Math.min(themePage, themePageCount(choices) - 1);
        return themesOnPage(choices, themePage);
    }

    static List<ThemeChoice> themesOnPage(List<ThemeChoice> choices, int page) {
        int start = page * THEMES_PER_PAGE;
        return choices.subList(start, Math.min(choices.size(), start + THEMES_PER_PAGE));
    }

    private void showTheme(String id) {
        var choices = ShopTheme.choices();
        for (int i = 0; i < choices.size(); i++) {
            if (choices.get(i).id().equals(id)) {
                themePage = i / THEMES_PER_PAGE;
                return;
            }
        }
        themePage = 0;
    }

    private void selectTheme(String id) {
        shopTheme = id;
        themeEdited = true;
    }

    private int wrappedLines(Component text) {
        return Math.max(1, this.font.split(text, contentW()).size());
    }

    private int toggleRowsTop() { return themeNavY() + BTN_H + 6; }

    /** 第 i 个开关按钮的 Y：每行 = 按钮 + 换行后的说明 + 间距。 */
    private int toggleY(int i) {
        int y = toggleRowsTop();
        for (int k = 0; k < i; k++) {
            y += BTN_H + wrappedLines(Component.translatable(TEXT + TOGGLES[k] + ".hint")) * 10 + 8;
        }
        return y;
    }

    // ===== 渲染 =====
    @Override
    protected void renderScaledBackground(GuiGraphics g, int mx, int my, float pt) {
        openMotion.update(System.currentTimeMillis());
        float scale = screenReducedMotion() ? 1f : GuiMotion.panelScale(openMotion.value());
        boolean opening = scale < 0.9995f;
        if (opening) {
            g.pose().pushPose();
            GuiRenderUtil.scaleAt(g, left + panelWidth / 2f, top + panelHeight / 2f, scale);
        }
        try {
            drawPanel(g, mx, my);
        } finally {
            if (opening) g.pose().popPose();
        }
    }

    private void drawPanel(GuiGraphics g, int mx, int my) {
        ShopTheme t = screenTheme();
        t.rootPanel(g, left, top, panelWidth, panelHeight,
                left + 5, top + HEADER_H, panelWidth - 10, panelHeight - HEADER_H - 5);
        int head = t.glass ? GlassPalette.TEXT_HEAD : GOLD;
        g.drawString(this.font, getTitle(), left + 10, top + 7, head, !t.glass);
        Component pageNo = availabilityOnly ? Component.translatable(TEXT + "access")
                : Component.translatable(TEXT + "page", page + 1, PAGE_COUNT);
        g.drawString(this.font, pageNo, left + panelWidth - 10 - this.font.width(pageNo), top + 7,
                t.glass ? GlassPalette.TEXT_MUTED : GRAY, !t.glass);

        if (page == PAGE_ACCESS) drawAvailabilityPage(g, t, mx, my);
        else if (page == PAGE_SETUP) drawSetupPage(g, t, mx, my);
        else drawIntroPage(g, t);

        drawFooter(g, t, mx, my);
    }

    private void drawIntroPage(GuiGraphics g, ShopTheme t) {
        int accent = t.glass ? GlassPalette.ACCENT : GOLD;
        int body = t.glass ? GlassPalette.TEXT : WHITE;
        int y = contentTop();
        g.drawString(this.font, Component.translatable(TEXT + PAGE_TITLES[page]), contentX(), y, accent, !t.glass);
        y += 16;
        for (String item : PAGE_ITEMS[page]) {
            Component title = Component.translatable(TEXT + item + ".title");
            g.drawString(this.font, title, contentX(), y, t.glass ? GlassPalette.TEXT_HEAD : GOLD, !t.glass);
            y += 11;
            y = drawWrapped(g, Component.translatable(TEXT + item + ".body"),
                    contentX() + 6, y, contentW() - 6, body, !t.glass) + 7;
        }
    }

    private void drawSetupPage(GuiGraphics g, ShopTheme t, int mx, int my) {
        int accent = t.glass ? GlassPalette.ACCENT : GOLD;
        g.drawString(this.font, Component.translatable(TEXT + "preferences"),
                contentX(), contentTop(), accent, !t.glass);
        var choices = ShopTheme.choices();
        var visible = visibleThemes(choices);
        String selected = visibleThemeId();
        for (int i = 0; i < visible.size(); i++) {
            var choice = visible.get(i);
            drawThemeCard(g, i, choice, choice.id().equals(selected), mx, my);
        }
        int pages = themePageCount(choices);
        if (pages > 1) {
            int y = themeNavY();
            if (themePage > 0) drawBtn(g, t, contentX(), y, THEME_NAV_W, BTN_H, "‹", mx, my);
            if (themePage < pages - 1) drawBtn(g, t, themeNavRight(), y, THEME_NAV_W, BTN_H, "›", mx, my);
            Component pageLabel = Component.translatable("gt_shanhai.shop.theme.pages", themePage + 1, pages);
            g.drawCenteredString(this.font, pageLabel, left + panelWidth / 2, y + 4, accent);
        }

        boolean[] enabled = {reduceMotion, uiSounds, rememberView};
        for (int i = 0; i < TOGGLES.length; i++) {
            int y = toggleY(i);
            String key = TOGGLES[i];
            String label = (enabled[i] ? "§a" : "§8") + toggleLabel(key, enabled[i]);
            drawBtn(g, t, contentX(), y, contentW(), BTN_H, label, mx, my);
            drawWrapped(g, Component.translatable(TEXT + key + ".hint"),
                    contentX(), y + BTN_H + 3, contentW(), t.glass ? GlassPalette.TEXT_MUTED : GRAY, !t.glass);
        }
    }

    private int accessY(int index) { return contentTop() + 26 + index * 62; }

    private void drawAvailabilityPage(GuiGraphics g, ShopTheme t, int mx, int my) {
        int body = t.glass ? GlassPalette.TEXT : WHITE;
        String heading = availabilityOnly ? (focusGlobalSetting ? "access.global" : "access.personal") : "access";
        g.drawString(this.font, Component.translatable(TEXT + heading), contentX(), contentTop(),
                t.glass ? GlassPalette.ACCENT : GOLD, !t.glass);
        drawBtn(g, t, contentX(), accessY(0), contentW(), BTN_H,
                (personalDisabled ? "§c" : "§a") + toggleLabel("access.personal_disabled", personalDisabled), mx, my);
        drawWrapped(g, Component.translatable(TEXT + "access.personal_hint"),
                contentX(), accessY(0) + BTN_H + 4, contentW(), body, !t.glass);
        if (ClientShopAvailability.canConfigureGlobal()) {
            drawBtn(g, t, contentX(), accessY(1), contentW(), BTN_H,
                    (globalDisabled ? "§c" : "§a") + toggleLabel("access.global_disabled", globalDisabled), mx, my);
            drawWrapped(g, Component.translatable(TEXT + "access.global_hint"),
                    contentX(), accessY(1) + BTN_H + 4, contentW(), body, !t.glass);
        } else {
            String status = ClientShopAvailability.globalDisabled() ? "access.global_off" : "access.global_on";
            drawWrapped(g, Component.translatable(TEXT + status), contentX(), accessY(1), contentW(), body, !t.glass);
        }
        drawWrapped(g, Component.translatable(TEXT + "access.restore", "/shanhai shopwizard"),
                contentX(), accessY(2), contentW(), body, !t.glass);
    }

    /** 主题点选卡：用它自己代表的主题画一块小底板，选中的边框亮起并标「已选」。 */
    private void drawThemeCard(GuiGraphics g, int i, ThemeChoice choice, boolean selected, int mx, int my) {
        ShopTheme preview = ShopTheme.of(choice.id());
        int x = cardX(i);
        int y = cardY();
        int w = cardW();
        boolean hover = GuiRenderUtil.isHovering(mx, my, x, y, w, CARD_H);
        int border = selected || hover ? preview.frame : preview.frameDark;
        if (preview.glass) preview.backdrop(g, x, y, w, CARD_H);
        preview.box(g, x, y, w, CARD_H, border, selected ? preview.selectBg : preview.rowBg);
        Component name = ShopTheme.name(choice);
        String legacyDescription = Component.translatableWithFallback(
                "gt_shanhai.shop.theme." + choice.id() + ".description", "").getString();
        Component description = Component.translatableWithFallback(choice.nameKey() + ".description", legacyDescription);
        int textY = y + 6;
        for (var line : this.font.split(name, w - 16).stream().limit(2).toList()) {
            g.drawString(this.font, line, x + 8, textY, preview.glass ? preview.colors.TEXT_HEAD : GOLD, !preview.glass);
            textY += 10;
        }
        for (var line : this.font.split(description, w - 16).stream().limit(2).toList()) {
            g.drawString(this.font, line, x + 8, textY, preview.glass ? preview.colors.TEXT_MUTED : GRAY, !preview.glass);
            textY += 10;
        }
        if (selected) {
            String mark = Component.translatable("gt_shanhai.shop.theme.selected").getString();
            g.drawString(this.font, mark, x + w - 8 - this.font.width(mark), y + CARD_H - 12,
                    preview.glass ? GlassPalette.OK : GOLD, !preview.glass);
        }
    }

    private void drawFooter(GuiGraphics g, ShopTheme t, int mx, int my) {
        int y = footerY();
        drawBtn(g, t, skipX(), y, 60, BTN_H, "§7" + Component.translatable(TEXT + "skip").getString(), mx, my);
        operationGuideButton.render(g, mx, my, 0f);
        if (page > 0 && !availabilityOnly) {
            drawBtn(g, t, prevX(), y, 60, BTN_H, "§e" + Component.translatable(TEXT + "previous").getString(), mx, my);
        }
        String advanceLabel = awaitingGlobalSave ? "§7" + Component.translatable(TEXT + "saving").getString()
                : availabilityOnly || page == PAGE_COUNT - 1 ? "§a" + Component.translatable("gui.done").getString()
                : "§b" + Component.translatable(TEXT + "next").getString();
        drawBtn(g, t, nextX(), y, nextW(), BTN_H, advanceLabel, mx, my);
    }

    private static String toggleLabel(String key, boolean enabled) {
        Component state = Component.translatable(enabled ? "options.on" : "options.off");
        return Component.translatable(TEXT + key + ".label", state).getString();
    }

    private void drawBtn(GuiGraphics g, ShopTheme t, int x, int y, int w, int h, String label, int mx, int my) {
        boolean hover = GuiRenderUtil.isHovering(mx, my, x, y, w, h);
        t.button(g, this.font, x, y, w, h, label, hover && t.glass ? t.frame : t.frameDark,
                hover ? t.buttonHover : t.buttonBg, WHITE);
    }

    /** 按宽度换行逐行画，返回画完后的下一行 Y；放不下就往下占行，不截断。 */
    private int drawWrapped(GuiGraphics g, Component text, int x, int y, int w, int color, boolean shadow) {
        List<FormattedCharSequence> lines = this.font.split(text, w);
        for (FormattedCharSequence line : lines) {
            g.drawString(this.font, line, x, y, color, shadow);
            y += 10;
        }
        return y;
    }

    // ===== 交互 =====
    @Override
    protected boolean universalMouseClicked(double mx, double my, int btn) {
        if (awaitingGlobalSave) return true;
        if (btn != 0) return super.universalMouseClicked(mx, my, btn);
        int fy = footerY();
        if (GuiRenderUtil.isHovering(mx, my, skipX(), fy, 60, BTN_H)) {
            finish(false);
            return true;
        }
        if (operationGuideButton.isMouseOver(mx, my)) {
            setFocused(operationGuideButton);
            return operationGuideButton.mouseClicked(mx, my, btn);
        }
        if (page > 0 && !availabilityOnly && GuiRenderUtil.isHovering(mx, my, prevX(), fy, 60, BTN_H)) {
            setPage(page - 1);
            return true;
        }
        if (GuiRenderUtil.isHovering(mx, my, nextX(), fy, nextW(), BTN_H)) {
            advance();
            return true;
        }
        if (page == PAGE_ACCESS) {
            if (GuiRenderUtil.isHovering(mx, my, contentX(), accessY(0), contentW(), BTN_H)) {
                personalDisabled = !personalDisabled;
                return true;
            }
            if (ClientShopAvailability.canConfigureGlobal()
                    && GuiRenderUtil.isHovering(mx, my, contentX(), accessY(1), contentW(), BTN_H)) {
                globalDisabled = !globalDisabled;
                globalEdited = true;
                return true;
            }
        } else if (page == PAGE_SETUP) {
            var choices = ShopTheme.choices();
            var visible = visibleThemes(choices);
            for (int i = 0; i < visible.size(); i++) {
                if (GuiRenderUtil.isHovering(mx, my, cardX(i), cardY(), cardW(), CARD_H)) {
                    selectTheme(visible.get(i).id());
                    return true;
                }
            }
            if (themePage > 0 && GuiRenderUtil.isHovering(mx, my, contentX(), themeNavY(), THEME_NAV_W, BTN_H)) {
                themePage--;
                return true;
            }
            if (themePage < themePageCount(choices) - 1
                    && GuiRenderUtil.isHovering(mx, my, themeNavRight(), themeNavY(), THEME_NAV_W, BTN_H)) {
                themePage++;
                return true;
            }
            for (int i = 0; i < TOGGLES.length; i++) {
                if (GuiRenderUtil.isHovering(mx, my, contentX(), toggleY(i), contentW(), BTN_H)) {
                    switch (i) {
                        case 0 -> reduceMotion = !reduceMotion;
                        case 1 -> uiSounds = !uiSounds;
                        default -> rememberView = !rememberView;
                    }
                    return true;
                }
            }
        }
        return super.universalMouseClicked(mx, my, btn);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (awaitingGlobalSave) return true;
        boolean guideFocused = getFocused() == operationGuideButton && operationGuideButton.active;
        if (ShopControlInput.activationKey(keyCode) && (guideFocused || keyCode != GLFW.GLFW_KEY_SPACE)) {
            if (footerInput.press(keyCode, true)) {
                if (guideFocused) operationGuideButton.keyPressed(keyCode, scanCode, modifiers);
                else advance();
            }
            return true;
        }
        if (page == PAGE_SETUP && (keyCode == GLFW.GLFW_KEY_UP || keyCode == GLFW.GLFW_KEY_DOWN)) {
            selectTheme(ShopTheme.adjacent(visibleThemeId(), keyCode == GLFW.GLFW_KEY_UP ? -1 : 1));
            showTheme(shopTheme);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_RIGHT) {
            advance();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_LEFT && page > 0 && !availabilityOnly) {
            setPage(page - 1);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        footerInput.release(keyCode);
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    private void setPage(int page) {
        this.page = page;
        boolean showGuide = page == 0 && !availabilityOnly && operationGuideButton.getWidth() > 0;
        operationGuideButton.visible = showGuide;
        operationGuideButton.active = showGuide;
        if (!showGuide && getFocused() == operationGuideButton) setFocused(null);
    }

    private void advance() {
        if (availabilityOnly || page >= PAGE_COUNT - 1) finish(true);
        else {
            setPage(page + 1);
            if (page == PAGE_SETUP) showTheme(visibleThemeId());
        }
    }

    /** ESC 等同「跳过」：只记已完成，不改设置。 */
    @Override
    public void onClose() {
        finish(false);
    }

    private void finish(boolean save) {
        if (awaitingGlobalSave) return;
        if (save) {
            if (themeEdited) ClientShopUiSettings.setShopTheme(shopTheme);
            ClientShopUiSettings.setFeedbackPrefs(reduceMotion, uiSounds);
            ClientShopUiSettings.setRememberShopView(rememberView);
            ClientShopUiSettings.setShopDisabled(personalDisabled);
            if (globalEdited && Minecraft.getInstance().getConnection() != null) {
                awaitingGlobalSave = true;
                ShanhaiNetwork.CHANNEL.sendToServer(ShopAvailabilityPacket.update(globalDisabled));
                return;
            }
        }
        complete();
    }

    private void complete() {
        if (!preview) ClientShopUiSettings.setSetupDone(true);
        Minecraft.getInstance().setScreen(next.get());
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
