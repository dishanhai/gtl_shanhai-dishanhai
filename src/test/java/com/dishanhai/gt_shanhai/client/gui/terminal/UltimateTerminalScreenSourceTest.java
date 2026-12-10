package com.dishanhai.gt_shanhai.client.gui.terminal;

import org.junit.jupiter.api.Test;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;

/** Guards the terminal entry point, foreground isolation, and server setting bindings. */
class UltimateTerminalScreenSourceTest {
    private static final Path ROOT = Path.of("src/main/java/com/dishanhai/gt_shanhai/");

    @Test void screenSharesGlassMotionAndCleansUp() throws Exception {
        String screen = Files.readString(ROOT.resolve("client/gui/terminal/UltimateTerminalScreen.java"));
        assertTrue(screen.contains("extends Screen"));
        String theme = Files.readString(ROOT.resolve("client/gui/terminal/TerminalTheme.java"));
        assertTrue(theme.contains("GlassBlur.tryBackdrop"));
        assertTrue(screen.indexOf("theme.panel(") < screen.indexOf("paintRow(g, row"));
        assertFalse(screen.contains("GlassBlur.requestPage"));
        String icons = Files.readString(ROOT.resolve("client/gui/terminal/TerminalIcons.java"));
        assertTrue(icons.contains("SimplePreparableReloadListener"));
        assertTrue(icons.indexOf("private static BufferedImage rasterize") < icons.indexOf("void draw(GuiGraphics"));
        String shared = Files.readString(ROOT.resolve("client/gui/terminal/TerminalGlassUi.java"));
        assertTrue(shared.contains("reduceMotion()"));
        assertTrue(screen.contains("theme.reduced"));
        assertTrue(screen.contains("void removed()"));
        assertTrue(screen.contains("GaussBlur.clear()"));
        assertTrue(screen.contains("GaussBlur.clearTopLayer()"));
        String rendering = screen.substring(screen.indexOf("void render(GuiGraphics"), screen.indexOf("private int firstVisible"));
        assertFalse(rendering.contains("warmUp()"));
        assertFalse(rendering.contains("font.width("));
        for (String forbidden : new String[]{"TextType.HIDE", "LEFT_HIDE", ".substring(", "trimText(", "plainSubstrByWidth("})
            assertFalse(screen.contains(forbidden), forbidden);
        assertTrue(Files.readString(ROOT.resolve("client/ClientInit.java"))
                .contains("instanceof com.dishanhai.gt_shanhai.client.gui.terminal.UltimateTerminalScreen"));
    }

    @Test void screenCoversEverySettingTheOldUiExposed() throws Exception {
        String screen = Files.readString(ROOT.resolve("client/gui/terminal/UltimateTerminalScreen.java"));
        for (String field : new String[]{"MIRROR", "REPLACE", "ABSOLUTE_REPLACE", "AE_MODE", "NO_CHAMBER", "DISMANTLE", "MODULE_CHECK"})
            assertTrue(screen.contains("Field." + field), field);
        for (String key : new String[]{"mirror", "replace", "absolute_replace", "ae_mode", "no_chamber", "dismantle", "module_check"})
            assertTrue(screen.contains("\"" + key + "\""), key);
        assertTrue(screen.contains("Field.REPEAT"));
        assertTrue(screen.contains("Field.REPLACEMENT"));
        // 讀取只能用副本：Config.get 會補寫 Version / UUID。
        assertTrue(screen.contains(".copy()"));
    }

    @Test void behaviorOpensScreenInsteadOfModularUi() throws Exception {
        String behavior = Files.readString(ROOT.resolve("common/item/ShanhaiUltimateTerminalBehavior.java"));
        assertTrue(behavior.contains("UltimateTerminalScreenOpener.open"));
        assertFalse(behavior.contains("ModularUI"));
        assertFalse(behavior.contains("IItemUIFactory"));
        assertFalse(behavior.contains("BlockMapSelectorWidget"));
    }

    @Test void packetRevalidatesHeldItemAndTier() throws Exception {
        String packet = Files.readString(ROOT.resolve("network/UltimateTerminalConfigPacket.java"));
        assertTrue(packet.contains("DShanhaiItems.ULTIMATE_TERMINAL"));
        assertTrue(packet.contains("BlockMap.tierBlockMap"));
        assertTrue(packet.contains("ShanhaiTerminalCraftingManager.clear"));
        assertTrue(Files.readString(ROOT.resolve("network/ShanhaiNetwork.java"))
                .contains("UltimateTerminalConfigPacket.class"));
    }
}
