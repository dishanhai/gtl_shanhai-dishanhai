package com.dishanhai.gt_shanhai.client.gui.starlifter;

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumOrbit;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import static com.dishanhai.gt_shanhai.client.gui.starlifter.StarLifterDossier.*;

/** A cutaway of the first shell. The diagram has no world, camera or running-machine state. */
final class MillenniumTooltipArt {
    static final int TITLE_X = 80;
    static final int JADE = 0xA5E8D2, PEARL = 0xEEF3EB, COPPER = 0xFFC889, CAUTION = 0xFFB487;
    private static final float X = 40, Y = 27, RADIUS = 21;
    private final StarLifterDossierArt art;
    private final float[] polygon = new float[12];
    private final Vector3f point = new Vector3f();

    MillenniumTooltipArt(StarLifterDossierArt art) { this.art = art; }

    void glass(float w, float h, float alpha, boolean frame, boolean contrast) {
        if (!contrast) {
            art.rect(2, 2, w - 2, 54, 0x759286, .15f * alpha);
            if (frame && w >= 195) {
                // Etched panel outlines echo the shell without adding another label or control.
                for (int column = 0; column < 4; column++) {
                    float cx = w - 8 - 10.5f * column;
                    int tint = column < 2 ? 0x6D897E : 0x445D56;
                    for (int row = 0; row < 3; row++) {
                        float cy = 9 + 12 * row + 6 * (column & 1);
                        art.line(cx - 3.5f, cy - 6, cx + 3.5f, cy - 6, .65f, tint, .40f * alpha);
                        art.line(cx + 3.5f, cy - 6, cx + 7, cy, .65f, tint, .40f * alpha);
                        art.line(cx + 7, cy, cx + 3.5f, cy + 6, .65f, tint, .40f * alpha);
                    }
                }
            }
        }
        if (!frame) return;
        art.rect(2, 1, w - 2, 1.7f, PEARL, .6f * alpha);
        art.rect(1, 2, 1.7f, h - 2, PEARL, .32f * alpha);
        art.rect(w - 1.7f, 2, w - 1, h - 2, PEARL, .22f * alpha);
        art.rect(2, h - 1.7f, w - 2, h - 1, PEARL, .28f * alpha);
        art.rect(2, 53, w - 2, 54, PEARL, .15f * alpha);
        art.rect(2, 53, Math.min(w - 2, TITLE_X - 4), 54, COPPER, .88f * alpha);
        for (int i = 0; i < 4; i++) {
            float end = w - 9 - 4 * i;
            art.line(end - 2, 53, end, 49, 1, PEARL, alpha * (.62f - .12f * i));
        }
    }

    void preview(StarLifterTooltipProfile profile, double time, int quality, float alpha, int mode) {
        double ticks = quality >= 2 ? time * 20 : 0;
        if (profile.motion == StarLifterTooltipProfile.Motion.ROUTE
                || profile.motion == StarLifterTooltipProfile.Motion.SIGNAL) {
            ports(profile, ticks, alpha);
            return;
        }
        var outer = MillenniumGeometry.LAYERS.getFirst();
        var view = new Quaternionf().rotationZ(-.27f).rotateX(.82f).rotateY((float) (ticks * .004));
        boolean rings = profile.controller();
        if (rings) belts(false, ticks, alpha);
        shell(outer, view, false, alpha);
        art.dot(X, Y, 46, 0xFFAC4F, .96f * alpha);
        // Solid photosphere with a bright centre, also readable without the animated layer.
        for (int dy = -7; dy <= 7; dy++) {
            float dx = (float) Math.sqrt(56.25 - dy * dy);
            art.rect(X - dx, Y + dy - .5f, X + dx, Y + dy + .5f, 0xF8AD5F, alpha);
        }
        art.dot(X - 1, Y - 1, 19, 0xFFFBE6, alpha);
        if (mode == ENGINEERING || profile.motion == StarLifterTooltipProfile.Motion.FIELD) {
            var cage = MillenniumGeometry.cageOrientation(ticks + 64);
            float scale = 13 / MillenniumGeometry.CAGE_RADIUS;
            for (var strut : MillenniumGeometry.CAGE) {
                cage.transform(strut.from(), point).mul(scale);
                float x = point.x, y = point.y, depth = point.z;
                cage.transform(strut.to(), point).mul(scale);
                if (depth + point.z > 0) art.line(X + x, Y - y, X + point.x, Y - point.y,
                        .65f, PEARL, .78f * alpha);
            }
        }
        shell(outer, view, true, alpha);
        if (rings) belts(true, ticks, alpha);
    }

    private void shell(MillenniumGeometry.Layer layer, Quaternionf view, boolean front, float alpha) {
        float scale = RADIUS / layer.radius();
        for (var panel : layer.panels()) {
            view.transform(panel.normal(), point);
            if ((point.z > 0) != front) continue;
            float light = Math.clamp(-.54f * point.x + .34f * point.y + .78f * point.z, 0f, 1f);
            int shade = panel.hub() ? 0xB66B45 : front ? PEARL : 0x94B8AF;
            float intensity = panel.hub() ? .95f : front ? .42f + .58f * light : .40f + .33f * -point.z;
            int count = 0;
            for (var corner : panel.corners()) {
                view.transform(corner, point);
                polygon[count++] = X + point.x * scale;
                polygon[count++] = Y - point.y * scale;
            }
            art.face(polygon, count / 2, shade, intensity * alpha);
        }
    }

    private void belts(boolean front, double ticks, float alpha) {
        for (int ring = 0; ring < 2; ring++) {
            float radius = RADIUS * MillenniumOrbit.radius(ring) / MillenniumGeometry.LAYERS.getFirst().radius();
            double tilt = (ring == 0 ? 1 : -1) * (.49 + .08 * Math.sin(.004 * ticks));
            float c = (float) Math.cos(tilt), s = (float) Math.sin(tilt);
            int metal = ring == 0 ? COPPER : JADE;
            float lastX = X + radius * c, lastY = Y + radius * s;
            for (int i = 1; i <= 24; i++) {
                double a = (front ? 1 : -1) * Math.PI * i / 24;
                float u = radius * (float) Math.cos(a), v = radius * .22f * (float) Math.sin(a);
                float x = X + u * c - v * s, y = Y + u * s + v * c;
                art.line(lastX, lastY, x, y, front ? 1.25f : .75f, metal, alpha * (front ? .93f : .55f));
                lastX = x;
                lastY = y;
            }
        }
    }

    private void ports(StarLifterTooltipProfile profile, double ticks, float alpha) {
        int icon = switch (profile) {
            case RESEARCH_HATCH, TRANSMITTER -> ROUTE;
            case DOCK -> BUILD;
            default -> EXTRACT;
        };
        int accent = profile.accent;
        art.sprite(icon, X - 9, Y - 9, 18, 18, accent, alpha);
        for (int i = 0; i < 8; i++) {
            double a = i * Math.TAU / 8;
            float x = X + 17 * Math.round(Math.cos(a)), y = Y + 17 * Math.round(Math.sin(a));
            float light = (float) (.7 + .28 * Math.cos(ticks * .075 - a));
            art.line(X, Y, x, y, .6f, accent, alpha * light * .4f);
            art.rect(x - 4, y - 4, x + 4, y + 4, accent, alpha * light);
            art.rect(x - 3, y - 3, x + 3, y + 3, 0x142220, alpha);
        }
    }
}
