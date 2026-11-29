package com.shanhai.common.luck;

import com.gregtechceu.gtceu.api.capability.recipe.IRecipeCapabilityHolder;
import com.shanhai.common.heat.ShanhaiHeatGate;
import com.shanhai.common.machine.PrimordialOmegaEngineMachine;
import com.shanhai.item.ShanhaiItems;
import com.shanhai.machine.module.PrimordialModuleMachine;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 概率场采样器的<b>玩家/机器状态</b>：模式、背包里有没有采样器、附魔台会话是否已"武装"。
 *
 * <h2>一、模式存在哪（用户规格 + 本工程既有口径）</h2>
 * {@code player.getPersistentData()} 里，键 {@link #TAG_MODE}（带 {@code shanhai:} 前缀）。
 * 这与 {@code ShanhaiDropletSettings}（水滴的 1/2/3 模式）逐字同形：
 * <ul>
 *   <li>跟着玩家存档走 ⇒ 读档不丢；</li>
 *   <li>缺键 = 回落 {@link ShanhaiLuckMode#DEFAULT}（坏存档不会让采样器进入不存在的模式）；</li>
 *   <li>读的时候<b>不写回</b>（没那个键 ≠ 需要立刻落盘）。</li>
 * </ul>
 *
 * <h2>二、"身上有采样器 且 模式匹配 才生效"（用户原话）</h2>
 * {@link #modeActive(Player, int)} 就是这条判据的唯一实现：
 * <b>背包里任一格有 {@code shanhai:probability_field_sampler} 且当前模式 == 参数</b>。
 * §④ 耐久那条是"放入背包就生效"，另外两条是"右键那一下才产生作用"——两条路都先过这个判据。
 *
 * <h2>三、机器侧（功能一）：只读"额外挂载槽"</h2>
 * {@link #hasSampler(IRecipeCapabilityHolder)} 判的是<b>那台机器自己的 3 个额外挂载槽</b>
 * （主机 {@code PrimordialOmegaEngineMachine#getExtraMountStacks()}、模块 {@code PrimordialModuleMachine#getExtraMountStack(int)}）。
 * 门槛 = <b>格子里的数量 ≥ 1</b>（与超净间维护仓同口径，<b>不是</b> 64 —— 64 只对热力那两条成立，
 * 见 {@code ShanhaiHeatGate}）。作用范围天然局限在"这台机器自己的配方"，
 * 因为判据的入参就是"正在跑这条配方的那台机器"。
 */
public final class ShanhaiLuckState {

    /** 玩家 persistentData 里的模式键（带 {@code shanhai:} 前缀，与工程其它键一致）。 */
    public static final String TAG_MODE = "shanhai:luck_mode";

    /** 附魔台会话武装标记（shift 右键附魔台时置 1；成功附魔或关掉界面后清）。 */
    public static final String TAG_ENCHANT_ARMED = "shanhai:luck_enchant_armed";

    /** 武装的附魔台世界坐标（{@link BlockPos#asLong()}）；与 {@link #TAG_ENCHANT_ARMED} 配套。 */
    public static final String TAG_ENCHANT_POS = "shanhai:luck_enchant_pos";

    /** 背包扫描缓存的有效 tick 数（20 tick = 1 秒；比每格都扫一遍便宜，又不会"刚放进去不生效"）。 */
    private static final long HAS_SAMPLER_CACHE_TICKS = 20L;

    /** 玩家 UUID → {游戏时间, 有没有采样器}。 */
    private static final Map<UUID, long[]> HAS_SAMPLER_CACHE = new ConcurrentHashMap<>();
    private static final Map<UUID, Boolean> HAS_SAMPLER_VALUE = new ConcurrentHashMap<>();

    private ShanhaiLuckState() {
    }

    // ================================================================ 模式

    /** 当前模式（缺键 ⇒ {@link ShanhaiLuckMode#DEFAULT}；越界也回落）。 */
    public static int mode(Player player) {
        if (player == null) {
            return ShanhaiLuckMode.DEFAULT;
        }
        final CompoundTag tag = player.getPersistentData();
        if (tag == null || !tag.contains(TAG_MODE)) {
            return ShanhaiLuckMode.DEFAULT;
        }
        return ShanhaiLuckMode.clamp(tag.getInt(TAG_MODE));
    }

    /** 写模式（越界值会被夹到合法区间；写进 persistentData ⇒ 玩家存档带着它走）。 */
    public static void setMode(Player player, int mode) {
        if (player == null) {
            return;
        }
        final CompoundTag tag = player.getPersistentData();
        if (tag != null) {
            tag.putInt(TAG_MODE, ShanhaiLuckMode.clamp(mode));
        }
    }

    /** 切换模式：{@code +1} 循环（1 → 2 → 3 → 1）。 */
    public static int cycle(Player player) {
        final int next = mode(player) >= ShanhaiLuckMode.MAX ? ShanhaiLuckMode.MIN : mode(player) + 1;
        setMode(player, next);
        return next;
    }

    // ================================================================ 采样器在哪

    /** 这一件是不是概率场采样器。 */
    public static boolean isSampler(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.is(ShanhaiItems.PROBABILITY_FIELD_SAMPLER.get());
    }

    /**
     * 玩家背包里有没有采样器（含副手/护甲槽、含当前手持；创造模式同）。
     *
     * <p>带 {@value #HAS_SAMPLER_CACHE_TICKS} tick 缓存：这个判据在 §④ 耐久那条上会被每次扣耐久问到，
     * 41 格全扫一遍不算贵但要避免每 tick 上万次；缓存键是玩家 UUID、有效期用世界游戏时间。
     */
    public static boolean hasSampler(Player player) {
        if (player == null) {
            return false;
        }
        final UUID id = player.getUUID();
        final long now = player.level() == null ? 0L : player.level().getGameTime();
        final long[] stamp = HAS_SAMPLER_CACHE.get(id);
        if (stamp != null && now >= stamp[0] && now - stamp[0] < HAS_SAMPLER_CACHE_TICKS) {
            return Boolean.TRUE.equals(HAS_SAMPLER_VALUE.get(id));
        }
        boolean found = false;
        final var inv = player.getInventory();
        if (inv != null) {
            for (int i = 0; i < inv.getContainerSize(); i++) {
                if (isSampler(inv.getItem(i))) {
                    found = true;
                    break;
                }
            }
        }
        HAS_SAMPLER_CACHE.put(id, new long[]{now});
        HAS_SAMPLER_VALUE.put(id, found);
        return found;
    }

    /** 用户口径：「身上有采样器 且 模式匹配 才生效」。 */
    public static boolean modeActive(Player player, int mode) {
        return player != null && mode(player) == mode && hasSampler(player);
    }

    /** 丢掉缓存（换维度/重进世界时调用；不做也不会出错，只是可能多信一次旧值）。 */
    public static void invalidate(Player player) {
        if (player != null) {
            HAS_SAMPLER_CACHE.remove(player.getUUID());
            HAS_SAMPLER_VALUE.remove(player.getUUID());
        }
    }

    // ================================================================ 机器侧（功能一）

    /**
     * 这台机器自己的额外挂载槽里有没有采样器（门槛 = 数量 ≥ 1，用户拍板）。
     *
     * <p>只认本工程的"原始终焉引擎/归墟视界枢核"与"模块"这两族 —— 它们才有额外挂载槽；
     * 别的机器（哪怕实现了 {@code IRecipeCapabilityHolder}）恒 {@code false}。
     */
    public static boolean hasSampler(IRecipeCapabilityHolder holder) {
        try {
            if (holder instanceof PrimordialOmegaEngineMachine host) {
                for (ItemStack stack : host.getExtraMountStacks()) {
                    if (isSampler(stack)) {
                        return true;
                    }
                }
                return false;
            }
            if (holder instanceof PrimordialModuleMachine module) {
                // ⚠️ 模块的 getExtraMountStack 没有 null 兜底（`extraMountSlots` 在 super(holder) 之后才赋值，
                //    见 PrimordialModuleMachine:1293）⇒ 整段包在 try 里：构造期被问到就当作"没有采样器"，
                //    绝不许把配方逻辑打崩（这条判据只在运行期被问，理论上走不到，但便宜保险）。
                for (int i = 0; i < ShanhaiHeatGate.SLOT_COUNT; i++) {
                    if (isSampler(module.getExtraMountStack(i))) {
                        return true;
                    }
                }
                return false;
            }
        } catch (Throwable ignored) {
            return false;
        }
        return false;
    }

    // ================================================================ 附魔台会话

    /** 记下"这个玩家的下一次附魔台会话走概率场"（shift 右键附魔台那一刻调用）。 */
    public static void armEnchantTable(Player player, BlockPos pos) {
        if (player == null) {
            return;
        }
        final CompoundTag tag = player.getPersistentData();
        if (tag == null) {
            return;
        }
        tag.putBoolean(TAG_ENCHANT_ARMED, true);
        tag.putLong(TAG_ENCHANT_POS, pos == null ? Long.MIN_VALUE : pos.asLong());
    }

    /** 这个附魔台会话有没有被武装过（位置必须吻合；没记位置 ⇒ 不认）。 */
    public static boolean isEnchantArmed(Player player, BlockPos pos) {
        if (player == null || pos == null) {
            return false;
        }
        final CompoundTag tag = player.getPersistentData();
        if (tag == null || !tag.getBoolean(TAG_ENCHANT_ARMED) || !tag.contains(TAG_ENCHANT_POS)) {
            return false;
        }
        return tag.getLong(TAG_ENCHANT_POS) == pos.asLong();
    }

    /** 清除武装（附魔成功 / 关掉界面 / 换了另一台附魔台时调用）。 */
    public static void disarmEnchantTable(Player player) {
        if (player == null) {
            return;
        }
        final CompoundTag tag = player.getPersistentData();
        if (tag != null) {
            tag.remove(TAG_ENCHANT_ARMED);
            tag.remove(TAG_ENCHANT_POS);
        }
    }

    /** 日志用一句话（服务端审计行）。 */
    public static String describe(Player player) {
        if (player == null) {
            return "<null>";
        }
        return "mode=" + mode(player) + "(" + ShanhaiLuckMode.shortName(mode(player)) + ")"
                + " sampler=" + hasSampler(player);
    }

    /** 一条口令式的"玩家名 + 状态"行（{@link ServerPlayer} 专属，日志用）。 */
    public static String describe(ServerPlayer player) {
        return player == null ? "<null>" : player.getName().getString() + " " + describe((Player) player);
    }
}
