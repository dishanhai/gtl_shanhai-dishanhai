package com.shanhai.common.luck.enchant;

import com.shanhai.ShanhaiMod;
import com.shanhai.common.luck.ShanhaiLuckMode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.EnchantmentScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

/**
 * 附魔台右侧<b>悬浮窗</b>（客户端半个身子）：画 + 点。
 *
 * <h2>一、为什么用 Forge 事件而不是 mixin</h2>
 * 渲染挂 {@code ScreenEvent.Render.Post}（由 {@code ForgeHooksClient} 在
 * {@code screen.renderWithTooltip(...)} <b>之后</b> post ⇒ 画在整屏最后、压在最上层，零 mixin）；
 * 点击挂 {@code ScreenEvent.MouseButtonPressed.Pre}（{@code MouseHandler} 在
 * {@code screen.mouseClicked} <b>之前</b> fire，cancel 了就不调 screen ⇒ 不会漏到底下的附魔台界面）。
 * 两条都是 universal jar 里实证存在的 Forge 事件（取证报告 §2.1 ⑤）。
 *
 * <h2>二、坐标为什么可以直接按 176×166 算</h2>
 * {@code AbstractContainerScreen} 默认 {@code imageWidth=176 / imageHeight=166}，
 * {@code init} 里 {@code leftPos=(width-imageWidth)/2, topPos=(height-imageHeight)/2}；
 * {@code EnchantmentScreen} 的构造器只传 menu/inventory/title ⇒ 它就是 176×166。
 * 面板画在 {@code leftPos+176+4} 起（附魔台界面右侧那块空地）。
 *
 * <h2>三、上行怎么发（零新增网络包）</h2>
 * 复用原版附魔按钮走的那条：{@code MultiPlayerGameMode#handleInventoryButtonClick(containerId, buttonId)}
 * ⇒ {@code ServerboundContainerButtonClickPacket}（{@code buttonId} 是 byte，只能 0..127）。
 * 按钮号约定与 {@code ShanhaiEnchantmentMenuLuckMixin} 完全一致：
 * {@code 4+i} 选第 i 项 / {@code 60+L} 设目标等级 / {@code 127} 应用。
 *
 * <h2>四、🔴 面板上的每一个数都来自服务端</h2>
 * "书架等级 / 状态 / 该点第几行"全部读 {@link ShanhaiEnchantLuckMenu}（= 服务端写的 DataSlot 的镜像），
 * <b>不自己猜</b>。列表本身由客户端按注册表算（注册表两端一致；下标就是上行用的那个下标）。
 */
@Mod.EventBusSubscriber(modid = ShanhaiMod.MOD_ID, value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ShanhaiEnchantLuckClient {

    /** 面板宽（右侧那块空地够放）。 */
    private static final int PANEL_W = 152;
    /** 面板高（与附魔台界面等高）。 */
    private static final int PANEL_H = 166;
    /** 每页行数。 */
    private static final int ROWS = 9;
    /** 行高。 */
    private static final int ROW_H = 11;
    /** 列表区第一行的 y（相对面板）。 */
    private static final int LIST_Y = 26;

    private static final int COLOR_BG = 0xE0101018;
    private static final int COLOR_BORDER = 0xFF7A5CC0;
    private static final int COLOR_TITLE = 0xFFD8A8FF;
    private static final int COLOR_TEXT = 0xFFDDDDDD;
    private static final int COLOR_DIM = 0xFF888888;
    private static final int COLOR_OK = 0xFF55FF88;
    private static final int COLOR_FAIL = 0xFFFF7777;
    private static final int COLOR_SELECTED = 0xFF2A1A44;

    /** 当前页（客户端本地状态，不跨端）。 */
    private static int page;
    /** 列表缓存：物品变了才重算（每帧遍历注册表太浪费）。 */
    private static ItemStack cachedStack = ItemStack.EMPTY;
    private static List<ShanhaiEnchantLuck.Entry> cachedEntries = List.of();
    /** 缓存是否有效（空列表也是有效结果 ⇒ 不能用 {@code isEmpty()} 当失效判据，否则每帧重扫注册表）。 */
    private static boolean cachedValid;

    private ShanhaiEnchantLuckClient() {
    }

    // ================================================================ 渲染

    @SubscribeEvent
    public static void onRenderPost(ScreenEvent.Render.Post event) {
        if (!(event.getScreen() instanceof EnchantmentScreen screen)) {
            return;
        }
        final Object menu = screen.getMenu();
        if (!(menu instanceof ShanhaiEnchantLuckMenu duck)) {
            return;
        }
        if (duck.shanhai$power() < 0) {
            return;         // 没武装 ⇒ 一个字都不画（不干扰原版界面）
        }
        final GuiGraphics graphics = event.getGuiGraphics();
        final int left = (screen.width - 176) / 2;
        final int top = (screen.height - 166) / 2;
        final int x = left + 176 + 4;
        final int y = top;
        drawPanel(graphics, screen, duck, x, y);
    }

    private static void drawPanel(GuiGraphics graphics, EnchantmentScreen screen,
                                  ShanhaiEnchantLuckMenu duck, int x, int y) {
        // 背板 + 边框
        graphics.fill(x, y, x + PANEL_W, y + PANEL_H, COLOR_BG);
        graphics.fill(x, y, x + PANEL_W, y + 1, COLOR_BORDER);
        graphics.fill(x, y + PANEL_H - 1, x + PANEL_W, y + PANEL_H, COLOR_BORDER);
        graphics.fill(x, y, x + 1, y + PANEL_H, COLOR_BORDER);
        graphics.fill(x + PANEL_W - 1, y, x + PANEL_W, y + PANEL_H, COLOR_BORDER);

        final var font = screen.getMinecraft().font;
        graphics.drawString(font, "概率场 · 附魔", x + 4, y + 4, COLOR_TITLE, false);
        graphics.drawString(font, "书架 " + duck.shanhai$power() + " 级", x + 82, y + 4, COLOR_DIM, false);

        final ItemStack stack = screen.getMenu().getSlot(0).getItem();
        final List<ShanhaiEnchantLuck.Entry> entries = entriesFor(stack);
        final int pages = Math.max(1, (entries.size() + ROWS - 1) / ROWS);
        if (page >= pages) {
            page = pages - 1;
        }
        if (page < 0) {
            page = 0;
        }

        if (entries.isEmpty()) {
            graphics.drawString(font, "先把要附魔的物品放进左边那一格", x + 4, y + LIST_Y, COLOR_DIM, false);
        } else {
            final int selected = duck.shanhai$selectedIndex();
            final int start = page * ROWS;
            for (int i = 0; i < ROWS; i++) {
                final int index = start + i;
                if (index >= entries.size()) {
                    break;
                }
                final int rowY = y + LIST_Y + i * ROW_H;
                if (index == selected) {
                    graphics.fill(x + 2, rowY - 1, x + PANEL_W - 2, rowY + ROW_H - 1, COLOR_SELECTED);
                }
                final Enchantment enchantment = entries.get(index).enchantment();
                final String name = enchantment.getFullname(index == selected ? duck.shanhai$selectedLevel() : 1)
                        .getString();
                graphics.drawString(font, name, x + 5, rowY, index == selected ? COLOR_TITLE : COLOR_TEXT, false);
                if (index == selected) {
                    graphics.drawString(font, "Lv" + duck.shanhai$selectedLevel(),
                            x + PANEL_W - 30, rowY, COLOR_TITLE, false);
                }
            }
        }

        // 翻页 + 等级
        final int barY = y + LIST_Y + ROWS * ROW_H + 2;
        graphics.drawString(font, "第 " + (page + 1) + "/" + pages + " 页", x + 4, barY, COLOR_DIM, false);
        graphics.drawString(font, "◀", x + 74, barY, page > 0 ? COLOR_TEXT : COLOR_DIM, false);
        graphics.drawString(font, "▶", x + 88, barY, page + 1 < pages ? COLOR_TEXT : COLOR_DIM, false);
        graphics.drawString(font, "等级 -", x + 4, barY + 12, COLOR_TEXT, false);
        graphics.drawString(font, String.valueOf(duck.shanhai$selectedLevel()), x + 34, barY + 12, COLOR_TITLE, false);
        graphics.drawString(font, "等级 +", x + 50, barY + 12, COLOR_TEXT, false);
        graphics.drawString(font, "[ 应用 ]", x + 4, barY + 26, COLOR_OK, false);

        // 状态行（服务端权威）
        final int status = duck.shanhai$status();
        if (status == ShanhaiEnchantLuck.STATUS_OK) {
            graphics.drawString(font, "请点第 " + (duck.shanhai$row() + 1) + " 行", x + 60, barY + 26, COLOR_OK, false);
            graphics.drawString(font, "（那一行就是目标附魔）", x + 4, barY + 38, COLOR_OK, false);
        } else if (status >= ShanhaiEnchantLuck.FAIL_BASE) {
            final String reason = ShanhaiEnchantLuck.reasonText(ShanhaiEnchantLuck.reasonOf(status));
            drawWrapped(graphics, font, reason, x + 4, barY + 38, PANEL_W - 8, COLOR_FAIL);
        } else {
            graphics.drawString(font, "选一项，再点 [ 应用 ]", x + 4, barY + 38, COLOR_DIM, false);
        }
    }

    /** 简单折行（面板窄，长原因要能看全）。 */
    private static void drawWrapped(GuiGraphics graphics, net.minecraft.client.gui.Font font, String text,
                                    int x, int y, int width, int color) {
        final StringBuilder line = new StringBuilder();
        int lineY = y;
        for (int i = 0; i < text.length(); i++) {
            line.append(text.charAt(i));
            if (font.width(line.toString()) >= width) {
                graphics.drawString(font, line.toString(), x, lineY, color, false);
                line.setLength(0);
                lineY += 10;
                if (lineY > y + 40) {
                    return;
                }
            }
        }
        if (line.length() > 0) {
            graphics.drawString(font, line.toString(), x, lineY, color, false);
        }
    }

    // ================================================================ 点击

    @SubscribeEvent
    public static void onMousePressed(ScreenEvent.MouseButtonPressed.Pre event) {
        if (!(event.getScreen() instanceof EnchantmentScreen screen)) {
            return;
        }
        final Object menu = screen.getMenu();
        if (!(menu instanceof ShanhaiEnchantLuckMenu duck) || duck.shanhai$power() < 0) {
            return;
        }
        final int left = (screen.width - 176) / 2;
        final int top = (screen.height - 166) / 2;
        final int x = left + 176 + 4;
        final int y = top;
        final int mx = (int) event.getMouseX();
        final int my = (int) event.getMouseY();
        if (mx < x || mx >= x + PANEL_W || my < y || my >= y + PANEL_H) {
            return;         // 不在面板里 ⇒ 交给原版（三行按钮照旧）
        }
        // 落在面板里：一律吞掉（否则会漏到底下的附魔台界面）
        event.setCanceled(true);
        if (event.getButton() != 0) {
            return;
        }
        final ItemStack stack = screen.getMenu().getSlot(0).getItem();
        final List<ShanhaiEnchantLuck.Entry> entries = entriesFor(stack);
        final int barY = y + LIST_Y + ROWS * ROW_H + 2;

        // 列表区
        if (my >= y + LIST_Y && my < y + LIST_Y + ROWS * ROW_H) {
            final int row = (my - (y + LIST_Y)) / ROW_H;
            final int index = page * ROWS + row;
            if (index < entries.size()) {
                final int maxLevel = entries.get(index).maxLevel();
                duck.shanhai$select(index, maxLevel);            // 本地即时反馈
                sendButton(screen, 4 + index);                   // ⑷ 服务端也记下来
            }
            return;
        }
        // 翻页
        if (my >= barY && my < barY + 10) {
            if (mx >= x + 74 && mx < x + 82) {
                page = Math.max(0, page - 1);
            } else if (mx >= x + 88 && mx < x + 96) {
                page = page + 1;
            }
            return;
        }
        // 等级 -/+
        if (my >= barY + 12 && my < barY + 22) {
            final int level = duck.shanhai$selectedLevel();
            if (mx >= x + 4 && mx < x + 32) {
                setLevel(duck, screen, Math.max(1, level - 1));
            } else if (mx >= x + 50 && mx < x + 78) {
                setLevel(duck, screen, Math.min(20, level + 1));
            }
            return;
        }
        // 应用
        if (my >= barY + 24 && my < barY + 36 && mx >= x + 4 && mx < x + 56) {
            sendButton(screen, 127);
        }
    }

    private static void setLevel(ShanhaiEnchantLuckMenu duck, EnchantmentScreen screen, int level) {
        duck.shanhai$select(duck.shanhai$selectedIndex(), level);
        sendButton(screen, 60 + level);
    }

    /** 发一个"容器按钮点击"（原版附魔按钮走的就是这条；buttonId 是 byte ⇒ 0..127）。 */
    private static void sendButton(EnchantmentScreen screen, int buttonId) {
        final Minecraft minecraft = screen.getMinecraft();
        if (minecraft == null || minecraft.gameMode == null) {
            return;
        }
        minecraft.gameMode.handleInventoryButtonClick(screen.getMenu().containerId, buttonId);
    }

    // ================================================================ 列表缓存

    private static List<ShanhaiEnchantLuck.Entry> entriesFor(ItemStack stack) {
        if (cachedValid && ItemStack.matches(cachedStack, stack == null ? ItemStack.EMPTY : stack)) {
            return cachedEntries;
        }
        cachedStack = stack == null ? ItemStack.EMPTY : stack.copy();
        cachedEntries = ShanhaiEnchantLuck.available(stack);
        cachedValid = true;
        page = 0;
        return cachedEntries;
    }
}
