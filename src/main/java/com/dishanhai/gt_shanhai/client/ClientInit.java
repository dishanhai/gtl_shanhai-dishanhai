package com.dishanhai.gt_shanhai.client;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.common.block.DShanhaiAE2Blocks;
import com.dishanhai.gt_shanhai.common.item.SuperDiskArrayItem;
import com.dishanhai.gt_shanhai.common.machine.starlifter.EngineeringRecognition;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig;
import com.dishanhai.gt_shanhai.client.ae.AeTerminalFavorites;
import com.dishanhai.gt_shanhai.mixin.AeTerminalFavoritesScreenAccessor;

import appeng.client.gui.AEBaseScreen;
import appeng.client.gui.me.common.MEStorageScreen;
import appeng.client.gui.me.common.RepoSlot;
import appeng.menu.me.common.GridInventoryEntry;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.common.MinecraftForge;

public class ClientInit {

    private static Component installationWarning;

    public static void warnAboutInstallation(int files, java.util.List<String> mods) {
        if (files == 0 && mods.isEmpty()) return;
        var message = Component.literal("[GTSH] ");
        if (files > 0) message.append(Component.translatable("gt_shanhai.installation.optional", files));
        if (!mods.isEmpty()) message.append(Component.translatable("gt_shanhai.installation.mods", String.join(", ", mods)));
        installationWarning = message.append(Component.translatable("gt_shanhai.installation.log"))
                .withStyle(net.minecraft.ChatFormatting.YELLOW);
        MinecraftForge.EVENT_BUS.addListener(ClientInit::showInstallationWarning);
    }

    private static void showInstallationWarning(TickEvent.ClientTickEvent event) {
        if (installationWarning == null || event.phase != TickEvent.Phase.END) return;
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.screen != null || mc.getOverlay() != null
                || mc.options.hideGui || !com.dishanhai.gt_shanhai.client.loading.ShanhaiLoadingClient.entryPresentationReady()) return;
        mc.player.sendSystemMessage(installationWarning);
        installationWarning = null;
    }

    public static void init() {
        com.dishanhai.gt_shanhai.client.generator.PatternGeneratorClientSetup.install();
        com.dishanhai.gt_shanhai.client.gui.recipe.EngineeringRecipeTheme.install();
        appeng.init.client.InitScreens.register(
                com.dishanhai.gt_shanhai.common.item.terminal.ShanhaiPatternManagementMenu.TYPE,
                com.dishanhai.gt_shanhai.client.gui.terminal.ShanhaiPatternManagementScreen::new,
                "/screens/shanhai_wireless_pattern_management.json");

        // 注册模组列表「配置」按钮的界面工厂（cloth-config，客户端专用）
        net.minecraftforge.fml.ModLoadingContext.get().registerExtensionPoint(
                net.minecraftforge.client.ConfigScreenHandler.ConfigScreenFactory.class,
                () -> new net.minecraftforge.client.ConfigScreenHandler.ConfigScreenFactory(
                        (mc, parent) -> com.dishanhai.gt_shanhai.client.config.DShanhaiConfigScreen.build(parent)));

        ItemBlockRenderTypes.setRenderLayer(DShanhaiAE2Blocks.QUANTUM_COMPUTER.get(), RenderType.cutout());
        ItemBlockRenderTypes.setRenderLayer(DShanhaiAE2Blocks.QUANTUM_COMPUTER_UNIT.get(), RenderType.cutout());
        ItemBlockRenderTypes.setRenderLayer(DShanhaiAE2Blocks.QUANTUM_PARALLEL_PROCESSOR.get(), RenderType.cutout());
        ItemBlockRenderTypes.setRenderLayer(DShanhaiAE2Blocks.QUANTUM_CRAFTING_STORAGE.get(), RenderType.cutout());
        // 结构玻璃的面用半透明（QuantumStructureBakedModel 内部 super(RenderType.translucent(), RenderType.cutout(), ...)），
        // 和同批其余量子方块（内部全 cutout）不同，这里必须单独注册 translucent，否则半透明面会被当 cutout 硬裁切成实心色块
        ItemBlockRenderTypes.setRenderLayer(DShanhaiAE2Blocks.QUANTUM_STRUCTURE.get(), RenderType.translucent());

        // 量子方块 formed 状态的连接材质模型改用原生 IGeometryLoader 注册
        // （见 QuantumModelRegistration，ModelEvent.RegisterGeometryLoaders）。
        // 原先这里用 AE2 的 BuiltInModelHooks.addBuiltInModel 做 mixin 拦截式替换，
        // 但 AE2 15.4.10 的 BuiltInModelHooks.getBuiltInModel 只认 "ae2" 命名空间，
        // gt_shanhai 的替换请求会被静默吞掉，5 个方块的连接材质模型从未真正生效过。

        Minecraft.getInstance().getItemColors().register(
            (stack, tintIndex) -> SuperDiskArrayItem.getColor(stack, tintIndex),
            GTDishanhaiMod.SUPER_DISK_ARRAY.get()
        );

        MinecraftForge.EVENT_BUS.addListener(ClientInit::onClientChatReceived);
        MinecraftForge.EVENT_BUS.addListener(ClientInit::onMouseButtonPressed);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGHEST, ClientInit::onAeTerminalFavoriteKey);
        MinecraftForge.EVENT_BUS.addListener(ClientInit::onClientLoggingOut);
        MinecraftForge.EVENT_BUS.addListener(ClientInit::onClientLoggingIn);
        MinecraftForge.EVENT_BUS.addListener(
                com.dishanhai.gt_shanhai.client.shop.ClientShopCatalog::tickJeiProductScan);
        MinecraftForge.EVENT_BUS.addListener(ShanhaiKeyMappings::onClientTick);
        MinecraftForge.EVENT_BUS.addListener(com.dishanhai.gt_shanhai.client.shop.ShopItemHotkey::onItemTooltip);
        MinecraftForge.EVENT_BUS.addListener(com.dishanhai.gt_shanhai.client.shop.ShopItemHotkey::onClientTick);
        MinecraftForge.EVENT_BUS.addListener(com.dishanhai.gt_shanhai.client.shop.CurrencyItemHotkey::onItemTooltip);
        MinecraftForge.EVENT_BUS.addListener(com.dishanhai.gt_shanhai.client.shop.CurrencyItemHotkey::onClientTick);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST,
                com.dishanhai.gt_shanhai.client.gui.ShanhaiTooltips::gather);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGHEST,
                com.dishanhai.gt_shanhai.client.gui.ShanhaiTooltips::render);
        // 山海：消费端只登记画面；独立库负责唯一 Post 事件、预热、关闭与资源重载。
        com.dishanhai.sh_better_ui.client.blur.GaussBlur.allowScreen(
                screen -> screen instanceof com.dishanhai.gt_shanhai.client.gui.shop.ShopScreen
                        || screen instanceof com.dishanhai.gt_shanhai.client.gui.shop.ShopSettingsScreen
                        || screen instanceof com.dishanhai.gt_shanhai.client.gui.shop.ShopWelcomeScreen);
        com.dishanhai.sh_better_ui.client.blur.GaussBlur.allowScreen(
                screen -> screen instanceof com.lowdragmc.lowdraglib.gui.modular.ModularUIGuiContainer container
                        && (container.modularUI.holder == com.dishanhai.gt_shanhai.common.recipe.editor.ShanhaiRecipeEditorFactory.INSTANCE
                        || container.modularUI.holder instanceof com.dishanhai.gt_shanhai.common.machine.part.DShanhaiMaintenanceHatchMachine
                        || container.modularUI.holder instanceof com.dishanhai.gt_shanhai.common.machine.part.RecipeThreadHatchPartMachine
                        || container.modularUI.holder instanceof com.dishanhai.gt_shanhai.common.machine.part.RecipeTypePatternBufferPartMachine
                        || container.modularUI.holder instanceof com.dishanhai.gt_shanhai.common.machine.misc.FtbqAeSubmitterMachine
                        || container.modularUI.holder instanceof com.dishanhai.gt_shanhai.common.item.terminal.ShanhaiStellarRemoteUIHolder));
        com.dishanhai.sh_better_ui.client.blur.GaussBlur.allowScreen(
                screen -> screen instanceof com.dishanhai.gt_shanhai.client.gui.shop.MultiPickerScreen);
        com.dishanhai.sh_better_ui.client.blur.GaussBlur.allowScreen(
                screen -> screen instanceof com.dishanhai.gt_shanhai.client.gui.generator.PatternGeneratorScreen);
        com.dishanhai.sh_better_ui.client.blur.GaussBlur.allowScreen(
                screen -> screen instanceof com.dishanhai.gt_shanhai.client.gui.terminal.UltimateTerminalScreen);
        com.dishanhai.sh_better_ui.client.blur.GaussBlur.allowScreen(
                screen -> screen instanceof com.dishanhai.gt_shanhai.client.gui.terminal.TerminalReportScreen);

        com.dishanhai.gt_shanhai.client.recipe.ShanhaiRecipeStackPicker.install();
    }

    private static void onClientChatReceived(ClientChatReceivedEvent event) {
        if (!ShanhaiUiClientConfig.humanisticPrompts() && EngineeringRecognition.isInline(event.getMessage())) {
            event.setCanceled(true);
            return;
        }
        event.setMessage(JeiChatLinkHelper.makeLinks(event.getMessage()));
    }

    private static void onMouseButtonPressed(ScreenEvent.MouseButtonPressed.Pre event) {
        if (event.getButton() != 0 || !(event.getScreen() instanceof ChatScreen)) return;

        var style = Minecraft.getInstance().gui.getChat().getClickedComponentStyleAt(event.getMouseX(), event.getMouseY());
        if (style == null) return;

        ClickEvent clickEvent = style.getClickEvent();
        if (clickEvent == null || clickEvent.getAction() != ClickEvent.Action.RUN_COMMAND) return;

        if (RecipeExportChatLink.reveal(clickEvent.getValue())
                || JeiChatLinkHelper.runSearchCommand(clickEvent.getValue())
                || ShanhaiTerminalReportClient.run(clickEvent.getValue())) {
            event.setCanceled(true);
        }
    }

    private static void onAeTerminalFavoriteKey(ScreenEvent.KeyPressed.Pre event) {
        if (!(event.getScreen() instanceof MEStorageScreen<?> screen)
                || ShanhaiKeyMappings.AE_TERMINAL_FAVORITE == null
                || !ShanhaiKeyMappings.AE_TERMINAL_FAVORITE.isActiveAndMatches(
                        InputConstants.getKey(event.getKeyCode(), event.getScanCode()))) {
            return;
        }
        Slot slot = ((AEBaseScreen<?>) screen).getSlotUnderMouse();
        if (!(slot instanceof RepoSlot repoSlot)) return;
        GridInventoryEntry entry = repoSlot.getEntry();
        if (entry == null || !AeTerminalFavorites.isSupported(entry.getWhat())) return;

        AeTerminalFavorites.toggle(entry.getWhat());
        ((AeTerminalFavoritesScreenAccessor) screen).gtShanhai$getRepo().updateView();
        event.setCanceled(true);
    }

    /** 不允许跨服务器复用旧商店数据：目录 + 钱包/购物车/收藏/银行/花费预览/AE余额全部清空，
     *  否则切存档后、下一次同步到达前会短暂展示上一个存档的余额/账目（财务数字尤其扎眼）。 */
    private static void onClientLoggingOut(net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) {
        com.dishanhai.gt_shanhai.common.machine.aetherophasic.AetherophasicStructureReload.clearClient();
        com.dishanhai.gt_shanhai.client.shop.ClientShopJeiMode.reset();
        com.dishanhai.gt_shanhai.client.shop.ClientShopCatalog.clear();
        com.dishanhai.gt_shanhai.client.shop.ClientWalletAccount.clear();
        com.dishanhai.gt_shanhai.client.shop.ClientShopCart.clear();
        com.dishanhai.gt_shanhai.client.shop.ClientShopFavorites.clear();
        com.dishanhai.gt_shanhai.client.shop.ClientShopPersonalHidden.clear();
        com.dishanhai.gt_shanhai.client.shop.ClientShopBank.clear();
        com.dishanhai.gt_shanhai.client.shop.ClientCostPreview.clear();
        com.dishanhai.gt_shanhai.client.shop.ClientAeCurrencyBalance.clear();
        com.dishanhai.gt_shanhai.client.shop.ClientShopActionResults.clear();
        com.dishanhai.gt_shanhai.client.shop.ClientShopQuestLinks.clear();
        com.dishanhai.gt_shanhai.client.shop.ShopItemHotkey.reset();
        com.dishanhai.gt_shanhai.client.shop.CurrencyItemHotkey.reset();
    }

    /**
     * 软依赖提醒（山海署名，非强制）：装了 JEI 但没装 JEI Optimize 时，进世界提示一句可选装。
     * JEI Optimize 是 All Rights Reserved 协议，gt_shanhai 不能内嵌分发，只能这样提醒玩家自行安装。
     * 只在 {@code ClientPlayerNetworkEvent.LoggingIn}（每次连接服务器/进世界各触发一次，不含重生/换维度）
     * 提一次，不做持久化抑制——不打扰、也不用额外状态管理。
     */
    private static void onClientLoggingIn(net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingIn event) {
        var modList = net.minecraftforge.fml.ModList.get();
        if (!modList.isLoaded("jei") || modList.isLoaded("jeioptimize")) return ;
        var player = event.getPlayer();
        if (player == null) return;
        player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                "§b[山海] §7检测到装了 JEI 但没装 §fJEI Optimize§7，建议自行搜索安装以加速 JEI 首次索引构建（可选，不影响正常游玩）"));
    }
}
