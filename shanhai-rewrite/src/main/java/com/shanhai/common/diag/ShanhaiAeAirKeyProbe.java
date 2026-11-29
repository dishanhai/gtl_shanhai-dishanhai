package com.shanhai.common.diag;

import appeng.api.stacks.AEItemKey;
import net.minecraft.world.item.Items;

import com.shanhai.ShanhaiMod;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 山海重构 · <b>「AE2 的 {@code minecraft:air} 只读栈被毁」探针</b>。
 *
 * <h2>它要回答的唯一问题：这条 ERROR 是谁造的</h2>
 * AE2 的 {@code AEItemKey.getReadOnlyStack()} 每被调一次就检查一次自己缓存的 ItemStack
 * 是不是 {@code isEmpty()}；为空就打
 * {@code Something destroyed the read-only itemstack of <key 的 id>}。
 * 把 AE2 那份字节码读通之后（{@code javap -c appeng.api.stacks.AEItemKey}，
 * 实例 {@code appliedenergistics2-forge-15.4.10}）能确定两件事：
 * <ol>
 *   <li>{@code of(ItemStack)} <b>有</b>空栈保护（空栈返回 {@code null}）；</li>
 *   <li>{@code of(ItemLike)} / {@code of(ItemLike, CompoundTag)} <b>没有</b>空栈保护
 *       （直接 {@code new AEItemKey(itemLike.asItem(), …)}）⇒ <b>传 {@code Items.AIR} 或
 *       {@code ItemStack.EMPTY} 就会造出一把 "air key"</b>，而 air key 的只读栈永远是空的
 *       ⇒ 之后每一次 {@code getReadOnlyStack()} 都会刷一行 ERROR。</li>
 * </ol>
 * 所以本探针在<b>造 key 的那两个静态工厂</b>与<b>被读的那一点</b>各打一个位掩码式一次性栈，
 * 其余只做原子计数（每 30 秒一行汇总）。<b>不猜"大概率是我们"—— 让运行期栈自己说。</b>
 *
 * <h2>🔴 纪律</h2>
 * <ul>
 *   <li>热路径只做 {@code key.getItem() != Items.AIR} 这一次字段比较 + 一次 {@code AtomicLong} 自增；</li>
 *   <li>栈只打<b>一次</b>（{@link ShanhaiPerfWindow#once(String)}，位掩码语义），
 *       <b>绝不</b>用"和上次不同才打"（历史事故 90,840 行）；</li>
 *   <li>只读：不 new key、不改 key、不动 AE2 任何字段。</li>
 * </ul>
 */
public final class ShanhaiAeAirKeyProbe {

    private static final AtomicBoolean STARTED = new AtomicBoolean(false);

    private static final AtomicLong creates = new AtomicLong();
    private static final AtomicLong reads = new AtomicLong();
    private static final AtomicLong createsTotal = new AtomicLong();
    private static final AtomicLong readsTotal = new AtomicLong();

    private static volatile String firstCreateSite = "(none)";
    private static volatile String firstReadSite = "(none)";

    private ShanhaiAeAirKeyProbe() {}

    /** 由 mixin 在 {@code AEItemKey.of(ItemLike…)} 的 RETURN 调（{@code site} 区分是哪个重载）。 */
    public static void onCreated(AEItemKey key, String site) {
        try {
            if (key == null || key.getItem() != Items.AIR) {
                return;
            }
            creates.incrementAndGet();
            createsTotal.incrementAndGet();
            ensureStarted();
            if (ShanhaiPerfWindow.once("ae_air_key_created")) {
                firstCreateSite = frames();
                ShanhaiMod.LOGGER.warn("{} ae_air_key_created site={} id={} ⇒ 有人造了一把 air key"
                                + "（AEItemKey.of(ItemLike) 没有空栈保护）；本次运行只打这一条栈。调用链 = {}",
                        ShanhaiPerfWindow.PREFIX, site, key.getId(), firstCreateSite);
            }
        } catch (Throwable ignored) {
        }
    }

    /** 由 mixin 在 {@code AEItemKey#getReadOnlyStack} 的 HEAD 调。 */
    public static void onReadOnlyStack(AEItemKey key) {
        try {
            if (key == null || key.getItem() != Items.AIR) {
                return;
            }
            reads.incrementAndGet();
            readsTotal.incrementAndGet();
            ensureStarted();
            if (ShanhaiPerfWindow.once("ae_air_key_read")) {
                firstReadSite = frames();
                ShanhaiMod.LOGGER.warn("{} ae_air_key_read id={} ⇒ 有代码正在读这把 air key 的只读栈（AE2 每次都会刷 ERROR）；"
                                + "本次运行只打这一条栈。调用链 = {}", ShanhaiPerfWindow.PREFIX, key.getId(), firstReadSite);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void ensureStarted() {
        if (!STARTED.compareAndSet(false, true)) {
            return;
        }
        try {
            ShanhaiPerfWindow.ensureTimer("ae_air_key");
            ShanhaiLogIoProbe.start("ae_air_key");
            ShanhaiPerfWindow.ticker(ShanhaiAeAirKeyProbe::flushWindow);
            ShanhaiMod.LOGGER.info("{} ae_air_key_probe_online target=appeng.api.stacks.AEItemKey#getReadOnlyStack/of(ItemLike)"
                    + " （只读：air key 的造/读各打一次栈，其余按 30s 窗计数）", ShanhaiPerfWindow.PREFIX);
        } catch (Throwable t) {
            ShanhaiMod.LOGGER.warn("{} ae_air_key_probe_start_failed err={}", ShanhaiPerfWindow.PREFIX, t.toString());
        }
    }

    private static void flushWindow() {
        final long r = reads.getAndSet(0L);
        final long c = creates.getAndSet(0L);
        if (r <= 0L && c <= 0L) {
            return;
        }
        ShanhaiMod.LOGGER.info("{} ae_air_key win={}s reads={} creates={} total_reads={} total_creates={} "
                        + "first_read_site={} first_create_site={}",
                ShanhaiPerfWindow.PREFIX, ShanhaiPerfWindow.WINDOW_MS / 1000L, r, c, readsTotal.get(), createsTotal.get(),
                firstReadSite, firstCreateSite);
    }

    /** 调用链（跳过本探针自己的栈帧，最多 10 帧）。 */
    private static String frames() {
        final StackTraceElement[] st = new Throwable().getStackTrace();
        final StringBuilder sb = new StringBuilder(384);
        int n = 0;
        for (StackTraceElement e : st) {
            final String cls = e.getClassName();
            if (cls.startsWith("com.shanhai.common.diag.ShanhaiAeAirKeyProbe")
                    || cls.startsWith("com.shanhai.mixin.probe.ShanhaiAeAirKeyProbeMixin")
                    || cls.startsWith("java.lang.Thread")) {
                continue;
            }
            if (n > 0) {
                sb.append(" | ");
            }
            sb.append(cls).append('#').append(e.getMethodName()).append(':').append(e.getLineNumber());
            if (++n >= 10) {
                break;
            }
        }
        return sb.length() == 0 ? "(empty)" : sb.toString();
    }

    /** 累计读次数（自证用）。 */
    public static long totalReads() {
        return readsTotal.get();
    }

    /** 累计造 air key 次数（自证用）。 */
    public static long totalCreates() {
        return createsTotal.get();
    }
}
