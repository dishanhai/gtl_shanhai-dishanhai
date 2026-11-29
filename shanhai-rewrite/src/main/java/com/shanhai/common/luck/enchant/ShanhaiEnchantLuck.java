package com.shanhai.common.luck.enchant;

import com.shanhai.ShanhaiMod;
import com.shanhai.mixin.luck.ShanhaiEnchantMenuAccessor;
import com.shanhai.mixin.luck.ShanhaiPlayerEnchantSeedAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EnchantmentTableBlock;

import java.util.ArrayList;
import java.util.List;

/**
 * <b>附魔台那条（最重的一条）</b>：改的是<b>玩家的 {@code enchantmentSeed} 这一颗种子</b>。
 *
 * <h2>一、为什么"改种子"就是"只改随机数"</h2>
 * 取证结论（{@code temp/prob-toy/取证报告.md} §2.1）：三行报价用 {@code seed}（{@code EnchantmentMenu:97}）、
 * 每行列表用 {@code seed + 行号}（{@code :196-197}）⇒ <b>三报价与最终附魔是同一颗种子的两个投影</b>。
 * 所以我们要做的全部事情是：<b>在候选种子里搜出一颗能让第 r 行出目标的，把它写回玩家</b>。
 * 之后报价、列表、徽记、最终 {@code enchant(...)}、扣经验、重掷种子<b>全部由原版自己算</b>。
 * 我们的代码里没有 {@code enchant(...)}、没有 {@code addEnchantment}、没有改 NBT。
 *
 * <h2>二、完整流程</h2>
 * <pre>
 *   ① 判"这台台子出不出得来"（一个字节都不改）：
 *        硬失败 —— !isDiscoverable / isTreasureOnly（经验修补）/ !canApplyAtEnchantingTable / 等级越界
 *        等级窗口 —— hi = round((maxCost + 1 + 2·(i/4)) × 1.15) 与 E.getMinCost(L) 比
 *        （maxCost = max(8 + (P&gt;&gt;1) + P, 2P)，P = min(书架数, 15)，i = 物品的附魔等级值）
 *   ② 搜种子：对候选 s 复刻 {@code slotsChanged} 的三次报价 + 每一行的 {@code getEnchantmentList}
 *   ③ 写回：{@code player.enchantmentSeed = s} + {@code menu.enchantmentSeed.set(s)} + {@code menu.slotsChanged(slots)}
 *        （与 vanilla {@code :181-182} 完全同一顺序）
 *   ④ 复核：拿<b>真实</b> {@code costs[row]} 再算一次列表，必须真的含目标；不含就回滚并如实报"没生效"
 * </pre>
 *
 * <h2>三、失败一定说出来（用户点名）</h2>
 * 「若该附魔台无法附魔出目标等级，就不修改，告知玩家原因（例如不能用 1 级附魔台附魔出锋利 5，
 * 也不能用附魔台附魔出经验修补）」⇒ 每一种失败都有一条自己的原因码，见 {@link #reasonText(int)}，
 * 并且<b>同时</b>发一条聊天栏消息（面板只有小整数通道，装不下字符串）。
 */
public final class ShanhaiEnchantLuck {

    /** 这次会话没武装（面板不画）。 */
    public static final int STATUS_UNARMED = 0;
    /** 已武装、等玩家选目标。 */
    public static final int STATUS_READY = 1;
    /** 应用成功（{@link ShanhaiEnchantLuckMenu#shanhai$row()} 就是"点第几行"）。 */
    public static final int STATUS_OK = 2;
    /** 失败：{@code 1000 + 原因码}。 */
    public static final int FAIL_BASE = 1000;

    public static final int FAIL_NO_ITEM = 1;
    public static final int FAIL_NOT_ENCHANTABLE = 2;
    public static final int FAIL_TREASURE = 3;
    public static final int FAIL_NOT_DISCOVERABLE = 4;
    public static final int FAIL_NOT_APPLICABLE = 5;
    public static final int FAIL_TABLE_TOO_WEAK = 6;
    public static final int FAIL_NOT_FOUND = 7;
    public static final int FAIL_NOT_ENOUGH = 8;
    public static final int FAIL_VERIFY = 9;
    public static final int FAIL_BAD_INDEX = 10;
    public static final int FAIL_NOT_ARMED = 11;
    public static final int FAIL_LEVEL_RANGE = 12;

    /** 搜种子预算（每次点"应用"最多试这么多种子；超了如实报"没搜到，再点一次"）。 */
    public static final int MAX_SEEDS = 3000;

    /** 搜种子的<b>时间</b>预算（纳秒）：到点就停，绝不把服务端卡住好几 tick。 */
    public static final long SEARCH_BUDGET_NANOS = 35_000_000L;

    /** 面板一次最多能列出多少条附魔（受按钮 id 的 byte 通道限制：4..59 留给下标）。 */
    public static final int MAX_ENTRIES = 56;

    private ShanhaiEnchantLuck() {
    }

    // ================================================================ 可附魔列表（两侧共用同一份）

    /** 一条候选：一个附魔 + 它的最高等级。 */
    public record Entry(Enchantment enchantment, int maxLevel) {
    }

    /**
     * 这件物品在附魔台上"名义上可能出现"的附魔列表（按注册表顺序，两侧逐条一致 ⇒ 下标可用于跨端通信）。
     *
     * <p>过滤条件与 vanilla {@code EnchantmentHelper.getAvailableEnchantmentResults} 的<b>可用性</b>那一半完全相同：
     * {@code (!isTreasureOnly()) && isDiscoverable() && (canApplyAtEnchantingTable(stack) || (book && isAllowedOnBooks()))}。
     * （等级窗口是"花多少级能出"，由 {@link #tableCanReach} 另外判 —— 列表要列全，玩家才知道有什么可选。）
     */
    public static List<Entry> available(ItemStack stack) {
        final List<Entry> out = new ArrayList<>();
        if (stack == null || stack.isEmpty()) {
            return out;
        }
        final boolean book = stack.is(Items.BOOK);
        for (Enchantment enchantment : BuiltInRegistries.ENCHANTMENT) {
            if (enchantment == null || enchantment.isTreasureOnly() || !enchantment.isDiscoverable()) {
                continue;
            }
            if (!enchantment.canApplyAtEnchantingTable(stack) && !(book && enchantment.isAllowedOnBooks())) {
                continue;
            }
            final int maxLevel = Math.max(1, enchantment.getMaxLevel());
            out.add(new Entry(enchantment, maxLevel));
            if (out.size() >= MAX_ENTRIES) {
                break;
            }
        }
        return out;
    }

    // ================================================================ 书架等级

    /**
     * 书架等级（逐字复刻 vanilla {@code EnchantmentMenu#slotsChanged} 里那一段 {@code float j} 的累加）。
     *
     * @return 书架加成之和的 {@code (int)} 截断（vanilla 传进 {@code getEnchantmentCost} 的正是它）
     */
    public static int computePower(Level level, BlockPos pos) {
        if (level == null || pos == null) {
            return 0;
        }
        float power = 0.0F;
        for (BlockPos offset : EnchantmentTableBlock.BOOKSHELF_OFFSETS) {
            if (EnchantmentTableBlock.isValidBookShelf(level, pos, offset)) {
                final BlockPos at = pos.offset(offset);
                power += level.getBlockState(at).getEnchantPowerBonus(level, at);
            }
        }
        return (int) power;
    }

    // ================================================================ "这台台子出不出得来"

    /**
     * 这个等级在<b>这台</b>附魔台上有没有可能出（用户点名要的那条判据）。
     *
     * <p>推导（取证报告 §2.1 ④ 的公式）：
     * <pre>
     *   P        = min(书架数, 15)                       （vanilla getEnchantmentCost 里 p_220290_ 被夹到 15）
     *   maxCost  = max(8 + (P &gt;&gt; 1) + P, 2P)
     *   报价 cost 落在 [maxCost 的三档之一]；而 selectEnchantment 会再叠
     *     cost += 1 + nextInt(i/4+1) + nextInt(i/4+1)      （最多 +1+2·(i/4)）
     *     cost 再乘 (1 + f)，f ∈ [-0.15, +0.15]
     *   ⇒ 这一行的等级上限 hi = round((maxCost + 1 + 2·(i/4)) × 1.15)
     *   ⇒ 若 hi &lt; E.getMinCost(L)，这个等级<b>这台台子永远出不了</b>
     * </pre>
     * 例（用户点名的那两个例子）：1 级台 {@code P=0 → maxCost=8 → hi≈17}，锋利 5 要 45 ⇒ 出不了；
     * 而经验修补是 {@code isTreasureOnly()} ⇒ 在更早的硬条件就被排除（连搜都不用搜）。
     */
    public static boolean tableCanReach(int power, ItemStack stack, Enchantment enchantment, int level) {
        if (enchantment == null || stack == null || stack.isEmpty()) {
            return false;
        }
        if (level < enchantment.getMinLevel() || level > enchantment.getMaxLevel()) {
            return false;
        }
        final int p = Math.min(15, Math.max(0, power));
        final int maxCost = Math.max(8 + (p >> 1) + p, 2 * p);
        final int itemEnchant = stack.getEnchantmentValue();
        if (itemEnchant <= 0) {
            return false;
        }
        final long hi = Math.round(((double) maxCost + 1.0D + 2.0D * (itemEnchant / 4)) * 1.15D);
        return hi >= enchantment.getMinCost(level);
    }

    // ================================================================ 应用

    /** 应用结果：状态码 + "点第几行"（-1 = 没定）。 */
    public record Result(int status, int row) {
    }

    /**
     * 把玩家的 {@code enchantmentSeed} 换成一颗"第 r 行能出 (目标附魔, 目标等级)"的种子。
     *
     * <p><b>只在服务端调用</b>（{@code clickMenuButton} 里）。
     *
     * @return 状态码 + 行号；失败时行号为 -1 且<b>种子一个字节都没改</b>（回滚过）
     */
    public static Result apply(ServerPlayer player, EnchantmentMenu menu, int index, int level) {
        if (player == null || menu == null) {
            return new Result(FAIL_BASE + FAIL_NO_ITEM, -1);
        }
        final Container slots = ((ShanhaiEnchantMenuAccessor) (Object) menu).shanhai$enchantSlots();
        final ItemStack stack = slots.getItem(0);
        if (stack.isEmpty()) {
            return fail(FAIL_NO_ITEM);
        }
        if (!stack.isEnchantable() && !stack.is(Items.BOOK)) {
            return fail(FAIL_NOT_ENCHANTABLE);
        }
        final List<Entry> entries = available(stack);
        if (index < 0 || index >= entries.size()) {
            return fail(FAIL_BAD_INDEX);
        }
        final Entry entry = entries.get(index);
        final Enchantment target = entry.enchantment();
        final int want = Math.max(1, Math.min(level, Math.min(entry.maxLevel(), target.getMaxLevel())));
        // ── 一条一条的"这台台子做不到"判据（用户点名的两个例子都在这里被挡住） ──
        if (target.isTreasureOnly()) {
            return fail(FAIL_TREASURE);
        }
        if (!target.isDiscoverable()) {
            return fail(FAIL_NOT_DISCOVERABLE);
        }
        final boolean book = stack.is(Items.BOOK);
        if (!target.canApplyAtEnchantingTable(stack) && !(book && target.isAllowedOnBooks())) {
            return fail(FAIL_NOT_APPLICABLE);
        }
        if (want < target.getMinLevel() || want > target.getMaxLevel()) {
            return fail(FAIL_LEVEL_RANGE);
        }

        // ── 书架等级（真值取自世界；取不到就按 0 算，并在后面用真 cost 复核兜住） ──
        final ContainerLevelAccess access = ((ShanhaiEnchantMenuAccessor) (Object) menu).shanhai$access();
        final int[] powerBox = {0};
        final Level[] levelBox = {null};
        final BlockPos[] posBox = {null};
        try {
            access.execute((lvl0, pos) -> {
                levelBox[0] = lvl0;
                posBox[0] = pos;
                powerBox[0] = computePower(lvl0, pos);
            });
        } catch (Throwable ignored) {
            // 取不到就按 0 处理；下面用真 cost 复核
        }
        final int power = powerBox[0];
        if (!tableCanReach(power, stack, target, want)) {
            return fail(FAIL_TABLE_TOO_WEAK);
        }

        // ── 搜种子：只接受"现在点得动"的行（青金石够、经验等级够；创造模式免） ──
        final ItemStack lapis = slots.getItem(1);
        final boolean creative = player.getAbilities().instabuild;
        final int xpLevel = player.experienceLevel;
        final RandomSource rng = player.getRandom();
        final int start = rng.nextInt();
        // 🔴 时间预算（不是"尽力而为"的借口，是真的不许把服务端卡住）：
        //    selectEnchantment 要遍历整个附魔注册表，一次 5~20 µs；不设闸的话 3000×3 次
        //    在大整合包里能卡住服务端好几 tick。到点就停 ⇒ 如实告诉玩家"再点一次"。
        final long deadline = System.nanoTime() + SEARCH_BUDGET_NANOS;
        final int minCostOfTarget = target.getMinCost(want);
        for (int attempt = 0; attempt < MAX_SEEDS; attempt++) {
            if ((attempt & 0x1F) == 0 && System.nanoTime() > deadline) {
                break;
            }
            final int seed = start + attempt;
            final int[] costs = simulateCosts(seed, power, stack);
            for (int row = 0; row < 3; row++) {
                if (costs[row] <= 0) {
                    continue;
                }
                // 这一行的等级上限（同一条公式，见 tableCanReach 的推导）：够不到目标就直接跳过，
                // 省掉一次昂贵的 selectEnchantment（这是把预算用在刀刃上的唯一手段）
                if (rowHighCost(costs[row], stack.getEnchantmentValue()) < minCostOfTarget) {
                    continue;
                }
                if (!creative) {
                    if (lapis.getCount() < row + 1) {
                        continue;
                    }
                    if (xpLevel < row + 1 || xpLevel < costs[row]) {
                        continue;
                    }
                }
                if (!simulateList(stack, seed, row, costs[row], target, want)) {
                    continue;
                }
                // ── 找到了：写种子 → 让 vanilla 自己重算 → 用【真实 cost】复核 ──
                return commit(player, menu, slots, stack, seed, row, target, want);
            }
        }
        return fail(xpLevel <= 0 ? FAIL_NOT_ENOUGH : FAIL_NOT_FOUND);
    }

    /**
     * 某一行报价 {@code cost} 在 {@code selectEnchantment} 之后能到的<b>等级上限</b>：
     * {@code round((cost + 1 + 2·(itemEnchant/4)) × 1.15)}。
     *
     * <p>与 {@link #tableCanReach} 用的是同一条推导，区别只在"从哪一档 cost 起算"：
     * 那边用 {@code maxCost(书架)} 判"整台台子的天花板"，这里用<b>这一行的实际报价</b>判"这一行能不能到"。
     */
    static long rowHighCost(int cost, int itemEnchant) {
        if (cost <= 0 || itemEnchant <= 0) {
            return 0L;
        }
        return Math.round(((double) cost + 1.0D + 2.0D * (itemEnchant / 4)) * 1.15D);
    }

    /** 写回种子 + 复核 + 失败回滚（与 vanilla {@code :181-182} 同一顺序）。 */
    private static Result commit(ServerPlayer player, EnchantmentMenu menu, Container slots, ItemStack stack,
                                 int seed, int row, Enchantment target, int want) {
        final ShanhaiPlayerEnchantSeedAccessor seedAccess = (ShanhaiPlayerEnchantSeedAccessor) (Object) player;
        final DataSlot seedSlot = ((ShanhaiEnchantMenuAccessor) (Object) menu).shanhai$seedSlot();
        final int oldSeed = seedAccess.shanhai$getEnchantSeed();
        try {
            seedAccess.shanhai$setEnchantSeed(seed);
            seedSlot.set(seed);
            // 让 vanilla 用它自己的那一套把这颗种子的三行报价/列表重算一遍（我们一个字都不插手）
            menu.slotsChanged(slots);
            final int realCost = menu.costs[row];
            if (realCost <= 0) {
                rollback(seedAccess, seedSlot, menu, slots, oldSeed);
                return fail(FAIL_VERIFY);
            }
            final List<EnchantmentInstance> real = ((ShanhaiEnchantMenuAccessor) (Object) menu)
                    .shanhai$getEnchantmentList(stack, row, realCost);
            if (!contains(real, target, want)) {
                rollback(seedAccess, seedSlot, menu, slots, oldSeed);
                ShanhaiMod.LOGGER.warn("[SHANHAI-LUCK] 附魔种子复核失败（可能被别的模组改过附魔等级）："
                                + "player={} target={} lv={} row={} seed={} realCost={} realList={}",
                        player.getName().getString(), target, want, row, seed, realCost, describe(real));
                return fail(FAIL_VERIFY);
            }
            ShanhaiMod.LOGGER.info("[SHANHAI-LUCK] 附魔种子已写回：player={} target={} lv={} row={} seed={} "
                            + "realCost={}（玩家点第 {} 行）",
                    player.getName().getString(), target, want, row, seed, realCost, row + 1);
            return new Result(STATUS_OK, row);
        } catch (Throwable t) {
            rollback(seedAccess, seedSlot, menu, slots, oldSeed);
            ShanhaiMod.LOGGER.error("[SHANHAI-LUCK] 附魔应用异常，已回滚：player={} err={}",
                    player.getName().getString(), t.toString());
            return fail(FAIL_VERIFY);
        }
    }

    private static void rollback(ShanhaiPlayerEnchantSeedAccessor seedAccess, DataSlot seedSlot,
                                 EnchantmentMenu menu, Container slots, int oldSeed) {
        try {
            seedAccess.shanhai$setEnchantSeed(oldSeed);
            seedSlot.set(oldSeed);
            menu.slotsChanged(slots);
        } catch (Throwable ignored) {
            // 回滚失败也无可奈何；种子的值在玩家身上，下次开台子会重新复制一份
        }
    }

    // ================================================================ 复刻（只用于"搜种子"，不用于施加结果）

    /**
     * 复刻 vanilla {@code slotsChanged} 里那三行报价（<b>只读</b>：拿一个新随机源从 {@code seed} 起算）。
     *
     * @return 三行报价（已按 vanilla 的 {@code costs[k] < k+1 ⇒ 0} 处理）
     */
    public static int[] simulateCosts(int seed, int power, ItemStack stack) {
        final RandomSource random = RandomSource.create(seed);
        final int[] costs = new int[3];
        for (int k = 0; k < 3; k++) {
            costs[k] = EnchantmentHelper.getEnchantmentCost(random, k, power, stack);
            if (costs[k] < k + 1) {
                costs[k] = 0;
            }
        }
        return costs;
    }

    /**
     * 复刻 vanilla 私有方法 {@code EnchantmentMenu#getEnchantmentList}（{@code setSeed(seed + row)} → 选附魔 →
     * 书本去一条），并判断结果里有没有 {@code (target, want)}。
     */
    public static boolean simulateList(ItemStack stack, int seed, int row, int cost,
                                       Enchantment target, int want) {
        final RandomSource random = RandomSource.create(seed + row);
        final List<EnchantmentInstance> list = EnchantmentHelper.selectEnchantment(random, stack, cost, false);
        if (stack.is(Items.BOOK) && list.size() > 1) {
            list.remove(random.nextInt(list.size()));
        }
        return contains(list, target, want);
    }

    private static boolean contains(List<EnchantmentInstance> list, Enchantment target, int want) {
        if (list == null) {
            return false;
        }
        for (EnchantmentInstance instance : list) {
            if (instance.enchantment == target && instance.level == want) {
                return true;
            }
        }
        return false;
    }

    private static String describe(List<EnchantmentInstance> list) {
        if (list == null) {
            return "<null>";
        }
        final StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(BuiltInRegistries.ENCHANTMENT.getKey(list.get(i).enchantment)).append('/')
                    .append(list.get(i).level);
        }
        return sb.append(']').toString();
    }

    // ================================================================ 文案

    private static Result fail(int reasonCode) {
        return new Result(FAIL_BASE + reasonCode, -1);
    }

    /** 失败原因的中文（面板与聊天栏共用同一份文案 ⇒ 不会一处说 A、一处说 B）。 */
    public static String reasonText(int reasonCode) {
        switch (reasonCode) {
            case FAIL_NO_ITEM:
                return "先把要附魔的物品放进左边那一格";
            case FAIL_NOT_ENCHANTABLE:
                return "这件物品本身不可附魔";
            case FAIL_TREASURE:
                return "这个附魔是宝藏附魔（例如经验修补）⇒ 附魔台永远附不出来";
            case FAIL_NOT_DISCOVERABLE:
                return "这个附魔不可被发现 ⇒ 附魔台附不出来";
            case FAIL_NOT_APPLICABLE:
                return "这个附魔不能附在这件物品上";
            case FAIL_TABLE_TOO_WEAK:
                return "这台附魔台（书架不够）附不出这个等级 —— 例如 1 级台永远附不出锋利 5";
            case FAIL_NOT_FOUND:
                return "这一次没搜到能出目标的种子（概率场也有搜不到的时候）⇒ 请再点一次「应用」";
            case FAIL_NOT_ENOUGH:
                return "经验等级或青金石不够点这一行";
            case FAIL_VERIFY:
                return "写回后复核没通过（可能有别的模组改了附魔等级）⇒ 已回滚，这次不生效";
            case FAIL_BAD_INDEX:
                return "选中的附魔下标无效（列表变了？）⇒ 重新选一次";
            case FAIL_NOT_ARMED:
                return "这次附魔台会话没有武装（要对附魔台 shift 右键概率场采样器）";
            case FAIL_LEVEL_RANGE:
                return "目标等级超出这个附魔的范围";
            default:
                return "未知原因（" + reasonCode + "）";
        }
    }

    /** 从状态码里取原因码（{@code <1000} 返回 -1）。 */
    public static int reasonOf(int status) {
        return status >= FAIL_BASE ? status - FAIL_BASE : -1;
    }
}
