package com.dishanhai.gt_shanhai.client.renderer.machine;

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

import java.util.ArrayList;
import java.util.List;

/**
 * 原始终焉引擎环形轨道顶点缓冲
 * 与终焉矩阵相同的环形状，但使用蒸汽时代方块映射
 */
public class PrimordialOmegaEngineRingBuffer {

    private static final OrbitRingMeshCache MESHES = new OrbitRingMeshCache();

    public static VertexBuffer[] getRingBuffers() {
        return MESHES.get("primordial omega engine",
                com.dishanhai.gt_shanhai.client.ShanhaiRingHelper::ringPatterns,
                pattern -> OrbitRingMeshCache.upload(builder -> drawRing(pattern, builder)));
    }

    public static boolean hasReadyMeshes() { return MESHES.isReady(); }

    public static void release() { MESHES.release(); }

    private static void drawRing(String[][] pattern, BufferBuilder builder) {
        PoseStack poseStack = new PoseStack();
        RandomSource random = RandomSource.create();

        double centerY = pattern.length / 2.0;
        double centerZ = pattern[0].length / 2.0;
        double centerX = pattern[0][0].length() / 2.0;

        for (int y = 0; y < pattern.length; y++) {
            String[] layer = pattern[y];
            for (int z = 0; z < layer.length; z++) {
                String row = layer[z];
                for (int x = 0; x < row.length(); x++) {
                    char c = row.charAt(x);
                    if (c == ' ') continue;

                    Block block = PrimordialRingMaterials.block(c);
                    if (block == null || block == Blocks.AIR) {
                        throw new IllegalStateException("No Omega ring material registered for " + c);
                    }

                    List<Direction> visibleFaces = getVisibleFaces(pattern, y, z, x);
                    if (visibleFaces.isEmpty()) continue;

                    BlockState state = block.defaultBlockState();
                    BlockRenderDispatcher dispatcher = Minecraft.getInstance().getBlockRenderer();
                    BakedModel model = dispatcher.getBlockModel(state);
                    if (model == null) continue;

                    poseStack.pushPose();
                    poseStack.translate(
                            y - centerY,
                            z - centerZ,
                            x - centerX
                    );

                    int lightUV = LightTexture.pack(
                            block.getLightEmission(state, EmptyBlockGetter.INSTANCE, BlockPos.ZERO),
                            13
                    );

                    renderBlockModelFaces(model, state, visibleFaces, lightUV, poseStack, builder, random);

                    poseStack.popPose();
                }
            }
        }

    }

    // ========== 可见面计算 ==========

    private static List<Direction> getVisibleFaces(String[][] pattern, int y, int z, int x) {
        List<Direction> faces = new ArrayList<>();
        char current = pattern[y][z].charAt(x);

        checkFace(pattern, y, z, x, -1, 0, 0, current, Direction.WEST, faces);
        checkFace(pattern, y, z, x, 1, 0, 0, current, Direction.EAST, faces);
        checkFace(pattern, y, z, x, 0, -1, 0, current, Direction.UP, faces);
        checkFace(pattern, y, z, x, 0, 1, 0, current, Direction.DOWN, faces);
        checkFace(pattern, y, z, x, 0, 0, -1, current, Direction.NORTH, faces);
        checkFace(pattern, y, z, x, 0, 0, 1, current, Direction.SOUTH, faces);

        return faces;
    }

    private static void checkFace(String[][] pattern, int y, int z, int x,
                                   int dy, int dz, int dx, char current,
                                   Direction direction, List<Direction> faces) {
        int ny = y + dy;
        int nz = z + dz;
        int nx = x + dx;

        if (ny < 0 || ny >= pattern.length ||
            nz < 0 || nz >= pattern[ny].length ||
            nx < 0 || nx >= pattern[ny][nz].length()) {
            faces.add(direction);
            return;
        }

        char neighbor = pattern[ny][nz].charAt(nx);
        if (!shouldCullFace(current, neighbor)) {
            faces.add(direction);
        }
    }

    private static boolean shouldCullFace(char current, char neighbor) {
        if (neighbor == ' ') return false;

        Block neighborBlock = PrimordialRingMaterials.block(neighbor);
        if (neighborBlock == null || neighborBlock == Blocks.AIR) return false;

        if (current != neighbor) return false;

        BlockState state = neighborBlock.defaultBlockState();
        // level 可能为空（渲染初始化阶段），此时不剔除面
        var level = Minecraft.getInstance().level;
        if (level == null) return false;
        return state.isSolidRender(level, BlockPos.ZERO);
    }

    // ========== 模型面渲染 ==========

    private static void renderBlockModelFaces(BakedModel model, BlockState state,
                                               List<Direction> directions, int lightUV,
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

        for (Direction dir : directions) {
            random.setSeed(42L);
            quads = model.getQuads(state, dir, random, modelData, null);
            for (BakedQuad quad : quads) {
                builder.putBulkData(pose, quad, 1.0f, 1.0f, 1.0f, 1.0f, lightUV, overlay, true);
            }
        }
    }
}
