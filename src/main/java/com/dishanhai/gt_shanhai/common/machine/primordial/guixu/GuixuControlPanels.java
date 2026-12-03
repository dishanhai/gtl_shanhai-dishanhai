package com.dishanhai.gt_shanhai.common.machine.primordial.guixu;

import com.dishanhai.gt_shanhai.client.gui.guixu.GuixuModulePage;
import com.dishanhai.gt_shanhai.client.gui.guixu.GuixuWorkbench;
import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialOmegaEngineModuleBase;
import com.dishanhai.gt_shanhai.network.ShanhaiStructureHighlightPacket;
import com.gregtechceu.gtceu.api.gui.GuiTextures;
import com.gregtechceu.gtceu.api.gui.fancy.FancyMachineUIWidget;
import com.gregtechceu.gtceu.api.gui.fancy.IFancyUIProvider;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.recipe.GTRecipeType;
import com.lowdragmc.lowdraglib.gui.texture.GuiTextureGroup;
import com.lowdragmc.lowdraglib.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib.gui.texture.ItemStackTexture;
import com.lowdragmc.lowdraglib.gui.texture.TextTexture;
import com.lowdragmc.lowdraglib.gui.widget.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import org.gtlcore.gtlcore.api.machine.trait.IRecipeStatus;
import org.gtlcore.gtlcore.api.recipe.RecipeResult;
import java.util.List;

/** 山海：專屬模式與 24 槽控制頁，動態文字由服務端取樣同步。 */
public final class GuixuControlPanels {
    private GuixuControlPanels() {}

    public static IFancyUIProvider modes(GuixuVisionCoreMachine host) {
        return new IFancyUIProvider() {
            @Override public Component getTitle() { return Component.literal("工作模式"); }
            @Override public IGuiTexture getTabIcon() { return new ItemStackTexture(Items.COMPARATOR); }
            @Override public Widget createMainPage(FancyMachineUIWidget widget) {
                WidgetGroup page = new WidgetGroup(0, 0, 210, 150);
                page.setBackground(GuiTextures.BACKGROUND_INVERSE);
                page.addWidget(new LabelWidget(6, 5, "§6归墟工作模式"));
                GTRecipeType[] types = host.getAllSelectableRecipeTypes();
                for (int i = 0; i < types.length; i++) {
                    GTRecipeType type = types[i];
                    int y = 25 + i * 27;
                    page.addWidget(new ButtonWidget(6, y, 198, 22, GuiTextures.BUTTON,
                            click -> host.selectOnlyRecipeType(type)));
                    page.addWidget(new LabelWidget(12, y + 7, () ->
                            (host.isRecipeTypeSelected(type) ? "§a▶ " : "§7  ")
                                    + Component.translatable("gtceu." + type.registryName.getPath()).getString()));
                }
                page.addWidget(new LabelWidget(6, 113, "§7切换仅影响下一批，不中断已扣料配方"));
                page.addWidget(new LabelWidget(6, 128, "§7加工由能源仓供电；发电存入动力仓"));
                return page;
            }
        };
    }

    public static IFancyUIProvider modules(GuixuVisionCoreMachine host) { return new ModulePanel(host); }

    private static final class ModulePanel implements IFancyUIProvider {
        private final GuixuVisionCoreMachine host;
        private int selected;
        private long cachedTick = Long.MIN_VALUE;
        private final SlotInfo[] cache = new SlotInfo[GuixuHostGeometry.SLOT_COUNT];

        private ModulePanel(GuixuVisionCoreMachine host) { this.host = host; }
        @Override public Component getTitle() { return GuixuArchiveReadouts.text("workbench.modules"); }
        @Override public IGuiTexture getTabIcon() { return new ItemStackTexture(Items.END_CRYSTAL); }

        @Override
        public Widget createMainPage(FancyMachineUIWidget widget) {
            if (widget instanceof GuixuWorkbench workbench) {
                var detail = new ComponentPanelWidget(4, 3, lines -> details(lines, workbench.getSelectedModule()));
                detail.textSupplier(host.isRemote() ? null : lines -> details(lines, workbench.getSelectedModule()));
                return new GuixuModulePage(host, workbench, detail, click -> {
                    if (!click.isRemote && detail.getGui() != null
                            && detail.getGui().entityPlayer instanceof ServerPlayer player) {
                        locate(player, workbench.getSelectedModule());
                    }
                });
            }
            WidgetGroup page = new WidgetGroup(0, 0, 244, 107);
            page.setBackground(GuiTextures.BACKGROUND_INVERSE);
            page.addWidget(new LabelWidget(6, 5, "§6外环模组 1–16"));
            page.addWidget(new LabelWidget(6, 48, "§b上柱"));
            page.addWidget(new LabelWidget(74, 48, "§d下柱"));
            for (int i = 0; i < GuixuHostGeometry.SLOT_COUNT; i++) {
                int slot = i;
                int x = 6 + i % 8 * 17;
                int y = i < 16 ? 17 + i / 8 * 15 : 60;
                ButtonWidget button = new ButtonWidget(x, y, 16, 14, GuiTextures.BUTTON,
                        click -> selected = slot);
                page.addWidget(button);
                page.addWidget(new LabelWidget(x + 2, y + 3,
                        () -> info(slot).color + (selected == slot ? "§l" : "") + (slot + 1)));
            }
            page.addWidget(new LabelWidget(6, 84, "§7点选槽位查看完整资料"));
            boolean remote = host.isRemote();
            var details = new DraggableScrollableWidgetGroup(145, 4, 95, 79);
            details.setBackground(GuiTextures.DISPLAY);
            details.setYScrollBarWidth(4);
            details.addWidget(new ComponentPanelWidget(4, 4, lines -> details(lines, selected))
                    .textSupplier(remote ? null : lines -> details(lines, selected)).setMaxWidthLimit(84));
            page.addWidget(details);
            page.addWidget(new ButtonWidget(145, 87, 95, 16,
                    new GuiTextureGroup(GuiTextures.BUTTON, new TextTexture("定位所选模组", -1)), click -> {
                        if (!click.isRemote && page.getGui() != null
                                && page.getGui().entityPlayer instanceof ServerPlayer player) {
                            locate(player, selected);
                        }
                    }));
            return page;
        }

        private void locate(ServerPlayer player, int slot) {
            if (host.getLevel() != player.level()) return;
            BlockPos pos = host.getModuleScanPositions()[slot];
            ShanhaiStructureHighlightPacket.sendTo(player, player.level().dimension(),
                    System.currentTimeMillis() + 15000,
                    List.of(new ShanhaiStructureHighlightPacket.Marker(pos, 0x84CFE4)));
            player.displayClientMessage(GuixuArchiveReadouts.text("workbench.module.located", slot + 1, pos.toShortString()), false);
        }

        private SlotInfo info(int index) {
            long tick = host.getLevel() == null ? 0L : host.getLevel().getGameTime() / 10;
            if (cachedTick != tick || cache[index] == null) {
                BlockPos[] positions = host.getModuleScanPositions();
                for (int i = 0; i < cache.length; i++) cache[i] = inspect(positions[i]);
                cachedTick = tick;
            }
            return cache[index];
        }

        private SlotInfo inspect(BlockPos pos) {
            var level = host.getLevel();
            if (host.isRemote()) return SlotInfo.empty(pos, "workbench.pending", "§7");
            if (level == null || !level.hasChunkAt(pos)) return SlotInfo.empty(pos, "locate.unloaded", "§8");
            MetaMachine machine = MetaMachine.getMachine(level, pos);
            if (!(machine instanceof PrimordialOmegaEngineModuleBase module)) {
                return SlotInfo.empty(pos, level.isEmptyBlock(pos) ? "workbench.module.empty" : "workbench.module.incompatible", "§7");
            }
            var logic = module.getRecipeLogic();
            boolean linked = host.isFormed() && module.getHost() == host && host.getModuleSet().contains(module);
            String status = !module.isFormed() ? "workbench.module.unformed" : !linked ? "workbench.module.unlinked"
                    : !logic.isWorkingEnabled() ? "operation.disabled" : logic.isWorking() ? "slot.active"
                    : GuixuVisionCoreMachine.isBlocked(logic) ? "slot.blocked" : "slot.idle";
            String color = !module.isFormed() || !linked ? "§c" : logic.isWorking() ? "§a"
                    : GuixuVisionCoreMachine.isBlocked(logic) ? "§e" : "§7";
            RecipeResult result = ((IRecipeStatus) logic).getWorkingStatus();
            if (result == null || result.isSuccess()) result = ((IRecipeStatus) logic).getRecipeStatus();
            Component reason = result != null && !result.isSuccess() && result.reason() != null
                    ? result.reason() : Component.empty();
            if (logic.isWaiting() && !logic.getFancyTooltip().isEmpty()) {
                var waiting = Component.empty();
                for (Component line : logic.getFancyTooltip()) waiting.append(line).append("；");
                reason = waiting;
            }
            return new SlotInfo(pos, Component.translatable(module.getDefinition().getBlock().getDescriptionId()),
                    module.getDefinition().getId().toString(), status, color, module.getModuleLevel(),
                    module.getCurrentParallel(), logic.getProgress(), logic.getMaxProgress(), reason);
        }

        private void details(List<Component> text, int selected) {
            SlotInfo info = info(selected);
            text.add(GuixuArchiveReadouts.text(info.status));
            text.add(GuixuArchiveReadouts.text("workbench.module.position", info.pos.toShortString()));
            if (info.id.isEmpty()) return;
            text.add(info.name);
            text.add(Component.literal(info.id));
            text.add(GuixuArchiveReadouts.text("workbench.module.level", info.level));
            text.add(GuixuArchiveReadouts.text("workbench.module.parallel", info.parallel));
            text.add(GuixuArchiveReadouts.text("workbench.module.progress", info.progress, info.duration));
            if (!info.reason.getString().isEmpty())
                text.add(GuixuArchiveReadouts.text("workbench.module.reason", info.reason));
        }
    }

    private record SlotInfo(BlockPos pos, Component name, String id, String status, String color,
                            int level, long parallel, int progress, int duration, Component reason) {
        private static SlotInfo empty(BlockPos pos, String status, String color) {
            return new SlotInfo(pos, Component.empty(), "", status, color, 0, 0L, 0, 0, Component.empty());
        }
    }
}
