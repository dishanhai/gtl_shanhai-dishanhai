package com.dishanhai.gt_shanhai.common.machine.asteria;

import org.tukaani.xz.SingleXZInputStream;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.zip.GZIPInputStream;

/** Shared decoder for the server layout and the client mesh and targeting tables. */
public final class AsteriaTable {
    private AsteriaTable() {}

    /** Source assets and existing resource packs use row-major gzip files. */
    public static DataInputStream original(InputStream source) throws IOException {
        try {
            return new DataInputStream(new BufferedInputStream(new GZIPInputStream(source)));
        } catch (IOException error) {
            source.close();
            throw error;
        }
    }

    /** Release tables have the same header followed by one column per byte of the record. */
    public static DataInputStream unpack(InputStream source) throws IOException {
        try (source; var input = new DataInputStream(new SingleXZInputStream(source, 2048))) {
            int magic = input.readInt(), count = input.readInt();
            int width = switch (magic) {
                case 0x41535231 -> 16; // ASR1 faces
                case 0x41534431 -> 6;  // ASD1 depletion grid
                case 0x41534231 -> 7;  // ASB1 structure
                case 0x41534331 -> 8;  // ASC1 collision spans
                default -> throw new IOException("Unknown ASTERIA table");
            };
            // ASD1 has one slot per cell in the 96³ targeting grid, not the face limit.
            int limit = magic == 0x41534431 ? 96 * 96 * 96 : 512_000;
            if (count <= 0 || count > limit) throw new IOException("Invalid ASTERIA table size");
            byte[] rows = new byte[8 + width * count];
            ByteBuffer.wrap(rows).putInt(magic).putInt(count);
            byte[] column = new byte[count];
            for (int i = 0; i < width; i++) {
                input.readFully(column);
                for (int row = 0, offset = 8 + i; row < count; row++, offset += width) {
                    rows[offset] = column[row];
                }
            }
            // Consume the XZ index and checksum, and reject concatenated streams.
            if (input.read() != -1 || source.read() != -1) throw new IOException("Trailing ASTERIA table data");
            return new DataInputStream(new ByteArrayInputStream(rows));
        }
    }
}
