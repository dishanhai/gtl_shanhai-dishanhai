package com.dishanhai.gt_shanhai.network;

import com.dishanhai.gt_shanhai.common.machine.MachineEditAccess;
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuMonitorWall;
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuVisionCoreMachine;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.function.Supplier;

/** Opens the regular machine menu from its observation wall. */
public record GuixuMonitorOpenPacket(BlockPos controller) {
    private static final ResourceLocation FUSION_GLASS = new ResourceLocation("gtceu", "fusion_glass");

    public GuixuMonitorOpenPacket(FriendlyByteBuf buffer) {
        this(buffer.readBlockPos());
    }

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeBlockPos(controller);
    }

    public void handle(Supplier<NetworkEvent.Context> supplier) {
        var context = supplier.get();
        context.enqueueWork(() -> open(context.getSender()));
        context.setPacketHandled(true);
    }

    private void open(ServerPlayer player) {
        if (player == null || !player.isAlive() || player.isSpectator()
                || player.containerMenu != player.inventoryMenu) return;
        var level = player.serverLevel();
        if (controller.distToCenterSqr(player.getX(), player.getY(), player.getZ()) > 64 * 64
                || !MachineEditAccess.allowed(player, controller)
                || !(MetaMachine.getMachine(level, controller) instanceof GuixuVisionCoreMachine host)
                || host.isInValid() || !host.isFormed()) return;

        var eye = player.getEyePosition();
        // The projection is slightly in front of the glass. Allow that offset on the same ray.
        var end = eye.add(player.getLookAngle().scale(player.getBlockReach() + 0.15));
        var hit = level.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        var glass = hit.getBlockPos();
        if (hit.getType() != HitResult.Type.BLOCK || !level.hasChunkAt(glass)
                || !GuixuMonitorWall.contains(controller, host.getFrontFacing(), glass)
                || !MachineEditAccess.allowed(player, glass)
                || !FUSION_GLASS.equals(ForgeRegistries.BLOCKS.getKey(level.getBlockState(glass).getBlock()))) return;
        host.tryToOpenUI(player, InteractionHand.MAIN_HAND, hit);
    }
}
