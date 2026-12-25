package com.dishanhai.gt_shanhai.client.gui.editorial;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.github.weisj.jsvg.parser.LoaderContext;
import com.github.weisj.jsvg.parser.SVGLoader;
import com.github.weisj.jsvg.parser.resources.ResourcePolicy;
import com.github.weisj.jsvg.view.ViewBox;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Decode on the resource-preparation executor; drawing never parses, reads files or uploads. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class EditorialAssets extends SimplePreparableReloadListener<EditorialAssets.Prepared> {
    private static final EditorialAssets INSTANCE = new EditorialAssets();
    private static final String ROOT="editorial/figures/";
    static final int MAX_TEXELS = 8*1024*1024;
    record Image(String path,int width,int height){}
    record Prepared(Map<String,FigurePlate> plates, Map<Image,BufferedImage> images){}
    private Map<String,FigurePlate> plates=Map.of();
    private Map<Image,ResourceLocation> textures=Map.of();
    private int generation;
    public static int generation(){return INSTANCE.generation;}
    public static FigurePlate get(String id){return INSTANCE.plates.get(id);}
    public static boolean available(FigurePlate p){
        for(var l:p.layers())if(texture(l.still(),p.width(),p.height())!=null)return true;
        return false;
    }
    static ResourceLocation texture(String path,int w,int h){return INSTANCE.textures.get(new Image(path,w,h));}
    @SubscribeEvent public static void register(RegisterClientReloadListenersEvent e){e.registerReloadListener(INSTANCE);}
    @Override protected Prepared prepare(ResourceManager resources,ProfilerFiller profiler) {
        Map<String,FigurePlate> pp=new LinkedHashMap<>(); Map<Image,BufferedImage> images=new LinkedHashMap<>();
        var files=resources.listResources("editorial/figures",id -> "gt_shanhai".equals(id.getNamespace())
                && id.getPath().matches("editorial/figures/[a-z][a-z0-9_]{0,47}\\.json"));
        for(var entry:files.entrySet().stream().sorted(Map.Entry.comparingByKey()).limit(32).toList()){
            String p=entry.getKey().getPath();String id=p.substring(ROOT.length(),p.length()-5);
            try(var in=entry.getValue().open()){
                pp.put(id,FigurePlate.parse(new String(bytes(in,8192),StandardCharsets.UTF_8)));
            } catch(IOException | RuntimeException bad){GTDishanhaiMod.LOGGER.warn("Skipping invalid editorial figure {}",id);}
        }
        var requested=new LinkedHashSet<Image>(); // Static fallbacks receive budget first.
        for(var p:pp.values()) for(var l:p.layers())requested.add(new Image(l.still(),p.width(),p.height()));
        for(var p:pp.values()) for(var l:p.layers())if(l.atlas()!=null)requested.add(new Image(l.atlas(),p.width()*l.columns(),
                p.height()*((l.frames()+l.columns()-1)/l.columns())));
        int budget=MAX_TEXELS;
        for(var i:requested) {
            long size=(long)i.width*i.height;
            if(size>budget || size>4194304 || i.width>4096 || i.height>4096)continue;
            try(var in=resources.open(new ResourceLocation("gt_shanhai","textures/editorial/"+i.path))){
                byte[] data=bytes(in,i.path.endsWith(".svg")?131072:8*1024*1024);
                BufferedImage image=decode(data,i);
                images.put(i,image);budget-=Math.toIntExact(size);
            } catch(IOException | RuntimeException | LinkageError bad){GTDishanhaiMod.LOGGER.warn("Skipping unavailable editorial texture {}",i.path);}
        }
        return new Prepared(pp,images);
    }
    static byte[] bytes(InputStream in,int limit)throws IOException{
        byte[] b=in.readNBytes(limit+1);if(b.length>limit)throw new IOException("Editorial resource exceeds limit");return b;
    }
    static BufferedImage decode(byte[] bytes,Image i)throws IOException{
        if(i.path.endsWith(".svg")){
            EditorialSvg.validate(bytes);
            var context=LoaderContext.builder().externalResourcePolicy(ResourcePolicy.DENY_ALL).build();
            var doc=new SVGLoader().load(new ByteArrayInputStream(bytes),null,context);
            if(doc==null)throw new IOException("Invalid SVG");
            var target=new BufferedImage(i.width,i.height,BufferedImage.TYPE_INT_ARGB);
            var g=target.createGraphics();try{
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
                doc.render(null,g,new ViewBox(0,0,i.width,i.height));
            }finally{g.dispose();}
            return target;
        }
        try(var stream=new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))){
            var readers=ImageIO.getImageReaders(stream);if(!readers.hasNext())throw new IOException("No image reader");
            var d=readers.next();try{
                var format=d.getFormatName();if(!format.equalsIgnoreCase("png")&&!format.equalsIgnoreCase("jpeg"))throw new IOException("Unsupported format");
                d.setInput(stream,true,true);if(d.getWidth(0)!=i.width || d.getHeight(0)!=i.height)throw new IOException("Wrong dimensions");
                return d.read(0);
            }finally{d.dispose();}
        }
    }
    @Override protected void apply(Prepared prepared,ResourceManager resources,ProfilerFiller profiler){
        var manager=Minecraft.getInstance().getTextureManager();textures.values().forEach(manager::release);
        var next=new HashMap<Image,ResourceLocation>();
        for(var entry:prepared.images.entrySet()){
            var i=entry.getKey();var image=entry.getValue();
            var id=new ResourceLocation("gt_shanhai","editorial_runtime/"+i.width+"x"+i.height+"/"+i.path);
            var pixels=new NativeImage(i.width,i.height,false);var row=new int[i.width];
            for(int y=0;y<i.height;y++){
                image.getRGB(0,y,i.width,1,row,0,i.width);
                for(int x=0;x<row.length;x++){int a=row[x];pixels.setPixelRGBA(x,y,(a&0xff00ff00)|(a>>>16&255)|(a&255)<<16);}
            }
            var texture=new DynamicTexture(pixels);texture.setFilter(true,false);manager.register(id,texture);next.put(i,id);
        }
        plates=Map.copyOf(prepared.plates);textures=Map.copyOf(next);generation++;
    }
}
