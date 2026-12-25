package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.client.gui.AnnouncementEdition;
import com.dishanhai.gt_shanhai.client.gui.editorial.*;
import com.dishanhai.sh_better_ui.client.api.UiScreen;
import com.dishanhai.sh_better_ui.client.gui.display.GraphicDisplayLayout.Bounds;
import com.dishanhai.sh_common_lib.api.ulk.markdown.MarkdownDocument.Block;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.util.*;

/** Only inserts space at a marked Markdown block. All original rows and actions stay in SHCLIB. */
@Mixin(targets="com.dishanhai.sh_common_lib.api.client.announcement.AnnouncementText",remap=false)
abstract class AnnouncementFigureMixin {
    @Shadow @Final private UiScreen owner;
    @Shadow @Final private Bounds area;
    @Shadow @Final private boolean english;
    @Shadow @Final private List<Block> blocks;
    @Shadow private int height;
    @Shadow private int offset;
    @Shadow private void rebuildRows(){throw new AssertionError();}
    @Unique private List<EditorialPainter.Placed> gtShanhai$figures;
    @Unique private FigurePlate.Box gtShanhai$caption;
    @Unique private int gtShanhai$generation;
    @Unique private Map<Block, FigureCaption> gtShanhai$captions;

    @Inject(method="rebuildRows",at=@At("HEAD"))
    private void gtShanhai$clearFigures(CallbackInfo ci){
        if(gtShanhai$figures!=null)gtShanhai$figures.clear();
        if (gtShanhai$captions == null && AnnouncementEdition.reader(owner)) {
            gtShanhai$captions = FigureCaption.index(blocks);
        }
        gtShanhai$caption = null;
        gtShanhai$generation = EditorialAssets.generation();
    }

    @WrapOperation(method = "layout", at = @At(value = "INVOKE", target =
            "Lcom/dishanhai/sh_common_lib/api/client/announcement/AnnouncementInlineText;body(" +
            "Lcom/dishanhai/sh_common_lib/api/ulk/markdown/MarkdownDocument$Block;)Lnet/minecraft/network/chat/MutableComponent;"), require = 1)
    private MutableComponent gtShanhai$composition(Block block, Operation<MutableComponent> render,
                                                   @Local(argsOnly = true) int indent) {
        var caption = gtShanhai$captions == null ? null : gtShanhai$captions.get(block);
        if (caption == null) return render.call(block);

        var text = render.call(caption.text());
        var plate = EditorialAssets.get(caption.id());
        if (plate == null || !EditorialAssets.available(plate) ||
                (gtShanhai$figures != null && gtShanhai$figures.size() >= 48)) {
            var result = Component.translatable("gui.gt_shanhai.announcement.figure_unavailable").append(" ").append(text);
            if (plate != null) {
                String alt = english ? plate.altEn() : plate.altZh();
                if (!alt.isBlank()) result.append(" · " + alt);
            }
            return result;
        }

        var mc = net.minecraft.client.Minecraft.getInstance();
        String lang = mc.getLanguageManager().getSelected();
        boolean trad = lang.equals("zh_tw") || lang.equals("zh_hk");
        boolean contrast = owner.context().preferences().highContrast();
        var box = plate.compose(area.x() + 7 + indent, height, Math.max(1, area.width() - 25 - indent),
                contrast, caption.placement());
        if (gtShanhai$figures == null) gtShanhai$figures = new ArrayList<>();
        var figure = new EditorialPainter.Placed(plate, box, english, trad);
        gtShanhai$figures.add(figure);
        gtShanhai$caption = box;
        height += box.before();
        if (contrast || figure.needsLegend(mc.font)) {
            int n = 0;
            for (var label : plate.labels()) text.append("  " + (++n) + " " + label.text(english, trad));
        }
        return text;
    }
    @ModifyExpressionValue(method="add",at=@At(value="INVOKE",target="Lcom/dishanhai/sh_better_ui/client/gui/display/GraphicDisplayLayout$Bounds;x()I"))
    private int gtShanhai$captionLeft(int x){return gtShanhai$caption==null?x:x+gtShanhai$caption.textLeft();}
    @ModifyExpressionValue(method="add",at=@At(value="INVOKE",target="Lcom/dishanhai/sh_common_lib/api/client/announcement/AnnouncementText;textRight()I"))
    private int gtShanhai$captionRight(int x){return gtShanhai$caption==null?x:x-gtShanhai$caption.textRight();}
    @Inject(method="add",at=@At("RETURN"))
    private void gtShanhai$endCaption(CallbackInfo ci){
        var box=gtShanhai$caption;if(box==null)return;
        height=Math.max(height,box.y()+box.minHeight())+3;gtShanhai$caption=null;
    }
    @Inject(method={"renderWidget","m_87963_"},at=@At("HEAD"),require=1)
    private void gtShanhai$reloadFigures(GuiGraphics gui,int mx,int my,float tick,CallbackInfo ci){
        if (gtShanhai$captions != null && !gtShanhai$captions.isEmpty()
                && gtShanhai$generation != EditorialAssets.generation()) rebuildRows();
    }
    @Inject(method={"updateWidgetNarration","m_168797_"},at=@At("TAIL"),require=0)
    private void gtShanhai$describeVisibleArt(net.minecraft.client.gui.narration.NarrationElementOutput out,CallbackInfo ci){
        if(gtShanhai$figures==null)return;
        for(var f:gtShanhai$figures)if(f.box.visible(offset,area.height())){
            String hint=english?f.plate.altEn():f.plate.altZh();
            if(!hint.isBlank())out.add(net.minecraft.client.gui.narration.NarratedElementType.HINT,Component.literal(hint));
            break;
        }
    }
    // Both the published and development ABIs access rows only after enabling the reader body scissor.
    @Inject(method={"renderWidget","m_87963_"},at=@At(value="FIELD",target="Lcom/dishanhai/sh_common_lib/api/client/announcement/AnnouncementText;rows:Ljava/util/List;",ordinal=0),require=1)
    private void gtShanhai$printFigures(GuiGraphics gui,int mx,int my,float tick,CallbackInfo ci){
        if(gtShanhai$figures==null||gtShanhai$figures.isEmpty())return;
        var prefs=owner.context().preferences();
        boolean reduce=AnnouncementEdition.reduceReaderMotion(owner,prefs.reducedMotion());
        long now=Util.getMillis();
        for(var figure:gtShanhai$figures)EditorialPainter.draw(figure,gui,area.y(),offset,area.height(),now,reduce,prefs.highContrast());
    }
}
