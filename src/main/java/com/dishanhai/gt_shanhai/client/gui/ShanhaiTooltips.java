// Author: dishanhai
package com.dishanhai.gt_shanhai.client.gui;

import com.dishanhai.gt_shanhai.client.gui.primordial.OmegaFrame;
import com.dishanhai.gt_shanhai.client.gui.primordial.PrimordialTooltip;
import com.dishanhai.gt_shanhai.client.gui.starlifter.StarLifterTooltip;
import com.dishanhai.gt_shanhai.client.branding.BrandClient;
import com.dishanhai.gt_shanhai.client.guide.JeiKnowledgeContext;
import com.dishanhai.gt_shanhai.client.guide.RecipeViewerKnowledgeContext;
import com.dishanhai.gt_shanhai.client.renderer.HaloEndTooltipRenderer;
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry;
import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialIdentity;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig;
import com.dishanhai.gt_shanhai.client.ShanhaiJEIPlugin;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences;
import com.dishanhai.sh_better_ui.client.gui.tooltip.TooltipSurface;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipPositionResolver.Rect;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipTheme;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipTypes;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipTypes.Density;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.lowdragmc.lowdraglib.gui.modular.ModularUIGuiContainer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.event.RenderTooltipEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;
import java.util.ArrayList;
import org.joml.Matrix4f;

/** Forge ownership and semantic selection for native, LDLib and vanilla tooltips. */
public final class ShanhaiTooltips {
    private static final String MOD_PACKAGE = "com.dishanhai.gt_shanhai.";
    private static final String GUIDE_PACKAGE = "com.dishanhai.uge.";

    private ShanhaiTooltips() {}

    public static void gather(RenderTooltipEvent.GatherComponents event) {
        var screen = Minecraft.getInstance().screen;
        var stack = event.getItemStack();
        if (!applies(stack, screen)) return;
        var theme = theme(stack, screen, event.getScreenWidth(), event.getScreenHeight());
        int width = Math.min(theme.maximumWidth(), event.getScreenWidth() - 2 * TooltipSurface.SAFE_MARGIN)
                - 2 * theme.padding();
        if (event.getMaxWidth() > 0) width = Math.min(width, event.getMaxWidth());
        if (width > 0) event.setMaxWidth(width);
    }

    public static void render(RenderTooltipEvent.Pre event) {
        if (!Minecraft.getInstance().isRunning()) return;
        StarLifterTooltip.tooltip(event);
        if (event.isCanceled()) return;
        var screen = Minecraft.getInstance().screen;
        var stack = event.getItemStack();
        boolean engineeringRecipe = stack.isEmpty() && ModList.get().isLoaded("jei")
                && JeiKnowledgeContext.hasEngineeringRecipe(screen, event.getX(), event.getY());
        boolean emiRecipe = stack.isEmpty() && RecipeViewerKnowledgeContext.ownsEmiTooltip(screen, event.getX(), event.getY());
        if (!engineeringRecipe && !emiRecipe && !applies(stack, screen)) return;
        int width = event.getScreenWidth(), height = event.getScreenHeight();
        boolean halo = HaloEndTooltipRenderer.shouldRender(stack);
        var theme = engineeringRecipe || emiRecipe ? material(TooltipTypes.ITEM, TooltipSurface.NEUTRAL_ACCENT, width, height)
                : theme(stack, screen, width, height);
        var obstacles = exclusions(screen, width, height);
        var components = event.getComponents();
        if (!components.isEmpty() && !stack.isEmpty() && theme.cut() >= 5
                && PrimordialIdentity.ENGINE.equals(ForgeRegistries.ITEMS.getKey(stack.getItem()))) {
            var branded = new ArrayList<ClientTooltipComponent>(components.size());
            branded.add(new OmegaTitle(components.getFirst()));
            branded.addAll(components.subList(1, components.size()));
            if (TooltipSurface.renderNative(event.getGraphics(), event.getFont(), branded, width, height,
                    event.getX(), event.getY(), event.getTooltipPositioner(), theme, obstacles)) {
                event.setCanceled(true);
                return;
            }
        }
        if (TooltipSurface.renderNative(event.getGraphics(), event.getFont(), components,
                event.getScreenWidth(), event.getScreenHeight(), event.getX(), event.getY(), event.getTooltipPositioner(),
                theme, obstacles)) {
            event.setCanceled(true);
            if (halo && obstacles.isEmpty() && event.getTooltipPositioner() == DefaultTooltipPositioner.INSTANCE) {
                HaloEndTooltipRenderer.decorate(event.getGraphics(), event.getFont(), components, event.getX(), event.getY(), theme);
            }
        }
    }

    public static void renderLines(GuiGraphics graphics, Font font, List<FormattedCharSequence> text, int x, int y,
                                   TooltipTypes.Type type) {
        var theme = material(type, TooltipSurface.NEUTRAL_ACCENT, graphics.guiWidth(), graphics.guiHeight());
        var components = text.stream().map(ClientTooltipComponent::create).toList();
        if (!TooltipSurface.renderNative(graphics, font, components, graphics.guiWidth(), graphics.guiHeight(), x, y,
                DefaultTooltipPositioner.INSTANCE, theme, List.of())) graphics.renderTooltip(font, text, x, y);
    }

    private static boolean applies(ItemStack stack, Screen screen) {
        if (ShanhaiUiClientConfig.thirdPartyTooltips()) return true;
        if (!stack.isEmpty()) {
            var id = ForgeRegistries.ITEMS.getKey(stack.getItem());
            if (owned(id) || PrimordialTooltip.hasAugmentation(id) || HaloEndTooltipRenderer.shouldRender(stack)) return true;
        }
        if (fromProject(screen)) return true;
        if (!(screen instanceof ModularUIGuiContainer modular)) return false;
        var holder = modular.modularUI.holder;
        if (holder instanceof MetaMachine machine && owned(machine.getDefinition().getId())) return true;
        return fromProject(holder) || modular.modularUI.mainGroup.widgets.stream().anyMatch(ShanhaiTooltips::fromProject);
    }

    private static boolean fromProject(Object source) {
        if (source == null) return false;
        String name = source.getClass().getName();
        return name.startsWith(MOD_PACKAGE) || name.startsWith(GUIDE_PACKAGE);
    }

    public static boolean owned(ResourceLocation id) {
        return id != null && id.getNamespace().equals("gt_shanhai");
    }

    private static TooltipTheme theme(ItemStack stack, Screen screen, int width, int height) {
        ResourceLocation id = stack.isEmpty() ? null : ForgeRegistries.ITEMS.getKey(stack.getItem());
        boolean omega = PrimordialIdentity.ENGINE.equals(id) || stack.isEmpty() && OmegaFrame.owns(screen);
        var type = omega || StarLifterTooltip.hasDossier(stack) || HaloEndTooltipRenderer.shouldRender(stack) ? TooltipTypes.ARCHIVE
                : stack.isEmpty() ? TooltipTypes.ACTION : TooltipTypes.ITEM;
        var brand = id == null ? null : BrandRegistry.forMachine(id);
        int accent = omega ? 0xffb899d4 : brand == null ? TooltipSurface.NEUTRAL_ACCENT : 0xff000000 | brand.getHighlight();
        return material(type, accent, width, height);
    }

    public static TooltipTheme material(TooltipTypes.Type type, int accent, int width, int height) {
        Density density = TooltipTypes.density(List.of(type), ShanhaiUiClientConfig.tooltipDensity(), width, height);
        return TooltipTheme.material(density, accent, UiPreferences.configured().highContrast());
    }

    public static List<Rect> exclusions(Screen screen, int width, int height) {
        var emi = RecipeViewerKnowledgeContext.emiExclusions();
        if (!(screen instanceof AbstractContainerScreen<?> container)) return emi;
        int edge = container.getGuiLeft() + container.getXSize();
        if (edge >= width) return emi;
        if (ModList.get().isLoaded("jei") && JeiOverlay.visible()) {
            var obstacles = new ArrayList<>(emi);
            obstacles.add(new Rect(edge, 0, width - edge, height));
            return obstacles;
        }
        return emi;
    }

    private static final class JeiOverlay {
        private static boolean visible() {
            var runtime = ShanhaiJEIPlugin.getRuntime();
            return runtime != null && runtime.getIngredientListOverlay().isListDisplayed();
        }
    }

    private record OmegaTitle(ClientTooltipComponent title) implements ClientTooltipComponent {
        private static final int MARK = 9, GAP = 4;
        @Override public int getWidth(Font font) { return title.getWidth(font) + MARK + GAP; }
        @Override public int getHeight() { return Math.max(MARK, title.getHeight()); }

        @Override
        public void renderText(Font font, int x, int y, Matrix4f pose, MultiBufferSource.BufferSource buffers) {
            title.renderText(font, x + MARK + GAP, y + (getHeight() - title.getHeight()) / 2, pose, buffers);
        }

        @Override
        public void renderImage(Font font, int x, int y, GuiGraphics graphics) {
            BrandClient.draw(graphics, BrandRegistry.IMAGINATION, x, y + (getHeight() - MARK) / 2f, MARK);
            title.renderImage(font, x + MARK + GAP, y, graphics);
        }
    }
}
