package com.dishanhai.gt_shanhai.client.renderer.machine;

import com.google.gson.JsonParser;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class StellarFoundryMeshTest {
    private static final Path ASSETS = Path.of("src/main/resources/assets/gt_shanhai");
    private static final Path MODELS = ASSETS.resolve("models/obj/stellar_foundry");

    @Test
    void bothBanksFaceOutAndClearThePhotosphere() throws IOException {
        var layout = JsonParser.parseString(Files.readString(ASSETS.resolve("multiblock/stellar_foundry.json")))
                .getAsJsonObject();
        float radius = layout.get("radius").getAsFloat();
        assertEquals(34f, radius);
        assertEquals(12, layout.getAsJsonArray("azimuth").size());
        assertEquals(10, StellarFoundryMesh.COLUMNS);
        var vertices = Files.readAllLines(MODELS.resolve("starforge.obj")).stream()
                .filter(line -> line.startsWith("v ")).map(line -> {
                    var v = line.split(" ");
                    return new Vector3f(Float.parseFloat(v[1]), Float.parseFloat(v[2]), Float.parseFloat(v[3]));
                }).toList();
        assertFalse(vertices.isEmpty());
        for (boolean upper : new boolean[]{true, false}) {
            for (int i = 0; i < StellarFoundryMesh.COLUMNS; i++) {
                var pose = StellarFoundryMesh.chamberPose(radius, i, upper);
                var center = pose.getTranslation(new Vector3f());
                assertEquals(upper, center.y > 0);
                assertTrue(pose.determinant3x3() > 0);
                if (i == 0) assertTrue(center.z < 0 && Math.abs(center.x) < .001f);
                var normal = center.normalize(new Vector3f());
                var outward = pose.transformDirection(new Vector3f(0, 0, -1)).normalize();
                assertEquals(1f, outward.dot(normal), .0001f);
                var next = StellarFoundryMesh.chamberPose(radius, (i + 1) % StellarFoundryMesh.COLUMNS, upper)
                        .getTranslation(new Vector3f());
                assertEquals(Math.cos(Math.toRadians(36)), new Vector3f(center.x, 0, center.z).normalize()
                        .dot(new Vector3f(next.x, 0, next.z).normalize()), .0001);
                // A common separating plane proves clearance for the entire face, including its interior.
                for (var vertex : vertices) {
                    var point = pose.transformPosition(vertex, new Vector3f());
                    assertTrue(point.dot(normal) >= radius + .39f);
                    assertTrue(upper ? point.y > 0 : point.y < 0);
                    assertTrue(point.length() < radius * 1.38f);
                }
            }
        }
    }

    @Test
    void forgeCanResolveEveryFaceIncludingTheFirstOne() throws IOException {
        for (String name : new String[]{"starforge", "starforge_dock"}) {
            var block = JsonParser.parseString(Files.readString(ASSETS.resolve("models/block/stellar_foundry/" + name + ".json")))
                    .getAsJsonObject();
            assertEquals("forge:obj", block.get("loader").getAsString());
            assertEquals("gt_shanhai:models/obj/stellar_foundry/" + name + ".obj", block.get("model").getAsString());
            var materials = new HashSet<String>();
            String selected = null;
            int faces = 0;
            for (String line : Files.readAllLines(MODELS.resolve(name + ".obj"))) {
                if (line.startsWith("mtllib ")) {
                    for (String mtl : Files.readAllLines(MODELS.resolve(line.substring(7)))) {
                        if (mtl.startsWith("newmtl ")) materials.add(mtl.substring(7));
                        if (mtl.startsWith("map_Kd #")) {
                            assertTrue(block.getAsJsonObject("textures").has(mtl.substring(8)), mtl);
                        }
                    }
                } else if (line.startsWith("usemtl ")) {
                    selected = line.substring(7);
                } else if (line.startsWith("f ")) {
                    assertTrue(materials.contains(selected), name + " missing material for " + line);
                    assertEquals(5, line.split(" ").length);
                    faces++;
                }
            }
            assertTrue(faces > 0);
        }
    }

    @Test
    void lightStripsKeepTheirFourBitLevelsAfterBaking() throws IOException {
        var levels = Map.of("rail", 7, "lamp", 11, "lance", 15);
        var checked = new HashSet<String>();
        String material = "";
        for (String line : Files.readAllLines(MODELS.resolve("starforge.mtl"))) {
            if (line.startsWith("newmtl ")) material = line.substring(7);
            if (!line.startsWith("Ka ")) continue;
            String[] ka = line.split(" ");
            // Use the same float operations and truncation as Forge ObjModel.makeQuad.
            float sum = Float.parseFloat(ka[1]) + Float.parseFloat(ka[2]) + Float.parseFloat(ka[3]);
            assertEquals(levels.getOrDefault(material, 0).intValue(), (int) (sum * 15 / 3f), material);
            if (levels.containsKey(material)) checked.add(material);
        }
        assertEquals(levels.keySet(), checked);
    }

    @Test
    void tenServicePortsSitJustBehindTheHitPlaneOfTheirOwnHatch() throws IOException {
        var points = new ArrayList<Vector3f>();
        var ports = new HashSet<Integer>();
        boolean socket = false;
        for (String line : Files.readAllLines(MODELS.resolve("starforge_dock.obj"))) {
            if (line.startsWith("v ")) {
                var xyz = line.split(" ");
                var p = new Vector3f(Float.parseFloat(xyz[1]), Float.parseFloat(xyz[2]), Float.parseFloat(xyz[3]));
                assertTrue(p.z > -6.5f, "dock intrudes into the connection cell");
                points.add(p);
            } else if (line.startsWith("usemtl ")) {
                socket = line.equals("usemtl socket");
            } else if (socket && line.startsWith("f ")) {
                var face = line.split(" ");
                int hatch = 0;
                for (int i = 1; i < face.length; i++) {
                    var p = points.get(Integer.parseInt(face[i].split("/")[0]) - 1);
                    if (i == 1) hatch = Math.round(p.x);
                    assertEquals(.293, Math.hypot(p.x - hatch, p.y + .5), .0001);
                    assertTrue(p.z < -6.48f);
                }
                ports.add(hatch);
            }
        }
        assertEquals(java.util.Set.of(-5, -4, -3, -2, -1, 1, 2, 3, 4, 5), ports);
    }
}
