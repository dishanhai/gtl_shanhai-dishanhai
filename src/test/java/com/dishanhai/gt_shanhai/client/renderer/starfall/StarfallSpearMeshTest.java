package com.dishanhai.gt_shanhai.client.renderer.starfall;

import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallSpearLayout;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.StringReader;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class StarfallSpearMeshTest {
    private static final Path RESOURCES = Path.of("src/main/resources");
    private static final String POINTS = """
            # Triangle in source units, including tiled UVs.
            mtllib ignored.mtl
            v 1 2 3
            v 4 5 -6
            v 7 8 9
            vt .5 .25
            vt 1.5 -.125
            vt 0 1
            """;
    private static final String FACE = "f 2/2 1/1 3/3 # keep winding\n";

    @Test
    void packedTrianglesMatchTheShaderAndSurviveRepeatedClose() throws IOException {
        var materials = List.of("main", "ring", "obelisk_core", "obelisk_hull", "graphite", "steel",
                "silver", "ice", "band", "edge", "beacon");
        var names = List.of("focus_1", "orbit_4", "hull", "orbit_0", "orbit_1", "orbit_2", "orbit_3",
                "orbit_5", "focus_0", "orbit_6", "focus_01");
        int[] motion = {8, 5, 0, 1, 2, 3, 4, 6, 7, 0, 0};
        var obj = new StringBuilder(POINTS);
        for (int i = 0; i < materials.size(); i++) {
            obj.append("o ").append(names.get(i)).append("\nusemtl ").append(materials.get(i)).append('\n');
            obj.append(FACE);
        }
        var mesh = parse(obj.toString());
        var buffer = new BufferBuilder(256);
        for (int pass = 0; pass < 2; pass++) {
            int[][] batches = {{0, 4, 5, 6, 7, 8, 9, 10}, {1}, {2}, {3}};
            for (int i = 0; i < batches.length; i++) {
                buffer.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR_TEX);
                mesh.write(i, buffer);
                var data = buffer.end();
                try {
                    assertEquals(batches[i].length * 3, data.drawState().vertexCount());
                    var bytes = data.vertexBuffer().order(ByteOrder.nativeOrder());
                    for (int material : batches[i]) {
                        for (int vertex : new int[]{2, 1, 3}) {
                            assertEquals(vertex * 3 - 2, bytes.getFloat());
                            assertEquals(vertex * 3 - 1, bytes.getFloat());
                            assertEquals(vertex == 2 ? -6 : vertex * 3, bytes.getFloat());
                            assertEquals(material, bytes.get());
                            assertEquals(motion[material], bytes.get());
                            assertEquals(0, bytes.get());
                            assertEquals(255, Byte.toUnsignedInt(bytes.get()));
                            assertEquals(vertex == 2 ? 1.5f : vertex == 1 ? .5f : 0f, bytes.getFloat());
                            assertEquals(vertex == 2 ? 1.125f : vertex == 1 ? .75f : 0f, bytes.getFloat());
                        }
                    }
                    assertFalse(bytes.hasRemaining());
                } finally {
                    data.release();
                }
            }
            mesh.close();
            mesh.close();
        }
    }

    @Test
    void obeliskCoresHullsAndJetsUseTheSameOpposedPairs() throws IOException {
        int[] banks = {0, 1, 3, 2, 2, 3, 1};
        var axes = StarfallSpearLayout.AXES;
        assertEquals(axes.size(), banks.length);
        var obj = new StringBuilder(POINTS);
        for (String material : List.of("obelisk_core", "obelisk_hull")) {
            obj.append("usemtl ").append(material).append('\n');
            for (int i = 0; i < banks.length; i++) {
                var axis = axes.get(i);
                assertEquals(banks[i], StarfallSpearMesh.obeliskBank(axis));
                if (i != 0) {
                    var opposite = axes.get(axes.size() - i);
                    assertEquals(axis.y(), -opposite.y(), 1e-6);
                    assertEquals(axis.z(), -opposite.z(), 1e-6);
                    assertEquals(banks[i], StarfallSpearMesh.obeliskBank(opposite));
                }
                obj.append("o ").append(material).append('_').append(i).append('\n').append(FACE);
            }
        }
        try (var mesh = parse(obj.toString())) {
            var buffer = new BufferBuilder(1024);
            for (int batch : new int[]{2, 3}) {
                buffer.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR_TEX);
                mesh.write(batch, buffer);
                var data = buffer.end();
                try {
                    var bytes = data.vertexBuffer();
                    assertEquals(3 * banks.length, data.drawState().vertexCount());
                    for (int i = 0; i < banks.length * 3; i++) {
                        int color = i * DefaultVertexFormat.POSITION_COLOR_TEX.getVertexSize() + 12;
                        assertEquals(batch, bytes.get(color));
                        assertEquals(0, bytes.get(color + 1));
                        assertEquals(banks[i / 3], bytes.get(color + 2));
                    }
                } finally {
                    data.release();
                }
            }
        }
    }

    @Test
    void resourceManagerLoadsEveryTriangleOnceAcrossFourTextures() throws IOException {
        var model = RESOURCES.resolve("assets/gt_shanhai/models/obj/starfall_spear/starfall_spear.obj");
        try (var resources = new MultiPackResourceManager(PackType.CLIENT_RESOURCES,
                List.of(new PathPackResources("starfall", RESOURCES, false)));
             var mesh = StarfallSpearMesh.load(resources);
             var obj = Files.lines(model)) {
            var buffer = new BufferBuilder(1 << 18);
            int vertices = 0;
            for (int i = 0; i < 4; i++) {
                buffer.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR_TEX);
                mesh.write(i, buffer);
                var data = buffer.end();
                try {
                    int count = data.drawState().vertexCount();
                    assertTrue(count > 0);
                    assertEquals(0, count % 3);
                    vertices += count;
                } finally {
                    data.release();
                }
            }
            assertEquals(obj.filter(line -> line.startsWith("f ")).count() * 3, vertices);
        }
    }

    @Test
    void missingOrBrokenTextureFailsBeforeDrawing(@TempDir Path external) throws IOException {
        try (var missing = new MultiPackResourceManager(PackType.CLIENT_RESOURCES, List.of())) {
            assertThrows(IOException.class, () -> StarfallSpearMesh.load(missing));
        }
        var override = external.resolve("assets/gt_shanhai/textures/block/multiblock/starfall_spear/ring.png");
        Files.createDirectories(override.getParent());
        Files.writeString(override, "not an image");
        try (var broken = new MultiPackResourceManager(PackType.CLIENT_RESOURCES,
                List.of(new PathPackResources("starfall", RESOURCES, false),
                        new PathPackResources("override", external, false)))) {
            var error = assertThrows(IOException.class, () -> StarfallSpearMesh.load(broken));
            assertTrue(error.getMessage().contains("ring.png"));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"usemtl missing", "v NaN 0 0", "v 1e99 0 0", "v -999999 0 0", "v 1 2",
            "vt 0 Infinity", "f 1/1 2/2", "f 1/1 2/2 3/3 1/1", "f 1/1 2/2 4/4", "f 1/1 0/0 2/2",
            "f 3/3 -1/-1 2/2", "f 1/2 2/2 3/3", "f 1 2 3", "f 1/1 2/2 3/", "f 1/1 2/2 3/3/3",
            "f 1/1 2/2 99999999999/3", "usemtl", "vn 1 2 3"})
    void rejectsInvalidObjRecords(String invalid) {
        var error = assertThrows(IOException.class, () -> parse(POINTS + "usemtl main\n" + invalid + "\n" + FACE));
        assertTrue(error.getMessage().contains("at line "));
    }

    @Test
    void rejectsEmptyGeometryMissingMaterialAndUnmatchedUvTables() {
        assertThrows(IOException.class, () -> parse(POINTS + "usemtl main\n"));
        assertThrows(IOException.class, () -> parse(POINTS + FACE));
        assertThrows(IOException.class, () -> parse(POINTS + "usemtl ring\n" + FACE + "vt 0 0\n"));
    }

    private static StarfallSpearMesh parse(String text) throws IOException {
        return StarfallSpearMesh.parse(new BufferedReader(new StringReader(text)));
    }
}
