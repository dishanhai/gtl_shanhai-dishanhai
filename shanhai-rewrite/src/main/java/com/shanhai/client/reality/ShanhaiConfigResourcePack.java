package com.shanhai.client.reality;

import com.shanhai.ShanhaiMod;
import com.shanhai.common.reality.ShanhaiRealityItemTable;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.AddPackFindersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Consumer;

/**
 * 山海重构 · <b>把 {@code <gameDir>/config/shanhai/} 注册成一个【客户端资源包】</b>。
 *
 * <h2>1. 这一条就是用户要的"不用重新构建"</h2>
 * <p>用户原话：「<i>配方编辑器可以直接识别 config 里面的贴图，并且直接应用到现实物品上面去，
 * 这样就不需要换贴图重新构建了</i>」「<i>…运行现实物品可以选择 config 里面的图标，而不是把图标放进 jar</i>」。
 * <p>做法：把 config 目录注册进 {@code PackType.CLIENT_RESOURCES}，于是
 * {@code config/shanhai/assets/shanhai/textures/item/temporal_particle.png}
 * 对游戏来说就等于 {@code shanhai:textures/item/temporal_particle.png} —— 和 jar 里的贴图<b>完全同权</b>，
 * 会被 {@code minecraft:blocks} 图集的 {@code directory/item} 源缝进去，变成 sprite
 * {@code shanhai:item/temporal_particle}，然后被 {@code tex:shanhai:item/temporal_particle} 直接引用。
 * <b>整个过程不碰 jar、不重新构建。</b>
 *
 * <h2>2. 🔴 时序（"多久生效"的依据，全部来自字节码，不是猜的）</h2>
 * <pre>
 * Minecraft.&lt;init&gt;   （javap -p -c 实测偏移）
 *   895: ClientModLoader.begin(this, this.resourcePackRepository, this.resourceManager)
 *          └─ 里面: ResourcePackLoader.loadResourcePacks(...) 然后
 *             ModLoader.postEvent(new AddPackFindersEvent(PackType.CLIENT_RESOURCES, repo::addPackFinder))
 *                  ↑ 本类就是在这里把 RepositorySource 交给 PackRepository
 *   902: PackRepository.reload()
 *          └─ discoverAvailable() → 遍历所有 RepositorySource（含本类那一个）→ 再 rebuildSelected()
 * </pre>
 * ⇒ <b>"注册"发生在"第一次资源加载"之前</b>，所以游戏启动时 config 里的 png 就已经在包里了；
 * 之后每一次 <b>资源重载</b> 都会重新跑一遍 {@code RepositorySource}（见下条），新丢进去的 png 也就会被收进来。
 *
 * <h2>3. 为什么要 {@code required = true}（"alwaysActive"到底靠什么）</h2>
 * <p>{@code PackRepository.rebuildSelected} 的字节码是这样的（{@code javap -p -c}）：
 * <pre>
 *   for (Pack pack : this.available.values())
 *      if (pack.isRequired() &amp;&amp; !list.contains(pack))
 *          pack.getDefaultPosition().insert(list, pack, identity(), false);
 * </pre>
 * ⇒ <b>强制被选中靠的是 {@code Pack#isRequired()}，不是 {@code PackSource}</b>。
 * 「自动加入」这个语义（{@code PackSource#shouldAddAutomatically}）在 1.20.1 只影响"要不要推荐"，
 * 不影响是否选中。所以这里：
 * <ul>
 *   <li>{@code required = true} ⇒ 玩家关不掉、也不需要去资源包界面手动启用；</li>
 *   <li>{@code Pack.Info.hidden = true} ⇒ 不出现在资源包选择界面里（不给玩家制造"这个包我能删"的错觉）；</li>
 *   <li>{@code Pack.Position.TOP} ⇒ 优先级最高（同一路径它压过别的包；这样"我放进 config 的图"
 *       一定会赢过 jar 里的同名图 —— 符合直觉）；</li>
 *   <li>{@code PackSource.BUILT_IN} ⇒ 归到"内置"一类，资源包界面的分类里不会跑到"服务器"那一栏去。</li>
 * </ul>
 *
 * <h2>4. 不需要 {@code pack.mcmeta}</h2>
 * <p>走 {@link Pack#create} 而不是 {@code Pack.readMetaAndCreate}：直接给一个 {@link Pack.Info}
 * （描述 + pack_format + 隐藏），于是整个流程根本不读 {@code pack.mcmeta}。
 * 这对用户很关键 —— 他只是把 png 拷进 config，<b>不会知道要去写 mcmeta</b>；若走 readMetaAndCreate，
 * 缺 mcmeta 会让 {@code Pack} 构造返回 {@code null}（原版只是打一行 error），包就永远挂不上。
 *
 * <h2>4.1 为什么用 {@link SharedConstants#RESOURCE_PACK_FORMAT} 而不用
 * {@code getCurrentVersion().getPackVersion(...)}</h2>
 * <p>后者<b>会抛</b>：{@code SharedConstants.getCurrentVersion()} 在"游戏版本还没设置"时抛
 * {@code IllegalStateException: Game version not set}（离线探针实测到了）。
 * 虽然本事件是 {@code Minecraft.<init>} 里发出的、那时 Bootstrap 已经跑过，理论上不会抛，
 * 但这个"理论上"没有收益而多了一条能静默废掉整个功能的失败路径。
 * {@code RESOURCE_PACK_FORMAT} 是<b>编译期常量</b>（1.20.1 = 15），离线可读、永不抛
 * （证据：temp/reality-fluid-tab/selftest 的探针输出 {@code RESOURCE_PACK_FORMAT=15}）。
 *
 * <h2>5. 🔴 边界（不许含糊）</h2>
 * <ul>
 *   <li><b>已有文件</b>：游戏启动时就在包里（第一次资源加载之前注册完毕）；</li>
 *   <li><b>新丢进去的文件</b>：必须发生一次<b>客户端资源重载</b>才进包。触发方式三种，
 *       <b>都不需要重启游戏</b>：① 游戏内 {@code F3+T}；② 本 mod 面板里的「重载 config 贴图」按钮
 *       （见 {@link #requestReload()}）；③ 资源包界面点一次"完成"。</li>
 *   <li>🔴 {@code /reload} 命令<b>不是</b>客户端资源重载 —— 它只重载服务端数据包，<b>贴图不会变</b>。
 *       这一点必须对玩家写清楚，否则他会以为"我 /reload 了怎么没用"。</li>
 *   <li>本类<b>只做客户端资源</b>，不注册 {@code PackType.SERVER_DATA}（图标是纯客户端渲染的事）。</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = ShanhaiMod.MOD_ID, value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ShanhaiConfigResourcePack {

    /** 日志前缀（可 grep）。 */
    public static final String PREFIX = "[SHANHAI-CFGPACK]";

    /**
     * 包的 id。稳定不变 —— {@code PackRepository} 用 id 记住"上次选中了谁"，
     * 改成动态 id（比如带时间戳）会让每次重启都像换了一个新包。
     */
    public static final String PACK_ID = "shanhai_config_textures";

    /** 资源包里/界面上显示的名字（中文在前，符合本项目"所有名字优先中文在前"的红线）。 */
    public static final String PACK_TITLE = "山海 · config 贴图（自动挂载）";

    private ShanhaiConfigResourcePack() {}

    // ------------------------------------------------------------------ 挂载

    @SubscribeEvent
    public static void onAddPackFinders(AddPackFindersEvent event) {
        try {
            if (event.getPackType() != PackType.CLIENT_RESOURCES) {
                // 服务端数据那一次（ServerPacksSource 发出来的）与我们无关：老老实实什么都不做。
                return;
            }
            event.addRepositorySource(ShanhaiConfigResourcePack::loadPacks);
            final Path root = root();
            ShanhaiMod.LOGGER.info("{} pack_finder_registered id={} root={} exists={} | {}",
                    PREFIX, PACK_ID, root, Files.isDirectory(root),
                    ShanhaiConfigPackResources.describe(root));
        } catch (Throwable t) {
            // 挂不上 ≠ 游戏不能玩：所有 tex: 图标会退回兜底色块（有日志可查），绝不连累启动。
            ShanhaiMod.LOGGER.error("{} pack_finder_register_failed err={}", PREFIX, t.toString(), t);
        }
    }

    /**
     * {@link java.util.function.Consumer} 回调：每次 {@code PackRepository.reload()} 都会被问到一次。
     *
     * <p>注意这一次是<b>每次重载都会跑</b>的（不是只在启动时跑），所以这里每回都重新读一次目录状态 ——
     * 这正是"新丢的 png 在一次资源重载之后就能用"的实现方式。
     */
    private static void loadPacks(Consumer<Pack> acceptor) {
        try {
            final Path root = root();
            if (!Files.isDirectory(root)) {
                // 目录还没建（全新实例）：静默跳过即可，别刷屏。
                return;
            }
            final int format = SharedConstants.RESOURCE_PACK_FORMAT;
            final Pack.Info info = new Pack.Info(
                    Component.literal(PACK_TITLE), format, format, FeatureFlagSet.of(), true);
            final Pack pack = Pack.create(
                    PACK_ID,
                    Component.literal(PACK_TITLE),
                    true,                                   // required ⇒ rebuildSelected 强制选中
                    id -> new ShanhaiConfigPackResources(PACK_ID, root),
                    info,
                    PackType.CLIENT_RESOURCES,
                    Pack.Position.TOP,                      // 最高优先级
                    false,
                    PackSource.BUILT_IN);
            if (pack == null) {
                ShanhaiMod.LOGGER.error("{} pack_create_null id={} root={} format={} -> config 贴图本回不生效",
                        PREFIX, PACK_ID, root, format);
                return;
            }
            acceptor.accept(pack);
            ShanhaiMod.LOGGER.info("{} pack_accepted id={} format={} required=true hidden=true position=TOP",
                    PREFIX, PACK_ID, format);
        } catch (Throwable t) {
            ShanhaiMod.LOGGER.error("{} pack_load_failed err={}", PREFIX, t.toString(), t);
        }
    }

    // ------------------------------------------------------------------ 给面板/命令用的口子

    /** config 资源包的根目录（与 {@code creative_items.json} 同一个数据根）。 */
    public static Path root() {
        return ShanhaiRealityItemTable.dir();
    }

    /**
     * 请求一次<b>客户端资源重载</b>（等价于玩家按 {@code F3+T}）。
     *
     * <p>用途：面板上那个「重载 config 贴图」按钮 —— 玩家丢完 png 不想记快捷键时点它即可。
     * <b>不会重启游戏、不会重进世界。</b>
     *
     * @return true = 已经把请求交给 {@code Minecraft#reloadResourcePacks()}；
     *         false = 当前不在客户端主题上（例如还没进主菜单）或调用抛了异常
     */
    public static boolean requestReload() {
        try {
            final net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
            if (mc == null) {
                ShanhaiMod.LOGGER.warn("{} reload_request_skipped reason=no_minecraft_instance", PREFIX);
                return false;
            }
            mc.reloadResourcePacks();
            ShanhaiMod.LOGGER.info("{} reload_requested (等价 F3+T：重建资源包列表 + 重新缝图集)", PREFIX);
            return true;
        } catch (Throwable t) {
            ShanhaiMod.LOGGER.error("{} reload_request_failed err={}", PREFIX, t.toString(), t);
            return false;
        }
    }

    /** 一行读数（面板状态行/开机日志）：包根 + 两种结构各有多少 png。 */
    public static String statsLine() {
        return ShanhaiConfigPackResources.describe(root());
    }
}
