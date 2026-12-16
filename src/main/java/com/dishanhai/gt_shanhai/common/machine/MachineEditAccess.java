package com.dishanhai.gt_shanhai.common.machine;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraftforge.fml.ModList;

/** Site edit permission shared by physical upgrades and controller research. */
public final class MachineEditAccess {
    private MachineEditAccess() {}

    public static boolean allowed(ServerPlayer player, BlockPos pos) {
        var level = player.serverLevel();
        return player.mayBuild() && level.hasChunkAt(pos) && level.mayInteract(player, pos)
                && (!ModList.get().isLoaded("ftbchunks") || FtbClaims.canEdit(player, pos));
    }

    private static final class FtbClaims {
        private static boolean canEdit(ServerPlayer player, BlockPos pos) {
            var api = dev.ftb.mods.ftbchunks.api.FTBChunksAPI.api();
            return api.isManagerLoaded() && !api.getManager().shouldPreventInteraction(player,
                    InteractionHand.MAIN_HAND, pos, dev.ftb.mods.ftbchunks.api.Protection.EDIT_BLOCK, null);
        }
    }
}
