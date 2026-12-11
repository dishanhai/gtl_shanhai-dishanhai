// Author: dishanhai
package com.dishanhai.gt_shanhai.common.machine.chaos;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.common.machine.chaos.ChaosDeviceBlock.Device;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;

import java.util.HashMap;
import java.util.function.LongConsumer;

/** Index of the site's animated devices from the same CTS used for construction. */
public final class OrbitalMaterialLayout {
    private OrbitalMaterialLayout() {}

    private static final class Index {
        static final Long2ObjectOpenHashMap<byte[]> CELLS = build(OrbitalLayout.LEGACY);
    }
    private static final class RiftIndex {
        static final Long2ObjectOpenHashMap<byte[]> CELLS = build(OrbitalLayout.RIFT);
    }

    private static Long2ObjectOpenHashMap<byte[]> build(OrbitalLayout layout) {
            var structure = ChaosConstruction.orbitalStructure(layout);
            var devices = new HashMap<String, Byte>();
            for (Device device : Device.values()) {
                if (device.hasAnimatedMaterial()) {
                    devices.put(GTDishanhaiMod.MOD_ID + ":chaos_" + device.id(), (byte) (device.ordinal() + 1));
                }
            }
            var palette = new byte[structure.palette.length + 1];
            for (int i = 0; i < structure.palette.length; i++) {
                palette[i + 1] = devices.getOrDefault(structure.palette[i], (byte) 0);
            }
            var cells = new Long2ObjectOpenHashMap<byte[]>();
            for (var section : structure.sections) {
                if (section.stage() == ChaosStructure.CLEARANCE) continue;
                long key = SectionPos.asLong(section.x(), section.y(), section.z());
                for (int entry : section.entries()) {
                    byte device = palette[ChaosStructure.Section.material(entry)];
                    if (device == 0) continue;
                    cells.computeIfAbsent(key, unused -> new byte[4096])[ChaosStructure.Section.cell(entry)] = device;
                }
            }
            return cells;
    }

    public static boolean contains(BlockPos origin, BlockPos pos, Device device) {
        return contains(origin, pos, device, false);
    }

    public static boolean contains(BlockPos origin, BlockPos pos, Device device, boolean rift) {
        return contains(origin,pos,device,rift,OrbitalOrientation.NORTH);
    }

    public static boolean contains(BlockPos origin, BlockPos pos, Device device, boolean rift, OrbitalOrientation orientation) {
        var local = orientation.local(origin, pos);
        int x = local.getX(), y = local.getY(), z = local.getZ();
        if (Math.abs(x) > 128 || Math.abs(y) > 112 || Math.abs(z) > 128) return false;
        byte[] cells = (rift ? RiftIndex.CELLS : Index.CELLS).get(SectionPos.asLong(x >> 4, y >> 4, z >> 4));
        return cells != null && cells[(y & 15) << 8 | (z & 15) << 4 | (x & 15)] == device.ordinal() + 1;
    }

    public static void forEachSection(BlockPos origin, LongConsumer action) {
        forEachSection(origin, false, action);
    }

    public static void forEachSection(BlockPos origin, boolean rift, LongConsumer action) {
        forEachSection(origin,rift,OrbitalOrientation.NORTH,action);
    }

    public static void forEachSection(BlockPos origin, boolean rift, OrbitalOrientation orientation, LongConsumer action) {
        var sections = new LongOpenHashSet();
        for (var entry : (rift ? RiftIndex.CELLS : Index.CELLS).long2ObjectEntrySet()) {
            long key = entry.getLongKey();
            int x = SectionPos.sectionToBlockCoord(SectionPos.x(key));
            int y = SectionPos.sectionToBlockCoord(SectionPos.y(key));
            int z = SectionPos.sectionToBlockCoord(SectionPos.z(key));
            byte[] cells = entry.getValue();
            for (int i = 0; i < cells.length; i++) {
                if (cells[i] != 0) {
                    var world = orientation.world(origin, x + (i & 15), y + (i >> 8), z + ((i >> 4) & 15));
                    sections.add(SectionPos.asLong(world));
                }
            }
        }
        sections.forEach(action);
    }
}
