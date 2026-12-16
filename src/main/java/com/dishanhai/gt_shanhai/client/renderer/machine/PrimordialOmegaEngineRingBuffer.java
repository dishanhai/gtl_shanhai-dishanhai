package com.dishanhai.gt_shanhai.client.renderer.machine;

import com.dishanhai.gt_shanhai.client.ShanhaiRingHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.model.data.ModelData;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;

import java.util.HashMap;
import java.util.List;

/**
 * 原始终焉引擎环形轨道顶点缓冲
 * 与终焉矩阵相同的环形状，但使用蒸汽时代方块映射
 */
public class PrimordialOmegaEngineRingBuffer {

    private static final Direction[] FACES = Direction.values();
    private static final int ALL_FACES = (1 << FACES.length) - 1;
    private static final OrbitRingMeshCache MESHES = new OrbitRingMeshCache();

    public static VertexBuffer[] getRingBuffers() {
        return MESHES.get("primordial omega engine",
                ShanhaiRingHelper::ringPatterns,
                pattern -> OrbitRingMeshCache.upload(builder -> drawRing(pattern, builder)));
    }

    public static boolean hasReadyMeshes() { return MESHES.isReady(); }

    public static void release() { MESHES.release(); }

    private static void drawRing(String[][] pattern, BufferBuilder builder) {
        PoseStack poseStack = new PoseStack();
        RandomSource random = RandomSource.create();
        BlockRenderDispatcher dispatcher = Minecraft.getInstance().getBlockRenderer();
        var materials = new HashMap<Character, Material>();

        var origin = origin(pattern);

        for (int y = 0; y < pattern.length; y++) {
            String[] layer = pattern[y];
            for (int z = 0; z < layer.length; z++) {
                String row = layer[z];
                for (int x = 0; x < row.length(); x++) {
                    char c = row.charAt(x);
                    if (c == ' ') continue;

                    Material material = materials.get(c);
                    if (material == null) {
                        material = material(c, dispatcher);
                        materials.put(c, material);
                    }
                    if (material.model == null) continue;
                    int faces = visibleMask(pattern, y, z, x, material.solid);
                    if (faces == 0) continue;
                    poseStack.pushPose();
                    try {
                        poseStack.translate(origin.x + y, origin.y - z, origin.z + x);
                        renderBlockModelFaces(material.model, material.state, faces, material.light,
                                poseStack, builder, random);
                    } finally {
                        poseStack.popPose();
                    }
                }
            }
        }
    }

    /** Vertex positions start at cube corners; ring anchors and rotation pivots are cell centers. */
    static net.minecraft.world.phys.Vec3 origin(String[][] pattern) {
        return new net.minecraft.world.phys.Vec3(ShanhaiRingHelper.axialCorrection(pattern.length) - pattern.length / 2 - 0.5,
                pattern[0].length / 2 - 0.5, - (pattern[0][0].length() / 2) - 0.5);
    }

    private record Material(BlockState state, BakedModel model, int light, boolean solid) {}

    private static Material material(char symbol, BlockRenderDispatcher dispatcher) {
        Block block = PrimordialRingMaterials.block(symbol);
        if (block == null || block == Blocks.AIR) {
            throw new IllegalStateException("No Omega ring material registered for " + symbol);
        }
        BlockState state = block.defaultBlockState();
        var level = Minecraft.getInstance().level;
        int light = LightTexture.pack(block.getLightEmission(state, EmptyBlockGetter.INSTANCE, BlockPos.ZERO), 13);
        return new Material(state, dispatcher.getBlockModel(state), light,
                level != null && state.isSolidRender(level, BlockPos.ZERO));
    }

    /** Local mesh X/Y/Z correspond to pattern layer/descending row/column, exactly as in poseStack.translate. */
    static int visibleMask(String[][] pattern, int layer, int row, int column, boolean solid) {
        if (!solid) return ALL_FACES;
        int mask = ALL_FACES;
        char symbol = pattern[layer][row].charAt(column);
        for (Direction face : FACES) {
            int l = layer + face.getStepX();
            int r = row - face.getStepY();
            int c = column + face.getStepZ();
            if (l >= 0 && l < pattern.length && r >= 0 && r < pattern[l].length
                    && c >= 0 && c < pattern[l][r].length() && pattern[l][r].charAt(c) == symbol) {
                mask &= ~(1 << face.ordinal());
            }
        }
        return mask;
    }

    // ========== 模型面渲染 ==========

    private static void renderBlockModelFaces(BakedModel model, BlockState state,
                                               int faces, int lightUV,
                                               PoseStack poseStack, BufferBuilder builder,
                                               RandomSource random) {
        PoseStack.Pose pose = poseStack.last();
        ModelData modelData = ModelData.EMPTY;
        int overlay = OverlayTexture.NO_OVERLAY;

        random.setSeed(42L);
        List<BakedQuad> quads = model.getQuads(state, null, random, modelData, null);
        for (BakedQuad quad : quads) {
            builder.putBulkData(pose, quad, 1.0f, 1.0f, 1.0f, 1.0f, lightUV, overlay, true);
        }

        for (Direction dir : FACES) {
            if ((faces & (1 << dir.ordinal())) == 0) continue;
            random.setSeed(42L);
            quads = model.getQuads(state, dir, random, modelData, null);
            for (BakedQuad quad : quads) {
                builder.putBulkData(pose, quad, 1.0f, 1.0f, 1.0f, 1.0f, lightUV, overlay, true);
            }
        }
    }
}
