// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.config;

import com.shanhai.ShanhaiMod;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.config.ModConfigEvent;

/**
 * <b>GTMAdvancedHatch 的 6 个配置项</b> —— 原文件用的是 {@code dev.toma.configuration}（第三方配置库），
 * 那个库在本整合包里<b>不存在</b>，而这份配置只有 6 个字段、被 8 处引用、全部是"读字段"。
 *
 * <h2>为什么必须改写（不是"想换"）</h2>
 * <pre>
 * 编译现场：AHConfig.java:4 错误: 程序包 dev.toma.configuration 不存在
 *           @Config / @Configurable / @Comment / @Range 全部找不到符号
 * 证据：扫遍实例 99 个 jar（含 jarjar 内嵌）都没有 {@code dev/toma/configuration/} 这个包
 * </pre>
 *
 * <h2>改法：换成 Forge 自带的 {@link ForgeConfigSpec}，<b>字段名与默认值逐字保留</b></h2>
 * 8 处引用（{@code AHConfig.INSTANCE.isDisplayNoFixCrashWarning} 等）<b>一行都不用改</b>：
 * <ul>
 *   <li>{@code AHMachines:462} ／ {@code ConfigurableDualHatchPartMachine:469} ／
 *       {@code ConfigurableItemBusPartMachine:377} ／ {@code GadgetCopyPasteGT:110} ／
 *       {@code BuildingUtilsGT:53,64} ／ {@code FormatUtil:121} ／ {@code BuildingUtilsMixin:30}</li>
 * </ul>
 *
 * <h2>三条实现约束（照做，别简化）</h2>
 * <ol>
 *   <li>🔴 <b>{@code INSTANCE} 必须在 {@link #init()} 里<b>立刻</b>给一份带默认值的实例</b> ——
 *       Forge 的配置值要等 {@link ModConfigEvent} 之后才可读，而 {@code AHMachines} 在<b>机器注册期</b>
 *       就会读它（§{@code :462}）。先给默认值 ⇒ 注册期永不 NPE；配置到了再覆盖。</li>
 *   <li>取值只在 {@link ModConfigEvent} 里回填，<b>不改字段类型</b>（保持 public 可变字段，
 *       这样调用点既不用 getter，也不需要感知配置系统换了）。</li>
 *   <li><b>任何取值的异常都不许把加载打崩</b> —— 配置读失败就保持默认值，只打一行 WARN
 *       （这是可选功能，不值得为它崩启动）。</li>
 * </ol>
 */
@Mod.EventBusSubscriber(modid = ShanhaiMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public class AHConfig {

    /** 单例（带默认值；配置到达后由 {@link #onConfigChanged} 覆盖）。 */
    public static AHConfig INSTANCE = new AHConfig();

    /** 上游原有的锁对象（保留同名，可能有外部按名字引用）。 */
    public static final Object lock = new Object();

    // ---------------------------------------------------------------- Forge 配置

    private static final ForgeConfigSpec.BooleanValue DISPLAY_NO_FIX_WARNING;
    private static final ForgeConfigSpec.ConfigValue<String> ENERGY_JADE_FORMAT;
    private static final ForgeConfigSpec.ConfigValue<String> MONITOR_ZERO_FORMAT;
    private static final ForgeConfigSpec.IntValue BUILDING_GADGET_MAX_POWER;
    private static final ForgeConfigSpec.BooleanValue BUILDING_GADGET_BUILD_AE2;
    private static final ForgeConfigSpec.IntValue CONFIGURABLE_FLUID_IO_TICK;
    private static final ForgeConfigSpec SPEC;

    static {
        final ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        b.comment("从 GTMAdvancedHatch 移植过来的配置项（MIT）。")
                .push("gtmadvancedhatch");

        DISPLAY_NO_FIX_WARNING = b
                .comment("是否显示大安培卡顿警告。这里主要是给 gtl 以外的整合包使用的配置项，默认为 true。",
                        "如果你制作的整合包修复相关 bug，且可以无障碍使用大安培电网仓，请设为 false。")
                .define("isDisplayNoFixCrashWarning", true);

        ENERGY_JADE_FORMAT = b
                .comment("能量槽显示的格式（Jade/TOP 上的那行）。")
                .define("energyJadeFormatPartern", "%s/%s");

        MONITOR_ZERO_FORMAT = b
                .comment("无线电网监视器净功率为 0 时显示的文本，不要太长！！！")
                .define("WirelessEnergyMonitorZeroFormat", "0");

        BUILDING_GADGET_MAX_POWER = b
                .comment("默认是一般复制工具的 100 倍容量：100M。")
                .defineInRange("buildingGadgetMaxPower", 100_000_000, 100, 2_147_483_647);

        BUILDING_GADGET_BUILD_AE2 = b
                .comment("复制工具是否能建造 AE 线缆、终端等原先不能复制的东西（技术问题只能无消耗）。")
                .define("buildingGadgetBuildAE2", false);

        CONFIGURABLE_FLUID_IO_TICK = b
                .comment("可配置流体仓、可配置总成的流体自动输入输出间隔（越小越快），默认：5。")
                .defineInRange("configurableFluidIOTick", 5, 1, 5);

        SPEC = b.pop().build();
    }

    // ---------------------------------------------------------------- 上游同名公开字段
    // 🔴 下面这些字段的**名字与默认值与原 mod 逐字一致**，8 处引用直接读它们。

    public boolean isDisplayNoFixCrashWarning = true;

    public String energyJadeFormatPartern = "%s/%s";

    public String WirelessEnergyMonitorZeroFormat = "0";

    public int buildingGadgetMaxPower = 100_000_000;

    public boolean buildingGadgetBuildAE2 = false;

    public int configurableFluidIOTick = 5;

    public AHConfig() {}

    /**
     * 注册配置并先给一份默认实例。
     *
     * <p>由 {@code GTMAdvancedHatch#init} 在 mod 构造器里调用（那正是 Forge 允许注册配置的时机）。
     */
    public static void init() {
        synchronized (lock) {
            try {
                ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, SPEC,
                        "gtmadvancedhatch-common.toml");
            } catch (Throwable t) {
                // 已经注册过 / 上下文不可用 ⇒ 不重复注册，保持默认值即可
                ShanhaiMod.LOGGER.warn("[SHANHAI-AHATCH] config_register_failed err={}（沿用默认值）", t.toString());
            }
            if (INSTANCE == null) {
                INSTANCE = new AHConfig();
            }
        }
    }

    /** 配置加载/重载后把文件里的值回填到公开字段（失败就保持默认）。 */
    @SubscribeEvent
    public static void onConfigChanged(ModConfigEvent event) {
        try {
            if (event.getConfig().getSpec() != SPEC) {
                return;
            }
            final AHConfig c = new AHConfig();
            c.isDisplayNoFixCrashWarning = DISPLAY_NO_FIX_WARNING.get();
            c.energyJadeFormatPartern = ENERGY_JADE_FORMAT.get();
            c.WirelessEnergyMonitorZeroFormat = MONITOR_ZERO_FORMAT.get();
            c.buildingGadgetMaxPower = BUILDING_GADGET_MAX_POWER.get();
            c.buildingGadgetBuildAE2 = BUILDING_GADGET_BUILD_AE2.get();
            c.configurableFluidIOTick = CONFIGURABLE_FLUID_IO_TICK.get();
            INSTANCE = c;
            ShanhaiMod.LOGGER.info("[SHANHAI-AHATCH] config_loaded file={} warning={} fluidIOTick={} gadgetMax={}",
                    event.getConfig().getFileName(), c.isDisplayNoFixCrashWarning,
                    c.configurableFluidIOTick, c.buildingGadgetMaxPower);
        } catch (Throwable t) {
            ShanhaiMod.LOGGER.warn("[SHANHAI-AHATCH] config_apply_failed err={}（沿用默认值）", t.toString());
        }
    }
}
