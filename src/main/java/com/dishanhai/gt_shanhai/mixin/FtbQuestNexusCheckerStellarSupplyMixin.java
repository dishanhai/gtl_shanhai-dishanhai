package com.dishanhai.gt_shanhai.mixin;

import appeng.api.networking.IGrid;
import appeng.api.storage.MEStorage;
import com.dishanhai.gt_shanhai.common.shop.ShopAeNetwork;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.UUID;

@Pseudo
@Mixin(targets = "com.dishanhai.ftb_quest_nexus.checker.CheckerBlockEntity", remap = false)
public abstract class FtbQuestNexusCheckerStellarSupplyMixin implements ShopAeNetwork.Provider {
    @Shadow private UUID teamId;
    @Shadow public abstract boolean canManage(ServerPlayer player);
    @Shadow private boolean isBoundTeamCurrent() { throw new AssertionError(); }

    @Inject(method = "onLoad", at = @At("RETURN"), require = 1)
    private void gtShanhai$trackChecker(CallbackInfo ci) {
        if (((BlockEntity) (Object) this).getLevel() instanceof ServerLevel) ShopAeNetwork.registerStellarChecker(this);
    }

    @Inject(method = "unloadNode", at = @At("HEAD"), require = 1)
    private void gtShanhai$forgetChecker(CallbackInfo ci) {
        ShopAeNetwork.unregisterStellarChecker(this);
    }

    @Override public boolean isOnline() {
        var node = getActionableNode();
        return node != null && node.isActive();
    }

    @Override public boolean servesPlayer(ServerPlayer player) {
        return teamId != null && canManage(player) && isBoundTeamCurrent();
    }

    @Override public MEStorage storage() {
        var grid = grid();
        return grid == null ? null : grid.getStorageService().getInventory();
    }

    @Override public IGrid grid() {
        var node = getActionableNode();
        return node == null ? null : node.getGrid();
    }
}
