package com.dishanhai.gt_shanhai.client.gui.terminal;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.common.item.DShanhaiItems;
import com.dishanhai.gt_shanhai.common.item.ShanhaiUltimateTerminalConfig;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.gtlcore.gtlcore.common.block.BlockMap;

import java.util.List;

import static com.dishanhai.gt_shanhai.common.item.ShanhaiUltimateTerminalConfig.*;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_G;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_SHIFT;

@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT)
public final class UltimateTerminalTooltip {
    private static final String GUI = "gui.gt_shanhai.ultimate_terminal.";
    private static final String TIP = "tooltip.gt_shanhai.ultimate_terminal.";

    private UltimateTerminalTooltip() {}

    public static void append(ItemStack original, List<Component> lines) {
        ItemStack stack = original.copy();
        boolean dismantle = isDismantleMode(stack);
        boolean absolute = isAbsoluteReplaceMode(stack);
        boolean ae = isAeMode(stack);
        boolean order = isOrderMode(stack);
        boolean modules = isModuleCheckMode(stack);
        boolean detailed = Screen.hasShiftDown();
        lines.add(Component.translatable(TIP + "device").withStyle(ChatFormatting.GRAY));
        lines.add(value("repeat", Component.translatable(TIP + "repeat_value", getRepeatCount(stack))));
        lines.add(state("ae_mode", ae));
        lines.add(value("order_mode", Component.translatable(GUI + (!order ? "order_config_off"
                : dismantle ? "order_config_dismantle" : ae ? "order_config_pending" : "order_config_ae_off"))));
        lines.add(state("no_chamber", isNoChamberMode(stack)));
        if (dismantle) lines.add(risk("risk_dismantle.desc"));
        else if (absolute) lines.add(risk("risk_absolute.desc"));
        if (detailed) {
            lines.add(state("mirror", isMirrored(stack)));
            lines.add(state("replace", isReplaceMode(stack)));
            lines.add(state("module_check", modules));
            var family = getReplacementFamily(stack);
            var mapped = BlockMap.tierBlockMap.get(family);
            var options = mapped == null ? null : mapped.get();
            lines.add(options == null || options.length == 0
                    ? Component.translatable(GUI + "replacement_none")
                    : Component.translatable(GUI + "active_part",
                        options[Math.min(ShanhaiUltimateTerminalConfig.getReplacementTier(stack, family), options.length - 1)].getName()));
            var bound = getBoundAe(stack);
            lines.add(bound == null ? Component.translatable(TIP + "unbound")
                    : Component.translatable(TIP + "bound", bound.dimension().location(), bound.pos().toShortString()));
        } else {
            lines.add(Component.translatable(TIP + "compact_open").withStyle(ChatFormatting.GRAY));
            lines.add(Component.translatable(TIP + (modules ? "compact_scan_modules" : "compact_scan")).withStyle(ChatFormatting.GRAY));
            if (!dismantle) lines.add(Component.translatable(TIP + "compact_build").withStyle(ChatFormatting.GRAY));
            lines.add(Component.translatable(TIP + "details", key(GLFW_KEY_LEFT_SHIFT)).withStyle(ChatFormatting.AQUA));
        }
        if (Minecraft.getInstance().screen instanceof AbstractContainerScreen<?>)
            lines.add(Component.translatable(TIP + "guide_key", key(GLFW_KEY_G)).withStyle(ChatFormatting.AQUA));
    }

    private static Component key(int code) { return InputConstants.Type.KEYSYM.getOrCreate(code).getDisplayName(); }

    private static Component risk(String key) {
        return Component.translatable(GUI + key).withStyle(ChatFormatting.RED);
    }

    private static Component state(String label, boolean on) {
        return value(label, Component.translatable(TIP + (on ? "state_on" : "state_off")));
    }

    private static Component value(String label, Component state) {
        return Component.translatable(TIP + "value", Component.translatable(GUI + label), state).withStyle(ChatFormatting.GRAY);
    }

    @SubscribeEvent
    public static void guideKey(ScreenEvent.KeyPressed.Pre event) {
        if (event.getKeyCode() != GLFW_KEY_G || !(event.getScreen() instanceof AbstractContainerScreen<?> screen)) return;
        if (screen.getFocused() instanceof net.minecraft.client.gui.components.EditBox edit && edit.isFocused()) return;
        var slot = screen.getSlotUnderMouse();
        if (slot == null || !screen.getMenu().getCarried().isEmpty()
                || !slot.getItem().is(DShanhaiItems.ULTIMATE_TERMINAL.get())) return;
        Minecraft.getInstance().setScreen(UltimateTerminalScreen.guide(slot.getItem(), screen));
        event.setCanceled(true);
    }
}
