package com.dishanhai.gt_shanhai.client.renderer.asteria;

import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.BitSet;
import java.util.zip.GZIPInputStream;

import static org.junit.jupiter.api.Assertions.*;

class AsteriaFaceRangesTest {
    private static int[] faces(String name) throws IOException {
        var file = Path.of("src/main/resources/assets/gt_shanhai/asteria", name + ".bin.gz");
        try (var input = new DataInputStream(new BufferedInputStream(new GZIPInputStream(Files.newInputStream(file))))) {
            return AsteriaAssets.readFaces(input);
        }
    }

    @Test void oreKeepsEveryLiveFaceAcrossBucketEdgesAndSeeks() throws IOException {
        int[] words = faces("asteroid");
        // Tag each original face so matching counts cannot hide a duplicate or a lost face.
        for (int i = 0; i < words.length; i += 4) words[i] = i / 4;
        int[] source = words.clone();
        var ore = new AsteriaFaceRanges.Ore(words);
        for (int i = 0; i < words.length; i += 4) {
            int original = words[i] * 4;
            assertEquals(-1, Arrays.mismatch(source, original, original + 4, words, i, i + 4));
        }
        for (int cut : new int[]{0, 1, 2047, 2048, 2049, 32767, 32768, 49152, 65534, 65535, 15360, 0}) {
            var expected = new BitSet();
            var actual = new BitSet();
            for (int i = 0; i < source.length; i += 4) {
                int span = source[i + 3];
                if ((span >>> 16) <= cut && cut < (span & 65535)) expected.set(i / 4);
            }
            int[] submitted = {0}, calls = {0};
            ore.draw(cut, (first, count) -> {
                calls[0]++;
                submitted[0] += count;
                for (int i = first; i < first + count; i++) {
                    int span = words[i * 4 + 3];
                    assertTrue((span & 65535) > cut);
                    if ((span >>> 16) > cut) continue;
                    int id = words[i * 4];
                    assertFalse(actual.get(id));
                    actual.set(id);
                }
            });
            assertEquals(expected, actual);
            assertTrue(submitted[0] < 50000);
            if (cut == 0 || cut >= 65534) assertEquals(expected.cardinality(), submitted[0]);
            if (cut == 0 || cut == 65534) assertEquals(1, calls[0]);
            if (cut == 65535) assertEquals(0, calls[0]);
        }
    }

    @Test void offscreenGroupsAreSkippedAndReappearWhenTheCameraMoves() {
        // Two front faces in different cells, one back face, no glow prefix.
        int[] words = {0, 0, 0, 65535, 80 << 16, 0, 0, 65535, 0, 2 << 8, 0, 65535};
        var ring = new AsteriaFaceRanges.Ring(words, 0);
        var projection = new Matrix4f().perspective(1, 1, .1f, 200);
        for (int eye : new int[]{0, 80, 0}) {
            var drawn = new BitSet();
            ring.draw(new Matrix4f().translation(-eye, 0, -10), projection, new Matrix4f(),
                    (first, count) -> drawn.set(first, first + count));
            assertEquals(1, drawn.cardinality());
            int index = drawn.nextSetBit(0) * 4;
            assertEquals(eye, words[index] >> 16);
            assertEquals(0, words[index + 1]);
        }
    }

    @Test void ringKeepsEmittersAndAllFrontFacesInBothProjections() throws IOException {
        for (String name : new String[]{"equator", "oblique"}) {
            int[] words = faces(name);
            int lights = AsteriaAssets.groupEmitters(words, words.length / 4);
            int[] prefix = Arrays.copyOf(words, lights * 4);
            var ring = new AsteriaFaceRanges.Ring(words, lights);
            assertArrayEquals(prefix, Arrays.copyOf(words, prefix.length));
            var rotation = new Matrix4f().rotateY(.8f);
            var pose = new Matrix4f().translation(0, 0, -440).rotateX(.54f).rotateY(-.2f);
            for (boolean ortho : new boolean[]{false, true}) {
                var projection = ortho ? new Matrix4f().ortho(-240, 240, -240, 240, 1, 900)
                        : new Matrix4f().perspective(1.2f, 1, 1, 900);
                var drawn = new BitSet();
                ring.draw(pose, projection, rotation, (first, count) -> {
                    assertTrue(drawn.length() <= first);
                    drawn.set(first, first + count);
                });
                assertTrue(drawn.cardinality() < words.length / 6);
                // The entire ring fits. The eye lies beyond the -X, +Y and +Z bounds.
                for (int i = 0; i < words.length; i += 4) {
                    int direction = (words[i + 1] >> 8) & 255;
                    if (i / 4 < lights || direction == 0 || direction == 3 || direction == 4)
                        assertTrue(drawn.get(i / 4));
                }
            }
        }
    }
}
