package com.shanhai.common.luck;

/**
 * 概率场采样器的<b>三种玩具模式</b>常量与文案（纯 JDK，零 MC 依赖 ⇒ 可离线 javac 单编 + 自检）。
 *
 * <h2>模式表（用户 2026-11-29 规格，逐字）</h2>
 * <pre>
 *   ① 作物生长 —— 「拿概率场采样器对空气shift右键，打开其面板，选择作物生长，切换模式，右键某一作物即可加速其生长（1tick跳下一阶段）」
 *   ② 雷劈指定 —— 「依然切换模式，右键任意地方，在雷暴天就把雷打在这里」
 *   ③ 耐久附魔 —— 「切换模式，放入背包自动对所有附魔有耐久的物品生效」
 * </pre>
 * 附魔台那条（shift 右键附魔台）是<b>独立入口</b>，不占模式位 ⇒ 这里只有 1/2/3。
 *
 * <h2>为什么模式数是 3 而不是 4</h2>
 * 用户规格里「附魔」写在功能 ①，但它明确说的是「玩家拿概率场采样器 shift右键附魔台」——
 * 那是<b>对着某个方块</b>的动作，与「对空气 shift 右键开面板切模式」是两条不同的入口，
 * 所以模式面板只列这三条。把附魔塞进模式表会造出一个"选了附魔模式再去点附魔台"的多余步骤。
 */
public final class ShanhaiLuckMode {

    /** ① 作物生长（右键作物 ⇒ 下一 tick 跳到下一生长阶段）。 */
    public static final int CROP = 1;
    /** ② 雷劈指定（右键任意位置 ⇒ 雷暴天那一格落雷）。 */
    public static final int LIGHTNING = 2;
    /** ③ 耐久附魔（放在背包 ⇒ 附魔了耐久的物品不再掉耐久）。 */
    public static final int DURABILITY = 3;

    /** 合法下界（含）。 */
    public static final int MIN = CROP;
    /** 合法上界（含）。 */
    public static final int MAX = DURABILITY;
    /** 默认模式：作物（① 是用户规格里最先说的一条）。 */
    public static final int DEFAULT = CROP;

    private ShanhaiLuckMode() {
    }

    /** 越界一律回落到 {@link #DEFAULT}（坏存档不许让采样器进入一个不存在的模式）。 */
    public static int clamp(int mode) {
        return mode >= MIN && mode <= MAX ? mode : DEFAULT;
    }

    /** 面板上每一行的标题（中文字面串：服务端没有语言表，两侧渲染必须逐字节相同）。 */
    public static String label(int mode) {
        switch (clamp(mode)) {
            case LIGHTNING:
                return "② 雷劈指定 —— 右键任意位置，雷暴天把雷打在这里";
            case DURABILITY:
                return "③ 耐久附魔 —— 放进背包，附魔了耐久的物品不再掉耐久";
            case CROP:
            default:
                return "① 作物生长 —— 右键某一作物，下一 tick 跳到下一生长阶段";
        }
    }

    /** 聊天/日志里那一句短名。 */
    public static String shortName(int mode) {
        switch (clamp(mode)) {
            case LIGHTNING:
                return "雷劈指定";
            case DURABILITY:
                return "耐久附魔";
            case CROP:
            default:
                return "作物生长";
        }
    }

    /** 语言键（中文 lang 里已补；面板走字面串，这个键给 tooltip / 聊天用）。 */
    public static String langKey(int mode) {
        switch (clamp(mode)) {
            case LIGHTNING:
                return "item.shanhai.probability_field_sampler.mode.lightning";
            case DURABILITY:
                return "item.shanhai.probability_field_sampler.mode.durability";
            case CROP:
            default:
                return "item.shanhai.probability_field_sampler.mode.crop";
        }
    }

    /**
     * 离线自检（判据驱动同一份字节码）：越界回落、三种模式互不相同、label 非空。
     *
     * @return {@code ""} = 全部通过；否则是失败原因（调用方打日志，不许静默）
     */
    public static String selfTest() {
        if (clamp(0) != DEFAULT || clamp(-7) != DEFAULT || clamp(99) != DEFAULT) {
            return "clamp 未把越界值回落到 DEFAULT";
        }
        for (int m = MIN; m <= MAX; m++) {
            if (clamp(m) != m) {
                return "clamp 把合法值 " + m + " 改掉了";
            }
            if (label(m) == null || label(m).isEmpty()) {
                return "label(" + m + ") 为空";
            }
            if (shortName(m) == null || shortName(m).isEmpty()) {
                return "shortName(" + m + ") 为空";
            }
        }
        if (shortName(CROP).equals(shortName(LIGHTNING))
                || shortName(LIGHTNING).equals(shortName(DURABILITY))
                || shortName(CROP).equals(shortName(DURABILITY))) {
            return "三种模式的短名重复了";
        }
        if (langKey(CROP).equals(langKey(LIGHTNING)) || langKey(LIGHTNING).equals(langKey(DURABILITY))) {
            return "三种模式的语言键重复了";
        }
        return "";
    }
}
