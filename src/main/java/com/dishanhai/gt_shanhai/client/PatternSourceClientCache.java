package com.dishanhai.gt_shanhai.client;

import appeng.api.stacks.AEKey;
import appeng.client.gui.me.crafting.CraftingCPUScreen;
import appeng.menu.me.crafting.CraftingStatusEntry;
import appeng.menu.me.crafting.CraftingStatusMenu;
import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.network.PatternSourceRequestPacket;
import com.dishanhai.gt_shanhai.network.ShanhaiNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/** Pattern coordinates belong to the current world, crafting screen and selected CPU. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT)
public final class PatternSourceClientCache {
    public record Info(BlockPos pos, String recipeTypeId) {}

    private static final int MAX_LOOKUP = PatternSourceRequestPacket.MAX_ENTRIES;
    private static final PatternSourceQueryState<AEKey, Info> QUERIES = new PatternSourceQueryState<>();
    private static CraftingCPUScreen<?> screen;
    private static ClientLevel level;
    private static int selectedCpu;
    private static int cursor;

    private PatternSourceClientCache() {}

    private static void reset() {
        screen = null;
        level = null;
        cursor = 0;
        QUERIES.reset();
    }

    private static @Nullable CraftingStatusMenu refreshScope() {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.getConnection() == null
                || !(mc.screen instanceof CraftingCPUScreen<?> current)
                || !(current.getMenu() instanceof CraftingStatusMenu menu)) {
            if (screen != null) reset();
            return null;
        }
        int cpu = menu.getSelectedCpuSerial();
        if (screen != current || level != mc.level || selectedCpu != cpu) {
            reset();
            screen = current;
            level = mc.level;
            selectedCpu = cpu;
        }
        return menu;
    }

    @SubscribeEvent
    public static void clientTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END && screen != null) refreshScope();
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        reset();
    }

    public static void poll(CraftingCPUScreen<?> source, List<CraftingStatusEntry> entries) {
        if (source != Minecraft.getInstance().screen) return;
        CraftingStatusMenu menu = refreshScope();
        if (menu == null || selectedCpu < 0 || entries.isEmpty()) return;
        long now = System.nanoTime();
        if (!QUERIES.shouldPoll(now)) return;
        int size = entries.size();
        if (cursor >= size) cursor = 0;
        var wanted = new LinkedHashSet<AEKey>();
        for (int i = 0; i < Math.min(MAX_LOOKUP * 2, size) && wanted.size() < MAX_LOOKUP; i++) {
            CraftingStatusEntry entry = entries.get(cursor);
            cursor = (cursor + 1) % size;
            var key = entry.getWhat();
            if (!entry.isDeleted() && key != null && !QUERIES.known(key, now)) wanted.add(key);
        }
        if (wanted.isEmpty()) return;
        List<AEKey> keys = new ArrayList<>(wanted);
        long requestId = QUERIES.start(keys, now);
        ShanhaiNetwork.CHANNEL.sendToServer(new PatternSourceRequestPacket(requestId,
                menu.containerId, selectedCpu, keys));
    }

    public static void accept(long requestId, int container, int cpu, List<AEKey> keys,
                              List<BlockPos> positions, List<String> recipeTypeIds) {
        CraftingStatusMenu menu = refreshScope();
        if (menu == null || menu.containerId != container || selectedCpu != cpu) return;
        long now = System.nanoTime();
        if (!QUERIES.accepts(requestId, now)) return;
        Map<AEKey, Info> matches = new HashMap<>();
        for (int i = 0; i < keys.size(); i++) {
            matches.put(keys.get(i), new Info(positions.get(i), recipeTypeIds.get(i)));
        }
        QUERIES.finish(requestId, matches, now);
    }

    public static @Nullable Info get(@Nullable AEKey key) {
        return key == null || refreshScope() == null ? null : QUERIES.get(key, System.nanoTime());
    }
}
