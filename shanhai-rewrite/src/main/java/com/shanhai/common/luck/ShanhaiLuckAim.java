package com.shanhai.common.luck;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * 四个玩具里"点选中哪一格"的那一半：<b>右键产生一条预约（arm），随机刻/雷判定把它消费掉</b>。
 *
 * <h2>为什么需要这么一张表</h2>
 * 掺手的两个注入点（{@code ServerLevel#tickChunk} 里的 {@code getBlockRandomPos} 与
 * {@code BlockState#randomTick}）<b>拿不到玩家</b>，只拿得到 level / chunk / pos。
 * 所以入口（玩家右键）把 {@code {维度, 坐标, 到期 tick}} 记进本表，
 * 注入点只按"维度 + 是否同一个 chunk（+ 同一个 section）"做 O(1) 命中，<b>不查玩家、不遍历世界</b>。
 *
 * <h2>三条纪律（每一条都对应一个具体的坑）</h2>
 * <ol>
 *   <li><b>命中即解除</b>：一次右键只偷一抽 ⇒ 不会让整片田/整张图每 tick 都被顶到目标格。</li>
 *   <li><b>目标必须与"当前 tick 的那个 section"同区块同 section</b>：原版拿返回值后
 *       {@code getBlockState(x-minX, y-baseY, z-minZ)} 走 {@code PalettedContainer#getIndex}
 *       <b>没有边界检查</b> ⇒ 越界会静默读到错的方块（偏移大时数组越界）。</li>
 *   <li><b>到期自动作废</b>：玩家右键后一直不满足条件（雷暴没来 / randomTickSpeed=0）时，
 *       预约不许永远挂着（否则几小时后突然落雷）。</li>
 * </ol>
 *
 * <h2>为什么是普通 HashMap</h2>
 * 读写的两端都在<b>服务端主线程</b>（右键事件与 {@code ServerLevel#tickChunk} 都在主线程），
 * 不存在并发写；跨线程可见性由"同一个线程"保证。清空由 {@link #clearAll()} 在停服时兜底。
 */
public final class ShanhaiLuckAim {

    /** 右键预约的默认存活时间（tick）：60 秒。作物这条下一 tick 就会被消费；雷要等雷暴。 */
    public static final int DEFAULT_TTL_TICKS = 20 * 60;

    /** 作物"选点命中"之后交给生长判定的许可存活时间（tick）：一个 tickChunk 内必然被用掉。 */
    private static final int GROWTH_TTL_TICKS = 4;

    /** 维度 → (作物预约坐标 → 到期游戏时间)。 */
    private static final Map<ResourceKey<Level>, Map<BlockPos, Long>> ARMED_CROP = new HashMap<>();
    /** 维度 → (已选中、等生长判定的一格 → 到期游戏时间)。 */
    private static final Map<ResourceKey<Level>, Map<BlockPos, Long>> GROWTH = new HashMap<>();
    /** 维度 → (雷落点预约坐标 → 到期游戏时间)。 */
    private static final Map<ResourceKey<Level>, Map<BlockPos, Long>> ARMED_LIGHTNING = new HashMap<>();
    /** 维度 → (雷门已过、等"选基座"那一抽的坐标 → 到期)。 */
    private static final Map<ResourceKey<Level>, Map<BlockPos, Long>> LIGHTNING_BASE = new HashMap<>();

    /** 生长判定的快速空表判据（这个注入点每 tick 会被问上千次，先看计数再查表）。 */
    private static int growthPending;

    /** 当前正在 tick 的那个 chunk（由 {@code tickChunk} 的 HEAD/RETURN 注入维护）。 */
    private static final ThreadLocal<LevelChunk> CURRENT_CHUNK = new ThreadLocal<>();

    private ShanhaiLuckAim() {
    }

    // ================================================================ 注入点用的当前 chunk

    /** {@code ServerLevel#tickChunk} HEAD：记下"这一趟 tick 的是哪个 chunk"。 */
    public static void beginChunk(LevelChunk chunk) {
        CURRENT_CHUNK.set(chunk);
    }

    /** {@code ServerLevel#tickChunk} RETURN：清掉（异常路径由下一次 HEAD 覆盖，不需要 try/finally）。 */
    public static void endChunk() {
        CURRENT_CHUNK.remove();
    }

    private static LevelChunk currentChunk() {
        return CURRENT_CHUNK.get();
    }

    // ================================================================ 当前 section 的 y 基座

    /**
     * {@code tickChunk} 随机刻循环里"当前正在处理哪个 section 的 y 基座"。
     *
     * <h2>为什么需要它</h2>
     * {@code getBlockRandomPos(i, k1, j, 15)} 的 y 基座是局部变量
     * （源码 {@code ServerLevel.java:474} {@code int k1 = SectionPos.sectionToBlockCoord(j1);}）。
     * 想按序号抓局部变量太脆（{@code tickChunk} 里 int 一大把），而 Sponge Mixin 0.8.5 里
     * <b>没有</b>可用的 {@code @Local} 注解（2026-11-29 编译期验证过）。
     *
     * <h2>做法</h2>
     * 在 {@code tickChunk} 里对 {@code SectionPos.sectionToBlockCoord} 这个<b>静态调用</b>做
     * {@code @Redirect}：返回值原样返回（一个字节都不改），只是顺手把它的结果记进来。
     * 那个调用在 {@code tickChunk} 里<b>只有一处</b>（源码已核）⇒ 记下的就是当前 section 的基座。
     * 紧接着的 {@code @Inject(shift = BEFORE)} 一读就拿到正确的 {@code baseY}。
     *
     * <p>⚠️ 用 {@code ThreadLocal} 而不是实例字段：同一个 {@code ServerLevel} 可能被不同线程驱动
     * （主线程 tick / 区块线程），用字段会串。
     */
    private static final ThreadLocal<Integer> SECTION_BASE_Y = new ThreadLocal<>();

    /** 记录"当前正在处理哪个 section 的 y 基座"（{@code @Redirect} 里调，只写不读）。 */
    public static void noteSectionBaseY(int baseY) {
        SECTION_BASE_Y.set(baseY);
    }

    /** 当前 section 的 y 基座；没有记录时返回 {@code null}（调用方必须据此放弃本次改写）。 */
    public static Integer currentSectionBaseY() {
        return SECTION_BASE_Y.get();
    }

    // ================================================================ ① 作物

    /** 右键某一作物 ⇒ 预约"让它下一 tick 被随机刻选中并立即长一阶"。 */
    public static void armCrop(ServerLevel level, BlockPos pos) {
        arm(ARMED_CROP, level, pos, DEFAULT_TTL_TICKS);
    }

    /**
     * <b>随机刻选点 · A 路线（改 LCG 状态，不改返回值）。</b>
     *
     * <p>与 {@link #aimCropPick} 的区别：那个是"先让原版算一次、再把返回值换掉"，
     * 而 Radium 把那个调用点 {@code @Redirect} 走了（且它 {@code require=1}，抢赢它就崩），
     * 所以那条路在装了 Radium 的环境里注定被 skip。
     *
     * <p>本方法改成<b>在调用之前把 {@code Level.randValue} 摆成"下一次 {@code getBlockRandomPos}
     * 正好落在我想要的格"的值</b> —— 谁去算（原版或 Radium）都会算出同一格，返回值一个字节不用改。
     * 这也正是用户那条硬约束「只改随机数」的最纯形态。
     *
     * @param baseX 这一次调用的 x 基座（= {@code chunk.getPos().getMinBlockX()}），不是 chunk 坐标
     * @param baseY 这一次调用的 y 基座（= {@code SectionPos.sectionToBlockCoord(sectionY)}）
     * @param baseZ 同 baseX
     * @return 要写进 {@code randValue} 的值；<b>{@code null} = 这次不动</b>（无预约 / 目标不在这一格能覆盖的 16³ 内）
     */
    public static Integer cropPickRandValue(ServerLevel level, int baseX, int baseY, int baseZ) {
        final LevelChunk chunk = currentChunk();
        if (chunk == null) {
            return null;
        }
        final ResourceKey<Level> dim = level.dimension();
        final Map<BlockPos, Long> armed = ARMED_CROP.get(dim);
        if (armed == null || armed.isEmpty()) {
            return null;
        }
        final long now = level.getGameTime();
        final BlockPos picked = firstInChunk(armed, chunk, SectionPos.blockToSectionCoord(baseY), now);
        if (picked == null) {
            return null;
        }
        final Integer raw = ShanhaiLcgAim.solveFor(baseX, baseY, baseZ,
                picked.getX(), picked.getY(), picked.getZ());
        if (raw == null) {
            return null;      // 目标不在这一格能覆盖的 16³ 里 ⇒ 留给下一格，绝不硬摆一个会落偏的值
        }
        armed.remove(picked);
        // 选中之后紧跟其后就会走到 randomTick ⇒ 把这一格挪进"等生长"表
        final Map<BlockPos, Long> growth = GROWTH.computeIfAbsent(dim, k -> new HashMap<>());
        growth.put(picked, now + GROWTH_TTL_TICKS);
        growthPending = GROWTH.values().stream().mapToInt(Map::size).sum();
        return raw;
    }

    /**
     * 随机刻选点（{@code getBlockRandomPos}，{@code tickChunk} 里 ordinal=2 的那一处）的改写。
     *
     * <p><b>调用方必须先把这一抽原生消耗掉</b>（{@code original.call(...)}）再调本方法 ——
     * 这样 {@code Level.randValue} 那条专用 LCG 只前进一格、序列逐位不变，
     * 被换掉的只是"这一抽原本会选中哪一格"。
     *
     * @param original 原生返回值（世界坐标）
     * @return 命中预约 ⇒ 目标的<b>世界坐标</b>；否则原样返回 {@code original}
     */
    public static BlockPos aimCropPick(ServerLevel level, int sectionBaseY, BlockPos original) {
        final LevelChunk chunk = currentChunk();
        if (chunk == null) {
            return original;
        }
        final ResourceKey<Level> dim = level.dimension();
        final Map<BlockPos, Long> armed = ARMED_CROP.get(dim);
        if (armed == null || armed.isEmpty()) {
            return original;
        }
        final long now = level.getGameTime();
        final BlockPos picked = firstInChunk(armed, chunk, sectionBaseY >> 4, now);
        if (picked == null) {
            return original;
        }
        armed.remove(picked);
        // 交给生长判定的那一半：同一次 tickChunk 调用里紧跟其后就会走到 randomTick
        final Map<BlockPos, Long> growth = GROWTH.computeIfAbsent(dim, k -> new HashMap<>());
        growth.put(picked, now + GROWTH_TTL_TICKS);
        growthPending = GROWTH.values().stream().mapToInt(Map::size).sum();
        return picked;
    }

    /**
     * 生长判定（{@code BlockState#randomTick}）的改写入口。
     *
     * @param real 原生随机源（= {@code Level.random}）
     * @return 命中"已选中且等生长"的那一格 ⇒ 返回<b>改随机数的代理源</b>；否则原样返回 {@code real}
     */
    public static RandomSource growthRandom(ServerLevel level, BlockPos pos, RandomSource real) {
        if (growthPending <= 0) {
            return real;
        }
        final Map<BlockPos, Long> growth = GROWTH.get(level.dimension());
        if (growth == null || growth.isEmpty()) {
            return real;
        }
        final Long expire = growth.remove(pos);
        if (expire == null || expire < level.getGameTime()) {
            growthPending = GROWTH.values().stream().mapToInt(Map::size).sum();
            return real;
        }
        growthPending = GROWTH.values().stream().mapToInt(Map::size).sum();
        // 代理源：每一次抽取都【先调原生消耗】，只把返回值改成"判定通过"
        return new ShanhaiLuckRandom(real);
    }

    // ================================================================ ② 雷

    /** 右键任意位置 ⇒ 预约"雷暴天在这一格落雷"。 */
    public static void armLightning(ServerLevel level, BlockPos pos) {
        arm(ARMED_LIGHTNING, level, pos, DEFAULT_TTL_TICKS);
    }

    /**
     * 雷门（{@code random.nextInt(100000) == 0}，{@code tickChunk} 里 ordinal=0 的那一处）的改写判据。
     *
     * <p><b>调用方必须先把这一抽原生消耗掉</b>，再问本方法：命中返回 {@code true} 表示"这一次算命中了"。
     *
     * @return 本 chunk 里有未过期的雷预约 ⇒ {@code true}（同时把它挪到"等选基座"那张表）
     */
    public static boolean lightningGateHit(ServerLevel level) {
        final LevelChunk chunk = currentChunk();
        if (chunk == null) {
            return false;
        }
        final ResourceKey<Level> dim = level.dimension();
        final Map<BlockPos, Long> armed = ARMED_LIGHTNING.get(dim);
        if (armed == null || armed.isEmpty()) {
            return false;
        }
        final long now = level.getGameTime();
        final BlockPos picked = firstInChunk(armed, chunk, Integer.MIN_VALUE, now);
        if (picked == null) {
            return false;
        }
        armed.remove(picked);
        LIGHTNING_BASE.computeIfAbsent(dim, k -> new HashMap<>()).put(picked, now + GROWTH_TTL_TICKS);
        return true;
    }

    /**
     * <b>雷落点基座 · A 路线（改 LCG 状态，不改返回值）。</b>
     *
     * <p>{@code tickChunk} 里那一处是 {@code getBlockRandomPos(i, 0, j, 15)} ——
     * <b>y 基座是常量 0</b>，而落雷的 y 本来就不重要（原版紧接着
     * {@code findLightningTargetAround} 会从基座向上找高度图）⇒ 我们只要摆对 x/z 偏移即可，
     * 故这里把 dy 固定取 0，绝不需要知道任何局部变量。
     *
     * @param baseX {@code chunk.getPos().getMinBlockX()}
     * @param baseZ {@code chunk.getPos().getMinBlockZ()}
     * @return 要写进 {@code randValue} 的值；{@code null} = 这次不动
     */
    public static Integer lightningBaseRandValue(ServerLevel level, int baseX, int baseZ) {
        final LevelChunk chunk = currentChunk();
        if (chunk == null) {
            return null;
        }
        final Map<BlockPos, Long> base = LIGHTNING_BASE.get(level.dimension());
        if (base == null || base.isEmpty()) {
            return null;
        }
        final long now = level.getGameTime();
        final BlockPos picked = firstInChunk(base, chunk, Integer.MIN_VALUE, now);
        if (picked == null) {
            return null;
        }
        // y 基座取 0、dy 取 0 —— 落雷的 y 不影响结果（原版自己找地表）
        final Integer raw = ShanhaiLcgAim.solveFor(baseX, 0, baseZ,
                picked.getX(), 0, picked.getZ());
        if (raw == null) {
            return null;
        }
        base.remove(picked);
        return raw;
    }

    /**
     * 雷落点基座（{@code getBlockRandomPos(.., 0, .., 15)}，{@code tickChunk} 里 ordinal=0 的那一处）的改写。
     *
     * <p><b>调用方必须先把这一抽原生消耗掉</b>再调本方法。
     *
     * @return 命中 ⇒ 预约的世界坐标（基座）；否则原样返回 {@code original}
     */
    public static BlockPos aimLightningBase(ServerLevel level, BlockPos original) {
        final LevelChunk chunk = currentChunk();
        if (chunk == null) {
            return original;
        }
        final Map<BlockPos, Long> base = LIGHTNING_BASE.get(level.dimension());
        if (base == null || base.isEmpty()) {
            return original;
        }
        final long now = level.getGameTime();
        final BlockPos picked = firstInChunk(base, chunk, Integer.MIN_VALUE, now);
        if (picked == null) {
            return original;
        }
        base.remove(picked);
        return picked;
    }

    // ================================================================ 内部

    private static void arm(Map<ResourceKey<Level>, Map<BlockPos, Long>> table,
                            ServerLevel level, BlockPos pos, int ttlTicks) {
        if (level == null || pos == null) {
            return;
        }
        final long expire = level.getGameTime() + Math.max(1, ttlTicks);
        table.computeIfAbsent(level.dimension(), k -> new HashMap<>()).put(pos.immutable(), expire);
    }

    /**
     * 在 {@code map} 里找<b>第一个</b>满足"同 chunk + 未过期（+ 可选同 section）"的坐标。
     *
     * @param sectionIndex {@code Integer.MIN_VALUE} = 不校验 section（雷那条不需要）
     */
    private static BlockPos firstInChunk(Map<BlockPos, Long> map, LevelChunk chunk,
                                         int sectionIndex, long now) {
        // ChunkPos.x/z 本身就是"区块坐标"（不是方块坐标）⇒ 不要再 <<4
        final int cx = chunk.getPos().x;
        final int cz = chunk.getPos().z;
        BlockPos found = null;
        final Iterator<Map.Entry<BlockPos, Long>> it = map.entrySet().iterator();
        while (it.hasNext()) {
            final Map.Entry<BlockPos, Long> entry = it.next();
            if (entry.getValue() < now) {
                it.remove();        // 过期 ⇒ 当场清掉（顺手做清理，不另开扫描）
                continue;
            }
            final BlockPos pos = entry.getKey();
            if (SectionPos.blockToSectionCoord(pos.getX()) != cx
                    || SectionPos.blockToSectionCoord(pos.getZ()) != cz) {
                continue;
            }
            if (sectionIndex != Integer.MIN_VALUE && SectionPos.blockToSectionCoord(pos.getY()) != sectionIndex) {
                continue;
            }
            found = pos;
            break;
        }
        return found;
    }

    /** 现在有多少条预约（日志/判据用）。 */
    public static String describePending() {
        return "crop=" + size(ARMED_CROP) + " growth=" + size(GROWTH)
                + " lightning=" + size(ARMED_LIGHTNING) + " lightningBase=" + size(LIGHTNING_BASE);
    }

    private static int size(Map<ResourceKey<Level>, Map<BlockPos, Long>> table) {
        int n = 0;
        for (Map<BlockPos, Long> m : table.values()) {
            n += m.size();
        }
        return n;
    }

    /** 停服/换世界时清空（{@code ServerStoppedEvent} 调用；漏掉也只是内存里几条过期预约）。 */
    public static void clearAll() {
        ARMED_CROP.clear();
        GROWTH.clear();
        ARMED_LIGHTNING.clear();
        LIGHTNING_BASE.clear();
        growthPending = 0;
        CURRENT_CHUNK.remove();
    }
}
