// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.heliolift;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.client.model.IQuadTransformer;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.model.data.ModelProperty;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;
import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.function.Function;

/** Native cube models with Builder-compatible connected faces, resolved during section meshing. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class HelioliftConnections extends BakedModelWrapper<BakedModel> {
    private static final ModelProperty<Integer> NEIGHBOURS = new ModelProperty<>();
    private static final Direction[] SIDES = Direction.values();
    private static final int CENTRE = 13;
    private static final int[][] PLANE = faceSamples();
    private static final int[] SLOTS = atlasSlots();

    private record Face(BakedQuad original, List<BakedQuad> result) {}

    // Bounded by 6 faces x 64 tiles per state. Reloading the model discards the old sprites.
    private final AtomicReferenceArray<Face> cache = new AtomicReferenceArray<>(6 * 64);

    private HelioliftConnections(BakedModel model) {
        super(model);
    }

    @SubscribeEvent
    public static void bake(ModelEvent.ModifyBakingResult event) {
        event.getModels().replaceAll((id, model) -> {
            if (id instanceof ModelResourceLocation location && GTDishanhaiMod.MOD_ID.equals(id.getNamespace())
                    && id.getPath().startsWith("heliolift_") && !location.getVariant().equals("inventory")
                    && panelLight(id.getPath().substring("heliolift_".length())) != 0) {
                return new HelioliftConnections(model);
            }
            return model;
        });
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter world, BlockPos pos, BlockState state, ModelData previous) {
        var data = super.getModelData(world, pos, state, previous);
        int same = neighbours(world, pos, state);
        if (same == 0 && !data.has(NEIGHBOURS)) return data;
        return data.derive().with(NEIGHBOURS, same).build();
    }

    static int neighbours(BlockGetter world, BlockPos pos, BlockState state) {
        // Panel and anchor vary independently of the block owning the seam.
        var block = state.getBlock();
        var cursor = new BlockPos.MutableBlockPos();
        int same = 0;
        for (var side : SIDES) {
            if (world.getBlockState(cursor.setWithOffset(pos, side)).getBlock() == block) {
                same |= 1 << (CENTRE + step(side));
            }
        }
        // A diagonal cannot connect unless both its adjacent edges connect.
        if (same == 0) return 0;
        for (int z = -1; z <= 1; z++) {
            for (int y = -1; y <= 1; y++) {
                for (int x = -1; x <= 1; x++) {
                    if (Math.abs(x) + Math.abs(y) + Math.abs(z) < 2) continue;
                    if (world.getBlockState(cursor.setWithOffset(pos, x, y, z)).getBlock() == block) {
                        same |= 1 << (CENTRE + x + 3 * y + 9 * z);
                    }
                }
            }
        }
        return same;
    }

    private static int step(Direction direction) {
        return direction.getStepX() + 3 * direction.getStepY() + 9 * direction.getStepZ();
    }

    // FaceBakery UV axes. L, U, R, D, LU, UR, RD, DL in each face's own image space.
    private static int[][] faceSamples() {
        int[][] samples = new int[SIDES.length][];
        for (var side : SIDES) {
            int right = step(switch (side) {
                case NORTH -> Direction.WEST;
                case EAST -> Direction.NORTH;
                case WEST -> Direction.SOUTH;
                default -> Direction.EAST;
            });
            int up = step(switch (side) {
                case UP -> Direction.NORTH;
                case DOWN -> Direction.SOUTH;
                default -> Direction.UP;
            });
            samples[side.ordinal()] = new int[]{CENTRE - right, CENTRE + up, CENTRE + right, CENTRE - up,
                    CENTRE + up - right, CENTRE + up + right, CENTRE - up + right, CENTRE - up - right};
        }
        return samples;
    }

    private static int[] atlasSlots() {
        // Create 8x8 omni sheet. Index by four edges, then by the relevant corner bits.
        int[][] rows = {
                {0}, {8}, {1}, {9, 12}, {16}, {24}, {17, 20}, {25, 48, 49, 50},
                {2}, {10, 13}, {3}, {11, 33, 32, 34}, {18, 21}, {26, 57, 56, 58}, {19, 41, 40, 42},
                {27, 29, 28, 30, 43, 45, 44, 46, 35, 37, 36, 38, 51, 53, 52, 54}
        };
        int[] slots = new int[256];
        for (int mask = 0; mask < slots.length; mask++) {
            int edges = mask & 15;
            int corners = edges & ((edges >>> 1) | (edges << 3));
            slots[mask] = rows[edges][Integer.compress(mask >>> 4, corners)];
        }
        return slots;
    }

    static int slot(Direction side, int same) {
        // Vanilla culls hidden faces. A matching block in front of a neighbour breaks its join.
        int normal = step(side);
        int plane = same & ~(normal > 0 ? same >>> normal : same << -normal);
        int[] samples = PLANE[side.ordinal()];
        int mask = 0;
        for (int i = 0; i < samples.length; i++) {
            mask |= ((plane >>> samples[i]) & 1) << i;
        }
        return SLOTS[mask];
    }

    @Override
    public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random,
                                    ModelData data, RenderType layer) {
        var original = super.getQuads(state, side, random, data, layer);
        if (state == null || side == null || original.size() != 1) return original;
        Integer same = data.get(NEIGHBOURS);
        int slot = same == null ? 0 : slot(side, same);
        var quad = original.getFirst();
        if (quad.getDirection() != side) return original;
        int key = side.ordinal() * 64 + slot;
        var face = cache.get(key);
        if (face != null && face.original == quad) return face.result;
        var connected = remap(quad, slot, id -> Minecraft.getInstance().getModelManager()
                .getAtlas(InventoryMenu.BLOCK_ATLAS).getSprite(id));
        var result = connected == quad ? original : List.of(connected);
        cache.set(key, new Face(quad, result));
        return result;
    }

    static int blockLightFloor(ResourceLocation sprite) {
        String path = sprite.getPath();
        if (!GTDishanhaiMod.MOD_ID.equals(sprite.getNamespace()) || !path.startsWith("block/heliolift_")) return 0;
        String key = path.substring("block/heliolift_".length());
        int split = key.lastIndexOf('_');
        if (split >= 0 && split == key.length() - 2 && "123".indexOf(key.charAt(split + 1)) >= 0) {
            key = key.substring(0, split);
        }
        return panelLight(key);
    }

    // Only shell materials have connected faces. Controller models retain GT's own renderer.
    private static int panelLight(String key) {
        return switch (key) {
            case "night" -> 3;
            case "indigo", "rim" -> 4;
            case "frame", "armor", "fins", "claret", "graphite", "alloy" -> 7;
            case "red", "circuit" -> 8;
            case "nickel", "port", "flare", "ice", "amber", "violet", "node" -> 10;
            default -> 0;
        };
    }

    static BakedQuad remap(BakedQuad quad, int slot, Function<ResourceLocation, TextureAtlasSprite> sprites) {
        var source = quad.getSprite();
        var name = source.contents().name();
        int floor = LightTexture.pack(blockLightFloor(name), 0);
        if (floor == 0) return quad;
        var target = source;
        if (slot != 0) {
            var id = name.withPath("block/heliolift_ctm/" + name.getPath().substring("block/".length()) + "_connected");
            var sheet = sprites.apply(id);
            if (sheet != null && sheet.contents().name().equals(id)) target = sheet;
        }

        int[] vertices = quad.getVertices().clone();
        for (int base = 0; base < vertices.length; base += IQuadTransformer.STRIDE) {
            // Forge and Embeddium max this channel with world light, independently of sky, AO and shade.
            int light = base + IQuadTransformer.UV2;
            int baked = vertices[light];
            vertices[light] = (baked & 0xffff0000) | Math.max(baked & 0xffff, floor);
            if (target == source) continue;
            int i = base + IQuadTransformer.UV0;
            float u = source.getUOffset(Float.intBitsToFloat(vertices[i]));
            float v = source.getVOffset(Float.intBitsToFloat(vertices[i + 1]));
            float x = tileUv(u, slot % 8, target.getU1() - target.getU0());
            float y = tileUv(v, slot / 8, target.getV1() - target.getV0());
            vertices[i] = Float.floatToRawIntBits(target.getU(x));
            vertices[i + 1] = Float.floatToRawIntBits(target.getV(y));
        }
        return new BakedQuad(vertices, quad.getTintIndex(), quad.getDirection(), target,
                quad.isShade(), quad.hasAmbientOcclusion());
    }

    static float tileUv(float local, int cell, float spriteSpan) {
        // Keep endpoints inside the selected tile after Embeddium's 1/32768 UV quantisation.
        float inset = Math.min(.5f, 128f / (32768f * spriteSpan));
        return cell * 2f + Math.clamp(local, inset, 16f - inset) / 8f;
    }
}
