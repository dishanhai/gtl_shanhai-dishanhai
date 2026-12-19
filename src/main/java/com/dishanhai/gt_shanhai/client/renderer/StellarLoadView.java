package com.dishanhai.gt_shanhai.client.renderer;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.common.machine.StellarLoad;
import com.dishanhai.gt_shanhai.network.StellarLoadPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;

/** Client main thread. A live controller refreshes every four ticks, including after entering range. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT)
public final class StellarLoadView {
    private static final Map<BlockPos, Sample> SAMPLES = new HashMap<>();
    private static ClientLevel world;

    private StellarLoadView() {}

    record Sample(long received, StellarLoad load) {
        boolean valid(long now) {
            return now >= received && now - received < 3 * StellarLoad.PERIOD;
        }
    }

    public static void receive(StellarLoadPacket packet) {
        var level = Minecraft.getInstance().level;
        if (level == null || !level.dimension().location().equals(packet.dimension())) return;
        if (world != level) {
            SAMPLES.clear();
            world = level;
        }
        if (packet.load().equals(StellarLoad.NONE)) SAMPLES.remove(packet.controller());
        else SAMPLES.put(packet.controller(), new Sample(level.getGameTime(), packet.load()));
    }

    public static StellarLoad sample(ClientLevel level, BlockPos controller) {
        var sample = level == world ? SAMPLES.get(controller) : null;
        return sample != null && sample.valid(level.getGameTime()) ? sample.load() : StellarLoad.NONE;
    }

    public static void remove(ClientLevel level, BlockPos controller) {
        if (level == world) SAMPLES.remove(controller);
    }

    @SubscribeEvent
    public static void tick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.level != world || SAMPLES.isEmpty()) return;
        long now = event.level.getGameTime();
        if (now % 16 == 0) SAMPLES.values().removeIf(sample -> !sample.valid(now));
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() == world) {
            world = null;
            SAMPLES.clear();
        }
    }
}
