package com.dishanhai.gt_shanhai.client.gui.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;

import static net.minecraft.core.Direction.*;
import static org.junit.jupiter.api.Assertions.*;

class HelioliftMeshTest {
    private static final List<String> PALETTE = List.of("frame", "armor", "nickel", "fins", "claret",
            "circuit", "red", "flare", "port", "night", "indigo", "rim", "violet", "ice", "amber",
            "node", "graphite", "alloy");
    private static final int RIBBON = 18;
    private static final Direction[] NORMAL = {EAST, WEST, UP, DOWN, SOUTH, NORTH};
    private static final VertexFormat FORMAT = DefaultVertexFormat.POSITION_COLOR_TEX;
    private static final int STRIDE = 24;

    @Test
    void packedAttributesAndReservedRibbonIdAgreeWithTheModelShaders() throws IOException {
        assertEquals(STRIDE, FORMAT.getVertexSize());
        assertEquals(RIBBON, PALETTE.size());
        for (int i = 0; i < PALETTE.size(); i++) assertEquals(i, HelioliftMesh.id(PALETTE.get(i)));
        assertThrows(IllegalArgumentException.class, () -> HelioliftMesh.id("unknown"));

        var program = JsonParser.parseString(shader("json")).getAsJsonObject();
        var attributes = new ArrayList<String>();
        for (var attr : program.getAsJsonArray("attributes")) attributes.add(attr.getAsString());
        assertEquals(FORMAT.getElementAttributeNames(), attributes);
        var vertex = shader("vsh").replaceAll("\\s+", "");
        var fragment = shader("fsh").replaceAll("\\s+", "");
        assertTrue(vertex.contains("alloy[" + PALETTE.size() + "]"));
        assertTrue(vertex.contains("part==" + RIBBON));
        assertTrue(fragment.contains("part==" + RIBBON));
        assertTrue(vertex.contains("1<<face"), "Beam mask uses the channel in the green byte");
    }

    private static String shader(String extension) throws IOException {
        var path = "/assets/gt_shanhai/shaders/core/heliolift_model." + extension;
        try (var stream = HelioliftMeshTest.class.getResourceAsStream(path)) {
            assertNotNull(stream, path);
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @ParameterizedTest
    @CsvSource({"STANDARD, 98380, 6", "AB, 151084, 8", "O, 201498, 8"})
    void everyExposedPanelAndOpticalChannelIsEmittedExactlyOnce(Tier tier, int faces, int beams) {
        var layout = HelioliftLayout.of(tier);
        assertEquals(tier.width(), HelioliftMesh.width(layout));
        checkDrawing(layout, layout.size(), faces, beams);
    }

    @ParameterizedTest
    @CsvSource({"false, 76505, 239656", "true, 80388, 248700"})
    void collarAndInstalledBaysUseTheirActualBoundsAndExposedFaces(boolean expanded, int cells, int faces) {
        var layout = expanded ? HelioliftLayout.expanded() : HelioliftLayout.unified();
        assertEquals(233, HelioliftMesh.width(layout));
        assertEquals(cells, layout.buildSize());
        checkDrawing(layout, cells, faces, 8);
    }

    private static int index(HelioliftLayout layout, BlockPos cell) {
        return layout.universal() ? layout.findBuild(cell) : layout.find(cell);
    }

    private static void checkDrawing(HelioliftLayout layout, int cells, int faces, int beams) {
        assertEquals(cells, HelioliftMesh.size(layout));
        var remaining = new BitSet(cells * 6);
        // Use the blueprint's coordinate lookup independently of the mesh's packed neighbour offsets.
        for (int i = 0; i < cells; i++) {
            var cell = new BlockPos(layout.x(i), layout.y(i), layout.z(i));
            for (int face = 0; face < NORMAL.length; face++) {
                if (index(layout, cell.relative(NORMAL[face])) < 0) remaining.set(i * 6 + face);
            }
        }
        assertEquals(faces, remaining.cardinality());
        assertEquals(beams, layout.beams().size());
        var buffer = new MeshReader(layout, remaining);
        buffer.begin(VertexFormat.Mode.QUADS, FORMAT);
        HelioliftMesh.emit(layout, buffer);
        buffer.drain();
        assertEquals(0, remaining.cardinality(), "Missing outer faces");
        assertEquals(beams, buffer.channel);
    }

    /** Keep the real vertex packing, but read 128 quads at a time without uploading a GPU buffer. */
    private static final class MeshReader extends BufferBuilder {
        private static final int BATCH = 128 * 4;
        private final HelioliftLayout layout;
        private final BitSet remaining;
        private int pending, channel;

        MeshReader(HelioliftLayout layout, BitSet remaining) {
            // 1.20.1 allocates six bytes per unit and reserves the following vertex in endVertex().
            super((BATCH + 1) * STRIDE / 6);
            this.layout = layout;
            this.remaining = remaining;
        }

        @Override public void endVertex() {
            super.endVertex();
            if (++pending == BATCH) {
                drain();
                begin(VertexFormat.Mode.QUADS, FORMAT);
            }
        }

        void drain() {
            var data = end();
            try {
                assertEquals(0, data.drawState().vertexCount() % 4);
                var bytes = data.vertexBuffer().order(ByteOrder.nativeOrder());
                for (int p = 0; p < bytes.limit(); p += 4 * STRIDE) {
                    if (bytes.get(p + 12) == RIBBON) ribbon(bytes, p);
                    else panel(bytes, p);
                }
            } finally {
                data.release();
                pending = 0;
            }
        }

        private void panel(ByteBuffer bytes, int p) {
            int face = Byte.toUnsignedInt(bytes.get(p + 13));
            assertTrue(face < NORMAL.length);
            var n = NORMAL[face];
            // Opposite corners give the face centre. Shift half a cell inward to recover its owner.
            int q = p + 2 * STRIDE;
            int x = (int) ((bytes.getFloat(p) + bytes.getFloat(q) - n.getStepX()) / 2);
            int y = (int) ((bytes.getFloat(p + 4) + bytes.getFloat(q + 4) - n.getStepY()) / 2);
            int z = (int) ((bytes.getFloat(p + 8) + bytes.getFloat(q + 8) - n.getStepZ()) / 2);
            var cell = new BlockPos(x, y, z);
            int index = index(layout, cell);
            if (index < 0 || !remaining.get(index * 6 + face)) fail("Unexpected or repeated face " + cell + " " + n);
            remaining.clear(index * 6 + face);
            int material = PALETTE.indexOf(layout.material(index));
            assertTrue(material >= 0);
            var alongU = n.getAxis() == Direction.Axis.X ? UP : EAST;
            var alongV = n.getAxis() == Direction.Axis.Z ? UP : SOUTH;
            for (int i = 0; i < 4; i++) {
                float u = i == 0 || i == 3 ? -.5f : .5f, v = i < 2 ? -.5f : .5f;
                vertex(bytes, p + i * STRIDE,
                        x + n.getStepX() * .5f + u * alongU.getStepX() + v * alongV.getStepX(),
                        y + n.getStepY() * .5f + u * alongU.getStepY() + v * alongV.getStepY(),
                        z + n.getStepZ() * .5f + u * alongU.getStepZ() + v * alongV.getStepZ(),
                        material, face, layout.panel(index), u, v);
            }
        }

        private void ribbon(ByteBuffer bytes, int p) {
            assertTrue(remaining.isEmpty(), "Translucent beams follow the solid shell");
            assertTrue(channel < layout.beams().size());
            var beam = layout.beams().get(channel);
            for (int i = 0; i < 4; i++) {
                boolean source = i == 0 || i == 3;
                var point = source ? beam.start() : beam.end();
                vertex(bytes, p + i * STRIDE, (float) point.x, (float) point.y, (float) point.z,
                        RIBBON, channel, 0, source ? 0f : 1f, i < 2 ? -1f : 1f);
            }
            channel++;
        }

        private static void vertex(ByteBuffer bytes, int p, float x, float y, float z,
                                   int material, int direction, int finish, float u, float v) {
            assertEquals(x, bytes.getFloat(p));
            assertEquals(y, bytes.getFloat(p + 4));
            assertEquals(z, bytes.getFloat(p + 8));
            assertEquals(material, Byte.toUnsignedInt(bytes.get(p + 12)));
            assertEquals(direction, Byte.toUnsignedInt(bytes.get(p + 13)));
            assertEquals(finish, Byte.toUnsignedInt(bytes.get(p + 14)));
            assertEquals(255, Byte.toUnsignedInt(bytes.get(p + 15)));
            assertEquals(u, bytes.getFloat(p + 16));
            assertEquals(v, bytes.getFloat(p + 20));
        }
    }
}
