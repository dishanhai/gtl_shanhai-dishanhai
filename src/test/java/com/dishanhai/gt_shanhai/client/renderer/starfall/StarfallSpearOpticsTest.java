package com.dishanhai.gt_shanhai.client.renderer.starfall;

import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallSpearLayout;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.core.Direction;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

import static com.dishanhai.gt_shanhai.client.renderer.starfall.StarfallSpearOptics.frame;
import static com.dishanhai.gt_shanhai.common.machine.starfall.StarfallSpearLayout.*;
import static org.junit.jupiter.api.Assertions.*;

class StarfallSpearOpticsTest {
    @Test
    void pulseMatchesServerTimelineAndReducedMotionHasNoFlashOrSpin() {
        long start = 4_000_000_000L;
        assertEquals(0, frame(start, 0, start, false).charge());
        assertEquals(.5f, frame(start + 10, 0, start, false).charge());
        assertEquals(0, frame(start + 20, 0, start, false).beam());
        assertEquals(0, frame(start + 20, 0, start, false).transit());
        assertEquals(.55f, frame(start + 25, .5f, start, false).transit(), 1e-6f);
        assertEquals(1, frame(start + 30, 0, start, false).transit());
        assertEquals(1, frame(start + 21, 0, start, true).transit());
        assertEquals(1, frame(start + 23, 0, start, false).beam());
        assertEquals(0, frame(start + 30, 0, start, false).flash());
        assertTrue(frame(start + 31, 0, start, false).flash() > .9f);
        assertEquals(0, frame(start + 40, 0, start, false).flash());
        assertEquals(.5f, frame(start + 94, 0, start, false).beam(), 1e-6f);
        for (int age = -1; age <= 101; age++) {
            var reduced = frame(start + age, .5f, start, true);
            assertEquals(0, reduced.time());
            assertEquals(0, reduced.flash());
            assertTrue(reduced.beam() >= 0 && reduced.beam() <= .74f);
            if (age < 0 || age >= 100) {
                assertEquals(frame(start + age, .5f, -1, false), frame(start + age, .5f, start, false));
                assertEquals(0, reduced.beam());
                assertEquals(0, reduced.charge());
            }
        }
        var idle = frame(100, .25f, -1, false);
        var plasmaLoop = frame(4900, .25f, -1, false);
        assertEquals(idle.time(), plasmaLoop.time());
        assertNotEquals(idle.focus(), plasmaLoop.focus());
        assertEquals(idle, frame(100 + 4800L * 499, .25f, -1, false));
    }

    @Test
    void spectralTransferKeepsTheOriginalOTypeAndWarmsTowardsM() {
        var demo = frame(100, 0, -1, false);
        assertEquals(new StarfallSpearOptics.Tint(0, 0, 0), demo.tint());
        assertEquals(demo, frame(100, 0, -1, false, -1, 1000, 0, null));
        assertEquals(demo, frame(100, 0, -1, false, 7, 1000, 6, null));
        float previous = -1;
        for (int i = 0; i < 7; i++) {
            var idle = frame(100, 0, -1, false, i, 0, 0, null);
            var tint = idle.tint();
            assertTrue(tint.red() - tint.blue() > previous);
            previous = tint.red() - tint.blue();
            assertEquals(tint, frame(100, 0, 69, false, i, 1000, 5, null).tint());
            assertEquals(0, idle.flux());
            assertEquals(0, idle.advance());
        }
    }

    @Test
    void chargePowersTheStabiliserThenThreePairsWithoutOpeningTheGate() {
        for (int permille = 0; permille <= 1000; permille++) {
            var state = frame(900, .5f, -1, false, 5, permille, 1, null);
            assertEquals(permille / 1000f, state.flux());
            assertEquals(0, state.charge());
            assertEquals(0, state.beam());
            assertEquals(0, state.transit());
            assertEquals(0, state.flash());
            for (int i = 0; i < 4; i++) {
                if (permille <= i * 250) assertEquals(0, state.bank(i));
                else if (permille >= (i + 1) * 250) assertEquals(1, state.bank(i));
                else assertTrue(state.bank(i) > 0 && state.bank(i) < 1);
            }
        }
        assertEquals(0, frame(200, 0, -1, false, 5, -10, 2, null).flux());
        assertEquals(1, frame(200, 0, -1, false, 5, 1050, 3, null).flux());
    }

    @Test
    void ignitionCarriesStoredEnergyThroughThePulseAndFadesOnce() {
        for (int age = 0; age < 100; age++) {
            for (boolean reduced : new boolean[]{true, false}) {
                var demo = frame(100 + age, 0, 100, reduced);
                var shot = frame(100 + age, 0, 100, reduced, 6, 1000, 5, null);
                assertEquals(demo.beam(), shot.beam());
                assertEquals(demo.flash(), shot.flash());
                assertEquals(demo.transit(), shot.transit());
                assertEquals(0, shot.advance());
                float expected = age < 20 ? (reduced ? .56f : 1) : demo.charge();
                assertEquals(expected, shot.flux());
                for (int i = 0; i < 4; i++) assertEquals(expected, shot.bank(i));
            }
        }
        assertEquals(frame(200, 0, -1, false, 6, 0, 0, null),
                frame(200, 0, 100, false, 6, 0, 0, null));
    }

    @Test
    void orbitalMotionInterpolatesPaidStepsAcrossClockWrapAndStopsOnReducedMotion() {
        var rotor = new StarfallSpearOptics.Rotor();
        assertEquals(.49f, rotor.sample(4780, .49f));
        assertEquals(.49f, rotor.sample(4826, .5f));
        assertEquals(.495f, rotor.sample(4849, .5f), 1e-6f);
        assertEquals(.5f, rotor.sample(4872, .5f));
        assertEquals(.5f, rotor.sample(6000, .5f));
        assertEquals(Math.PI / 2, frame(6000, 0, -1, false, 5, 500, 1, rotor).advance(), 1e-6);
        var still = frame(6000, 0, -1, true, 5, 500, 1, rotor);
        assertEquals(0, still.time());
        assertEquals(0, still.advance());
        assertEquals(.28f, still.flux());
        assertEquals(.56f, still.bank(1));
        assertEquals(0, still.bank(2));
        assertEquals(0, rotor.sample(6010, 0));
        assertEquals(.6f, rotor.sample(20, .6f));
    }

    @ParameterizedTest
    @EnumSource(value = Direction.class, names = {"NORTH", "SOUTH", "WEST", "EAST"})
    void originGateAndMainTipTrackTheRotatedConstruction(Direction front) {
        Matrix4f pose = new Matrix4f().translation(8, 11, -4);
        var model = StarfallSpearRenderer.model(pose, front);
        var back = front.getOpposite();
        var right = front.getClockWise();
        for (float x : new float[]{-36.955f, 0, FOCUS, SECONDARY, GATE}) {
            var p = model.transformPosition(new Vector3f(x, 0, 0));
            assertEquals(8.5 + back.getStepX() * CENTER_Z + right.getStepX() * x * SCALE, p.x, .0001);
            assertEquals(11.5 + CENTER_Y, p.y, .0001);
            assertEquals(-3.5 + back.getStepZ() * CENTER_Z + right.getStepZ() * x * SCALE, p.z, .0001);
        }
        assertEquals(new Matrix4f().translation(8, 11, -4), pose);
        assertTrue(StarfallSpearShell.VIEW_DISTANCE > WIDTH);
    }

    @Test
    void allSevenJetsAlignWithTheAxesAndTheMainBeamEndsAtTheGate() {
        var out = new BufferBuilder(1024);
        out.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
        StarfallSpearOptics.emit(out);
        var data = out.end();
        try {
            assertEquals((7 + AXES.size() * 3) * 4, data.drawState().vertexCount());
            var view = data.vertexBuffer().order(ByteOrder.nativeOrder());
            for (int quad = 0; quad < 3 + AXES.size() * 2; quad++) {
                for (int corner = 0; corner < 4; corner++) {
                    var p = new Vector3f(view.getFloat(), view.getFloat(), view.getFloat());
                    int type = view.get() & 255;
                    view.get();
                    int bank = view.get();
                    view.get();
                    float u = view.getFloat(), v = view.getFloat();
                    assertEquals(corner == 0 || corner == 3 ? -1 : 1, u);
                    assertEquals(corner >= 2 ? 1 : type >= 4 ? 0 : -1, v);
                    if (quad < 3) {
                        assertEquals(quad == 2 ? 4 : quad, type);
                        assertEquals(new Vector3f(quad == 0 ? 0 : quad == 2 && corner < 2 ? 3 : GATE, 0, 0), p);
                    } else {
                        StarfallSpearLayout.Axis axis = AXES.get((quad - 3) / 2);
                        assertEquals((quad % 2 == 1 ? 2 : 5) + (axis.primary() ? 0 : 1), type);
                        assertEquals(StarfallSpearMesh.obeliskBank(axis), bank);
                        p.normalize();
                        assertEquals(axis.x(), p.x, 1e-5);
                        assertEquals(axis.y(), p.y, 1e-5);
                        assertEquals(axis.z(), p.z, 1e-5);
                    }
                }
            }
            int source = 7;
            for (int x : new int[] {FOCUS, SECONDARY, GATE}) {
                for (int corner = 0; corner < 4; corner++) {
                    assertEquals(x, view.getFloat());
                    assertEquals(0, view.getFloat());
                    assertEquals(0, view.getFloat());
                    assertEquals(source, view.get() & 255);
                    view.position(view.position() + 3);
                    assertEquals(corner == 0 || corner == 3 ? -1 : 1, view.getFloat());
                    assertEquals(corner < 2 ? -1 : 1, view.getFloat());
                }
                source++;
            }
            for (var axis : AXES) {
                for (int corner = 0; corner < 4; corner++) {
                    var p = new Vector3f(view.getFloat(), view.getFloat(), view.getFloat());
                    double d = corner < 2 ? (axis.primary() ? 15 : 12) : (axis.primary() ? 42.8 : 28.3);
                    assertEquals(d * axis.x(), p.x, 1e-5);
                    assertEquals(d * axis.y(), p.y, 1e-5);
                    assertEquals(d * axis.z(), p.z, 1e-5);
                    assertEquals(axis.primary() ? 10 : 11, view.get() & 255);
                    view.get();
                    assertEquals(StarfallSpearMesh.obeliskBank(axis), view.get());
                    view.get();
                    assertEquals(corner == 0 || corner == 3 ? -1 : 1, view.getFloat());
                    assertEquals(corner < 2 ? 0 : 1, view.getFloat());
                }
            }
            for (int corner = 0; corner < 4; corner++) {
                assertEquals(new Vector3f(), new Vector3f(view.getFloat(), view.getFloat(), view.getFloat()));
                assertEquals(12, view.get() & 255);
                view.position(view.position() + 3);
                assertEquals(corner == 0 || corner == 3 ? -1 : 1, view.getFloat());
                assertEquals(corner < 2 ? -1 : 1, view.getFloat());
            }
            assertFalse(view.hasRemaining());
        } finally {
            data.release();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"starfall_spear", "starfall_light"})
    void bothShaderProgramsDeclareTheirDrawInputs(String name) throws IOException {
        var root = Path.of("src/main/resources/assets/gt_shanhai/shaders/core");
        var json = JsonParser.parseString(Files.readString(root.resolve(name + ".json"))).getAsJsonObject();
        for (String key : new String[]{"vertex", "fragment"}) assertEquals("gt_shanhai:" + name, json.get(key).getAsString());
        var vertex = Files.readString(root.resolve(name + ".vsh"));
        var fragment = Files.readString(root.resolve(name + ".fsh"));
        assertTrue(vertex.startsWith("#version 150") && fragment.startsWith("#version 150"));
        var fields = new HashSet<String>();
        for (var entry : json.getAsJsonArray("uniforms")) {
            var value = entry.getAsJsonObject();
            var field = value.get("name").getAsString();
            assertTrue(fields.add(field));
            assertTrue(vertex.contains(" " + field + ";") || fragment.contains(" " + field + ";"));
            assertEquals(value.get("count").getAsInt(), value.getAsJsonArray("values").size());
        }
        boolean material = name.equals("starfall_spear");
        assertEquals(material ? Set.of("ModelViewMat", "ProjMat", "Pulse", "FocusPose", "Transit", "Ambient",
                        "StarFlux", "Banks", "OrbitAdvance")
                : Set.of("ModelViewMat", "ProjMat", "Pulse", "FocusPose", "Transit", "StarFlux", "Banks"), fields);
        assertEquals(material ? 1 : 0, json.getAsJsonArray("samplers").size());
    }
}
