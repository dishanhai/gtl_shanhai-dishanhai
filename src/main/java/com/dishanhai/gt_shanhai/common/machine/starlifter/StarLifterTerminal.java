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
    enum InventoryBay { EXPANDED, HOTBAR, COLLAPSED }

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
        private InterruptibleAnimation inventoryMotion, entrance;
        private int inventorySpace;
        private float inventoryExtent;
        private InventoryBay inventoryBay = InventoryBay.EXPANDED;
        private boolean slotsAvailable = true, hotbarOnly;
        private StarLifterEntrance entranceMode = StarLifterEntrance.OFF;
        private boolean pendingEntrance;
        private boolean entrancePrimed;
        private boolean finishingEntrance;
        private long entranceStarted = -1, entranceInterrupted;
        private net.minecraft.client.resources.sounds.SoundInstance entranceSound;
        private StarLifterTerminalView view;
        private List<SlotWidget> inventorySlots = List.of();
        private final List<Widget> lockedChrome = new java.util.ArrayList<>(3);
        private Position inventoryOrigin;
        private TerminalViewport viewport;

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
            StarLifterTerminalDeparture.clear();
            inventoryMotion = motion().animation(Spring.PANEL, 0);
            inventoryBay = ShanhaiUiClientConfig.starLifterInventoryExpanded() ? InventoryBay.EXPANDED : InventoryBay.COLLAPSED;
            if (getPlayerInventory() != null) inventoryMotion.snapTo(inventoryTarget(inventoryBay));
            entrance = motion().animation(Spring.PANEL, 1);
            entranceMode = StarLifterEntrance.current();
            if (entranceMode == StarLifterEntrance.FIRST && !firstOpen) entranceMode = StarLifterEntrance.QUICK;
            pendingEntrance = entranceMode != StarLifterEntrance.OFF && !StarLifterTerminalView.reducedMotion();
            firstOpen = false;
            StarLifterTerminalDisplay.opened(this);
            updateChromeInput();
            getGui().registerCloseListener(() -> {
                com.dishanhai.gt_shanhai.client.culture.TerminalPersonality.closed(motion().nowMs());
                StarLifterTerminalDisplay.closed(this);
                boolean fullscreen = StarLifterFullscreen.isActive(getGui().getModularUIGui())
                        || StellarResearchOverlay.isActive(getGui().getModularUIGui())
                        || StarLifterTerminalDisplay.isActive(getGui().getModularUIGui());
                StarLifterTerminalDisplay.closeFor(getGui().getModularUIGui());
                StarLifterFullscreen.closeFor(getGui().getModularUIGui());
                StellarResearchOverlay.closeFor(getGui().getModularUIGui());
                float priorOpening = entrance(motion().nowMs());
                stopEntranceSound();
                entrance.close();
                inventoryMotion.close();
                if (view != null) view.closeMotion();
                if (fullscreen || StarLifterTerminalView.reducedMotion() || view == null
                        || getCurrentPage() != getMainPage() || !view.beginDeparture(fullEntrance() ? priorOpening : 1)) {
                    StarLifterTerminalPreview.closeFrame();
                }
            });
        }

        @Override
        @OnlyIn(Dist.CLIENT)
        public void drawInBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
            var screen = getGui().getModularUIGui();
            if (viewport == null || !viewport.matches(screen.width,screen.height)) viewport=new TerminalViewport(screen.width,screen.height);
            int offset=viewport.frameOffset(getParentPosition().x,getSizeWidth(),26);
            if(getSelfPositionX()!=offset)setSelfPositionX(offset);
            var workbench = StarLifterTerminalDisplay.workbench(this);
            if (workbench != null) {
                workbench.draw(graphics, mouseX, mouseY, partialTicks);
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
                return;
            }
            int x = getPosition().x, y = getPosition().y;
            int width = getSize().width, height = getSize().height;
            boolean main = getCurrentPage() == getMainPage();
            if (main && pendingEntrance && !entrancePrimed) {
                // Let the native screen and its overlays lay out before the client tick starts the show.
                entrance.snapTo(0);
                entrancePrimed = true;
            }
            float opening = entrance(motion().nowMs());
            updateChromeInput();
            if (main) {
                try (var profile = StarLifterTerminalPreview.profile("LayoutTransition")) {
                    layoutInventory();
                }
                drawShell(graphics, x, y, width, height, mouseX, mouseY, partialTicks, opening);
            } else {
                graphics.fill(x, y, x + width, y + height, StellarTerminalPresentation.SURFACE);
            }
            var inventory = getPlayerInventory();
            boolean clipInventory = main && inventory != null && inventory.isVisible()
                    && (inventorySpace > 0 || opening < 1);
            boolean revealChrome = main && opening < 1 && entranceMode != StarLifterEntrance.MINIMAL;
            var title = getTitleBar();
            var tabs = getSideTabsWidget();
            var options = getConfiguratorPanel();
            boolean drawTitle = revealChrome && title.isVisible();
            boolean drawTabs = revealChrome && tabs.isVisible();
            boolean drawOptions = revealChrome && options.isVisible();
            if (drawTitle) title.setVisible(false);
            if (drawTabs) tabs.setVisible(false);
            if (drawOptions) options.setVisible(false);
            if (clipInventory) inventory.setVisible(false);
            try {
                super.drawInBackground(graphics, mouseX, mouseY, partialTicks);
            } finally {
                if (clipInventory) inventory.setVisible(true);
                if (drawTitle) title.setVisible(true);
                if (drawTabs) tabs.setVisible(true);
                if (drawOptions) options.setVisible(true);
            }
            float chrome = phase(opening, .24f, .67f);
            if (drawTitle) reveal(graphics, title, fullEntrance() ? phase(opening, .065f, .22f) : chrome, mouseX, mouseY, partialTicks);
            if (drawTabs) reveal(graphics, tabs, chrome, mouseX, mouseY, partialTicks);
            if (drawOptions) reveal(graphics, options, chrome, mouseX, mouseY, partialTicks);
            if (clipInventory) {
                // GT's configurator SVGs share the GUI vertex buffer. Submit them outside the slot clip.
                graphics.flush();
                int top = y + inventoryOrigin.y + inventorySpace;
                int edge = Mth.lerpInt(phase(opening, fullEntrance() ? .87f : .54f, 1), top, y + height);
                graphics.enableScissor(x, top, x + width, edge);
                try {
                    inventory.drawInBackground(graphics, slotsAvailable ? mouseX : -1, slotsAvailable ? mouseY : -1, partialTicks);
                } finally {
                    graphics.flush();
                    graphics.disableScissor();
                }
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
        void layoutWorkbenchInventory(WorkbenchArea area, boolean open, boolean active) {
            var inventory = getPlayerInventory();
            if (inventory == null) return;
            boolean visible = open && area.getHeight() > 0 && area.getWidth() >= inventory.getSizeWidth();
            boolean interactive = visible && active && area.getHeight() >= inventory.getSizeHeight();
            if (visible) {
                var position = getPosition();
                int x = area.getX() + (area.getWidth() - inventory.getSizeWidth()) / 2 - position.x;
                int extra = area.getHeight() - inventory.getSizeHeight();
                int y = area.getY() + (extra < 0 ? extra : extra / 2) - position.y;
                if (inventory.getSelfPositionX() != x || inventory.getSelfPositionY() != y) inventory.setSelfPosition(x, y);
            }
            inventory.setVisible(visible).setActive(interactive);
            if (hotbarOnly) {
                for (int i = 0; i < inventorySlots.size(); i++) {
                    var slot = inventorySlots.get(i);
                    slot.setVisible(true);
                    slot.setActive(false);
                    if (i < 9) slot.setSelfPositionY(inventory.getSizeHeight() - 23);
                }
                hotbarOnly = false;
                slotsAvailable = false;
            }
            setSlotsAvailable(interactive);
        }

        @OnlyIn(Dist.CLIENT)
        void restoreWorkbenchInventory() { layoutInventory(); }

        @OnlyIn(Dist.CLIENT)
        StarLifterTerminalView workbenchView() { return view; }

        @Override
        public boolean mouseClicked(double x, double y, int button) {
            if (StarLifterTerminalDisplay.workbench(this) == null) return super.mouseClicked(x, y, button);
            var inventory = getPlayerInventory();
            return inventory != null && inventory.isActive() && inventory.mouseClicked(x, y, button);
        }

        @Override
        public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
            if (StarLifterTerminalDisplay.workbench(this) == null) return super.mouseDragged(x, y, button, dx, dy);
            var inventory = getPlayerInventory();
            return inventory != null && inventory.isActive() && inventory.mouseDragged(x, y, button, dx, dy);
        }

        @Override
        public boolean mouseReleased(double x, double y, int button) {
            if (StarLifterTerminalDisplay.workbench(this) == null) return super.mouseReleased(x, y, button);
            var inventory = getPlayerInventory();
            return inventory != null && inventory.isActive() && inventory.mouseReleased(x, y, button);
        }

        @Override
        public boolean keyPressed(int key, int scan, int modifiers) {
            if (StarLifterTerminalDisplay.workbench(this) == null) return super.keyPressed(key, scan, modifiers);
            var inventory = getPlayerInventory();
            return inventory != null && inventory.isActive() && inventory.keyPressed(key, scan, modifiers);
        }

        @OnlyIn(Dist.CLIENT)
        private void drawShell(GuiGraphics g, int x, int y, int width, int height, int mx, int my, float partial, float opening) {
            if (opening >= 1 || entranceMode == StarLifterEntrance.MINIMAL) {
                if (view != null) view.drawBackground(g, x, y, width, height, mx, my, partial, opening, 1);
                g.renderOutline(x, y, width, height, StellarTerminalPresentation.RULE);
                return;
            }
            int cx = x + width / 2, cy = y + 74;
            float horizontal = phase(opening, fullEntrance() ? .02f : .08f, fullEntrance() ? .16f : .52f);
            float vertical = phase(opening, fullEntrance() ? .035f : .13f, fullEntrance() ? .34f : .64f);
            int left = Mth.lerpInt(horizontal, cx - 12, x);
            int right = Mth.lerpInt(horizontal, cx + 12, x + width);
            int top = Mth.lerpInt(vertical, cy - 12, y);
            int bottom = Mth.lerpInt(vertical, cy + 12, y + height);
            g.enableScissor(left, top, right, bottom);
            try {
                if (view != null) view.drawBackground(g, x, y, width, height, mx, my, partial, opening, 1);
                g.flush();
            } finally {
                g.disableScissor();
            }
            int alpha = Math.round(220 * phase(opening, .06f, .35f));
            g.renderOutline(left, top, right - left, bottom - top, alpha << 24 | 0x597594);
        }

        @OnlyIn(Dist.CLIENT)
        private static void reveal(GuiGraphics g, Widget group, float amount, int mx, int my, float partial) {
            if (amount <= 0) return;
            var pos = group.getPosition();
            var size = group.getSize();
            g.flush();
            g.enableScissor(pos.x, pos.y, pos.x + Math.round(size.width * amount), pos.y + size.height);
            try {
                group.drawInBackground(g, mx, my, partial);
                g.flush();
            } finally {
                g.disableScissor();
            }
        }

        int inventorySpace() { return inventorySpace; }

        InventoryBay inventoryBay() { return inventoryBay; }
        float inventoryExtent() { return inventoryExtent; }
        float inventoryTarget() { return inventoryMotion.target(); }
        int inventoryHeight() { return getPlayerInventory() == null ? 0 : getPlayerInventory().getSize().height; }
        boolean fullEntrance() { return entranceMode == StarLifterEntrance.FIRST || entranceMode == StarLifterEntrance.FULL; }
        boolean quickEntrance() { return entranceMode == StarLifterEntrance.QUICK; }
        boolean minimalEntrance() { return entranceMode == StarLifterEntrance.MINIMAL; }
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
            updateChromeInput();
        }

        @OnlyIn(Dist.CLIENT)
        private void updateChromeInput() {
            boolean lock = locksEntrance();
            if (!lock) {
                for (var widget : lockedChrome) widget.setActive(true);
                lockedChrome.clear();
            } else if (lockedChrome.isEmpty()) {
                for (var widget : List.of(getTitleBar(), getSideTabsWidget(), getConfiguratorPanel())) {
                    if (widget.isActive()) {
                        lockedChrome.add(widget);
                        widget.setActive(false);
                    }
                }
            }
        }

        @OnlyIn(Dist.CLIENT)
        void startEntrance(boolean full) {
            entranceMode = full ? StarLifterEntrance.FULL : StarLifterEntrance.QUICK;
            finishingEntrance = false;
            pendingEntrance = entrancePrimed = true;
            updateChromeInput();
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
        void toggleInventory() {
            setInventoryBay(switch (inventoryBay) {
                case EXPANDED -> InventoryBay.HOTBAR;
                case HOTBAR -> InventoryBay.COLLAPSED;
                case COLLAPSED -> InventoryBay.EXPANDED;
            }, true);
        }

        @OnlyIn(Dist.CLIENT)
        boolean setInventoryBay(InventoryBay bay, boolean remember) {
            if (inventoryMotion == null || inventoryOrigin == null) return false;
            if (inventoryBay == bay) return true;
            if (!checkInventoryIdle()) return false;
            inventoryBay = bay;
            if (remember && bay != InventoryBay.HOTBAR) {
                ShanhaiUiClientConfig.setStarLifterInventoryExpanded(bay == InventoryBay.EXPANDED);
            }
            setSlotsAvailable(false);
            inventoryMotion.animateTo(inventoryTarget(bay), motion().nowMs());
            return true;
        }

        private int inventoryTarget(InventoryBay bay) {
            return switch (bay) {
                case EXPANDED -> 0;
                case HOTBAR -> inventoryHeight() - 27;
                case COLLAPSED -> inventoryHeight();
            };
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
        private void layoutInventory() {
            var inventory = getPlayerInventory();
            if (inventoryOrigin == null || inventoryMotion == null || inventory == null) return;
            inventoryExtent = Mth.clamp(inventoryMotion.sample(motion().nowMs(), StarLifterTerminalView.reducedMotion()),
                    0, inventory.getSize().height);
            int space = Math.round(inventoryExtent);
            inventorySpace = space;
            int y = inventoryOrigin.y + space;
            if (y != inventory.getSelfPosition().y) inventory.setSelfPosition(new Position(inventoryOrigin.x, y));
            boolean onlyHotbar = inventoryBay == InventoryBay.HOTBAR;
            if (onlyHotbar || hotbarOnly) {
                for (int i = 0; i < inventorySlots.size(); i++) {
                    var slot = inventorySlots.get(i);
                    if (i < 9) {
                        int row = inventory.getSize().height - 23 - (onlyHotbar ? space : 0);
                        if (row != slot.getSelfPosition().y) slot.setSelfPositionY(row);
                    } else if (hotbarOnly != onlyHotbar) slot.setVisible(!onlyHotbar);
                }
            }
            hotbarOnly = onlyHotbar;
            boolean visible = space < inventory.getSize().height;
            boolean interactable = visible && !inventoryMotion.running() && acceptsInventoryInput();
            inventory.setVisible(visible).setActive(interactable);
            setSlotsAvailable(interactable);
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
                for (int i = 0; i < inventorySlots.size(); i++) {
                    var slot = inventorySlots.get(i);
                    slot.setDrawHoverOverlay(false);
                    slot.setVisible(true);
                    if (i < 9) slot.setSelfPositionY(getPlayerInventory().getSize().height - 23);
                }
                hotbarOnly = false;
                inventoryOrigin = getPlayerInventory().getSelfPosition();
                inventorySpace = 0;
                setSlotsAvailable(true);
            }
            StarLifterTerminalChrome.apply(getSideTabsWidget(), getConfiguratorPanel());
        }
    }

    static float phase(float time, float start, float end) {
        float t = Mth.clamp((time - start) / (end - start), 0, 1);
        return t * t * (3 - 2 * t);
    }
}
