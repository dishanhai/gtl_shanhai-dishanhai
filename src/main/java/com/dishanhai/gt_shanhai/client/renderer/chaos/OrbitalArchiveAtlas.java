package com.dishanhai.gt_shanhai.client.renderer.chaos;

import static org.lwjgl.opengl.GL33C.*;
import static org.lwjgl.opengl.GL12.GL_TEXTURE_MAX_LEVEL;

import com.mojang.blaze3d.systems.RenderSystem;
import org.lwjgl.system.MemoryUtil;

/** A preview-only mip chain: a 16px authored tile and 8px clamped apron fit one aligned 32px cell. */
record OrbitalArchiveAtlas(int height, int[] pixels) {
    static final int CONTENT=16, APRON=8, CELL=32, COLUMNS=16, WIDTH=CELL*COLUMNS, MAX_MIP=4;

    static int heightFor(int count){
        int rows=Math.max(1,(count+COLUMNS-1)/COLUMNS);
        return (Integer.highestOneBit(2*rows-1))*CELL;
    }

    static float coordinate(int slot,float value,int height,boolean vertical){
        int cell=vertical?slot/COLUMNS:slot%COLUMNS;
        float local=Math.clamp(value,0,1);
        return (cell*CELL+APRON+.5f+(CONTENT-1)*local)/(vertical?height:WIDTH);
    }

    static void copyTile(int[] atlas,int slot,int[] tile){
        int left=(slot%COLUMNS)*CELL,top=(slot/COLUMNS)*CELL;
        for(int y=0;y<CELL;y++){
            int from=Math.clamp(y-APRON,0,CONTENT-1)*CONTENT;
            int at=(top+y)*WIDTH+left;
            for(int x=0;x<CELL;x++)atlas[at+x]=tile[from+Math.clamp(x-APRON,0,CONTENT-1)];
        }
    }

    int upload(){
        RenderSystem.assertOnRenderThread();
        int previous=glGetInteger(GL_TEXTURE_BINDING_2D),unpack=glGetInteger(GL_PIXEL_UNPACK_BUFFER_BINDING);
        int rowLength=glGetInteger(GL_UNPACK_ROW_LENGTH),skipRows=glGetInteger(GL_UNPACK_SKIP_ROWS),
                skipPixels=glGetInteger(GL_UNPACK_SKIP_PIXELS),alignment=glGetInteger(GL_UNPACK_ALIGNMENT);
        int texture=glGenTextures();
        boolean success=false;
        try{
            var bytes=MemoryUtil.memAlloc(pixels.length*4);
            try{
                for(int rgba:pixels)bytes.put((byte)rgba).put((byte)(rgba>>>8)).put((byte)(rgba>>>16)).put((byte)(rgba>>>24));
                bytes.flip();
                RenderSystem.bindTexture(texture);
                if(unpack!=0)glBindBuffer(GL_PIXEL_UNPACK_BUFFER,0);
                RenderSystem.pixelStore(GL_UNPACK_ROW_LENGTH,0);
                RenderSystem.pixelStore(GL_UNPACK_SKIP_ROWS,0);
                RenderSystem.pixelStore(GL_UNPACK_SKIP_PIXELS,0);
                RenderSystem.pixelStore(GL_UNPACK_ALIGNMENT,4);
                glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA8,WIDTH,height,0,GL_RGBA,GL_UNSIGNED_BYTE,bytes);
                glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);
                glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
                glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR_MIPMAP_LINEAR);
                glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
                glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAX_LEVEL,MAX_MIP);
                glGenerateMipmap(GL_TEXTURE_2D);
                success=true;
            }finally{MemoryUtil.memFree(bytes);}
            return texture;
        }finally{
            RenderSystem.bindTexture(previous);
            if(unpack!=0)glBindBuffer(GL_PIXEL_UNPACK_BUFFER,unpack);
            RenderSystem.pixelStore(GL_UNPACK_ROW_LENGTH,rowLength);
            RenderSystem.pixelStore(GL_UNPACK_SKIP_ROWS,skipRows);
            RenderSystem.pixelStore(GL_UNPACK_SKIP_PIXELS,skipPixels);
            RenderSystem.pixelStore(GL_UNPACK_ALIGNMENT,alignment);
            if(!success)RenderSystem.deleteTexture(texture);
        }
    }
}
