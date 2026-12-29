package com.dishanhai.gt_shanhai.client.renderer.hostfx;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 归墟视界枢核 · <b>藏真块 / 恢复</b>（客户端，每帧 + 每秒对账两条驱动）。
 *
 * <h2>为什么要有它（"藏真块 + 画转块"）</h2>
 * 造型里内环带与 8 艘飞船是<b>真方块</b>；而我们要画的是"转起来的内环"和"沿环飞的飞船"。
 * 不藏起来就会看到"静止的真块 + 叠在上面的动块"两层。所以按原始终焉引擎那套做法：
 * <b>成型期间把那些格子在客户端写成 AIR，未成型时按台账写回原方块</b>。
 *
 * <h2>与 {@code GtlAddClientCompat.hideRingsAt} 的关系（照搬做法，不是自造）</h2>
 * 同一套不变式，逐条对齐：
 * <ol>
 *   <li><b>先记账再写</b>（只记录非空气状态）：<b>绝不</b>把"上次被我们写成 AIR"的格子记成 AIR
 *       （那是旧实现的死亡路径：一旦记错就永远救不回来）；</li>
 *   <li><b>恢复要去抖</b>：{@code isFormed()} 会抖（部件区块卸载 ⇒ 每 4 tick 异步重查），
 *       连续未成型 {@link HostFxHidePolicy#RESTORE_DEBOUNCE_TICKS} tick（2 秒）才真的写回；</li>
 *   <li>台账只属于创建它的客户端世界。卸载丢弃旧记录，禁止写入下一次连接。</li>
 *   <li><b>每帧 O(1)</b>：已藏且扫全 ⇒ 直接短路，不重复遍历（只在"首次/未扫全"时扫一遍）。</li>
 * </ol>
 *
 * <h2>🔴 2026-10-24 傍晚：为"结构被打掉后世界缺块"新增的三件事</h2>
 * 用户原话：「<b>破坏主机结构之后，被隐藏的方块没有重新渲染回实体</b>」（他标为最严重）。
 * <ol>
 *   <li><b>心跳</b>：{@link #noteFormed} 每次"确认成型并且这一帧真的算过它"就记一次时间；
 *       {@link #reconcile} 每秒跑一次，超过
 *       {@link HostFxHidePolicy#STALE_HEARTBEAT_MS} 没心跳 ⇒ <b>立刻按台账写回 + WARN</b>；</li>
 *   <li><b>不依赖 BER</b>：{@code reconcile} 由 {@link HostFxHideTicker}（client tick）驱动，
 *       <b>哪怕控制器的方块实体已经不存在、区块已卸载、玩家走远</b>，台账也一定会被处理掉；</li>
 *   <li>只在原世界仍有效时通过 {@link #restoreAll(Level, String)} 显式还原。</li>
 * </ol>
 * 判定规则本体在 {@link HostFxHidePolicy}（纯逻辑、可离线跑真值表）。
 *
 * <h2>降级</h2>
 * 任何异常 ⇒ {@link HostFxFallback#degrade} 到"不藏块"，宁愿看到两层也不要留下幽灵方块。
 */
public final class HostFxHide {

    private HostFxHide() {}

    /** 连续未成型多久才恢复（tick）。与老机器同一口径（5 秒）⇒ 🔴 2026-10-24 傍晚改 2 秒。 */
    public static final int RESTORE_DEBOUNCE_TICKS = HostFxHidePolicy.RESTORE_DEBOUNCE_TICKS;

    /** 主机位置 → (被藏的格子 → 写 AIR 之前的状态)。 */
    private static final Map<Long, Ledger<BlockState>> HIDDEN = new HashMap<>();

    enum Scan { REUSE, RESCAN, ROTATED }

    /** One controller orientation. The chunk index lets an unload forget only its own cells. */
    static final class Ledger<S> {
        private final Direction facing;
        final Map<Long, S> cells = new HashMap<>();
        private final Long2ObjectOpenHashMap<LongOpenHashSet> chunks = new Long2ObjectOpenHashMap<>();

        Ledger(Direction facing) { this.facing = facing; }

        Scan scan(Direction requested, boolean incomplete, Long lastScan, long now) {
            if (facing != requested) return Scan.ROTATED;
            return !incomplete && !cells.isEmpty() && lastScan != null && now - lastScan < RESCAN_INTERVAL_MS
                    ? Scan.REUSE : Scan.RESCAN;
        }

        boolean record(BlockPos pos, S state) {
            long key = pos.asLong();
            var previous = cells.put(key, state);
            if (previous == null) chunks.computeIfAbsent(ChunkPos.asLong(pos), k -> new LongOpenHashSet()).add(key);
            return previous != state;
        }

        void unindex(BlockPos pos) {
            long chunk = ChunkPos.asLong(pos);
            var keys = chunks.get(chunk);
            if (keys != null && keys.remove(pos.asLong()) && keys.isEmpty()) chunks.remove(chunk);
        }

        boolean discardChunk(long chunk) {
            var keys = chunks.remove(chunk);
            if (keys == null) return false;
            for (long cell : keys) cells.remove(cell);
            return true;
        }
    }
    /** 主机位置 → 本轮是否扫全（有未加载区块就置位，下帧重扫）。 */
    private static final Set<Long> INCOMPLETE = new HashSet<>();
    /** 主机位置 → 连续未成型的起点（毫秒墙钟，暂停时也走）。 */
    private static final Map<Long, Long> UNFORMED_SINCE = new HashMap<>();
    /** 主机位置 → 上一次扫表的墙钟毫秒（用于"每 2 秒补扫一次"，兜住区块重载把真块送回来的情况）。 */
    private static final Map<Long, Long> LAST_SCAN_MS = new HashMap<>();
    /** 主机位置 → 上一次<b>确认成型</b>的墙钟毫秒（心跳；{@link HostFxHidePolicy#STALE_HEARTBEAT_MS}）。 */
    private static final Map<Long, Long> LAST_FORMED_MS = new HashMap<>();
    /** 补扫间隔（毫秒）：1704 格 × 每 2 秒 ≈ 850 次 getBlockState/秒，可以忽略。 */
    public static final long RESCAN_INTERVAL_MS = 2000L;
    private static final HostFxLevelScope<Level> WORLD = new HostFxLevelScope<>(HostFxHide::releaseWorld);

    /** 上一秒对账的读数（日志/报告用）。 */
    private static int lastReconcileCells;
    private static String lastReconcileWhy = "none";
    private static long lastReconcileMs;

    /**
     * 台账版本号：<b>只要台账内容真的变了就自增</b>（新格子被藏 / 恢复 / 换维度清表）。
     * 缓冲按主机单独失效，此计数仅用于诊断。
     */
    private static long stamp = 1L;

    /** 台账版本号（只读）。 */
    public static long stamp() {
        return stamp;
    }

    /**
     * 取某台主机的台账（世界坐标 → <b>写 AIR 之前的方块状态</b>），<b>只读</b>。
     *
     * <p>烘焙器 {@link HostFxBaked#cells} 的输入就是它 ⇒ "藏了哪些格、就烘哪些格"，
     * 不会出现"藏 A 画 B"的错位（伪神那边靠图案重算，我们靠记账，更保险）。
     *
     * @return 没有台账 / 台账为空时返回 {@code null}
     */
    public static Map<Long, BlockState> ledger(BlockPos controllerPos) {
        final Map<Long, BlockState> mine = cellsOf(controllerPos.asLong());
        if (mine == null || mine.isEmpty()) {
            return null;
        }
        return java.util.Collections.unmodifiableMap(mine);
    }

    /** 当前被藏起来的格子总数（给报告/调试用，只读）。 */
    public static int hiddenCount() {
        int n = 0;
        for (var ledger : HIDDEN.values()) {
            n += ledger.cells.size();
        }
        return n;
    }

    /** 当前有台账的主机数（只读）。 */
    public static int hostCount() {
        return HIDDEN.size();
    }

    /** 有台账的主机键（{@code BlockPos.asLong()}）。对账器要遍历它。 */
    public static Set<Long> hosts() {
        return new HashSet<>(HIDDEN.keySet());
    }

    /** 上一次对账的读数（一格都没藏时也能回答"对账跑过了"）。 */
    public static String lastReconcile() {
        return "cells=" + lastReconcileCells + " why=" + lastReconcileWhy
                + " age=" + (lastReconcileMs == 0L ? "never" : (System.currentTimeMillis() - lastReconcileMs) + "ms");
    }

    /**
     * <b>心跳</b>：确认这台主机这一帧成型、并且我们真的算过它。
     *
     * <p>它<b>与"要不要藏"无关</b>（{@code host_fx_hide_real_blocks=false} 时也照打）——
     * 因为它回答的是"我们还在看着这台主机吗"，而不是"我们在藏它吗"。
     * 少打一次心跳的后果是 2 秒后台账被还原（安全，但会白跑一次烘焙）。
     */
    public static void noteFormed(BlockPos controllerPos) {
        if (controllerPos == null) {
            return;
        }
        LAST_FORMED_MS.put(controllerPos.asLong(), System.currentTimeMillis());
    }

    static void bindLevel(Level level) {
        WORLD.bind(level);
    }

    static void unload(Level level) {
        WORLD.unload(level);
    }

    static void forgetChunk(Level level, long chunk) {
        if (!WORLD.owns(level)) return;
        HIDDEN.forEach((host, ledger) -> {
            if (!ledger.discardChunk(chunk)) return;
            LAST_SCAN_MS.remove(host);
            changed(host);
        });
    }

    private static Map<Long, BlockState> cellsOf(long host) {
        var ledger = HIDDEN.get(host);
        return ledger == null ? null : ledger.cells;
    }

    private static void changed(long hostKey) {
        stamp++;
        HostFxRingGroups.invalidate(hostKey);
    }

    /**
     * 成型期间每帧调用：把本机该藏的格子写成 AIR。
     *
     * <p>短路条件：已有台账且上一轮扫全 ⇒ 直接返回（O(1)），与老实现一致。
     */
    public static void hide(Level level, BlockPos controllerPos, Direction facing) {
        if (level == null) {
            return;
        }
        bindLevel(level);
        final long hostKey = controllerPos.asLong();
        final long nowMs = System.currentTimeMillis();
        var ledger = HIDDEN.get(hostKey);
        var scan = ledger == null ? Scan.RESCAN
                : ledger.scan(facing, INCOMPLETE.contains(hostKey), LAST_SCAN_MS.get(hostKey), nowMs);
        if (scan == Scan.ROTATED) {
            restoreOne(level, hostKey, ledger.cells, "facing_changed");
            ledger = null;
        }
        noteFormed(controllerPos);                 // 心跳：走得到这里 = 结构是成型的
        UNFORMED_SINCE.remove(hostKey);            // 进入 hide 路径 = 撤销恢复去抖

        if (scan == Scan.REUSE) return;
        if (ledger == null) {
            ledger = new Ledger<>(facing);
            HIDDEN.put(hostKey, ledger);
        }
        LAST_SCAN_MS.put(hostKey, nowMs);

        boolean scannedAll = true;
        boolean changed = false;
        final List<BlockPos> targets = HostFxGeometry.hideTargets();
        for (BlockPos local : targets) {
            // 🔴 2026-10-24 修：原来写的是 controllerPos.offset(rotate(facing, local)) ——
            //    local 是"生成器坐标"（环心 = (0, RING_Y, 0)、控制器 = (72, 21, 0)），
            //    直接当"控制器相对偏移"用就<b>少减了一次控制器坐标</b>，整批格子偏移 (-72,-11,0)，
            //    结果是"真环没被藏、别处被挖洞"。统一走 worldFromGenerator（藏块/烘焙/探针同一份换算）。
            final BlockPos world = HostFxGeometry.worldFromGenerator(controllerPos, facing,
                    local.getX(), local.getY(), local.getZ());
            if (!level.isLoaded(world)) {
                scannedAll = false;
                continue;
            }
            final BlockState current = level.getBlockState(world);
            if (current.isAir()) {
                continue;                    // 本来就空 / 已被我们写过（已在台账里）
            }
            if (ledger.record(world, current)) changed = true;
            level.setBlock(world, Blocks.AIR.defaultBlockState(), 2 | 16 | 32);
        }
        if (changed) {
            changed(hostKey);
        }
        if (scannedAll) {
            INCOMPLETE.remove(hostKey);
        } else {
            INCOMPLETE.add(hostKey);
        }
    }

    /**
     * 未成型期间每帧调用：连续未成型够久就按台账写回（这条是"看得见主机"时的快路径；
     * 看不见时的保险是 {@link #reconcile}）。
     *
     * @param nowMs 墙钟毫秒（由调用方给，便于测试与"暂停也计时"）
     */
    public static void restore(Level level, BlockPos controllerPos, long nowMs) {
        if (!WORLD.owns(level)) {
            return;
        }
        final long hostKey = controllerPos.asLong();
        final Map<Long, BlockState> ledger = cellsOf(hostKey);
        if (ledger == null || ledger.isEmpty()) {
            return;
        }
        // 注意：这里<b>不</b>更新心跳 —— 未成型就是没有心跳
        final Long since = UNFORMED_SINCE.computeIfAbsent(hostKey, k -> nowMs);
        if (!HostFxHidePolicy.needsRestore(true, LAST_FORMED_MS.get(hostKey), since, nowMs)) {
            return;
        }
        restoreOne(level, hostKey, ledger, "unformed_"
                + (nowMs - since) + "ms");
    }

    /**
     * 🔴 <b>运行时对账（每秒一次，由 {@link HostFxHideTicker} 驱动，不依赖 BER）</b>。
     *
     * <p>对每一台还有台账的主机：判定"结构是不是已经不该被藏了"，是 ⇒
     * <b>立刻按台账把每一格写回，并打一行 WARN</b>。用户口径：
     * 「每 N 秒检查'台账里记着要藏的格，当前是否仍是我们藏的那个状态；
     * 结构已失型却没还原 ⇒ 立即还原并打一行 WARN'」。
     *
     * @return 这一次对账还原了多少格
     */
    public static int reconcile(Level level, long nowMs) {
        if (!WORLD.owns(level)) {
            WORLD.bind(null);
            return 0;
        }
        if (HIDDEN.isEmpty()) {
            lastReconcileCells = 0;
            lastReconcileWhy = "ledger_empty";
            lastReconcileMs = nowMs;
            return 0;
        }
        int restoredCells = 0;
        for (Long hostKey : new ArrayList<>(HIDDEN.keySet())) {
            final Map<Long, BlockState> ledger = cellsOf(hostKey);
            if (ledger == null || ledger.isEmpty()) {
                discardAnnihilatedHost(BlockPos.of(hostKey));
                continue;
            }
            final Long lastFormed = LAST_FORMED_MS.get(hostKey);
            final Long unformedSince = UNFORMED_SINCE.get(hostKey);
            lastReconcileCells = ledger.size();
            lastReconcileWhy = HostFxHidePolicy.why(true, lastFormed, unformedSince, nowMs);
            if (!HostFxHidePolicy.needsRestore(true, lastFormed, unformedSince, nowMs)) {
                // 逐格对账（用户明确要求"当前是否仍是我们藏的那个状态"）：
                // 已经不是空气 ⇒ 别人动过 ⇒ 从台账摘掉，还原时不再覆盖它。
                if (dropTouched(level, HIDDEN.get(hostKey)) > 0) changed(hostKey);
                continue;
            }
            restoredCells += restoreOne(level, hostKey, ledger,
                    lastReconcileWhy + "_reconcile");
        }
        lastReconcileMs = nowMs;
        return restoredCells;
    }

    /**
     * 把台账里"已经被别人改过"的格子摘掉（我们藏的时候写的是 AIR ⇒ 现在的判据是"还不是空气"）。
     *
     * @return 摘掉了多少格
     */
    private static int dropTouched(Level level, Ledger<BlockState> ledger) {
        int dropped = 0;
        final java.util.Iterator<Map.Entry<Long, BlockState>> it = ledger.cells.entrySet().iterator();
        while (it.hasNext()) {
            final Map.Entry<Long, BlockState> e = it.next();
            final BlockPos pos = BlockPos.of(e.getKey());
            if (!level.isLoaded(pos)) {
                continue;                        // 未加载：状态未知，别动（下次再说）
            }
            if (!HostFxHidePolicy.keepInLedger(level.getBlockState(pos).isAir())) {
                it.remove();
                ledger.unindex(pos);
                dropped++;
            }
        }
        return dropped;
    }

    /** 山海：停用藏塊時立即還原，不能讓成型心跳持續阻止去抖還原。 */
    public static void restoreImmediately(Level level, BlockPos controllerPos) {
        if (!WORLD.owns(level)) return;
        long key = controllerPos.asLong();
        Map<Long, BlockState> ledger = cellsOf(key);
        if (ledger != null && !ledger.isEmpty()) {
            restoreOne(level, key, ledger, "hiding_disabled");
        }
    }

    /** 真还原：逐格写回 + 清台账 + 一行 WARN。 */
    private static int restoreOne(Level level, long hostKey, Map<Long, BlockState> ledger, String why) {
        if (!WORLD.owns(level)) return 0;
        int written = 0;
        int skipped = 0;
        int touched = 0;
        for (Map.Entry<Long, BlockState> e : ledger.entrySet()) {
            final BlockPos pos = BlockPos.of(e.getKey());
            if (!level.isLoaded(pos)) {
                skipped++;
                continue;
            }
            if (!HostFxHidePolicy.keepInLedger(level.getBlockState(pos).isAir())) {
                touched++;
                continue;
            }
            level.setBlock(pos, e.getValue(), 2 | 16 | 32);
            written++;
        }
        final int cells = ledger.size();
        HIDDEN.remove(hostKey);
        INCOMPLETE.remove(hostKey);
        UNFORMED_SINCE.remove(hostKey);
        LAST_SCAN_MS.remove(hostKey);
        LAST_FORMED_MS.remove(hostKey);
        changed(hostKey);
        lastReconcileCells = 0;
        GTDishanhaiMod.LOGGER.warn("[SHANHAI-HOSTFX] restore host={} cells={} written={} notLoaded={} touched={} "
                        + "why={} （按台账写回原方块）",
                BlockPos.of(hostKey).toShortString(), cells, written, skipped, touched, why);
        return written;
    }

    /** Only a still-live owner may request write-back. Unloading a world only drops its ledger. */
    public static void clearAll(Level level) {
        if (level != null && !WORLD.owns(level)) return;
        if (level != null) restoreAll(level, "level_change");
        WORLD.bind(null);
    }

    private static void releaseWorld() {
        HIDDEN.clear();
        INCOMPLETE.clear();
        UNFORMED_SINCE.clear();
        LAST_SCAN_MS.clear();
        LAST_FORMED_MS.clear();
        HostFxRingGroups.clear();
        GuixuHostFxRenderer.releaseWorldResources();
        stamp++;
    }

    /** 兼容旧调用（没有 Level 可写时只能丢表；新代码请用 {@link #clearAll(Level)}）。 */
    public static void clearAll() {
        clearAll(null);
    }

    /** 退出世界前显式全还（一道保险；正常路径由 {@link #reconcile} 兜住）。 */
    public static int restoreAll(Level level, String why) {
        if (!WORLD.owns(level)) {
            return 0;
        }
        int n = 0;
        for (Long hostKey : new ArrayList<>(HIDDEN.keySet())) {
            final Map<Long, BlockState> ledger = cellsOf(hostKey);
            if (ledger != null && !ledger.isEmpty()) {
                n += restoreOne(level, hostKey, ledger, why);
            }
        }
        return n;
    }

    /** 主机被移除/换维度时立刻按台账写回（不等去抖、不等心跳）。 */
    public static void restoreNow(Level level, BlockPos controllerPos) {
        if (!WORLD.owns(level) || controllerPos == null) {
            return;
        }
        final long hostKey = controllerPos.asLong();
        final Map<Long, BlockState> ledger = cellsOf(hostKey);
        if (ledger == null || ledger.isEmpty()) {
            discardAnnihilatedHost(controllerPos);
            return;
        }
        restoreOne(level, hostKey, ledger, "restore_now");
    }

    public static void discardAnnihilatedHost(BlockPos controllerPos) {
        long key = controllerPos.asLong();
        if (HIDDEN.remove(key) != null) changed(key);
        INCOMPLETE.remove(key);
        UNFORMED_SINCE.remove(key);
        LAST_SCAN_MS.remove(key);
        LAST_FORMED_MS.remove(key);
    }
}
