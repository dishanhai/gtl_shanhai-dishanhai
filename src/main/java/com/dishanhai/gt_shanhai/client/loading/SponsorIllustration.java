package com.dishanhai.gt_shanhai.client.loading;

import com.dishanhai.gt_shanhai.client.gui.starlifter.StellarEngineeringArt;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;

import java.math.BigDecimal;

import static com.dishanhai.gt_shanhai.client.loading.BrandLoading.ink;

/** Hand-drawn spot motifs in local pen coordinates. Paths are fixed so the ink never jitters. */
enum SponsorIllustration {
    TEA(0xff9760, 0xffdfa5, 0,
            // A leaning straw, rolled rim and pearls.
            fill(0,0, -11,-7, -7,-9, 7,-10, 11,-8, 8,9, 5,11, -6,11, -9,-3),
            fill(4,-10, 0,-6, 2,-14, 8,-16, 10,-13, 6,-10, 5,-6),
            paint(0,4, -6,-2, -1,-1, 7,-3, 6,8, 2,10, -5,10),
            pen(-10,-6, -7,-8, 5,-9, 9,-8, 10,-6, 6,-5, -8,-4, -10,-6),
            pen(-8,-4, -5,10, -2,11, 5,10, 7,8, 8,-5),
            pen(1,-7, 3,-13, 8,-15, 9,-13, 5,-11, 4,-8),
            pen(-6,-1, -1,0, 4,-2, 7,-2), wash(-5,1, 1,2, 6,0),
            hatch(-5,2, -3,8), hatch(-3,3, -1,7), accent(-8,12, -3,13, 6,12, 9,10),
            dab(-2,5, 2,4, 4,7, 0,8), accent(-12,-10, -14,-12), accent(-12,-6, -15,-7)),
    PLANE(0x41dfcd, 0xc3fff2, 1,
            // Folded paper with a broken flight line.
            fill(-1,0, -16,-3, 0,-8, 15,-14, 7,13, -1,7, -7,11, -8,2),
            paint(3,2, -3,3, 12,-10, 6,11),
            pen(-14,-3, -3,-6, 13,-12, 10,-3, 6,11, -3,4, -7,1, -14,-3),
            pen(-7,1, 0,-4, 11,-11), pen(-4,3, 11,-10),
            pen(-6,2, -6,10, -1,6), hatch(-4,4, -5,8),
            wash(0,3, 6,8, 9,-3), hatch(3,3, 7,-2), hatch(5,4, 7,1),
            accent(-11,2, -13,4), accent(-10,6, -13,9), accent(-9,10, -10,12)),
    PLANET(0xac8aff, 0xf4dfff, 2,
            fill(0,0, -11,3, -11,-4, -8,-9, -2,-12, 6,-11, 11,-6, 12,0, 9,7, 4,11, -4,11, -9,8),
            paint(0,3, -9,1, -3,0, 8,-7, 10,1, 8,7, 3,10, -7,8),
            fill(0,1, -16,6, -9,3, 8,-5, 16,-8, 14,-3, 0,5, -13,9, -16,8),
            pen(-10,2, -10,-3, -8,-7, -4,-10, 1,-11, 6,-9, 9,-6, 10,-4),
            pen(10,0, 9,5, 6,8, 1,10, -4,9, -7,7),
            pen(-10,0, -14,4, -15,7, -13,8, -7,7, 2,3, 11,-2, 15,-6, 14,-8, 9,-8),
            pen(-12,5, -7,4, 2,0, 11,-5), wash(-6,-5, -2,-8, 3,-8),
            wash(-5,1, 2,-2, 7,-6), hatch(0,7, 7,3), hatch(4,7, 8,5),
            hatch(-7,-2, -4,-4), accent(-12,-11, -10,-9), accent(11,8, 13,9)),
    SUN(0xffaf38, 0xffefad, 3,
            // Solar disc with alternating cut-paper rays and an off-centre star.
            fill(0,0, -10,3, -17,1, -10,-2, -15,-12, -5,-9, -2,-17, 2,-10, 12,-15, 10,-4,
                    17,-1, 10,2, 15,12, 6,9, 2,17, -2,10, -12,15, -10,5),
            paint(0,0, -9,-2, -7,-7, 1,-10, 8,-6, 10,1, 5,8, 0,10, -8,6),
            fill(0,0, -1,-7, 2,-3, 7,-1, 3,2, 1,7, -2,3, -7,1, -3,-2),
            pen(-9,1, -8,-4, -5,-7, 0,-9, 5,-8, 8,-5, 9,0, 8,4, 5,7, 0,9, -5,8, -8,5, -9,1),
            pen(-1,-6, 1,-2, 6,-1, 2,1, 1,6, -1,2, -6,1, -2,-1, -1,-6),
            wash(3,-6, 6,-4, 7,-2), wash(-7,3, -5,5, -2,6),
            pen(-3,-10, -2,-15, 0,-11), pen(6,-10, 10,-13, 9,-8),
            pen(11,-3, 15,-1, 11,0), pen(10,5, 13,10, 8,8),
            pen(4,10, 2,15, 0,11), pen(-6,10, -10,13, -9,8),
            pen(-11,3, -15,1, -11,-1), pen(-10,-5, -13,-10, -8,-8),
            accent(4,-12, 5,-14), accent(12,3, 14,4), accent(-5,12, -4,11), accent(-12,-4, -14,-5)),
    QUILL(0xff76a7, 0xffd3e5, 4,
            fill(-1,0, -8,8, -8,-1, -6,-6, -1,-11, 6,-14, 14,-14, 11,-5, 8,0, 4,4, 0,6),
            paint(0,1, -6,6, 12,-12, 9,-4, 5,2, 1,5),
            accent(-11,14, -7,7),
            pen(-10,13, -5,5, 2,-3, 9,-9),
            pen(-6,6, -7,0, -5,-5, -1,-9, 5,-12, 12,-13, 10,-6, 7,-2, 4,-1),
            pen(7,-1, 4,3, 0,5, -5,6), hatch(-4,0, -3,-5), hatch(-1,-4, 1,-8),
            wash(-3,3, 2,1, 5,-2), wash(1,-2, 6,-5, 9,-10),
            accent(-5,11, 3,10, 8,11, 11,10), accent(0,13, 6,12)),
    STAR(0x83baff, 0xd3eeff, 0,
            fill(0,0, -1,-16, 4,-5, 16,-1, 5,4, 1,16, -4,5, -16,1, -5,-4),
            paint(0,0, -1,-12, 1,-1, 12,-1, 3,3, 1,12, -2,3, -10,1),
            pen(-1,-14, 3,-4, 13,-1, 4,3, 1,13, -3,4, -13,1, -4,-3, -1,-14),
            wash(-1,-6, 0,6), wash(-5,0, 6,-1), accent(-9,-7, -11,-10), accent(7,7, 10,9));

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

    private enum Tool { PAPER, PAINT, INK, WASH, ACCENT, DOT }
    private record Stroke(Tool tool, float width, int[] points) {}
    private static Stroke fill(int... p) { return new Stroke(Tool.PAPER, 0, p); }
    private static Stroke paint(int... p) { return new Stroke(Tool.PAINT, 0, p); }
    private static Stroke pen(int... p) { return new Stroke(Tool.INK, 1.3f, p); }
    private static Stroke wash(int... p) { return new Stroke(Tool.WASH, 1.8f, p); }
    private static Stroke hatch(int... p) { return new Stroke(Tool.INK, .84f, p); }
    private static Stroke accent(int... p) { return new Stroke(Tool.ACCENT, 1, p); }
    private static Stroke dab(int... p) { return new Stroke(Tool.DOT, 0, p); }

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
        int dark = ink(0x1d182b, alpha);
        for (Stroke stroke : strokes) {
            int[] p = stroke.points();
            if (stroke.tool() == Tool.PAPER || stroke.tool() == Tool.PAINT) {
                int color = ink(stroke.tool() == Tool.PAPER ? paper : pigment, alpha);
                // Each swatch starts with its hub. Wind triangles clockwise in GUI space.
                for (int i = 2; i < p.length; i += 2) {
                    int j = i + 2 == p.length ? 2 : i + 2;
                    vertex(buffer, pose, x+p[0], y+p[1], color);
                    vertex(buffer, pose, x+p[j], y+p[j+1], color);
                    vertex(buffer, pose, x+p[i], y+p[i+1], color);
                    vertex(buffer, pose, x+p[0], y+p[1], color);
                }
                continue;
            }
            if (stroke.tool() == Tool.DOT) {
                for (int i = 0; i < p.length; i += 2) art.diamond(x + p[i], y + p[i+1], 1.32f, dark);
                continue;
            }
            int color = switch (stroke.tool()) {
                case WASH -> ink(0xfff6e2, alpha * .78f);
                case ACCENT -> ink(paper, alpha);
                default -> dark;
            };
            for (int i = 2; i < p.length; i += 2) {
                float pressure = i % 4 == 0 ? .84f : 1;
                art.line(x + p[i-2], y + p[i-1], x + p[i], y + p[i+1], color, stroke.width() * pressure);
            }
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
