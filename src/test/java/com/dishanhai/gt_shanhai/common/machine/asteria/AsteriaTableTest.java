package com.dishanhai.gt_shanhai.common.machine.asteria;

import org.junit.jupiter.api.Test;
import org.tukaani.xz.LZMA2Options;
import org.tukaani.xz.XZOutputStream;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AsteriaTableTest {
    @Test
    void releasePreservesEveryByteAndReplacesTheGzipEntries() throws IOException {
        Path packed = Path.of(System.getProperty("shanhai.compactResources", "build/runtime-assets/resources"));
        var replaced = Files.readAllLines(packed.resolveSibling("replaced.txt"));
        for (String name : List.of("asteroid", "depletion", "equator", "equator_glass", "oblique",
                "bridge", "windows", "capture", "rings", "collision")) {
            String base = (name.equals("rings") || name.equals("collision") ? "data" : "assets")
                    + "/gt_shanhai/asteria/" + name + ".bin";
            assertTrue(replaced.contains(base + ".gz"), name);
            try (var rows = AsteriaTable.original(Files.newInputStream(Path.of("src/main/resources", base + ".gz")));
                 var restored = AsteriaTable.unpack(Files.newInputStream(packed.resolve(base + ".xz")))) {
                assertArrayEquals(rows.readAllBytes(), restored.readAllBytes(), name);
            }
        }
    }

    @Test
    void invalidHeadersAndLengthsAreRejectedBeforeUse() throws IOException {
        reject(table(0, 1, 16));
        reject(table(0x41535231, 0, 0));
        reject(table(0x41535231, Integer.MAX_VALUE, 0));
        reject(table(0x41534431, 2, 11));
        reject(table(0x41534231, 2, 15));
    }

    @Test
    void depletionUsesTheGridLimitRatherThanTheFaceLimit() throws IOException {
        int count = 96 * 96 * 96;
        var packed = table(0x41534431, count, 6 * count);
        try (var grid = AsteriaTable.unpack(new ByteArrayInputStream(packed))) {
            assertEquals(8 + 6 * count, grid.available());
        }
        reject(table(0x41534431, count + 1, 0));
    }

    @Test
    void checksumTruncationAndTrailingBytesAreRejected() throws IOException {
        var packed = table(0x41535231, 2, 32);
        reject(Arrays.copyOf(packed, packed.length - 1));
        reject(Arrays.copyOf(packed, packed.length + 1));
        packed[packed.length - 12] ^= 1;
        reject(packed);
    }

    private static byte[] table(int magic, int count, int length) throws IOException {
        var output = new ByteArrayOutputStream();
        try (var data = new DataOutputStream(new XZOutputStream(output, new LZMA2Options(0)))) {
            data.writeInt(magic);
            data.writeInt(count);
            data.write(new byte[length]);
        }
        return output.toByteArray();
    }

    private static void reject(byte[] packed) {
        assertThrows(IOException.class, () -> AsteriaTable.unpack(new ByteArrayInputStream(packed)));
    }
}
