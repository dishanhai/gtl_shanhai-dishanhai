package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceProvider;
import java.io.IOException;
import java.util.*;

/** Scene programs stay shared. Bindings set while rendering the terminal never outlive that pass.
 * ShaderInstance.clear() unbinds GL but intentionally does not clear its Java sampler table. */
final class OrbitalSceneShader extends ShaderInstance {
    private static final ArrayList<OrbitalSceneShader> changed=new ArrayList<>();
    private static boolean terminal;
    private final Map<String,Object> worldBindings=new HashMap<>();
    private final Set<String> touched=new HashSet<>();
    OrbitalSceneShader(ResourceProvider provider,ResourceLocation id,VertexFormat format)throws IOException{super(provider,id,format);}
    static void beginTerminal(){terminal=true;}
    static void endTerminal(){
        terminal=false;
        for(var shader:changed){for(String name:shader.touched)shader.restore(name);shader.touched.clear();}
        changed.clear();
    }
    private void restore(String name){super.setSampler(name,worldBindings.get(name));}
    @Override public void setSampler(String name,Object value){
        if(worldBindings!=null){
            if(terminal){if(touched.isEmpty())changed.add(this);touched.add(name);}
            else worldBindings.put(name,value);
        }
        super.setSampler(name,value);
    }
}
