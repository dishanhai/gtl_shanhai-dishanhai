package com.shanhai.common.machine;

import com.google.common.primitives.Ints;
import com.gregtechceu.gtceu.api.capability.recipe.IRecipeCapabilityHolder;
import com.gregtechceu.gtceu.api.machine.feature.IRecipeLogicMachine;
import com.gregtechceu.gtceu.api.machine.trait.RecipeLogic;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.GTRecipeType;
import com.gregtechceu.gtceu.api.recipe.RecipeHelper;
import com.gregtechceu.gtceu.api.recipe.modifier.ParallelLogic;
import com.gtladd.gtladditions.api.machine.logic.MutableRecipesLogic;
import com.gtladd.gtladditions.common.data.ParallelData;
import com.shanhai.ShanhaiMod;
import com.shanhai.common.heat.ShanhaiExtraMountGate;
import com.shanhai.common.heat.ShanhaiHeatGate;
import com.shanhai.common.log.ShanhaiLogThrottle;
import com.shanhai.common.machine.ParallelOverrideMachine;
import com.shanhai.common.machine.ParallelPowerBudget;
import com.shanhai.common.thread.ShanhaiParallelBudget;
import com.shanhai.common.recipe.PrimordialRecipeEffects;
import com.shanhai.common.recipe.ShanhaiInfiniteEnergy;
import com.shanhai.common.recipe.ShanhaiParallelDiag;
import com.shanhai.common.recipe.ShanhaiWirelessWrap;
import com.shanhai.machine.module.PrimordialModuleMachine;

import it.unimi.dsi.fastutil.longs.LongLongPair;

import net.minecraft.network.chat.Component;

import org.gtlcore.gtlcore.api.recipe.IGTRecipe;
import org.gtlcore.gtlcore.api.recipe.IParallelLogic;
import org.gtlcore.gtlcore.api.recipe.RecipeMultiplierTracker;
import org.gtlcore.gtlcore.api.recipe.RecipeRunnerHelper;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 青铜神锻（原始终焉引擎）主机的<b>多配方引擎</b>逻辑 —— {@code MutableRecipesLogic} 的本工程子类。
 *
 * <h2>为什么存在这个类（T1「换引擎」的落点）</h2>
 * 主机的配方修饰链挂在 {@code MachineBuilder.recipeModifier(...)}
 * （{@code PrimordialOmegaEngineMachine#applyHostRecipeModifier}），而
 * <b>gtladditions 的多配方分支完全不经过 {@code RecipeLogic.checkMatchedRecipeAvailable}</b>
 * ⇒ 一旦主机改用本引擎，那条链的<b>唯一应用点就消失了</b>。
 * <b>不迁移的后果是「N3/N4/N5/N6 整条链静默失效、不报错」</b>——本项目最忌讳的失败模式。
 * ⇒ 四项效果的落点曾与 {@code applyHostRecipeModifier} <b>共用同一份算术</b>
 * （{@link PrimordialRecipeEffects#applyHostTailEffects}；A 口径起本类改走 {@code applyHostTailEffectsA}）。
 *
 * <h2>🔴 与旧私货（{@code gt_shanhai}）同形的部分 —— 只抄了"形状"，没抄它的 mixin</h2>
 * 旧私货把 N3/N4/N5/N6 写在<b>逻辑子类</b>里，而不是挂在 {@code recipeModifier} 上：
 * {@code [源码原文]} {@code originals/upstream/gtl_shanhai-dishanhai/.../SelectableRecipeTypeSetRecipeLogic.java}
 * <pre>
 *   protected long getTotalParallelLimit() {
 *       return saturatedMultiply(getMachine().getRecipeLogicMaxParallel(), getLogicThreadMultiplier());   ← 并行 = 主机上限 × 线程倍数
 *   }
 *   protected long getLogicThreadMultiplier() {
 *       return Math.max(1L, (long) getMultipleThreads());                                                  ← :453 用户点名的那一行
 *   }
 *   protected ParallelData calculateParallels() { … }        ← 覆写并行分配
 *   （另一处）buildFinalWirelessRecipe(...)                   ← 覆写"最终配方装配"，效果写在这里
 * </pre>
 * <b>本类照抄的形状 = 「覆写父类负责装配最终配方的那一个方法，把效果写在逻辑子类里」</b>：
 * <ul>
 *   <li>旧私货覆写 {@code buildFinalWirelessRecipe}（它走无线支路）；
 *       <b>本主机走有线支路</b>（见下面「为什么是 Normal 而不是 Wireless」），所以覆写
 *       {@link #buildFinalNormalRecipe(ParallelData)}；</li>
 *   <li>并行倍率这一条<b>不用覆写</b>：父类 {@code MutableRecipesLogic.calculateParallels()}
 *       原文就是 {@code totalParallel = getMaxParallel() × getMultipleThreads()}，
 *       与旧私货 {@code getTotalParallelLimit()} 是同一形状，所以这里只覆写
 *       {@link #getMultipleThreads()} 给出行程倍数。</li>
 * </ul>
 * <b>没有抄的：旧私货的 mixin（{@code ThreadForceOverrideMixin} / {@code MultipleRecipesLogicThreadMixin}）。
 * 本工程不新建 mixin 基础设施。</b>
 *
 * <h2>🔴 为什么是 {@code buildFinalNormalRecipe} 而不是 {@code buildFinalWirelessRecipe}</h2>
 * {@code [源码原文]} {@code MutableRecipesLogic.java}（反编译）:
 * <pre>
 *   protected GTRecipe getRecipe() {
 *      if (!this.checkBeforeWorking()) return null;
 *      ParallelData parallelData = this.calculateParallels();
 *      if (parallelData == null) return null;
 *      IWirelessNetworkEnergyHandler wirelessTrait = this.getMachine().getWirelessNetworkEnergyHandler();
 *      return wirelessTrait != null ? this.buildFinalWirelessRecipe(parallelData, wirelessTrait)
 *                                   : this.buildFinalNormalRecipe(parallelData);      ← 空值有守卫
 *   }
 * </pre>
 * 而 {@code IWirelessElectricMultiblockMachine.getWirelessNetworkEnergyHandler()} 的<b>接口默认实现</b>
 * 就是 {@code return null;}（{@code [源码原文]} 该接口第 17-20 行），本主机<b>没有</b>无线能源 trait、
 * 也<b>没有</b>覆写它 ⇒ <b>永远走 Normal 支路</b>，且<b>不会 NPE</b>。
 * （两个支路互斥：Normal 支路<b>不</b>经 {@code WirelessGTRecipe}，所以我们不能把效果挂在 Wireless 上
 * —— 那会一行都不执行。）
 *
 * <h2>🔴 {@code setUseMultipleRecipes(true)}：不写这一行，「换引擎」等于没换</h2>
 * 父类的三个入口方法都是<b>开关分流</b>：
 * <pre>
 *   public void findAndHandleRecipe() { if (useMultipleRecipes) findAndHandleMultipleRecipe(); else super.findAndHandleRecipe(); }
 *   public void onRecipeFinish()      { if (useMultipleRecipes) onMultipleRecipeFinish();      else super.onRecipeFinish(); }
 *   public void handleRecipeWorking() { if (useMultipleRecipes) handleMultipleRecipeWorking(); else super.handleRecipeWorking(); }
 * </pre>
 * 而 {@code useMultipleRecipes} 的<b>字段初值是 false</b>，全 gtladditions 里只有一个写 true 的地方：
 * {@code [源码原文]} {@code ThreadPartMachine.addedToController(...)}：
 * {@code if (controller is IRecipeLogicMachine) { … if (logic is MutableRecipesLogic) logic.setUseMultipleRecipes(true) }}
 * —— 那是「跨配方线程」<b>部件</b>挂上时触发的，<b>本主机没有那个部件</b>。
 * ⇒ 若不在构造期自己打开，主机会退化成父类的原生 {@code RecipeLogic} 路径
 * （= 与换引擎之前<b>完全一样</b>），<b>但对象已经是 MutableRecipesLogic</b>，
 * 于是 T3（{@code getMaxParallel()} 负哨兵 × {@code getMultipleThreads()} 的裸乘法）也永远不会被触发
 * —— 一个**看起来成功、实际什么都没换**的状态。所以这一行是引擎切换的开关本身。
 *
 * <h2>这里<b>没有</b>覆写的东西（都是刻意留着的，别误判成漏了）</h2>
 * <ul>
 *   <li>{@code getFieldHolder()}：<b>不覆写</b>。本类<b>不声明任何 {@code @Persisted}/{@code @DescSynced} 字段</b>，
 *       所以父类的 holder（{@code MutableRecipesLogic.MANAGED_FIELD_HOLDER}）就是正确的字段集合。
 *       上游同款先例：{@code ForgeOfTheAntichrist$ForgeOfTheAntichristLogic} 同样不覆写它。
 *       （反过来，本类若将来加了同步字段，<b>必须</b>补一个自己的 holder，否则就是"编译过、不报错、字段永不同步"。）</li>
 *   <li>{@code calculateParallels()}：父类实现就是 {@code getMaxParallel() × getMultipleThreads()}
 *       + {@code calculateParallelsWithGreedyAllocation}，正是我们要的形状（见上面「同形」一节）。</li>
 *   <li>{@code checkRecipe()}：父类已含 {@code euTier <= machine.getTier()} 与条件检查；
 *       主机的 {@code getMaxVoltage() = Long.MAX_VALUE} ⇒ {@code tier = 29} ⇒ 电压闸门恒过。</li>
 * </ul>
 *
 * <h2>已知的残余风险（只能实机验证，本轮禁止启动游戏）</h2>
 * ① {@code ParallelData} 的贪心分配<b>不做输出空间钳制</b>（它只调
 * {@code IParallelLogic.getMaxParallel}，不调 {@code getMinParallel}）
 * ⇒ 并行数只由"实际可用的输入物品量"决定。这是<b>引擎自带</b>的行为，本工程不改它
 * （改了就是自造行为，且 gtladditions 自己的机器都跑在这条路径上）。
 * ② {@code buildNormalRecipe} 内部把 duration 定为 {@code round(max(totalEu/maxEUt, 20))}
 * ⇒ 本类随后用 N6 的<b>下限</b>把它重新写成 {@code T = max(1, dx, limitedDuration)}（A 口径，见本类 buildFinalNormalRecipe）。
 *
 * <p>🔴 <b>③ 那一句里的 {@code 20} 是【引擎自己硬编码的字面量】，不是我们的「配方最短耗时」</b>
 * （2026-09-21 追加核实的结论，证据见 {@code [字节码]}）：
 * <pre>
 *   MutableRecipesLogic.buildFinalNormalRecipe 字节码：
 *       457: bipush 20                         ← 字面量 20，直接当 buildNormalRecipe 的第 5 个实参
 *       459: invokevirtual RecipeCalculationHelper.buildNormalRecipe:(Ljava/util/List;Ljava/util/List;DJI)…
 *   且 MutableRecipesLogic 的整个常量池里
 *       getLimitedDuration / setLimitedDuration / LimitedDuration / IGTLAddMultiRecipeMachine 命中全为 0
 *   ⇒ 【引擎根本不认识侧栏那个旋钮】，我们从没把 limitedDuration 传进引擎。
 *   ⚠️ 对照（别混淆）：RecipeCalculationHelper.buildNormalRecipe 的调用点还有
 *      GTLAddMultipleRecipesLogic —— 那一处传的是真值
 *      （字节码 443-446: getfield limited → IGTLAddMultiRecipeMachine.getLimitedDuration() → 该 buildNormalRecipe）。
 *      本工程走的是 MutableRecipesLogic，【不是】那一个类。
 * </pre>
 * <p>⇒ <b>由此带来的副作用：曾经不守恒，已按队长 2026-09-21 裁决（选「甲」）修好</b>
 * <pre>
 *   问题：引擎保证 EUt_引擎 × duration_引擎 ≈ totalEu；而 N6 只把 duration 改成 limitedDuration、
 *        不改 EUt ⇒ 只有 limitedDuration == duration_引擎 时才守恒。
 *        常见支路 dx ≤ 20 下 duration_引擎 = 20 ⇒ 侧栏 ≠ 20 时每轮总耗能 = totalEu × (侧栏/20)
 *        （侧栏 50 ⇒ 2.5 倍；侧栏 200 ⇒ 10 倍）。
 *   修法（甲）：N6 定完时长后按 duration_引擎 / limitedDuration 反缩放 EUt ——
 *        落在 PrimordialRecipeEffects#rescaleEnergyForIdentityDuration，**只在本类调用**
 *        （原生 recipeModifier 链没有"引擎时长"概念，缩了就是错的 ⇒ 共用方法一字未改）。
 *        ⛔ **【2026-09-22 订正 · 旧句照留，两处】**：
 *        ① 方法已改名为 **{@code rescaleEnergyForDuration}**，且**分母由 {@code limitedDuration} 改成
 *           {@code targetDuration}（= T = max(1, dx, L)，A 口径）** —— 因为"N6 恒等"已被 A 口径取代，
 *           {@code T ≠ L} 成为常态，分母仍用 L 会让总能量差 {@code T/L} 倍（静默失效）。
 *        ② 「共用方法一字未改」**已作废** —— 本轮给 {@code applyHostTailEffects} 加了实参，
 *           **两条路径同步演进**，不再是"一边不动"。
 *   ⇒ 现在：EUt × limitedDuration == EUt_引擎 × duration_引擎（**≈ totalEu**，差值只剩
 *        引擎自带的取整：EUt_引擎 = (long)(totalEu/20) 是截断、duration_引擎 = round(dx) 是四舍五入）。
 *   ⚠️ 「默认档逐值一致」的精确形式见 buildFinalNormalRecipe 里的注释 ③：
 *        **只在 duration_引擎 == limitedDuration 时**原样返回；dx > 20 支路（duration_引擎 = dx > 20）
 *        即使侧栏 = 20 也会按 dx/20 > 1 抬高 EUt —— 那正是把守恒补回来的地方，不是 bug。
 * </pre>
 */
public class PrimordialEngineRecipeLogic extends MutableRecipesLogic<PrimordialOmegaEngineMachine> {

    /** 一次性日志闸门：证明"配方真的由本引擎装配过"，而不是靠推断。 */
    private boolean shanhai$engineAnnounced;

    public PrimordialEngineRecipeLogic(PrimordialOmegaEngineMachine machine) {
        super(machine);
        // 🔴 引擎开关本身；理由见类注释（不写这一行 = 换了对象但没换引擎）。
        // setUseMultipleRecipes 是 MutableRecipesLogic 的 public final 方法，可以直接调。
        setUseMultipleRecipes(true);
    }

    // ═══════════════════════════════════════════════════════════════════════════════════
    //  (2026-10-25 T4) 「额外挂载槽 ×3」条件闸门 —— 主机侧【此前完全没有】的那一道
    //
    //  用户原话（逐字）：「给原始终焉引擎也加上 3 个额外挂件槽，只不过它只是给主机自己用的，
    //  只需要放 1 个」
    //
    //  🔴 为什么要覆写 checkRecipe（而不是别的地方）
    //    javap -p 实证（jar: libs\gtladditions-3.2.8Custom-fix2.jar，
    //    MutableRecipesLogic.class 的常量池原文）：
    //        protected boolean checkRecipe(com.gregtechceu.gtceu.api.recipe.GTRecipe);
    //    —— protected、非 final、非 static ⇒ 官方接缝。它内部的判据顺序（javap -c 逐条）：
    //        matchRecipe(machine, recipe) → IGTRecipe.getEuTier() > machine.getTier()
    //        → recipe.checkConditions(this) → recipeCheck 谓词
    //    ⇒ 它是"这条配方能不能开工"的【唯一收口】；插在这里，三种结果（放行 / 被槽拦下 /
    //      由槽满足了条件）都能定，而且不需要动 gtladditions 的 MutableRecipesLogic（那是别人的类）。
    //
    //  🔴 形状【逐字照抄】GuixuVisionCoreRecipeLogic#checkRecipe（:91-127，已验收）
    //    ① 没有任何需求被槽满足 ⇒ 原样 super（绝大多数配方走这条，行为一个字节都不变）；
    //    ② allowed == false ⇒ return false；
    //    ③ 需求全被别的条件满足（satisfied 为空）⇒ 原样 super；
    //    ④ 否则自己复刻父类那三条，只把最后一条换成"槽也算数"的那一版。
    //    ⚠️ 第 ④ 步里那两条（matchRecipe / 电压）是【照抄】而不是"省略"：
    //       少一条 = 比上游更松 = 静默放水（归墟那支的注释已记过同一句话）。
    //
    //  🔴 与模块侧的关系：**模块那条线一行都不改**（PrimordialModuleRecipeLogic 未触碰）——
    //    模块的闸门在它自己的 checkRecipe 里，判定核同一个（ShanhaiExtraMountGate），
    //    阈值由 6 参重载把 ShanhaiHeatGate.REQUIRED_COUNT（64）当【热力】阈值传进去；
    //    🔴 2026-11-01：那个 64 只对热力两条（ebf_temp / SCTier）有效，其余四类恒 1
    //    （唯一判据 ShanhaiHeatGate#requiredFor；用户原话「我没有给模块设置 64 个的门槛」）。
    //
    //  ⚠️ 主机基类没实现 IRecipeStatus（与归墟同一处境）⇒ 被槽拦下时【只能】落一行可 grep 的日志，
    //    Jade / GUI 上看不到这一行。宁可缺，不可假：这里不假装它显示了。
    // ═══════════════════════════════════════════════════════════════════════════════════

    /** 主机侧闸门的日志前缀（与归墟那支的 {@code [SHANHAI-HOSTGATE]} 分开，两台机器的日志一眼分清）。 */
    public static final String EXTRA_MOUNT_PREFIX = "[SHANHAI-HOSTMOUNT]";

    /** 已报过的读数（只报一次，避免每次找配方刷屏；与模块/归墟同一条纪律）。 */
    private static final Set<String> EXTRA_MOUNT_LOGGED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * <b>能不能开工</b> —— 父类那三条之间插入本机的「额外挂载槽 ×3」闸门（见上面那节注释）。
     *
     * <p>本机（原始终焉引擎）的阈值走 {@link PrimordialOmegaEngineMachine#extraMountRequiredCount()}：
     * 主机 = {@code ShanhaiHeatGate.HOST_REQUIRED_COUNT}（1），归墟覆写成 64。
     */
    @Override
    protected boolean checkRecipe(@NotNull GTRecipe recipe) {
        final PrimordialOmegaEngineMachine machine = getMachine();
        final GTRecipeType type = recipe.recipeType != null ? recipe.recipeType : machine.getRecipeType();
        final boolean heatReachable = type != null
                && ShanhaiHeatGate.isGated(type.registryName.toString())
                && machine.canUseExtraMountAsHeatSource();
        // 判定核：ShanhaiExtraMountGate → ShanhaiHeatGate#evaluate（与模块 / 归墟同一份实现）
        // 第 6 参 null = 【没有第二个供源】：主机这 3 格只给主机自己用（用户 2026-10-25 原话
        // 「它只是给主机自己用的」）⇒ 不走"模块 ∪ 主机"那条并集路，也【不实现】
        // ShanhaiHostMountSource（模块永远拿不到本机这 3 格，模块侧一行都不用改）。
        final ShanhaiHeatGate.Outcome outcome = ShanhaiExtraMountGate.evaluate(
                recipe, type, heatReachable, this, machine.getExtraMountContents(), null,
                machine.extraMountRequiredCount()).outcome();

        if (outcome.needs.isEmpty() && outcome.satisfied.isEmpty()) {
            // 这条配方对"额外条件"一个字都不要求 ⇒ 与今天逐字相同（连日志都不打）
            return super.checkRecipe(recipe);
        }
        shanhai$logExtraMountGate(type, outcome, heatReachable);

        if (!outcome.allowed) {
            shanhai$logExtraMountDeny(outcome);
            return false;
        }
        if (outcome.satisfied.isEmpty()) {
            return super.checkRecipe(recipe);
        }

        // ── 有需求被槽满足 ⇒ 复刻父类那三条（只把最后一条换成"槽也算数"的那一版） ──
        if (!RecipeRunnerHelper.matchRecipe((IRecipeCapabilityHolder) machine, recipe)) {
            return false;
        }
        if (IGTRecipe.of(recipe).getEuTier() > machine.getTier()) {
            // 与父类同一条判据（本机 getMaxVoltage 是 Long.MAX_VALUE，实际不会命中；
            // 留着是为了"复刻"而不是"少一条"——缺一条就是比上游更松，属于静默放水）。
            return false;
        }
        return ShanhaiExtraMountGate.conditionsPass(recipe, this, outcome);
    }

    /** 闸门的读数行（哪台机器 / 配方类型 / 热力可达 / 需求 / 判定）。没有需求 ⇒ 一个字都不打。 */
    private void shanhai$logExtraMountGate(@Nullable GTRecipeType type,
                                           @NotNull ShanhaiHeatGate.Outcome o,
                                           boolean heatReachable) {
        final String key = "gate|" + o.deny + "|" + o.describe();
        if (EXTRA_MOUNT_LOGGED.size() > 128 || !EXTRA_MOUNT_LOGGED.add(key)) {
            return;
        }
        final PrimordialOmegaEngineMachine machine = getMachine();
        ShanhaiMod.LOGGER.info("{} 机器={}（{}） 配方类型={} 热力可达={} 三格={} 阈值={} {}",
                EXTRA_MOUNT_PREFIX,
                machine.getBlockState().getBlock(),
                machine.getPos(),
                type == null ? "-" : type.registryName,
                heatReachable,
                machine.describeExtraMounts(),
                machine.extraMountRequiredCount(),
                o.describe());
    }

    /** 被槽拦下：一行可 grep 的日志 ＋ 一行<b>只给日志</b>的原因（见上面那节注释的"宁可缺，不可假"）。 */
    private void shanhai$logExtraMountDeny(@NotNull ShanhaiHeatGate.Outcome o) {
        final PrimordialOmegaEngineMachine machine = getMachine();
        final Component reason = ShanhaiExtraMountGate.denyReason(
                o, machine.getExtraMountStacks(), machine.extraMountRequiredCount());
        // 🆕 2026-11-01：同一条原因也交给【我们自己的】Jade 通道（用户在抬头上要看到它）。
        shanhai$recordIdleReason(reason);
        final String key = "deny|" + o.deny + "|" + o.describe();
        if (EXTRA_MOUNT_LOGGED.size() > 128 || !EXTRA_MOUNT_LOGGED.add(key)) {
            return;
        }
        ShanhaiMod.LOGGER.info("{} 配方被额外挂载槽拦下 机器={} 阈值={} 原因={} {}",
                EXTRA_MOUNT_PREFIX, machine.getPos(), machine.extraMountRequiredCount(),
                reason == null ? "(无文案)" : reason.getString(),
                o.describe());
    }

    // ═══════════════ 🆕「为什么没跑」——【我们自己的】Jade 通道（2026-11-01） ═══════════════
    //
    //  用户原话（逐字）：「主要是它现在 jade 都没有写出机器不工作的原因」
    //
    //  🔴 主机这一脉的处境与模块不同：主机基类【没实现】gtlcore 的 IRecipeStatus
    //     ⇒ 上游那条 reason 行对主机根本不存在（见本文件上面那节注释）。
    //     所以这里不是"再补一条"，而是主机侧【唯一】能在 Jade 上看到原因的通道。
    //
    //  数据落点 = PrimordialOmegaEngineMachine#shanhaiIdleReason（服务端权威），
    //  显示端 = ShanhaiStellarJadePlugin#ReasonProvider（本工程既有 IServerDataProvider 通道）。
    //  判定/清空/日志格式的唯一一份 = ShanhaiIdleReason（纯 JDK、可离线跑 selfTest）。

    /** 本轮扫描里「为什么没跑」（{@code null} ＝ 这一轮没有原因）。 */
    @Nullable
    private Component shanhai$pendingIdleReason;

    /** 记下这一轮的原因（{@code null} ＝ 明确置空；子类拦截路径也可以调它）。 */
    protected void shanhai$recordIdleReason(@Nullable Component reason) {
        if (reason != null) {
            shanhai$pendingIdleReason = reason;
        }
    }

    /**
     * 🔴 <b>每轮扫描发布一次</b>（包含"这一轮没算出原因"的情况）——
     * 「清空」就是靠这次调用兑现的，不是靠某个事件。
     */
    @Override
    public void findAndHandleRecipe() {
        shanhai$pendingIdleReason = null;
        super.findAndHandleRecipe();
        final RecipeLogic.Status status = getStatus();
        // WAITING（有配方但在等电 / 等输出）不算"没跑"：那种情况的"为什么在等"由上游
        // work_reason 那一行负责，本通道【刻意不重复】它（否则抬头上同一条信息出现两次）。
        final boolean running = status == RecipeLogic.Status.WORKING
                || status == RecipeLogic.Status.WAITING
                || getLastRecipe() != null;
        getMachine().shanhaiPublishIdleReason(shanhai$pendingIdleReason, running);
    }

    /**
     * 跨配方线程数（N4 的倍数项）。
     *
     * <p>父类实现是 {@code getMachine().getAdditionalThread() > 0 ? … : 1}，而
     * {@code PrimordialOmegaEngineMachine.getAdditionalThread()} 返回的正是 {@link PrimordialOmegaEngineMachine#MAX_PARALLEL}。
     *
     * <h2>🔴🔴 2026-09-22 改判：本方法由 {@code MAX_PARALLEL}（2^30）改成 {@code 1}</h2>
     * ⛔ <b>旧实现（作废，原文照留）</b>：
     * <pre>
     *     {@code @Override public int getMultipleThreads() { return PrimordialOmegaEngineMachine.MAX_PARALLEL; }}
     * </pre>
     * <b>作废原因 —— 那条 B×E 裸乘法【真的发生了，不是理论问题】</b>：
     * <pre>
     *   父类：{@code long totalParallel = (long) this.getMachine().getMaxParallel() * this.getMultipleThreads();}
     *   实测取值：{@code getMaxParallel()} = 2^30（{@code MAX_PARALLEL}）
     *             {@code getMultipleThreads()} = 2^30（旧实现）
     *   ⇒ {@code totalParallel} = 2^60 = 1152921504606846976
     * </pre>
     * 这个数<b>大到没有约束力</b> —— 用户规格写的是「并行上限: 2^30（无限挡；**实际并行由输入量与输出空间决定**）」，
     * 而 {@code 2^60} 把一个**本该由输入量/输出空间决定的量**变成了"几乎无限"，
     * 于是引擎的贪心分配<b>只剩输入量一个边界</b>（这正是交付报告里那句「不再受电压 / 输出空间钳制」）。
     *
     * <h2>为什么改成 1 而不是"在 calculateParallels() 里钳一下"</h2>
     * <ul>
     *   <li>父类的乘积里，{@code getMaxParallel()} 是<b>机器侧</b>的值（= 2^30，就是用户规格的"并行上限"，
     *       <b>不能改</b>）；<b>本方法是我们唯一能改、且语义正确的那一半</b>。</li>
     *   <li>改成 1 之后：{@code totalParallel = 2^30 × 1 = 2^30} —— <b>正好等于用户规格的"并行上限 2^30"</b>，
     *       且<b>结构性不可能溢出</b>（一个因子恒为 1）。</li>
     *   <li>🔴 <b>为什么不重写 {@code calculateParallels()}</b>：父类的实现是
     *       {@code calculateParallelsWithGreedyAllocation(recipes, totalParallel, machine, &lt;父类的私有 lambda&gt;)}
     *       —— 那个 lambda 是<b>父类私有</b>的，自己重写就必须把上游的"查表 + 贪心分配 + 输入扣减"
     *       整套抄一遍 ⇒ <b>抄出来的第二份实现正是本工程最忌讳的漂移源</b>。
     *       ⇒ <b>只改一个乘法因子，不碰上游流程。</b></li>
     * </ul>
     *
     * <h2>⚠️ 诚实边界：本方法只解决"上限没有约束力"，【没有】补回"输出空间钳制"</h2>
     * ⛔⛔ <b>【2026-09-22 订正 · 上面这个标题与下面那段"仍是待办"已作废，原文照留（勿删）】</b>
     * <p>🔴 <b>现况：「输出空间钳制」已经实现（不是待办）</b> —— 落在本类的
     * {@code protected LongLongPair calculateParallel(IRecipeLogicMachine, GTRecipe, long)} 覆写里
     * （见本文件下方的「🔴 输出空间钳制（2026-09-22 新增）」一节）：它调用
     * {@code ParallelLogic.limitByOutputMerging(...)} 一次拿到①输出空间上限②饱和，
     * 且 gtlcore 的 {@code ParallelLogicMixin} 已覆写该方法 —— 即"旧路径按输出空间钳制"的本体。
     * ⇒ <b>本方法（{@code getMultipleThreads()}）现在的职责只是"线程数照伪神填 128"；
     * 真正让并行数收敛的是 {@code calculateParallel(...)} 的输出空间钳制 + 输入量边界。</b>
     * <p>⚠️ <b>为什么会留这处矛盾</b>：标题与下面那段写于"先只把上限修回 2^30"的那半轮，
     * {@code calculateParallel} 覆写是同一轮稍后补上的；<b>旧句当时为真、现在是错的</b>，
     * 按本工程「作废项一律保留原文 + 注明」的规矩，<b>不改写、只追加本订正</b>。
     * <p>⛔ <b>【以下为 2026-09-22 订正之前的原文，逐字保留、不再生效】</b>：
     * <b>已查到的现成入口</b>（不是自己发明）：
     * {@code com.gregtechceu.gtceu.api.recipe.modifier.ParallelLogic.limitByOutputMerging(
     * GTRecipe, IRecipeCapabilityHolder, int, Predicate&lt;RecipeCapability&lt;?&gt;&gt;)}，
     * 且 gtlcore 用 {@code ParallelLogicMixin} 覆写了它 —— <b>那就是旧路径"按输出空间钳制"的本体</b>。
     * <p>🔴 <b>我没有把它接进来</b>（见交付报告）：接线需要先确认那个 {@code Predicate} 的实参，
     * 而<b>猜错谓词 = 静默改变行为</b>（本工程最忌）。⇒ <b>本方法交付的是"上限回归 2^30"，
     * "输出空间钳制"仍是待办</b>，并由 {@link #getRecipe()} 的探针在下次实机时判定它是否就是真凶。
     * <p>🔴 <b>【订正原文结束】</b>
     *
     * <p>🔴 与 {@code getMaxParallel()} 一起构成父类的
     * {@code totalParallel = getMaxParallel() × getMultipleThreads()} ⇒ 现在恒为 {@code 2^30}。
     */
    @Override
    public int getMultipleThreads() {
        // ⛔⛔ 【2026-09-22 作废，原文留档】旧实现 → 新实现（用户裁决「照伪神填 + 显示真实数值」）
        //   ⛔ 旧原文（作废）：
        //       // 🔴 1 = 不放大：让总并行预算 = 机器上限本身（2^30），恢复用户规格「并行上限 2^30」。
        //       //    旧值 PrimordialOmegaEngineMachine.MAX_PARALLEL（2^30）已作废，理由见本方法 javadoc。
        //       return 1;
        //   ⛔ 作废原因：用户裁决**照伪神（FOTC）填写**线程数。伪神祖先 GTLAddMultipleRecipesLogic 的
        //      原文就是 `Ints.saturatedCast(128L + getAdditionalThread())`；
        //      而**前提也要一起照**（只抄公式不抄前提会得到 1073741952，那不是伪神的值）⇒
        //      `PrimordialOmegaEngineMachine.getAdditionalThread()` 已同步回上游默认值 `0`
        //      ⇒ 本式结果 = **128**（与伪神一致）。
        //   ✅ 乘积饱和：本式的返回值是 int，父类 `totalParallel = (long) getMaxParallel() * getMultipleThreads()`
        //      是 long×int ⇒ **不会回绕**；{@code Ints.saturatedCast} 保证"128 + 附加"本身不溢出。
        //      2^31-1 × 128 ≈ 2.75e11 < Long.MAX_VALUE ⇒ **本处不需要额外的 Math.max(0L, …)**
        //      （真正让并行数收敛的是本类的 `calculateParallel(...)` 输出空间钳制 + 输入量边界）。
        //   🔴 2026-10-02 第五轮：本式【搬进纯核】—— 现在有两个读者必须在同一 tick 内逐位同值：
        //      ① 本方法（父类拿它乘预算）；② PrimordialOmegaEngineMachine#getEnergyCapThreads()
        //      （接口层拿它做「电上限 ÷ T」）。两处各写一遍 ⇒ 预算 = min(本机上限, 电上限÷T₁) × T₂，
        //      T₂ > T₁ 时会 > 电上限 ⇒ 总耗电超 P。⇒ 唯一实现是
        //      ShanhaiParallelBudget#crossRecipeThreadsForHost(int, int)。
        //      数值【逐位不变】：Ints.saturatedCast(128L + x) 与纯核那支 saturatedCast 在 int 域内同值
        //      （纯核不用 Guava 是因为它必须能被一个裸 javac 编译，见那个类的注释）。
        return ShanhaiParallelBudget.crossRecipeThreadsForHost(
                BASE_THREADS, getMachine().getAdditionalThread());
    }

    /**
     * <b>主机的跨配方线程基数</b>（照伪神 FOTC 填的 128）。
     *
     * <p>🔴 <b>2026-09-25（任务 A）：从 {@link #getMultipleThreads()} 里那句 {@code 128L} 提出来</b>，
     * 唯一目的是让主机的<b>物品 tooltip</b>（{@code ShanhaiMachines} 的 {@code .tooltips(...)}）
     * 与<b>真正参与运算</b>的那个数同源。
     * <p>不改行为：{@code 128L + x} 与 {@code (long) BASE_THREADS + x} 在 {@code BASE_THREADS == 128} 时
     * 逐位等价（{@code Ints.saturatedCast} 的入参类型仍是 {@code long}）。
     * <p>提出来的理由是本工程的一条硬账：**两处各自硬编码同一个数，迟早会漂移**，
     * 而漂移的表现是"tooltip 说 128、Jade 说别的"——正好落在「活的界面上不许放假数据」这条红线上。
     */
    public static final int BASE_THREADS = 128;

    /**
     * 🔴 <b>2026-09-26：把主机的并行预算接回 long（用户原话「把主机的并行也改成 long.max」）。</b>
     *
     * <h2>病根</h2>
     * 父类 {@code MutableRecipesLogic.calculateParallels()} 的预算是
     * {@code (long) getMaxParallel() * getMultipleThreads()}，第一个因子是
     * <b>gtlcore {@code ParallelMachine} 的 int 方法</b>
     * ⇒ 主机永远拿不到 {@link PrimordialOmegaEngineMachine#MAX_PARALLEL}（{@code Long.MAX_VALUE}）。
     *
     * <h2>修法（与模块侧同一条纪律，逐条对齐）</h2>
     * <pre>
     *   ⛔ 2026-09-26 那版（作废，原文留档）：
     *      ① 预算 = saturatedMultiply(getMachine().getRecipeLogicMaxParallel(), getMultipleThreads())
     *         —— {@code Long.MAX × 128 ⇒ Long.MAX}（饱和，不回绕）；
     *   ✅ 现行（2026-11 · 照伪神 · 用户拍板）：
     *      ① 预算 = host.perRecipeParallelBudget() —— 自动档直接 {@code Long.MAX_VALUE}，
     *         <b>不乘跨配方线程</b>（唯一算式在 {@code ShanhaiParallelDiag#perRecipeBudget}）；
     *   ② 分配算法复用上游那一份的 long 版（{@link PrimordialRecipeEffects#greedyAllocateWithLongLimit}）；
     *   ③ 🔴 <b>预算 ≤ Integer.MAX_VALUE 时原样走父类</b>（那条路上的字节码逐字不变）。
     * </pre>
     *
     * <h2>⛔ 2026-11 订正：本节「诚实边界」已被本轮拆掉（原文留档）</h2>
     * <pre>
     *   ⛔ 旧原文（作废）：
     *      主机的 calculateParallel 覆写里还压着一条 int 形状的输出空间钳制
     *      （ParallelLogic.limitByOutputMerging 是 gtceu 的 int API，gtlcore 的 ParallelLogicMixin
     *       只 @Overwrite 了实现、没改签名）⇒ 主机实际分配出去的并行仍然 ≤ 2147483647。
     * </pre>
     * ✅ <b>现行</b>：{@code calculateParallel} 里按 {@code inputLimited} 分两支 ——
     * {@code ≤ Integer.MAX_VALUE} 时仍调用上游 int 版（<b>老路径逐位不变</b>），
     * {@code > Integer.MAX_VALUE} 时改走
     * {@link PrimordialRecipeEffects#limitByOutputMergingLong}（gtlcore 实现的 long 孪生）
     * ⇒ <b>实际并行可以超过 21 亿</b>（用户口径「可以到 9.22e 的那种」）。
     * <p>⚠️ 仍存在的 int 天花板（只这两处，都写在报告 §8 里）：
     * ① <b>带 {@code tickOutputs} 的配方</b> —— 那一段只有 {@code RecipeCapability#limitParallel(...,int):int}；
     * ② {@code GTRecipe.parallels}（int 镜像字段，由 {@code setRealParallels} 饱和写入，只影响显示/概率）。
     */
    @Override
    protected @Nullable ParallelData calculateParallels() {
        // 🔴 2026-10-02 第十轮：「本轮」= 「同一轮两次取候选是否同集合」探针的【观察窗】
        //    （与模块侧 PrimordialModuleRecipeLogic#calculateParallels() 逐字同源）。
        //    主机侧同样会取候选两次：① shanhai$updatePowerParallelCap() 算电上限时一次；
        //    ② 分配并行时一次（本方法自己调的那一句 / 父类 MutableRecipesLogic#calculateParallels()
        //      里那一句 invokevirtual lookupRecipeSet()）。
        //    ⚠️ 主机侧的候选集【不截断】（= 该配方类型下全部可跑配方，可能几百条）⇒
        //       "两次是不是同一个集合"在这里更值得盯：一次顺序漂移就能让 k最贵 漏掉最贵那条。
        //    🔴 2026-10-02 第十一轮：finally 里顺便把【累计值心跳】打到日志
        //       （首次必打、之后每 5 分钟最多一行，与模块侧共用同一个间隔计时器 ⇒ 全局
        //       每 5 分钟最多一行，不会因为"两侧各打一行"翻倍）。
        CandidateSetConsistency.beginRound();
        try {
            return shanhai$calculateParallelsInRound();
        } finally {
            CandidateSetConsistency.endRound(ShanhaiMod.LOGGER::info);
        }
    }

    /** {@link #calculateParallels()} 的本体；拆出来只为让观察窗用一个 try/finally 包住全部 return 口。 */
    private @Nullable ParallelData shanhai$calculateParallelsInRound() {
        final PrimordialOmegaEngineMachine host = getMachine();
        // 🔴 2026-10-02「电力自动」：先算并写回电力上限，再读预算 ——
        //    host.getRecipeLogicMaxParallel() → getEffectiveParallel() → applyEnergyCap() 读的是它。
        //    开关关着时本调用【立刻返回且一次 lookup 都不做】⇒ 与改动前同开销、同结果。
        shanhai$updatePowerParallelCap();
        // 🔴🔴 2026-10-02 第五轮（用户裁决 ①「改，让它真生效」）：那个 ÷T 已经【不靠这一行生效了】。
        //    ÷T 落在【接口层】= ParallelOverrideMachine#applyEnergyCap → getMaxParallel()，
        //    而下面那句 `limit <= Integer.MAX_VALUE ⇒ return super.calculateParallels()` 里，
        //    父类【读的就是 getMaxParallel()】（字节码原文：checkcast ParallelMachine;
        //    invokeinterface getMaxParallel:()I; i2l; getMultipleThreads:()i2l; lmul;
        //    见 temp/autoparallel-fix4/javap-MutableRecipesLogic.txt）⇒
        //    **"退回父类"不但没关系，它算出来的正是我们要的值**：
        //       父类预算 = min(本机上限, floor(电上限÷T)) × T ≤ 电上限 = P ÷ k ⇒ 总耗电 ≤ P。
        //    ⛔ 上一轮那句「≤ 2^31 时走 super ⇒ 那条路上"电上限 ÷ T"尚未生效，待裁」【已作废】。
        //    ⚠️ 本行的 limit 与父类那条路【现在逐位同值】（都是 每线程上限 × T）——
        //       改动前两者差 T 倍（本轮修掉的正是这件事）。判据断言这条恒等式。
        // 🔴 2026-10-02 第十一轮（用户实机 bug）：入参从 getEnergyParallel() 改成 energyCapForBudget()
        //    —— 与模块侧逐字同源：能源仓那头无限（创造模式能源仓 / 无线电网输入终端）时返回
        //    ENERGY_CAP_NONE（= 不限制）⇒ 本方法退回「本机上限 × T」，与「电力自动关着」逐位同值。
        //
        // 🔴🔴 2026-11（本轮 · 用户拍板「照伪神」）：本行从 parallelBudget(本机上限, 电上限, T) 改成
        //    **每配方预算 = Long.MAX_VALUE，且不再乘跨配方线程 T**。理由是伪神的写法：
        //    [字节码] ForgeOfTheAntichrist$…Logic#calculateParallels
        //        170: ldc2_w #162  // long 9223372036854775807l
        //        194: invokestatic access$getMaxParallel(this, recipe, Long.MAX_VALUE)
        //    ⇒ 它绕开了 `(long) getMaxParallel() * getMultipleThreads()` 这条乘法，
        //      所以"并行 × 线程"根本不存在 ⇒ 也就没有溢出这件事。
        //    ⚠️ T 仍然保持 128（getMultipleThreads() 一个字没改），它只用于别处
        //      （÷T 的电上限口径、Jade / 面板显示），**不进这条预算乘法**。
        //    ⚠️ 电上限 / 玩家覆盖值 / long 溢出安全夹仍照旧生效 —— 算术全在纯核
        //      ShanhaiParallelDiag#perRecipeBudget（离线判据驱动同一份字节码）。
        //    ⚠️ <b>诚实边界</b>：预算 ≤ Integer.MAX_VALUE 时本方法仍【原样走父类】
        //      （硬约束：≤ int 的老路径逐位不变）⇒ 那一档父类自己算的
        //      `(long) getMaxParallel() × T` 才是真值，本行算出的 limit 只用来"选分支"。
        //      自动档（本机上限 = Long.MAX）在 【∞ 电源】与【有限电上限】两种情形下
        //      都 > int（∞ ⇒ Long.MAX；有限 ⇒ min(…, 电上限)，而电上限要 > 2.1e9 才有意义）⇒ 走 long 分支。
        final long limit = host.perRecipeParallelBudget();
        if (limit <= (long) Integer.MAX_VALUE) {
            return super.calculateParallels();
        }
        return PrimordialRecipeEffects.greedyAllocateWithLongLimit(
                lookupRecipeSet(), limit, host,
                (recipe, remain) -> calculateParallel(host, recipe, remain));
    }

    /**
     * 证据行 {@code [SHANHAI-CROSSTYPE]} 的限流状态：上一次落盘的毫秒与形态串。
     *
     * <p>⚠️ 这两个是<b>实例</b>字段（每个 {@code RecipeLogic} 实例属于一台机器）⇒ 天然做到了
     * 「<b>同一台机器</b> 5 秒内最多一行」，不需要任何静态表。
     * 语义与模块侧 {@code PrimordialModuleRecipeLogic#shanhai$logCrossType} 逐条相同：
     * 同形不重复打 ＋ 5 秒窗口内该机器的任何一行都不打（形态变了也等窗口过去）。
     */
    private long shanhai$lastCrossTypeLogMillis;

    /** 上一次落盘的形态串；{@code null} = 还没打过（见上一条字段的说明）。 */
    @Nullable
    private String shanhai$lastCrossTypeShape;

    /**
     * <b>取本轮候选</b> —— 本类唯一的候选集出口；两条路只差"从哪里取"。
     *
     * <p>🔴 <b>路 A（2026-10-25 新增）：主机授予跨配方种类并行时，取全部声明类型的并集。</b>
     * 判据 {@code grantsCrossTypeParallel() && !isLock()}；形制照抄模块侧已跑通的那套
     * （{@code PrimordialModuleRecipeLogic#shanhai$lookupCrossTypeSet}）：逐类型
     * {@code type.getLookup().getRecipeIterator(holder, this::checkRecipe)} 后取并集，
     * 返回<b>保序</b>的 {@link LinkedHashSet}。
     * <p>为什么必须补在"主机自己"这条路上：上游父类只按 {@code getRecipeType()}
     * （= {@code activeRecipeType} 那一个）取，而{@code grantsCrossTypeParallel()} 的调用点
     * 全在模块 / Jade / 样板搬运上，<b>没有一处</b>覆盖主机自己；归墟又故意摘掉了「机器模式」页
     * （玩家连切都切不了）⇒ 不补这一刀，归墟声明的 3 个配方类型里永远只有下标 0 那个会被检索。
     *
     * <p>🔴 <b>路 B（老路径，逐字未改）</b>：未授予 / 锁配方 ⇒ 原样 {@code super.lookupRecipeSet()}。
     * 老主机（原始终焉引擎）{@code grantsCrossTypeParallel() == false} ⇒ 行为一个字节都不变，
     * 连日志一行都不打。
     *
     * <p>🔴 <b>为什么这个覆写最早存在（2026-10-02 第十轮）</b>：运行期一致性探针
     * （{@link CandidateSetConsistency}）必须看到<b>每一次</b>取候选的结果 ——
     * {@code shanhai$updatePowerParallelCap()} 那次调用、本类自己那次调用、以及父类
     * {@code calculateParallels()} 内部那一句 {@code invokevirtual lookupRecipeSet()}
     * <b>全部</b>汇到这里 ⇒ "同一轮两次取候选是不是同一个集合"才有得比。
     * 观察窗之外（{@code isRoundActive() == false}）连字符串都不建。
     *
     * <p>⚠️ <b>与模块侧那份覆写的关键差别</b>：模块侧会<b>截断</b>（{@code ≤ threads} 条），
     * 本类<b>一条都不动</b>（主机不截断，见 {@code calculateParallels} 里那条注释）
     * ⇒ 并集把每个类型的全部候选都收进来，<b>不按线程数截</b>；要限份额属于分配层
     * （greedy / fair），不在候选层做。
     */
    @Override
    protected @NotNull Set<GTRecipe> lookupRecipeSet() {
        // ═════════ 2026-10-25（用户原话逐字：「它是跨配方种类并行，那就不需要选择」）═════════
        // 🔴 主机【自己】也要同时检索全部声明类型。
        //    上游 MutableRecipesLogic#lookupRecipeSet() 只按 machine.getRecipeType()（= activeRecipeType
        //    那一个）取；归墟视界枢核又故意摘掉了「机器模式」页（玩家连切都切不了）⇒ 若不在这里补，
        //    归墟声明的 3 个配方类型里永远只有下标 0 那个会被检索。授予钩子 grantsCrossTypeParallel()
        //    只覆盖「模块 / Jade / 样板搬运」，【没有一处】覆盖"主机自己"这条路。
        //
        // 形制【照抄】模块侧已跑通的那套（PrimordialModuleRecipeLogic#shanhai$lookupCrossTypeSet）：
        //   · 判定 = 主机授予 && !isLock()（锁配方时"玩家锁了哪条就是哪条"，与上游锁分支同义）；
        //   · 逐类型取 type.getLookup().getRecipeIterator(holder, this::checkRecipe) 并取【并集】；
        //   · this::checkRecipe 与父类 lookupRecipeSet 里 invokedynamic 捕获的是【同一个虚方法】
        //     （本类覆写了它：额外挂载槽闸门 → 电压闸门 → 配方条件）⇒ 不另写一份过滤，否则
        //     "父类认的"与"这里认的"会分叉，症状是"单类型能跑、跨类型跑不了"且无从解释；
        //   · 返回 LinkedHashSet（不是 ObjectOpenHashSet）：下游 buildFinalNormalRecipe 按
        //     getOriginRecipeList() 的顺序【逐条扣料】⇒ 集合顺序 = 玩家看到的扣料顺序。
        //     插入序 = ①getRecipeTypes() 数组序 ②类型内 getRecipeIterator 的真实序，两级都确定。
        //
        // ⚠️ 与模块侧【唯一】的刻意差异：主机【不截断】（见下方 calculateParallels 的注释
        //    "主机不截断"）⇒ 并集把每个类型的全部候选都收进来，一条都不丢，也不按线程数截。
        //    要限份额属于【分配层】（greedy/fair），不在候选层做。
        // ⚠️ 两处【一个字都没动】：activeRecipeType 字段与它的存档语义（老存档一个字节不变）、
        //    PrimordialRecipeEffects.greedyAllocateWithLongLimit。
        final PrimordialOmegaEngineMachine host = getMachine();
        final Set<GTRecipe> all;
        if (host != null && host.grantsCrossTypeParallel() && !isLock()) {
            final GTRecipeType[] types = host.getRecipeTypes();
            final LinkedHashSet<GTRecipe> picked = new LinkedHashSet<>();
            // 证据行 order=（贡献过候选的类型 id，按扫描序 ⇒ 与 getRecipeTypes() 下标序一致）
            final List<String> order = new ArrayList<>();
            // 证据行 scanned=（迭代器吐出的原始条数，含"同一 id 被两个类型重复注册"的那些）
            int scanned = 0;
            if (types != null) {
                for (GTRecipeType type : types) {
                    if (type == null) {
                        continue;   // 注册期 requireNoNullRecipeTypes 已挡，这里只是兜底
                    }
                    final Iterator<GTRecipe> it = type.getLookup()
                            .getRecipeIterator((IRecipeCapabilityHolder) host, this::checkRecipe);
                    int addedHere = 0;
                    while (it.hasNext()) {
                        final GTRecipe candidate = it.next();
                        scanned++;
                        // 同一个 id 可能被两个类型同时注册（GTRecipe.equals 比的是 id）⇒ 去重，
                        // 但【不去重扫描计数】：scanned 与 picked 的差就是判"有没有撞 id"的读数。
                        if (picked.add(candidate)) {
                            addedHere++;
                        }
                    }
                    if (addedHere > 0) {
                        order.add(type.registryName != null ? type.registryName.toString() : String.valueOf(type));
                    }
                }
            }
            // 兜底：并集为空 ⇒ 退回父类单类型的结果（宁可少跑，也不要返回空集让机器"装作没配方"）。
            all = picked.isEmpty() ? super.lookupRecipeSet() : picked;
            // ── 判据行：生效时一台机器 5 秒内最多一行；未生效时【一行都不打】（这一段只在分支内） ──
            final String shape = "types=" + (types == null ? 0 : types.length)
                    + " scanned=" + scanned + " picked=" + picked.size() + " order=" + String.join(",", order);
            final long now = System.currentTimeMillis();
            if (!shape.equals(shanhai$lastCrossTypeShape) && now - shanhai$lastCrossTypeLogMillis >= 5_000L) {
                shanhai$lastCrossTypeLogMillis = now;
                shanhai$lastCrossTypeShape = shape;
                try {
                    ShanhaiMod.LOGGER.info(
                            "[SHANHAI-CROSSTYPE] host={} on=true types={} scanned={} picked={} order={}",
                            host.getDefinition().getId(),
                            types == null ? 0 : types.length,
                            scanned,
                            picked.size(),
                            String.join(",", order));
                } catch (Throwable ignored) {
                    // 判据行永远不许把候选集带崩（与 shanhai$logWirelessTick 同一条纪律）
                }
            }
        } else {
            // ══════════ 未授予 / 锁配方 ⇒ 逐字走父类（老主机行为一个字节都不变） ══════════
            all = super.lookupRecipeSet();
        }
        if (CandidateSetConsistency.isRoundActive()) {
            final List<String> ids = new ArrayList<>(all.size());
            for (GTRecipe candidate : all) {
                ids.add(String.valueOf(candidate.id));
            }
            CandidateSetConsistency.observe("主机", String.valueOf(getMachine().getDefinition().getId()), ids,
                    ShanhaiMod.LOGGER::warn);
        }
        // 🆕 2026-11-29 概率场采样器（功能一）：额外挂载槽里有采样器 ⇒ 候选集整体换成
        //   "概率输入已删 / 概率产出拉满"的副本（原件一个字节都不动，见 ShanhaiFieldSamplerRecipes 的类注释）。
        //   ⚠️ 没放采样器时该方法【原样返回入参】（连副本/Set 都不建）⇒ 老主机行为逐位不变。
        //   ⚠️ 位置理由：候选集出口是"匹配阶段"的最后一步（checkRecipe 刚跑完、还没算并行、更没扣料）；
        //      下游 calculateParallel → multipleRecipe → getRecipeOutputChance → handleRecipeInput
        //      全部吃的是这里返回的副本。
        return com.shanhai.common.luck.ShanhaiFieldSamplerRecipes.rewriteCandidates(host, all);
    }

    // ═════════════════════ 🔴 电力自动（2026-10-02 新增 · 用户定方案） ═════════════════════

    /**
     * 🔴 <b>按「能源仓总功率 ÷ 每并行耗电」算本轮的能量上限，写回主机。</b>
     *
     * <p>算式、口径、时机与模块侧 {@code PrimordialModuleRecipeLogic#shanhai$updatePowerParallelCap()}
     * <b>逐条同源</b>（同一个 {@link ParallelPowerBudget}、同一个 {@link EnergyHatchPower}）——
     * 两侧只有"读哪个门控等级"这一处不同，那里各自与自己的 {@code buildFinal…} 同源。
     *
     * <p>⚠️ 主机侧的 {@code getEuMultiplier()} 与模块侧同源（都来自 {@code MutableRecipesLogic}），
     * 而 N5 系数取的是 {@code host.moduleSlotBonus()}（主机自己就是门控的持有者，没有"上游主机"这一步）。
     *
     * @return 本轮的能量上限；{@code 0} = 没有上限
     */
    private long shanhai$updatePowerParallelCap() {
        final PrimordialOmegaEngineMachine host = getMachine();
        if (!host.isPowerAutoParallel()) {
            return ParallelOverrideMachine.ENERGY_CAP_NONE;
        }
        try {
            final java.util.Set<GTRecipe> candidates = lookupRecipeSet();
            // 🔴🔴 2026-10-11 <b>口径修正（与模块侧逐字同源）</b>：
            //   电上限（= floor(P÷k)，【总并行】口径）的上限钳制必须也吃【总】口径的上限
            //   = 本机上限 × T；⛔ 改前传的是 host.getParallelOverrideCeiling()
            //   （= MAX_PARALLEL = 2^30，【每线程】口径，引擎父类会再 × T=128）
            //   ⇒ 主机侧同样把"每线程上限"当成了"总上限"（只是 2^30 很大，症状不如模块侧明显）。
            //   ⚠️ T = 1 时与改前逐位相同；∞ 能源仓那一档（isEnergyCapInfinite）不经过本行。
            final long ceiling = ShanhaiParallelBudget.totalParallelLimitFor(
                    host.getParallelOverrideCeiling(), getMultipleThreads());
            if (candidates.isEmpty()) {
                // 🔴 2026-10-02 第二轮：不再写一个裸的"没有上限"，而是把**原因**一起写下去
                //    （理由与模块侧那一处逐字相同，见 ParallelOverrideMachine.EnergyCapState 的注释）。
                host.setEnergyCap(ParallelOverrideMachine.EnergyCapState.NO_CANDIDATE,
                        ParallelOverrideMachine.ENERGY_CAP_NONE,
                        ParallelOverrideMachine.ENERGY_CAP_NONE);
                shanhai$logCapSkipped(host, "NO_CANDIDATE", "本轮没有可跑的候选配方");
                return ParallelOverrideMachine.ENERGY_CAP_NONE;
            }
            final double engineMultiplier = getEuMultiplier();
            final double n5Factor = PrimordialRecipeEffects.reductionFactor(host.moduleSlotBonus());
            long worstCostMilli = 0L;
            long firstEut = 0L;
            long worstEut = 0L;
            for (GTRecipe candidate : candidates) {
                final long eut = RecipeHelper.getInputEUt(candidate);
                if (firstEut == 0L) {
                    firstEut = eut;
                }
                // 🔴 2026-10-02 第七轮：改成【毫 EU/t】口径（不再中途 round）。
                //    旧写法 `Math.round(42 × 0.05) = 2` 就是用户那台「整机 688.13K > 仓 655,360」的真凶，
                //    理由与算式逐条见 ParallelPowerBudget#perParallelMilliCost 的 javadoc。
                // 🔴🔴 2026-10-02 第九轮（用户点名：「等一下，不同配方耗电是不同的，你不会取静态的数值了吧」）：
                //    候选【多条】时 k 取【最贵的那一条】—— 与模块侧逐字同源，唯一实现是
                //    ParallelPowerBudget#worstPerParallelMilliCost（本处不再自己写一遍 Math.max）。
                //    ⚠️ 主机侧的候选集【不截断】：上游 MutableRecipesLogic.lookupRecipeSet() 给的是
                //    这一配方类型下【全部】可跑配方 ⇒ 这里的 max 是"全部候选里最贵的一条"，
                //    比"这一轮真被摊到的那几条"更保守（只会少给并行，不会超功率）。
                //    ⚠️ worstEut 只给日志用（argmax 的可读性），【不参与任何算术】。
                final long previousWorst = worstCostMilli;
                worstCostMilli = ParallelPowerBudget.worstPerParallelMilliCost(
                        previousWorst, eut, engineMultiplier, n5Factor);
                if (worstCostMilli > previousWorst) {
                    worstEut = eut;
                }
            }
            final long totalPower = EnergyHatchPower.totalSteadyPowerPerTick(host);
            final long cap = ParallelPowerBudget.parallelFromPowerMilli(totalPower, worstCostMilli, ceiling);
            // 状态与数值【一次写下去】；判据 = ParallelOverrideMachine.classify（纯函数、唯一一份）。
            final ParallelOverrideMachine.EnergyCapState state =
                    ParallelOverrideMachine.classify(true, totalPower);
            host.setEnergyCap(state, cap, worstCostMilli);
            // 🔴 2026-10-02 第八轮修：这里上一版写的是 `worstCost`（残留的旧变量名，上一轮改名时的漏网）
            //    ⇒ **真实 javac 报"找不到符号"**（语义编译判据当场抓到）。本文件的编译期一直是坏的。
            shanhai$logPowerParallelCap(host, totalPower, firstEut, worstEut, worstCostMilli, cap, ceiling,
                    engineMultiplier, n5Factor, candidates.size());
            return cap;
        } catch (Throwable t) {
            // ⛔ 2026-10-02 第二轮订正：上一轮这里只打 `t.toString()` ⇒ 栈丢了、"为什么算不出"查不出来。
            ShanhaiMod.LOGGER.warn("[SHANHAI-POWER-PARALLEL] 主机电力上限计算失败，本轮不做电力限制"
                    + "（完整栈如下；状态已写成 ERROR，面板会显示「电上限异常」）：", t);
            host.setEnergyCap(ParallelOverrideMachine.EnergyCapState.ERROR,
                    ParallelOverrideMachine.ENERGY_CAP_NONE,
                    ParallelOverrideMachine.ENERGY_CAP_NONE);
            return ParallelOverrideMachine.ENERGY_CAP_NONE;
        }
    }

    /** 🔴 主机侧「这一轮为什么没算出电上限」的可 grep 证据行（同形只打一次）。理由同模块侧那一处。 */
    private static final java.util.Set<String> shanhai$capSkippedLogged =
            java.util.concurrent.ConcurrentHashMap.newKeySet();

    private void shanhai$logCapSkipped(PrimordialOmegaEngineMachine host, String code, String why) {
        if (shanhai$capSkippedLogged.size() > 256) {
            return;
        }
        final String signature = code + "|" + why + "|" + host.getDefinition().getId();
        if (!shanhai$capSkippedLogged.add(signature)) {
            return;
        }
        ShanhaiMod.LOGGER.info("[SHANHAI-POWER-PARALLEL] 主机「{}」（{}）：本轮**没有算出**电力上限（{}：{}）"
                        + " ⇒ 本轮不做电力限制（并行完全按原本口径：玩家填的上限 / MAX_PARALLEL）。",
                host.getDefinition().getId(), host.getPos(), code, why);
    }

    /** 已报过的「电力上限」签名 —— 同形只报一次（与模块侧、以及本项目既有几处探针同一条纪律）。 */
    private static final java.util.Set<String> shanhai$powerParallelLogged =
            java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** 可 grep 的实机判据行（字段与模块侧同一批，方便两侧直接对比）。 */
    private void shanhai$logPowerParallelCap(PrimordialOmegaEngineMachine host, long totalPower, long firstEut,
                                             long worstEut, long worstCostMilli, long cap, long ceiling,
                                             double engineMultiplier, double n5Factor, int candidateCount) {
        final String kindSummary = EnergyHatchPower.kindSummary(host);
        final String signature = totalPower + "|" + worstCostMilli + "|" + cap + "|" + kindSummary;
        if (!shanhai$powerParallelLogged.add(signature)) {
            return;
        }
        // 🔴 2026-10-02 第九轮：措辞与模块侧逐字同源 —— 参与运算的是【最贵】那条，不是印在前面的首条。
        //    （用户原话：「等一下，不同配方耗电是不同的，你不会取静态的数值了吧」）
        ShanhaiMod.LOGGER.info("[SHANHAI-POWER-PARALLEL] 主机「{}」：{} ⇒ 生效并行上限 {}；"
                        + "（候选 {} 条：最贵 {} EU/t ⇒ 引擎耗能乘数 {} × N5 减免 {} ⇒ 每并行 {} EU/t"
                        + "【进算式的是最贵那条；首条 {} EU/t，候选只有一条时两个数相同】）"
                        + "【本行已改为「同一形态只打一次」】",
                host.getDefinition().getId(),
                ParallelPowerBudget.describe(totalPower, EnergyHatchPower.hatchCount(host), kindSummary,
                        worstCostMilli, cap, ceiling),
                cap, candidateCount, worstEut, engineMultiplier, n5Factor,
                ParallelPowerBudget.formatMilli(worstCostMilli), firstEut);
    }

    /**
     * <b>主机侧效果的唯一落点</b>（多配方引擎路径）。
     *
     * <p>顺序与 {@code applyHostRecipeModifier} 一致，但 <b>N6 的口径不同</b>（本路径 = A 下限，那条链 = min 天花板）：
     * 并行（已在 {@code calculateParallels()} 里做完，输入也已在贪心分配时被扣掉）
     * → N3 产出倍率 → N6 时长下限（A 口径 T = max(1, dx, L)）→ N5 耗电减免，其中 N3/N6/N5 三者与绊线由
     * {@link PrimordialRecipeEffects#applyHostTailEffectsA} 一份算术承担（旧 {@code applyHostTailEffects} 是 min 口径，本路径不用）。
     *
     * <p>⚠️ 与修饰链路径的<b>唯一</b>差别：本路径的"链入口快照"是<b>引擎装配出来的配方</b>的
     * duration（引擎自己会按能量算一个），而不是配方定义原值。绊线的语义因此精确表述为
     * 「<b>从本工程接手那一刻起，除了 N6 没有任何步骤改动 duration</b>」——
     * 引擎自己那一次赋值发生在接手之前，不在绊线的覆盖范围内（这一点必须如实写在报告里，
     * 不许说成"整个引擎都被绊线覆盖"）。
     *
     * <p><b>为什么调 {@code super} 而不是自己重写整个装配</b>：父类的这个方法<b>在装配过程中
     * 就扣掉了输入</b>（贪心分配里的 {@code handleRecipeInput}）并处理概率掷骰，
     * 重写它等于把上游的输入/输出语义整套抄一遍 —— 抄出来的第二份实现正是本工程最忌讳的漂移源。
     * 所以本类只做「拿到成品配方 → 施加四项效果」这一步。
     *
     * @return 引擎未装配出配方时返回 {@code null}（父类会自行写 {@code RecipeResult.FAIL_FIND}）
     */
    // ═══════════ 🔴 输出空间钳制（2026-09-22 新增 · 补回用户规格的"输出空间"边界） ═══════════

    /**
     * 🔴 <b>覆写单数版 {@code calculateParallel}：给并行数补回"输出空间"上限。</b>
     *
     * <h2>为什么必须补（用户规格原文）</h2>
     * 主机抬头写着：<b>「并行上限: 2^30（无限挡；实际并行由输入量与输出空间决定）」</b>
     * —— <b>「输入量与输出空间」是用户定死的语义</b>。
     * 但新引擎（gtladditions `MutableRecipesLogic`）把"输出空间"这一半丢了：
     * <pre>
     *   RecipeCalculationHelper 全类实测命中：limitByOutputMerging = 0
     *                                            getMinParallel         = 0
     *                                            saturatedCast          = 0
     *                                            getMaxParallel         = 2（唯一来源）
     * </pre>
     * ⇒ 引擎的贪心分配<b>只看输入量</b>。（旧路径靠 gtceu `ParallelLogic` 走了输出空间那一层。）
     *
     * <h2>谓词照抄自上游（不是我发明的）</h2>
     * {@code javap -v ParallelLogic} 的 {@code BootstrapMethods #1} 原文：
     * <pre>
     *   Method arguments:
     *     #232 invokeinterface com/gregtechceu/gtceu/api/machine/feature/IVoidable
     *                            .canVoidRecipeOutputs:(Lcom/gregtechceu/gtceu/api/capability/recipe/RecipeCapability;)Z
     * </pre>
     * ⇒ 上游（{@code ParallelLogic.doParallelRecipes}）传的谓词就是
     * <b>{@code machine::canVoidRecipeOutputs}</b>（捕获 {@code IRecipeLogicMachine} 的<b>绑定方法引用</b>）。
     * 本方法<b>原样照抄该谓词</b>。
     *
     * <h2>为什么调 {@code ParallelLogic.limitByOutputMerging} 而不是自己算</h2>
     * 它是<b>上游现成入口</b>，而且 <b>gtlcore 用 {@code ParallelLogicMixin} 覆写了它</b>：
     * <pre>
     *   原文： min(传入上限, IParallelLogic.getMinParallel(holder, recipe, 传入上限)) → Ints.saturatedCast
     * </pre>
     * ⇒ 一次调用<b>同时得到</b>：① <b>输出空间钳制</b> ② <b>饱和</b>（{@code Ints.saturatedCast}，
     * 正是 {@code 2^60} 那个裸乘法缺的正解形态）。
     *
     * <p>⛔ <b>2026-11 订正：上面这句只对 {@code inputLimited ≤ Integer.MAX_VALUE} 成立。</b>
     * 那个方法的<b>形参和返回值都是 {@code int}</b>（gtlcore 只 @Overwrite 了实现、没改签名）
     * ⇒ 只要经过它，并行<b>结构上不可能超过 2147483647</b>（这正是实机日志里 {@code p=2147483647} 的来源）。
     * ⇒ 现行：{@code > int} 时改走 {@link PrimordialRecipeEffects#limitByOutputMergingLong}
     * （逐句照 {@code ParallelLogicMixin} 的实现抬成 long；带 tickOutputs 的那一半仍是 int API，
     * 这一处的诚实边界写在那个方法的 javadoc 里）。
     * <p>{@code ≤ int} 时仍调用上游原方法（同一处 invoke、同一份字节码）⇒ <b>老路径逐位不变</b>。
     *
     * <h2>为什么只改这一处</h2>
     * 父类 {@code calculateParallel} 是 {@code protected}、非 final（L389-397）⇒ <b>是官方留的接缝</b>。
     * 上游 {@code applyParallel} 的接线点在 {@code doParallelRecipes} 里 —— 我们复刻的正是<b>同一层</b>。
     * <p>🔴 <b>本方法不触碰</b> {@code buildFinalNormalRecipe} / {@code applyHostTailEffects} /
     * {@code createRecipeLogic} ⇒ <b>N3/N4/N5/N6 仍在新引擎路径上</b>。
     */
    @Override
    protected LongLongPair calculateParallel(IRecipeLogicMachine machine, GTRecipe match, long remain) {
        // 🔴 2026-09-27 第二轮：原先这里包了一层 PrimordialRecipeEffects.scaleParallelForBatch(...)
        //    （批处理把并行份数 ×N）。该方法已【整体删除】—— 它做出来的是"并行"而不是"批处理"：
        //    multipleRecipe 会把 tickInputs(EU/t) 一起乘 N（⇒ 耗电 ×N），而耗时被模块 N6 钉回原值。
        //    主机侧本来就走不到那一支（BatchProcessing.isEnabled(self) 恒为 false：本类三道覆写全返回 false，
        //    见 canConfigureBatchProcessing() 的 javadoc，那是用户 2026-09-22 的裁决；而 batchMultiplier
        //    的第一句就是 `if (!BatchProcessing.isEnabled(self)) return 1;`）⇒ 删前删后【逐值相同】。
        //    新批处理（连跑 N 次：输入×N／输出×N／耗时×N／EU/t 不变）只在【模块侧】施加
        //    （PrimordialModuleRecipeLogic#buildFinalNormalRecipe ⑥），主机侧一个字节的行为都没变。
        return shanhai$calculateParallelDirect(machine, match, remain);
    }

    /** 上面那一行的原实现（未接批处理倍率的那一份）。 */
    private LongLongPair shanhai$calculateParallelDirect(IRecipeLogicMachine machine, GTRecipe match, long remain) {
        final LongLongPair base = super.calculateParallel(machine, match, remain);
        try {
            final long inputLimited = base.firstLong();
            if (inputLimited <= 0L) {
                return base; // 输入量本来就是 0 ⇒ 原样返回，不做任何加工
            }
            // 🔴🔴 2026-11（本轮 · 用户口径「可以到 9.22e 的那种」）：输出空间钳制分两支。
            //    · inputLimited ≤ 2^31−1 ⇒ 【原样调用上游 int 版】：同一处 invoke、同一份字节码
            //      ⇒ 老路径【逐位不变】（硬约束）。注意上游那一句也是 `Ints.saturatedCast(inputLimited)`，
            //      这里 `(int) inputLimited` 与它<b>逐位相同</b>（≤ int 时饱和是恒等）。
            //    · inputLimited >  2^31−1 ⇒ 走 long 孪生（PrimordialRecipeEffects#limitByOutputMergingLong，
            //      逐句照 gtlcore ParallelLogicMixin 的实现，见那个方法的 javadoc）。
            //    ⛔ 病根：gtceu 的 `ParallelLogic#limitByOutputMerging(GTRecipe, IRecipeCapabilityHolder,
            //       int, Predicate) : int` —— 形参和返回值都是 int，gtlcore 只 @Overwrite 了实现、
            //       **没改签名** ⇒ 只要经过它，并行结构上不可能超过 2147483647
            //       （实机日志里那个 `p=2147483647` 就是它）。
            final long outputLimited;
            if (ShanhaiParallelDiag.needsLongOutputClamp(inputLimited)) {
                outputLimited = PrimordialRecipeEffects.limitByOutputMergingLong(
                        match, (IRecipeCapabilityHolder) machine, inputLimited, machine::canVoidRecipeOutputs);
            } else {
                outputLimited = ParallelLogic.limitByOutputMerging(
                        match,
                        (IRecipeCapabilityHolder) machine,
                        (int) inputLimited, // ≤ int：与上游那一句 Ints.saturatedCast 逐位相同
                        machine::canVoidRecipeOutputs);
            }
            final long finalParallel = ShanhaiParallelDiag.combineInOut(inputLimited, outputLimited);
            // 🔴 2026-11：并行三分诊断（与模块原生链 long 分支【同一份实现】）——
            //    本行就是"归墟主机为什么没到最大并行"的答案所在：
            //    · in  = 输入量上限（long 口径，可远超 2^31）
            //    · out = 输出空间上限（> int 时走 long 孪生；带 tickOutputs 的配方仍受 int API 限制）
            //    · budget = 本次 remain（照伪神后通常是 Long.MAX）
            //    ⚠️ 它与"每配方预算"是两件事：预算是上限，真跑多少由 in/out 决定。
            PrimordialRecipeEffects.shanhai$logPick(machine, getMachine(), match,
                    inputLimited, outputLimited, remain);
            return LongLongPair.of(finalParallel, finalParallel);
        } catch (Throwable t) {
            // 钳制失败时退回"只按输入量"（= 上游新引擎的原行为），绝不让本方法把配方打死。
            ShanhaiMod.LOGGER.warn("[SHANHAI-ENGINE] limitByOutputMerging 失败，退回输入量并行：{}", t.toString());
            return base;
        }
    }

    // ═══════════ 🔴 闸门诊断（2026-09-22 新增 · 用户报「主机完全不工作」时装的探针） ═══════════

    /** 诊断日志：只在"这一次的判定结果与上一次不同"时打（状态变化才打，防刷屏）。 */
    private int shanhai$lastGateCode = Integer.MIN_VALUE;

    /**
     * 🔴 <b>探针：覆写父类的 {@code getRecipe()}，把「闸门结论」记进日志。</b>
     *
     * <h2>为什么装这个（用户报「主机直接无法工作」）</h2>
     * 新引擎的开工路径有四道闸门（反编译原文见类注释 N4 一节）：
     * <pre>
     *   闸①  {@code checkBeforeWorking()}          —— hasProxies() && getOverclockVoltage() > 0
     *   闸②  {@code calculateParallels()}          —— 候选配方集合 → 贪心分配
     *   闸③  {@code RecipeRunnerHelper.matchRecipeOutput(machine, match)}   ← findAndHandleMultipleRecipe 里
     *   闸④  {@code setupRecipe(match)}            —— 真正开工
     * </pre>
     * 本方法<b>只插在闸①之前</b>（它就是父类 {@code getRecipe()} 的外壳），所以它只能回答
     * **「闸①② 过没过」**；但它正是**最有分辨力的那一个观测点**：
     * <pre>
     *   getRecipe() 返回 null  ⇒ 卡在闸①或闸②（再往下看 diagnostic 里的 overclock/maxParallel）
     *   getRecipe() 返回非 null 但机器不动 ⇒ **闸③ 是真凶**（输出空间装不下），
     *                                       或闸④ 之后（输入扣减/能量不足）
     * </pre>
     * ⇒ <b>用户下一次一测，日志就能把范围从"四道闸门"缩到"一道"</b>，不必再来一轮。
     *
     * <h2>为什么返回 {@code super.getRecipe()} 而不是自己算</h2>
     * 本方法<b>不改变任何行为</b>：拿到父类结果 → 打日志 → 原样返回。
     * 任何重写装配逻辑的做法都会造出第二份实现（本工程最忌讳的漂移源）。
     */
    @Override
    @Nullable
    protected GTRecipe getRecipe() {
        final GTRecipe matched = super.getRecipe();
        try {
            // 复算本引擎的并行预算（只用于诊断口径一致）。
            // 🔴 2026-09-26：改成与 calculateParallels() 同源同值的那一份算式 ——
            //    否则这一行会在 long 档上打出【和真预算不一样的数】（诊断撒谎比没有诊断更糟）。
            // 🔴 2026-10-02 第五轮：那时这两个数必须逐位相等
            //    （`budget` = 每线程上限 × T；`parentBudget` = 父类的 (long) getMaxParallel() × getMultipleThreads()）。
            // ⛔ **2026-11 起「两者相等」这句话作废**（照伪神之后不再成立）：
            //    现行预算 = `host.perRecipeParallelBudget()` = **Long.MAX_VALUE**（自动档），
            //    而父类那条乘法 = `(long) getMaxParallel() × T`（≤ 2.75e11）——
            //    两者【本来就不该相等】：伪神正是靠"不相等"绕开了那条乘法。
            //    ⇒ 本行改报三件事（都能独立核对）：
            //      `每配方预算(照伪神)` / `int 桥 getMaxParallel` / `跨配方线程 T` / `父类预算(int桥×T)` / `进 long 分支`。
            final long budget = getMachine().perRecipeParallelBudget();
            // 🔴 本行原先是一句【裸乘】：`(long) getMaxParallel() * (long) getMultipleThreads()`。
            //    两个因子眼下都是 int（≤ 2^31−1、≤ 2^31−1）⇒ 最大 4.6e18 确实装得进 long，
            //    但这条写法一旦将来把任一因子换成 long（例如换成 getRecipeLogicMaxParallel()），
            //    就会【静默回绕成负数】。⇒ 走全工程唯一一份饱和乘法（不溢出时逐位相同）。
            // 🔴 2026-11（任务 A）：这里【不能】再读 getMaxParallel() —— 它在无限档返回的是
            //    显示哨兵 -114514（Jade 画「无限」用），乘完会被 saturatedMultiply 夹成 0，
            //    那行诊断就会报"父类预算是 0"（假数据，比没有诊断更糟）。
            //    ⇒ 读它的**数值孪生**：同一来源 getRecipeLogicMaxParallel() 经 int 饱和桥，
            //      与 getMaxParallel() 的【有限档】逐位相同（哨兵那一档本来就不进父类）。
            final long parentBudget = ShanhaiParallelBudget.saturatedMultiply(
                    (long) Ints.saturatedCast(getMachine().getRecipeLogicMaxParallel()),
                    (long) getMultipleThreads());
            // 状态码：0 = 有配方；1 = 无配方(match == null)
            final int code = matched == null ? 1 : 0;
            if (code != shanhai$lastGateCode) {
                shanhai$lastGateCode = code;
                ShanhaiMod.LOGGER.info("[SHANHAI-GATE] getRecipe() = {} ; 判定 = {} ; "
                                + "每配方预算(照伪神·不乘T)={} ; int桥 getMaxParallel={} ; 跨配方线程 T={} ; "
                                + "父类预算(int桥×T，饱和)={} ; 进 long 分支={} ; 已成型={}",
                        matched == null ? "null" : "非 null（" + matched.duration + " tick）",
                        matched == null
                                ? "卡在闸①/闸②（checkBeforeWorking 或 calculateParallels）"
                                : "闸①②已过 ⇒ 若机器仍不动，真凶是闸③ matchRecipeOutput（输出空间装不下）或其后",
                        budget,
                        // 同上：报「int 饱和桥」的数值，不报显示哨兵（无限档 getMaxParallel() = -114514）
                        Ints.saturatedCast(getMachine().getRecipeLogicMaxParallel()),
                        getMultipleThreads(),
                        parentBudget,
                        budget > (long) Integer.MAX_VALUE,
                        getMachine().isFormed());
            }
        } catch (Throwable ignored) {
            // 纯诊断：任何异常都不允许影响配方装配本身。
        }
        return matched;
    }


    @Override
    @Nullable
    protected GTRecipe buildFinalNormalRecipe(ParallelData parallelData) {
        final GTRecipe built = super.buildFinalNormalRecipe(parallelData);
        if (built == null) {
            return null;
        }
        final PrimordialOmegaEngineMachine host = getMachine();
        // 门控只读一次：N3 的倍率与 N5 的成本系数必须同源（与修饰链那条注释同一条纪律）。
        final int gateBonus = host.moduleSlotBonus();
        final int limitedDuration = host.getLimitedDuration();

        // 🔴 守恒反缩放（队长 2026-09-21 裁决选（甲））—— **只在引擎路径做**：
        //   ① engineDuration 必须在 N6 改写 duration **之前**取 —— 就是 super 刚装配出来的这个值；
        //   ② 顺序 = 引擎装配 → 【本步反缩放】 → N3 → N6(定时长) → N5(×f，自带 clamp ≥1)
        //      ⇒ 最后一次乘法是 N5 的 ×f，其钳制即终钳 ⇒「钳 ≥1 落在最后」成立；
        //   ③ engineDuration == 目标时长 T 时**原样返回入参**（连副本都不建）；
        //   ④ ⛔ **【2026-09-22 作废，原文留档】** 原文写的是：「原生 recipeModifier 链**不调用**本方法
        //      （那条路没有"引擎时长"这个概念，缩了就是错的）⇒ 共用方法 applyHostTailEffects
        //      一个字节都没改，原生路径逐字不变。」
        //      —— **前半句仍成立**（原生链确实不调用本方法）；**后半句已作废**：
        //      本轮给 `applyHostTailEffects` 加了一个实参（配方定义原时长，作"永不变长"的天花板），
        //      **原生路径必须同步传它**。准确表述改为「**公式两边同步演进，不是"一边不动"**」。
        //
        // 🔴🔴 2026-09-22（"min 化"→ 同日再改判 A 口径）—— 下面这段的**现行读法**：
        //   · **守恒反缩放的分母** = N6 之后的真实时长 T（= max(1, dx, L)），**不是** d0、也不是引擎时长 D；
        //     **不能**用引擎装配后的 D —— D 自带硬编码的 20 下限，会让分母取错（守恒静默破掉，总能量差 T/D 倍）。
        //   · d0 仍要单独取一次：它作为 originalDuration 传进 A 入口（该形参在 A 入口里未被使用，见其 javadoc）。
        //   · d0 与抬头两行走**同一个查找**（{@link #originDurationOf}），防漂移。
        final int engineDuration = built.duration;
        final int originDuration = originDurationOf(parallelData);
        // ⛔⛔ 【2026-09-22 作废，原文留档】旧口径 → 新口径 **A1**
        //   ⛔ 旧原文（作废）：
        //       final int durationCeiling = originDuration > 0 ? originDuration : engineDuration;
        //       // N6 之后的真实时长 T = min(原时长, max(1, limitedDuration))；守恒要的是 D/T，不是 D/L。
        //       final int targetDuration = PrimordialRecipeEffects.durationTarget(durationCeiling, limitedDuration);
        //   ⛔ 作废原因（用户 2026-09-22 拍板选 A「照上游：下限 + 总能量守恒，不补产出」）：
        //      **旧口径是【上限】——"不许更慢"；用户要的是【下限】——"不许更快 + 总能量守恒"。**
        //      🔴 **连带作废**：主机侧「**时长永不变长**」这条红线（用户选 A 时**明知**小批量会变慢、
        //      EUt 同步降低）⇒ 「1 tick 配方仍是 1 tick」**不再是判据**。
        //   ✅ 新口径 A1（= 上游 `RecipeCalculationHelper.buildNormalRecipe` 的语义，
        //      已用 `javap -c` 逐句核对：两分支的 `EUt × T` 都等于 `totalEu`）：
        //        T   = max(dx, L)      dx = totalEu ÷ getOverclockVoltage()
        //        EUt = totalEu ÷ T     产出：不动
        //   🔴 **`rescaleEnergyForDuration` 一个字不动**：已证明「引擎自己算的 EUt_engine × D == totalEu」，
        //      而它做的正是 `EUt_final = EUt_engine × D/T` ⇒ `EUt_final × T = totalEu` ——
        //      **它就是 A1 的守恒**，只是原先喂进去的 T 用错了公式。**本处只换 T。**
        final long maxEUt = host.getOverclockVoltage();
        // totalEu 口径（照上游原文，不许自己编）：
        //   Σ_i [ getRecipeEut(originRecipeList[i]) × originRecipeList[i].duration × parallels[i] ] × euMultiplier
        // 依据：MutableRecipesLogic.buildFinalNormalRecipe 字节码 178(getRecipeEut)/184(duration)/188,198,201(三次 dmul)。
        long totalEu = 0L;
        final List<GTRecipe> originRecipes = parallelData.getOriginRecipeList();
        final long[] parallels = parallelData.getParallels();
        for (int i = 0; i < originRecipes.size() && i < parallels.length; i++) {
            final GTRecipe originRecipe = originRecipes.get(i);
            // 🔴 2026-09-26：并行数现在是 long（可达 Long.MAX）⇒ 这条三因子累加改成【饱和】写法。
            //    不溢出时与裸乘/裸加【逐位相同】；溢出时返回 Long.MAX_VALUE 而不是回绕成负数
            //    —— 回绕成负数的后果是 dx < 0 ⇒ targetDuration 取到下限，总能量被算成"几乎免费"
            //    （静默错数，本项目最忌讳的形态）。
            final long perRecipe = PrimordialModuleMachine.saturatedMultiply(
                    PrimordialModuleMachine.saturatedMultiply(getRecipeEut(originRecipe),
                            (long) originRecipe.duration),
                    parallels[i]);
            totalEu = PrimordialModuleMachine.saturatedAdd(totalEu, perRecipe);
        }
        totalEu = (long) ((double) totalEu * getEuMultiplier());
        final int dx = maxEUt > 0L ? (int) Math.min(Integer.MAX_VALUE, totalEu / maxEUt) : 0;
        final int targetDuration = PrimordialRecipeEffects.durationFloorTarget(dx, limitedDuration);
        final GTRecipe balanced = PrimordialRecipeEffects.rescaleEnergyForDuration(
                built, engineDuration, targetDuration);

        // 🔴 尾链走 **A 专用入口**：N6 直接接受上面算出的 A 目标，
        //    否则 applyHostTailEffects 内部那个 min 会把它**静默抹掉**（连绊线都不响，
        //    因为它的 auditDurationWithin 用的是同一个 min 目标 —— 这是 2026-09-22 查出来的最坏形态）。
        // 🔴🔴 2026-10-24（队长选 A）：改走【7 参重载】—— 倍率与耗电系数由**宿主**给，不再在尾链里写死。
        //    · 倍率     = outputMultiplier(gateBonus) + host.getHostProductionBonusExtra()
        //                 老主机 getHostProductionBonusExtra() == 0 ⇒ 1+0 == 1 ⇒ **逐位不变**；
        //                 归墟视界枢核门控生效时 +5（只在 64 个物质模块那一档）。
        //    · 耗电系数 = host.getHostEnergyReductionFactor(gateBonus)
        //                 老主机该钩子直接 return PrimordialRecipeEffects.reductionFactor(gateBonus)
        //                 ⇒ 与改动前【同一个函数、同一个实参】⇒ 逐位不变；
        //                 归墟覆写返回同一个值（"同款"减免），但从此减免也是宿主可覆写的点。
        //    ⇒ 这两处是引擎路径**唯一**能让"+5 / 减免"由宿主决定的落点
        //      （本路径完全不经过 RecipeModifierList.apply，所以原生 .recipeModifier 链在这里是死的）。
        final GTRecipe modified = PrimordialRecipeEffects.applyHostTailEffectsA(
                balanced, gateBonus, targetDuration, originDuration, "主机-多配方引擎",
                // 🔴 2026-10-25 收口：这里原来是手写的 base+extra（**第二份**算式，且少了 base>1 那道闸）
                // ⇒ 改为唯一算式 productionMultiplierOf(gate, extra)（与模块 N3、归墟、侧栏、自动倍率四点同源）。
                PrimordialRecipeEffects.productionMultiplierOf(gateBonus, host.getHostProductionBonusExtra()),
                host.getHostEnergyReductionFactor(gateBonus));

        // 抬头（Jade）两行的显示因子：本路径上 begin() 没人调 ⇒ tracker 的 context 恒为 null，
        // 所以必须由我们自己把【真实因子】写进去（修饰链那条路是 begin/finish 包着的，不能照抄）。
        // 🔴 队长裁决 ⓒ 首版选 (i)、(Q) 改判（2026-09-21 第二次）：耗能倍率 = f × (d0 / T)
        //    —— 两行都以【原配方】为基线且互为倒数，等式 energy × duration = f 恒成立。
        //    与"真乘进 EUt 的反缩放因子 D/T"是**两个不同的量**，代码里分别用
        //    energyRescaleFactor(D,T)（真缩放）与局部变量 (d0/T)（显示）隔离，避免混用。
        //    ⚠️ **2026-09-22 A 口径细化**：下面两个方法里凡写作 L 的地方一律读作 T
        //       （T = max(1, dx, L) 是 N6 之后的真实时长，A 下限）—— 原文保留，**实参换成 T**。
        captureEngineReduction(parallelData, gateBonus, targetDuration, balanced);

        logEngineEvidence(parallelData, gateBonus, targetDuration, engineDuration, modified,
                host.getHostProductionBonusExtra());
        // ── ⑦ 🔴 电的溢出路由（本轮新增 · 只加分支，不改 ≤long 的任何数值）──
        //   装得下 ⇒ 【原样返回同一个实例】（老路径逐位不变，能源仓照旧扣电）；
        //   装不下 + 无线 handler 在线 ⇒ 包成上游现成的 WirelessGTRecipe
        //     ⇒ 父类 handleMultipleRecipeWorking 改走 handleWirelessTickInput
        //     ⇒ 能源仓【一次都不扣】（结构性：if/else 两支，不是"先扣再判"）。
        return shanhai$routeInfiniteEnergy(parallelData, modified, targetDuration,
                host.getHostEnergyReductionFactor(gateBonus));
    }

    // ═══════════════ 🔴 电的 BigInteger 路由（「每份耗电 × 并行 × 线程」超过 Long.MAX 时） ═══════════════

    /** 上一次 BigInt 路由的判定（供每 tick 的证据行复用；{@code null} = 本机当前没走这条路）。 */
    private @Nullable ShanhaiInfiniteEnergy.Decision shanhai$lastBigintRouting;

    /**
     * 🔴 <b>主机侧的溢出路由</b>（与模块侧 {@code PrimordialModuleRecipeLogic#shanhai$routeInfiniteEnergy}
     * 同一条纪律、同一批纯函数）。
     *
     * <h2>判定量</h2>
     * 主机侧的电不是"每份 × p"而是 {@code totalEu ÷ T}（A 口径：{@code T = max(1, dx, L)}）：
     * <pre>
     *   totalEu_big = Σ_i [ getRecipeEut(origin_i) × origin_i.duration × parallels[i] ] × euMultiplier
     *   每 tick 电   = totalEu_big ÷ T
     *   再乘 N5      = × f（f = 宿主给的耗能系数，与真链同一个数）
     * </pre>
     * ⚠️ 与模块侧一样：<b>判定全程 BigInteger，零 double</b>；{@code euMultiplier}/{@code f} 的精度
     * 与 long 路是同一份（不假装消除）。
     *
     * @param targetDuration N6 之后的真实时长 T（≥1）
     * @param f              宿主给的 N5 耗能系数（{@code getHostEnergyReductionFactor(gateBonus)}）
     */
    private @NotNull GTRecipe shanhai$routeInfiniteEnergy(@NotNull ParallelData parallelData,
                                                         @NotNull GTRecipe finalRecipe,
                                                         int targetDuration, double f) {
        try {
            final List<GTRecipe> origins = parallelData.getOriginRecipeList();
            final long[] parallels = parallelData.getParallels();
            final int n = Math.min(origins.size(), parallels.length);
            BigInteger perCopySum = BigInteger.ZERO;
            BigInteger totalEu = BigInteger.ZERO;
            long totalP = 0L;
            for (int i = 0; i < n; i++) {
                final GTRecipe origin = origins.get(i);
                final long eu = Math.max(0L, getRecipeEut(origin));
                final long p = Math.max(0L, parallels[i]);
                final BigInteger euBig = BigInteger.valueOf(eu);
                perCopySum = perCopySum.add(euBig);
                totalEu = totalEu.add(euBig
                        .multiply(BigInteger.valueOf(Math.max(1, origin.duration)))
                        .multiply(BigInteger.valueOf(p)));
                totalP = PrimordialModuleMachine.saturatedAdd(totalP, p);
            }
            final double euMultiplier = getEuMultiplier();
            final BigInteger totalEuScaled = ShanhaiInfiniteEnergy.applyFactor(totalEu, euMultiplier);
            final BigInteger perTick = totalEuScaled.divide(BigInteger.valueOf(Math.max(1, targetDuration)));
            final BigInteger exact = ShanhaiInfiniteEnergy.applyFactor(perTick, f);
            if (ShanhaiInfiniteEnergy.fitsLong(exact)) {
                shanhai$lastBigintRouting = null;
                getMachine().shanhai$setDisplayEut(null);
                return finalRecipe; // ← 老路径：同一个对象原样返回
            }
            final int threads = Math.max(1, getMultipleThreads());
            final PrimordialOmegaEngineMachine host = getMachine();
            final com.gtladd.gtladditions.api.machine.trait.IWirelessNetworkEnergyHandler handler =
                    host.shanhaiWirelessEnergyHandler();
            final boolean handlerOnline = handler != null && handler.isOnline();
            final ShanhaiInfiniteEnergy.Decision decision = ShanhaiInfiniteEnergy.decideExact(
                    exact, perCopySum, totalP, threads, handlerOnline);
            if (decision.mode() != ShanhaiInfiniteEnergy.Mode.BIGINT) {
                // 没有 handler ⇒ 并行已在 ParallelOverrideMachine#applyEnergyCap 里被夹过，
                // 那一处打 energy=long-only 那行 WARN；这里不重复打第二行。
                shanhai$lastBigintRouting = null;
                getMachine().shanhai$setDisplayEut(null);
                return finalRecipe;
            }
            shanhai$lastBigintRouting = decision;
            getMachine().shanhai$setDisplayEut(exact);
            shanhai$logEnergyRoute(ShanhaiInfiniteEnergy.bigintLine(decision, true, null));
            return ShanhaiWirelessWrap.wrap(finalRecipe, exact);
        } catch (Throwable t) {
            shanhai$lastBigintRouting = null;
            getMachine().shanhai$setDisplayEut(null);
            ShanhaiMod.LOGGER.error("[SHANHAI-INFPAR] 主机侧电的 BigInteger 路由失败（已退回 long 路径，"
                    + "该档会出现 long 饱和）：{}", t.toString());
            return finalRecipe;
        }
    }

    /** 同一条证据行的限流闸门（同一形态 5 秒 1 行）。 */
    private static final ShanhaiLogThrottle.Gate shanhai$energyRouteGate = new ShanhaiLogThrottle.Gate();

    private static void shanhai$logEnergyRoute(@NotNull String line) {
        if (ShanhaiInfiniteEnergy.shouldLog(shanhai$energyRouteGate, line, System.currentTimeMillis())) {
            ShanhaiMod.LOGGER.warn(line);
        }
    }

    /**
     * 🔴 <b>每 tick 扣电（无线支）</b> —— 覆写父类 {@code IWirelessRecipeLogic} 的 default；
     * 理由与模块侧逐字同源（本工程<b>刻意</b>让 {@code getWirelessNetworkEnergyHandler()} 返回 null）。
     * <p>父类 {@code handleMultipleRecipeWorking} 的两支是 if/else ⇒ 走到这里时
     * {@code handleTickRecipe} 一次都没调 ⇒ <b>能源仓 0 次扣电，结构性不双扣</b>。
     */
    @Override
    public boolean handleWirelessTickInput(com.gtladd.gtladditions.api.recipe.IWirelessGTRecipe recipe) {
        final com.gtladd.gtladditions.api.machine.trait.IWirelessNetworkEnergyHandler handler =
                getMachine().shanhaiWirelessEnergyHandler();
        final boolean ok = ShanhaiWirelessWrap.consume(recipe, handler);
        shanhai$logWirelessTick(recipe, handler != null && handler.isOnline(), ok);
        return ok;
    }

    /** 每 tick 那行的限流闸门（与路由行分开）。 */
    private static final ShanhaiLogThrottle.Gate shanhai$wirelessTickGate = new ShanhaiLogThrottle.Gate();

    private void shanhai$logWirelessTick(@NotNull com.gtladd.gtladditions.api.recipe.IWirelessGTRecipe recipe,
                                         boolean handlerOnline, boolean ok) {
        try {
            final ShanhaiInfiniteEnergy.Decision cached = shanhai$lastBigintRouting;
            final String line;
            if (cached != null) {
                line = ShanhaiInfiniteEnergy.bigintLine(cached, handlerOnline, ok);
            } else {
                // ⛔ 2026-11 修：这一支原先打的是 `p=-1 threads=1 total=每 tick 量` ——
                //    p=-1 是**占位哨兵**，却被印成了读数；total 又与 euPerTick 是同一个数（假读口径）。
                //    ⇒ 现在按【真实】值打：并行取配方自己的 realParallels、T 取真实线程数、
                //      total 取这张配方真正要扣的每 tick 量；**取不到就打 `?`，绝不再出现 -1**。
                //    （每份耗电这一格在这一支拆不出来 —— 它确实拿不到 ⇒ 打 `?`，不许拿 total 冒充。）
                final BigInteger eu = recipe.getWirelessEuTickInputs();
                final BigInteger perTick = eu == null ? BigInteger.ZERO : eu.abs();
                long realParallel = -1L;
                try {
                    if (recipe instanceof GTRecipe gt) {
                        realParallel = IGTRecipe.of(gt).getRealParallels();
                    }
                } catch (Throwable ignored) {
                    realParallel = -1L; // 读不到 ⇒ 打 `?`（ShanhaiParallelDiag.text 的哨兵）
                }
                line = ShanhaiInfiniteEnergy.bigintLine(null, realParallel, getMultipleThreads(), perTick,
                        handlerOnline, ok);
            }
            if (ShanhaiInfiniteEnergy.shouldLog(shanhai$wirelessTickGate, line, System.currentTimeMillis())) {
                if (ok) {
                    ShanhaiMod.LOGGER.warn(line);
                } else {
                    ShanhaiMod.LOGGER.warn(line
                            + "（池子不够 ⇒ 走既有的缺电语义：FAIL_NO_ENOUGH_EU_IN + doDamping）");
                }
            }
        } catch (Throwable t) {
            ShanhaiMod.LOGGER.debug("[SHANHAI-INFPAR] 打无线扣电行时异常（已忽略）：{}", t.toString());
        }
    }

    // ═══════════════════════════ C-fix：抬头两行的显示因子 ═══════════════════════════

    /**
     * 把「耗能倍率 / 耗时倍率」两个<b>真实因子</b>写进 gtlcore 的显示追踪器
     * （{@code RecipeMultiplierTracker} → Jade 的 {@code RecipeMultiplierProvider}）。
     *
     * <h2>为什么必须由我们自己写（引擎路径的缺口）</h2>
     * 修饰链那条路上，{@code begin/finish} 由 gtlcore 的 {@code RecipeModifierListMixin} 包在
     * {@code RecipeModifierList.apply} 外面；{@code captureReduction(machine, modified, 1.0, 1.0)}
     * 落在 <b>context 分支</b>，由 {@code calculate(baseRecipe, recipe)} 自己算出真值。
     * <p>本引擎路径<b>完全不经过</b> {@code RecipeModifierList.apply}
     * （{@code [字节码]} {@code MutableRecipesLogic} 对 {@code RecipeModifier} 的命中数为 {@code 0}）
     * ⇒ 没人调 {@code begin} ⇒ tracker 里<b>没有</b>本机的条目 ⇒
     * {@code RecipeMultiplierProvider.write} 会走它的 {@code or(DEFAULT)} 兜底，
     * 在抬头画成 <b>{@code 100% / 100%}</b>，也就是<b>谎报"毫无减免"</b>——而主机明明在减免。
     * <p>⇒ 本方法把这个条目<b>补上</b>。
     *
     * <h2>🔴 分支判定（不许只写结论，这是本方法的核心）</h2>
     * {@code RecipeMultiplierTracker.captureReduction} 有两条分支（{@code [字节码]}）：
     * <pre>
     *   CaptureContext ctx = contextFor(machine);          // ThreadLocal；且要求 ctx.machine == machine
     *   if (ctx != null) {                                 // ← 【context 分支】
     *       Multipliers m = ctx.captured != null ? ctx.captured : calculate(ctx.baseRecipe, recipe);
     *       ctx.captured = multiply(m, d3, d4);            // ← 累乘！再传 f 就是【乘第二次】= 假数据
     *       return;
     *   }
     *   MULTIPLIERS.put(machine, multiply(DEFAULT, d3, d4)); // ← 【null 分支】= (finiteOrOne(d3), finiteOrOne(d4))
     *                                                       //    recipe 形参在这里【被完全忽略】
     * </pre>
     * <b>引擎路径走的是 null 分支</b>，依据三条：
     * <ol>
     *   <li>{@code begin} 的唯一调用者是 gtlcore {@code RecipeModifierListMixin}（包在
     *       {@code RecipeModifierList.apply} 外）；而本路径不经过 {@code RecipeModifierList.apply}
     *       （见上，字节码命中 0）⇒ <b>没人调 begin</b>；</li>
     *   <li>即便别的机器在<b>同一线程</b>上正处在自己的链里，{@code contextFor} 用的是
     *       {@code ctx.machine == machine} 的<b>引用相等</b>判断（{@code [字节码]} {@code if_acmpne}）
     *       ⇒ 对本机仍返回 null ⇒ 仍是 null 分支；</li>
     *   <li>{@code MULTIPLIERS} 是 {@code WeakHashMap}，{@code put} 会<b>覆盖</b>而不是累加
     *       ⇒ 每轮配方只留最后一次写入，不会跨轮积累。</li>
     * </ol>
     * ⇒ 在 null 分支里传我们自己的因子是<b>安全且精确</b>的（{@code recipe} 形参被忽略）。
     *
     * <h2>🔴 口径与等式（现行 = 队长 2026-09-21 改判 (Q)）</h2>
     * <b>我们的口径 =「每并行份（per-craft）」</b>，与 gtlcore {@code calculate} 同一种归一
     * （它那边是 {@code |EUt_cur|/|EUt_base|/max(1,realParallels)}）。写进 tracker 的两个数是：
     * <pre>
     *   耗时倍率 duration = L / d0            （L = N6 之后的真实时长 = max(1, dx, max(1, limitedDuration))，d0 = 原配方时长）
     *   耗能倍率 energy   = f × (d0 / L)      ← 队长改判 (Q)：分母用【原配方时长 d0】，不是引擎中间量
     *                       └ f = reductionFactor(gateBonus)（与 N5 同一个纯函数）
     *                       └ d0/L 与 duration = L/d0 【互为倒数、同源】：
     *                         两者都由 originDurationOf(parallelData) 这一个查找产出
     * </pre>
     * <b>推导（一行）</b>：
     * <pre>
     *   energy × duration = [f × d0/L] × [L/d0] = f          ✅ 恒成立
     * </pre>
     * <b>更完整的推导（含是否含并行数）</b>：
     * <pre>
     *   记 EUt_引擎 = 引擎装配出的单 tick 耗电（整批），p = 并行数，d0 = 原配方时长，
     *        L = N6 之后的真实时长（= max(1, dx, max(1, limitedDuration))），D = duration_引擎，baseEUt = 原配方单 tick 耗电。
     *
     *   ① 本工程这一步把 EUt 从 EUt_引擎 变成 EUt_final = EUt_引擎 × (D/L) × f
     *        （D/L 来自守恒反缩放；f 来自 N5）。
     *   ② 引擎自己的不变量（守恒反缩放的前提）：EUt_引擎 × D = baseEUt × d0 × p
     *        ⇒ EUt_引擎 = baseEUt × d0 × p / D。
     *   ③ 于是 EUt_final = baseEUt × d0 × p × f / L
     *        ⇒ 「每并行份的单 tick 耗电比」= EUt_final / (p × baseEUt) = f × d0 / L   ← **正是 (Q) 的 energy**
     *   ④ 「每并行份的总能量比」= (EUt_final × L) / (p × baseEUt × d0) = f
     *        ⇒ 与 ③ 相乘的 duration = L/d0 一起：energy × duration = f ✅
     * </pre>
     * <ul>
     *   <li><b>不含并行数</b>：p 在上面每一步的比值里都被约掉了（与 gtlcore {@code calculate} 同口径）——
     *       <b>整批</b>的总能量比 = `f × p`。</li>
     *   <li>✅ <b>(Q) 下等式恒成立</b>：`energy × duration = f` 与 `D` 无关 ⇒ 侧栏 20 / 60 两档乘积都 = `f`。</li>
     *   <li>🔴 <b>与「真乘进 EUt 的反缩放」是不同的量，名字必须分清</b>：
     *       <pre>
     *         energyRescaleFactor(D, L) = D/L   —— 【真实反缩放因子】，乘进 EUt，**保持 D/L 不许换成 d0/L**
     *         energy 里那个 d0/L               —— 【显示用】，分母是原配方时长 d0
     *       两者数值一般不等（默认档 D = 20、d0 = 200 ⇒ 差 10 倍）。
     *       若把真反缩放也换成 d0/L，守恒立刻被破坏（总能量会差 d0/D 倍）。</pre></li>
     *   <li><b>为什么 &gt;100% 是真话</b>：主机把原配方 200 tick 压到 20 tick 跑完，
     *       但总能量要守恒 ⇒ <b>单 tick 功率必须约 10 倍</b>；再乘 N5 的 `f = 0.5819` ⇒ `×5.8188`。
     *       抬头就如实画 <b>581.88%</b>（不许为好看钳回 100%）。</li>
     * </ul>
     *
     * <h3>🔴 作废项留档：上一版是 (P)（只留档、不生效）</h3>
     * <pre>
     *   —— 以下为队长裁决 ⓒ 首版（选 (i) 的 (P) 形式）写在代码里的原文，现已作废 ——
     *   耗能倍率 energy = f × (duration_引擎 / max(1, limitedDuration))
     *                     └ duration_引擎/max(1,limitedDuration) = energyRescaleFactor（与守恒反缩放同一个 helper）
     *   ⇒ 两行的乘积 = energy × duration = f × D / d0
     *   ⇒ 它等于「每并行份的总能量比（= f）」当且仅当 D == d0。
     * </pre>
     * <b>作废原因（队长改判 (Q) 的理由）</b>：选 (i) 的**唯一理由**是"`耗能 × 耗时 = 总能量比` 这个自验等式成立"，
     * 而 (P) 恰恰让它不成立；根因是 **(P) 的分母选错了基线** —— gtlcore 的 `calculate` 口径是相对
     * <b>原配方</b>（`baseRecipe`），而 (P) 的分母 `D` 是<b>引擎中间量</b>。
     * ⇒ 改为 `d0/L` 后等式恒成立；**默认档显示 `58.19% → 581.88%` 是"变真"、不是回归**，
     * 且与另一行自洽：`581.88% × 10% = 58.19% = f`。
     *
     * <h2>🔴 可读的代码守卫：探针法（先取一次当前值，再决定写法）</h2>
     * 上面三条是"推理"，而 {@code contextFor} 是 {@code private} 的，外面查不到 ——
     * 所以本方法再加一道<b>运行期</b>守卫，用两条分支的<b>可观测差别</b>来判断自己走了哪一支：
     * <pre>
     *   null 分支：MULTIPLIERS.put(…, multiply(DEFAULT, d3, d4)) —— multiply 每次都 new 一个新记录
     *              ⇒ 探针调用之后，Map 里的【值引用】一定变了
     *   context 分支：全程只动 ctx.captured，【完全不碰 MULTIPLIERS】
     *              ⇒ 探针调用之后，Map 里的【值引用】一点没变
     * </pre>
     * 于是：<b>先用 (1.0, 1.0) 探一次</b>（{@code multiply} 对累乘器是<b>单位元</b>，
     * 即使在 context 分支里也<b>不会污染</b> {@code ctx.captured}），再看值引用有没有变：
     * <ul>
     *   <li><b>变了</b> ⇒ 确认是 null 分支 ⇒ 再写真实因子（覆盖掉探针写下的 1.0/1.0）；</li>
     *   <li><b>没变</b> ⇒ 意外落进了 context 分支 ⇒ <b>绝不写我们的因子</b>
     *       （写了就是乘第二次 = 假数据），改为打一条 {@code [SHANHAI-ENGINE]} ERROR 并返回 ——
     *       宁可退化成 tracker 的既有值/上游兜底 {@code (1.0,1.0)}（无信息），也不高估减免。</li>
     * </ul>
     * ⚠️ 这里必须用<b>引用相等</b>（{@code ==}）比较，<b>不能</b>用 {@code Multipliers.equals}：
     * {@code Multipliers} 是 Java {@code record}，值相等会掩盖"到底有没有 put 过"这件事。
     * <p>🧾 代价：null 分支下多一次 Map 读写（每轮配方一次，非每 tick）。可忽略。
     *
     * <h2>🔴 诚实边界（红线）</h2>
     * 本方法<b>只写显示用的 {@code WeakHashMap}</b>，<b>不改配方的任何字段</b>：
     * 唯一的输入是数字（成本系数 / 时长因子），`built` 只作为被忽略的形参传入。
     *
     * @param parallelData    引擎本轮的并行数据（取第一条件为「原配方」的时长基准 d0）
     * @param gateBonus       主机专属槽门控等级（与 N5 步骤同源）
     * @param targetDuration  🔴 N6 之后的【真实时长 T】= {@code max(1, dx, max(1, limitedDuration))}（A 口径，下限）；
     *                        <b>不是</b>侧栏那个限定值 L —— {@code dx > L} 时短配方会被<b>拖长</b>，只有恰好相等时才等于 L
     *                        （2026-09-22 A 口径；本方法 javadoc 正文里凡写 {@code L} 处一律读作 {@code T}）。
     * @param built           进链配方（null 分支下该形参被忽略；传它只是为了语义清晰）
     *                       <p>⚠️ 本方法<b>不接收也不使用</b>引擎时长 D —— 队长改判 (Q) 后，
     *                       两行都相对<b>原配方</b>（d0），与"引擎中间量"无关。
     */
    private void captureEngineReduction(ParallelData parallelData, int gateBonus, int targetDuration,
                                        GTRecipe built) {
        try {
            final PrimordialOmegaEngineMachine host = getMachine();
            // 🔴 口径（队长 2026-09-21 改判 (Q)）：两行【互为倒数、同源】，全部来自 originDurationOf 那**一个**查找：
            //    · duration 因子 = T / d0
            //    · energy   因子 = f × (d0 / T)      ← f 与 N5 同一个纯函数；d0/T 与上式倒数
            //    等式：energy × duration = f × (d0/T) × (T/d0) = f  ✅ 恒成立（与 D 无关）
            //    ⚠️ 原文这里写作 {@code L}；N6 走 A 口径后，真实时长 T = max(1, dx, L) 是【下限】
            //       ⇒ 与 L 一般不等（dx > L 时短配方被拖长）⇒ 形参语义由 L 改成 T，**原文里的 L 一律读作 T**。
            //  🔴🔴 别混：真乘进 EUt 的反缩放因子是 PrimordialRecipeEffects.energyRescaleFactor(D, T) = D/T，
            //      **分母是我们的真实时长 T（由引擎时长 D 推出），不是 d0**。若把显示侧那套 d0/T
            //      用到真反缩放上，守恒立刻被破坏（总能量会差 d0/D 倍）。
            final int originDuration = originDurationOf(parallelData);
            final int target = Math.max(1, targetDuration);
            final double durationFactor = originDuration > 0 ? (double) target / (double) originDuration : 1.0D;
            final double energyFactor = PrimordialRecipeEffects.reductionFactor(gateBonus)
                    * (originDuration > 0 ? (double) originDuration / (double) target : 1.0D);

            // ── ① 探针：先取一次当前值，再决定写法 ──
            final RecipeMultiplierTracker.Multipliers before = RecipeMultiplierTracker.get(host).orElse(null);
            RecipeMultiplierTracker.captureReduction(host, built, 1.0D, 1.0D);
            final RecipeMultiplierTracker.Multipliers afterProbe = RecipeMultiplierTracker.get(host).orElse(null);
            if (afterProbe == before) {
                // 🔴 值引用没变 ⇒ 探针没写进 MULTIPLIERS ⇒ 我们落进了 context 分支。
                //    此时 ctx.captured 已经把我们的 (1.0,1.0) 乘进去了（乘 1 无副作用），
                //    但再传真实因子就会乘第二次 ⇒ 绝不允许。响亮报错 + 不写。
                ShanhaiMod.LOGGER.error("[SHANHAI-ENGINE] 显示因子的前置不变式被破坏："
                        + "RecipeMultiplierTracker.captureReduction 走的是 context 分支（ctx != null）。"
                        + "为避免把成本系数乘第二次（假数据），本次【不写】真实因子；"
                        + "抬头两行会退化成上游兜底值。配方数值不受影响。machine={}", host.getPos());
                return;
            }

            // ── ② 确认走的是 null 分支 ⇒ 写真实因子（覆盖探针的 1.0/1.0）──
            RecipeMultiplierTracker.captureReduction(host, built, energyFactor, durationFactor);
        } catch (Throwable t) {
            // 纯显示：任何异常都不允许影响配方装配本身。
            ShanhaiMod.LOGGER.error("[SHANHAI-ENGINE] 写显示因子时异常（已忽略，配方不受影响）", t);
        }
    }

    /**
     * 引擎本轮「原配方」的时长 <b>d0</b>（{@code ParallelData.getOriginRecipeList()} 的第一条——
     * 正是引擎自己算能量时用的那一批 {@code r.duration}）。
     *
     * <h2>🔴 为什么单独抽这个查找（防漂移）</h2>
     * 抬头两行<b>必须互为倒数、同源</b>（队长改判 (Q) 的等式 {@code energy × duration = f} 依赖这一点）：
     * <pre>
     *   duration 因子 = L / d0
     *   energy   因子 = f × (d0 / L)      ← d0 与上式【同一个来源】
     * </pre>
     * 若两处各自去 {@code getOriginRecipeList().get(0)}，将来一边改口径、另一边忘改，
     * 等式就会静默失效（本项目最忌讳的失败模式）⇒ 只此一个查找点。
     *
     * <h2>已知的近似（明写）</h2>
     * 多候选配方（{@code originRecipeList.size() > 1}）时，聚合后的"原时长"没有单一取值；
     * 这里<b>取第一条</b>为基准。单候选＝精确；多候选＝有意的近似。
     *
     * @return {@code d0}；列表为空 / 取不到 / 时长 ≤ 0 时返回 {@code 0}（调用方据此退化成 {@code 1.0} 无信息）
     */
    private static int originDurationOf(ParallelData parallelData) {
        final List<GTRecipe> origins = parallelData.getOriginRecipeList();
        if (origins == null || origins.isEmpty()) {
            return 0;
        }
        final GTRecipe origin = origins.get(0);
        return (origin == null || origin.duration <= 0) ? 0 : origin.duration;
    }

    /**
     * 一次性证据日志。
     *
     * <h2>为什么必须有它</h2>
     * 「换了引擎」这件事本身<b>没有可观察的外观</b>：机器照样转、配方照样出。
     * 若不给一条可 grep 的标记，验收时"引擎到底跑起来没有"就只能靠推断，
     * 而「多配方引擎没生效」与「生效了」在日志上长得<b>完全一样</b>（都是什么都没有）。
     * <p>所以这里在<b>第一次</b>由本引擎装配出配方时打一条 {@code [SHANHAI-ENGINE]} INFO，
     * 把四个效果的可对账数字一次给全：并行数 / 门控等级 / 时长 / EUt，
     * 并额外给出<b>守恒反缩放因子</b>与<b>引擎时长</b>。
     * <p>⚠️ <b>别把日志里那个"反缩放因子"当成抬头的耗能倍率</b>：队长改判 (Q) 之后，
     * 抬头耗能倍率 = {@code f × d0/L}（分母是<b>原配方时长</b>），而日志里这个反缩放因子 = {@code D/L}
     * （分母是<b>引擎时长</b>，是真正乘进 EUt 的那个）。日志把两者都印出来，正是为了让这条口径差
     * 可以被独立核对（默认档下 D=20 而 d0 可能是 200，两者差 10 倍）。
     * <p>只打一次（同 {@code ShanhaiInfiniteThreadDisplayMixin} 的 {@code shanhai$displayAnnounced} 做法），
     * 避免每轮配方刷屏。{@code latest.log} 里 grep {@code SHANHAI-ENGINE} 即可。
     */
    private void logEngineEvidence(ParallelData parallelData, int gateBonus, int targetDuration,
                                   int engineDuration, GTRecipe modified, int extraBonus) {
        if (shanhai$engineAnnounced) {
            return;
        }
        shanhai$engineAnnounced = true;
        try {
            long totalParallel = 0L;
            final long[] parallels = parallelData.getParallels();
            for (long p : parallels) {
                totalParallel += p;
            }
            // ⚠️ 2026-09-22：本方法第 3 个形参由 L（侧栏限定值）改成 T（N6 之后的真实时长）；
            //    日志里的标签同步把 L 改写成 T，并额外印出 d0 / D，方便独立核对三者关系。
            final double rescale = PrimordialRecipeEffects.energyRescaleFactor(engineDuration, targetDuration);
            final double f = PrimordialRecipeEffects.reductionFactor(gateBonus);
            // 抬头（Jade）耗能倍率 = f × d0/T —— 分母是【原配方时长 d0】，与耗时倍率 T/d0 互为倒数。
            final int originDuration = originDurationOf(parallelData);
            final double displayEnergy = originDuration > 0
                    ? f * ((double) originDuration / (double) Math.max(1, targetDuration))
                    : f;
            ShanhaiMod.LOGGER.info("[SHANHAI-ENGINE] 多配方引擎已接管主机配方装配："
                            + "候选配方 {} 条 / 实际并行 {} / 门控等级 {}（倍率 ×{}、成本系数 f ×{}）"
                            + "/ 时长 T {} tick（d0 原配方 {}、D 引擎 {}、T N6目标 {}）"
                            + "/ 守恒反缩放（D/T）×{}"
                            + "/ 抬头耗能倍率 f×(d0/T) = ×{} / EUt {}",
                    parallels.length,
                    totalParallel,
                    gateBonus,
                    // 🔴 2026-10-25 收口：日志这里原来用单参 outputMultiplier ⇒ 归墟下日志说 ×18、
                    // 实际乘 ×23（"日志印旧数"）。改用唯一算式，与生产链同一个数。
                    PrimordialRecipeEffects.productionMultiplierOf(gateBonus, extraBonus),
                    String.format(java.util.Locale.ROOT, "%.4f", f),
                    modified.duration,
                    originDuration,
                    engineDuration,
                    targetDuration,
                    String.format(java.util.Locale.ROOT, "%.4f", rescale),
                    String.format(java.util.Locale.ROOT, "%.4f", displayEnergy),
                    RecipeHelper.getInputEUt(modified));
        } catch (Throwable ignored) {
            // 纯诊断：任何异常都不允许影响配方装配本身。
        }
    }
}
