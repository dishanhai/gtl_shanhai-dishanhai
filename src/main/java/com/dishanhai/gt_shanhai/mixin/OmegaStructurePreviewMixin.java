package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.client.gui.primordial.OmegaFrame;
import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialIdentity;
import com.gregtechceu.gtceu.api.machine.MultiblockMachineDefinition;
import com.lowdragmc.lowdraglib.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib.gui.widget.SceneWidget;
import com.lowdragmc.lowdraglib.gui.widget.Widget;
import org.gtlcore.gtlcore.api.gui.PatternPreviewWidget;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.Supplier;

/** The GTLCore widget is shared by the JEI, EMI and engineering archive blueprint entry points. */
@Mixin(value = PatternPreviewWidget.class, remap = false)
public abstract class OmegaStructurePreviewMixin {
    @Shadow @Final private MultiblockMachineDefinition controllerDefinition;

    @Inject(method = "getPatternWidget", at = @At("RETURN"))
    private static void gtShanhai$themeBlueprint(MultiblockMachineDefinition definition,
                                               CallbackInfoReturnable<PatternPreviewWidget> result) {
        if (!PrimordialIdentity.isProjectDevice(definition.getId())) return;
        var widget = result.getReturnValue();
        widget.setBackground(OmegaFrame.panelTexture());
        for (Widget child : widget.widgets) {
            if (child instanceof SceneWidget scene) scene.setClearColor(0xff100e0c);
        }
        OmegaFrame.themeWidgets(widget);
    }

    @Inject(method = "refreshMaterialSlots", at = @At("RETURN"))
    private void gtShanhai$themeMaterials(CallbackInfo ci) {
        if (PrimordialIdentity.isProjectDevice(controllerDefinition.getId())) {
            OmegaFrame.themeWidgets((PatternPreviewWidget) (Object) this);
        }
    }

    @Inject(method = "controlTexture", at = @At("HEAD"), cancellable = true)
    private void gtShanhai$themeLayerControl(Supplier<String> label, CallbackInfoReturnable<IGuiTexture> result) {
        if (PrimordialIdentity.isProjectDevice(controllerDefinition.getId())) {
            result.setReturnValue(OmegaFrame.structureControl(label));
        }
    }
}
