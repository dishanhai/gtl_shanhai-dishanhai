package com.dishanhai.gt_shanhai.common.machine.asteria;

import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** A formed site's fixed deck and its current pair of moving hulls share one lifetime on each side. */
public final class AsteriaPlatform {
    // Level instances keep the two sides of an integrated server and different dimensions separate.
    private static final Map<Level, List<AsteriaPlatform>> ACTIVE = new ConcurrentHashMap<>();
    private static final double CONTACT_EPSILON = 1.0e-7;
    private final AsteriaLayout layout;
    private final AABB box;
    private final VoxelShape shape;
    private volatile AsteriaCollision rings;

    AsteriaPlatform(AsteriaLayout layout) {
        this.layout = layout;
        box = bounds(layout);
        shape = Shapes.create(box);
    }

    public static AABB bounds(AsteriaLayout layout) {
        var controller = layout.controller();
        var front = layout.front();
        // The inner edge touches the front of the control panel. The deck is 9 wide and 8 deep.
        double x = controller.getX() + .5 + 4.5 * front.getStepX();
        double z = controller.getZ() + .5 + 4.5 * front.getStepZ();
        double y = layout.center().getY() + .5;
        double halfX = front.getAxis() == Direction.Axis.X ? 4 : 4.5;
        double halfZ = front.getAxis() == Direction.Axis.Z ? 4 : 4.5;
        return new AABB(x - halfX, y - 13.663, z - halfZ, x + halfX, y - 13.5, z + halfZ);
    }

    public static void show(Level level, AsteriaLayout layout, boolean present) {
        ACTIVE.compute(level, (key, current) -> {
            if (current == null) return present ? List.of(new AsteriaPlatform(layout)) : null;
            var controller = layout.controller();
            var updated = new ArrayList<>(current);
            // A late removal for a previous facing must not remove its replacement.
            updated.removeIf(deck -> present ? deck.layout.controller().equals(controller) : deck.layout.equals(layout));
            if (present) updated.add(new AsteriaPlatform(layout));
            return updated.isEmpty() ? null : List.copyOf(updated);
        });
    }

    public static void unload(Level level) {
        ACTIVE.remove(level);
    }

    public static void rotate(Level level, AsteriaLayout layout, long ticks) {
        for (var deck : ACTIVE.getOrDefault(level, List.of())) {
            if (!deck.layout.equals(layout)) continue;
            var previous = deck.rings;
            if (previous != null && previous.ticks == ticks) return;
            var next = new AsteriaCollision(layout, ticks);
            // Initial sync and dimension changes install a snapshot, never replay missed motion.
            if (previous != null && ticks - previous.ticks == 1) next.pushContacts(level);
            deck.rings = next;
            return;
        }
    }

    public static List<VoxelShape> withCollisions(Level level, AABB query, List<VoxelShape> existing) {
        var decks = ACTIVE.get(level);
        if (decks == null) return existing;
        var result = existing;
        for (var deck : decks) {
            var hit = deck.collision(query);
            if (!hit.isEmpty()) {
                if (result == existing) result = new ArrayList<>(existing);
                result.add(hit);
            }
            var rings = deck.rings;
            if (rings != null) result = rings.append(query, result);
        }
        return result;
    }

    VoxelShape collision(AABB query) {
        return box.intersects(query) ? shape : Shapes.empty();
    }

    public static boolean touches(AsteriaLayout layout, Entity entity) {
        if (!(entity instanceof Player player) || !player.isAlive() || player.noPhysics || player.isSpectator()
                || player.isPassenger() || player.getAbilities().flying || player.isFallFlying() || !player.onGround()) {
            return false;
        }
        for (var deck : ACTIVE.getOrDefault(player.level(), List.of())) {
            if (deck.layout.equals(layout)) return deck.supports(player.getBoundingBox());
        }
        return false;
    }

    boolean supports(AABB body) {
        // A resting player touches the top plane without intersecting its volume.
        return Math.abs(body.minY - box.maxY) <= CONTACT_EPSILON
                && body.maxX > box.minX + CONTACT_EPSILON && body.minX < box.maxX - CONTACT_EPSILON
                && body.maxZ > box.minZ + CONTACT_EPSILON && body.minZ < box.maxZ - CONTACT_EPSILON;
    }
}
