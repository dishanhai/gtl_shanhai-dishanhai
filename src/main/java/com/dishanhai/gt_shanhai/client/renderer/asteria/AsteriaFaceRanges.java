package com.dishanhai.gt_shanhai.client.renderer.asteria;

import org.joml.FrustumIntersection;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.function.IntUnaryOperator;

/** Contiguous ranges in the existing face texture. Built once on the resource preparation thread. */
final class AsteriaFaceRanges {
    private AsteriaFaceRanges() {}

    interface Draw {
        void range(int first, int count);
    }

    // Stable counting sort. Return exclusive offsets in faces, not words.
    private static int[] group(int[] words, int first, int groups, IntUnaryOperator key) {
        int[] ends = new int[groups];
        for (int i = first * 4; i < words.length; i += 4) ends[key.applyAsInt(i)]++;
        int cursor = first;
        for (int i = 0; i < groups; i++) {
            int size = ends[i];
            ends[i] = cursor;
            cursor += size;
        }
        int[] sorted = new int[words.length - first * 4];
        for (int i = first * 4; i < words.length; i += 4) {
            int dest = ends[key.applyAsInt(i)]++;
            System.arraycopy(words, i, sorted, (dest - first) * 4, 4);
        }
        System.arraycopy(sorted, 0, words, first * 4, sorted.length);
        return ends;
    }

    static final class Ore {
        private static final int SHIFT = 11;
        private final int[] words, ends;

        Ore(int[] words) {
            this.words = words;
            // Longest-lived faces first within each birth bucket. Keep the initial surface
            // separate so the idle asteroid still takes one draw and has no buried instances.
            group(words, 0, 65536, i -> 65535 - (words[i + 3] & 65535));
            ends = group(words, 0, 1 + (65536 >> SHIFT), i -> bucket(words[i + 3] >>> 16));
        }

        private static int bucket(int birth) {
            return 1 + ((birth - 1) >> SHIFT);
        }

        void draw(int cut, Draw draw) {
            if (cut >= 65535) return;
            // Only the newest bucket can still contain buried faces. The shader checks exact birth.
            int last = bucket(cut);
            for (int bucket = 0; bucket <= last; bucket++) {
                int first = bucket == 0 ? 0 : ends[bucket - 1];
                int lo = first, hi = ends[bucket];
                while (lo < hi) {
                    int mid = (lo + hi) >>> 1;
                    if ((words[mid * 4 + 3] & 65535) > cut) lo = mid + 1;
                    else hi = mid;
                }
                if (lo > first) draw.range(first, lo - first);
            }
        }
    }

    static final class Ring {
        private static final int CELLS = 8 * 8 * 8;
        private final int lights;
        private final Batch[] batches;
        // Reused by successive world, terminal and loading draws on the render thread.
        private final Matrix4f view = new Matrix4f(), clip = new Matrix4f();
        private final FrustumIntersection frustum = new FrustumIntersection();

        Ring(int[] words, int lights) {
            this.lights = lights;
            // Direction first for long runs of visible faces. The low bits of each 64-block
            // cell are just a grouping key. Actual bounds below also cover larger custom meshes.
            int[] ends = group(words, lights, 6 * CELLS, i ->
                    ((words[i+1] >> 8) & 255) * CELLS + ((words[i] >> 22) & 7) * 64
                            + ((words[i] >> 6) & 7) * 8 + ((words[i+1] >> 22) & 7));
            var groups = new ArrayList<Batch>();
            int first = lights;
            for (int i = 0; i < ends.length; i++) {
                if (first == ends[i]) continue;
                groups.add(new Batch(words, first, ends[i], i / CELLS));
                first = ends[i];
            }
            batches = groups.toArray(Batch[]::new);
        }

        void draw(Matrix4f pose, Matrix4f projection, Matrix4f rotation, Draw draw) {
            view.set(pose).mul(rotation);
            frustum.set(clip.set(projection).mul(view), false);
            // Eye in ring coordinates. An orthographic preview has a direction instead of a position.
            boolean ortho = projection.m33() == 1;
            boolean standard = view.determinant3x3() > 0 && projection.m00() > 0 && projection.m11() > 0
                    && (ortho || projection.m23() == -1 && projection.m33() == 0);
            view.invertAffine();
            float x = ortho ? view.m20() : view.m30();
            float y = ortho ? view.m21() : view.m31();
            float z = ortho ? view.m22() : view.m32();
            // Keep the original emitter prefix intact for the later additive pass.
            int first = 0, end = lights;
            for (var batch : batches) {
                if ((standard && batch.backFacing(x, y, z, ortho)) || !batch.visible(frustum)) {
                    if (end > first) draw.range(first, end - first);
                    first = batch.end;
                }
                end = batch.end;
            }
            if (end > first) draw.range(first, end - first);
        }
    }

    private static final class Batch {
        final int end, direction;
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;

        Batch(int[] words, int first, int end, int direction) {
            this.end = end;
            this.direction = direction;
            for (int i = first * 4; i < end * 4; i += 4) {
                int x = words[i] >> 16, y = (short) words[i], z = words[i+1] >> 16;
                minX = Math.min(minX, x);
                minY = Math.min(minY, y);
                minZ = Math.min(minZ, z);
                maxX = Math.max(maxX, x);
                maxY = Math.max(maxY, y);
                maxZ = Math.max(maxZ, z);
            }
        }

        boolean visible(FrustumIntersection frustum) {
            return frustum.testAab(minX - .51f, minY - .51f, minZ - .51f, maxX + .51f, maxY + .51f, maxZ + .51f);
        }

        boolean backFacing(float x, float y, float z, boolean ortho) {
            // ASR1 normal order in asteria.vsh. Leave grazing angles to hardware culling.
            return switch (direction) {
                case 0 -> z < (ortho ? -.0001f : minZ + .49f);
                case 1 -> x < (ortho ? -.0001f : minX + .49f);
                case 2 -> z > (ortho ? .0001f : maxZ - .49f);
                case 3 -> x > (ortho ? .0001f : maxX - .49f);
                case 4 -> y < (ortho ? -.0001f : minY + .49f);
                case 5 -> y > (ortho ? .0001f : maxY - .49f);
                default -> false;
            };
        }
    }
}
