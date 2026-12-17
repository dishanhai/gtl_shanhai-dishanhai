package com.dishanhai.gt_shanhai.common.machine.asteria;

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

import java.util.List;

/** Keep GTL's mode synchronisation while displaying the local name only on this controller. */
final class AsteriaModeTab extends MachineModeFancyConfigurator {
    AsteriaModeTab(AsteriaMachine machine) {
        super(machine);
    }

    @Override
    public Widget createMainPage(FancyMachineUIWidget widget) {
        var group = new org.gtlcore.gtlcore.api.gui.MachineModeConfigurator(0, 0, 140, 44, machine);
        group.setBackground(GuiTextures.BACKGROUND_INVERSE);
        for (int i = 0; i < 2; i++) {
            int index = i;
            String key = i == 0 ? "gtceu.asteria_mining" : AsteriaMachine.TEXT + "miner_module";
            group.addWidget(new ButtonWidget(2, 2 + i * 20, 136, 20, IGuiTexture.EMPTY, click -> {
                if (!click.isRemote) machine.setActiveRecipeType(index);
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
