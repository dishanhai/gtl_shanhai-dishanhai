package com.dishanhai.gt_shanhai.client.gui.heliolift;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.EnumSet;
import java.util.HexFormat;
import java.util.zip.GZIPOutputStream;

import static com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftAssembly.Layer;
import static org.junit.jupiter.api.Assertions.*;

class HelioliftAssemblyTest {
    private static byte[] archive() throws IOException {
        try (var input = HelioliftAssemblyTest.class.getResourceAsStream(
                "/assets/gt_shanhai/shaders/heliolift/observatory.bin.gz")) {
            assertNotNull(input);
            return input.readAllBytes();
        }
    }

    @Test void shippedMeshContainsTheFullRedAssemblyAndTaggedPaths() throws Exception {
        var bytes = archive();
        assertEquals("3c6bd01a0e9426b8257a3c3c8662bacac1028e87ace57353e59a7b9e150167f9",
                HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)));
        var layers = EnumSet.noneOf(Layer.class);
        HelioliftAssembly.read(new ByteArrayInputStream(bytes), (layer, vertices, indices) -> {
            assertTrue(layers.add(layer));
            assertEquals(layer.vertices * layer.stride * 4, vertices.remaining());
            assertEquals(layer.elements * 4, indices.remaining());
            int offset = switch (layer) {
                case MOTES, BEACONS -> 3;
                case STREAMS -> 10;
                default -> -1;
            };
            if (offset < 0) return;
            int used = 0;
            for (int i = 0; i < layer.vertices; i++) {
                float tag = vertices.getFloat((i * layer.stride + offset) * 4);
                assertTrue(tag >= -1 && tag < 8 && tag == (int) tag);
                if (tag >= 0) used |= 1 << (int) tag;
            }
            assertEquals(255, used);
            // Every triangle in an optical ribbon must be culled as a whole.
            for (int i = 0; i < layer.elements; i += 3) {
                float tag = vertices.getFloat((indices.getInt() * layer.stride + offset) * 4);
                assertEquals(tag, vertices.getFloat((indices.getInt() * layer.stride + offset) * 4));
                assertEquals(tag, vertices.getFloat((indices.getInt() * layer.stride + offset) * 4));
            }
        });
        assertEquals(EnumSet.allOf(Layer.class), layers);
        assertEquals(631400, (Layer.RIG.elements + Layer.SHIELD.elements) / 3);
        assertEquals(114000, Layer.STARS.vertices);
    }

    @Test void releaseMeshRestoresEveryVertexAndIndexInOrder() throws Exception {
        String name = "assets/gt_shanhai/shaders/heliolift/observatory.bin.gz";
        Path packed = Path.of(System.getProperty("shanhai.compactResources", "build/runtime-assets/resources"));
        assertTrue(Files.readAllLines(packed.resolveSibling("replaced.txt")).contains(name));
        var original = archive();
        var release = Files.readAllBytes(packed.resolve(name));
        assertTrue(release.length < original.length);
        assertArrayEquals(meshDigest(original), meshDigest(release));
        assertThrows(IOException.class, () -> HelioliftAssembly.read(
                new ByteArrayInputStream(release, 0, release.length / 16),
                (layer, vertices, indices) -> fail("Truncated release mesh uploaded")));
    }

    private static byte[] meshDigest(byte[] mesh) throws Exception {
        var digest = MessageDigest.getInstance("SHA-256");
        HelioliftAssembly.read(new ByteArrayInputStream(mesh), (layer, vertices, indices) -> {
            digest.update(vertices);
            digest.update(indices);
        });
        return digest.digest();
    }

    @Test void invalidPositionRunsCannotReadOutsideTheCurrentLayer() throws IOException {
        for (int run : new int[] {0, Integer.MIN_VALUE, Layer.RIG.vertices * 12 + 1, -40}) {
            var header = ByteBuffer.allocate(24).putInt(0x484c5233).order(ByteOrder.LITTLE_ENDIAN)
                    .putInt(Layer.RIG.vertices).putInt(Layer.RIG.stride).putInt(Layer.RIG.elements)
                    .order(ByteOrder.BIG_ENDIAN).putInt(run).putInt(32768);
            var corrupt = new ByteArrayOutputStream();
            try (var deflater = new GZIPOutputStream(corrupt)) {
                deflater.write(header.array());
            }
            var error = assertThrows(IOException.class, () -> HelioliftAssembly.read(
                    new ByteArrayInputStream(corrupt.toByteArray()), (layer, vertices, indices) -> fail("Invalid upload")));
            assertTrue(error.getMessage().contains("Invalid position"));
        }
    }

    @Test void truncatedAndMisSizedResourcePacksCannotFeedAnIncompleteDraw() throws IOException {
        var bytes = archive();
        assertThrows(IOException.class, () -> HelioliftAssembly.read(new ByteArrayInputStream(bytes, 0, bytes.length / 9),
                (layer, vertices, indices) -> fail("Incomplete rig uploaded")));
        var header = ByteBuffer.allocate(16).putInt(0x484c5231).order(ByteOrder.LITTLE_ENDIAN)
                .putInt(Integer.MAX_VALUE).putInt(7).putInt(999936);
        var corrupt = new ByteArrayOutputStream();
        try (var deflater = new GZIPOutputStream(corrupt)) {
            deflater.write(header.array());
        }
        var error = assertThrows(IOException.class, () -> HelioliftAssembly.read(
                new ByteArrayInputStream(corrupt.toByteArray()), (layer, vertices, indices) -> fail("Invalid upload")));
        assertTrue(error.getMessage().contains("RIG"));
    }
}
