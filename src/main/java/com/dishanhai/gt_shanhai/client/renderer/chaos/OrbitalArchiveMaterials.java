package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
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

/** Small immutable UV snapshot from the stitched block models in the current resource pack. */
record OrbitalArchiveMaterials(float[][][] faces, boolean[] fallback, int atlasId) {
    private static final Direction[] DIRECTIONS={Direction.WEST,Direction.EAST,Direction.DOWN,
            Direction.UP,Direction.NORTH,Direction.SOUTH};
    private static final ResourceLocation WHITE=new ResourceLocation("minecraft","block/white_concrete");

    static OrbitalArchiveMaterials capture(Minecraft game,String[] palette){
        var atlas=game.getModelManager().getAtlas(TextureAtlas.LOCATION_BLOCKS);
        var white=atlas.getSprite(WHITE);
        var result=new float[palette.length+1][6][];
        var fallback=new boolean[palette.length+1];
        var dispatch=game.getBlockRenderer();
        for(int i=0;i<palette.length;i++){
            var entry=palette[i];
            try {
                var state=BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK.asLookup(),entry,false).blockState();
                var model=dispatch.getBlockModel(state);
                var particle=model.getParticleIcon();
                // The blueprint doesn't simulate translucent block blending or tile entities. Keep
                // glass an opaque survey surface rather than writing invisible occluders.
                if(entry.contains("glass")||missing(particle))particle=null;
                fallback[i+1]=particle==null;
                for(int face=0;face<6;face++){
                    var dir=DIRECTIONS[face];
                    if(particle!=null){
                        for(var quad:model.getQuads(state,dir,RandomSource.create(0))){
                            var convincing=matchedUv(quad,face);
                            if(convincing!=null){result[i+1][face]=convincing;break;}
                        }
                    }
                    if(result[i+1][face]==null)result[i+1][face]=tile(particle==null?white:particle,face);
                }
            }catch(CommandSyntaxException ignored){
                fallback[i+1]=true;
                for(int face=0;face<6;face++)result[i+1][face]=tile(white,face);
            }
        }
        return new OrbitalArchiveMaterials(result,fallback,atlas.getId());
    }

    private static boolean missing(TextureAtlasSprite sprite){
        return sprite==null||MissingTextureAtlasSprite.getLocation().equals(sprite.contents().name());
    }

    private static float[] matchedUv(BakedQuad quad,int face){
        if(missing(quad.getSprite()))return null;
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
            result[2*corner]=Float.intBitsToFloat(vertices[offset+4]);
            result[2*corner+1]=Float.intBitsToFloat(vertices[offset+5]);
        }
        return result;
    }

    private static float[] tile(TextureAtlasSprite sprite,int face){
        var result=new float[16];
        for(int q=0;q<8;q++){
            int x=q&1,y=q>>1&1,z=q>>2;
            int u=switch(face){case 0->z;case 1->1-z;case 4->1-x;default->x;};
            int v=switch(face){case 2->1-z;case 3->z;default->1-y;};
            result[2*q]=u==0?sprite.getU0():sprite.getU1();
            result[2*q+1]=v==0?sprite.getV0():sprite.getV1();
        }
        return result;
    }
}
