package com.shanhai.common.luck;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * <b>功能四（耐久）</b>的"当前是谁在掉耐久"上下文。
 *
 * <h2>为什么需要它</h2>
 * 随机判定点是 {@code DigDurabilityEnchantment#shouldIgnoreDurabilityDrop(ItemStack, int, RandomSource)}
 * —— <b>静态方法、没有实体参数</b>。但"放入背包就生效"这条语义必须要玩家。
 * 取证结论：上游那一层就带着持有者 ——
 * {@code ItemStack#hurtAndBreak(int, T entity, Consumer)} 的第 2 参就是持有者，
 * 它紧接着调 {@code hurt(amount, entity.getRandom(), entity instanceof ServerPlayer ? (ServerPlayer) entity : null)}。
 * ⇒ 在 {@code hurtAndBreak} 的 HEAD/RETURN 建一个线程内上下文，{@code hurt} 里那一次判定就能问到玩家。
 *
 * <h2>为什么是 ThreadLocal 而不是字段</h2>
 * {@code hurtAndBreak} 与 {@code hurt} 都在服务端主线程上跑，但它们**不共享实例**
 * （ItemStack 每次都是从背包里取的另一个对象），而 {@code hurtAndBreak} 是泛型静态式调用链上的方法
 * ⇒ 唯一能跨这两层传一个"当前玩家"的地方就是线程内上下文。同时它天然不会串到别的玩家。
 *
 * <h2>深度计数</h2>
 * {@code hurtAndBreak} 可能被重入（例如 {@code onBroken} 回调里又扣另一件物品的耐久），
 * 所以用 {@link #DEPTH} 而不是"进就 set、出就 remove"：只有最外层退出时才真正清空。
 */
public final class ShanhaiLuckDurability {

    /** 当前线程正在为哪个玩家扣耐久（{@code null} = 不是玩家 / 不在扣耐久路径上）。 */
    private static final ThreadLocal<Player> CURRENT = new ThreadLocal<>();

    /** 重入深度。 */
    private static final ThreadLocal<Integer> DEPTH = new ThreadLocal<>();

    private ShanhaiLuckDurability() {
    }

    /** {@code ItemStack#hurtAndBreak} HEAD：记下持有者（不是玩家也压深度，保证配对）。 */
    public static void enter(LivingEntity entity) {
        final Integer depth = DEPTH.get();
        DEPTH.set(depth == null ? 1 : depth + 1);
        if (entity instanceof ServerPlayer serverPlayer) {
            CURRENT.set(serverPlayer);
        }
    }

    /** {@code ItemStack#hurtAndBreak} RETURN：最外层退出时清空。 */
    public static void exit() {
        final Integer depth = DEPTH.get();
        final int next = depth == null ? 0 : depth - 1;
        if (next <= 0) {
            DEPTH.remove();
            CURRENT.remove();
        } else {
            DEPTH.set(next);
        }
    }

    /** 当前这一抽该不该"判它不掉耐久"（= 玩家有采样器且模式是 §③）。 */
    public static boolean active() {
        final Player player = CURRENT.get();
        return player != null && ShanhaiLuckState.modeActive(player, ShanhaiLuckMode.DURABILITY);
    }

    /** 当前上下文里的玩家（诊断用；{@code null} 表示不在玩家路径上）。 */
    public static Player currentPlayer() {
        return CURRENT.get();
    }
}
