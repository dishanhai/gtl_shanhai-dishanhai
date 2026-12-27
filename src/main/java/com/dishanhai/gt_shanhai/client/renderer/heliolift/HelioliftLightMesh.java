package com.dishanhai.gt_shanhai.client.renderer.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftBlocks;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.EnumMap;
import java.util.List;

import static com.dishanhai.gt_shanhai.client.renderer.heliolift.HelioliftOptics.*;

/** Reuse the same GPU geometry while game time animates the shader. No physical beam blocks. */
final class HelioliftLightMesh implements AutoCloseable {
    private record Lamp(int index, int role, Block block) {}

    private record Pattern(List<Lamp> lamps, List<Reflector> reflectors, int diameter, int gridSize) {}
    private static final EnumMap<HelioliftLayout.Tier, Pattern> PATTERNS = new EnumMap<>(HelioliftLayout.Tier.class);
    private static final int SECTORS = 48, BANDS = 12;
    private static final class Scratch {
        // O: 9,184 lamps + 624 corona quads, 96 bytes each. 1.20.1 allocates six bytes per unit.
        static final BufferBuilder BUILDER = new BufferBuilder(160 * 1024);
    }

    final HelioliftLayout layout;
    private final BlockPos center;
    private final Pattern pattern;
    private final BitSet lit = new BitSet();
    private final BitSet reflecting = new BitSet();
    private final BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();
    private final Block lens = HelioliftBlocks.get("flare");
    private VertexBuffer lights, jets;
    private long sampled = Long.MIN_VALUE;
    private int mask;

    HelioliftLightMesh(HelioliftLayout layout, BlockPos anchor) {
        this.layout = layout;
        center = anchor.subtract(layout.anchor());
        pattern = PATTERNS.computeIfAbsent(layout.tier(), ignored -> {
            var result = new ArrayList<Lamp>();
            int gridSize = 0;
            for (int i = 0; i < layout.size(); i++) {
                String material = layout.material(i);
                int role = role(material);
                if (role == GRID) gridSize++;
                if (role >= 0) result.add(new Lamp(i, role, HelioliftBlocks.get(material)));
            }
            return new Pattern(List.copyOf(result), reflectors(layout), diameter(layout), gridSize);
        });
    }

    private boolean available(ClientLevel world, BlockPos cell, Block expected) {
        probe.setWithOffset(center, cell);
        if (!world.isLoaded(probe)) return false;
        var state = world.getBlockState(probe);
        return expected == null ? state.isAir() && state.getFluidState().isEmpty() : state.is(expected);
    }

    void refresh(ClientLevel level) {
        long tick = level.getGameTime();
        if (sampled == tick) return;
        int next = channels(layout, p -> available(level, p, lens), p -> available(level, p, null));
        boolean jetsChanged = next != mask;
        mask = next;
        // Inspect only the small set of luminous sites, staggered over four ticks.
        // A missing client chunk counts as absent. Never request or ticket a chunk.
        boolean changed = false;
        var lamps = pattern.lamps();
        boolean all = sampled == Long.MIN_VALUE || tick < sampled || tick - sampled > 1;
        sampled = tick;
        int first = all ? 0 : (int) (tick & 3), step = all ? 1 : 4;
        for (int j = first; j < lamps.size(); j += step) {
            Lamp light = lamps.get(j);
            int i = light.index();
            probe.setWithOffset(center, layout.x(i), layout.y(i), layout.z(i));
            boolean now = level.isLoaded(probe) && level.getBlockState(probe).is(light.block());
            if (now == lit.get(j)) continue;
            lit.set(j, now);
            changed = true;
        }
        // Keep the much smaller beam buffer independent of the honeycomb. An interrupted
        // channel loses both illuminated collars immediately, even between lamp samples.
        var reflectors = pattern.reflectors();
        for (int j = first; j < reflectors.size(); j += step) {
            var reflector = reflectors.get(j);
            boolean present = available(level, reflector.cell(), lens);
            if (present == reflecting.get(j)) continue;
            reflecting.set(j, present);
            jetsChanged |= reflector.active(mask);
        }
        if (jetsChanged) jets = upload(jets, mask != 0, this::writeBeams);
        if (changed) lights = upload(lights, !lit.isEmpty(), this::writeLamps);
    }

    private static VertexBuffer upload(VertexBuffer buffer, boolean present,
                                       java.util.function.Consumer<BufferBuilder> write) {
        if (!present) {
            if (buffer != null) buffer.close();
            return null;
        }
        var vertices = Scratch.BUILDER;
        vertices.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
        write.accept(vertices);
        var data = vertices.end();
        if (buffer == null) buffer = new VertexBuffer(VertexBuffer.Usage.DYNAMIC);
        buffer.bind();
        try {
            buffer.upload(data);
        } finally {
            VertexBuffer.unbind();
        }
        return buffer;
    }

    private void writeLamps(BufferBuilder mesh) {
        int grid = 0;
        for (int j = lit.nextSetBit(0); j >= 0; j = lit.nextSetBit(j + 1)) {
            var lamp = pattern.lamps().get(j);
            if (lamp.role() == GRID) grid++;
            int i = lamp.index();
            sprite(mesh, lamp.role(), layout.x(i), layout.y(i), layout.z(i), 0, 0);
        }
        if (grid * 2 > pattern.gridSize()) {
            corona(mesh, pattern.diameter(), 255 * grid / pattern.gridSize());
        }
    }

    // The shader bends a unit disc over the visible cap and extends the last strip past
    // the tangent circle. Reuse the first angle at the seam, including its exact float bits.
    static void corona(BufferBuilder mesh, int diameter, int coverage) {
        for (int sector = 0; sector < SECTORS; sector++) {
            float a = (float) (Math.TAU * sector / SECTORS);
            float b = (float) (Math.TAU * ((sector + 1) % SECTORS) / SECTORS);
            for (int band = 0; band <= BANDS; band++) {
                float inner = (float) band / BANDS;
                float outer = band == BANDS ? 2f : (float) (band + 1) / BANDS;
                vertex(mesh, 0, 0, 0, CORONA, diameter, coverage, inner, a);
                vertex(mesh, 0, 0, 0, CORONA, diameter, coverage, outer, a);
                vertex(mesh, 0, 0, 0, CORONA, diameter, coverage, outer, b);
                vertex(mesh, 0, 0, 0, CORONA, diameter, coverage, inner, b);
            }
        }
    }

    private void writeBeams(BufferBuilder mesh) {
        for (int i = 0; i < layout.beams().size(); i++) {
            if ((mask & (1 << i)) == 0) continue;
            var beam = layout.beams().get(i);
            Vec3 a = beam.start(), b = beam.end();
            int length = Math.round((float) a.distanceTo(b) * 8);
            vertex(mesh, a.x, a.y, a.z, BEAM, i, length, 0, -1);
            vertex(mesh, b.x, b.y, b.z, BEAM, i, length, 1, -1);
            vertex(mesh, b.x, b.y, b.z, BEAM, i, length, 1, 1);
            vertex(mesh, a.x, a.y, a.z, BEAM, i, length, 0, 1);
            sprite(mesh, CONTACT, a.x, a.y, a.z, i, 0);
            sprite(mesh, CONTACT, b.x, b.y, b.z, i, 0);
        }
        var reflectors = pattern.reflectors();
        for (int i = reflecting.nextSetBit(0); i >= 0; i = reflecting.nextSetBit(i + 1)) {
            var reflector = reflectors.get(i);
            if (reflector.active(mask)) reflector.write(mesh);
        }
    }

    // Each collar consists of real flare blocks, some stepped diagonally. Project the light
    // onto their beam-facing sides, never onto the empty plane between neighbouring cubes.
    static List<Reflector> reflectors(HelioliftLayout layout) {
        var result = new ArrayList<Reflector>();
        for (int i = 0; i < layout.size(); i++) {
            if (!layout.material(i).equals("flare")) continue;
            var cell = new BlockPos(layout.x(i), layout.y(i), layout.z(i));
            var p = Vec3.atLowerCornerOf(cell);
            for (int channel = 0; channel < layout.beams().size(); channel++) {
                var path = layout.beams().get(channel);
                boolean source = p.distanceToSqr(path.start()) <= 9;
                if (!source && p.distanceToSqr(path.end()) > 9) continue;
                var direction = path.end().subtract(path.start()).normalize();
                result.add(new Reflector(cell, channel, source ? direction : direction.reverse()));
                break;
            }
        }
        return List.copyOf(result);
    }

    record Reflector(BlockPos cell, int channel, Vec3 axis) {
        private static final Vec3 X = new Vec3(1, 0, 0), Y = new Vec3(0, 1, 0), Z = new Vec3(0, 0, 1);

        boolean active(int mask) { return (mask & (1 << channel)) != 0; }

        void write(BufferBuilder mesh) {
            if (Math.abs(axis.x) > .001) face(mesh, X, Y, Z, axis.x);
            if (Math.abs(axis.y) > .001) face(mesh, Y, Z, X, axis.y);
            if (Math.abs(axis.z) > .001) face(mesh, Z, X, Y, axis.z);
        }

        private void face(BufferBuilder mesh, Vec3 normal, Vec3 u, Vec3 v, double incidence) {
            var middle = Vec3.atLowerCornerOf(cell).add(normal.scale(Math.copySign(.508, incidence)));
            var right = Math.abs(axis.y) > .99 ? X : Y;
            var up = axis.cross(right);
            int power = (int) Math.round(255 * Math.abs(incidence));
            var du = u.scale(.5);
            var dv = v.scale(.5);
            corner(mesh, middle.subtract(du).subtract(dv), right, up, power);
            corner(mesh, middle.add(du).subtract(dv), right, up, power);
            corner(mesh, middle.add(du).add(dv), right, up, power);
            corner(mesh, middle.subtract(du).add(dv), right, up, power);
        }

        private void corner(BufferBuilder mesh, Vec3 p, Vec3 right, Vec3 up, int power) {
            // All beam axes pass through the star, so their transverse origin is zero.
            vertex(mesh, p.x, p.y, p.z, REFLECTION, channel, power, (float) p.dot(right), (float) p.dot(up));
        }
    }

    private static void sprite(BufferBuilder mesh, int kind, double x, double y, double z, int channel, int value) {
        vertex(mesh, x, y, z, kind, channel, value, -1, -1);
        vertex(mesh, x, y, z, kind, channel, value,  1, -1);
        vertex(mesh, x, y, z, kind, channel, value,  1,  1);
        vertex(mesh, x, y, z, kind, channel, value, -1,  1);
    }

    private static void vertex(BufferBuilder mesh, double x, double y, double z, int kind,
                               int channel, int length, float u, float v) {
        mesh.vertex(x, y, z).color(kind, channel, length, 255).uv(u, v).endVertex();
    }

    void draw(Matrix4f view, Matrix4f projection, ShaderInstance shader) {
        if (lights != null) {
            lights.bind();
            lights.drawWithShader(view, projection, shader);
        }
        if (jets != null) {
            jets.bind();
            jets.drawWithShader(view, projection, shader);
        }
    }

    @Override public void close() {
        if (lights != null) lights.close();
        if (jets != null) jets.close();
    }
}
