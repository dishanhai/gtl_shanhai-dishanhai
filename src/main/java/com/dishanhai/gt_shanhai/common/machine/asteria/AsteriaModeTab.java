package com.dishanhai.gt_shanhai.common.machine.asteria;

import com.dishanhai.gt_shanhai.common.machine.MachineEditAccess;
import com.gregtechceu.gtceu.api.gui.GuiTextures;
import com.gregtechceu.gtceu.api.gui.fancy.FancyMachineUIWidget;
import com.gregtechceu.gtceu.api.machine.fancyconfigurator.MachineModeFancyConfigurator;
import com.lowdragmc.lowdraglib.gui.editor.ColorPattern;
import com.lowdragmc.lowdraglib.gui.texture.GuiTextureGroup;
import com.lowdragmc.lowdraglib.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib.gui.texture.ResourceBorderTexture;
import com.lowdragmc.lowdraglib.gui.texture.TextTexture;
import com.lowdragmc.lowdraglib.gui.widget.ButtonWidget;
import com.lowdragmc.lowdraglib.gui.widget.ImageWidget;
import com.lowdragmc.lowdraglib.gui.widget.Widget;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

/** Keep GTL's mode synchronisation while displaying the local name only on this controller. */
final class AsteriaModeTab extends MachineModeFancyConfigurator {
    private final AsteriaMachine controller;

    AsteriaModeTab(AsteriaMachine machine) {
        super(machine);
        controller = machine;
    }

    @Override
    public Widget createMainPage(FancyMachineUIWidget widget) {
        var group = new org.gtlcore.gtlcore.api.gui.MachineModeConfigurator(0, 0, 140, 44, machine);
        group.setBackground(GuiTextures.BACKGROUND_INVERSE);
        for (int i = 0; i < 2; i++) {
            int index = i;
            String key = i == 0 ? "gtceu.asteria_mining" : "gtceu.asteria_collection";
            group.addWidget(new ButtonWidget(2, 2 + i * 20, 136, 20, IGuiTexture.EMPTY, click -> {
                var gui = group.getGui();
                if (!click.isRemote && gui.entityPlayer instanceof ServerPlayer player && !player.isSpectator()
                        && gui.holder == controller && gui.getModularUIContainer() == player.containerMenu
                        && controller.getLevel() == player.serverLevel() && !controller.isInValid()
                        && MachineEditAccess.allowed(player, controller.getPos())) controller.setActiveRecipeType(index);
            }));
            group.addWidget(new ImageWidget(2, 2 + i * 20, 136, 20, () -> new GuiTextureGroup(
                    ResourceBorderTexture.BUTTON_COMMON.copy()
                            .setColor(machine.getActiveRecipeType() == index ? ColorPattern.CYAN.color : -1),
                    new TextTexture(key).setWidth(136).setType(TextTexture.TextType.ROLL))));
        }
        return group;
    }

    @Override
    public List<Component> getTabTooltips() {
        return List.of(getTitle());
    }
}
