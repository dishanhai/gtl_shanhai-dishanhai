package com.dishanhai.gt_shanhai.common.machine;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.Map;

/** Shared by the stellar port journal and Starfall's inventory receipts. Only used on the save thread. */
public final class MachineSaveFiles {
    private MachineSaveFiles() {}

    /** A single-player host can be loaded from level.dat before playerdata. Keep both copies in sync. */
    public static void preparePlayerAfterImages(Path root, CompoundTag pending, Map<Path, CompoundTag> files) throws IOException {
        if (!pending.contains("Player") && !pending.contains("PlayerData") && !pending.getBoolean("SingleplayerOwner")) return;
        if (!pending.hasUUID("Player") || !pending.contains("PlayerData", Tag.TAG_COMPOUND)) {
            throw new IOException("Invalid machine player after-image");
        }
        var player = pending.getCompound("PlayerData");
        files.put(root.resolve("playerdata").resolve(pending.getUUID("Player") + ".dat"), player);
        if (pending.getBoolean("SingleplayerOwner")) {
            var file = root.resolve("level.dat");
            var source = Files.exists(file) ? file : root.resolve("level.dat_old");
            if (!Files.exists(source)) return;
            var world = NbtIo.readCompressed(source.toFile());
            if (!world.contains("Data", Tag.TAG_COMPOUND)) throw new IOException("Missing level.dat world data");
            world.getCompound("Data").put("Player", player);
            files.put(file, world);
        }
    }

    public static void writeAtomic(Path destination, CompoundTag root) throws IOException {
        Files.createDirectories(destination.getParent());
        var staging = Files.createTempFile(destination.getParent(), "gt_shanhai_", ".tmp");
        try {
            NbtIo.writeCompressed(root, staging.toFile());
            try (var channel = FileChannel.open(staging, StandardOpenOption.WRITE)) {
                channel.force(true);
            }
            Files.move(staging, destination, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(staging);
        }
    }
}
