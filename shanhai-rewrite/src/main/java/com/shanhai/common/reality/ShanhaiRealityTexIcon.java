package com.shanhai.common.reality;

import net.minecraft.resources.ResourceLocation;

import java.util.Locale;

/**
 * 山海重构 · <b>「现实物品」图标的第 4 种形态：{@code tex:<ns>:<path>}（直接指定一张贴图）</b>。
 *
 * <h2>1. 为什么需要它（用户原话驱动的需求）</h2>
 * <p>用户原话：「<i>配方编辑器可以直接识别 config 里面的贴图，并且直接应用到现实物品上面去，
 * 这样就不需要换贴图重新构建了</i>」「<i>我的意思是这 5 张贴图放进 config，你可以改代码，
 * 但是改代码的内容是运行现实物品可以选择 config 里面的图标，而不是把图标放进 jar</i>」。
 * <p>在本次改动之前 {@code icon} 只有 3 种形态（见 {@link ShanhaiRealityItemTable#sanitizeIcon}）：
 * 空串（兜底色块）/ {@code builtin:K}（内置 16 张色块）/ {@code item:ns:id}（借某个物品的 BakedModel）。
 * <b>三种都指向"jar 里已有的东西"</b> ⇒ 想换一张玩家自己丢进来的 png，只有重新构建 jar 一条路。
 * 第 4 种形态 {@code tex:} 直接指向<b>一条贴图路径</b>，于是它可以落在
 * {@code config/shanhai/} 这个由 {@code ShanhaiConfigResourcePack} 挂上去的客户端资源包里
 * ⇒ <b>不用改代码、不用重新构建</b>。
 *
 * <h2>2. 为什么单独一个类（而不是塞进 {@code ShanhaiRealityItemTable}）</h2>
 * <ul>
 *   <li><b>要能被离线自检直接跑</b>：本类除 {@link ResourceLocation} 外不碰任何 Minecraft 运行期东西
 *       （没有 FML、没有 GL、没有 {@code @OnlyIn}），所以可以在裸 JVM 里 {@code javac + java} 验证
 *       路径规范化与校验规则（报告里的「自检」一节就是这么做的）。而
 *       {@code ShanhaiRealityItemTable} 的静态初始化会碰 Gson/日志，不适合当离线探针的载体；</li>
 *   <li><b>规则只有一处</b>：{@code sanitizeIcon}（写盘/网络两侧共用）与
 *       {@code RealityOverrides.resolve}（渲染）都调本类，避免"两边各写一套正则然后慢慢分叉"。</li>
 * </ul>
 *
 * <h2>3. 落盘/网络里的规范形态</h2>
 * <p>{@code tex:<namespace>:<path>}，其中 {@code <path>} 是<b>图集 sprite id 的路径段</b>，即
 * <b>不带 {@code textures/} 前缀、不带 {@code .png} 后缀</b>：
 * <pre>
 *   玩家丢的文件                                   config 资源包里的位置
 *   config/shanhai/assets/shanhai/textures/item/temporal_particle.png
 *        ↓ 资源包把它暴露成 assets/shanhai/textures/item/temporal_particle.png
 *        ↓ 被 minecraft:blocks 图集的 directory 源（source=item, prefix=item/）缝进去
 *   图集 sprite id = shanhai:item/temporal_particle
 *   落盘 icon      = tex:shanhai:item/temporal_particle
 * </pre>
 * <p>玩家手填时最自然的三种写法都会被规范到同一个值（见 {@link #normalize}）：
 * <pre>
 *   tex:shanhai:textures/item/temporal_particle.png   （照抄文件路径）
 *   tex:shanhai:item/temporal_particle                （规范形态）
 *   tex:temporal_particle                             （省略 ns ⇒ 默认 shanhai，省略 item/ ⇒ 自动补）
 * </pre>
 *
 * <h2>4. 🔴 只接受 {@code item/} 与 {@code block/} 开头</h2>
 * <p>因为 {@code assets/minecraft/atlases/blocks.json}（证据：{@code client-extra.jar} 里那份）只把
 * <pre>
 *   { "type": "directory", "source": "block", "prefix": "block/" }
 *   { "type": "directory", "source": "item",  "prefix": "item/"  }
 * </pre>
 * 这两棵目录缝进方块/物品图集；其余路径（{@code textures/gui/...} 等）根本不会进图集，
 * 而物品图标的 BakedModel 只能从图集里取 sprite（见 {@code ShanhaiRealityItemModels.TexIconModel}）。
 * <b>收下它 = 让它在运行期静默画不出来</b> ⇒ 在校验这一层就拒掉，并在面板上把原因写清楚。
 *
 * <h2>5. 与既有三种形态的关系</h2>
 * <p><b>零影响</b>：空串 / {@code builtin:K} / {@code item:ns:id} 的解析结果与改动前逐字节相同
 * （{@link ShanhaiRealityItemTable#sanitizeIcon} 里只是在它们旁边多了一条分支，原有分支一行未动）。
 */
public final class ShanhaiRealityTexIcon {

    /** 落盘/网络里的前缀（小写，与另外三种形态同一风格）。 */
    public static final String PREFIX = "tex:";

    /** 省略命名空间时用的默认值（= 本 mod 自己的 ns，config 短路径也映射到它）。 */
    public static final String DEFAULT_NAMESPACE = "shanhai";

    /** 只允许这两个目录前缀（理由见类注释第 4 节）。 */
    private static final String ITEM_DIR = "item/";
    private static final String BLOCK_DIR = "block/";

    /** {@code textures/} 前缀（玩家照抄文件路径时会有）。 */
    private static final String TEXTURES_DIR = "textures/";

    /** {@code .png} 后缀（玩家照抄文件路径时会有）。 */
    private static final String PNG_EXT = ".png";

    /**
     * 本形态的字符上限。
     *
     * <p>必须小于 {@link ShanhaiRealityItemTable#MAX_ICON_CHARS}（= 96）：那个是三种形态共用的外层闸门，
     * 而 {@code tex:} 的 4 个前缀字符要额外占位。最长的一条真实值：
     * {@code tex:shanhai:block/fluid/negative_mass_flow_flow} = 46 字，余量充足。
     */
    public static final int MAX_CHARS = 92;

    private ShanhaiRealityTexIcon() {}

    // ------------------------------------------------------------------ 判定

    /** 这个串是不是"想写成 {@code tex:} 形态"（不判合法性，只判意图；前缀大小写不敏感）。 */
    public static boolean isTex(String raw) {
        if (raw == null) {
            return false;
        }
        final String v = raw.trim();
        return v.length() >= PREFIX.length() && v.regionMatches(true, 0, PREFIX, 0, PREFIX.length());
    }

    // ------------------------------------------------------------------ 规范化（唯一判据）

    /**
     * 把玩家给的任意写法规范成落盘形态 {@code tex:<ns>:<path>}。
     *
     * @param raw 原始串（可能带 {@code textures/}、{@code .png}、反斜杠、多余斜杠、大写）
     * @return 规范形态；<b>不合法一律返回空串</b>（与另外三种形态"认不出就当空"的口径一致）
     */
    public static String normalize(String raw) {
        if (!isTex(raw)) {
            return "";
        }
        String body = raw.trim().substring(PREFIX.length()).trim();
        if (body.isEmpty()) {
            return "";
        }
        // 反斜杠（Windows 路径）先归一成斜杠，再统一小写：MC 的 ResourceLocation 只收 [a-z0-9_./-]
        body = body.replace('\\', '/').toLowerCase(Locale.ROOT);

        String namespace;
        String path;
        final int colon = body.indexOf(':');
        if (colon < 0) {
            namespace = DEFAULT_NAMESPACE;
            path = body;
        } else {
            namespace = body.substring(0, colon).trim();
            path = body.substring(colon + 1).trim();
        }
        path = cleanPath(path);
        if (namespace.isEmpty() || path.isEmpty()) {
            return "";
        }
        if (!startsWithAllowedDir(path)) {
            return "";
        }
        // 最后交给 MC 自己的校验器：ns/path 的字符集由它判，不自己造一套正则
        final ResourceLocation rl = ResourceLocation.tryParse(namespace + ":" + path);
        if (rl == null) {
            return "";
        }
        final String canonical = PREFIX + rl.getNamespace() + ":" + rl.getPath();
        return canonical.length() > MAX_CHARS ? "" : canonical;
    }

    /**
     * 清洗路径段：去首尾空白与首部斜杠、去掉 {@code textures/} 前缀、去掉 {@code .png}、
     * 折叠重复斜杠；若最终不含 {@code /}（例如只写了 {@code temporal_particle}），
     * <b>自动补 {@code item/}</b>（玩家的心智模型就是"物品图标"）。
     *
     * <h3>🔴 顺序是有判据的（被自检 ⑦ 抓到过一次）</h3>
     * <p>"补 {@code item/}" 必须在"去尾斜杠"<b>之前</b>做。反过来的话
     * {@code item/} 会先被削成 {@code item}（此时不含 {@code /}），于是被补成
     * {@code item/item} —— 一个"目录"被静默当成了一个叫 item 的文件。
     * 现在的做法：{@code item/} 保持含 {@code /} 进到最后一律判空。
     */
    private static String cleanPath(String rawPath) {
        String p = rawPath == null ? "" : rawPath.trim();
        while (p.startsWith("/")) {
            p = p.substring(1);
        }
        if (p.startsWith(TEXTURES_DIR)) {
            p = p.substring(TEXTURES_DIR.length());
        }
        if (p.endsWith(PNG_EXT)) {
            p = p.substring(0, p.length() - PNG_EXT.length());
        }
        while (p.contains("//")) {
            p = p.replace("//", "/");
        }
        if (p.isEmpty()) {
            return "";
        }
        // 只写了文件名 ⇒ 当成 textures/item/<file>（先把目录补上，再去尾斜杠：理由见上面的"顺序"）
        if (!p.contains("/")) {
            p = ITEM_DIR + p;
        }
        while (p.endsWith("/")) {
            p = p.substring(0, p.length() - 1);
        }
        return p;
    }

    /** 路径是否落在图集真正会缝的两个目录里。 */
    public static boolean startsWithAllowedDir(String path) {
        if (path == null) {
            return false;
        }
        return path.startsWith(ITEM_DIR) || path.startsWith(BLOCK_DIR);
    }

    // ------------------------------------------------------------------ 给渲染层用

    /**
     * 规范形态 → <b>图集 sprite 的 ResourceLocation</b>（{@code shanhai:item/temporal_particle}）。
     *
     * @return 不合法返回 {@code null}（调用方应当退回兜底色块，而不是画一张错的图）
     */
    public static ResourceLocation sprite(String canonical) {
        if (!isTex(canonical)) {
            return null;
        }
        final String body = canonical.trim().substring(PREFIX.length()).trim();
        final ResourceLocation rl = ResourceLocation.tryParse(body);
        return rl != null && startsWithAllowedDir(rl.getPath()) ? rl : null;
    }

    /**
     * 规范形态 → 那张贴图<b>在资源包里的完整资源路径</b>（{@code shanhai:textures/item/temporal_particle.png}）。
     *
     * <p>用途：面板上给人看"这一格到底指向哪个文件"，以及给"图集里还没缝进来"时的诊断日志用。
     */
    public static ResourceLocation textureFile(String canonical) {
        final ResourceLocation sprite = sprite(canonical);
        if (sprite == null) {
            return null;
        }
        return new ResourceLocation(sprite.getNamespace(),
                TEXTURES_DIR + sprite.getPath() + PNG_EXT);
    }

    /** 给人看的短标签（面板状态行/tooltip 用；不合法返回"（无）"）。 */
    public static String displayLabel(String canonical) {
        final ResourceLocation sprite = sprite(canonical);
        return sprite == null ? "§8（无）" : "§f" + sprite;
    }

    // ------------------------------------------------------------------ 自检

    /**
     * 离线可跑的自检（<b>不碰运行期</b>，裸 JVM 即可）：8 条正/负对照。
     *
     * <p>判据写死成"期望值"，而不是"再算一遍"—— 否则检查器与被检查物共用同一套错公式会永远自洽
     * （本工程 2026-09-20 的血账）。
     */
    public static String selfCheck() {
        final StringBuilder bad = new StringBuilder();
        int pass = 0;
        final int total = 8;

        // ① 正对照：规范形态原样通过
        final String c1 = normalize("tex:shanhai:item/temporal_particle");
        if ("tex:shanhai:item/temporal_particle".equals(c1)) {
            pass++;
        } else {
            bad.append(" 正对照A失败：规范形态没有原样通过 -> \"").append(c1).append("\";");
        }
        // ② 正对照：照抄文件路径（带 textures/ 与 .png）被规范化
        final String c2 = normalize("tex:shanhai:textures/item/temporal_particle.png");
        if ("tex:shanhai:item/temporal_particle".equals(c2)) {
            pass++;
        } else {
            bad.append(" 正对照B失败：带 textures/ 与 .png 的写法没被规范化 -> \"").append(c2).append("\";");
        }
        // ③ 正对照：省略 ns 与目录（只写文件名）被补全成默认 ns + item/
        final String c3 = normalize("tex:temporal_particle");
        if ("tex:shanhai:item/temporal_particle".equals(c3)) {
            pass++;
        } else {
            bad.append(" 正对照C失败：只写文件名没被补全 -> \"").append(c3).append("\";");
        }
        // ④ 正对照：block/ 目录也接受（流体贴图就在这棵树下）
        final String c4 = normalize("tex:shanhai:block/fluid/negative_mass_flow");
        if ("tex:shanhai:block/fluid/negative_mass_flow".equals(c4)) {
            pass++;
        } else {
            bad.append(" 正对照D失败：block/ 目录被拒 -> \"").append(c4).append("\";");
        }
        // ⑤ 负对照 A：不是 tex: 前缀 ⇒ 一律空（不许把 item:/builtin: 吃进来）
        if (normalize("item:minecraft:diamond").isEmpty()
                && normalize("builtin:3").isEmpty()
                && normalize("minecraft:diamond").isEmpty()) {
            pass++;
        } else {
            bad.append(" 负对照A没响：非 tex: 前缀被当成了 tex;");
        }
        // ⑥ 负对照 B：图集不认识的目录（gui/、models/）必须被拒
        if (normalize("tex:shanhai:gui/foo").isEmpty()
                && normalize("tex:shanhai:models/item/foo").isEmpty()
                && normalize("tex:shanhai:textures/gui/foo.png").isEmpty()) {
            pass++;
        } else {
            bad.append(" 负对照B没响：图集不会缝的目录被放行了;");
        }
        // ⑦ 负对照 C：空体 / 只有前缀 / 只有目录 / 非法字符（大写已被小写化，这里用空格与中文）
        if (normalize("tex:").isEmpty()
                && normalize("tex:   ").isEmpty()
                && normalize("tex:shanhai:item/").isEmpty()
                && normalize("tex:shanhai:item/中文.png").isEmpty()
                && normalize("tex:shanhai:item/a b.png").isEmpty()) {
            pass++;
        } else {
            bad.append(" 负对照C没响：空体/空文件名/非法字符没有全被拒;");
        }
        // ⑧ 负对照 D：超长路径被拒（外层 MAX_ICON_CHARS 是 96，本形态自留 92）
        final StringBuilder longPath = new StringBuilder("tex:shanhai:item/");
        while (longPath.length() <= MAX_CHARS) {
            longPath.append('a');
        }
        if (normalize(longPath.toString()).isEmpty()
                && "tex:shanhai:item/temporal_particle".length() <= MAX_CHARS
                && MAX_CHARS < ShanhaiRealityItemTable.MAX_ICON_CHARS) {
            pass++;
        } else {
            bad.append(" 负对照D没响：超长路径没有被拒，或本形态上限没给外层上限留余量;");
        }

        return "tex_icon_selftest " + pass + "/" + total + " PASS=" + (pass == total)
                + "（判据：规范形态原样通过／抄文件路径被规范化／只写文件名被补全／block 目录接受／"
                + "非 tex 前缀不吃／图集不缝的目录被拒／空体与非法字符被拒／超长被拒且上限给外层留余量）"
                + (bad.length() > 0 ? " FAILED:" + bad : "");
    }
}
