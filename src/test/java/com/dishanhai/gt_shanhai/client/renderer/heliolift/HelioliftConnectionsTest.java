// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.heliolift;

import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.client.model.data.ModelData;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import javax.imageio.ImageIO;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class HelioliftConnectionsTest {
    // Native Builder sheet, read in row order. A negative entry is outside the 47-tile layout.
    private static final int[] MASKS = {
            0, 2, 8, 10, -1, -1, -1, -1,
            1, 3, 9, 11, 19, 137, -1, -1,
            4, 6, 12, 14, 38, 76, -1, -1,
            5, 7, 13, 15, 47, 31, 63, -1,
            139, 27, 155, 143, 175, 159, 191, -1,
            78, 46, 110, 79, 111, 95, 127, -1,
            23, 39, 55, 207, 239, 223, 255, -1,
            141, 77, 205, -1, -1, -1, -1, -1
    };

    @ParameterizedTest
    @CsvSource({"NORTH,EAST,UP", "SOUTH,WEST,UP", "WEST,NORTH,UP", "EAST,SOUTH,UP",
            "UP,WEST,NORTH", "DOWN,WEST,SOUTH"})
    void everyFaceMatchesBuilderIncludingOccludedCorners(Direction face, Direction left, Direction up) {
        var l = BlockPos.ZERO.relative(left);
        var r = BlockPos.ZERO.relative(left.getOpposite());
        var u = BlockPos.ZERO.relative(up);
        var d = BlockPos.ZERO.relative(up.getOpposite());
        var points = new BlockPos[]{l, u, r, d, l.offset(u), r.offset(u), r.offset(d), l.offset(d)};
        var used = new HashSet<Integer>();
        for (int mask = 0; mask < 256; mask++) {
            int neighbours = 0;
            for (int i = 0; i < points.length; i++) {
                if ((mask & (1 << i)) != 0) neighbours |= bit(points[i]);
            }
            int slot = HelioliftConnections.slot(face, neighbours);
            used.add(slot);
            assertEquals(canonical(mask), MASKS[slot], "mask " + mask);
            for (int i = 0; i < points.length; i++) {
                int blocked = neighbours | bit(points[i].relative(face));
                assertEquals(canonical(mask & ~(1 << i)), MASKS[HelioliftConnections.slot(face, blocked)],
                        "mask " + mask + ", blocked sample " + i);
            }
        }
        assertEquals(47, used.size());
    }

    private static int bit(BlockPos p) {
        return 1 << (((p.getZ() + 1) * 3 + p.getY() + 1) * 3 + p.getX() + 1);
    }

    private static int canonical(int mask) {
        int kept = mask & 15;
        if ((mask & 3) == 3) kept |= mask & 16;
        if ((mask & 6) == 6) kept |= mask & 32;
        if ((mask & 12) == 12) kept |= mask & 64;
        if ((mask & 9) == 9) kept |= mask & 128;
        return kept;
    }

    @Test
    void movingDifferentStatesOfOneBlockAcrossSectionBoundariesRecomputesJoins() {
        var origin = new BlockPos(15, 63, -1);
        var base = Blocks.OAK_LOG.defaultBlockState();
        var otherState = base.setValue(RotatedPillarBlock.AXIS, Direction.Axis.X);
        var states = new HashMap<BlockPos, BlockState>();
        var world = new BlockGetter() {
            @Override public BlockEntity getBlockEntity(BlockPos pos) { throw new AssertionError(); }
            @Override public FluidState getFluidState(BlockPos pos) { throw new AssertionError(); }
            @Override public int getHeight() { return 384; }
            @Override public int getMinBuildHeight() { return -64; }
            @Override public BlockState getBlockState(BlockPos pos) {
                return states.getOrDefault(pos, Blocks.AIR.defaultBlockState());
            }

            int mask() {
                return MASKS[HelioliftConnections.slot(Direction.SOUTH,
                        HelioliftConnections.neighbours(this, origin, base))];
            }
        };
        assertEquals(0, world.mask());
        states.put(origin.east(), otherState);
        states.put(origin.above(), base);
        states.put(origin.east().above(), otherState);
        assertEquals(38, world.mask());
        states.put(origin.east().south(), Blocks.BIRCH_LOG.defaultBlockState());
        assertEquals(38, world.mask());
        states.put(origin.east().south(), base);
        assertEquals(2, world.mask());
        states.remove(origin.east().south());
        states.put(origin.west(), states.remove(origin.east()));
        assertEquals(3, world.mask());
        states.clear();
        assertEquals(0, world.mask());
    }

    @Test
    void compactVertexQuantisationStaysInsideEachTile() {
        for (int atlas = 2048; atlas <= 16384; atlas *= 2) {
            float span = 128f / atlas;
            int width = 16 * 32768 / atlas;
            for (int cell = 0; cell < 8; cell++) {
                float lower = HelioliftConnections.tileUv(0, cell, span);
                float upper = HelioliftConnections.tileUv(16, cell, span);
                assertTrue(Math.round(lower * span / 16 * 32768) > cell * width);
                assertTrue(Math.round(upper * span / 16 * 32768) < (cell + 1) * width);
                assertEquals(2 * cell + 1f, HelioliftConnections.tileUv(8, cell, span));
            }
        }
    }

    @Test
    void lightFloorsAreRestrictedToTheOriginalMaterialTextures() {
        assertEquals(0, HelioliftConnections.blockLightFloor(
                ResourceLocation.fromNamespaceAndPath("other", "block/heliolift_nickel")));
        assertEquals(0, floor("unknown"));
        assertEquals(3, floor("night"));
        assertEquals(4, floor("rim"));
        assertEquals(7, floor("alloy_3"));
        assertEquals(8, floor("red_2"));
        assertEquals(10, floor("nickel_1"));
        assertEquals(10, floor("flare"));
    }

    private static int floor(String material) {
        return HelioliftConnections.blockLightFloor(
                ResourceLocation.fromNamespaceAndPath("gt_shanhai", "block/heliolift_" + material));
    }

    @Test
    void isolatedAndMissingSheetsKeepUvsShadingSkyAndBrighterBakedLight() {
        var id = ResourceLocation.fromNamespaceAndPath("gt_shanhai", "block/heliolift_alloy_1");
        try (var contents = new SpriteContents(id, new FrameSize(16, 16), new NativeImage(16, 16, true),
                AnimationMetadataSection.EMPTY, null)) {
            var sprite = new TextureAtlasSprite(InventoryMenu.BLOCK_ATLAS, contents, 256, 256, 16, 32) {};
            int[] vertices = new int[32];
            for (int i = 0; i < 4; i++) {
                vertices[i * 8 + 4] = Float.floatToIntBits(sprite.getU(i * 4));
                vertices[i * 8 + 5] = Float.floatToIntBits(sprite.getV(i * 3));
                vertices[i * 8 + 6] = LightTexture.pack(i * 4, 15 - i);
            }
            var original = new BakedQuad(vertices, 2, Direction.NORTH, sprite, false, true);
            var expected = vertices.clone();
            expected[6] = LightTexture.pack(7, 15);
            expected[14] = LightTexture.pack(7, 14);
            var missing = HelioliftConnections.remap(original, 54, key -> sprite);
            assertSame(sprite, missing.getSprite());
            assertArrayEquals(expected, missing.getVertices());
            assertFalse(missing.isShade());
            assertTrue(missing.hasAmbientOcclusion());
            assertEquals(2, missing.getTintIndex());
            var delegate = new BakedModelWrapper<BakedModel>(null) {
                @Override
                public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random,
                                                ModelData data, RenderType layer) {
                    return List.of(original);
                }
            };
            var models = new HashMap<ResourceLocation, BakedModel>();
            var block = new ModelResourceLocation("gt_shanhai", "heliolift_alloy", "panel=1");
            var item = new ModelResourceLocation("gt_shanhai", "heliolift_alloy", "inventory");
            var controller = new ModelResourceLocation("gt_shanhai", "heliolift_controller_ab", "server_tick=false");
            models.put(block, delegate);
            models.put(item, delegate);
            models.put(controller, delegate);
            HelioliftConnections.bake(new ModelEvent.ModifyBakingResult(models, null));
            assertSame(delegate, models.get(item));
            assertSame(delegate, models.get(controller));
            var model = models.get(block);
            var random = RandomSource.create(1);
            var state = Blocks.IRON_BLOCK.defaultBlockState();
            var first = model.getQuads(state, Direction.NORTH, random, ModelData.EMPTY, null);
            assertArrayEquals(expected, first.getFirst().getVertices());
            assertSame(first, model.getQuads(state, Direction.NORTH, random, ModelData.EMPTY, null));
            assertSame(original, model.getQuads(null, Direction.NORTH, random, ModelData.EMPTY, null).getFirst());
            assertEquals(LightTexture.pack(0, 15), original.getVertices()[6]);
        }
    }

    @Test
    void allConnectedSheetsPreserveTheirOwnPanelAndIsolatedTile() throws IOException {
        var root = Path.of("src/main/resources/assets/gt_shanhai");
        var textures = root.resolve("textures/block");
        try (var sheets = Files.list(textures.resolve("heliolift_ctm"))) {
            var paths = sheets.filter(p -> p.toString().endsWith("_connected.png")).toList();
            assertEquals(38, paths.size());
            for (var path : paths) {
                var panel = path.getFileName().toString().replace("_connected.png", "");
                assertTrue(floor(panel.substring("heliolift_".length())) > 0, panel);
                var model = JsonParser.parseString(Files.readString(
                        root.resolve("models/block/" + panel + ".json"))).getAsJsonObject();
                assertEquals("minecraft:block/cube_all", model.get("parent").getAsString());
                assertEquals("gt_shanhai:block/" + panel, model.getAsJsonObject("textures").get("all").getAsString());
                var sheet = ImageIO.read(path.toFile());
                var base = ImageIO.read(textures.resolve(panel + ".png").toFile());
                assertEquals(128, sheet.getWidth());
                assertEquals(128, sheet.getHeight());
                assertEquals(16, base.getWidth());
                assertEquals(16, base.getHeight());
                for (int i = 0; i < MASKS.length; i++) {
                    if (MASKS[i] < 0) continue;
                    int edge = i == 0 ? 0 : 4;
                    int size = 16 - 2 * edge;
                    assertArrayEquals(base.getRGB(edge, edge, size, size, null, 0, size),
                            sheet.getRGB((i % 8) * 16 + edge, (i / 8) * 16 + edge, size, size, null, 0, size),
                            panel + ", slot " + i);
                }
            }
        }
    }
}
