package com.shanhai.common.reality;

import com.gregtechceu.gtceu.api.gui.GuiTextures;
import com.lowdragmc.lowdraglib.gui.widget.LabelWidget;
import com.lowdragmc.lowdraglib.gui.widget.TextFieldWidget;
import com.lowdragmc.lowdraglib.gui.widget.WidgetGroup;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

/**
 * 图标选择器（覆盖在「自己新增物品」面板上的一层）。<b>交互逻辑照 FTB Quests 的
 * {@code SelectQuestObjectScreen}（数据库物品选择）那一套</b>，只借交互、不引依赖。
 *
 * <h2>照搬的四条交互（用户点单）</h2>
 * <ol>
 *   <li><b>顶部搜索框实时过滤</b> —— 中文显示名 或 id 都能搜（他平时按中文名找东西）；清空即回到全量；</li>
 *   <li><b>下面一大片物品网格</b> —— 每行 8 格、18px 图标、有翻页（见下"为什么是翻页不是滚动条"）、
 *       hover 出物品名 tooltip；</li>
 *   <li><b>点一格 = 选中</b>，被选的那格高亮；顶部有"当前已选"的预览格（<b>不显示数量</b>）；</li>
 *   <li><b>底部「接受 / 取消」</b> —— 只有「接受」才把图标写回当前槽位并立刻生效；「取消」什么都不改。</li>
 * </ol>
 *
 * <h2>🆕 两个来源页签（2026-11，用户原话驱动）</h2>
 * <p>用户原话：「<i>我的意思是这 5 张贴图放进 config，你可以改代码，但是改代码的内容是运行现实物品
 * 可以选择 config 里面的图标，而不是把图标放进 jar</i>」。
 * <p>于是在原来那一页（物品）旁边多了一页<b>贴图</b>：
 * <ul>
 *   <li><b>物品</b>（{@value #SOURCE_ITEM}）：数据源 = {@code ForgeRegistries.ITEMS}，选中后写
 *       {@code item:ns:id}。这一页的行为与改动前<b>逐条相同</b>（候选集合、排序、排除项、写回值都没动）；</li>
 *   <li><b>贴图</b>（{@value #SOURCE_TEX}）：数据源 = 资源管理器里 {@code textures/item/} 下的<b>所有 png</b>
 *       （{@code ResourceManager#listResources}）—— jar 里的和 {@code config/shanhai/} 里被
 *       {@code ShanhaiConfigResourcePack} 挂成资源包的那些<b>天然都在里面</b>，
 *       因为对资源系统来说它们就是同一种东西。选中后写 {@code tex:ns:path}。</li>
 * </ul>
 * <p>🔴 <b>页签只切可见性，不重建控件</b>：两页的格子、按钮在构造期一次性建好，
 * 切换时只 {@code setVisible/setActive}（用户明确要求"页签切换不重建控件"）。
 *
 * <h2>🔴 为什么是【翻页】而不是滚动条</h2>
 * LDLib 有 {@code DraggableScrollableWidgetGroup}，但本工程既有界面的分页写法（配方编辑器）已经
 * 在真机上验过，而"滚动组里放 80 个自绘控件"没验过；本屏的判据是<b>"能不能选到东西"</b>，
 * 所以选低风险那条。用户原话是"有滚动条/翻页"（两种都行）。
 *
 * <h2>🔴 候选从哪里来（物品页）</h2>
 * 数据源 = <b>{@code ForgeRegistries.ITEMS}</b>（全部已注册物品），<b>不是</b>创造栏那一批。
 * 理由：
 * <ul>
 *   <li>创造栏那一批是本 mod 自己列的（{@code ShanhaiCreativeModeTabs#fill}），里面有机器定义、
 *       流体桶这些"创造栏里才有"的东西；而<b>图标只能借已注册物品的贴图</b>，
 *       {@code ForgeRegistries.ITEMS} 才是"已注册物品"的完备集合；</li>
 *   <li>创造栏的 displayItems 是<b>缓存过的</b>（重建时机由我们控制），拿它当数据源会把
 *       "图标选择器的候选"绑到"创造栏什么时候重建"上 —— 平白多一条依赖。</li>
 * </ul>
 * 排除项：{@code minecraft:air}（不是东西）、<b>本 mod 的 128 个现实物品壳</b>
 * （它们的图标本身来自这张表，选它等于递归；报告里写明了）。
 *
 * <h2>🔴 为什么没有数量栏</h2>
 * 因为这里选的是<b>图标（一张贴图）</b>，不是"往槽位里塞一个物品栈"。
 * 数量属于 {@code ItemStack}，而占位物品的堆叠上限是<b>槽位自己的字段</b>（面板上那个「堆叠」输入框）。
 * 把数量放进图标选择器会让人以为"选 3 个钻石图标就给我 3 个钻石"，那是错的。
 *
 * <h2>🔴 贴图页的时效边界（不许含糊）</h2>
 * <p>列表来自 {@code ResourceManager}，而它只认<b>当前这一次资源加载</b>索引到的文件。
 * 所以：<b>玩家刚丢进 {@code config/shanhai/} 的新 png，必须先做一次客户端资源重载才会出现在这里，
 * 也才会被缝进图集、画得出来</b>。本页为此给了一个「重载贴图」按钮（= {@code F3+T} 的程序化版本），
 * 点完即生效，<b>不需要重启游戏、不需要重进世界</b>。详见
 * {@code ShanhaiConfigResourcePack#requestReload()}。
 */
public final class ShanhaiCreativeIconPicker extends WidgetGroup {

    /** 网格列数（用户点单：每行 8 格左右）。 */
    private static final int COLS = 8;
    /** 网格行数。 */
    private static final int ROWS = 10;
    /** 每格步进（18px 图标 + 2px 间隙）。 */
    private static final int STEP = 20;
    /** 每页格数。 */
    private static final int PAGE = COLS * ROWS;

    private static final int GRID_X = 6;
    private static final int GRID_Y = 66;

    /** 来源：物品（借用已注册物品的图标）。 */
    public static final int SOURCE_ITEM = 0;
    /** 来源：贴图（直接指向资源包/jar 里的一张 png）。 */
    public static final int SOURCE_TEX = 1;

    private final ShanhaiCreativeItemsPanel panel;

    // ---- 物品页 ----
    private final ShanhaiCreativeWidgets.IconCell[] cells = new ShanhaiCreativeWidgets.IconCell[PAGE];
    private final ItemStack[] pageStacks = new ItemStack[PAGE];
    /** 全量候选（第一次打开时才建）。 */
    private final List<ItemStack> all = new ArrayList<>();
    /** 过滤后的候选。 */
    private final List<ItemStack> filtered = new ArrayList<>();

    // ---- 贴图页 ----
    private final ShanhaiCreativeWidgets.TexCell[] texCells = new ShanhaiCreativeWidgets.TexCell[PAGE];
    /** 每格对应的规范 {@code tex:} 串（空串 = 这一格没东西）。 */
    private final String[] pageTex = new String[PAGE];
    /** 全量贴图候选（每次打开/重载后重建 —— 文件可能刚被丢进来）。 */
    private final List<String> texAll = new ArrayList<>();
    private final List<String> texFiltered = new ArrayList<>();

    private int source = SOURCE_ITEM;
    private String search = "";
    private int page;
    private int picked = -1;

    private TextFieldWidget searchField;
    /** 🆕 贴图页的手填路径框（支持 {@code ns:item/x.png}、{@code textures/item/x.png}、只写文件名）。 */
    private TextFieldWidget manualField;
    /**
     * 手填框的"当前文本"。
     *
     * <p>🔴 本工程踩过的坑：{@code TextFieldWidget} 的 {@code textResponder} 在客户端这份上不一定被调
     * （见 {@link #updateScreen} 里对搜索框的修法），所以<b>不能用 {@code this.manualText} 当"权威值"</b>，
     * 它的唯一用途是喂给构造器的显示 supplier，**每 tick 从控件现取**再写回来（于是 supplier 返回的
     * 永远是控件自己已有的那个串，不会冲掉玩家正在输入的内容）。真正的取值一律读
     * {@code manualField.getCurrentString()}。
     */
    private String manualText = "";
    private String manualStatus = "";

    private ShanhaiCreativeWidgets.Preview preview;
    private LabelWidget previewLabel;
    private LabelWidget countLabel;
    private LabelWidget emptyLabel;
    private LabelWidget manualStatusLabel;
    /** 贴图页才可见的那一组控件（页签切换时整组切 visible/active）。 */
    private final List<com.lowdragmc.lowdraglib.gui.widget.Widget> texOnlyWidgets = new ArrayList<>();
    private final List<com.lowdragmc.lowdraglib.gui.widget.Widget> itemOnlyWidgets = new ArrayList<>();
    private ShanhaiCreativeWidgets.TextButton itemTab;
    private ShanhaiCreativeWidgets.TextButton texTab;

    public ShanhaiCreativeIconPicker(ShanhaiCreativeItemsPanel panel) {
        super(0, 0, ShanhaiCreativeItemsPanel.W, ShanhaiCreativeItemsPanel.H);
        this.panel = panel;
        this.setBackground(GuiTextures.BACKGROUND);

        this.addWidget(new LabelWidget(6, 4, "§f选择图标 §7（点一格选中，再按「接受」）"));

        // ---- 来源页签（只切可见性，不重建控件）----
        this.itemTab = new ShanhaiCreativeWidgets.TextButton(224, 2, 52, 16,
                () -> "§f物品", () -> this.switchSource(SOURCE_ITEM));
        this.texTab = new ShanhaiCreativeWidgets.TextButton(280, 2, 52, 16,
                () -> "§f贴图", () -> this.switchSource(SOURCE_TEX));
        this.addWidget(this.itemTab);
        this.addWidget(this.texTab);

        this.searchField = new TextFieldWidget(6, 20, 240, 16, () -> this.search, value -> {
            this.search = value == null ? "" : value;
            this.page = 0;
            this.picked = -1;
            this.refresh();
        });
        this.searchField.setMaxStringLength(48);
        this.addWidget(this.searchField);
        this.addWidget(new ShanhaiCreativeWidgets.TextButton(250, 20, 60, 16, () -> "清除搜索", () -> {
            this.search = "";
            this.page = 0;
            this.picked = -1;
            if (this.searchField != null) {
                this.searchField.setCurrentString("");
            }
            this.refresh();
        }));

        this.addWidget(new LabelWidget(6, 44, "§7当前已选："));
        this.preview = new ShanhaiCreativeWidgets.Preview(76, 42);
        this.preview.stack(this::pickedStack);
        this.preview.sprite(this::pickedSprite);
        this.addWidget(this.preview);
        // 🔴 LabelWidget 的 supplier 默认不逐帧重取 ⇒ 必须 setClientSideWidget()，否则"当前已选"永远停在第一帧
        this.previewLabel = new LabelWidget(98, 46, this::pickedText);
        this.previewLabel.setClientSideWidget();
        this.addWidget(this.previewLabel);

        // ---- 物品格 ----
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLS; c++) {
                final int j = r * COLS + c;
                final ShanhaiCreativeWidgets.IconCell cell = new ShanhaiCreativeWidgets.IconCell(
                        GRID_X + c * STEP, GRID_Y + r * STEP);
                cell.stack(() -> this.pageStacks[j]);
                cell.tooltip(() -> this.tooltipOf(j));
                cell.onClick(() -> this.click(j));
                this.addWidget(cell);
                this.cells[j] = cell;
                this.itemOnlyWidgets.add(cell);
            }
        }

        // ---- 贴图格（与物品格同坐标，靠 visible 二选一）----
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLS; c++) {
                final int j = r * COLS + c;
                final ShanhaiCreativeWidgets.TexCell cell = new ShanhaiCreativeWidgets.TexCell(
                        GRID_X + c * STEP, GRID_Y + r * STEP);
                cell.sprite(() -> spriteOfPage(j));
                cell.tooltip(() -> this.texTooltipOf(j));
                cell.onClick(() -> this.click(j));
                this.addWidget(cell);
                this.texCells[j] = cell;
                this.texOnlyWidgets.add(cell);
            }
        }

        this.addWidget(new LabelWidget(176, 66, "§7提示：中文名或 id 都能搜"));
        this.countLabel = new LabelWidget(176, 84, this::countText);
        this.countLabel.setClientSideWidget();
        this.addWidget(this.countLabel);
        this.addWidget(new ShanhaiCreativeWidgets.TextButton(176, 104, 74, 18,
                () -> "◀ 上一页", this::prevPage));
        this.addWidget(new ShanhaiCreativeWidgets.TextButton(254, 104, 74, 18,
                () -> "下一页 ▶", this::nextPage));
        this.emptyLabel = new LabelWidget(176, 130, this::emptyText);
        this.emptyLabel.setClientSideWidget();
        this.addWidget(this.emptyLabel);

        // ---- 贴图页专属：手填路径 + 重载 ----
        this.manualField = new TextFieldWidget(176, 150, 158, 16, () -> this.manualText, value -> { });
        this.manualField.setMaxStringLength(ShanhaiRealityTexIcon.MAX_CHARS - ShanhaiRealityTexIcon.PREFIX.length());
        this.addWidget(this.manualField);
        this.texOnlyWidgets.add(this.manualField);

        final ShanhaiCreativeWidgets.TextButton applyTyped = new ShanhaiCreativeWidgets.TextButton(
                176, 170, 74, 16, () -> "§f用这个", this::applyTyped);
        this.addWidget(applyTyped);
        this.texOnlyWidgets.add(applyTyped);

        final ShanhaiCreativeWidgets.TextButton reload = new ShanhaiCreativeWidgets.TextButton(
                254, 170, 80, 16, () -> "§f重载贴图", this::reloadPacks);
        this.addWidget(reload);
        this.texOnlyWidgets.add(reload);

        this.manualStatusLabel = new LabelWidget(176, 192, () -> this.manualStatus);
        this.manualStatusLabel.setClientSideWidget();
        this.addWidget(this.manualStatusLabel);
        this.texOnlyWidgets.add(this.manualStatusLabel);

        // 🔴 两条单行标签，而不是一条带 \n 的标签：本工程里没有任何 LabelWidget 用过多行文本，
        //    TextTexture 对换行符的行为没取证过（可能与既有的多行渲染器行为不同）⇒ 用两条最稳。
        final LabelWidget texHint1 = new LabelWidget(176, 206,
                "§8贴图页：列出 textures/item 下所有 png");
        this.addWidget(texHint1);
        this.texOnlyWidgets.add(texHint1);
        final LabelWidget texHint2 = new LabelWidget(176, 220,
                "§8新丢进 config 的要先点「重载贴图」");
        this.addWidget(texHint2);
        this.texOnlyWidgets.add(texHint2);

        this.addWidget(new LabelWidget(6, 272, "§8只有按「接受」才会把图标写回槽位并立刻生效"));
        this.addWidget(new ShanhaiCreativeWidgets.TextButton(176, 268, 74, 18, () -> "§a接受", this::accept));
        this.addWidget(new ShanhaiCreativeWidgets.TextButton(254, 268, 74, 18, () -> "§c取消", this::cancel));

        this.setVisible(false);
        this.setActive(false);
        this.applySourceVisibility();
    }

    // ------------------------------------------------------------------ 打开 / 关闭

    /** 打开选择器（客户端）。每次打开都清空搜索、回到第 1 页、没有选中项。 */
    public void open() {
        this.search = "";
        this.page = 0;
        this.picked = -1;
        this.manualStatus = "";
        this.manualText = "";
        this.source = SOURCE_ITEM;
        if (this.searchField != null) {
            this.searchField.setCurrentString("");
        }
        if (this.manualField != null) {
            this.manualField.setCurrentString("");
        }
        this.ensureCandidates();
        this.ensureTexCandidates();
        this.applySourceVisibility();
        this.refresh();
        this.setVisible(true);
        this.setActive(true);
        com.shanhai.ShanhaiMod.LOGGER.info("{} icon_picker_open candidates={} textures={}",
                ShanhaiRealityItemTable.PREFIX, this.all.size(), this.texAll.size());
    }

    public void close() {
        this.setVisible(false);
        this.setActive(false);
    }

    /** 建立全量候选（只建一次）。 */
    private void ensureCandidates() {
        if (!this.all.isEmpty()) {
            return;
        }
        try {
            for (Item item : ForgeRegistries.ITEMS.getValues()) {
                if (item == null || item == Items.AIR) {
                    continue;
                }
                if (item instanceof com.shanhai.item.RealityShellItem) {
                    // 🔴 排除本 mod 的 128 个壳（图标来自同一张表，借它会递归）
                    continue;
                }
                this.all.add(new ItemStack(item));
            }
            this.all.sort(Comparator.comparing(s -> String.valueOf(ForgeRegistries.ITEMS.getKey(s.getItem()))));
            com.shanhai.ShanhaiMod.LOGGER.info("{} icon_picker_candidates total={}",
                    ShanhaiRealityItemTable.PREFIX, this.all.size());
        } catch (Throwable t) {
            com.shanhai.ShanhaiMod.LOGGER.error("{} icon_picker_candidates_failed err={}",
                    ShanhaiRealityItemTable.PREFIX, t.toString(), t);
        }
    }

    /**
     * 🆕 建立贴图候选：<b>只列 {@code config/shanhai/} 里的 png</b>。
     *
     * <p>🔴 2026-11-29 用户口径（原话）：「**贴图就不要显示其他的了，就只显示 config 里面的，
     * 因为其他的物品里面已经有了**」⇒ 两个页签各司其职：
     * 「物品」页负责所有已注册物品的图标，「贴图」页<b>只管自己丢进 config 的那批 png</b>。
     *
     * <p>此前走的是 {@code ResourceManager#listResources("textures/item")}，那是
     * <b>jar + config 的并集</b>（本机实测 **4,307 张**）⇒ 满屏都是 jar 里的东西，
     * 玩家反而找不到自己刚丢进去的那张。
     *
     * <p>这里改成<b>直接读文件系统</b>，两套目录结构都认（标准资源包结构 + 短路径）：
     * <pre>
     *   config/shanhai/textures/item/&lt;name&gt;.png
     *   config/shanhai/assets/shanhai/textures/item/&lt;name&gt;.png
     * </pre>
     * 同一个 {@code <name>} 在两处都有时<b>只算一条</b>（去重）。
     *
     * <p>⚠️ 用 {@code FMLPaths.CONFIGDIR} 而不是 {@code ShanhaiConfigResourcePack#root()} ——
     * 后者在 {@code client} 包，从 {@code common} 包引用它会让专用服务端在类加载阶段炸
     * （本工程的老血账：{@code common} 绝不许 import {@code client}）。
     *
     * <p>每次打开/重载都重建（不像物品候选那样只建一次）：文件就是会被随时丢进去。
     */
    private void ensureTexCandidates() {
        this.texAll.clear();
        try {
            final java.nio.file.Path root =
                    net.minecraftforge.fml.loading.FMLPaths.CONFIGDIR.get().resolve("shanhai");
            final java.util.LinkedHashSet<String> seen = new java.util.LinkedHashSet<>();
            for (String rel : new String[]{"textures/item", "assets/shanhai/textures/item"}) {
                final java.nio.file.Path dir = root.resolve(rel);
                if (!java.nio.file.Files.isDirectory(dir)) {
                    continue;
                }
                try (java.util.stream.Stream<java.nio.file.Path> s = java.nio.file.Files.list(dir)) {
                    s.filter(java.nio.file.Files::isRegularFile)
                            .map(p -> p.getFileName().toString())
                            .filter(fn -> fn.toLowerCase(java.util.Locale.ROOT).endsWith(".png"))
                            .forEach(fn -> {
                                final String bare = fn.substring(0, fn.length() - 4);
                                final String canonical = ShanhaiRealityTexIcon.normalize(
                                        ShanhaiRealityTexIcon.PREFIX
                                                + ShanhaiRealityTexIcon.DEFAULT_NAMESPACE
                                                + ":item/" + bare);
                                if (!canonical.isEmpty()) {
                                    seen.add(canonical);
                                }
                            });
                }
            }
            this.texAll.addAll(seen);
            this.texAll.sort(Comparator.naturalOrder());
            com.shanhai.ShanhaiMod.LOGGER.info("{} icon_picker_textures total={} source=config root={}",
                    ShanhaiRealityItemTable.PREFIX, this.texAll.size(), root);
        } catch (Throwable t) {
            com.shanhai.ShanhaiMod.LOGGER.error("{} icon_picker_textures_failed err={}",
                    ShanhaiRealityItemTable.PREFIX, t.toString(), t);
        }
    }

    // ------------------------------------------------------------------ 页签

    private void switchSource(int next) {
        if (this.source == next) {
            return;
        }
        this.source = next;
        this.page = 0;
        this.picked = -1;
        this.manualStatus = "";
        if (next == SOURCE_TEX) {
            this.ensureTexCandidates();     // 每次进贴图页都重新列一遍（可能刚丢过文件）
        }
        this.applySourceVisibility();
        this.refresh();
        com.shanhai.ShanhaiMod.LOGGER.info("{} icon_picker_source source={} items={} textures={}",
                ShanhaiRealityItemTable.PREFIX, next == SOURCE_TEX ? "tex" : "item",
                this.filtered.size(), this.texFiltered.size());
    }

    /** 页签切换的唯一实现：只动 {@code visible/active}，一个控件都不重建。 */
    private void applySourceVisibility() {
        final boolean itemMode = this.source == SOURCE_ITEM;
        for (com.lowdragmc.lowdraglib.gui.widget.Widget w : this.itemOnlyWidgets) {
            w.setVisible(itemMode);
            w.setActive(itemMode);
        }
        for (com.lowdragmc.lowdraglib.gui.widget.Widget w : this.texOnlyWidgets) {
            w.setVisible(!itemMode);
            w.setActive(!itemMode);
        }
        if (this.itemTab != null) {
            this.itemTab.selected(itemMode);
        }
        if (this.texTab != null) {
            this.texTab.selected(!itemMode);
        }
    }

    // ------------------------------------------------------------------ 过滤 / 分页

    private void refresh() {
        final String q = this.search == null ? "" : this.search.trim().toLowerCase(Locale.ROOT);

        this.filtered.clear();
        for (ItemStack s : this.all) {
            if (q.isEmpty() || idOf(s).toLowerCase(Locale.ROOT).contains(q)
                    || nameOf(s).toLowerCase(Locale.ROOT).contains(q)) {
                this.filtered.add(s);
            }
        }

        this.texFiltered.clear();
        for (String s : this.texAll) {
            if (q.isEmpty() || s.toLowerCase(Locale.ROOT).contains(q)) {
                this.texFiltered.add(s);
            }
        }

        final int pages = this.pageCount();
        if (this.page >= pages) {
            this.page = pages - 1;
        }
        if (this.page < 0) {
            this.page = 0;
        }
        if (this.picked >= this.activeSize()) {
            this.picked = -1;
        }
        for (int j = 0; j < PAGE; j++) {
            final int idx = this.page * PAGE + j;
            this.pageStacks[j] = idx < this.filtered.size() ? this.filtered.get(idx) : ItemStack.EMPTY;
            this.pageTex[j] = idx < this.texFiltered.size() ? this.texFiltered.get(idx) : "";
            this.cells[j].selected(this.source == SOURCE_ITEM && idx == this.picked
                    && idx < this.filtered.size());
            this.texCells[j].selected(this.source == SOURCE_TEX && idx == this.picked
                    && idx < this.texFiltered.size());
        }
    }

    private int activeSize() {
        return this.source == SOURCE_ITEM ? this.filtered.size() : this.texFiltered.size();
    }

    private int pageCount() {
        return Math.max(1, (activeSize() + PAGE - 1) / PAGE);
    }

    private void prevPage() {
        if (this.page > 0) {
            this.page--;
            this.picked = -1;
            this.refresh();
        }
    }

    private void nextPage() {
        if (this.page + 1 < this.pageCount()) {
            this.page++;
            this.picked = -1;
            this.refresh();
        }
    }

    private void click(int j) {
        final int idx = this.page * PAGE + j;
        if (idx >= this.activeSize()) {
            return;                       // 空格子：点了没反应（不是"选了空气"）
        }
        this.picked = idx;
        for (int k = 0; k < PAGE; k++) {
            final int other = this.page * PAGE + k;
            this.cells[k].selected(this.source == SOURCE_ITEM && other == this.picked);
            this.texCells[k].selected(this.source == SOURCE_TEX && other == this.picked);
        }
    }

    // ------------------------------------------------------------------ 接受 / 取消

    private void accept() {
        if (this.source == SOURCE_TEX) {
            final String tex = pickedTex();
            if (tex == null || tex.isEmpty()) {
                this.close();
                return;
            }
            com.shanhai.ShanhaiMod.LOGGER.info("{} icon_picker_accept tex={}",
                    ShanhaiRealityItemTable.PREFIX, tex);
            this.panel.acceptIcon(tex);
            this.close();
            return;
        }
        final ItemStack stack = this.pickedStack();
        if (stack == null || stack.isEmpty()) {
            this.close();
            return;
        }
        final ResourceLocation id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (id == null) {
            this.close();
            return;
        }
        com.shanhai.ShanhaiMod.LOGGER.info("{} icon_picker_accept item={}", ShanhaiRealityItemTable.PREFIX, id);
        this.panel.acceptIcon("item:" + id);
        this.close();
    }

    private void cancel() {
        com.shanhai.ShanhaiMod.LOGGER.info("{} icon_picker_cancel（什么都不改）", ShanhaiRealityItemTable.PREFIX);
        this.close();
    }

    /** 🆕 手填路径：接受三种写法（{@code ns:item/x.png} / {@code textures/item/x.png} / 只写文件名）。 */
    private void applyTyped() {
        // 现取控件里的文本（权威值）；控件拿不到才退回 manualText（理由见该字段注释）
        String raw = this.manualField == null ? null : this.manualField.getCurrentString();
        if (raw == null || raw.trim().isEmpty()) {
            raw = this.manualText;
        }
        final String cleaned = raw == null ? "" : raw.trim();
        if (cleaned.isEmpty()) {
            this.manualStatus = "§c先在上面填一个路径";
            return;
        }
        final String canonical = ShanhaiRealityTexIcon.normalize(
                ShanhaiRealityTexIcon.isTex(cleaned) ? cleaned : ShanhaiRealityTexIcon.PREFIX + cleaned);
        if (canonical.isEmpty()) {
            this.manualStatus = "§c路径不合法（要 item/ 或 block/ 下的 png）";
            com.shanhai.ShanhaiMod.LOGGER.warn("{} icon_picker_typed_rejected raw={}",
                    ShanhaiRealityItemTable.PREFIX, cleaned);
            return;
        }
        this.manualStatus = "§a已用 " + canonical;
        com.shanhai.ShanhaiMod.LOGGER.info("{} icon_picker_accept_typed tex={}",
                ShanhaiRealityItemTable.PREFIX, canonical);
        this.panel.acceptIcon(canonical);
        this.close();
    }

    /**
     * 🆕 请求一次客户端资源重载（= {@code F3+T}），然后立刻重新列一遍贴图。
     *
     * <p>重载本身是异步的（原版 {@code Minecraft#reloadResourcePacks()} 返回 future），所以这里
     * <b>不会</b>等它完成 —— 列表的更新由下一次打开贴图页兜住（{@link #ensureTexCandidates} 每次都重列）。
     * 也就是：点它 → 过一会儿再点一次「贴图」页签，新文件就在了。
     */
    private void reloadPacks() {
        try {
            final boolean ok = com.shanhai.client.reality.ShanhaiConfigResourcePack.requestReload();
            this.manualStatus = ok
                    ? "§a已请求重载，完成后再点一次「贴图」页签"
                    : "§c重载请求失败（看日志）";
        } catch (Throwable t) {
            this.manualStatus = "§c重载请求异常";
            com.shanhai.ShanhaiMod.LOGGER.error("{} icon_picker_reload_failed err={}",
                    ShanhaiRealityItemTable.PREFIX, t.toString(), t);
        }
    }

    // ------------------------------------------------------------------ 文本 / 取值

    private ItemStack pickedStack() {
        return this.source == SOURCE_ITEM && this.picked >= 0 && this.picked < this.filtered.size()
                ? this.filtered.get(this.picked) : ItemStack.EMPTY;
    }

    /** 当前选中的规范 {@code tex:} 串（物品页/没选 ⇒ {@code null}）。 */
    private String pickedTex() {
        return this.source == SOURCE_TEX && this.picked >= 0 && this.picked < this.texFiltered.size()
                ? this.texFiltered.get(this.picked) : null;
    }

    /** 预览框要画的图集 sprite（不是贴图页 ⇒ {@code null}，预览框退回画物品栈）。 */
    private ResourceLocation pickedSprite() {
        final String tex = pickedTex();
        return tex == null ? null : ShanhaiRealityTexIcon.sprite(tex);
    }

    private ResourceLocation spriteOfPage(int j) {
        return this.source == SOURCE_TEX ? ShanhaiRealityTexIcon.sprite(this.pageTex[j]) : null;
    }

    private String pickedText() {
        if (this.source == SOURCE_TEX) {
            final String tex = pickedTex();
            return tex == null ? "§8（还没选）" : "§f" + shorten(tex, 24);
        }
        final ItemStack s = this.pickedStack();
        if (s == null || s.isEmpty()) {
            return "§8（还没选）";
        }
        return "§f" + shorten(nameOf(s), 20);
    }

    private String countText() {
        return "§7共 §f" + activeSize() + " §7个 · 第 §f" + (this.page + 1)
                + "§7/§f" + pageCount() + " §7页 §8[" + (this.source == SOURCE_TEX ? "贴图" : "物品") + "]";
    }

    private String emptyText() {
        if (this.source == SOURCE_TEX) {
            return this.texFiltered.isEmpty() ? "§c没有匹配的贴图（新文件先点重载）" : "";
        }
        return this.filtered.isEmpty() ? "§c没有匹配的物品" : "";
    }

    private List<net.minecraft.network.chat.Component> tooltipOf(int j) {
        final ItemStack s = this.pageStacks[j];
        if (s == null || s.isEmpty()) {
            return List.of();
        }
        return List.of(net.minecraft.network.chat.Component.literal("§f" + nameOf(s)),
                net.minecraft.network.chat.Component.literal("§8" + idOf(s)));
    }

    /** 🆕 贴图格的 tooltip：规范串 + 它对应的文件（方便玩家自己核到底指哪儿）。 */
    private List<net.minecraft.network.chat.Component> texTooltipOf(int j) {
        final String tex = this.pageTex[j];
        if (tex == null || tex.isEmpty()) {
            return List.of();
        }
        final ResourceLocation sprite = ShanhaiRealityTexIcon.sprite(tex);
        final ResourceLocation file = ShanhaiRealityTexIcon.textureFile(tex);
        final List<net.minecraft.network.chat.Component> out = new ArrayList<>(3);
        out.add(net.minecraft.network.chat.Component.literal("§f" + (sprite == null ? tex : sprite.toString())));
        if (file != null) {
            out.add(net.minecraft.network.chat.Component.literal("§8文件：" + file));
        }
        out.add(net.minecraft.network.chat.Component.literal("§8来源：jar 或 config/shanhai"));
        return out;
    }

    private static String shorten(String s, int max) {
        return s == null ? "" : (s.length() > max ? s.substring(0, max) + "…" : s);
    }

    private static String idOf(ItemStack s) {
        final ResourceLocation id = s == null ? null : ForgeRegistries.ITEMS.getKey(s.getItem());
        return id == null ? "" : id.toString();
    }

    private static String nameOf(ItemStack s) {
        if (s == null || s.isEmpty()) {
            return "";
        }
        try {
            return s.getHoverName().getString();
        } catch (Throwable t) {
            return idOf(s);
        }
    }

    /** 给面板的读数用：当前候选数。 */
    public int candidateCount() {
        return this.all.size();
    }

    /** 给面板的读数用：当前贴图候选数。 */
    public int textureCandidateCount() {
        return this.texAll.size();
    }

    /** 供面板/自检读的一行状态。 */
    public static String layoutLine() {
        return "icon_picker cols=" + COLS + " rows=" + ROWS + " per_page=" + PAGE
                + " cell=18 step=" + STEP + " search=name|id sources=item(" + SOURCE_ITEM + ")|tex("
                + SOURCE_TEX + ") tex_max_chars=" + ShanhaiRealityTexIcon.MAX_CHARS;
    }

    /** 一个永远返回空串的供应器（给"没有内容就不显示"的标签用）。 */
    static Supplier<String> blank() {
        return () -> "";
    }

    /**
     * 🔴 <b>整层吃掉点击</b>：选择器铺满整个面板。若不吞掉"落在它身上但没打中任何格子"的那一下，
     * 点击会穿到底层（槽位格 / 保存按钮 / 关闭按钮）—— 用户会看到"我在选择器里点了一下，
     * 后面的槽位怎么变了"。子控件照旧先收（{@code super} 里派发）。
     */
    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        super.mouseClicked(mouseX, mouseY, button);
        return isMouseOverElement(mouseX, mouseY);
    }

    /**
     * 🔴 2026-10-17 修（用户报"搜索也没用"）：同 {@code ShanhaiCreativeItemsPanel#updateScreen}
     * —— LDLib 的 {@code TextFieldWidget} 的 {@code textResponder} 不一定在客户端这份上被调，
     * 所以 {@code this.search} 永远停在空串、过滤从不发生。这里每 tick 从控件【现取】文本。
     */
    @Override
    public void updateScreen() {
        super.updateScreen();
        // 手填框：每 tick 把控件里的真实文本写回 manualText（喂给显示 supplier，见字段注释）。
        // 不这么做的话 supplier 会一直返回旧串 ⇒ 玩家打进去的字看起来像没打进去。
        if (this.manualField != null) {
            final String typed = this.manualField.getCurrentString();
            if (typed != null) {
                this.manualText = typed;
            }
        }
        if (this.searchField == null) {
            return;
        }
        final String live = this.searchField.getCurrentString();
        if (live != null && !live.equals(this.search)) {
            this.search = live;
            this.page = 0;
            this.picked = -1;
            this.refresh();
            com.shanhai.ShanhaiMod.LOGGER.info("{} icon_picker_search q=\"{}\" hits={} tex_hits={}",
                    ShanhaiRealityItemTable.PREFIX, this.search, this.filtered.size(), this.texFiltered.size());
        }
    }
}
