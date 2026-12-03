package com.dishanhai.gt_shanhai.common.machine.starlifter;

import com.github.weisj.jsvg.parser.LoaderContext;
import com.github.weisj.jsvg.parser.SVGLoader;
import com.github.weisj.jsvg.parser.resources.ResourcePolicy;
import com.github.weisj.jsvg.view.ViewBox;
import com.google.gson.JsonParser;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class StellarResearchWorkspaceTest {
    @Test
    void defaultTechnologiesHaveRenderedVectorTilesAndBilingualProfiles() throws Exception {
        var assets = Path.of("src/main/resources/assets/gt_shanhai");
        var definitions = JsonParser.parseString(Files.readString(Path.of(
                "src/main/resources/data/gt_shanhai/star_lifter/evolution.json"))).getAsJsonObject().getAsJsonObject("technologies");
        var icons = assets.resolve("textures/gui/star_lifter");
        var ids = Files.readAllLines(icons.resolve("research_icons.txt"));
        assertTrue(ids.containsAll(definitions.keySet()));
        assertEquals(ids.size(), new java.util.HashSet<>(ids).size());
        for (String locale : List.of("en_us", "zh_cn")) {
            var entries = JsonParser.parseReader(new StringReader(Files.readString(assets.resolve("lang/" + locale + ".json")))).getAsJsonObject();
            for (String id : definitions.keySet()) {
                assertTrue(entries.has("gt_shanhai.star_lifter.terminal.evolution.tech_description." + id), id);
            }
            assertEquals("UUHI", entries.get("gt_shanhai.uuhi.short").getAsString());
            if (locale.equals("en_us")) {
                assertEquals(entries.get("gt_shanhai.uuhi.name").getAsString(),
                        entries.get("gt_shanhai.star_lifter.jade.boot.wordmark").getAsString());
            } else {
                assertEquals("寰宇联合重工", entries.get("gt_shanhai.uuhi.name").getAsString());
            }
            assertFalse(entries.has("gt_shanhai.cuhi.name"));
        }
        assertVectorTiles(icons, "research_icons", 8, 1);
        assertTrue(Files.readAllLines(icons.resolve("research_schematics.txt"))
                .containsAll(List.of("basic_parallel", "stellar_extraction", "energy_coupling", "spectral_analysis",
                        "curvature_computing", "ring_synchronization", "reserve_prospecting", "stellar_core_matrix",
                        "core_deconstruction", "multi_star_network", "singularity_engineering")));
        assertVectorTiles(icons, "research_schematics", 4, 2);
    }

    private static void assertVectorTiles(Path icons, String sheet, int columns, int ratio) throws Exception {
        var ids = Files.readAllLines(icons.resolve(sheet + ".txt"));
        var context = LoaderContext.builder().externalResourcePolicy(ResourcePolicy.DENY_ALL).build();
        try (var stream = Files.newInputStream(icons.resolve(sheet + ".svg"))) {
            var svg = new SVGLoader().load(stream, null, context);
            assertNotNull(svg);
            for (int tile : new int[]{64, 256}) {
                int height = tile / ratio;
                var image = new BufferedImage(tile * columns, ((ids.size() + columns - 1) / columns) * height,
                        BufferedImage.TYPE_INT_ARGB);
                var graphics = image.createGraphics();
                try {
                    svg.render(null, graphics, new ViewBox(0, 0, image.getWidth(), image.getHeight()));
                } finally {
                    graphics.dispose();
                }
                for (int id = 0; id < ids.size(); id++) {
                    int pixels = 0;
                    for (int y = 0; y < height; y++) for (int x = 0; x < tile; x++) {
                        if ((image.getRGB((id % columns) * tile + x, (id / columns) * height + y) >>> 24) > 0) pixels++;
                    }
                    assertTrue(pixels > tile, "Empty or clipped tile " + sheet + "/" + ids.get(id));
                }
            }
        }
    }

    @Test
    void dependencyViewKeepsDefinitionsAndPlacesEveryParentBeforeItsChild() {
        var stellar = new StellarResearchGraph(technologyGraph(500));
        var engineering = stellar.project(StellarResearchGraph.View.ENGINEERING);
        var edges = new ArrayList<StellarResearchGraph.Edge>();
        engineering.visibleEdges(engineering.getBounds(), edges);
        assertEquals(stellar.getNodes().size() - 1, edges.size());
        for (var edge : edges) {
            assertTrue(edge.getFrom().getX() < edge.getTo().getX());
            assertSame(stellar.getById().get(edge.getTo().getId()).getDefinition(), edge.getTo().getDefinition());
            assertEquals(edge.getX()[0], edge.sample(edge.getX(), 0), 1e-9);
            assertEquals(edge.getY()[edge.getY().length - 1], edge.sample(edge.getY(), 1), 1e-9);
            double previous = -1;
            for (int i = 0; i <= 10; i++) {
                var position = edge.position(i / 10.0);
                assertTrue(position > previous);
                previous = position;
            }
        }
        assertSame(engineering, stellar.project(StellarResearchGraph.View.ENGINEERING));
        assertSame(stellar, engineering.project(StellarResearchGraph.View.STELLAR));
    }

    @Test
    void shippedStageRouteHasFifteenStagesAndSpacedPromotionGates() throws Exception {
        var source = Path.of("src/main/resources/data/gt_shanhai/star_lifter/evolution.json");
        StellarEvolutionRules rules;
        try (var reader = Files.newBufferedReader(source)) {
            rules = StellarEvolutionConfig.parse(JsonParser.parseReader(reader).getAsJsonObject());
        }
        var graph = new StellarResearchGraph(StellarEvolutionTerminalData.graph(rules));
        assertEquals(67, graph.getNodes().stream().filter(node -> !node.getEngineeringNode()).count());
        assertEquals(67 + rules.engineering().getNodes().size(), graph.getNodes().size());
        var route = graph.project(StellarResearchGraph.View.ROUTE);
        assertEquals(15, route.getStages().size());
        for (var node : graph.getNodes()) for (var other : graph.getNodes()) {
            if (node != other) assertFalse(node.getBounds().overlaps(other.getBounds()), node.getId() + " / " + other.getId());
        }
        for (int milestone : List.of(4, 8, 12)) {
            var gate = route.getStages().get(milestone);
            assertEquals(milestone / 4 + 1, gate.getTier());
            assertEquals(milestone, route.getById().get(gate.getPrerequisite()).getPromotes());
        }
        assertEquals(Long.MAX_VALUE, route.getStages().getLast().getCapacity());
        assertEquals(14, graph.getOmega().getPromotes());
    }

    @Test
    void layoutIsDeterministicAndCullingKeepsTheSameNodesAndEdgesAtEachScale() {
        for (int count : new int[] {100, 500, 1000, 5000, 10000}) {
            var source = technologyGraph(count);
            var start = System.nanoTime();
            var graph = new StellarResearchGraph(source);
            var layoutMs = (System.nanoTime() - start) / 1_000_000.0;
            var repeated = new StellarResearchGraph(source);
            assertEquals(count, graph.getNodes().size());
            var nodes = new ArrayList<StellarResearchGraph.Node>();
            var edges = new ArrayList<StellarResearchGraph.Edge>();
            var whole = new ArrayList<StellarResearchGraph.Edge>();
            graph.visibleEdges(graph.getBounds(), whole);
            assertEquals(count - 1, whole.size());
            var locations = new java.util.HashSet<List<Double>>();
            for (var node : graph.getNodes()) {
                assertEquals(repeated.getById().get(node.getId()).getX(), node.getX());
                assertEquals(repeated.getById().get(node.getId()).getY(), node.getY());
                assertTrue(locations.add(List.of(node.getX(), node.getY())), node.getId());
            }
            var local = graph.getById().get("research_" + (count / 2));
            var view = local.getBounds().expand(65);
            graph.visibleNodes(view, nodes);
            graph.visibleEdges(view, edges);
            assertTrue(nodes.contains(local));
            assertEquals(graph.getNodes().stream().filter(node -> node.getBounds().overlaps(view)).count(), nodes.size());
            assertEquals(whole.stream().filter(edge -> edge.getBounds().overlaps(view)).count(), edges.size());
            assertTrue(nodes.size() < count);
            long[] measured = new long[200];
            for (int i = 0; i < measured.length; i++) {
                var region = graph.getNodes().get(i % count).getBounds().expand(65 + i % 4 * 45);
                start = System.nanoTime();
                graph.visibleNodes(region, nodes);
                graph.visibleEdges(region, edges);
                measured[i] = System.nanoTime() - start;
            }
            java.util.Arrays.sort(measured);
            System.out.printf(java.util.Locale.ROOT,
                    "nodes=%d layout_ms=%.3f viewport_query_us p50=%.2f p95=%.2f p99=%.2f%n",
                    count, layoutMs, measured[99] / 1000.0, measured[189] / 1000.0, measured[197] / 1000.0);
        }
    }

    @Test
    void cameraZoomPreservesPointerAnchorAndEscapeRestoresDragAcrossViewportSizes() {
        var camera = new StellarResearchCamera();
        var view = new ResearchArea(10, 40, 470, 310);
        var pointerX = 355;
        var pointerY = 104;
        var worldX = camera.worldX(view, pointerX);
        var worldY = camera.worldY(view, pointerY);
        camera.zoom(view, pointerX, pointerY, 3, false);
        camera.advance(1000, false);
        camera.advance(1045, false);
        assertEquals(worldX, camera.worldX(view, pointerX), 1e-9);
        assertEquals(worldY, camera.worldY(view, pointerY), 1e-9);
        var before = camera.getPose();
        camera.begin(1080);
        camera.drag(95, -76, 1110);
        assertNotEquals(before, camera.getPose());
        assertTrue(camera.cancel());
        assertEquals(before, camera.getPose());
        var resized = new ResearchArea(6, 45, 1200, 622);
        assertEquals(before.getX(), camera.worldX(resized, resized.getCx()), 1e-9);
        assertEquals(before.getY(), camera.worldY(resized, resized.getCy()), 1e-9);
    }

    @Test
    void exactBalanceAndGraphIdentitySurviveResearchSnapshotChanges() {
        var canvas = new StellarResearchCanvas();
        var source = technologyGraph(8);
        var state = new CompoundTag();
        var research = new CompoundTag();
        var levels = new CompoundTag();
        research.put("levels", levels);
        state.putString("research", "9223372036854775806");
        canvas.initialize(source, "research_0");
        canvas.refresh(state, research);
        var graph = canvas.getGraph();
        assertEquals("points", canvas.selection().getStatus());
        assertTrue(canvas.getCamera().getPose().getScale() >= 1.0);
        assertEquals("1", canvas.selection().getMissing().toString());
        state = state.copy();
        state.putString("research", "9223372036854775807");
        canvas.initialize(source, "research_0");
        canvas.refresh(state, research);
        assertSame(graph, canvas.getGraph());
        assertEquals("available", canvas.selection().getStatus());
        assertEquals(1, canvas.selection().getMaximum());
        assertEquals("9223372036854775807", canvas.selection().getCost().toString());
    }

    private static CompoundTag technologyGraph(int count) {
        var root = new CompoundTag();
        var nodes = new ListTag();
        var effects = List.of("parallel", "energy", "yield", "research", "transfer", "synergy", "network");
        for (int i = 0; i < count; i++) {
            var node = new CompoundTag();
            node.putString("id", "research_" + i);
            node.putInt("stage", i / effects.size() % 15);
            node.putInt("tier", i / effects.size() % 15 / 4 + 1);
            node.putString("base", "9223372036854775807");
            node.putInt("bonus", 2);
            node.putString("effect", effects.get(i % effects.size()));
            var prerequisites = new ListTag();
            if (i > 0) prerequisites.add(StringTag.valueOf("research_" + ((i * 73 ^ (i >>> 2) * 37) % i)));
            node.put("dependencies", prerequisites);
            nodes.add(node);
        }
        root.put("nodes", nodes);
        return root;
    }
}
