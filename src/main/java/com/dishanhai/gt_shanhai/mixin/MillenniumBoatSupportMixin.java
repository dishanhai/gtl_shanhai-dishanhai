package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumCollision;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumWorld;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.Boat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 原版仅枚举方块状态，无法识别千载星辰的动态承重面。 */
@Mixin(value = ServerGamePacketListenerImpl.class, remap = false)
public abstract class MillenniumBoatSupportMixin {
    @ModifyReturnValue(method = {"noBlocksAround(Lnet/minecraft/world/entity/Entity;)Z",
            "m_9793_(Lnet/minecraft/world/entity/Entity;)Z"}, at = @At("RETURN"), require = 1, remap = false)
    private boolean gtShanhai$checkMillenniumSupport(boolean empty, Entity entity) {
        if (!empty || !(entity instanceof Boat boat) || boat.noPhysics || boat.isNoGravity()
                || boat.isSpectator() || boat.isPassenger() || !boat.isAlive()) return empty;
        var player = ((ServerGamePacketListenerImpl) (Object) this).player;
        if (boat.level() != player.level()) return empty;
        var driver = boat.getControllingPassenger();
        if (driver != null && (driver != player || driver.isSpectator() || driver.noPhysics)) return empty;
        var sites = MillenniumWorld.installations(boat.level());
        return sites.isEmpty() || !MillenniumCollision.supportsBoat(sites, boat.level().getGameTime(), boat.getBoundingBox());
    }
}
