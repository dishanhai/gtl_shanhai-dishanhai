// Author: dishanhai
package com.dishanhai.gt_shanhai.common.machine.chaos;

import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalEffectTopology.Kind;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OrbitalEffectTopologyTest {
    private final OrbitalEffectTopology topology = OrbitalEffectTopology.get();

    @Test
    void loadsActualDevicesAndDoesNotBridgeDisconnections() {
        assertEquals(6, topology.anchors(Kind.ENERGY_EXTRACTION_PORT).size());
        assertEquals(8, topology.anchors(Kind.DYSON_NODE_CENTER).size());
        assertEquals(24, topology.anchors(Kind.DYSON_SHELL_SURFACE).size());
        assertEquals(32, topology.anchors(Kind.COMPUTE_CLUSTER).size());
        assertEquals(16, topology.anchors(Kind.MATTER_CAPTURE_STAGE).size());
        assertTrue(topology.anchors(Kind.DYSON_NODE_CENTER).stream().noneMatch(OrbitalEffectTopology.Anchor::powered));
        assertTrue(topology.anchors(Kind.DYSON_SHELL_SURFACE).stream().noneMatch(OrbitalEffectTopology.Anchor::powered));
        assertEquals(List.of(new OrbitalEffectTopology.Port(Kind.DATA_BUS_SEGMENT, new BlockPos(0, 38, 0), Direction.SOUTH)),
                topology.anchors(Kind.CONTROLLER).getFirst().ports());
        assertTrue(topology.paths(Kind.DATA_BUS_SEGMENT).stream().anyMatch(path -> path.powered()
                && path.source().equals("facility_relay") && path.target().equals("controller")));
        assertTrue(topology.paths(Kind.ENERGY_DUCT_SEGMENT).stream()
                .anyMatch(path -> path.powered() && path.source().startsWith("extractor_")));
        assertTrue(topology.paths(Kind.ENERGY_DUCT_SEGMENT).stream()
                .anyMatch(path -> !path.powered() && path.target().startsWith("node_")));
        assertFalse(topology.surfaces(Kind.DYSON_SHELL_SURFACE).isEmpty());
        assertFalse(topology.surfaces(Kind.EXPANSION_RING_PATH).isEmpty());
        assertTrue(topology.surfaces(Kind.EXPANSION_RING_PATH).stream()
                .allMatch(surface -> surface.index() == 2 && surface.material().equals("ring_joint")));
        assertEquals(4, topology.paths(Kind.MATTER_DUCT_SEGMENT).stream().map(path -> path.lane()).distinct().count());
        assertTrue(topology.paths(Kind.MATTER_DUCT_SEGMENT).stream().anyMatch(path -> path.powered()
                && path.source().equals("capture_0") && path.target().equals("facility_samples")));
    }

    @Test
    void samplesAlongTheActualAirCorridorAndStopsAtTheBracing() {
        for (var path : topology.paths(Kind.MATTER_CAPTURE_INTAKE)) {
            var normal = path.normal();
            assertEquals(172, path.sample(0).dot(normal), 1e-6);
            assertEquals(111.502, path.sample(path.length()).dot(normal), 1e-6);
            assertEquals(0, path.clearance(path.length()), 1e-6);
            assertTrue(path.clearance(0) > path.clearance(path.length() * 0.8));
            assertEquals(0, path.nextSampleDistance(1, false), 1e-6);
            assertEquals(1, path.nextSampleDistance(.25, true), 1e-6);
            assertEquals(2, path.nextSampleDistance(1, true), 1e-6);
            assertEquals(path.length(), path.nextSampleDistance(path.length(), true), 1e-6);

            Vector3f scratch = new Vector3f();
            path.sample(path.length() * 0.37, scratch);
            var sample = path.sample(path.length() * 0.37);
            assertEquals(sample.x, scratch.x, 1e-5);
            assertEquals(sample.y, scratch.y, 1e-5);
            assertEquals(sample.z, scratch.z, 1e-5);
        }
        for (var path : topology.paths(Kind.ENERGY_EXTRACTION_PORT)) {
            assertEquals(22.5, path.sample(0).dot(path.normal()), 1e-6);
            assertEquals(23.498, path.sample(path.length()).dot(path.normal()), 1e-6);
        }
    }

    @Test
    void appliesMinecraftPlacementToCoordinatesDirectionsAndBounds() {
        var placement = new OrbitalEffectTopology.Placement(new BlockPos(1000, 72, -2000),
                Rotation.CLOCKWISE_90, Mirror.FRONT_BACK);
        assertEquals(new Vec3(-3, 1, -4), placement.direction(new Vec3(4, 1, 3)));
        assertEquals(new Vec3(997.5, 73.5, -2003.5), placement.toWorld(new Vec3(4, 1, 3)));
        var bounds = placement.toWorld(new AABB(-1, -2, -3, 4, 5, 6));
        assertEquals(new AABB(994.5, 70.5, -2003.5, 1003.5, 77.5, -1998.5), bounds);
    }
}
