// Author: dishanhai
package com.dishanhai.gt_shanhai.common.machine.chaos;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.GTDishanhaiRegistration;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;

import java.util.List;
import java.util.Locale;

public class ChaosDeviceBlock extends Block {
    public static final String TEXT = "gt_shanhai.chaos.orbital.";
    static final ResourceLocation SERVICE_LADDER = new ResourceLocation(GTDishanhaiMod.MOD_ID, "chaos_service_ladder");
    static final ResourceLocation INDUSTRIAL_STAIRS = new ResourceLocation(GTDishanhaiMod.MOD_ID, "chaos_industrial_stairs");
    private final Device device;

    private ChaosDeviceBlock(Properties properties, Device device) {
        super(properties);
        this.device = device;
    }

    public static void register() {
        for (Device device : Device.values()) {
            if (device == Device.CONTROLLER) continue;
            GTDishanhaiRegistration.REGISTRATE
                    .block("chaos_" + device.id(), properties -> device == Device.EXTRACTOR ? new Extractor(properties)
                            : device.directional
                            ? new Directional(properties, device) : new ChaosDeviceBlock(properties, device))
                    .initialProperties(() -> Blocks.IRON_BLOCK)
                    .properties(properties -> {
                        properties.lightLevel(state -> device.light);
                        return switch (device) {
                            case DATA_BUS, VACUUM_DUCT, MATTER_DUCT, PHASE_CRYSTAL -> properties.noOcclusion();
                            default -> properties;
                        };
                    })
                    .item(BlockItem::new)
                    .build()
                    .register();
        }
        GTDishanhaiRegistration.REGISTRATE.block(SERVICE_LADDER.getPath(), LadderBlock::new)
                .initialProperties(() -> Blocks.LADDER)
                .properties(properties -> properties.sound(SoundType.METAL).strength(1.5F))
                .item(BlockItem::new)
                .build()
                .register();
        GTDishanhaiRegistration.REGISTRATE.block(INDUSTRIAL_STAIRS.getPath(),
                        properties -> new StairBlock(Blocks.IRON_BLOCK::defaultBlockState, properties))
                .initialProperties(() -> Blocks.POLISHED_DEEPSLATE_STAIRS)
                .properties(properties -> properties.sound(SoundType.METAL))
                .item(BlockItem::new)
                .build()
                .register();
    }

    public Device device() {
        return device;
    }

    public static Device deviceOf(Block block) {
        if (block instanceof ChaosDeviceBlock deviceBlock) return deviceBlock.device();
        return block instanceof OrbitalControllerMachine.ControllerBlock ? Device.CONTROLLER : null;
    }

    @Override
    public void appendHoverText(ItemStack stack, BlockGetter level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable(TEXT + "device." + device.id()).withStyle(ChatFormatting.GRAY));
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                 InteractionHand hand, BlockHitResult hit) {
        if (device != Device.CAPTURE) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (player instanceof ServerPlayer serverPlayer && level.mayInteract(player, pos)) {
            ChaosConstruction.useOrbital((ServerLevel) level, pos, serverPlayer, hand, device);
        }
        return InteractionResult.CONSUME;
    }

    public enum Family {
        STRUCTURE(0xffc3cdd6), COMPUTE(0xff80d4ff), DATA(0xff80d4ff),
        ENERGY(0xffd9bc86), MATTER(0xffb5a2e5), CONTROL(0xff80d4ff);

        public final int color;

        Family(int color) { this.color = color; }

        public String id() { return name().toLowerCase(Locale.ROOT); }
    }

    public enum Device {
        ALLOY(Family.STRUCTURE), ARMOR(Family.STRUCTURE), BEAM(Family.STRUCTURE), CERAMIC(Family.STRUCTURE),
        SHELL_JOINT(Family.STRUCTURE), RING_JOINT(Family.STRUCTURE), DECK(Family.STRUCTURE),
        MATRIX(Family.COMPUTE, 3), LOGIC(Family.COMPUTE, 2), PARALLEL(Family.COMPUTE, 3),
        STORAGE(Family.COMPUTE, 1), SYNC(Family.COMPUTE, 3), HEAT_SINK(Family.COMPUTE),
        DATA_BUS(Family.DATA, 2, false), VACUUM_DUCT(Family.ENERGY, 2, false),
        MATTER_DUCT(Family.MATTER, 2, false), SWITCH(Family.DATA, 3), EXCHANGE(Family.ENERGY, 1, false),
        SHELL_FRAME(Family.STRUCTURE), NODE_HULL(Family.STRUCTURE), CONVERTER(Family.ENERGY, 5),
        CONFINEMENT(Family.MATTER, 1, false), STABILIZER(Family.MATTER, 2, false),
        EXTRACTOR(Family.ENERGY, 4), PHASE_CRYSTAL(Family.MATTER, 5, false),
        CONTROLLER(Family.CONTROL, 2), CAPTURE(Family.MATTER, 3), DECOMPOSER(Family.MATTER, 2);

        public final Family family;
        private final int light;
        private final boolean directional;

        Device(Family family) { this(family, 0, false); }

        Device(Family family, int light) { this(family, light, true); }

        Device(Family family, int light, boolean directional) {
            this.family = family;
            this.light = light;
            this.directional = directional;
        }

        public String id() { return name().toLowerCase(Locale.ROOT); }

        public boolean hasAnimatedMaterial() { return light > 0; }
    }

    private static class Directional extends ChaosDeviceBlock {
        Directional(Properties properties, Device device) {
            super(properties, device);
            registerDefaultState(stateDefinition.any().setValue(facingProperty(), Direction.NORTH));
        }

        DirectionProperty facingProperty() {
            return BlockStateProperties.HORIZONTAL_FACING;
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(facingProperty());
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            return defaultBlockState().setValue(facingProperty(),
                    context.getHorizontalDirection().getOpposite());
        }

        @Override
        public BlockState rotate(BlockState state, Rotation rotation) {
            return state.setValue(facingProperty(), rotation.rotate(state.getValue(facingProperty())));
        }

        @Override
        public BlockState mirror(BlockState state, Mirror mirror) {
            return rotate(state, mirror.getRotation(state.getValue(facingProperty())));
        }
    }

    private static final class Extractor extends Directional {
        Extractor(Properties properties) {
            super(properties, Device.EXTRACTOR);
        }

        @Override
        DirectionProperty facingProperty() {
            return BlockStateProperties.FACING;
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            return defaultBlockState().setValue(facingProperty(), context.getNearestLookingDirection().getOpposite());
        }
    }

}
