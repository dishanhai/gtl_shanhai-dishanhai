package com.shanhai.client.reality;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.resources.IoSupplier;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Stream;

/**
 * 山海重构 · <b>把 {@code config/shanhai/} 当客户端资源包时用的 {@link PackResources}</b>。
 *
 * <h2>1. 它比 {@link PathPackResources} 多的那一条能力</h2>
 * <p>{@link PathPackResources} 只会按原版布局找文件：请求 {@code shanhai:textures/item/x.png}
 * （{@code PackType.CLIENT_RESOURCES}）⇒ 读 {@code <root>/assets/shanhai/textures/item/x.png}。
 * <p>但玩家的真实直觉是<b>直接往 config 里丢</b>，不想先建三层 {@code assets/shanhai/}：
 * <pre>
 *   config/shanhai/textures/item/x.png            ← 短路径（本类补上 assets/shanhai/ 前缀）
 *   config/shanhai/assets/shanhai/textures/item/x.png  ← 标准结构（父类本来就吃）
 * </pre>
 * 两条路径暴露出来的资源 id 完全相同。本类的策略是<b>"标准结构优先，短路径兜底"</b>：
 * 只有当父类在标准位置<b>找不到</b>时，才去短路径看一眼 —— 所以即便玩家两处都放了文件，
 * 行为也仍是标准结构胜出（不会出现"改动悄悄换了谁的优先级"）。
 *
 * <h2>2. 为什么继承 {@link PathPackResources} 而不是 implements {@link PackResources}</h2>
 * <p>{@code PackResources} 在 Forge 下还要求实现 {@code IForgePackResources} 的方法与
 * {@code getMetadataSection}；继承父类只需覆写 3 个方法（{@code getResource} /
 * {@code listResources} / {@code getNamespaces}），其余行为（{@code packId} / {@code isBuiltin} /
 * {@code close}）全部与"官方实现"逐字节一致 —— 也就是说<b>本类不会引入第二种资源读取语义</b>。
 *
 * <h2>3. 安全边界</h2>
 * <p>短路径映射只用 {@link ResourceLocation} 的 {@code path} 段拼本地路径，并且：
 * <ol>
 *   <li>只对命名空间 {@value #SHORT_NAMESPACE} 生效（别的命名空间一律走父类）；</li>
 *   <li>拼出来的路径先 {@code normalize} 再校验 {@code startsWith(root)} —— 挡住
 *       {@code ../..} 这类越界（{@code ResourceLocation} 的字符集其实允许 {@code .} 与 {@code /}，
 *       所以这一层必须自己加）；</li>
 *   <li>只暴露真实存在的普通文件。</li>
 * </ol>
 *
 * <h2>4. 它不做什么</h2>
 * <p>不做缓存、不解析 mcmeta、不写文件 —— 纯只读转发。{@code pack.mcmeta} 也不需要存在：
 * 上层用 {@code Pack.create(...)} 直接给 {@code Pack.Info}，绕开"读 mcmeta"那一步
 * （见 {@link ShanhaiConfigResourcePack}）。
 */
public final class ShanhaiConfigPackResources extends PathPackResources {

    /** 短路径映射只服务的命名空间（= 本 mod）。 */
    public static final String SHORT_NAMESPACE = "shanhai";

    /** 资源的目录名（{@code PackType.CLIENT_RESOURCES} = {@code assets}）。 */
    private static final String ASSETS_DIR = "assets";

    /** 包根目录（父类的 root 是 private ⇒ 自己留一份）。 */
    private final Path root;

    public ShanhaiConfigPackResources(String packId, Path root) {
        super(packId, root, false);
        this.root = root;
    }

    // ------------------------------------------------------------------ 读单个资源

    @Override
    public IoSupplier<InputStream> getResource(PackType type, ResourceLocation location) {
        final IoSupplier<InputStream> standard = super.getResource(type, location);
        if (standard != null) {
            return standard;
        }
        if (type != PackType.CLIENT_RESOURCES || !SHORT_NAMESPACE.equals(location.getNamespace())) {
            return null;
        }
        final Path file = resolveShort(location);
        // 🔴 这里必须用 IoSupplier.create(file) 而不能用 PathPackResources.getResource(location, file)：
        // 那个静态重载的第二个参数是【命名空间的根目录】（它会把 location 的路径再拼上去），
        // 传一个文件进去会拼成 <file>/textures/item/x.png ⇒ 永远读不到。
        // 实测证据：static(rl, rootDir)=2 而 static(rl, file)=-1（temp/reality-fluid-tab 的探针输出）。
        return file == null ? null : IoSupplier.create(file);
    }

    /** {@code shanhai:textures/item/x.png} ⇒ {@code <root>/textures/item/x.png}（越界/不存在 ⇒ null）。 */
    private Path resolveShort(ResourceLocation location) {
        try {
            final Path candidate = this.root.resolve(location.getPath()).normalize();
            if (!candidate.startsWith(this.root)) {
                return null;                     // 越界：绝不把 root 外的文件暴露给资源系统
            }
            return Files.isRegularFile(candidate) ? candidate : null;
        } catch (Throwable t) {
            return null;
        }
    }

    // ------------------------------------------------------------------ 列目录（图集/资源重载靠它）

    /**
     * 把短路径那棵树也列进 {@code shanhai} 命名空间。
     *
     * <p>🔴 这一条是"贴图能被缝进图集"的关键之一：{@code SpriteLoader} 不会去 {@code getResource}
     * 逐个试探，它是<b>列目录</b>（{@code listResources("textures", ...)}）拿到候选清单再缝合的
     * ⇒ 只实现 {@link #getResource} 而不实现本方法的话，短路径里的 png 会被"看得见但缝不进去"。
     */
    @Override
    public void listResources(PackType type, String namespace, String path,
                              PackResources.ResourceOutput output) {
        super.listResources(type, namespace, path, output);
        if (type != PackType.CLIENT_RESOURCES || !SHORT_NAMESPACE.equals(namespace)) {
            return;
        }
        final Path base;
        try {
            base = this.root.resolve(path == null ? "" : path).normalize();
            if (!base.startsWith(this.root) || !Files.isDirectory(base)) {
                return;
            }
        } catch (Throwable t) {
            return;
        }
        try (Stream<Path> walk = Files.walk(base, 12)) {
            walk.filter(Files::isRegularFile).forEach(file -> emit(file, output));
        } catch (Throwable ignored) {
            // 列目录失败 = 这一次少几个候选，不影响游戏；绝不在这里抛（资源重载期抛会中断整次重载）
        }
    }

    private void emit(Path file, PackResources.ResourceOutput output) {
        try {
            String rel = this.root.relativize(file).toString().replace('\\', '/');
            final ResourceLocation location = ResourceLocation.tryParse(SHORT_NAMESPACE + ":" + rel);
            if (location == null) {
                return;
            }
            // 同 getResource 里的理由：直接给文件建 IoSupplier，不要走"第二个参数是根目录"的那个静态重载。
            output.accept(location, IoSupplier.create(file));
        } catch (Throwable ignored) {
            // 同上：单个文件出问题只丢这一个候选
        }
    }

    // ------------------------------------------------------------------ 命名空间

    /**
     * 让 {@code shanhai} 这个命名空间"存在"。
     *
     * <p>父类是从 {@code <root>/assets/*} 的目录名推命名空间的 ⇒ 只建了短路径
     * （{@code <root>/textures/...}）时它会返回空集合，于是 {@code listResources} 根本不会被问到
     * {@code shanhai} 这个名字。这里在检测到短路径那棵树存在时补上它。
     */
    @Override
    public Set<String> getNamespaces(PackType type) {
        final Set<String> namespaces = new LinkedHashSet<>(super.getNamespaces(type));
        if (type == PackType.CLIENT_RESOURCES && Files.isDirectory(this.root.resolve("textures"))) {
            namespaces.add(SHORT_NAMESPACE);
        }
        return namespaces;
    }

    // ------------------------------------------------------------------ 只读诊断

    /** 一行读数（开机日志用：确认"挂的到底是哪棵树、有几张 png"）。 */
    public static String describe(Path root) {
        int itemPng = countPng(root.resolve(ASSETS_DIR).resolve(SHORT_NAMESPACE).resolve("textures").resolve("item"));
        int itemPngShort = countPng(root.resolve("textures").resolve("item"));
        return "root=" + root + " standard_item_png=" + itemPng + " short_item_png=" + itemPngShort;
    }

    private static int countPng(Path dir) {
        if (dir == null || !Files.isDirectory(dir)) {
            return 0;
        }
        try (Stream<Path> walk = Files.walk(dir, 6)) {
            return (int) walk.filter(p -> {
                final String n = p.getFileName() == null ? "" : p.getFileName().toString();
                return n.endsWith(".png") && Files.isRegularFile(p);
            }).count();
        } catch (IOException | RuntimeException e) {
            return -1;
        }
    }
}
