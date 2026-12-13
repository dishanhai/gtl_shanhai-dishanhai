package com.dishanhai.gt_shanhai.common.machine.starlifter;

import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalViewport;
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterTerminalPreview;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.StarLifterEntrance;
import com.dishanhai.sh_better_ui.compat.ldlib.GlassPanelTexture;
import com.dishanhai.sh_better_ui.client.gui.scaled.InterruptibleAnimation;
import com.dishanhai.sh_better_ui.client.gui.scaled.Spring;
import com.gregtechceu.gtceu.api.gui.fancy.FancyMachineUIWidget;
import com.gregtechceu.gtceu.api.gui.fancy.IFancyUIProvider;
import com.lowdragmc.lowdraglib.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib.gui.texture.TextTexture;
import com.lowdragmc.lowdraglib.gui.widget.ButtonWidget;
import com.lowdragmc.lowdraglib.gui.widget.ImageWidget;
import com.lowdragmc.lowdraglib.gui.widget.SlotWidget;
import com.lowdragmc.lowdraglib.gui.widget.Widget;
import com.lowdragmc.lowdraglib.gui.widget.WidgetGroup;
import com.lowdragmc.lowdraglib.utils.Position;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import java.util.List;

import static com.dishanhai.sh_better_ui.client.api.ShBetterUiApi.motion;
import static com.dishanhai.sh_better_ui.client.gui.scaled.InterruptibleAnimation.BlendCurve.LINEAR;

public final class StarLifterTerminal extends WidgetGroup {
    static final int WIDTH = 276, HEIGHT = 140;
    static final String TEXT = "gt_shanhai.star_lifter.terminal.";
    StarLifterTerminal(StarLifterControllerMachine machine, Frame frame) {
        super(0, 0, WIDTH, HEIGHT);
        var sync = new StarLifterTerminalSync(machine);
        addWidget(sync);
        if (machine.isRemote()) addClientView(machine, sync, frame);
    }

    @OnlyIn(Dist.CLIENT)
    private void addClientView(StarLifterControllerMachine machine, StarLifterTerminalSync sync, Frame frame) {
        addWidget(new StarLifterTerminalView(machine, sync, frame));
    }

    /** Retains the original GT player inventory, part menus, and machine configurators. */
    public static final class Frame extends FancyMachineUIWidget {
        private static boolean firstOpen = true;
        private final StarLifterControllerMachine machine;
        private InterruptibleAnimation entrance;
        private boolean slotsAvailable = true, hotbarOnly;
        private StarLifterEntrance entranceMode = StarLifterEntrance.OFF;
        private boolean pendingEntrance;
        private boolean entrancePrimed;
        private boolean finishingEntrance;
        private long entranceStarted = -1, entranceInterrupted;
        private net.minecraft.client.resources.sounds.SoundInstance entranceSound;
        private StarLifterTerminalView view;
        private List<SlotWidget> inventorySlots = List.of();
        private TerminalViewport viewport;
        private String machineReturn;
        private int machineScroll;
        boolean expanded;

        Frame(StarLifterControllerMachine machine) {
            super(machine, WIDTH + 8, HEIGHT + 94);
            this.machine = machine;
            setBackground(IGuiTexture.EMPTY);
            getSideTabsWidget().setSelfPosition(new Position(-26, 0));
        }

        @Override
        public void initWidget() {
            super.initWidget();
            if (isRemote()) registerClientClose();
        }

        @OnlyIn(Dist.CLIENT)
        private void registerClientClose() {
            entrance = motion().animation(Spring.PANEL, 1);
            entranceMode = StarLifterEntrance.current();
            if (entranceMode == StarLifterEntrance.FIRST && !firstOpen) entranceMode = StarLifterEntrance.QUICK;
            pendingEntrance = entranceMode != StarLifterEntrance.OFF && !StarLifterTerminalView.reducedMotion();
            firstOpen = false;
            StarLifterTerminalDisplay.opened(this);
            getGui().registerCloseListener(() -> {
                com.dishanhai.gt_shanhai.client.culture.TerminalPersonality.closed(motion().nowMs());
                StarLifterTerminalDisplay.closed(this);
                releasePage();
                stopEntranceSound();
                entrance.close();
            });
        }

        /** GT rebuilds the main widget and sync when returning from a machine part. */
        @OnlyIn(Dist.CLIENT)
        private void releasePage() {
            if (view == null) return;
            var screen = getGui().getModularUIGui();
            StellarResearchOverlay.closeFor(screen);
            StarLifterTerminalDisplay.closeFor(screen);
            view.closeMotion();
            view = null;
            StarLifterTerminalPreview.closeFrame();
        }

        @Override
        @OnlyIn(Dist.CLIENT)
        public void drawInBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
            var screen = getGui().getModularUIGui();
            if (viewport == null || !viewport.matches(screen.width,screen.height)) viewport=new TerminalViewport(screen.width,screen.height);
            int offset=viewport.frameOffset(getParentPosition().x,getSizeWidth(),26);
            if(getSelfPositionX()!=offset)setSelfPositionX(offset);
            if (getCurrentPage() != getMainPage()) {
                var pos = getPosition();
                graphics.fill(pos.x, pos.y, pos.x + getSizeWidth(), pos.y + getSizeHeight(), StellarTerminalPresentation.SURFACE);
                super.drawInBackground(graphics, mouseX, mouseY, partialTicks);
                return;
            }
            if (pendingEntrance && !entrancePrimed) {
                entrance.snapTo(0);
                entrancePrimed = true;
            }
            float opening = entrance(motion().nowMs());
            var workbench = StarLifterTerminalDisplay.open(screen, this);
            if (machineReturn != null) {
                workbench.restoreMachineFocus(machineReturn, machineScroll);
                machineReturn = null;
            }
            boolean locked = locksEntrance();
            workbench.draw(graphics, locked ? -1 : mouseX, locked ? -1 : mouseY, partialTicks);
            var inventory = getPlayerInventory();
            if (inventory != null && inventory.isVisible()) {
                var area = workbench.inventoryArea();
                graphics.enableScissor(area.getX(), area.getY(), area.getRight(), area.getBottom());
                try {
                    inventory.drawInBackground(graphics, slotsAvailable ? mouseX : -1, slotsAvailable ? mouseY : -1, partialTicks);
                    graphics.flush();
                } finally {
                    graphics.disableScissor();
                }
            }
            if (opening < 1 && (fullEntrance() || quickEntrance())) {
                view.drawEntrance(graphics, mouseX, mouseY, partialTicks, opening);
            }
        }

        @Override
        @OnlyIn(Dist.CLIENT)
        public void drawInForeground(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
            var workbench = StarLifterTerminalDisplay.workbench(this);
            if (workbench == null) {
                super.drawInForeground(graphics, mouseX, mouseY, partialTicks);
            } else {
                var inventory = getPlayerInventory();
                if (inventory != null && inventory.isActive()) inventory.drawInForeground(graphics, mouseX, mouseY, partialTicks);
                workbench.drawTooltip(graphics, mouseX, mouseY);
            }
        }

        @OnlyIn(Dist.CLIENT)
        void layoutWorkbenchInventory(WorkbenchArea area, boolean open, boolean active, boolean hotbar) {
            var inventory = getPlayerInventory();
            if (inventory == null) return;
            int rowsHeight = hotbar ? 27 : inventoryHeight();
            boolean visible = open && area.getHeight() > 0 && area.getWidth() >= inventory.getSizeWidth();
            boolean interactive = visible && active && !locksEntrance() && area.getHeight() >= rowsHeight;
            if (visible) {
                var position = getPosition();
                int x = area.getX() + (area.getWidth() - inventory.getSizeWidth()) / 2 - position.x;
                int extra = area.getHeight() - rowsHeight;
                int y = area.getY() + (extra < 0 ? extra : extra / 2) - position.y;
                if (inventory.getSelfPositionX() != x || inventory.getSelfPositionY() != y) inventory.setSelfPosition(x, y);
            }
            inventory.setVisible(visible).setActive(interactive);
            if (hotbarOnly != hotbar) {
                hotbarOnly = hotbar;
                for (int i = 0; i < inventorySlots.size(); i++) {
                    var slot = inventorySlots.get(i);
                    if (i < 9) slot.setSelfPositionY(rowsHeight - 23);
                    else slot.setVisible(!hotbar);
                    slot.setActive(interactive && slot.isVisible());
                }
            }
            setSlotsAvailable(interactive);
        }

        @OnlyIn(Dist.CLIENT)
        StarLifterTerminalView workbenchView() { return view; }

        /** Keep GT's own page history, click packets and widget IDs, including for modded parts. */
        @OnlyIn(Dist.CLIENT)
        void openMachinePage(String source, int scroll, int sideTab) {
            if (!checkInventoryIdle()) return;
            if (sideTab < 0) {
                var menu = getTitleBar().getWidgetsByType(ButtonWidget.class).stream()
                        .filter(button -> button.isActive() && button.isVisible()).findFirst();
                if (menu.isEmpty() || !activate(menu.get())) return;
            } else {
                var tabs = getSideTabsWidget();
                var pos = tabs.getPosition();
                int x = pos.x + 12, y = pos.y + 8 + (sideTab + 1) * 24 + 12;
                if (tabs.getHoveredTab(x, y) != tabs.getSubTabs().get(sideTab)) return;
                tabs.mouseClicked(x, y, 0);
            }
            machineReturn = source;
            machineScroll = scroll;
        }

        @OnlyIn(Dist.CLIENT)
        boolean activate(Widget widget) {
            if (!widget.isActive() || !widget.isVisible() || !checkInventoryIdle()) return false;
            var pos = widget.getPosition();
            return widget.mouseClicked(pos.x + widget.getSizeWidth() * .5, pos.y + widget.getSizeHeight() * .5, 0);
        }

        @Override
        public boolean mouseClicked(double x, double y, int button) {
            if (getCurrentPage() != getMainPage()) return super.mouseClicked(x, y, button);
            var inventory = getPlayerInventory();
            return inventory != null && inventory.isActive() && inventory.mouseClicked(x, y, button);
        }

        @Override
        public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
            if (getCurrentPage() != getMainPage()) return super.mouseDragged(x, y, button, dx, dy);
            var inventory = getPlayerInventory();
            return inventory != null && inventory.isActive() && inventory.mouseDragged(x, y, button, dx, dy);
        }

        @Override
        public boolean mouseReleased(double x, double y, int button) {
            if (getCurrentPage() != getMainPage()) return super.mouseReleased(x, y, button);
            var inventory = getPlayerInventory();
            if (inventory == null || !inventory.isActive()) return false;
            boolean handled = inventory.mouseReleased(x, y, button);
            var screen = getGui().getModularUIGui();
            // LDLib only forwards releases over a slot. Finish an outstanding drag in the
            // native menu, cancelling an empty selection so a glass click cannot drop a stack.
            if (!screen.getQuickCrafting()) return handled;
            screen.superMouseReleased(x, y, screen.getQuickCraftSlots().isEmpty() ? -1 : button);
            return true;
        }

        @Override
        public boolean keyPressed(int key, int scan, int modifiers) {
            if (getCurrentPage() != getMainPage()) return super.keyPressed(key, scan, modifiers);
            var inventory = getPlayerInventory();
            return inventory != null && inventory.isActive() && inventory.keyPressed(key, scan, modifiers);
        }

        int inventoryHeight() { return getPlayerInventory() == null ? 0 : getPlayerInventory().getSize().height; }
        boolean fullEntrance() { return entranceMode == StarLifterEntrance.FIRST || entranceMode == StarLifterEntrance.FULL; }
        boolean quickEntrance() { return entranceMode == StarLifterEntrance.QUICK; }
        boolean acceptsInventoryInput() { return entrance == null || !pendingEntrance && !entrance.running(); }
        boolean locksEntrance() {
            return entrance != null && entranceMode != StarLifterEntrance.MINIMAL && getCurrentPage() == getMainPage()
                    && !StarLifterTerminalView.reducedMotion() && !acceptsInventoryInput();
        }
        boolean allowsBootPointer(double x, double y) { return view != null && view.overBootSkip(x, y); }
        void scrollBoot(double x, double y, double delta) { if (view != null) view.scrollBoot(x, y, delta); }
        void attach(StarLifterTerminalView view) { this.view = view; }
        float entrance(long now) { return entrance == null ? 1 : entrance.sample(now, StarLifterTerminalView.reducedMotion()); }

        int bootElapsed(long now) {
            if (entranceStarted < 0) return -1;
            return (int) Math.clamp((finishingEntrance ? entranceInterrupted : now) - entranceStarted, 0, entranceMode.durationMs);
        }

        boolean playingBoot() { return entranceStarted >= 0 && !finishingEntrance; }

        float bootOpacity(long now) {
            if (entranceStarted < 0) return 0;
            return finishingEntrance ? 1 - phase(now - entranceInterrupted, 0, 115) : 1;
        }

        @Override
        @OnlyIn(Dist.CLIENT)
        public void updateScreen() {
            super.updateScreen();
            if (entrance == null) return;
            if (StarLifterTerminalView.reducedMotion() || getCurrentPage() != getMainPage()) {
                cancelEntrance();
            } else if (pendingEntrance && entrancePrimed) {
                startEntrance(entranceMode);
            }
        }

        @OnlyIn(Dist.CLIENT)
        void replayEntrance() {
            if (!checkInventoryIdle() || StarLifterTerminalView.reducedMotion()) return;
            startEntrance(StarLifterEntrance.FULL);
        }

        @OnlyIn(Dist.CLIENT)
        private void startEntrance(StarLifterEntrance mode) {
            if (entrance == null) return;
            pendingEntrance = false;
            if (StarLifterTerminalView.reducedMotion()) {
                entrance.snapTo(1);
                return;
            }
            entranceMode = mode;
            finishingEntrance = false;
            long now = motion().nowMs();
            entranceStarted = now;
            entrance.snapTo(0);
            entrance.blendTo(1, now, 0, mode.durationMs, LINEAR);
            stopEntranceSound();
            if (fullEntrance() && ShanhaiUiClientConfig.engineeringVolume() > 0) {
                entranceSound = StarLifterTerminalSounds.BOOT.instance();
                Minecraft.getInstance().getSoundManager().play(entranceSound);
            } else if (mode == StarLifterEntrance.QUICK) {
                StarLifterTerminalSounds.OPEN.play();
            }
            if (view != null) view.startBoot(now, fullEntrance());
        }

        @OnlyIn(Dist.CLIENT)
        private void stopEntranceSound() {
            if (entranceSound == null) return;
            Minecraft.getInstance().getSoundManager().stop(entranceSound);
            entranceSound = null;
        }

        @OnlyIn(Dist.CLIENT)
        boolean skipEntrance() {
            if (entrance == null || !pendingEntrance && !entrance.running() || finishingEntrance) return false;
            pendingEntrance = false;
            finishingEntrance = true;
            entranceInterrupted = motion().nowMs();
            stopEntranceSound();
            if (view != null) view.cancelBootCamera();
            entrance.blendTo(1, entranceInterrupted, 0, 115, LINEAR);
            return true;
        }

        @OnlyIn(Dist.CLIENT)
        void cancelEntrance() {
            if (pendingEntrance || entrance.running() || playingBoot() && bootElapsed(motion().nowMs()) < entranceMode.durationMs) {
                pendingEntrance = false;
                entranceStarted = -1;
                entrance.snapTo(1);
                stopEntranceSound();
                if (view != null) view.cancelBootCamera();
            }
        }

        @OnlyIn(Dist.CLIENT)
        boolean canHideInventory() {
            var screen = getGui().getModularUIGui();
            return !screen.getQuickCrafting() && screen.getDraggingElement() == null && screen.getMenu().getCarried().isEmpty();
        }

        @OnlyIn(Dist.CLIENT)
        boolean checkInventoryIdle() {
            if (canHideInventory()) return true;
            Minecraft.getInstance().player.displayClientMessage(Component.translatable(TEXT + "inventory.busy"), true);
            return false;
        }

        @OnlyIn(Dist.CLIENT)
        private void setSlotsAvailable(boolean available) {
            if (available == slotsAvailable) return;
            slotsAvailable = available;
            for (var slot : inventorySlots) slot.setActive(available && slot.isVisible());
        }

        @Override
        public void detectAndSendChanges() {
            var menu = getGui();
            if (menu.entityPlayer instanceof ServerPlayer player && player.containerMenu == menu.getModularUIContainer()
                    && !machine.canUseTerminal(player)) {
                player.closeContainer();
                return;
            }
            super.detectAndSendChanges();
        }

        @Override
        protected void setupFancyUI(IFancyUIProvider provider, boolean showInventory) {
            if (isRemote()) releasePage();
            super.setupFancyUI(provider, showInventory);
            if (isRemote()) styleChrome();
        }

        @OnlyIn(Dist.CLIENT)
        private void styleChrome() {
            var panel = GlassPanelTexture.smokePanel();
            for (var section : getTitleBar().getWidgetsByType(WidgetGroup.class)) section.setBackground(panel);
            for (var image : getTitleBar().getWidgetsByType(ImageWidget.class)) {
                if (image.getImage() instanceof TextTexture title) {
                    title.updateText(getCurrentHomePage().getTitle().getString());
                    title.setColor(0xffeeefff).setDropShadow(false);
                }
            }
            for (var button : getTitleBar().getWidgetsByType(ButtonWidget.class)) {
                if (button.getBackgroundTexture() instanceof TextTexture label) label.setColor(0xffc7cdec);
            }
            if (getPlayerInventory() != null) {
                var skin = new StarLifterInventorySkin(() -> StarLifterTerminalDisplay.workbench(this) != null);
                getPlayerInventory().setBackground(skin.panel());
                getPlayerInventory().setSlotBackground(skin.slot());
                inventorySlots = getPlayerInventory().getWidgetsByType(SlotWidget.class);
                slotsAvailable = getCurrentPage() != getMainPage() && getPlayerInventory().isActive();
                for (int i = 0; i < inventorySlots.size(); i++) {
                    var slot = inventorySlots.get(i);
                    slot.setDrawHoverOverlay(false);
                    slot.setVisible(true).setActive(slotsAvailable);
                    if (i < 9) slot.setSelfPositionY(getPlayerInventory().getSize().height - 23);
                }
                hotbarOnly = false;
                if (getCurrentPage() == getMainPage()) getPlayerInventory().setVisible(false).setActive(false);
            }
            StarLifterTerminalChrome.apply(getSideTabsWidget(), getConfiguratorPanel());
        }
    }

    static float phase(float time, float start, float end) {
        float t = Mth.clamp((time - start) / (end - start), 0, 1);
        return t * t * (3 - 2 * t);
    }
}
