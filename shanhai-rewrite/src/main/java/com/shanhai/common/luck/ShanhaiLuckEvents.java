package com.shanhai.common.luck;

import com.shanhai.ShanhaiMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BambooStalkBlock;
import net.minecraft.world.level.block.CactusBlock;
import net.minecraft.world.level.block.ChorusFlowerBlock;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.EnchantmentTableBlock;
import net.minecraft.world.level.block.GrowingPlantHeadBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.SugarCaneBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 概率场采样器的<b>所有玩家动作入口</b>（右键那几条）。
 *
 * <h2>入口表（2026-11-29 用户当场纠正后的定稿）</h2>
 * <pre>
 *   shift + 右键<b>空气</b>   → 打开模式面板
 *                              🔴 <b>只有空气</b>：原先"shift+右键任意方块"也开面板，
 *                              结果和「shift+右键附魔台」抢键位（用户报「打开采样器的面和打开附魔台的键位冲突」）
 *   shift + 右键附魔台       → 武装这一次附魔台会话（不 cancel，让原版自己开界面）
 *   shift + 右键<b>其它方块</b> → 🔴 <b>什么都不做，放行原版</b>（这是上面那条纠正的另一半）
 *   普通右键 + 作物格（模式①） → 预约"下一 tick 长一阶"
 *   普通右键 + 随便什么（模式②） → 预约落雷，落点 = <b>视线打到的方块，无视交互距离</b>
 *   模式③（耐久）没有右键动作 —— 它由「背包里有采样器」自动生效
 * </pre>
 *
 * <h2>🔴 雷落点为什么不能用 {@code event.getPos()}</h2>
 * 用户报「雷劈的位置容易打到自己，落点错了，应该是鼠标指向的方块（无视交互距离）」。
 * <b>根因</b>：{@code RightClickBlock} 的 {@code getPos()} 是<b>交互命中</b>的结果，受 4.5 格
 * （创造 5 格）交互距离限制 ⇒ 玩家瞄远处时，能点到的只有<b>脚边那块</b> ⇒ 落点自然落在自己身上。
 *
 * <p><b>修法</b>：服务端自己用玩家朝向做一次长距离射线（{@link #LIGHTNING_REACH} 格）。
 * 不需要新增网络包 —— 服务端的 {@code ServerPlayer} 上就有 {@code yRot/pitch}，
 * 而 {@code ServerLevel#clip} 是纯几何计算，与交互距离无关。
 *
 * <p>⚠️ 同时要在 {@link #onRightClickItem}（对空气那一路）里也接一次：玩家瞄远处方块时，
 * 客户端判定"没打中方块" ⇒ 触发的是 {@code RightClickItem} 而不是 {@code RightClickBlock}，
 * 只在 {@code RightClickBlock} 里处理的话，<b>整个远距离落雷都进不来</b>。
 *
 * <h2>为什么用 {@code @Mod.EventBusSubscriber}</h2>
 * 主类那 40 行的手工注册是本工程的既有写法（它自己注释了"不用 EventBusSubscriber 因为成功时没有日志"）。
 * 本类只<b>新增</b>订阅、不动主类一行 ⇒ 用注解自动订阅是唯一"零改既有文件"的接法；
 * 首次生效会打一行 {@code [SHANHAI-LUCK]} 日志，不会静默。
 */
@Mod.EventBusSubscriber(modid = ShanhaiMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ShanhaiLuckEvents {

    /** 日志前缀（可 grep）。 */
    public static final String PREFIX = "[SHANHAI-LUCK]";

    /**
     * 落雷射线的最大长度（格）。
     *
     * <p>取 128 是为了"无视交互距离"这条要求 —— 玩家能瞄到哪就能打哪。
     * ⚠️ 但它<b>必须小于区块加载半径</b>，否则 {@code clip} 会去碰未加载区块；
     * 128 格 = 8 个区块，远小于默认的模拟距离。
     */
    private static final double LIGHTNING_REACH = 128.0D;

    /**
     * 判"这次 shift+右键是不是对着空气"用的射线长度（格）。
     *
     * <p>取值 = <b>交互距离 + 1 格余量</b>：只要"真的打中了方块/实体"就一定能在这个长度内命中，
     * 所以它不追求与原版交互距离逐位相同，只要求<b>宁可判"打中"（不开面板）</b> ——
     * 判错的代价是"多走近一格再开面板"，而反过来判错的代价是"抢掉别的方块的 shift 交互"。
     */
    private static final double PANEL_OPEN_REACH = 5.5D;

    /** 只报一次"事件订阅真的起来了"，避免刷屏。 */
    private static final AtomicBoolean ANNOUNCED = new AtomicBoolean(false);

    private ShanhaiLuckEvents() {
    }

    private static void announceOnce() {
        if (ANNOUNCED.compareAndSet(false, true)) {
            ShanhaiMod.LOGGER.info("{} 事件入口已装好；模式自检={}；{}",
                    PREFIX, ShanhaiLuckMode.selfTest().isEmpty() ? "通过" : "失败:" + ShanhaiLuckMode.selfTest(),
                    ShanhaiLuckAim.describePending());
        }
    }

    // ================================================================ 右键方块

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        final ItemStack held = event.getItemStack();
        if (!ShanhaiLuckState.isSampler(held)) {
            return;
        }
        announceOnce();
        final Player player = event.getEntity();
        final Level level = event.getLevel();
        final BlockPos pos = event.getPos();
        final BlockState state = level.getBlockState(pos);

        // ── ① shift + 附魔台：只武装，不拦（原版自己开界面） ──
        if (player.isShiftKeyDown() && state.getBlock() instanceof EnchantmentTableBlock) {
            if (!level.isClientSide && player instanceof ServerPlayer serverPlayer) {
                ShanhaiLuckState.armEnchantTable(serverPlayer, pos);
                ShanhaiMod.LOGGER.info("{} 附魔台已武装 player={} pos={} {}",
                        PREFIX, serverPlayer.getName().getString(), pos, ShanhaiLuckState.describe(serverPlayer));
                serverPlayer.displayClientMessage(
                        Component.literal("§d概率场采样器§7：这台附魔台本次走概率场（放入物品后在右侧面板选目标附魔）"), false);
            }
            return;
        }

        // ── ② shift + 其它方块：🔴 什么都不做，放行原版 ──
        //    2026-11-29 用户纠正：面板只能"对空气 shift+右键"打开，
        //    否则会和附魔台（以及别的方块自己的 shift 行为）抢键位。
        if (player.isShiftKeyDown()) {
            return;
        }

        // ── ③ 普通右键：按模式做事（不 cancel，原版该做什么做什么，兼容性最好） ──
        if (level.isClientSide) {
            return;
        }
        if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        final int mode = ShanhaiLuckState.mode(serverPlayer);
        if (mode == ShanhaiLuckMode.CROP) {
            if (!looksLikeCrop(state)) {
                return;
            }
            ShanhaiLuckAim.armCrop(serverLevel, pos);
            serverPlayer.displayClientMessage(Component.literal(
                    "§d概率场§7：已预约这一格（下一 tick 长一阶）" + cropSpeedHint(serverLevel)), true);
            ShanhaiMod.LOGGER.info("{} 作物预约 player={} pos={} block={} {}",
                    PREFIX, serverPlayer.getName().getString(), pos,
                    state.getBlock().getName().getString(), ShanhaiLuckAim.describePending());
        } else if (mode == ShanhaiLuckMode.LIGHTNING) {
            // 落点用长距离射线算（不是 event.getPos()，那受交互距离限制 ⇒ 只会打到脚边）
            armLightningAtSight(serverLevel, serverPlayer, pos);
        }
    }

    // ================================================================ 右键空气

    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        final ItemStack held = event.getItemStack();
        if (!ShanhaiLuckState.isSampler(held)) {
            return;
        }
        final Player player = event.getEntity();
        final Level level = event.getLevel();
        announceOnce();

        // ── shift + 空气：打开模式面板（唯一入口） ──
        if (player.isShiftKeyDown()) {
            // 🔴 2026-11-29 第二次修（第一次改错了地方，用户实测「你1根本没修啊，看日志」）：
            //    真凶不是 RightClickBlock 里那段"shift+其它方块"（删了也没用），
            //    而是【RightClickItem 会在方块交互之后也跟着触发】。
            //    日志证据：shift+右键附魔台时 "附魔台已武装" 之后 21ms 又出现 "openUI ok=true"。
            //    ⇒ 所以这里必须自己验一次"到底有没有打中方块/实体"，打中就把事件交回原版。
            if (player.pick(PANEL_OPEN_REACH, 1.0F, true).getType() != HitResult.Type.MISS) {
                return;
            }
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            if (!level.isClientSide && player instanceof ServerPlayer serverPlayer) {
                ShanhaiLuckPanelFactory.open(serverPlayer);
            }
            return;
        }

        // ── 普通右键 + 模式②：瞄准远处的方块时，客户端判定"没打中方块" ⇒ 只会走这一路。
        //    不接这里的话，远距离落雷根本进不来（见类注释）。
        if (level.isClientSide || !(level instanceof ServerLevel serverLevel)
                || !(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        if (ShanhaiLuckState.mode(serverPlayer) == ShanhaiLuckMode.LIGHTNING) {
            armLightningAtSight(serverLevel, serverPlayer, null);
        }
    }

    // ================================================================ 落雷落点

    /**
     * 按<b>玩家视线</b>算落雷点并预约（无视交互距离）。
     *
     * @param fallback 射线打空时用哪个点（{@code null} = 用射线终点）
     */
    private static void armLightningAtSight(ServerLevel level, ServerPlayer player, BlockPos fallback) {
        final Vec3 eye = player.getEyePosition();
        final Vec3 look = player.getViewVector(1.0F);
        final Vec3 end = eye.add(look.scale(LIGHTNING_REACH));
        final BlockHitResult hit = level.clip(new ClipContext(eye, end,
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));

        final BlockPos target;
        final String how;
        if (hit.getType() == HitResult.Type.BLOCK) {
            target = hit.getBlockPos();
            how = "sight";
        } else if (fallback != null) {
            target = fallback;
            how = "fallback";
        } else {
            target = BlockPos.containing(end);
            how = "end";
        }

        ShanhaiLuckAim.armLightning(level, target);
        player.displayClientMessage(Component.literal(
                (level.isThundering()
                        ? "§d概率场§7：已预约落雷点 §f" + target.getX() + " " + target.getY() + " " + target.getZ()
                        : "§d概率场§7：已预约落雷点 §f" + target.getX() + " " + target.getY() + " " + target.getZ()
                          + "§c；现在不是雷暴§7，雷要等雷暴天才会落")), true);
        ShanhaiMod.LOGGER.info("{} 雷落点预约 player={} pos={} how={} dist={} thundering={} {}",
                PREFIX, player.getName().getString(), target, how,
                String.format("%.1f", Math.sqrt(hit.getLocation().distanceToSqr(eye))),
                level.isThundering(), ShanhaiLuckAim.describePending());
    }

    // ================================================================ 收尾

    /** 停服清空预约表（不清也只是内存里几条过期记录，但不许让它们跨存档活着）。 */
    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        ShanhaiLuckAim.clearAll();
        ShanhaiMod.LOGGER.info("{} 停服：预约表已清空", PREFIX);
    }

    // ================================================================ 判据

    /**
     * 这一格像不像"会生长的作物"。
     *
     * <p>两个判据一起用：① {@code isRandomlyTicking()}（原版自己说它参与随机刻）；
     * ② 已知的作物族（满龄/缺光时 {@code isRandomlyTicking()} 可能是 false，但玩家还是想预约它）。
     */
    private static boolean looksLikeCrop(BlockState state) {
        if (state == null) {
            return false;
        }
        if (state.isRandomlyTicking()) {
            return true;
        }
        final Block block = state.getBlock();
        return block instanceof CropBlock
                || block instanceof StemBlock
                || block instanceof BambooStalkBlock
                || block instanceof CocoaBlock
                || block instanceof SweetBerryBushBlock
                || block instanceof NetherWartBlock
                || block instanceof GrowingPlantHeadBlock
                || block instanceof CactusBlock
                || block instanceof SugarCaneBlock
                || block instanceof ChorusFlowerBlock;
    }

    /**
     * 随机刻为 0 时的诚实提示（用户规格里"1 tick 跳下一阶"依赖随机刻真的在跑）。
     *
     * <p>取证结论：{@code ServerLevel#tickChunk} 的随机刻循环是 {@code if (speed > 0)} 包着的
     * （字节码 553-554）⇒ {@code randomTickSpeed = 0} 时本功能<b>结构上不可能生效</b>，
     * 这时不许假装成功。
     */
    private static String cropSpeedHint(ServerLevel level) {
        try {
            final int speed = level.getGameRules().getInt(net.minecraft.world.level.GameRules.RULE_RANDOMTICKING);
            if (speed <= 0) {
                return "；§c但本世界 randomTickSpeed = 0，随机刻整段不执行 ⇒ 不会生长";
            }
        } catch (Throwable ignored) {
            // 读不到就不提示（宁可缺，不可假）
        }
        return "";
    }
}
