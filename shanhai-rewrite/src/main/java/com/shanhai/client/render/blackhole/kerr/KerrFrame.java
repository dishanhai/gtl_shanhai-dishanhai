package com.shanhai.client.render.blackhole.kerr;

/**
 * 山海重构 · <b>克尔/白洞渲染这一路要用的"每帧读数"</b>。
 *
 * <h2>这是从上游 {@code BlackHoleLensRenderer.Frame}（他 520-664 行）里摘出来的子集</h2>
 * 上游那个 {@code Frame} 是<b>一帧全量读数</b>：洞外/洞内/旧版透镜/Kerr/白洞五条路共用，
 * 一共 <b>50 个字段</b>。本类只保留 {@link KerrRenderPass} 真正读到的那些
 * （逐个对照过：{@code KerrRenderPass} 里出现的 {@code frame.} 访问就是全部判据）。
 *
 * <table border="1">
 *   <tr><th>本字段</th><th>上游 Frame 的对应字段（他的行号）</th><th>谁读它</th></tr>
 *   <tr><td>view / proj / camPos / center</td><td>521-524</td><td>历史重投影的相机比对</td></tr>
 *   <tr><td>bhView</td><td>575</td><td>{@code uBhView}，{@code cameraRay()} 的输入</td></tr>
 *   <tr><td>holeScreen</td><td>525</td><td>{@code uExterior} / 临界带的中心</td></tr>
 *   <tr><td>rectX0/Y0/W/H</td><td>595-598</td><td>trace 目标尺寸 / {@code uTraceRect}</td></tr>
 *   <tr><td>copyX0/Y0/W/H</td><td>611-614</td><td>只给白洞直投缓存用的源码矩形</td></tr>
 *   <tr><td>screenW/H</td><td>615-616</td><td>一票 uniform 与采样计划</td></tr>
 *   <tr><td>dist / forwardDist</td><td>590-591</td><td>观察者距离、像素尺度</td></tr>
 *   <tr><td>rsBlocks / screenR / tanHalfFov</td><td>592-593、589</td><td>度规尺度 / 临界带 / 阴影占比</td></tr>
 *   <tr><td>diskHeat</td><td>618</td><td>{@code uDiskHeat}（主机吸积温度）</td></tr>
 *   <tr><td>stampNanos</td><td>634</td><td>白洞宿主复用的时间戳</td></tr>
 *   <tr><td>kerr</td><td>619</td><td>16 参数 + 质量档 + 背景权重的平滑快照</td></tr>
 *   <tr><td>geometry</td><td>620</td><td>r±/ISCO/自旋</td></tr>
 *   <tr><td>white / whitePreview / whiteDemo</td><td>621-623</td><td>白洞权重（阶段一恒为 {@code Frame.NONE}）</td></tr>
 *   <tr><td>spinAxis / equatorialX</td><td>626</td><td>盘法线 / 赤道方向（世界空间）</td></tr>
 *   <tr><td>whiteMode</td><td>625 的 {@code mode}</td><td>只为还原 {@link #usesWhiteWorldPrimary()}</td></tr>
 * </table>
 *
 * <h2>刻意<b>不</b>带的字段（他那边给"我们的解析透镜 / 洞内视角"用的）</h2>
 * {@code legacyBlackHole / nearField / inside / insideThr / insideShadowR / insideRatio /
 * insideDiskN / insideDepth / holeDepthWin / depthEpsPerBlock / gateEps / camUp / camLeft /
 * renderTick / depthPreserved / lensHalfPx / rectHalf / renderSeconds} ——
 * 这些一个都没有进 {@code KerrRenderPass}，留在我们自己的 {@code BlackHoleLensRenderer.Frame} 里
 * 就行（洞内视角仍然由我们那套画，克尔模式不接管洞内）。
 *
 * <p>⚠️ 字段是<b>包内可见</b>（{@code KerrRenderPass} 直接读），不做 getter ——
 * 与上游同款（上游那个 Frame 也是包内字段直读）。这看着不优雅，但它是"逐行对得上上游"的代价，
 * 加一层 getter 会让"这一行对应他哪一行"变得难核对。
 */
final class KerrFrame {

    // ---- 相机（上游 521-524、575）
    float[] view;
    float[] proj;
    /**
     * {@code view}/{@code proj} 的来源，只进日志：
     * {@code "sampled"} = 取自 {@code AFTER_WEATHER} 的采样（与旧路径同源、已验收）；
     * {@code "manual"} = 手拼三基向量 / 直取 RenderSystem 的投影（兜底路径，实测会偏位）。
     */
    String viewSource;
    double[] camPos;
    double[] center;
    /** 洞心在<b>相机空间</b>的位置（= view · (center − camPos)）；着色器 uBhView 直接取它。 */
    float[] bhView;
    /** {pxX, pxY, ndcZ}，像素坐标、左下原点。 */
    double[] holeScreen;

    // ---- 屏幕矩形（上游 595-598、611-616）
    double rectX0;
    double rectY0;
    double rectW;
    double rectH;
    /** 实际透镜半边长（已被 MIN_LENS_RADIUS_PX 抬过）；上游 594 行，只进日志。 */
    double lensHalfPx;
    /** 近场（洞心投影不出，只能用体积包围盒）；上游 627 行，只进日志与判据。 */
    boolean nearField;
    /** 注入点是否还在 vanilla 清深度之前（上游 588 行）。 */
    boolean depthPreserved;
    /** 真正拷进背景贴图的整数矩形（白洞直投缓存读它）。阶段一不拷背景 ⇒ 全 0。 */
    int copyX0;
    int copyY0;
    int copyW;
    int copyH;
    int screenW;
    int screenH;

    // ---- 尺度（上游 589-593、618、634）
    double dist;
    double forwardDist;
    double rsBlocks;
    double screenR;
    double tanHalfFov;
    float diskHeat;
    long stampNanos;

    // ---- 采样侧深度门（上游 536、545、564；由 captureKerrVolume 算出来，drawExterior 直接读）
    /** 洞心平面的窗口深度（0..1）= {@code (ndcZ+1)/2}，采样门的唯一参照。 */
    double holeDepthWin;
    /** 沿相机视线轴走 1 格，窗口深度变多少（窗口深度单位 / 格）。 */
    double depthEpsPerBlock;
    /** 门的容差（窗口深度单位）= {@code max(GATE_EPS_MIN, 0.75 × depthEpsPerBlock)}。 */
    double gateEps;

    // ---- 光学（上游 619-626）
    KerrControls.Frame kerr;
    KerrGeometry geometry;
    WhiteHoleRenderState.Frame white;
    boolean whitePreview;
    boolean whiteDemo;
    float[] spinAxis;
    float[] equatorialX;
    /**
     * 上游 {@code Frame#mode == RenderMode.WHITE_HOLE} 的等价物。
     *
     * <p>🔴 <b>阶段一恒 {@code false}</b>：白洞只留字段值与面板选项，不接渲染
     * （用户任务书原文：「白洞（三档里的 2）这一阶段只留字段值和面板选项，不接渲染」）。
     * 保留这个字段而不是删掉，是为了让 {@link #usesWhiteWorldPrimary()} 的表达式
     * 与上游<b>逐字一致</b>（阶段二只需要把它置 true）。
     */
    boolean whiteMode;

    /** 上游 628-630：{@code mode == WHITE_HOLE && (whiteDemo || !whitePreview)}。 */
    boolean usesCinematicWhite() {
        return whiteMode && (whiteDemo || !whitePreview);
    }

    /** 上游 631-633：{@code usesCinematicWhite() && white.debugMode() == 0}。 */
    boolean usesWhiteWorldPrimary() {
        return usesCinematicWhite() && white.debugMode() == 0;
    }
}
