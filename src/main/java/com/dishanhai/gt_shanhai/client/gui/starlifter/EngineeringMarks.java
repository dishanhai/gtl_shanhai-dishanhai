package com.dishanhai.gt_shanhai.client.gui.starlifter;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import net.minecraft.client.gui.GuiGraphics;
import org.w3c.dom.Element;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import java.util.ArrayList;
import java.util.function.BiConsumer;

/** Draws the source SVG polylines in GUI space. Each path has a cached cumulative length. */
public enum EngineeringMarks {
    GROUP("uug"), HEAVY_INDUSTRIES("uuhi"), STAR_LIFTER("star_lifter_schematic"),
    IMAGINARY_TECHNOLOGY("imaginary_technology"), PRIMORDIAL_INSTITUTE("primordial_institute"),
    OMEGA("omega_project"), OMEGA_HEAT("omega_heat"), OMEGA_ASSEMBLY("omega_assembly"),
    OMEGA_ALLOY("omega_alloy"), OMEGA_HAMMER("omega_hammer"), OMEGA_MACERATION("omega_maceration"),
    OMEGA_ARCHIVE("omega_archive"), OMEGA_BLUEPRINT("omega_blueprint"), OMEGA_THEORY("omega_theory"),
    OMEGA_TRANSFER("omega_transfer");

    public static final int SPACE = 0xff080e17, TITANIUM = 0xff202b38, SILVER = 0xffdce6ef,
            BLUE = 0xff5ad7f5, GOLD = 0xfff1be75, ALERT = 0xfff15b65;

    private record Path(float[] axes, float[] lengths, int color) {}
    private final Path[] paths;
    private final float length;

    EngineeringMarks(String name) {
        paths = read(name);
        float total = 0;
        for (var path : paths) total += path.lengths[path.lengths.length - 1];
        length = total;
    }

    /** Supplies independent snapshots of the original design coordinates for mesh construction. */
    public void copyPaths(BiConsumer<float[], Integer> consumer) {
        for (var path : paths) consumer.accept(path.axes.clone(), path.color);
    }

    public void draw(GuiGraphics graphics, float x, float y, float size, float reveal, float opacity) {
        if (reveal <= 0 || opacity <= 0) return;
        var art = StellarEngineeringArt.sharedMark();
        art.bind(graphics);
        draw(art, x, y, size, reveal, opacity, 0);
    }

    public void trace(GuiGraphics graphics, float x, float y, float size, float from, float to, float opacity) {
        if (to <= from || opacity <= 0) return;
        var art = StellarEngineeringArt.sharedMark();
        art.bind(graphics);
        drawRange(art, x, y, size, from, to, opacity, SILVER);
    }

    void draw(StellarEngineeringArt art, float x, float y, float size, float reveal, float opacity, int ink) {
        if (reveal <= 0 || opacity <= 0) return;
        drawRange(art, x, y, size, 0, reveal, opacity, ink);
    }

    private void drawRange(StellarEngineeringArt art, float x, float y, float size, float from, float to,
                           float opacity, int ink) {
        float scale = size / 1000;
        float start = Math.clamp(from, 0, 1) * length;
        float end = Math.clamp(to, 0, 1) * length;
        int alpha = Math.round(Math.clamp(opacity, 0, 1) * 255) << 24;
        for (var path : paths) {
            for (int i = 1; i < path.lengths.length && end > path.lengths[i - 1]; i++) {
                if (start >= path.lengths[i]) continue;
                int p = 2 * (i - 1);
                float span = path.lengths[i] - path.lengths[i - 1];
                if (span <= 0) continue;
                float lead = Math.max(0, (start - path.lengths[i - 1]) / span);
                float tail = Math.min(1, (end - path.lengths[i - 1]) / span);
                float dx = path.axes[p + 2] - path.axes[p];
                float dy = path.axes[p + 3] - path.axes[p + 1];
                art.line(x + (path.axes[p] + dx * lead) * scale, y + (path.axes[p + 1] + dy * lead) * scale,
                        x + (path.axes[p] + dx * tail) * scale, y + (path.axes[p + 1] + dy * tail) * scale,
                        alpha | (ink == 0 ? path.color : ink & 0xffffff), Math.max(.55f, size * .009f));
            }
            float pathLength = path.lengths[path.lengths.length - 1];
            start -= pathLength;
            end -= pathLength;
            if (end <= 0) break;
        }
    }

    private static Path[] read(String name) {
        String resource = "/assets/gt_shanhai/engineering/" + name + ".svg";
        try (var input = EngineeringMarks.class.getResourceAsStream(resource)) {
            var factory = DocumentBuilderFactory.newInstance();
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            var svg = factory.newDocumentBuilder().parse(input).getDocumentElement();
            var elements = svg.getElementsByTagName("polyline");
            var result = new ArrayList<Path>(elements.getLength());
            for (int i = 0; i < elements.getLength(); i++) {
                var element = (Element) elements.item(i);
                var values = element.getAttribute("points").strip().split("[,\\s]+");
                var axes = new float[values.length];
                var lengths = new float[values.length / 2];
                for (int p = 0; p < axes.length; p++) axes[p] = Float.parseFloat(values[p]);
                for (int p = 1; p < lengths.length; p++) {
                    lengths[p] = lengths[p - 1] + (float) Math.hypot(axes[p * 2] - axes[p * 2 - 2],
                            axes[p * 2 + 1] - axes[p * 2 - 1]);
                }
                String ink = element.hasAttribute("stroke") ? element.getAttribute("stroke") : svg.getAttribute("stroke");
                result.add(new Path(axes, lengths, Integer.parseInt(ink.substring(1), 16)));
            }
            return result.toArray(Path[]::new);
        } catch (Exception failure) {
            GTDishanhaiMod.LOGGER.error("Failed to load engineering vector {}", resource, failure);
            return new Path[0];
        }
    }
}
