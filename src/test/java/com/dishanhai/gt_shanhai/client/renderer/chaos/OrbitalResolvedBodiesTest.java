package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.client.renderer.blackhole.KerrGeometry;
import com.dishanhai.gt_shanhai.client.renderer.blackhole.KerrThinDisk;
import org.joml.Vector3f;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;

import static org.junit.jupiter.api.Assertions.*;

class OrbitalResolvedBodiesTest {
    @Test
    void companionsUseTheirHostClockAndPericentresClearTheStar() {
        var seen=EnumSet.noneOf(OrbitalPlanetarySystems.Kind.class);
        for(long seed:new long[]{-9049056397827770569L,439661,439663}) {
            var scene=new OrbitalCosmicScene(seed);
            var systems=OrbitalPlanetarySystems.create(seed,scene,OrbitalStellarBody.select(seed,scene));
            assertTrue(systems.planets().size()<=6);
            for(var planet:systems.planets()) {
                seen.add(planet.kind());
                float near=planet.orbit().semimajor()*(1-planet.orbit().eccentricity());
                assertTrue(near>planet.host().radius()+2.18f*planet.radius());
                assertTrue(planet.position(23).distance(planet.position(18_023))<.0002f);
                assertEquals(1,planet.sunlight(23).length(),.0001f);
            }
            var binary=systems.binary();
            assertNotNull(binary);
            var barycenter=binary.primary(32).lerp(binary.companion(32),binary.massRatio());
            assertTrue(barycenter.distance(binary.host().position(32,new Vector3f()))<.0001f);
            for(var event:systems.events()) assertEquals(.079f,event.stage(event.timeAt(.079f)),.0001f);
        }
        assertEquals(EnumSet.allOf(OrbitalPlanetarySystems.Kind.class),seen);
    }
    @Test
    void genesisFollowsExistingClustersAndRepeatsOnThePresentationClock() {
        long seed=-9049056397827770569L;
        float radius=OrbitalCosmicScene.RADIUS;
        var scene=new OrbitalCosmicScene(seed);
        var core=OrbitalPrimordialCore.fromSeed(seed,radius);
        var network=new OrbitalGenesisNetwork(scene,core);
        assertTrue(network.nodes.stream().filter(n->n.degree()>1 && n.distance()>0).count()>4);
        assertTrue(network.nodes.stream().allMatch(n->scene.network.stream()
                .anyMatch(link->link.start().equals(n.position())||link.end().equals(n.position()))));
        assertTrue(network.spans.stream().allMatch(s->s.a().length()<=radius && s.b().length()<=radius));
        for (float time:new float[]{0,16,39,99,475})
            assertEquals(OrbitalGenesisNetwork.waveDistance(time,core.phase()),
                    OrbitalGenesisNetwork.waveDistance(time+18_000,core.phase()),.00001f);
        for(var n:network.nodes) {
            var z=OrbitalGenesisNetwork.zones(n.position(),radius,core.phase());
            assertEquals(1,z.horizon()+z.ejecta()+z.formation()+z.mature()+z.deep(),.00001f);
            assertTrue(z.formation()>=0 && z.ejecta()>=0 && z.mature()>=0);
        }
        assertEquals(1,OrbitalGenesisNetwork.pulse(3,3));
        assertEquals(0,OrbitalGenesisNetwork.pulse(3,30));
    }
    @Test
    void resolvedNebulaMorphologyBelongsToTheSameBodyAtEveryDistance() {
        var seen=EnumSet.noneOf(OrbitalNebulaDetail.Shape.class);
        for(long seed:new long[]{-9049056397827770569L,439661L,439664L}) {
            var scene=new OrbitalCosmicScene(seed);
            for(var body:scene.nebulae) {
                var cloud=OrbitalNebulaDetail.from(seed,body);
                assertSame(body,cloud.body());
                assertEquals(cloud,OrbitalNebulaDetail.from(seed,body));
                seen.add(cloud.shape());
            }
        }
        assertEquals(EnumSet.allOf(OrbitalNebulaDetail.Shape.class),seen);
    }

    @Test
    void detailBudgetIsSharedByAllEligibleSitesAndNearestGetsTheRemainder() {
        for (int lod = 0; lod <= 4; lod++) {
            int limit = OrbitalCelestialSelection.frameLimit(lod, false);
            for (int sites = 1; sites <= 29; sites++) {
                int sum = 0, previous = Integer.MAX_VALUE;
                for (int rank = 0; rank < sites; rank++) {
                    int slots = OrbitalCelestialSelection.siteShare(limit, rank, sites);
                    assertTrue(slots >= 0 && slots <= previous);
                    sum += slots;
                    previous = slots;
                }
                assertEquals(limit, sum);
            }
        }
        assertEquals(0, OrbitalCelestialSelection.frameLimit(4, false));
        assertEquals(0, OrbitalCelestialSelection.siteShare(8, 0, 0));
        assertTrue(OrbitalCelestialSelection.samples(2, false, 250) < OrbitalCelestialSelection.samples(2, false, 20));
    }

    @Test
    void familyOptOutsLeaveTheCoarseFieldAvailable() {
        var off = new com.dishanhai.gt_shanhai.config.OrbitalClientConfig.CosmicQuality(
                1, true, 0, 0, true, 1, 1, 1, 1, false, 1);
        assertFalse(OrbitalCelestialSelection.enabled(new OrbitalCelestialSelection.Compact(null, null), off, 0));
        assertFalse(OrbitalCelestialSelection.enabled(new OrbitalCelestialSelection.Cloud(null, new Vector3f(), 1), off, 0));
        var lens = new OrbitalPlanetarySystems.Event(OrbitalPlanetarySystems.Phenomenon.CLUSTER_LENS,
                new Vector3f(), 1, new Vector3f(0,1,0), 0, 1);
        var subject = new OrbitalCelestialSelection.Event(lens);
        assertFalse(OrbitalCelestialSelection.enabled(subject, off, 0));
        assertTrue(OrbitalCelestialSelection.enabled(subject, off, .4f));
        assertTrue(OrbitalCelestialSelection.enabled(new OrbitalCelestialSelection.Planet(null), off, 0));
    }

    @Test
    void zeroSlotsOrUnavailableShaderDiscardLastFramesSelection() {
        long seed = -9049056397827770569L;
        var scene = new OrbitalCosmicScene(seed);
        var selection = new OrbitalCelestialSelection(seed, scene);
        var view = new Matrix4f().lookAt(0, 0, 60, 0, 0, 0, 0, 1, 0);
        var projection = new Matrix4f().perspective((float)Math.toRadians(70), 1.6f, .05f, 700);
        assertTrue(selection.select(view, projection, 510, 0, 7, true, true, scene.primaryNebulaCount) > 0);
        assertEquals(0, selection.select(view, projection, 510, 0, 0, true, true, scene.primaryNebulaCount));
        assertEquals(0, selection.count());
        assertEquals(0, selection.select(view, projection, 510, 0, 7, true, true, scene.primaryNebulaCount, s -> false));
        assertEquals(0, selection.count());
    }

    @Test
    void cameraRankingPreservesIdentitySilhouetteAndFarToNearOrder() {
        long seed = -9049056397827770569L;
        var scene = new OrbitalCosmicScene(seed);
        var selection = new OrbitalCelestialSelection(seed, scene);
        var projection = new Matrix4f().perspective((float)Math.toRadians(70), 1.6f, .05f, 700);
        var view = new Matrix4f().lookAt(0, 0, 60, 0, 0, 0, 0, 1, 0);
        int count = selection.select(view, projection, 510, 0, 7, true, true, scene.primaryNebulaCount);
        assertTrue(count > 0 && count <= 7);
        int[] ids = new int[count];
        for (int i = 0; i < count; i++) {
            var s = selection.visible[i];
            ids[i] = s.id;
            assertTrue(s.opacity >= 0 && s.opacity <= 1);
            if (i > 0) assertTrue(selection.visible[i-1].depth >= s.depth);
        }
        assertEquals(count, selection.select(view, projection, 510, 18_000, 7, true, true, scene.primaryNebulaCount));
        for (int i = 0; i < count; i++) assertEquals(ids[i], selection.visible[i].id);
        view.identity().lookAt(0, 0, 60, 0, 0, 61, 0, 1, 0);
        assertEquals(0, selection.select(view, projection, 510, 0, 7, true, true, scene.primaryNebulaCount));
        var star = selection.stars.getFirst();
        var at = star.position(0, new Vector3f());
        view.identity().lookAt(at.x, at.y, at.z + 2.4f * star.radius(), at.x, at.y, at.z, 0, 1, 0);
        var n = selection.select(view, projection, 510, 0, 4, true, true, scene.primaryNebulaCount);
        assertTrue(java.util.Arrays.stream(selection.visible, 0, n).anyMatch(s -> s.point == 0 && s.opacity > .9f));
    }

    @Test
    void compactDiskSharesTheInstallationGeometryAndThermalBoundary() {
        var disk=OrbitalCompactBody.Disk.create(.84f);
        var geometry=new KerrGeometry(disk.spin());
        assertEquals(geometry.isco(1),disk.inner(),.00001);
        assertEquals(geometry.outerHorizon(),disk.horizon(),.00001);
        assertTrue(disk.progradeImpact()>0 && disk.retrogradeImpact()<0);
        assertEquals(0,disk.sqrtFlux()[0]);
        assertArrayEquals(KerrThinDisk.sample(geometry,1,disk.outer()),disk.sqrtFlux());
        for(float sample:disk.sqrtFlux()) assertTrue(Float.isFinite(sample) && sample>=0 && sample<=disk.peak());
    }

    @Test
    void opticalCoreKeepsItsIdentityAtDifferentPhysicalScales() {
        for (long seed=-16; seed<=16; seed++) {
            var core=OrbitalPrimordialCore.fromSeed(seed,22.25f);
            var larger=OrbitalPrimordialCore.fromSeed(seed,44.5f);
            assertEquals(new Vector3f(),core.center());
            assertEquals(core,OrbitalPrimordialCore.fromSeed(seed,22.25f));
            assertEquals(2*core.radius(),larger.radius(),.00001f);
            assertEquals(core.axisX(),larger.axisX());
            assertEquals(core.axisY(),larger.axisY());
            assertEquals(core.axisZ(),larger.axisZ());
            assertEquals(1,new Vector3f(core.axisX(),core.axisY(),core.axisZ()).length(),.00001f);
            assertTrue(core.radius()>=22.25f*.08f && core.radius()<=22.25f*.14f);
            assertTrue(core.radius()*2.95f>=22.25f*.2f && core.radius()*2.95f<=22.25f*.35f);
        }
    }

    @Test
    void resolvedStarsKeepTheirCatalogueAndOrbitAcrossReloadAndClockWrap() {
        for (long seed : new long[]{-9049056397827770569L, 439661L, 439662L}) {
            var scene=new OrbitalCosmicScene(seed);
            var first=OrbitalStellarBody.select(seed,scene);
            assertEquals(first,OrbitalStellarBody.select(seed,scene));
            var kinds=EnumSet.noneOf(OrbitalStellarBody.Kind.class);
            for (var star:first) {
                kinds.add(star.kind());
                assertEquals(OrbitalCelestialBody.Family.STELLAR,star.family());
                assertEquals(star.center(),star.position(0,new Vector3f()));
                assertTrue(star.center().distance(star.position(18_000,new Vector3f()))<.00003f);
                assertEquals(star.center().distance(star.host().center()),
                        star.position(199.3f,new Vector3f()).distance(star.host().center()),.00003f);
            }
            assertEquals(EnumSet.allOf(OrbitalStellarBody.Kind.class),kinds);
        }
    }
}
