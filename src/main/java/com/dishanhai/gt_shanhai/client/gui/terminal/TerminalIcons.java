package com.dishanhai.gt_shanhai.client.gui.terminal;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile;
import com.dishanhai.sh_better_ui.client.gui.display.BuiltInSvgIcons;
import com.github.weisj.jsvg.SVGDocument;
import com.github.weisj.jsvg.parser.LoaderContext;
import com.github.weisj.jsvg.parser.SVGLoader;
import com.github.weisj.jsvg.parser.resources.ResourcePolicy;
import com.github.weisj.jsvg.view.ViewBox;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.IOException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class TerminalIcons extends SimplePreparableReloadListener<TerminalIcons.Prepared> {
    static final TerminalIcons INSTANCE = new TerminalIcons();
    private static final String PATH = "textures/gui/ultimate_terminal/";
    private static final int COLUMNS = 8;
    private static final int[] DENSITIES = {24, 32, 48, 64, 80, 96, 128};
    private Map<String, Integer> slots = Map.of();
    private Map<Integer, Atlas> atlases = Map.of();

    private record Atlas(ResourceLocation id, int width, int height, int side) {}
    record Prepared(Map<String, Integer> slots, Map<Integer, BufferedImage> images) {}

    private TerminalIcons() {}

    @SubscribeEvent
    public static void register(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener(INSTANCE);
    }

    @Override protected Prepared prepare(ResourceManager resources, ProfilerFiller profiler) {
        Map<String, SVGDocument> documents = new LinkedHashMap<>();
        resources.listResources(PATH.substring(0, PATH.length() - 1),
                id -> id.getNamespace().equals(GTDishanhaiMod.MOD_ID) && id.getPath().endsWith(".svg"))
                .forEach((id, resource) -> {
            try (var stream = resource.open()) {
                var context = LoaderContext.builder().externalResourcePolicy(ResourcePolicy.DENY_ALL).build();
                var document = new SVGLoader().load(stream, null, context);
                if (document == null) throw new IOException("Invalid SVG");
                documents.put(id.getPath().substring(PATH.length(), id.getPath().length() - 4), document);
            } catch (IOException | RuntimeException | LinkageError error) {
                GTDishanhaiMod.LOGGER.warn("Could not load terminal icon {}", id, error);
            }
        });
        if (documents.isEmpty()) return new Prepared(Map.of(), Map.of());
        Map<String, Integer> indexes = new HashMap<>();
        int index = 0;
        for (String name : documents.keySet()) indexes.put(name, index++);
        Map<Integer, BufferedImage> images = new HashMap<>();
        for (int side : DENSITIES) images.put(side, rasterize(documents, side));
        return new Prepared(Map.copyOf(indexes), images);
    }

    private static BufferedImage rasterize(Map<String, SVGDocument> documents, int side) {
        int pitch = side + 2, rows = (documents.size() + COLUMNS - 1) / COLUMNS;
        var image = new BufferedImage(COLUMNS * pitch, rows * pitch, BufferedImage.TYPE_INT_ARGB);
        var graphics = image.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            graphics.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            int slot = 0;
            for (SVGDocument document : documents.values()) {
                int x = slot % COLUMNS * pitch + 1, y = slot++ / COLUMNS * pitch + 1;
                var pen = (java.awt.Graphics2D) graphics.create(x, y, side, side);
                try {
                    document.render(null, pen, new ViewBox(0, 0, side, side));
                } catch (RuntimeException | LinkageError error) {
                    GTDishanhaiMod.LOGGER.warn("Could not rasterize terminal SVG slot {} at {} px", slot - 1, side, error);
                } finally {
                    pen.dispose();
                }
            }
        } finally {
            graphics.dispose();
        }
        return image;
    }

    @Override protected void apply(Prepared prepared, ResourceManager resources, ProfilerFiller profiler) {
        var textures = Minecraft.getInstance().getTextureManager();
        for (Atlas atlas : atlases.values()) textures.release(atlas.id);
        var uploaded = new HashMap<Integer, Atlas>();
        prepared.images.forEach((side, image) -> {
            int width = image.getWidth(), height = image.getHeight();
            var pixels = new NativeImage(width, height, false);
            int[] argb = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) pixels.setPixelRGBA(x, y, argb[y * width + x] | 0x00ffffff);
            }
            var id = new ResourceLocation(GTDishanhaiMod.MOD_ID, "ultimate_terminal_icons/atlas_" + side);
            var texture = new DynamicTexture(pixels);
            texture.setFilter(true, false);
            textures.register(id, texture);
            uploaded.put(side, new Atlas(id, width, height, side));
        });
        slots = prepared.slots;
        atlases = Map.copyOf(uploaded);
    }

    /** Draw from the reload-owned coverage atlas; callers can fall back while resources load. */
    public static boolean drawIfPresent(GuiGraphics g,String name,int x,int y,int side,int color) {
        if(INSTANCE.atlases.isEmpty() || !INSTANCE.slots.containsKey(name))return false;
        INSTANCE.draw(g,name,x,y,side,color);return true;
    }

    void draw(GuiGraphics g, String name, int x, int y, int side, int color) {
        Integer slot = slots.get(name);
        if (slot == null) return;
        int density = BuiltInSvgIcons.textureSide(side * Minecraft.getInstance().getWindow().getGuiScale());
        Atlas atlas = null;
        for (int candidate : DENSITIES) {
            atlas = atlases.get(candidate);
            if (candidate >= density) break;
        }
        if (atlas == null) return;
        int pitch = atlas.side + 2;
        g.setColor((color >> 16 & 255) / 255f, (color >> 8 & 255) / 255f, (color & 255) / 255f, 1);
        try (var stage = StarLifterProfile.begin("UltimateTerminal.Svg", false)) {
            g.blit(atlas.id, x, y, side, side, slot % COLUMNS * pitch + 1, slot / COLUMNS * pitch + 1,
                    atlas.side, atlas.side, atlas.width, atlas.height);
        } finally {
            g.setColor(1, 1, 1, 1);
        }
    }
}
