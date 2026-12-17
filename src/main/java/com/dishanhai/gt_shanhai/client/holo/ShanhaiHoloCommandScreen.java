package com.dishanhai.gt_shanhai.client.holo;

import net.minecraft.SharedConstants;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.font.TextFieldHelper;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.lwjgl.glfw.GLFW;

/** 透明的原生文本接收层。编辑与选区画在世界里的输入行，Esc 只归还键盘。 */
@OnlyIn(Dist.CLIENT)
public final class ShanhaiHoloCommandScreen extends Screen {
    private TextFieldHelper editor;
    private boolean enterDown;
    private String windowText = "";
    private String[] lines = {};
    private String draft;

    public ShanhaiHoloCommandScreen() {
        this(false);
    }

    ShanhaiHoloCommandScreen(boolean openedWithEnter) {
        super(Component.translatable("gt_shanhai.holo.command.title"));
        enterDown = openedWithEnter;
    }

    @Override
    protected void init() {
        ShanhaiHoloMenuInput.cancelCommandConfirmation();
        if (editor == null) {
            editor = new TextFieldHelper(ShanhaiHoloMenuPanel::command, this::replace,
                    minecraft.keyboardHandler::getClipboard, minecraft.keyboardHandler::setClipboard,
                    text -> {
                        if (accepts(text)) return true;
                        ShanhaiHoloMenuInput.invalidInput();
                        return false;
                    });
        }
        updateWindow();
    }

    static boolean accepts(String text) {
        return text.length() <= ShanhaiHoloMenuPanel.MAX_COMMAND_CHARS && SharedConstants.filterText(text).equals(text);
    }

    private void replace(String text) {
        ShanhaiHoloMenuInput.edited();
        ShanhaiHoloMenuPanel.clear();
        for (int i = 0; i < text.length(); i++) ShanhaiHoloMenuPanel.append(text.charAt(i));
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {}

    @Override
    public void renderBackground(GuiGraphics graphics) {}

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static boolean enter(int key) {
        return key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER;
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            onClose();
            return true;
        }
        if (enter(key)) {
            // 屏幕由 Enter 打开时也必须先松键；系统长按重复不能越过预览。
            if (!enterDown) ShanhaiHoloMenuInput.submitCommand(ShanhaiHoloMenuPanel.command(), "screen");
            enterDown = true;
            return true;
        }
        // Vanilla selection, delete and clipboard semantics. Ctrl+A must not erase the draft.
        editor.keyPressed(key);
        updateWindow();
        return true;
    }

    @Override
    public boolean keyReleased(int key, int scanCode, int modifiers) {
        if (enter(key)) enterDown = false;
        return true;
    }

    @Override
    public boolean charTyped(char c, int modifiers) {
        editor.charTyped(c);
        updateWindow();
        return true;
    }

    private void updateWindow() {
        String text = ShanhaiHoloMenuPanel.command();
        windowText = window(text, editor.getCursorPos(), editor.getSelectionPos());
        if (!text.equals(draft)) {
            draft = text;
            lines = reviewLines(text);
        }
    }

    /** 按码点而非 UTF-16 单元截取；光标、选区和两侧溢出一起可见。 */
    static String window(String text, int cursor, int selection) {
        int size = ShanhaiHoloMenuPanel.VISIBLE_COMMAND_CHARS - 4;
        int count = text.codePointCount(0, text.length());
        int start = Math.max(0, Math.min(count - size, text.codePointCount(0, cursor) - size / 2));
        int left = text.offsetByCodePoints(0, start);
        int right = text.offsetByCodePoints(left, Math.min(size, count - start));
        var line = new StringBuilder();
        if (left > 0) line.append('…');
        for (int i = left; i <= right; i++) {
            if (i == cursor) line.append('|');
            if (selection != cursor && i == selection) line.append(selection < cursor ? '[' : ']');
            if (i < right) line.append(text.charAt(i));
        }
        if (right < text.length()) line.append('…');
        return line.toString();
    }

    /** Lossless read-back, including spaces, alongside the cursor window. Never split a surrogate pair. */
    static String[] reviewLines(String text) {
        int points = text.codePointCount(0, text.length());
        String[] lines = new String[(points + 31) / 32];
        for (int i = 0, start = 0; i < lines.length; i++) {
            int end = text.offsetByCodePoints(start, Math.min(points, 32));
            lines[i] = text.substring(start, end);
            start = end;
            points -= 32;
        }
        return lines;
    }

    String[] review() {
        return lines;
    }

    String windowText() {
        return windowText;
    }

    @Override
    public void removed() {
        ShanhaiHoloMenuInput.cancelCommandConfirmation();
        super.removed();
    }
}
