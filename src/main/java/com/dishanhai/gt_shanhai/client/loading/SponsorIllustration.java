package com.dishanhai.gt_shanhai.client.loading;

import com.dishanhai.gt_shanhai.client.gui.starlifter.StellarEngineeringArt;
import com.dishanhai.gt_shanhai.client.gui.starlifter.StellarAtlasUpload;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.math.BigDecimal;

import static com.dishanhai.gt_shanhai.client.loading.BrandLoading.ink;

/** Spot illustrations in local pen coordinates. Three impressions share the same paper silhouette. */
enum SponsorIllustration {
    TEA(0xff9760, 0xffdfa5, 0,
            // A leaning straw, rolled rim and pearls.
            fill(-11,-7, -7,-9, 7,-10, 11,-8, 8,9, 5,11, -6,11, -9,-3),
            fill(0,-6, 2,-14, 8,-16, 10,-13, 6,-10, 5,-6),
            paint(-6,-2, -1,-1, 7,-3, 6,8, 2,10, -5,10),
            paint(2,-11, 3,-13, 8,-15, 9,-14, 4,-12),
            shade(4,-2, 7,-3, 6,8, 2,10, 3,6),
            arc(-10,-6, -7,-8, 5,-9, 10,-8, 10,-6, 6,-5, -8,-4, -10,-6),
            arc(-8,-4, -5,10, -2,11, 5,10, 7,8, 8,-5),
            pen(1,-7, 3,-13, 8,-15, 9,-13, 5,-11, 4,-8),
            arc(-7,-1, -2,0, 4,-2, 7,-2), wash(-4,1, 0,2, 5,0),
            hatch(-7,-6, -1,-7), hatch(-5,3, -4,7), hatch(5,1, 5,4),
            dots(-3,2, -1,3, 1,1, 3,2), accent(-8,12, -3,13, 6,12, 9,10),
            dab(-2,5, 2,4, 4,7, 0,8), accent(-12,-10, -14,-12), accent(-12,-6, -15,-7),
            glint(12,3)),
    PLANE(0x41dfcd, 0xc3fff2, 1,
            // Folded paper with a broken flight line.
            fill(-16,-3, 0,-8, 15,-14, 7,13, -1,7, -7,11, -8,2),
            paint(-3,3, 12,-10, 6,11),
            paint(-7,1, 11,-10, -3,3, -6,9),
            shade(-6,2, 9,-8, -3,4, -5,8),
            shade(2,7, 9,-4, 6,11),
            pen(-14,-3, -3,-6, 13,-12, 10,-3, 6,11, -3,4, -7,1, -14,-3),
            pen(-7,1, 0,-4, 11,-11), pen(-4,3, 11,-10),
            pen(-6,2, -6,10, -1,6), hatch(-4,4, -5,8),
            wash(-9,-3, -5,-4, 1,-6), wash(0,3, 5,7),
            hatch(1,3, 7,-4), hatch(3,4, 7,-1), hatch(5,4, 7,2),
            hatch(-9,-1, -5,-2), dots(-7,-5, -5,-5, -4,-4, -3,-5),
            accent(-10,2, -12,3), accent(-11,6, -15,9), accent(-9,10, -10,12),
            glint(-9,-10)),
    PLANET(0xac8aff, 0xf4dfff, 2,
            round(-11,3, -11,-4, -8,-9, -2,-12, 6,-11, 11,-6, 12,0, 9,7, 4,11, -4,11, -9,8),
            paint(-9,1, -3,0, 8,-7, 10,1, 8,7, 3,10, -7,8),
            shade(-5,9, 3,5, 10,-2, 10,3, 7,8, 1,10),
            round(-17,6, -9,3, 8,-5, 17,-9, 15,-3, 0,5, -13,10, -17,8),
            arc(-10,2, -10,-3, -8,-7, -4,-10, 1,-11, 6,-9, 9,-6, 10,-4),
            arc(10,0, 9,5, 6,8, 1,10, -4,9, -7,7),
            arc(-10,0, -14,4, -15,7, -13,8, -7,7, 2,3, 11,-2, 15,-6, 14,-8, 9,-8),
            arc(-12,5, -7,4, 2,0, 11,-5), wash(-6,-5, -2,-8, 3,-8),
            wash(-5,1, 2,-2, 7,-6), hatch(-2,7, 7,3), hatch(2,7, 8,4), hatch(5,7, 8,5),
            dots(1,-6, 3,-7, 5,-6, 2,-5), hatch(-8,-2, -4,-5), hatch(-7,0, -1,-4),
            glint(-12,-10), accent(11,8, 13,9)),
    SUN(0xffaf38, 0xffefad, 3,
            // Solar disc with alternating cut-paper rays and an off-centre star.
            fill(-10,3, -17,1, -10,-2, -15,-12, -5,-9, -2,-17, 2,-10, 12,-15, 10,-4,
                    17,-1, 10,2, 15,12, 6,9, 2,17, -2,10, -12,15, -10,5),
            paint(-9,-2, -7,-7, 1,-10, 8,-6, 10,1, 5,8, 0,10, -8,6),
            shade(-8,5, 2,4, 7,-5, 9,-3, 9,3, 4,8, -1,10),
            paint(-12,-9, -8,-7, -9,-5), paint(8,-9, 10,-12, 9,-8),
            paint(-9,11, -9,8, -6,9), paint(8,7, 10,5, 13,10),
            fill(-1,-7, 2,-3, 7,-1, 3,2, 1,7, -2,3, -7,1, -3,-2),
            arc(-9,1, -8,-4, -5,-7, 0,-9, 5,-8, 8,-5, 9,0, 8,4, 5,7, 0,9, -5,8, -8,5, -9,1),
            pen(-1,-6, 1,-2, 6,-1, 2,1, 1,6, -1,2, -6,1, -2,-1, -1,-6),
            wash(3,-6, 6,-4, 7,-2), wash(-7,3, -5,5, -2,6),
            hatch(3,5, 6,2), hatch(4,6, 7,3), dots(-6,-3, -5,-5, -4,-3, -3,-6),
            pen(-3,-10, -2,-15, 0,-11), pen(6,-10, 10,-13, 9,-8),
            pen(11,-3, 15,-1, 11,0), pen(10,5, 13,10, 8,8),
            pen(4,10, 2,15, 0,11), pen(-6,10, -10,13, -9,8),
            pen(-11,3, -15,1, -11,-1), pen(-10,-5, -13,-10, -8,-8),
            accent(4,-12, 5,-14), accent(12,3, 14,4), accent(-5,12, -4,11), accent(-12,-4, -14,-5)),
    QUILL(0xff76a7, 0xffd3e5, 4,
            fill(-8,8, -8,-1, -6,-6, -1,-11, 6,-14, 14,-14, 11,-5, 8,0, 4,4, 0,6),
            paint(-6,6, 12,-12, 9,-4, 5,2, 1,5),
            paint(-6,3, -5,-4, -2,-6, -4,1),
            shade(-5,6, 0,4, 9,-6, 8,-1, 3,4),
            accent(-11,14, -7,7),
            arc(-10,13, -5,5, 2,-3, 9,-9),
            arc(-6,6, -7,0, -5,-5, -1,-9, 5,-12, 12,-13, 10,-6, 7,-2, 4,-1),
            arc(7,-1, 4,3, 0,5, -5,6), hatch(-4,0, -3,-5), hatch(-1,-4, 1,-8),
            hatch(2,-6, 3,-9), hatch(5,-8, 6,-11),
            wash(-1,1, 3,0), wash(3,-3, 7,-6, 9,-9),
            hatch(-3,5, 3,2), hatch(1,0, 6,-3), dots(-3,-6, -2,-7, -1,-6),
            accent(-5,11, 3,10, 8,11, 11,10), accent(0,13, 6,12), glint(-12,0)),
    STAR(0x83baff, 0xd3eeff, 0,
            fill(-1,-16, 4,-5, 16,-1, 5,4, 1,16, -4,5, -16,1, -5,-4),
            paint(-1,-12, 1,-1, 12,-1, 3,3, 1,12, -2,3, -10,1),
            shade(-11,1, 0,0, -3,4), shade(1,12, 0,0, 4,3),
            pen(-1,-14, 3,-4, 13,-1, 4,3, 1,13, -3,4, -13,1, -4,-3, -1,-14),
            fill(-1,-7, 1,-2, 7,-1, 2,1, 1,7, -1,2, -7,1, -2,-1),
            wash(-1,-4, 1,3), wash(-4,0, 4,-1),
            hatch(-3,2, -5,0), hatch(-5,2, -7,0), hatch(1,6, 3,3),
            glint(-10,-9), glint(10,8), accent(8,-8, 10,-11), accent(-8,8, -10,10));

    private static final int SIDE = 38;
    private static final int IMPRESSIONS = 3;
    private static final ResourceLocation ATLAS = new ResourceLocation("gt_shanhai", "dynamic/sponsor_motifs");
    private static final int COUNT = values().length;
    private static int cachedSide;
    private final int pigment;
    final int paper;
    private final int curve;
    private final Stroke[] strokes;

    SponsorIllustration(int pigment, int paper, int curve, Stroke... strokes) {
        this.pigment = pigment;
        this.paper = paper;
        this.curve = curve;
        this.strokes = strokes;
    }

    static SponsorIllustration of(SponsorCredits.Tier tier) {
        if (tier.label() != null) return STAR;
        return switch (tier.key()) {
            case "tea" -> TEA;
            case "advanced" -> PLANE;
            case "super" -> PLANET;
            case "max" -> SUN;
            case "custom" -> QUILL;
            default -> STAR;
        };
    }

    static int strength(String amount) {
        long fen = new BigDecimal(amount).movePointRight(2).longValueExact();
        return fen >= 10000 ? 4 : fen >= SponsorRoster.MAX_FEN ? 3 : fen >= 3000 ? 2 : fen >= 1500 ? 1 : 0;
    }

    private enum Tool { PAPER, ROUND, PAINT, SHADE, INK, ARC, HATCH, WASH, ACCENT, DOT, STIPPLE, GLINT }
    private record Stroke(Tool tool, float width, int[] points) {}
    private static Stroke fill(int... p) { return new Stroke(Tool.PAPER, 0, p); }
    private static Stroke round(int... p) { return new Stroke(Tool.ROUND, 0, p); }
    private static Stroke paint(int... p) { return new Stroke(Tool.PAINT, 0, p); }
    private static Stroke shade(int... p) { return new Stroke(Tool.SHADE, 0, p); }
    private static Stroke pen(int... p) { return new Stroke(Tool.INK, 1.3f, p); }
    private static Stroke arc(int... p) { return new Stroke(Tool.ARC, 1.35f, p); }
    private static Stroke wash(int... p) { return new Stroke(Tool.WASH, 1.15f, p); }
    private static Stroke hatch(int... p) { return new Stroke(Tool.HATCH, 0, p); }
    private static Stroke accent(int... p) { return new Stroke(Tool.ACCENT, 1, p); }
    private static Stroke dab(int... p) { return new Stroke(Tool.DOT, 0, p); }
    private static Stroke dots(int... p) { return new Stroke(Tool.STIPPLE, 0, p); }
    private static Stroke glint(int x, int y) { return new Stroke(Tool.GLINT, 0, new int[]{x, y}); }

    void draw(GuiGraphics graphics, int x, int y, int right, int level, float alpha, long clock) {
        // The loading pump can reuse a target with depth from a previous frame.
        var buffer = graphics.bufferSource().getBuffer(RenderType.guiOverlay());
        var art = StellarEngineeringArt.vector(graphics, buffer);
        var pose = graphics.pose().last().pose();
        float phase = (clock % SponsorMeteor.PERIOD) * (float) (Math.PI * 2 / SponsorMeteor.PERIOD);
        float length = Math.min(right - x - 6, 73 + 23 * level);
        float start = y - 15;
        // Allow for the tallest bend (5), scattered sparks (4 + 3) and glow.
        float rise = Math.min(start - 13, 19);
        float last = start;
        for (int i = 1; i <= 24; i++) {
            float u = i / 24f;
            float prev = x + (i - 1) * length / 24, next = x + u * length;
            float tip = start - u * rise - bend(u, phase);
            float fade = alpha * (1 - u * .94f);
            float spread = 3 + level * .6f;
            int glow = ink(pigment, (.4f + level * .1f) * fade);
            band(buffer, pose, prev, last, next, tip, -spread, 0, pigment, glow);
            band(buffer, pose, prev, last, next, tip, 0, spread, glow, pigment);
            band(buffer, pose, prev, last, next, tip, -.48f, .48f, ink(paper, fade), ink(paper, fade));
            if (this == SUN || this == PLANET || this == PLANE) {
                float gap = 3 * (1 - u);
                art.line(prev, last - gap - .125f, next, tip - gap, ink(pigment, fade * .8f), .8f);
            }
            last = tip;
        }
        for (int i = 0; i < 3 + 2 * level; i++) {
            float u = (i + .55f) / (3 + 2 * level);
            float glow = .75f + .24f * (float) Math.sin(phase * 2 - i * 2.4);
            float sy = Math.max(3, start - rise * u - bend(u, phase) + (i % 2 == 0 ? -4 : 2));
            float sx = x + length * u;
            int tint = ink(i % 2 == 0 ? paper : pigment, glow * alpha);
            art.diamond(sx, sy, glow * 1.25f, tint);
            if (i % 3 == 0) {
                art.line(sx - 2, sy, sx + 2, sy, tint, .68f);
                art.line(sx, sy - 3, sx, sy + 3, tint, .72f);
            }
        }
        graphics.flush();
        drawMotif(pose, x, y, alpha, clock);
    }

    /** Use the same antialiased atlas on the credits wall without drawing a loading trail. */
    void badge(GuiGraphics graphics, int x, int y) {
        badge(graphics, x, y, 0);
    }

    void badge(GuiGraphics graphics, int x, int y, long clock) {
        graphics.flush();
        var pose = graphics.pose();
        pose.pushPose();
        try {
            pose.translate(x, y, 0);
            pose.scale(.8f, .8f, 1f);
            drawMotif(pose.last().pose(), 0, 0, 1, clock);
        } finally {
            pose.popPose();
            RenderSystem.enableDepthTest();
        }
    }

    static int impression(long clock) {
        // Hold each ink plate for 225 ms. Six complete cycles per loading pass.
        return clock <= 0 ? 0 : 2 - Math.abs(2 - (int) (clock / 225 % 4));
    }

    private void drawMotif(Matrix4f pose, int x, int y, float alpha, long clock) {
        // All wall and loading scales share a single atlas, even during hover animations.
        var window = Minecraft.getInstance().getWindow();
        int side = Math.clamp(Math.round(SIDE * window.getGuiScale()), SIDE, 256);
        if (cachedSide != side) {
            var image = rasterize(side);
            int[] pixels = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
            StellarAtlasUpload.register(Minecraft.getInstance().getTextureManager(), ATLAS, image.getWidth(), image.getHeight(), pixels);
            cachedSide = side;
        }
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, ATLAS);
        int left = x - SIDE / 2, top = y - SIDE / 2;
        float u = ordinal() / (float) COUNT, end = (ordinal() + 1f) / COUNT;
        int row = impression(clock);
        float v = row / (float) IMPRESSIONS, bottom = (row + 1f) / IMPRESSIONS;
        int tint = ink(0xffffff, alpha);
        var b = Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        b.vertex(pose, left, top, 0).uv(u, v).color(tint).endVertex();
        b.vertex(pose, left, top + SIDE, 0).uv(u, bottom).color(tint).endVertex();
        b.vertex(pose, left + SIDE, top + SIDE, 0).uv(end, bottom).color(tint).endVertex();
        b.vertex(pose, left + SIDE, top, 0).uv(end, v).color(tint).endVertex();
        BufferUploader.drawWithShader(b.end());
    }

    static void release() {
        if (cachedSide == 0) return;
        Minecraft.getInstance().getTextureManager().release(ATLAS);
        cachedSide = 0;
    }

    static BufferedImage rasterize(int side) {
        var image = new BufferedImage(side * COUNT, side * IMPRESSIONS, BufferedImage.TYPE_INT_ARGB);
        var g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            g.translate(side * .5, side * .5);
            g.scale(side / (double) SIDE, side / (double) SIDE);
            for (int row = 0; row < IMPRESSIONS; row++) {
                for (var motif : values()) {
                    motif.paint(g, row);
                    g.translate(SIDE, 0);
                }
                g.translate(-COUNT * SIDE, SIDE);
            }
        } finally {
            g.dispose();
        }
        return image;
    }

    private void paint(Graphics2D g, int row) {
        float pull = row == 1 ? .18f : row == 2 ? -.18f : 0;
        var paperColor = new Color(paper);
        var tint = new Color(pigment);
        var dark = new Color(0x1d182b);
        for (Stroke stroke : strokes) {
            var path = new Path2D.Float();
            int[] p = stroke.points();
            var tool = stroke.tool();
            g.setColor(switch (tool) {
                case PAPER, ROUND, ACCENT, GLINT -> paperColor;
                case PAINT -> tint;
                case SHADE -> new Color(0x522d1847, true);
                case STIPPLE -> new Color(0x972d1847, true);
                case WASH -> new Color(0xdbfff6e2, true);
                case INK, ARC, HATCH, DOT -> dark;
            });
            switch (tool) {
                case DOT, STIPPLE -> {
                    for (int i = 0; i < p.length; i += 2) {
                        double r = tool == Tool.DOT ? 1.32 : .45 - i * .025;
                        path.append(new Ellipse2D.Double(p[i] - r, p[i + 1] - r, 2 * r, 1.85 * r), false);
                    }
                }
                case HATCH -> {
                    // A tapered stroke, with the pressure slightly heavier on the downstroke.
                    double dx = p[2] - p[0], dy = p[3] - p[1];
                    double weight = .8 / Math.hypot(dx, dy);
                    double x = p[0] + dx * .4, y = p[1] + dy * .4;
                    path.moveTo(p[0], p[1]);
                    path.quadTo(x - dy * weight, y + dx * weight, p[2], p[3]);
                    path.quadTo(x + dy * weight, y - dx * weight, p[0], p[1]);
                }
                case GLINT -> {
                    float x = p[0], y = p[1], r = 2.9f + 3 * pull;
                    path.moveTo(x, y - r);
                    path.quadTo(x + .4, y - .55, x + r * .8, y);
                    path.quadTo(x + .4, y + .55, x, y + r);
                    path.quadTo(x - .5, y + .55, x - r * .8, y);
                    path.quadTo(x - .5, y - .55, x, y - r);
                }
                case ROUND, ARC, WASH -> {
                    boolean closed = tool == Tool.ROUND;
                    int last = p.length - 2;
                    if (closed) path.moveTo((p[last] + p[0]) * .5, (p[last + 1] + p[1]) * .5);
                    else path.moveTo(p[0], p[1]);
                    for (int i = closed ? 0 : 2; i < (closed ? p.length : last); i += 2) {
                        int j = (i + 2) % p.length;
                        path.quadTo(p[i], p[i + 1], (p[i] + p[j]) * .5, (p[i + 1] + p[j + 1]) * .5);
                    }
                    if (!closed) path.lineTo(p[last], p[last + 1]);
                }
                default -> {
                    path.moveTo(p[0], p[1]);
                    for (int i = 2; i < p.length; i += 2) {
                        // Hand-ruled edges keep their corners but bow slightly in the middle.
                        double x = (p[i - 2] + p[i]) * .5;
                        double y = (p[i - 1] + p[i + 1]) * .5;
                        double bow = (i % 4 == 0 ? .043 : -.032) + (tool == Tool.INK ? pull * .12 : 0);
                        path.quadTo(x + (p[i + 1] - p[i - 1]) * bow, y - (p[i] - p[i - 2]) * bow, p[i], p[i + 1]);
                    }
                }
            }
            // Register each colour separately. Keep the cut paper fixed and only move the ink.
            float offset = switch (tool) {
                case PAINT, SHADE -> .26f + pull;
                case INK, ARC, HATCH, DOT -> -pull * .55f;
                case ACCENT, WASH -> pull * 1.4f;
                default -> 0;
            };
            g.translate(offset, -offset * .7);
            if (stroke.width() == 0) {
                g.fill(path);
            } else {
                g.setStroke(new BasicStroke(stroke.width() + pull * .24f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(path);
            }
            g.translate(-offset, offset * .7);
        }
    }

    private static void band(VertexConsumer b, Matrix4f m, float x, float y, float nx, float ny,
                             float top, float bottom, int a, int c) {
        vertex(b, m, x, y + top, a);
        vertex(b, m, x, y + bottom, c);
        vertex(b, m, nx, ny + bottom, c);
        vertex(b, m, nx, ny + top, a);
    }

    private static void vertex(VertexConsumer b, Matrix4f m, float x, float y, int color) {
        b.vertex(m, x, y, 0).color(color).endVertex();
    }

    private float bend(float u, float phase) {
        float envelope = u * (1 - u) * 4;
        return envelope * switch (curve) {
            case 1 -> 3;
            case 2 -> 3 * (float) Math.sin(6.28 * u + phase);
            case 3 -> 5;
            case 4 -> 3 * (float) Math.cos(12.56 * u - phase);
            default -> 0;
        };
    }
}
