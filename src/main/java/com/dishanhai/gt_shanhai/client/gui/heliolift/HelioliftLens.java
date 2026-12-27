package com.dishanhai.gt_shanhai.client.gui.heliolift;

import org.joml.Matrix4d;
import org.joml.Vector3f;

/** Camera expressed in stellar radii. World, sky and screen markers share this lens. */
final class HelioliftLens {
    enum View {
        MATCH(.880476, .423931, -.026672, 1, 0, 0, .95f),
        OVERVIEW(.880476, .423931, -.026672, .845, 0, 0, .95f),
        DETAIL(.534, .106, -.031, 2.58, .81, 0, .95f),
        SECTION(.55, .235, -.009, 1.16, 0, .772f, .859f);

        final double yaw, pitch, roll, zoom, target;
        final float cut, exposure;

        View(double yaw, double pitch, double roll, double zoom, double target, float cut, float exposure) {
            this.yaw = yaw;
            this.pitch = pitch;
            this.roll = roll;
            this.zoom = zoom;
            this.target = target;
            this.cut = cut;
            this.exposure = exposure;
        }
    }

    // Optical emission, independent of the machine's output or accumulated production.
    enum Spectrum {
        M(1, .043f, .013f, .1f), K(1, .085f, .025f, .15f), G(1, .179f, .042f, .2f),
        F(1, .415f, .185f, .25f), A(.74f, .839f, 1, .3f), B(.232f, .52f, 1, .5f),
        O(.158f, .232f, 1, 1);

        final float red, green, blue, energy;

        Spectrum(float red, float green, float blue, float energy) {
            this.red = red;
            this.green = green;
            this.blue = blue;
            this.energy = energy;
        }
    }

    private final Matrix4d projection = new Matrix4d(), view = new Matrix4d(), model = new Matrix4d();
    final float[] projectionMatrix = new float[16], viewMatrix = new float[16], modelMatrix = new float[16];
    final Vector3f eye = new Vector3f();
    private double size;

    void update(int width, int height, View lens, Spectrum spectrum, HelioliftCamera camera) {
        size = spectrum == Spectrum.O ? 2.4 : 1;
        double yaw = lens.yaw - (camera.getYaw() + .39f);
        double pitch = Math.clamp(lens.pitch + (camera.getPitch() - .52f), -1.54, 1.54);
        double aspect = width / (double) height;
        double mag = Math.min(1, aspect * .935);
        // Clamp the closest point to the surface enclosing all aerials even after a detail-view orbit.
        double dy = Math.sin(pitch) * lens.target;
        double minimum = Math.sqrt(dy * dy + 2.23 * 2.23 - lens.target * lens.target) - dy;
        double requested = 6.74736 / (lens.zoom * camera.getZoom() * mag);
        double distance = size * Math.max(minimum, requested);
        double flat = distance * Math.cos(pitch);
        double x = Math.sin(yaw) * flat, y = distance * Math.sin(pitch) + lens.target * size, z = Math.cos(yaw) * flat;
        eye.set((float) x, (float) y, (float) z);
        // Continue zooming optically once a closer move would put the eye inside the trusses.
        double fov = Math.toRadians(30.158);
        if (requested < minimum) fov = 2 * Math.atan(Math.tan(fov * .5) * requested / minimum);
        projection.setPerspective(fov, aspect, .02, 260);
        if (lens == View.MATCH) {
            projection.m20(-73. / 1131 * Math.min(1, 1131. / 833 / aspect)).m21(31. / 833);
        }
        projection.get(projectionMatrix);
        view.rotationZ(-lens.roll).rotateX(pitch).rotateY(-yaw).translate(-x, -y, -z).get(viewMatrix);
        model.scaling(size).get(modelMatrix);
    }

    /** Project from model coordinates to normalised viewport coordinates, positive Z facing the observer. */
    Vector3f project(double x, double y, double z) {
        double a = size * (view.m00() * x + view.m10() * y + view.m20() * z);
        double b = size * (view.m01() * x + view.m11() * y + view.m21() * z);
        double c = size * (view.m02() * x + view.m12() * y + view.m22() * z);
        double w = -(c + view.m32());
        return new Vector3f((float) (.5 + .5 * ((a + view.m30()) * projection.m00() / w - projection.m20())),
                (float) (.5 - .5 * ((b + view.m31()) * projection.m11() / w - projection.m21())),
                (float) (c / size));
    }
}
