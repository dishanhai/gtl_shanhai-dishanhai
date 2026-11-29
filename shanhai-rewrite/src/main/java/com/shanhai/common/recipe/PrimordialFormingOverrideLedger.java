package com.shanhai.common.recipe;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * 山海重构 · <b>「编辑器覆盖文件」只读账本</b>（{@code config/shanhai/recipe_overrides.json}）。
 *
 * <h2>它是为什么存在的</h2>
 * {@link PrimordialFormingRecipeProbe} 的期望值原来是
 * <pre>期望 = 声明值 + 编辑器追加条数</pre>
 * —— 这个式子<b>只加不减</b>。而游戏内配方编辑器也会写 {@code op=remove}
 * （实测 2026-11-13 就有 3 条 {@code gtceu:primordial_matter_forming} 被删掉），
 * 于是期望值被抬高 3，探针就报"配方没全部进表"——<b>其实是账目口径错，不是配方丢了</b>。
 * 本类把覆盖文件里三类操作分开记账，让"现查数"能和"账目"逐项对齐。
 *
 * <h2>🔴 判定口径：只看配方表的<b>结果</b>，不看日志、不看字段</h2>
 * <ul>
 *   <li>{@code op=add} 生效 ⇔ 该 id <b>在</b>配方表里（{@code present.contains(id)}）；</li>
 *   <li>{@code op=remove} 生效 ⇔ 该 id <b>不在</b>配方表里；</li>
 *   <li>{@code op=set} 只改内容、不改条数 ⇒ 只统计"目标还在不在"，不参与条数差。</li>
 * </ul>
 * 刻意<b>不</b>看 id 里有没有 {@code new_recipe_} 字样（那是命名约定，不是证据）；
 * 也刻意<b>不</b>构造 {@code ResourceLocation}——本类只用"id 字符串逐字相等"与"路径前缀"，
 * 这样它<b>不需要初始化任何 Minecraft 类</b>，于是能在裸 JVM 里离线自证
 * （{@code temp\probe-20261129\selftest\OverlaySelfTest.java}）。
 *
 * <h2>🔴 只读</h2>
 * 只 {@code Files.readString}，不写、不改、不创建任何文件；任何异常都被收进 {@link #err}，
 * 由调用方决定怎么报（<b>绝不静默当成"0 条"</b>）。
 */
public final class PrimordialFormingOverrideLedger {

    /** 覆盖文件相对游戏目录的路径。 */
    public static final String RELATIVE_PATH = "config/shanhai/recipe_overrides.json";

    /** 读盘状态：{@code read} / {@code read(path_mismatch=N)} / {@code missing} / {@code not_object} / {@code no_entries} / {@code error} / {@code no_type}。 */
    public String state = "unread";
    /** 出错时的异常串（空串 = 没出错）。 */
    public String err = "";
    /** 实际读的绝对路径。 */
    public String path = "";

    public int addEntries;
    public int addPresent;
    public int removeEntries;
    public int removeApplied;
    public int removeNotApplied;
    public int setEntries;
    public int setPresent;
    public int setMissing;

    /** 覆盖文件里"不是本类型"的条目数（用来证明类型过滤真的生效了）。 */
    public int otherTypeSkipped;
    /** type 字段说是本类型、但 id 路径不在本类型下的条数（交叉校验，只报告）。 */
    public int pathMismatch;
    /** 连 {@code ns:path} 形状都不对的 id 条数（只报告）。 */
    public int malformedIds;

    /** {@code op=add} 里"表里没有"的 id（最多 8 条，样例）。 */
    public final List<String> addMissingIds = new ArrayList<>();
    /** {@code op=remove} 里"表里还在"的 id（最多 8 条，样例）—— 这些是 remove <b>没生效</b>。 */
    public final List<String> removeNotAppliedIds = new ArrayList<>();

    private PrimordialFormingOverrideLedger() {}

    /** 读到东西了吗（{@code missing}/{@code error} 都不算）。 */
    public boolean readable() {
        return state.startsWith("read");
    }

    /** 一行状态（日志用）。 */
    public String stateLine() {
        return "state=" + state + (path.isEmpty() ? "" : (" path=" + path));
    }

    /**
     * 读一份账本。
     *
     * @param typeId  本类型的注册 id（{@code gtceu:primordial_matter_forming}）；{@code null} ⇒ 直接 {@code no_type}
     * @param present 配方表里本类型的<b>全部 id 字符串</b>（{@code String.valueOf(recipe.getId())}）
     */
    public static PrimordialFormingOverrideLedger read(String typeId, Set<String> present) {
        final PrimordialFormingOverrideLedger out = new PrimordialFormingOverrideLedger();
        if (typeId == null) {
            out.state = "no_type";
            out.err = "本类型没注册（ShanhaiRecipeTypes.PRIMORDIAL_MATTER_FORMING == null）";
            return out;
        }
        try {
            // 离线自证用的路径覆盖（生产路径永远是 null ⇒ 走 GAMEDIR，行为与没有这一行一致）
            final String override = System.getProperty("shanhai.pform.overlay");
            final Path p = override != null && !override.isEmpty()
                    ? Path.of(override)
                    : net.minecraftforge.fml.loading.FMLPaths.GAMEDIR.get().resolve(RELATIVE_PATH);
            out.path = String.valueOf(p);
            if (!Files.isRegularFile(p)) {
                out.state = "missing";
                return out;
            }
            final JsonElement rootEl = JsonParser.parseString(Files.readString(p, StandardCharsets.UTF_8));
            if (rootEl == null || !rootEl.isJsonObject()) {
                out.state = "not_object";
                return out;
            }
            final JsonElement entriesEl = rootEl.getAsJsonObject().get("entries");
            if (entriesEl == null || !entriesEl.isJsonArray()) {
                out.state = "no_entries";
                return out;
            }
            final String typePath = typePathOf(typeId);
            final JsonArray entries = entriesEl.getAsJsonArray();
            for (JsonElement e : entries) {
                if (e == null || !e.isJsonObject()) {
                    continue;
                }
                final JsonObject o = e.getAsJsonObject();
                final String op = strOf(o, "op");
                final String idStr = strOf(o, "id");
                final String typeStr = strOf(o, "type");
                if (op == null || idStr == null) {
                    continue;
                }
                if (!typeId.equals(typeStr)) {
                    out.otherTypeSkipped++;
                    continue;
                }
                final int colon = idStr.indexOf(':');
                if (colon <= 0 || colon >= idStr.length() - 1) {
                    out.malformedIds++;
                    continue;
                }
                final String idPath = idStr.substring(colon + 1);
                if (typePath != null && !idPath.startsWith(typePath + "/")) {
                    out.pathMismatch++;
                }
                final boolean inTable = present != null && present.contains(idStr);
                switch (op) {
                    case "add" -> {
                        out.addEntries++;
                        if (inTable) {
                            out.addPresent++;
                        } else if (out.addMissingIds.size() < 8) {
                            out.addMissingIds.add(idStr);
                        }
                    }
                    case "remove" -> {
                        out.removeEntries++;
                        if (!inTable) {
                            out.removeApplied++;
                        } else {
                            out.removeNotApplied++;
                            if (out.removeNotAppliedIds.size() < 8) {
                                out.removeNotAppliedIds.add(idStr);
                            }
                        }
                    }
                    case "set" -> {
                        out.setEntries++;
                        if (inTable) {
                            out.setPresent++;
                        } else {
                            out.setMissing++;
                        }
                    }
                    default -> {
                        // 未知 op：不猜，忽略
                    }
                }
            }
            out.state = out.pathMismatch > 0 ? ("read(path_mismatch=" + out.pathMismatch + ")") : "read";
            return out;
        } catch (Throwable t) {
            out.state = "error";
            out.err = t.toString();
            return out;
        }
    }

    /** {@code gtceu:foo} ⇒ {@code foo}（recipe id 的路径前缀）。 */
    public static String typePathOf(String typeId) {
        if (typeId == null) {
            return null;
        }
        final int c = typeId.indexOf(':');
        return c < 0 ? typeId : typeId.substring(c + 1);
    }

    /** 读一个 JSON 字符串字段（缺键/非原始类型 ⇒ {@code null}）。 */
    private static String strOf(JsonObject o, String key) {
        if (o == null || !o.has(key) || !o.get(key).isJsonPrimitive()) {
            return null;
        }
        try {
            return o.get(key).getAsString();
        } catch (Throwable t) {
            return null;
        }
    }

    // ------------------------------------------------------------------ 期望值算式与判据（纯函数，可离线自证）

    /**
     * 期望条数算式：<b>声明 + addApplied − removeApplied</b>。
     *
     * <p>2026-11-29 修：原算式是 {@code 声明 + 编辑器追加}，<b>只加不减</b> —— 而编辑器也会写
     * {@code op=remove}（本实例 2026-11-13 删了 3 条本类型配方）⇒ 期望值恒被抬高，把
     * <b>账目口径不符</b>错报成"配方没进表"（假红把真问题淹掉）。
     * 三段全部从本类的账本现算，<b>一个数字都不写死</b>。
     */
    public static int expectedCount(int declared, int addApplied, int removeApplied) {
        return declared + addApplied - removeApplied;
    }

    /**
     * 条数判据：{@code actual == 声明 + add − remove}。
     *
     * <p>抽成纯函数是为了能被<b>负对照</b>直接喂假输入（见 {@link #verdictSelfCheck()}）——
     * 证明"新算式没有把红变绿的开关"，同时"真丢配方"照样红。
     */
    public static boolean countVerdict(int actual, int declared, int addApplied, int removeApplied) {
        return actual == expectedCount(declared, addApplied, removeApplied);
    }

    /**
     * 判据自身的负对照（<b>纯算术</b>、零成本、每次开机都该跑）。
     *
     * <p>三组固定样本，用的是本实例的真实读数（声明 2460 / 现查 2460 / add 3 / remove 3）：
     * <ol>
     *   <li>把 {@code removeApplied} 人为改成 <b>0</b> ⇒ 期望变 2463 ⇒ 必须判<b>红</b>；</li>
     *   <li>恢复成 <b>3</b> ⇒ 期望 2460 ⇒ 必须判<b>绿</b>；</li>
     *   <li>真丢 3 条（现查 2457，账本三段都对）⇒ 必须判<b>红</b>（新算式没有掩盖真丢配方）。</li>
     * </ol>
     */
    public static String verdictSelfCheck() {
        final boolean redWhenRemoveDropped = !countVerdict(2460, 2460, 3, 0);
        final boolean greenWhenRestored = countVerdict(2460, 2460, 3, 3);
        final boolean realLossStillRed = !countVerdict(2457, 2460, 3, 3);
        final boolean pass = redWhenRemoveDropped && greenWhenRestored && realLossStillRed;
        return "判据负对照 pass=" + pass
                + "（removeApplied 人为改 0 ⇒ 期望 2463 ⇒ 判红=" + redWhenRemoveDropped
                + "；恢复 3 ⇒ 期望 2460 ⇒ 判绿=" + greenWhenRestored
                + "；真丢 3 条(现查 2457) ⇒ 判红=" + realLossStillRed + "）";
    }
}
