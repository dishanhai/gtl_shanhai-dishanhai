package com.dishanhai.gt_shanhai.common.machine;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraftforge.fml.ModList;

/** Site edit permission shared by physical upgrades and controller research. */
public final class MachineEditAccess {
    private MachineEditAccess() {}

    public static boolean allowed(ServerPlayer player, BlockPos pos) {
        return allowed(player, player.serverLevel(), pos);
    }

    public static boolean allowed(ServerPlayer player, ServerLevel level, BlockPos pos) {
        return player.mayBuild() && level.hasChunkAt(pos) && level.mayInteract(player, pos)
                && (!ModList.get().isLoaded("ftbchunks") || FtbClaims.canEdit(player, level, pos));
    }

    private static final class FtbClaims {
        private static boolean canEdit(ServerPlayer player, ServerLevel level, BlockPos pos) {
            var api = dev.ftb.mods.ftbchunks.api.FTBChunksAPI.api();
            if (!api.isManagerLoaded()) return false;
            var manager = api.getManager();
            if (level == player.serverLevel()) {
                return !manager.shouldPreventInteraction(player, InteractionHand.MAIN_HAND, pos,
                        dev.ftb.mods.ftbchunks.api.Protection.EDIT_BLOCK, null);
            }
            // shouldPreventInteraction derives its dimension from the player, even for a remote address.
            if (dev.ftb.mods.ftbchunks.FTBChunksWorldConfig.DISABLE_PROTECTION.get()) return true;
            boolean fake = dev.architectury.hooks.level.entity.PlayerHooks.isFake(player);
            if (fake) {
                var policy = dev.ftb.mods.ftbchunks.FTBChunksWorldConfig.FAKE_PLAYERS.get();
                if (policy.isOverride()) return !policy.shouldPreventInteraction();
            }
            if (!fake && manager.getBypassProtection(player.getUUID())) return true;
            if (level.getBlockState(pos).is(dev.ftb.mods.ftbchunks.api.FTBChunksTags.Blocks.EDIT_WHITELIST_TAG)) return true;
            var claim = manager.getChunk(new dev.ftb.mods.ftblibrary.math.ChunkDimPos(level, pos));
            if (claim != null) {
                return claim.getTeamData().canPlayerUse(player, dev.ftb.mods.ftbchunks.api.FTBChunksProperties.BLOCK_EDIT_MODE);
            }
            return !dev.ftb.mods.ftbchunks.util.DimensionFilter.isNoWildernessDimension(level.dimension())
                    && !dev.ftb.mods.ftbchunks.integration.PermissionsHelper.getNoWilderness(player,
                            dev.ftb.mods.ftbchunks.FTBChunksWorldConfig.NO_WILDERNESS.get());
        }
    }
}
