package com.dishanhai.gt_shanhai.common.machine.chaos;

import org.tukaani.xz.SingleXZInputStream;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.util.Optional;

/** Reads one independently compressed member of the production Chaos resource. */
final class ChaosResources {
    private static final String RESOURCE = "/assets/gt_shanhai/chaos/runtime.bin";
    private static final int MAGIC = 0x43484232;
    private static final int MAX_MEMBER_BYTES = 32 * 1024 * 1024;
    static final int TOPOLOGY = 3;

    private ChaosResources() {}

    static int preset(String name) {
        return switch (name) {
            case "small" -> 0;
            case "standard" -> 1;
            case "full" -> 2;
            default -> throw new IllegalArgumentException("Unknown Chaos preset " + name);
        };
    }

    static Optional<byte[]> member(int index) throws IOException {
        try (var resource = ChaosResources.class.getResourceAsStream(RESOURCE)) {
            if (resource == null) return Optional.empty();
            var input = new DataInputStream(resource);
            if (input.readInt() != MAGIC) throw new IOException("Unsupported Chaos resource format");
            long offset = 0;
            int length = 0;
            for (int i = 0; i <= TOPOLOGY; i++) {
                int size = input.readInt();
                if (size < 1 || size > MAX_MEMBER_BYTES) throw new IOException("Invalid Chaos member size");
                if (i < index) offset += size;
                if (i == index) length = size;
            }
            input.skipNBytes(offset);
            byte[] compressed = input.readNBytes(length);
            if (compressed.length != length) throw new EOFException("Truncated Chaos member");
            var member = new ByteArrayInputStream(compressed);
            try (var xz = new SingleXZInputStream(member, 4608)) {
                byte[] result = xz.readNBytes(MAX_MEMBER_BYTES + 1);
                if (result.length > MAX_MEMBER_BYTES || member.available() != 0)
                    throw new IOException("Invalid Chaos member length");
                return Optional.of(result);
            }
        }
    }

    static byte[] restoreStructure(byte[] data) throws IOException {
        var fields = fields(data, 6);
        var header = fields[1];
        var cells = fields[2];
        var materials = fields[3];
        var owners = fields[4];
        var result = new ByteArrayOutputStream();
        var output = new DataOutputStream(result);
        fields[0].transferTo(output);
        while (header.available() > 0) {
            int stage = header.readUnsignedByte();
            output.writeByte(stage);
            for (int axis = 0; axis < 3; axis++) output.writeShort(header.readShort());
            int count = header.readUnsignedShort();
            output.writeShort(count);
            int cell = -1;
            for (int i = 0; i < count; i++) {
                cell += integer(cells) + 1;
                if (cell < 0 || cell >= 4096) throw new IOException("Invalid packed Chaos cell");
                output.writeShort(cell);
                output.writeByte(stage == ChaosStructure.CLEARANCE ? 0 : materials.readUnsignedByte());
                output.writeShort(integer(owners));
            }
        }
        exhausted(cells, materials, owners);
        fields[5].transferTo(output);
        return result.toByteArray();
    }

    static DataInputStream[] fields(byte[] data, int count) throws IOException {
        var header = new DataInputStream(new ByteArrayInputStream(data));
        int offset = count * Integer.BYTES;
        var fields = new DataInputStream[count];
        for (int i = 0; i < count; i++) {
            int length = header.readInt();
            if (length < 0 || length > data.length - offset) throw new IOException("Invalid Chaos column length");
            fields[i] = new DataInputStream(new ByteArrayInputStream(data, offset, length));
            offset += length;
        }
        if (offset != data.length) throw new IOException("Trailing Chaos resource data");
        return fields;
    }

    static int integer(DataInputStream input) throws IOException {
        int value = 0;
        for (int shift = 0; shift < 32; shift += 7) {
            int part = input.readUnsignedByte();
            if (shift == 28 && part > 7) break;
            value |= (part & 127) << shift;
            if (part < 128) return value;
        }
        throw new IOException("Invalid Chaos column integer");
    }

    static int delta(DataInputStream input) throws IOException {
        int value = integer(input);
        return (value >>> 1) ^ -(value & 1);
    }

    static void exhausted(DataInputStream... columns) throws IOException {
        for (var column : columns) {
            if (column.read() != -1) throw new IOException("Trailing data in Chaos column");
        }
    }
}
