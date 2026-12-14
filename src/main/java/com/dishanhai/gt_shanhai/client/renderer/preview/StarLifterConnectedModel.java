package com.dishanhai.gt_shanhai.client.renderer.preview;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.model.data.ModelProperty;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

final class StarLifterConnectedModel extends BakedModelWrapper<BakedModel> {
    private static final ModelProperty<Integer> NEIGHBOURS = new ModelProperty<>();
    private static final Direction[] DIRECTIONS = Direction.values();
    private static final int TILE_STRIDE = 32;
    private static final int TILE_INSET = 8;
    private static final int ATLAS_SIZE = 128;

    private record ConnectedFace(List<BakedQuad> quads, Direction side, int mask) {}

    private final boolean uprightLatch;
    private final boolean separateTiles;
    private final ConcurrentHashMap<ConnectedFace, List<BakedQuad>> faces = new ConcurrentHashMap<>();

    StarLifterConnectedModel(BakedModel model, boolean uprightLatch) {
        this(model, uprightLatch, false);
    }

    static BakedModel tiled(BakedModel model) {
        return new StarLifterConnectedModel(model, false, true);
    }

    private StarLifterConnectedModel(BakedModel model, boolean uprightLatch, boolean separateTiles) {
        super(model);
        this.uprightLatch = uprightLatch;
        this.separateTiles = separateTiles;
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter world, BlockPos pos, BlockState state, ModelData previous) {
        var data = super.getModelData(world, pos, state, previous);
        int neighbours = 0;
        var adjacent = new BlockPos.MutableBlockPos();
        for (Direction direction : DIRECTIONS) {
            if (uprightLatch && direction.getAxis().isHorizontal()) continue;
            // Equal interned states also enforce the tier on blocks that have one.
            if (world.getBlockState(adjacent.setWithOffset(pos, direction)) == state) {
                neighbours |= 1 << direction.ordinal();
            }
        }
        return neighbours == 0 ? data : data.derive().with(NEIGHBOURS, neighbours).build();
    }

    @Override
    public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random,
                                   ModelData data, RenderType layer) {
        var quads = super.getQuads(state, side, random, data, layer);
        Integer neighbours = data.get(NEIGHBOURS);
        if (side == null || neighbours == null || quads.isEmpty()) return quads;
        int mask = faceMask(side, neighbours);
        return mask == 0 ? quads : faces.computeIfAbsent(new ConnectedFace(quads, side, mask),
                face -> face.quads.stream().map(quad -> quad.getDirection() == face.side ? connect(quad, face.mask) : quad).toList());
    }

    // FaceBakery's four texture edges in left, right, top, bottom order.
    static int faceMask(Direction face, int neighbours) {
        return switch (face) {
            case NORTH -> edges(neighbours, Direction.EAST, Direction.WEST, Direction.UP, Direction.DOWN);
            case SOUTH -> edges(neighbours, Direction.WEST, Direction.EAST, Direction.UP, Direction.DOWN);
            case WEST -> edges(neighbours, Direction.NORTH, Direction.SOUTH, Direction.UP, Direction.DOWN);
            case EAST -> edges(neighbours, Direction.SOUTH, Direction.NORTH, Direction.UP, Direction.DOWN);
            case UP -> edges(neighbours, Direction.WEST, Direction.EAST, Direction.NORTH, Direction.SOUTH);
            case DOWN -> edges(neighbours, Direction.WEST, Direction.EAST, Direction.SOUTH, Direction.NORTH);
        };
    }

    private static int edges(int neighbours, Direction left, Direction right, Direction top, Direction bottom) {
        return (neighbours >> left.ordinal() & 1) | (neighbours >> right.ordinal() & 1) << 1
                | (neighbours >> top.ordinal() & 1) << 2 | (neighbours >> bottom.ordinal() & 1) << 3;
    }

    private BakedQuad connect(BakedQuad quad, int mask) {
        var source = quad.getSprite();
        var name = source.contents().name();
        String textureRoot = separateTiles ? "block/" : "block/star_lifter/";
        if (!name.getPath().startsWith(textureRoot)) return quad;
        String path = textureRoot + "connected/" + name.getPath().substring(textureRoot.length());
        var id = new ResourceLocation(name.getNamespace(), separateTiles ? path + "/" + mask : path);
        var target = Minecraft.getInstance().getModelManager().getAtlas(InventoryMenu.BLOCK_ATLAS).getSprite(id);
        if (!target.contents().name().equals(id)) return quad;

        int u = separateTiles ? 0 : (mask % 4) * TILE_STRIDE + TILE_INSET;
        int v = separateTiles ? 0 : (mask / 4) * TILE_STRIDE + TILE_INSET;
        float scale = separateTiles ? 1f : 16f / ATLAS_SIZE;
        var vertices = quad.getVertices().clone();
        int stride = vertices.length / 4;
        for (int uv = 4; uv < vertices.length; uv += stride) {
            float x = source.getUOffset(Float.intBitsToFloat(vertices[uv]));
            float y = source.getVOffset(Float.intBitsToFloat(vertices[uv + 1]));
            vertices[uv] = Float.floatToRawIntBits(target.getU((u + x) * scale));
            vertices[uv + 1] = Float.floatToRawIntBits(target.getV((v + y) * scale));
        }
        return new BakedQuad(vertices, quad.getTintIndex(), quad.getDirection(), target, quad.isShade(), quad.hasAmbientOcclusion());
    }
}
