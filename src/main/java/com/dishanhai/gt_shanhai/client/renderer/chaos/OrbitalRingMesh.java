// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalEffectTopology;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalEffectTopology.Kind;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.HashSet;
import java.util.Set;

import static com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalEffectTopology.Kind.*;

/** Immutable exposed ring tracks. Station, lane and lateral coverage travel with each vertex. */
final class OrbitalRingMesh {
    private static final Kind[] KINDS = {CAUSAL_RING_PATH, COMPUTATION_RING_PATH, EXPANSION_RING_PATH};
    private static final String[] STAGES = {"Chaos.StarRings.Causal", "Chaos.StarRings.Computation",
            "Chaos.StarRings.Expansion"};
    private static final Mesh[] MESHES = new Mesh[KINDS.length];
    private static Mesh shell;
    private static ShaderInstance shader;

    private OrbitalRingMesh() {}

    static void shader(ShaderInstance loaded) { shader = loaded; }
    static ShaderInstance shader() { return shader; }

    static void draw(int ring, Matrix4f pose, OrbitalRenderer.View view, float strength, float time, float load) {
        if (shader == null || strength <= .015f) return;
        var topology = OrbitalEffectTopology.get();
        var anchor = topology.anchors(KINDS[ring]).getFirst();
        int detail = view.detail(anchor.bounds(), 420, 110);
        if (detail > 4) return;
        boolean linear = OrbitalHdr.active();
        try (var profile = StarLifterProfile.begin(STAGES[ring], true)) {
            Mesh mesh = MESHES[ring];
            if (mesh == null) {
                mesh = make(topology, ring);
                MESHES[ring] = mesh;
                StarLifterProfile.draw(profile, 0, 0, mesh.vertices * DefaultVertexFormat.POSITION_TEX.getVertexSize());
            }
            shader.safeGetUniform("Rail").set(time, strength, load, detail);
            shader.safeGetUniform("Mode").set(ring);
            shader.safeGetUniform("LinearTarget").set(linear ? 1 : 0);
            drawMesh(mesh, pose);
            StarLifterProfile.draw(profile, 1, mesh.vertices, 0);
        }
    }

    private static Mesh make(OrbitalEffectTopology topology, int ring) {
        var builder = new BufferBuilder(256 * 1024);
        builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        // A rail is certified along the centres of adjacent exposed block faces.
        double width = .499;
        for (var path : topology.paths(KINDS[ring])) {
            var stations = path.points();
            double offset = path.offset();
            for (int i = 0; i < stations.size() - 1; i++) {
                var a = stations.get(i);
                var b = stations.get(i + 1);
                var normal = path.normal().cross(b.subtract(a)).normalize().scale(width);
                double next = offset + a.distanceTo(b);
                int lane = path.lane();
                vertex(builder, a.subtract(normal), offset, lane, 0);
                vertex(builder, a.add(normal), offset, lane, 1);
                vertex(builder, b.add(normal), next, lane, 1);
                vertex(builder, b.subtract(normal), next, lane, 0);
                offset = next;
            }
        }
        for (var tile : topology.surfaces(KINDS[ring])) {
            boolean exchange = tile.material().equals("ring_joint");
            if (!exchange && OrbitalInstallationEffects.sampleRank(tile) >= 10) continue;
            Vec3 center = tile.position();
            Vec3 n = Vec3.atLowerCornerOf(tile.normal().getNormal());
            Vec3 u = Math.abs(n.y) > .9 ? new Vec3(1, 0, 0) : new Vec3(n.z, 0, -n.x);
            Vec3 v = n.cross(u);
            // Device indicators are the original 16px mask samples. Exchange joints use their real face centres.
            double size = exchange ? .26 : .031;
            double station = Math.atan2(center.z, center.x) / (2 * Math.PI);
            for (int i = 0; i < 4; i++) {
                Vec3 p = center.add(u.scale(i == 0 || i == 3 ? -size : size)).add(v.scale(i < 2 ? -size : size));
                builder.vertex(p.x, p.y, p.z).uv((float) station, exchange ? -2 : -1).endVertex();
            }
        }
        return upload(builder);
    }

    static void drawShell(Matrix4f pose, OrbitalRenderer.View view, float strength, float time, int mask,
                          int transferMask, int detail) {
        if (shader == null || mask == 0) return;
        var topology = OrbitalEffectTopology.get();
        var anchors = topology.anchors(DYSON_SHELL_SURFACE);
        int visible = 0;
        for (var panel : anchors) {
            int bit = 1 << panel.index();
            if ((mask & bit) != 0 && view.detail(panel.bounds(), 420, 18) <= 4) visible |= bit;
        }
        if (visible == 0) return;
        try (var profile = StarLifterProfile.begin("Chaos.DysonShell", true)) {
            if (shell == null) {
                var builder = new BufferBuilder(2048 * 1024);
                builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
                var byIndex = new OrbitalEffectTopology.Anchor[Integer.SIZE];
                for (var anchor : anchors) byIndex[anchor.index()] = anchor;
                var surfaces = topology.surfaces(DYSON_SHELL_SURFACE);
                var frames = new HashSet<BlockPos>();
                var exchangeFaces = new HashSet<PanelFace>();
                for (var tile : surfaces) {
                    if (tile.material().equals("shell_frame")) frames.add(shellCell(tile));
                    else exchangeFaces.add(new PanelFace(tile.index(), tile.normal(), shellCell(tile)));
                }
                for (var tile : surfaces) {
                    var panel = byIndex[tile.index()];
                    Vec3 n = Vec3.atLowerCornerOf(tile.normal().getNormal()), sample = tile.position();
                    // The export may encode an emissive pixel off-centre. Only round the two tangential
                    // coordinates; the normal coordinate carries the exact exposed plane and its depth bias.
                    Vec3 center = new Vec3(n.x == 0 ? Math.rint(sample.x) : sample.x,
                            n.y == 0 ? Math.rint(sample.y) : sample.y, n.z == 0 ? Math.rint(sample.z) : sample.z);
                    Vec3 u = Math.abs(n.y) > .9 ? new Vec3(1, 0, 0) : new Vec3(n.z, 0, -n.x);
                    Vec3 v = n.cross(u);
                    boolean frame = tile.material().equals("shell_frame");
                    int links = 0;
                    if (frame) {
                        var cell = shellCell(tile);
                        for (int sign : new int[]{-1, 1}) {
                            if (frames.contains(cell.offset((int) u.x * sign, (int) u.y * sign, (int) u.z * sign))) links |= 1;
                            if (frames.contains(cell.offset((int) v.x * sign, (int) v.y * sign, (int) v.z * sign))) links |= 2;
                        }
                    }
                    int flags = panel.index() * 64 + tile.normal().getAxis().ordinal() * 16
                            + links * 4 + (frame ? 1 : 0);
                    for (int i = 0; i < 4; i++) {
                        Vec3 p = center.add(u.scale(i == 0 || i == 3 ? -.5 : .5)).add(v.scale(i < 2 ? -.5 : .5));
                        builder.vertex(p.x, p.y, p.z).uv((float) p.distanceTo(panel.position()), flags).endVertex();
                    }
                    if (frame) appendExchangeArch(builder, tile, panel, center, n, exchangeFaces, flags);
                }
                shell = upload(builder);
                StarLifterProfile.draw(profile, 0, 0, shell.vertices * DefaultVertexFormat.POSITION_TEX.getVertexSize());
            }
            shader.safeGetUniform("Rail").set(time, strength, 0f, detail);
            shader.safeGetUniform("Mode").set(3);
            shader.safeGetUniform("PanelMask").set(visible);
            shader.safeGetUniform("TransferMask").set(transferMask & visible);
            shader.safeGetUniform("LinearTarget").set(OrbitalHdr.active() ? 1 : 0);
            drawMesh(shell, pose);
            StarLifterProfile.draw(profile, 1, shell.vertices, 0);
        }
    }

    private record PanelFace(int panel, Direction face, BlockPos cell) {}

    private static void appendExchangeArch(BufferBuilder builder, OrbitalEffectTopology.Surface tile,
                                           OrbitalEffectTopology.Anchor panel, Vec3 center, Vec3 normal,
                                           Set<PanelFace> exchangeFaces, int flags) {
        // A span may use only immediately adjacent tiles on this panel, all exposing the same face.
        // Its complete width and height then fit in the certified empty voxels alongside that run.
        BlockPos root = shellCell(tile);
        int span = 0;
        Direction along = null;
        for (Direction direction : Direction.values()) {
            if (direction.getAxis() == tile.normal().getAxis()) continue;
            int run = 0;
            while (run < 5 && exchangeFaces.contains(new PanelFace(tile.index(), tile.normal(), root.relative(direction, run + 1)))) run++;
            if (run > span) {
                span = run;
                along = direction;
            }
        }
        if (along == null) return;
        Vec3 axis = Vec3.atLowerCornerOf(along.getNormal()), lateral = normal.cross(axis);
        boolean alongU = along.getAxis() == (tile.normal().getAxis() == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X);
        int fieldFlags = flags | 2048 | (alongU ? 4096 : 0)
                | (tile.normal().getAxisDirection() == Direction.AxisDirection.NEGATIVE ? 8192 : 0);
        Vec3 left = center.add(lateral.scale(.105)), right = center.add(lateral.scale(-.105));
        for (int step = 1; step <= 4; step++) {
            double t = step / 4d;
            double envelope = 4 * t * (1 - t);
            Vec3 p = center.add(axis.scale((span + .14) * t)).add(normal.scale(.32 * envelope));
            Vec3 nextLeft = p.add(lateral.scale(.105 + .14 * envelope));
            Vec3 nextRight = p.add(lateral.scale(-.105 - .14 * envelope));
            fieldVertex(builder, left, panel.position(), fieldFlags);
            fieldVertex(builder, right, panel.position(), fieldFlags);
            fieldVertex(builder, nextRight, panel.position(), fieldFlags);
            fieldVertex(builder, nextLeft, panel.position(), fieldFlags);
            left = nextLeft;
            right = nextRight;
        }
    }

    private static void fieldVertex(BufferBuilder builder, Vec3 p, Vec3 anchor, int flags) {
        builder.vertex(p.x, p.y, p.z).uv((float) p.distanceTo(anchor), flags).endVertex();
    }

    private static BlockPos shellCell(OrbitalEffectTopology.Surface tile) {
        var p = tile.position();
        var n = tile.normal();
        return new BlockPos((int) Math.round(p.x - n.getStepX() * .5), (int) Math.round(p.y - n.getStepY() * .5),
                (int) Math.round(p.z - n.getStepZ() * .5));
    }

    private static void drawMesh(Mesh mesh, Matrix4f pose) {
        mesh.buffer.bind();
        try {
            mesh.buffer.drawWithShader(pose, RenderSystem.getProjectionMatrix(), shader);
        } finally {
            VertexBuffer.unbind();
        }
    }

    private static Mesh upload(BufferBuilder builder) {
        var data = builder.end();
        int vertices = data.drawState().vertexCount();
        var buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
        buffer.bind();
        try {
            buffer.upload(data);
        } finally {
            VertexBuffer.unbind();
        }
        return new Mesh(buffer, vertices);
    }

    private static void vertex(BufferBuilder buffer, net.minecraft.world.phys.Vec3 position, double station,
                               int lane, int side) {
        buffer.vertex(position.x, position.y, position.z).uv((float) station, lane * 2f + side).endVertex();
    }

    static void close() {
        if (shell != null) {
            shell.buffer.close();
            shell = null;
        }
        for (int i = 0; i < MESHES.length; i++) {
            if (MESHES[i] == null) continue;
            MESHES[i].buffer.close();
            MESHES[i] = null;
        }
    }

    private record Mesh(VertexBuffer buffer, int vertices) {}
}
