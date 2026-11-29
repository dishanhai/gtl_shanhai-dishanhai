package com.shanhai.common.luck;

import com.gregtechceu.gtceu.api.gui.GuiTextures;
import com.lowdragmc.lowdraglib.gui.widget.ButtonWidget;
import com.lowdragmc.lowdraglib.gui.widget.LabelWidget;
import com.lowdragmc.lowdraglib.gui.widget.WidgetGroup;
import com.shanhai.ShanhaiMod;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/**
 * 「概率场采样器 · 模式」面板（LDLib {@link WidgetGroup}，风格照
 * {@code ShanhaiFluidEditorPage} / {@code HostFxConfigurators}：16px 高的
 * {@code GuiTextures.BUTTON} + 盖在上面的 {@code LabelWidget}）。
 *
 * <h2>一屏长什么样（{@code 232 × 168}）</h2>
 * <pre>
 *   y=4    标题「概率场采样器 · 模式」
 *   y=20   当前模式（Supplier 标签，两侧各自现算 ⇒ 点完立刻变）
 *   y=38   ① 作物生长   按钮（点它切换）
 *   y=62   ② 雷劈指定   按钮
 *   y=86   ③ 耐久附魔   按钮
 *   y=108  说明：附魔台那条是独立入口（shift 右键附魔台）
 *   y=120  说明：作物那条依赖随机刻（randomTickSpeed = 0 时不生效）
 *   y=134  状态：背包里有没有采样器
 *   y=148  [关闭] 按钮
 * </pre>
 *
 * <h2>🔴 为什么按钮要配一个 Supplier 标签（而不是给按钮设文字）</h2>
 * LDLib 的 {@code ButtonWidget} <b>没有 setText</b>（javap 全量方法表里没有，
 * {@code HostFxConfigurators} 的类注释已记过这一条）。所以"按钮上那行字"实际是盖在按钮上的
 * {@code LabelWidget}，且必须用 <b>Supplier 构造器</b>，否则开关状态在界面上不会变。
 *
 * <h2>🔴 点一下两侧各做一半</h2>
 * <ul>
 *   <li>两侧都做：更新自己那份 {@link ShanhaiLuckPanelFactory.Holder} 的 mode（标签立刻变）；</li>
 *   <li>只在服务端做：写 {@code player.getPersistentData()}（存档带着走）+ 打日志 + 聊天栏反馈。</li>
 * </ul>
 * 这样不存在"点了没反应要等包回来"的手感，也不会让客户端成为权威。
 */
final class ShanhaiLuckPanel extends WidgetGroup {

    private static final int ROW_X = 8;
    private static final int ROW_W = 216;
    private static final int ROW_H = 16;

    private final ShanhaiLuckPanelFactory.Holder holder;
    private final Player player;

    ShanhaiLuckPanel(ShanhaiLuckPanelFactory.Holder holder, Player player) {
        super(0, 0, ShanhaiLuckPanelFactory.W, ShanhaiLuckPanelFactory.H);
        this.holder = holder;
        this.player = player;
        this.setBackground(GuiTextures.BACKGROUND);

        this.addWidget(new LabelWidget(8, 4, "§d§l概率场采样器§r §8· 模式（点一行即切换，立刻生效）"));

        // ── 当前模式：Supplier 标签（两侧各算自己那份 holder） ──
        this.addWidget(new LabelWidget(8, 20, this::currentModeText));

        // ── 三个模式按钮 ──
        addModeRow(ShanhaiLuckMode.CROP, 38);
        addModeRow(ShanhaiLuckMode.LIGHTNING, 62);
        addModeRow(ShanhaiLuckMode.DURABILITY, 86);

        // ── 两条说明（都是"生效边界"，不许省） ──
        this.addWidget(new LabelWidget(8, 108,
                "§7附魔台那条是独立入口：手持采样器 §fshift 右键附魔台§7，放入物品后看右侧悬浮窗"));
        this.addWidget(new LabelWidget(8, 120,
                "§7作物那条依赖随机刻：§frandomTickSpeed = 0§7 时原版整段随机刻不执行 ⇒ 不生效"));
        this.addWidget(new LabelWidget(8, 134, this::statusText));

        // ── 关闭 ──
        this.addWidget(new ButtonWidget(8, 148, 60, ROW_H, GuiTextures.BUTTON,
                clickData -> closePanel()).setHoverTooltips(
                        Component.literal("§7关掉这个面板（模式已经保存，不会丢）")));
        this.addWidget(new LabelWidget(72, 152, "§7关"));
    }

    /**
     * 关面板：与 vanilla {@code AbstractContainerScreen#onClose} 同一顺序
     * （先 {@code player.closeContainer()}，客户端再把 Screen 置 null）。
     *
     * <p>⚠️ 客户端那次一定要补 {@code setScreen(null)}：只调 {@code closeContainer()} 会把
     * {@code containerMenu} 换成背包菜单、但界面还留在屏幕上（玩家会看到"面板没关、物品栏却变了"）。
     */
    private void closePanel() {
        if (this.player == null) {
            return;
        }
        this.player.closeContainer();
        if (this.player.level() != null && this.player.level().isClientSide) {
            try {
                net.minecraft.client.Minecraft.getInstance().setScreen(null);
            } catch (Throwable ignored) {
                // 客户端类在某些环境里不可达（理论上不会走到这支）；关不掉也不许把界面打崩
            }
        }
    }

    /** 一行：按钮 + 盖在上面的标签（标签用 Supplier ⇒ 切换后立刻变）。 */
    private void addModeRow(int mode, int y) {
        this.addWidget(new ButtonWidget(ROW_X, y, ROW_W, ROW_H, GuiTextures.BUTTON,
                clickData -> this.pick(mode))
                .setHoverTooltips(
                        Component.literal("§b" + ShanhaiLuckMode.label(mode)),
                        Component.literal("§7当前：§f" + (this.holder.mode() == mode ? "就是这个模式" : "不是这个模式")),
                        Component.literal("§8· 点一下即切换；模式存在玩家身上，随存档保存"),
                        Component.literal("§8· 只有背包里有概率场采样器时才会生效")));
        this.addWidget(new LabelWidget(ROW_X + 6, y + 4, (java.util.function.Supplier<String>) () -> {
            final boolean active = this.holder.mode() == mode;
            return (active ? "§a▶ " : "§8  ") + ShanhaiLuckMode.label(mode);
        }));
    }

    // ================================================================ 点击

    private void pick(int mode) {
        // 两侧各更新自己那份（客户端立刻把标签画对）
        this.holder.setMode(mode);
        if (this.holder.isRemote()) {
            return;         // 客户端到此为止；服务端那份由同一次点击的服务端回调处理
        }
        if (!(this.player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        ShanhaiLuckState.setMode(serverPlayer, mode);
        serverPlayer.displayClientMessage(Component.literal(
                "§d概率场采样器§7：模式已切到 §f" + ShanhaiLuckMode.shortName(mode)
                        + "§7（" + (ShanhaiLuckState.hasSampler(serverPlayer) ? "背包里有采样器，已生效" : "§c背包里没有采样器，放进去才生效§7") + "）"),
                false);
        ShanhaiMod.LOGGER.info("{} 模式切换 player={} mode={} {}", ShanhaiLuckEvents.PREFIX,
                serverPlayer.getName().getString(), mode, ShanhaiLuckState.describe(serverPlayer));
    }

    // ================================================================ 文案

    private String currentModeText() {
        return "§7当前模式：§f" + ShanhaiLuckMode.label(this.holder.mode());
    }

    private String statusText() {
        if (this.player == null) {
            return "§8（没有玩家对象）";
        }
        final boolean has = ShanhaiLuckState.hasSampler(this.player);
        return has ? "§a背包里有概率场采样器 ⇒ 当前模式已生效"
                : "§c背包里没有概率场采样器 ⇒ 模式已记下，但还不生效";
    }
}
