package com.shanhai.client.render.blackhole;

import com.shanhai.machine.host.GuixuVisionCoreMachine;

/**
 * 山海重构 · 黑洞渲染的<b>三档模式</b>（我们的 / 克尔 / 白洞）在客户端侧的<b>唯一读数口</b>。
 *
 * <h2>0. 三档与"这一档到底画什么"</h2>
 * <table border="1">
 *   <tr><th>值</th><th>名字</th><th>实际执行</th></tr>
 *   <tr><td>{@link #OURS}=0</td><td>我们的（默认）</td>
 *       <td>{@code BlackHoleLensRenderer} + {@code shanhai:blackhole}（317 行解析透镜）—— <b>一个字节没动</b></td></tr>
 *   <tr><td>{@link #KERR}=1</td><td>克尔</td>
 *       <td>{@code KerrLensRenderer} → {@code KerrRenderPass}（零测地线 GPU 积分）+ {@code shanhai:guixu_blackhole}</td></tr>
 *   <tr><td>{@link #WHITE}=2</td><td>白洞</td>
 *       <td>🔴 <b>阶段一只存值、只有面板选项，不接渲染</b>（见 {@link #effectiveMode()}）</td></tr>
 * </table>
 *
 * <h2>1. 🔴 为什么白洞"回落我们的"而不是"回落克尔"（这是任务书要我判断的那个选择）</h2>
 * <b>选"回落我们的"，三条理由，按重要性排：</b>
 * <ol>
 *   <li><b>它是已验收的那条路</b>：我们的解析透镜是现网跑了几个月的默认路径，自带三级降级
 *       （{@code BlackHoleFallbackGuard}：FULL → 静态贴图 QUAD → NONE），
 *       而克尔这一路<b>没有</b>静态贴图兜底（上游在 FBO 建不起来时直接
 *       {@code throw IllegalStateException}）。白洞档如果落到克尔上，等于把"还没实现的模式"
 *       接到"最脆的那条路"上。</li>
 *   <li><b>选克尔会让状态骗人</b>：白洞与克尔共用同一个 {@code KerrRenderPass}，区别只在
 *       {@code frame.white.*} 的权重。白洞没接渲染时权重恒 0 ⇒ 屏幕上画出来的<b>就是克尔</b>，
 *       而面板写着"白洞"。这违反本工程的红线「活的界面不许放假数据」。</li>
 *   <li><b>视觉预期更接近</b>：白洞是"亮"的、我们的解析透镜有黑洞本体+盘；克尔是暗调的强积分图。
 *       回落我们这套时玩家看到的是<b>他自己平时的画面</b>，不会以为"黑洞坏了"。</li>
 * </ol>
 * <p>⚠️ 代价（如实写）：选中"白洞"时画面<b>与我们的档完全一样</b>。面板标签必须写明
 * 「白洞（本版未接入）」，否则就是"点了没反应"的第二种形态。{@code HostFxConfigurators} 里就是这么写的。
 *
 * <h2>2. 模式从哪来（客户端怎么知道机器字段）</h2>
 * {@code GuixuVisionCoreMachine.hostBlackHoleMode} 是 {@code @Persisted @DescSynced} 的机器字段
 * （照 {@code hostLensEnabled} 那一套两件套做的）。客户端那片代码读它需要"拿到客户端那个
 * BlockEntity 实例"，而唯一的现成入口（{@code GuixuHostFxRenderer} 的 TESR 参数）
 * <b>不在本次写入范围内</b>。
 * <p>⇒ 机器类自己在三个时机把值<b>发布</b>到一个进程级静态
 * （{@code GuixuVisionCoreMachine#publishedHostBlackHoleMode()}）：
 * <ol>
 *   <li>{@code getHostBlackHoleMode()} 每次被读（面板标签 Supplier 每帧都在读 ⇒
 *       只要面板开着就一定是最新值）；</li>
 *   <li>{@code setHostBlackHoleMode(int)} 写入后（点击生效的那一侧立刻对）；</li>
 *   <li>{@code IManaged#onSyncChanged} 收到 desc-sync 时（跨端/多人那条路）。</li>
 * </ol>
 * <p>⚠️ 这是<b>进程级单值</b>（跟 {@code BlackHoleTuning.setHostRadiusBlocks} 同一个既有形态：
 * "最后看见的那台主机说了算"）。同屏多台主机时后同步的那台赢 —— 与现有"主机接管半径/透镜"
 * 的口径完全一致，不是本次新引入的语义。
 *
 * <h2>3. 默认必须是我们这套</h2>
 * 静态发布值的初值是 {@code -1}（= 从没见过），{@link #current()} 把它映射成 {@link #OURS}。
 * ⇒ <b>服务器没发过这个字段、或客户端还没同步到时，画面与我们加这个功能之前逐像素相同。</b>
 */
public final class BlackHoleModes {

    /** 我们这套（解析透镜）—— <b>默认</b>。 */
    public static final int OURS = 0;
    /** 克尔（真时空零测地线）。 */
    public static final int KERR = 1;
    /** 白洞 —— 阶段一只存值，不接渲染。 */
    public static final int WHITE = 2;

    /** 面板/日志用的中文名（不含"本版未接入"那种补充说明，那个由面板自己加）。 */
    private static final String[] NAMES = {"我们的", "克尔", "白洞"};

    private BlackHoleModes() {}

    /** 机器上选的（原始）模式；没见过/越界 ⇒ {@link #OURS}。 */
    public static int current() {
        final int raw = GuixuVisionCoreMachine.publishedHostBlackHoleMode();
        return (raw == KERR || raw == WHITE) ? raw : OURS;
    }

    /**
     * <b>这一帧真正要执行</b>的模式 = {@link #current()} 再按"本阶段接没接"折算。
     *
     * <p>🔴 阶段一：{@link #WHITE} 折算成 {@link #OURS}（理由见类注释 §1）。
     * 阶段二把白洞接进 {@code KerrLensRenderer} 时，<b>本方法改一行</b>即可
     * （{@code return current();}），分派器与面板都不用动。
     */
    public static int effectiveMode() {
        final int mode = current();
        return mode == WHITE ? OURS : mode;
    }

    /** 这一帧是不是"克尔那一路"（含白洞 —— 阶段二白洞接上之后同一套 pass）。 */
    public static boolean isKerrFamily() {
        return effectiveMode() == KERR;
    }

    /** 给面板/命令用：原始值的中文名（越界 ⇒ "我们的"）。 */
    public static String name(int mode) {
        return (mode >= 0 && mode < NAMES.length) ? NAMES[mode] : NAMES[OURS];
    }

    /** 点一次走一格 0 → 1 → 2 → 0（面板按钮用；越界由机器 setter 再夹一次）。 */
    public static int next(int mode) {
        return (mode + 1) % NAMES.length;
    }
}
