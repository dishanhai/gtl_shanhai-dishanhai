package com.dishanhai.gt_shanhai.common.ae2.quantum;

import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.IGrid;
import appeng.api.networking.crafting.ICraftingCPU;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.menu.me.crafting.CraftingStatusMenu;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.common.item.PatternRecipeTypeHelper;
import com.dishanhai.gt_shanhai.mixin.CraftingStatusMenuAccessor;
import com.dishanhai.gt_shanhai.network.PatternSourceResponsePacket;
import com.dishanhai.gt_shanhai.network.ShanhaiNetwork;

import org.gtlcore.gtlcore.common.machine.multiblock.part.ae.MEPatternBufferPartMachineBase;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.HashMap;
import java.util.concurrent.TimeUnit;

/**
 * "合成状态"详情页物品溯源：给一批 AEKey，找出玩家当前打开的合成状态菜单绑定的量子CPU
 * 所在网络内，哪些样板总成的样板输出里含有它，回传坐标 + 配方类型。
 * 扫描目标是 {@link MEPatternBufferPartMachineBase}（GTLCore 全系样板总成基类），而不只是星律
 * （{@code RecipeTypePatternBufferPartMachine}）——网络里还可能有 GTLCore 库存/普通样板总成、
 * 通配符样板总成（{@code MEWildcardPatternBufferPartMachine}）、gtladditions 超级样板总成
 * （{@code MESuperPatternBufferPartMachine}）等同族兄弟类，只扫星律会漏掉挂在这些总成上的样板，
 * 导致"有的配方没法被反射"。
 * 只读查询，不改任何机器/样板状态；每次调用只读 {@link MEPatternBufferPartMachineBase#getAvailablePatterns()}
 * （星律实例的重写会自动带上通配符展开），复用星律自身"AE2身份只读"纪律同款的 {@link PatternRecipeTypeHelper#peekRecipeTypeId}。
 */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class PatternSourceLookupHelper {

    private static final Logger LOG = LoggerFactory.getLogger("gt_shanhai:pattern_source");

    /** 同一玩家两次全网扫描的最小间隔（毫秒）——扫描在主线程同步执行，必须限频防刷。 */
    private static final long PER_PLAYER_COOLDOWN = TimeUnit.MILLISECONDS.toNanos(250);

    // Request work and both lifecycle callbacks run on the server thread.
    private static final Map<UUID, Long> LAST_QUERY = new HashMap<>();

    private PatternSourceLookupHelper() {
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) LAST_QUERY.remove(player.getUUID());
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        LAST_QUERY.clear();
    }

    public static void resolveAndReply(ServerPlayer player, long requestId, int containerId,
                                       int cpuSerial, List<AEKey> keys) {
        long now = System.nanoTime();
        if (player.server.getPlayerList().getPlayer(player.getUUID()) != player) return;
        if (!(player.containerMenu instanceof CraftingStatusMenu statusMenu)
                || statusMenu.containerId != containerId || statusMenu.getSelectedCpuSerial() != cpuSerial) return;
        Long last = LAST_QUERY.get(player.getUUID());
        if (last != null && now - last < PER_PLAYER_COOLDOWN) return;
        LAST_QUERY.put(player.getUUID(), now);

        long queryStart = now;
        ICraftingCPU cpu = ((CraftingStatusMenuAccessor) statusMenu).gtShanhai$getSelectedCpuRaw();
        if (!(cpu instanceof QuantumCraftingCPU quantumCpu)) {
            reply(player, requestId, containerId, cpuSerial, List.of(), List.of(), List.of());
            return;
        }
        IGrid grid = quantumCpu.getGrid();
        Level level = quantumCpu.getLevel();
        if (grid == null || level == null) {
            reply(player, requestId, containerId, cpuSerial, List.of(), List.of(), List.of());
            return;
        }

        Set<AEKey> wantedKeys = new HashSet<>(keys);
        Set<AEKey> foundSet = new HashSet<>();
        List<AEKey> foundKeys = new ArrayList<>();
        List<BlockPos> foundPositions = new ArrayList<>();
        List<String> foundTypes = new ArrayList<>();

        long bufferStart = System.nanoTime();
        Set<MEPatternBufferPartMachineBase> buffers = grid.getMachines(MEPatternBufferPartMachineBase.class);
        long bufferElapsed = System.nanoTime() - bufferStart;
        LOG.debug("[PatternSource] request={} buffersFound={} discoverMs={}",
                keys.size(), buffers.size(), bufferElapsed / 1_000_000.0);

        for (MEPatternBufferPartMachineBase buffer : buffers) {
            long bufPatStart = System.nanoTime();
            var patterns = buffer.getAvailablePatterns();
            long bufPatElapsed = System.nanoTime() - bufPatStart;
            LOG.debug("[PatternSource] scan pos={} class={} patterns={} fetchMs={}",
                    buffer.getPos(), buffer.getClass().getSimpleName(), patterns.size(), bufPatElapsed / 1_000_000.0);
            for (IPatternDetails pattern : patterns) {
                GenericStack[] outputs = pattern.getOutputs();
                if (outputs == null) continue;
                for (GenericStack output : outputs) {
                    if (output == null || output.what() == null) continue;
                    AEKey what = output.what();
                    if (foundSet.contains(what) || !wantedKeys.contains(what)) continue;
                    ItemStack patternStack = pattern.getDefinition().toStack();
                    String typeId = PatternRecipeTypeHelper.peekRecipeTypeId(patternStack, level);
                    if (typeId.isEmpty()) continue;
                    LOG.debug("[PatternSource] match what={} pos={} type={}", what, buffer.getPos(), typeId);
                    foundSet.add(what);
                    foundKeys.add(what);
                    foundPositions.add(buffer.getPos());
                    foundTypes.add(typeId);
                }
            }
            if (foundKeys.size() >= wantedKeys.size()) break;
        }

        long totalElapsed = System.nanoTime() - queryStart;
        LOG.debug("[PatternSource] done totalMs={} replied={}", totalElapsed / 1_000_000.0, foundKeys.size());
        reply(player, requestId, containerId, cpuSerial, foundKeys, foundPositions, foundTypes);
    }

    private static void reply(ServerPlayer player, long requestId, int containerId, int cpuSerial,
                              List<AEKey> foundKeys, List<BlockPos> foundPositions, List<String> foundTypes) {
        ShanhaiNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                new PatternSourceResponsePacket(requestId, containerId, cpuSerial, foundKeys, foundPositions, foundTypes));
    }
}
