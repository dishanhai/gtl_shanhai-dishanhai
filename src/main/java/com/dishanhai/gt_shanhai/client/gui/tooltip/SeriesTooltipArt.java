// Author: dishanhai
package com.dishanhai.gt_shanhai.client.gui.tooltip;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.logging.LogUtils;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import org.joml.Matrix4f;
import org.w3c.dom.Element;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Resolves a small SVG vocabulary to shared GUI triangles at resource reload. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class SeriesTooltipArt {
    private static final int SEGMENTS = 32;
    private static final float RAD = (float) (Math.PI / 180);
    private static final String ROOT = "tooltip/";
    private static volatile Map<String, Art> library = Map.of();

    private record Motion(float spin, float phase, float depth, float flow, float axis,
                          float pivotX, float pivotY, float slideX, float slideY) {}
    private record Mesh(float[] fill, float[] stroke, int fillColor, int strokeColor) {}
    private record Layer(Motion motion, List<Mesh> meshes) {}
    private record Art(List<Layer> layers) {}

    private SeriesTooltipArt() {}

    @SubscribeEvent
    public static void register(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((net.minecraft.server.packs.resources.ResourceManagerReloadListener) SeriesTooltipArt::reload);
    }

    private static void reload(ResourceManager manager) {
        SeriesTooltipCatalog.reloadEnglish(manager);
        SeriesTooltips.clearLayouts();
        Map<String, Art> prepared = new HashMap<>();
        manager.listResources("tooltip", id -> id.getNamespace().equals(GTDishanhaiMod.MOD_ID)
                && id.getPath().endsWith(".svg")).forEach((id, resource) -> {
            try (var input = resource.open()) {
                String path = id.getPath();
                prepared.put(path.substring(ROOT.length(), path.length() - 4), parse(input));
            } catch (Exception ex) {
                LogUtils.getLogger().warn("Could not prepare tooltip vector {}", id, ex);
            }
        });
        library = Map.copyOf(prepared);
    }

    public static void draw(GuiGraphics graphics, String key, float x, float y, int width, int height,
                            double seconds, float activity, float opacity, boolean depth) {
        draw(graphics, key, null, x, y, width, height, seconds, activity, opacity, 0, depth);
    }

    static void draw(GuiGraphics graphics, String key, String backdrop, float x, float y, int width, int height,
                     double seconds, float activity, float opacity, float backdropOpacity, boolean depth) {
        Art art = library.get(key);
        if (art == null || opacity <= 0) return;
        float scale = Math.min(width / 64f, height / 48f);
        float centerX = x + width / 2f, centerY = y + height / 2f;
        try (var profile = StarLifterProfile.begin("Tooltip.Vector", true)) {
            var layerType = RenderType.gui();
            var buffer = graphics.bufferSource().getBuffer(layerType);
            var matrix = graphics.pose().last().pose();
            int vertices = 0;
            if (backdropOpacity > 0 && backdrop != null) {
                Art background = library.get(backdrop);
                if (background != null) vertices += emit(background, buffer, matrix, centerX, centerY, scale,
                        seconds, .6f, backdropOpacity, false);
            }
            vertices += emit(art, buffer, matrix, centerX, centerY, scale, seconds, activity, opacity, depth);
            graphics.bufferSource().endBatch(layerType);
            StarLifterProfile.draw(profile, 1, vertices, 0);
        }
    }

    private static int emit(Art art, VertexConsumer buffer, Matrix4f matrix, float x, float y, float scale,
                            double seconds, float activity, float opacity, boolean depth) {
        int vertices = 0;
        for (Layer layer : art.layers()) {
            Motion motion = layer.motion();
            double angle = (motion.phase() + seconds * motion.spin() * activity) * RAD;
            float cos = (float) Math.cos(angle) * scale, sin = (float) Math.sin(angle) * scale;
            float tilt = depth ? motion.depth() * (1.2f + (float) Math.sin(angle * 2 + seconds)) : 0;
            float pitch = (float) Math.cos(tilt), perspective = (float) Math.sin(tilt) / 130;
            float slide = seconds == 0 ? 0 : .5f - .5f * (float) Math.cos(seconds * activity * .75 + motion.phase() * RAD);
            float pivotX = motion.pivotX(), pivotY = motion.pivotY();
            float centerX = x + (pivotX - 32 + slide * motion.slideX()) * scale;
            float centerY = y + (pivotY - 24 + slide * motion.slideY()) * scale;
            int index = 0;
            for (Mesh mesh : layer.meshes()) {
                float pulse = motion.flow() == 0 || seconds == 0 ? 1
                        : .55f + .45f * (float) Math.cos(seconds * motion.flow() * activity - index * .45);
                float visibility = opacity * pulse;
                vertices += emit(buffer, matrix, mesh.fill(), mesh.fillColor(), centerX, centerY, cos, sin, pitch, perspective, motion, visibility);
                vertices += emit(buffer, matrix, mesh.stroke(), mesh.strokeColor(), centerX, centerY, cos, sin, pitch, perspective, motion, visibility);
                index++;
            }
        }
        return vertices;
    }

    private static int emit(VertexConsumer buffer, Matrix4f matrix, float[] coordinates, int color,
                            float x, float y, float cos, float sin, float pitch, float perspective, Motion motion, float opacity) {
        if (color == 0) return 0;
        int alpha = Math.round(255 * opacity);
        int r = color >> 16 & 255, g = color >> 8 & 255, b = color & 255;
        for (int i = 0; i < coordinates.length; i += 2) {
            float localY = coordinates[i + 1] - motion.pivotY();
            float projection = 1 / (1 + localY * perspective);
            float px = (coordinates[i] - motion.pivotX()) * projection, py = localY * pitch * projection;
            buffer.vertex(matrix, x + px * cos - py * sin / motion.axis(), y + px * sin * motion.axis() + py * cos, 0)
                    .color(r, g, b, alpha).endVertex();
        }
        return coordinates.length / 2;
    }

    static Art parse(InputStream input) throws Exception {
        var factory = DocumentBuilderFactory.newInstance();
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        var svg = factory.newDocumentBuilder().parse(input).getDocumentElement();
        if (!"svg".equals(svg.getTagName()) || !"0 0 64 48".equals(svg.getAttribute("viewBox"))) {
            throw new IllegalArgumentException("Expected a 64 by 48 SVG");
        }
        var result = new ArrayList<Layer>();
        collect(svg, motion(svg), result);
        return new Art(List.copyOf(result));
    }

    private static void collect(Element element, Motion motion, ArrayList<Layer> result) {
        var batch = new ArrayList<Mesh>();
        for (var node = element.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (!(node instanceof Element child)) continue;
            if ("g".equals(child.getTagName())) {
                flush(motion, batch, result);
                collect(child, motion(child), result);
                continue;
            }
            Mesh mesh = mesh(child);
            if (mesh != null) batch.add(mesh);
        }
        flush(motion, batch, result);
    }

    private static Motion motion(Element shape) {
        return new Motion(number(shape, "data-spin"), number(shape, "data-phase"), number(shape, "data-depth"),
                number(shape, "data-flow"), shape.hasAttribute("data-axis") ? Math.max(.1f, number(shape, "data-axis")) : 1,
                shape.hasAttribute("data-pivot-x") ? number(shape, "data-pivot-x") : 32,
                shape.hasAttribute("data-pivot-y") ? number(shape, "data-pivot-y") : 24,
                number(shape, "data-slide-x"), number(shape, "data-slide-y"));
    }

    private static void flush(Motion motion, ArrayList<Mesh> batch, ArrayList<Layer> result) {
        if (batch.isEmpty()) return;
        result.add(new Layer(motion, List.copyOf(batch)));
        batch.clear();
    }

    private static Mesh mesh(Element element) {
        String tag = element.getTagName();
        float[] points = switch (tag) {
            case "polyline", "polygon" -> points(element.getAttribute("points"));
            case "circle", "ellipse" -> ellipse(element, tag.equals("circle"));
            case "rect" -> rectangle(element);
            default -> null;
        };
        if (points == null || points.length < 4) return null;
        int fill = ink(element, "fill"), stroke = ink(element, "stroke");
        boolean closed = !tag.equals("polyline");
        float[] faces = fill == 0 || !closed || points.length < 6 ? new float[0] : faces(points);
        float[] edges = stroke == 0 ? new float[0] : edges(points, number(element, "stroke-width"), closed);
        return new Mesh(faces, edges, fill, stroke);
    }

    // RenderType.gui uses quads. A duplicated final point encodes one triangle.
    private static float[] faces(float[] points) {
        var result = new float[(points.length / 2 - 2) * 8];
        for (int i = 2, j = 0; i < points.length - 2; i += 2) {
            result[j++] = points[0];
            result[j++] = points[1];
            result[j++] = points[i];
            result[j++] = points[i + 1];
            result[j++] = points[i + 2];
            result[j++] = points[i + 3];
            result[j++] = points[i + 2];
            result[j++] = points[i + 3];
        }
        return result;
    }

    private static float[] edges(float[] p, float width, boolean closed) {
        int count = p.length - (closed ? 0 : 2);
        var result = new float[count * 4];
        for (int i = 0, j = 0; i < count; i += 2) {
            int k = (i + 2) % p.length;
            float dx = p[k] - p[i], dy = p[k + 1] - p[i + 1];
            float length = (float) Math.hypot(dx, dy);
            float sx = length == 0 ? 0 : -dy * width / (2 * length);
            float sy = length == 0 ? 0 : dx * width / (2 * length);
            result[j++] = p[i] + sx; result[j++] = p[i + 1] + sy;
            result[j++] = p[k] + sx; result[j++] = p[k + 1] + sy;
            result[j++] = p[k] - sx; result[j++] = p[k + 1] - sy;
            result[j++] = p[i] - sx; result[j++] = p[i + 1] - sy;
        }
        return result;
    }

    private static float[] points(String raw) {
        var values = raw.trim().split("[ ,\\s]+");
        if (values.length % 2 != 0 || values.length > 512) throw new IllegalArgumentException("Invalid SVG points");
        var result = new float[values.length];
        for (int i = 0; i < values.length; i++) result[i] = Float.parseFloat(values[i]);
        return result;
    }

    private static float[] rectangle(Element e) {
        float x = number(e, "x"), y = number(e, "y"), w = number(e, "width"), h = number(e, "height");
        return new float[]{ x, y, x + w, y, x + w, y + h, x, y + h };
    }

    private static float[] ellipse(Element e, boolean circle) {
        float x = number(e, "cx"), y = number(e, "cy");
        float rx = number(e, circle ? "r" : "rx"), ry = circle ? rx : number(e, "ry");
        int count = Math.max(8, Math.min(SEGMENTS, (int) (Math.max(rx, ry) * 2)));
        var result = new float[count * 2];
        for (int i = 0; i < count; i++) {
            double a = i * Math.TAU / count;
            result[2 * i] = x + rx * (float) Math.cos(a);
            result[2 * i + 1] = y + ry * (float) Math.sin(a);
        }
        return result;
    }

    private static float number(Element e, String attr) {
        String value = e.getAttribute(attr);
        return value.isEmpty() ? 0 : Float.parseFloat(value);
    }

    private static int ink(Element e, String attr) {
        String value = e.getAttribute(attr);
        return value.startsWith("#") ? 0xff000000 | Integer.parseInt(value.substring(1), 16) : 0;
    }
}
