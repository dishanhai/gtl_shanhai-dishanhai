package com.dishanhai.gt_shanhai.client.gui.chaos;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Fixed J2000 directions in the ICRS frame; V and B−V are stellar photometry, not artwork. */
record ChaosSkyCatalog(float[] vertices, int lowCount) {
    static final double REFERENCE_RA = 97, REFERENCE_DEC = -13.5;
    static final int COUNT = 20125;
    static final int STRIDE = 5;
    private static final int RECORD_BYTES = 24;
    private static final float LIMIT = (float) (Math.PI * 2);
    static final float TAN_VERTICAL = (float) Math.tan(Math.toRadians(23));

    static ChaosSkyCatalog read(InputStream stream) throws IOException {
        int size = COUNT * RECORD_BYTES;
        byte[] bytes = stream.readNBytes(size + 1);
        if (bytes.length != size) throw new IOException("Unexpected HYG catalog length");
        var in = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        float[] points = new float[COUNT * STRIDE];
        int low = 0, previous = -2000;
        for (int i = 0; i < COUNT; i++) {
            float ra = in.getFloat(), dec = in.getFloat();
            in.getFloat(); // Proper motion is retained in the source asset but the terminal displays J2000.
            in.getFloat();
            short mag = in.getShort(), bv = in.getShort();
            int id = in.getInt();
            if (!(ra >= 0 && ra <= LIMIT && Math.abs(dec) <= LIMIT / 4)
                    || mag < previous || mag > 7250 || id <= 0) {
                throw new IOException("Invalid or unsorted HYG record: " + i);
            }
            int at = i * STRIDE;
            double c = Math.cos(dec);
            points[at] = (float) (Math.cos(ra) * c);
            points[at + 1] = (float) (Math.sin(ra) * c);
            points[at + 2] = (float) Math.sin(dec);
            points[at + 3] = mag * .001f;
            points[at + 4] = bv * .001f;
            if (mag <= 6500) low++;
            previous = mag;
        }
        return new ChaosSkyCatalog(points, low);
    }

    record Camera(float cosRa, float sinRa, float cosDec, float sinDec, float phase) {}
    static Camera camera(long age, boolean reduced) {
        // Only the artistic gas varies with phase; observed stars retain a stable sky orientation.
        double phase = reduced ? 0 : Math.floorMod(age, 240_000) * (Math.PI * 2 / 240_000);
        double ra = Math.toRadians(REFERENCE_RA);
        double dec = Math.toRadians(REFERENCE_DEC);
        return new Camera((float) Math.cos(ra), (float) Math.sin(ra),
                (float) Math.cos(dec), (float) Math.sin(dec), (float) phase);
    }
}
