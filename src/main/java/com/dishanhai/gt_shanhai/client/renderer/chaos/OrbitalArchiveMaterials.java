package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.LinkedHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;

/** Stable block face UVs in the archive's own atlas, independent of world mip and ticks. */
record OrbitalArchiveMaterials(float[][][] faces, boolean[] fallback, OrbitalArchiveAtlas atlas) {
    private static final Direction[] DIRECTIONS={Direction.WEST,Direction.EAST,Direction.DOWN,
            Direction.UP,Direction.NORTH,Direction.SOUTH};
    private static final ResourceLocation WHITE=new ResourceLocation("minecraft","block/white_concrete");
    private record Face(TextureAtlasSprite sprite,float[] uv){}

    static OrbitalArchiveMaterials capture(Minecraft game,String[] palette){
        var blockAtlas=game.getModelManager().getAtlas(TextureAtlas.LOCATION_BLOCKS);
        var white=blockAtlas.getSprite(WHITE);
        var source=new Face[palette.length+1][6];
        var fallback=new boolean[palette.length+1];
        var dispatch=game.getBlockRenderer();
        for(int i=0;i<palette.length;i++){
            var entry=palette[i];
            try {
                var state=BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK.asLookup(),entry,false).blockState();
                var model=dispatch.getBlockModel(state);
                var particle=model.getParticleIcon();
                // Glass is a survey surface: don't write invisible occluders.
                if(entry.contains("glass")||missing(particle))particle=null;
                fallback[i+1]=particle==null;
                for(int face=0;face<6;face++){
                    var dir=DIRECTIONS[face];
                    if(particle!=null){
                        for(var quad:model.getQuads(state,dir,RandomSource.create(0))){
                            var convincing=matchedUv(quad,face);
                            if(convincing!=null){source[i+1][face]=new Face(quad.getSprite(),convincing);break;}
                        }
                    }
                    if(source[i+1][face]==null)source[i+1][face]=new Face(particle==null?white:particle,tile(face));
                }
            }catch(CommandSyntaxException ignored){
                fallback[i+1]=true;
                for(int face=0;face<6;face++)source[i+1][face]=new Face(white,tile(face));
            }
        }
        var slots=new LinkedHashMap<TextureAtlasSprite,Integer>();
        for(int i=1;i<source.length;i++)
            for(var f:source[i])slots.computeIfAbsent(f.sprite(),unused->slots.size());
        int height=OrbitalArchiveAtlas.heightFor(slots.size());
        int[] pixels=new int[OrbitalArchiveAtlas.WIDTH*height];
        int content=OrbitalArchiveAtlas.CONTENT;
        for(var entry:slots.entrySet()){
            var sprite=entry.getKey();
            var cols=sprite.contents();
            // The declared first frame is stable, even if the world atlas animates this sprite.
            int frame=cols.getUniqueFrames().findFirst().orElse(0);
            var tile=new int[content*content];
            for(int y=0;y<content;y++)for(int x=0;x<content;x++)
                tile[y*content+x]=sprite.getPixelRGBA(frame,x*cols.width()/content,y*cols.height()/content);
            OrbitalArchiveAtlas.copyTile(pixels,entry.getValue(),tile);
        }
        var result=new float[palette.length+1][6][];
        for(int i=1;i<source.length;i++){
            for(int face=0;face<6;face++){
                Face f=source[i][face];
                int slot=slots.get(f.sprite());
                float[] uv=f.uv();
                for(int q=0;q<8;q++){
                    uv[2*q]=OrbitalArchiveAtlas.coordinate(slot,uv[2*q],height,false);
                    uv[2*q+1]=OrbitalArchiveAtlas.coordinate(slot,uv[2*q+1],height,true);
                }
                result[i][face]=uv;
            }
        }
        return new OrbitalArchiveMaterials(result,fallback,new OrbitalArchiveAtlas(height,pixels));
    }

    private static boolean missing(TextureAtlasSprite sprite){
        return sprite==null||MissingTextureAtlasSprite.getLocation().equals(sprite.contents().name());
    }

    private static float[] matchedUv(BakedQuad quad,int face){
        var sprite=quad.getSprite();
        if(missing(sprite))return null;
        int[] vertices=quad.getVertices();
        int stride=vertices.length/4;
        if(stride<6)return null;
        var result=new float[16];
        int covered=0,axis=face/2;
        for(int j=0;j<4;j++){
            int offset=j*stride,corner=0;
            for(int a=0;a<3;a++){
                float p=Float.intBitsToFloat(vertices[offset+a]);
                if(Math.abs(p)<1e-4f)continue;
                if(Math.abs(p-1)>1e-4f)return null;
                corner |= 1<<a;
            }
            if((corner>>axis&1)!=(face&1)||(covered&(1<<corner))!=0)return null;
            covered|=1<<corner;
            result[2*corner]=(Float.intBitsToFloat(vertices[offset+4])-sprite.getU0())/(sprite.getU1()-sprite.getU0());
            result[2*corner+1]=(Float.intBitsToFloat(vertices[offset+5])-sprite.getV0())/(sprite.getV1()-sprite.getV0());
        }
        return result;
    }

    private static float[] tile(int face){
        var result=new float[16];
        for(int q=0;q<8;q++){
            int x=q&1,y=q>>1&1,z=q>>2;
            result[2*q]=switch(face){case 0->z;case 1->1-z;case 4->1-x;default->x;};
            result[2*q+1]=switch(face){case 2->1-z;case 3->z;default->1-y;};
        }
        return result;
    }
}
