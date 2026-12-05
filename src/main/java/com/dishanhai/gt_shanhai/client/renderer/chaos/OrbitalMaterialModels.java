// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.common.machine.chaos.ChaosDeviceBlock;
import com.dishanhai.gt_shanhai.common.machine.chaos.ChaosDeviceBlock.Device;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.model.data.ModelProperty;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class OrbitalMaterialModels {
    private static final Direction[] FACES = {
            Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST, Direction.UP, Direction.DOWN
    };
    // Texture-space left, right, top, bottom; FaceBakery mirrors the opposite world faces.
    private static final Direction[][] EDGES = {
            {Direction.EAST, Direction.WEST, Direction.UP, Direction.DOWN},
            {Direction.WEST, Direction.EAST, Direction.UP, Direction.DOWN},
            {Direction.SOUTH, Direction.NORTH, Direction.UP, Direction.DOWN},
            {Direction.NORTH, Direction.SOUTH, Direction.UP, Direction.DOWN},
            {Direction.WEST, Direction.EAST, Direction.NORTH, Direction.SOUTH},
            {Direction.WEST, Direction.EAST, Direction.SOUTH, Direction.NORTH}
    };
    private static final Device[] DUCTS = {Device.DATA_BUS, Device.VACUUM_DUCT, Device.MATTER_DUCT};
    private static final String[] JOINTS = {"cap", "arm", "adapter"};
    private static final ModelProperty<Integer> CONNECTIONS = new ModelProperty<>();
    private static final ModelProperty<Direction> EXTRACTOR_FACING = new ModelProperty<>();
    private static final ModelProperty<Boolean> ANIMATED = new ModelProperty<>();

    private OrbitalMaterialModels() {}

    @SubscribeEvent
    public static void register(ModelEvent.RegisterAdditional event) {
        for (Device duct : DUCTS) {
            event.register(model(duct, "hub"));
            for (Direction face : FACES) {
                for (String joint : JOINTS) event.register(model(duct, face.getName() + "_" + joint));
                for (int edge = 0; edge < 5; edge++) event.register(ductTrace(duct, face, edge));
            }
        }
        for (Direction face : FACES) {
            for (int type = 0; type < matrixStyleCount(face); type++) {
                for (int mask = 0; mask < 16; mask++) event.register(matrixModel(face, type, mask));
            }
        }
    }

    @SubscribeEvent
    public static void bake(ModelEvent.ModifyBakingResult event) {
        var models = event.getModels();
        for (Device duct : DUCTS) {
            var fallback = variant(duct, "");
            var hub = models.get(model(duct, "hub"));
            var joints = new BakedModel[6][JOINTS.length];
            var traces = new BakedModel[6][5];
            for (int i = 0; i < FACES.length; i++) {
                for (int type = 0; type < JOINTS.length; type++) {
                    joints[i][type] = models.get(model(duct, FACES[i].getName() + "_" + JOINTS[type]));
                }
                for (int edge = 0; edge < 5; edge++) traces[i][edge] = models.get(ductTrace(duct, FACES[i], edge));
            }
            models.computeIfPresent(fallback, (id, original) -> new DuctModel(original, duct, hub, joints, traces));
        }
        var panels = new BakedModel[6][][];
        for (int i = 0; i < FACES.length; i++) {
            panels[i] = new BakedModel[matrixStyleCount(FACES[i])][16];
            for (int type = 0; type < panels[i].length; type++) {
                for (int mask = 0; mask < 16; mask++) panels[i][type][mask] = models.get(matrixModel(FACES[i], type, mask));
            }
        }
        var extractor = new BakedModel[6];
        for (int i = 0; i < FACES.length; i++) {
            extractor[i] = models.get(variant(Device.EXTRACTOR, "facing=" + FACES[i].getName()));
        }
        for (Direction face : FACES) {
            if (face.getAxis().isHorizontal()) {
                models.computeIfPresent(variant(Device.MATRIX, "facing=" + face.getName()),
                        (id, original) -> new MatrixModel(original, panels, face.getOpposite()));
            }
            models.computeIfPresent(variant(Device.EXTRACTOR, "facing=" + face.getName()),
                    (id, original) -> new ExtractorModel(original, extractor));
        }
        var animated = new HashMap<String, Device>();
        for (Device device : Device.values()) {
            if (device.hasAnimatedMaterial()) animated.put("chaos_" + device.id(), device);
        }
        models.replaceAll((id, model) -> {
            if (!(id instanceof ModelResourceLocation) || !GTDishanhaiMod.MOD_ID.equals(id.getNamespace())) return model;
            Device device = animated.get(id.getPath());
            return device == null ? model : new MotionModel(model, device);
        });
    }

    private static final class MotionModel extends BakedModelWrapper<BakedModel> {
        private static final String SPRITE_FOLDER = "block/chaos/";
        private final Device device;
        private final ConcurrentHashMap<BakedQuad, BakedQuad> idle = new ConcurrentHashMap<>();

        MotionModel(BakedModel model, Device device) {
            super(model);
            this.device = device;
        }

        @Override
        public ModelData getModelData(BlockAndTintGetter world, BlockPos pos, BlockState state, ModelData previous) {
            var data = super.getModelData(world, pos, state, previous);
            return OrbitalMaterialPlayback.running(world, pos, device) ? data.derive().with(ANIMATED, true).build() : data;
        }

        @Override
        public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random) {
            return freeze(super.getQuads(state, side, random));
        }

        @Override
        public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random,
                                        ModelData data, RenderType layer) {
            var quads = super.getQuads(state, side, random, data, layer);
            return data.has(ANIMATED) ? quads : freeze(quads);
        }

        private List<BakedQuad> freeze(List<BakedQuad> quads) {
            List<BakedQuad> result = null;
            for (int i = 0; i < quads.size(); i++) {
                var quad = quads.get(i);
                var name = quad.getSprite().contents().name();
                if (!GTDishanhaiMod.MOD_ID.equals(name.getNamespace()) || !name.getPath().startsWith(SPRITE_FOLDER)
                        || !name.getPath().endsWith("_emissive")) continue;
                var still = idle.computeIfAbsent(quad, MotionModel::idleQuad);
                if (still != quad) {
                    if (result == null) result = new ArrayList<>(quads);
                    result.set(i, still);
                }
            }
            return result == null ? quads : result;
        }

        private static BakedQuad idleQuad(BakedQuad quad) {
            var source = quad.getSprite();
            var name = new ResourceLocation(GTDishanhaiMod.MOD_ID,
                    "block/chaos_idle/" + source.contents().name().getPath().substring(SPRITE_FOLDER.length()));
            var atlas = Minecraft.getInstance().getModelManager().getAtlas(InventoryMenu.BLOCK_ATLAS);
            var target = atlas.getSprite(name);
            if (!target.contents().name().equals(name)) return quad;
            var vertices = quad.getVertices().clone();
            int stride = vertices.length / 4;
            for (int uv = 4; uv < vertices.length; uv += stride) {
                vertices[uv] = Float.floatToRawIntBits(target.getU(source.getUOffset(Float.intBitsToFloat(vertices[uv]))));
                vertices[uv + 1] = Float.floatToRawIntBits(target.getV(source.getVOffset(Float.intBitsToFloat(vertices[uv + 1]))));
            }
            return new BakedQuad(vertices, quad.getTintIndex(), quad.getDirection(), target, quad.isShade(), quad.hasAmbientOcclusion());
        }
    }

    private static ResourceLocation model(Device device, String part) {
        return new ResourceLocation(GTDishanhaiMod.MOD_ID, "block/chaos_" + device.id() + "/" + part);
    }

    private static ResourceLocation ductTrace(Device device, Direction face, int edge) {
        return model(device, face.getName() + (edge == 4 ? "_coupler" : "_trace_" + edge));
    }

    private static ModelResourceLocation variant(Device device, String state) {
        return new ModelResourceLocation(GTDishanhaiMod.MOD_ID, "chaos_" + device.id(), state);
    }

    private static ResourceLocation matrixModel(Direction face, int type, int mask) {
        String style = switch (face) {
            case UP -> "top";
            case DOWN -> "bottom";
            default -> type == 0 ? "side" : "maintenance";
        };
        return model(Device.MATRIX, face.getName() + "_" + style + "_" + Integer.toHexString(mask));
    }

    private static int matrixStyleCount(Direction face) {
        return face.getAxis().isHorizontal() ? 2 : 1;
    }

    private static int index(Direction face) {
        return switch (face) {
            case NORTH -> 0;
            case SOUTH -> 1;
            case EAST -> 2;
            case WEST -> 3;
            case UP -> 4;
            case DOWN -> 5;
        };
    }

    private static Device device(BlockState state) {
        return ChaosDeviceBlock.deviceOf(state.getBlock());
    }

    private static Direction extractorFacing(BlockAndTintGetter world, BlockPos pos, BlockState state) {
        Direction facing = state.getValue(BlockStateProperties.FACING);
        if (device(world.getBlockState(pos.relative(facing))) == Device.VACUUM_DUCT ||
                device(world.getBlockState(pos.relative(facing.getOpposite()))) == Device.VACUUM_DUCT) {
            return facing;
        }
        // Older construction archives store only IDs. Infer the axis from the pre-existing conduit.
        for (Direction face : FACES) {
            if (device(world.getBlockState(pos.relative(face))) == Device.VACUUM_DUCT) return face.getOpposite();
        }
        return facing;
    }

    private static boolean socket(Device duct, BlockAndTintGetter world, BlockPos pos,
                                  BlockState state, Direction face) {
        Device target = device(state);
        if (target == null) return false;
        return switch (duct) {
            case DATA_BUS -> switch (target) {
                case LOGIC, PARALLEL, STORAGE, SYNC, SWITCH, MATRIX -> true;
                case CONTROLLER -> face == state.getValue(BlockStateProperties.HORIZONTAL_FACING).getOpposite();
                default -> false;
            };
            case VACUUM_DUCT -> switch (target) {
                case CONVERTER, STABILIZER -> true;
                case EXTRACTOR -> face.getAxis() == extractorFacing(world, pos, state).getAxis();
                default -> false;
            };
            case MATTER_DUCT -> target == Device.CAPTURE || target == Device.DECOMPOSER;
            default -> false;
        };
    }

    private static final class DuctModel extends BakedModelWrapper<BakedModel> {
        private final Device duct;
        private final BakedModel hub;
        private final BakedModel[][] joints;
        private final BakedModel[][] traces;

        DuctModel(BakedModel original, Device duct, BakedModel hub, BakedModel[][] joints, BakedModel[][] traces) {
            super(original);
            this.duct = duct;
            this.hub = hub;
            this.joints = joints;
            this.traces = traces;
        }

        @Override
        public ModelData getModelData(BlockAndTintGetter world, BlockPos pos, BlockState state, ModelData previous) {
            int connections = 0;
            var neighbour = new BlockPos.MutableBlockPos();
            for (int i = 0; i < FACES.length; i++) {
                Direction direction = FACES[i];
                neighbour.setWithOffset(pos, direction);
                BlockState adjacent = world.getBlockState(neighbour);
                int choice = device(adjacent) == duct ? 1
                        : socket(duct, world, neighbour, adjacent, direction.getOpposite()) ? 2 : 0;
                connections |= choice << (i * 2);
            }
            return previous.derive().with(CONNECTIONS, connections).build();
        }

        @Override
        public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random,
                                        ModelData data, RenderType layer) {
            Integer connections = data.get(CONNECTIONS);
            if (connections == null) return super.getQuads(state, side, random, data, layer);
            if (side != null) {
                int i = index(side);
                return joints[i][(connections >> (i * 2)) & 3].getQuads(state, side, random, data, layer);
            }
            List<BakedQuad> quads = new ArrayList<>(hub.getQuads(state, null, random, data, layer));
            for (int i = 0; i < FACES.length; i++) {
                int joint = (connections >> (i * 2)) & 3;
                quads.addAll(joints[i][joint].getQuads(state, null, random, data, layer));
                if (joint != 0) continue;
                boolean hasTrace = false;
                for (int edge = 0; edge < EDGES[i].length; edge++) {
                    if (((connections >> (index(EDGES[i][edge]) * 2)) & 3) == 0) continue;
                    quads.addAll(traces[i][edge].getQuads(state, null, random, data, layer));
                    hasTrace = true;
                }
                if (hasTrace) quads.addAll(traces[i][4].getQuads(state, null, random, data, layer));
            }
            return quads;
        }
    }

    private static final class MatrixModel extends BakedModelWrapper<BakedModel> {
        private final BakedModel[][][] panels;
        private final Direction maintenance;

        MatrixModel(BakedModel original, BakedModel[][][] panels, Direction maintenance) {
            super(original);
            this.panels = panels;
            this.maintenance = maintenance;
        }

        @Override
        public ModelData getModelData(BlockAndTintGetter world, BlockPos pos, BlockState state, ModelData previous) {
            int connections = 0;
            var neighbour = new BlockPos.MutableBlockPos();
            for (Direction face : FACES) {
                if (device(world.getBlockState(neighbour.setWithOffset(pos, face))) == Device.MATRIX) {
                    connections |= 1 << face.ordinal();
                }
            }
            return previous.derive().with(CONNECTIONS, connections).build();
        }

        @Override
        public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random,
                                        ModelData data, RenderType layer) {
            Integer connections = data.get(CONNECTIONS);
            if (connections == null) return super.getQuads(state, side, random, data, layer);
            if (side == null) return List.of();
            int index = index(side);
            int mask = 0;
            for (int i = 0; i < 4; i++) mask |= ((connections >> EDGES[index][i].ordinal()) & 1) << i;
            return panels[index][side == maintenance ? 1 : 0][mask].getQuads(state, side, random, data, layer);
        }
    }

    private static final class ExtractorModel extends BakedModelWrapper<BakedModel> {
        private final BakedModel[] orientations;

        ExtractorModel(BakedModel original, BakedModel[] orientations) {
            super(original);
            this.orientations = orientations;
        }

        @Override
        public ModelData getModelData(BlockAndTintGetter world, BlockPos pos, BlockState state, ModelData previous) {
            return previous.derive().with(EXTRACTOR_FACING, extractorFacing(world, pos, state)).build();
        }

        @Override
        public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random,
                                        ModelData data, RenderType layer) {
            Direction face = data.get(EXTRACTOR_FACING);
            if (face == null) return super.getQuads(state, side, random, data, layer);
            return orientations[index(face)].getQuads(state, side, random, data, layer);
        }
    }
}

