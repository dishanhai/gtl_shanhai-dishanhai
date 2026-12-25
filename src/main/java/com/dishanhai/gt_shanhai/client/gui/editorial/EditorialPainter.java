package com.dishanhai.gt_shanhai.client.gui.editorial;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import java.io.IOException;

@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class EditorialPainter {
    private static final ShaderInstance[] inks=new ShaderInstance[FigurePlate.Blend.values().length];
    @SubscribeEvent public static void shaders(RegisterShadersEvent e){
        for(var blend:FigurePlate.Blend.values()){
            int slot=blend.ordinal();inks[slot]=null;
            String suffix=blend==FigurePlate.Blend.NORMAL?"":"_"+blend.name().toLowerCase(java.util.Locale.ROOT);
            try{e.registerShader(new ShaderInstance(e.getResourceProvider(),new ResourceLocation("gt_shanhai","editorial_plate"+suffix),DefaultVertexFormat.POSITION_TEX),s->inks[slot]=s);}
            catch(RuntimeException|IOException ex){GTDishanhaiMod.LOGGER.warn("Editorial {} plate unavailable; using static image",blend);}
        }
    }
    public static final class Placed {
        public final FigurePlate plate; public final FigurePlate.Box box;
        public final boolean english,traditional; private long elapsed, last=-1;
        public Placed(FigurePlate p,FigurePlate.Box b,boolean en,boolean tw){plate=p;box=b;english=en;traditional=tw;}
        private int rail() {
            return !plate.labels().isEmpty() && !box.underprint() && box.width() >= 168
                    ? Math.min(box.width() / 4, 60) : 0;
        }
        private float labelScale(int width) {
            return Math.min(1f, (float) (rail() - 4) / Math.max(1, width));
        }
        public boolean needsLegend(net.minecraft.client.gui.Font font) {
            for (var label : plate.labels()) {
                if (labelScale(font.width(label.text(english, traditional))) < .75f) return true;
            }
            return false;
        }
        void step(long now,boolean visible,boolean reduce){
            if(!visible || reduce){last=-1;return;}
            if(last>=0) elapsed+=Math.clamp(now-last,0L,100L);
            last=now;
        }
    }
    public static void draw(Placed item,GuiGraphics gui,int top,int offset,int viewport,long now,boolean reduced,boolean contrast){
        var b=item.box;
        boolean visible=b.visible(offset,viewport);
        item.step(now,visible,reduced || contrast);
        if(!visible)return;
        int x=b.x(),y=top+b.y()-offset,w=b.width(),h=b.height();
        gui.enableScissor(x,y,x+w,y+h);
        try {
            if(contrast && b.underprint())return;
            boolean any=false;
            int rail = item.rail();
            int artX=x+rail,artW=w-2*rail;
            int artH=Math.max(1,(int)Math.round(h*(double)artW/w)), artY=y+(h-artH)/2;
            for(var l:item.plate.layers()){
                int aw=item.plate.width(),ah=item.plate.height();
                int countY=(l.frames()+l.columns()-1)/l.columns();
                boolean useAtlas=!reduced && !contrast && inks[l.blend().ordinal()]!=null && l.atlas()!=null && FigurePlate.frame(item.elapsed,l,false)<l.frames()-1;
                ResourceLocation tex=useAtlas?EditorialAssets.texture(l.atlas(),aw*l.columns(),ah*countY):null;
                boolean moving=tex!=null;
                if(tex==null)tex=EditorialAssets.texture(l.still(),aw,ah);
                if(tex==null)continue;
                int frame=moving?FigurePlate.frame(item.elapsed,l,false):0, cols=moving?l.columns():1, rows=moving?countY:1;
                int xx=artX+(int)Math.round(artW*l.x()), yy=artY+(int)Math.round(artH*l.y());
                int ww=Math.max(1,(int)Math.round(artW*l.w())),hh=Math.max(1,(int)Math.round(artH*l.h()));
                float alpha=(float)(l.opacity()*(b.underprint()?.16:1));
                render(gui,tex,xx,yy,ww,hh,frame,cols,rows,aw,ah,alpha,
                        contrast?FigurePlate.Blend.NORMAL:l.blend(),l.mask()==FigurePlate.Mask.FEATHER && !contrast);
                any=true;
            }
            if(any && !b.underprint() && !item.plate.labels().isEmpty()){
                var font=net.minecraft.client.Minecraft.getInstance().font;
                int n=0;
                for(var mark:item.plate.labels()){
                    int tx=artX+(int)(artW*mark.x()), ty=artY+(int)(artH*mark.y());
                    if(rail>0){
                        int lx=mark.right()?x+w-rail+3:x+2;
                        int ly=y+(int)Math.round((h-font.lineHeight)*mark.rail());
                        String name=mark.text(item.english,item.traditional);int ink=contrast?0xffffffff:0xfff4e7d4;
                        // Fit, rather than clip, a translated label, with a readable lower limit; a numbered key is in the text flow.
                        float scale = item.labelScale(font.width(name));
                        boolean keyOnly=scale<.75f;
                        String display=keyOnly?Integer.toString(n+1):name;if(keyOnly)scale=1f;
                        int mid=ly+font.lineHeight/2,from=mark.right()?lx-2:lx+(int)Math.ceil(font.width(display)*scale)+2;
                        int bend=mark.right()?x+w-rail:x+rail;
                        segment(gui,from,mid,bend,mid);segment(gui,bend,mid,tx,ty);
                        gui.pose().pushPose();try{gui.pose().translate(lx,ly,0);gui.pose().scale(scale,scale,1);gui.drawString(font,display,0,0,ink,false);}finally{gui.pose().popPose();}
                    } else{
                        gui.fill(tx-1,ty-1,tx+font.width(Integer.toString(n+1))+2,ty+font.lineHeight,0xff252423);
                        gui.drawString(font,Integer.toString(n+1),tx,ty,0xfff1af8a,false);
                    }
                    gui.fill(tx,ty,tx+1,ty+1,0xfff19a71);n++;
                }
            }
            if(!any){ // The real, searchable caption immediately below/beside this slot remains present.
                if(!b.underprint()){
                    int mid=y+h/2;gui.fill(x+2,mid,x+Math.max(3,w-3),mid+1,0xff898176);
                    gui.fill(x+3,mid-2,x+7,mid+3,0xffcd8a6e);
                }
            }
        } finally {gui.disableScissor();}
    }
    private static void segment(GuiGraphics gui,int x,int y,int xx,int yy){
        int dx=xx-x,dy=yy-y;float len=(float)Math.hypot(dx,dy);if(len<1)return;
        gui.pose().pushPose();try{
            gui.pose().translate(x,y,0);gui.pose().mulPose(com.mojang.math.Axis.ZP.rotation((float)Math.atan2(dy,dx)));
            gui.fill(0,0,(int)Math.ceil(len),1,0xbeac9484);
        }finally{gui.pose().popPose();}
    }
    private static void render(GuiGraphics gui,ResourceLocation tex,int x,int y,int w,int h,int frame,int cols,int rows,
                               int sourceW,int sourceH,float alpha,FigurePlate.Blend blend,boolean feather){
        ShaderInstance ink=inks[blend.ordinal()];
        gui.flush();var previous=RenderSystem.getShader();int slot=RenderSystem.getShaderTexture(0);
        float[] c=RenderSystem.getShaderColor();float r=c[0],g=c[1],bb=c[2],a=c[3];
        boolean blendOn=GL11.glIsEnabled(GL11.GL_BLEND);
        int src=GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB),dst=GL11.glGetInteger(GL14.GL_BLEND_DST_RGB),
            srcA=GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA),dstA=GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
        try{
            RenderSystem.enableBlend();
            if(blend==FigurePlate.Blend.ADD)RenderSystem.blendFuncSeparate(GL11.GL_SRC_ALPHA,GL11.GL_ONE,GL11.GL_ONE,GL11.GL_ONE_MINUS_SRC_ALPHA);
            else if(blend==FigurePlate.Blend.MULTIPLY && ink!=null)RenderSystem.blendFuncSeparate(GL11.GL_DST_COLOR,GL11.GL_ONE_MINUS_SRC_ALPHA,GL11.GL_ONE,GL11.GL_ONE_MINUS_SRC_ALPHA);
            else RenderSystem.defaultBlendFunc();
            float u=frame%cols/(float)cols,v=frame/cols/(float)rows,du=1f/cols,dv=1f/rows;
            float sx=.5f/(sourceW*cols),sy=.5f/(sourceH*rows);
            RenderSystem.setShaderTexture(0,tex);
            float u0=u+sx,v0=v+sy,u1=u+du-sx,v1=v+dv-sy;
            if(ink!=null){
                RenderSystem.setShader(()->ink);ink.safeGetUniform("PlateUv").set(u0,v0,u1-u0,v1-v0);
                ink.safeGetUniform("InkStyle").set(alpha,feather?1f:0f,blend==FigurePlate.Blend.MULTIPLY?1f:0f);
                u0=0;v0=0;u1=1;v1=1;
            }else{RenderSystem.setShader(GameRenderer::getPositionTexShader);RenderSystem.setShaderColor(1,1,1,alpha);}
            var m=gui.pose().last().pose();var b=Tesselator.getInstance().getBuilder();b.begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX);
            b.vertex(m,x,y,0).uv(u0,v0).endVertex(); b.vertex(m,x,y+h,0).uv(u0,v1).endVertex();
            b.vertex(m,x+w,y+h,0).uv(u1,v1).endVertex(); b.vertex(m,x+w,y,0).uv(u1,v0).endVertex(); BufferUploader.drawWithShader(b.end());
        }finally{
            RenderSystem.setShader(()->previous);RenderSystem.setShaderTexture(0,slot);RenderSystem.setShaderColor(r,g,bb,a);
            RenderSystem.blendFuncSeparate(src,dst,srcA,dstA);if(!blendOn)RenderSystem.disableBlend();
        }
    }
}
