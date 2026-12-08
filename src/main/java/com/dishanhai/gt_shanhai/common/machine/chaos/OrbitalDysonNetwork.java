// Author: dishanhai
package com.dishanhai.gt_shanhai.common.machine.chaos;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import it.unimi.dsi.fastutil.HashCommon;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Fixed transfer faces and the protected free-space path for each shell sector. */
public final class OrbitalDysonNetwork {
    public static final int SHELL_MASK = 0xffffff;
    private static final int SECTORS = 8;
    private static final int QUANTA_PER_NODE = 3;
    private static final double FACE_OFFSET = .62;

    private record End(BlockPos cell, Direction face, ResourceLocation block) {
        boolean present(ServerLevel level, BlockPos origin) {
            BlockPos at = origin.offset(cell);
            return level.hasChunkAt(at) && block.equals(BuiltInRegistries.BLOCK.getKey(level.getBlockState(at).getBlock()));
        }

        Vec3 location() {
            return new Vec3(cell.getX(),cell.getY(),cell.getZ()).add(Vec3.atLowerCornerOf(face.getNormal()).scale(FACE_OFFSET));
        }
    }

    public static final class Link {
        private final int shell, node;
        private final End source, target;
        private final List<BlockPos> clearance;
        private final Vec3 start, end;
        private final AABB bounds;

        private Link(int shell, int node, End source, End target, List<BlockPos> clearance) {
            this.shell = shell;
            this.node = node;
            this.source = source;
            this.target = target;
            this.clearance = List.copyOf(clearance);
            this.start = source.location();
            this.end = target.location();
            this.bounds = new AABB(start,end).inflate(.12);
        }

        public int shell() { return shell; }
        public int node() { return node; }
        public Vec3 start() { return start; }
        public Vec3 end() { return end; }
        public AABB bounds() { return bounds; }

        boolean clear(ServerLevel level, BlockPos origin, BlockPos.MutableBlockPos at) {
            if (!source.present(level, origin) || !target.present(level, origin)) return false;
            for (BlockPos cell : clearance) {
                at.setWithOffset(origin, cell);
                if (!level.hasChunkAt(at) || !level.getBlockState(at).isAir()) return false;
            }
            return true;
        }
    }

    private OrbitalDysonNetwork() {}

    private static class Layout {
        static final List<Link> LINKS = load();
    }

    public static List<Link> links() { return Layout.LINKS; }

    static int samplePhase(BlockPos origin) {
        return Math.floorMod(HashCommon.mix(origin.asLong()), 20);
    }

    static boolean samplesAt(long gameTick, int phase) {
        return Math.floorMod(gameTick, 20) == phase;
    }

    static int available(ServerLevel level, BlockPos origin, int shellMask, int nodeMask) {
        int open = 0;
        var at = new BlockPos.MutableBlockPos();
        for (var link : links()) {
            if ((shellMask & (1 << link.shell)) != 0 && (nodeMask & (1 << link.node)) != 0 && link.clear(level, origin, at)) {
                open |= 1 << link.shell;
            }
        }
        return open;
    }

    public static int receivingNodes(int routes) {
        return (routes | routes >>> 8 | routes >>> 16) & 0xff;
    }

    /** Each supplied sector receives three quanta, divided among its available exchange faces. */
    public static int quanta(int routes, int shell) {
        if ((routes & (1 << shell)) == 0) return 0;
        int sector = shell % SECTORS;
        int peers = routes & (0x010101 << sector);
        int count = Integer.bitCount(peers);
        int before = Integer.bitCount(peers & ((1 << shell) - 1));
        return QUANTA_PER_NODE / count + (before < QUANTA_PER_NODE % count ? 1 : 0);
    }

    public static int delivered(int routes) { return Integer.bitCount(receivingNodes(routes)) * QUANTA_PER_NODE; }

    private static List<Link> load() {
        try (var input = OrbitalDysonNetwork.class.getResourceAsStream("/assets/gt_shanhai/chaos/dyson-links.json")) {
            if (input == null) throw new IllegalStateException("Dyson link layout is missing");
            var routes = JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonArray("routes");
            var links = new ArrayList<Link>(24);
            for (var row : routes) {
                var data = row.getAsJsonObject();
                int shell = data.get("shell").getAsInt(), node = data.get("node").getAsInt();
                if (shell != links.size() || node != shell % SECTORS) throw new IllegalArgumentException("Dyson link order");
                var clearance = new ArrayList<BlockPos>();
                for (var cell : data.getAsJsonArray("clearance")) clearance.add(pos(cell.getAsJsonArray()));
                if (clearance.isEmpty()) throw new IllegalArgumentException("Empty Dyson link");
                links.add(new Link(shell, node, end(data.getAsJsonArray("source")), end(data.getAsJsonArray("target")), clearance));
            }
            if (links.size() != Integer.bitCount(SHELL_MASK)) throw new IllegalArgumentException("Incomplete Dyson links");
            return List.copyOf(links);
        } catch (java.io.IOException error) {
            throw new IllegalStateException("Could not load Dyson link layout",error);
        }
    }

    private static End end(JsonArray row) {
        return new End(pos(row.get(0).getAsJsonArray()), Direction.byName(row.get(1).getAsString()),
                new ResourceLocation(row.get(2).getAsString()));
    }

    private static BlockPos pos(JsonArray row) {
        return new BlockPos(row.get(0).getAsInt(),row.get(1).getAsInt(),row.get(2).getAsInt());
    }
}
