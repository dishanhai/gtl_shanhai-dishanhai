package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftExchange.Ticket;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLedger.Station;
import com.dishanhai.gt_shanhai.common.time.replay.ReplaySaveGuard;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.level.saveddata.SavedData;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.UUID;
import java.util.zip.GZIPInputStream;

import static java.nio.file.StandardCopyOption.*;
import static java.nio.file.StandardOpenOption.*;

/**
 * One balance sheet in overworld SavedData. The matching 32-byte seal becomes a write-ahead
 * journal before the first mutation. Only an orderly stop after world save can seal it again.
 * A missing half, a torn write or an unclean exit is evidence to preserve, never a fresh world.
 */
final class HelioliftStore extends SavedData implements AutoCloseable {
    static final String NAME = "gt_shanhai_heliolift";
    private static final int HASH = 32, MAX_BYTES = 8 << 20;
    // CompoundTag charges container and key overhead. 128 x 8 x 96 short orders alone exceed 42 MiB.
    // Keep the compressed file cap separate from the bounded allocation budget, including retired stars.
    private static final long NBT_BUDGET = 256L << 20;
    private static final long OPEN = 0x484c4c314f50454eL;
    final HelioliftLedger ledger;
    private final Path snapshot;
    private final Path seal;
    private FileChannel journal;
    private byte[] digest;
    private long sequence;
    private boolean failed;

    private HelioliftStore(Path directory, HelioliftLedger ledger) {
        this.ledger = ledger;
        snapshot = directory.resolve(NAME + ".dat");
        seal = directory.resolve(NAME + ".wal");
    }

    static HelioliftStore open(Path directory) throws IOException {
        Path data = directory.resolve(NAME + ".dat"), receipt = directory.resolve(NAME + ".wal");
        if (!Files.notExists(directory.resolve(NAME + ".dat.new"))
                || !Files.notExists(directory.resolve(NAME + ".wal.new"))) throw new IOException("Partial checkpoint");
        if (Files.notExists(data) && Files.notExists(receipt))
            return new HelioliftStore(directory, new HelioliftLedger(UUID.randomUUID()));
        if (Files.size(receipt) != HASH) throw new IOException("Unsealed Heliolift transactions");
        byte[] digest = hash(data);
        if (!Arrays.equals(digest, Files.readAllBytes(receipt))) throw new IOException("Mismatched Heliolift checkpoint");
        try (var input = new DataInputStream(new GZIPInputStream(Files.newInputStream(data)))) {
            var root = NbtIo.read(input, new NbtAccounter(NBT_BUDGET));
            if (input.read() != -1) throw new IOException("Trailing checkpoint data");
            var payload = root.getCompound("data");
            var store = new HelioliftStore(directory, HelioliftLedger.load(payload.getCompound("Registry")));
            store.sequence = payload.getLong("Sequence");
            if (store.sequence <= 0 || store.sequence >= HelioliftLedger.LIMIT
                    || store.ledger.bound().stream().anyMatch(star -> star.station.account.getLastStep() > store.sequence
                        || star.station.exchange.watermark() > store.sequence)
                    || !store.save(new CompoundTag()).equals(payload)) throw new IOException("Invalid accounting sequence");
            store.digest = digest;
            return store;
        }
    }

    boolean healthy() { return !failed && sequence < HelioliftLedger.LIMIT; }
    boolean inSession() { return journal != null; }
    long sequence() { return sequence; }

    boolean authorizes(Station station) {
        var star = ledger.project(station.id);
        return healthy() && ledger.enabled && star != null && star.station == station && ReplaySaveGuard.allowsMutation();
    }

    void quarantine(Exception error) {
        if (!failed) GTDishanhaiMod.LOGGER.error("Heliolift accounting suspended at revision {}", sequence, error);
        failed = true;
        setDirty(false);
    }

    /** Acquire the durable crash fence before any balance, slot or registration can change. */
    void begin() {
        if (!healthy() || !ReplaySaveGuard.allowsMutation()) throw new IllegalStateException("Heliolift is frozen");
        if (journal != null) return;
        try {
            Files.createDirectories(snapshot.getParent());
            if (digest == null) {
                journal = FileChannel.open(seal, CREATE_NEW, WRITE);
                write(journal, ByteBuffer.allocate(HASH));
            } else {
                if (Files.size(seal) != HASH || !Arrays.equals(digest, Files.readAllBytes(seal))
                        || !Arrays.equals(digest, hash(snapshot))) throw new IOException("Replaced checkpoint");
                journal = FileChannel.open(seal, WRITE);
                journal.position(HASH);
            }
            write(journal, ByteBuffer.allocate(8).putLong(OPEN).flip());
            journal.force(true);
            // Persist a new session even if a subsequent attempted transaction returns zero.
            changed();
        } catch (IOException e) {
            quarantine(e);
            throw new UncheckedIOException(e);
        }
    }

    void changed() {
        if (journal == null || !healthy()) throw new IllegalStateException("Unjournalled change");
        sequence++;
        setDirty();
    }

    /** One bounded industrial settlement, fenced before the first external mutation. No uncertain retry. */
    void industrial(Station station, int mask, HelioliftIndustrialLink link, HelioliftWork.Computation source) {
        if (!authorizes(station) || station.industry.settling || station.exchange.busy()) return;
        try {
            boolean touched = station.industry.tick(station, mask, link, source, () -> {
                if (!authorizes(station)) throw new IllegalStateException("Stale industrial station");
                begin();
                industrialRecord(station, mask, -1);
            });
            if (!touched) return;
            if (!authorizes(station)) throw new IllegalStateException("Retired industrial station");
            changed();
            industrialRecord(station, mask, 1);
            if (journal.position() > MAX_BYTES) checkpoint();
        } catch (IOException | RuntimeException e) {
            quarantine(e);
            if (e instanceof IOException io) throw new UncheckedIOException(io);
            throw (RuntimeException) e;
        }
    }

    private void industrialRecord(Station station, int mask, long status) {
        var state = station.industry;
        var record = ByteBuffer.allocate(96);
        record.putLong(sequence).putLong(station.id.getMostSignificantBits()).putLong(station.id.getLeastSignificantBits())
                .putLong(station.generation).putLong(station.connection).putLong(state.totals.ticks)
                .putInt(-1).putInt(state.selected()).putLong(state.held()).putLong(state.pending())
                .putInt(mask).putInt(state.started()).putLong(status).putLong(state.totals.computation());
        try {
            write(journal, record.flip());
            if (status < 0) journal.force(false);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The serial, address generation and original quantity are durable before calling a foreign capability. */
    Ticket intent(Station station, HelioliftExchange.Flow flow, int key, long amount, int mask) {
        if (!authorizes(station)) throw new IllegalStateException("Stale Heliolift endpoint");
        begin();
        var ticket = station.exchange.begin(station, flow, key, amount);
        record(station, ticket, mask, -1);
        return ticket;
    }

    void finish(Station station, Ticket ticket, long actual) {
        if (!authorizes(station)) throw new IllegalStateException("Retired Heliolift project");
        long before = station.exchange.watermark();
        if (!station.exchange.finish(station, ticket, actual)) throw new IllegalStateException("Conflicting receipt");
        if (station.exchange.watermark() == before) return;
        changed();
        record(station, ticket, 0, actual);
    }

    private void record(Station s, Ticket ticket, int mask, long accepted) {
        try {
            var record = ByteBuffer.allocate(96);
            record.putLong(sequence).putLong(s.id.getMostSignificantBits()).putLong(s.id.getLeastSignificantBits())
                    .putLong(s.generation).putLong(ticket.connection()).putLong(ticket.number())
                    .putInt(ticket.flow().ordinal()).putInt(ticket.key()).putLong(ticket.quantity())
                    .putLong(s.account.getLastStep()).putInt(mask).putInt(s.account.getStarted())
                    .putLong(accepted).putLong(s.account.getComputationSpent());
            write(journal, record.flip());
            if (accepted < 0) journal.force(false);
            if (journal.position() > MAX_BYTES && accepted >= 0) checkpoint();
        } catch (IOException e) {
            quarantine(e);
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.putLong("Sequence", sequence);
        tag.put("Registry", ledger.save());
        return tag;
    }

    @Override
    public void save(File file) {
        if (!isDirty() || failed || !ReplaySaveGuard.allowsMutation()) return;
        try {
            if (!file.toPath().toAbsolutePath().normalize().equals(snapshot.toAbsolutePath().normalize()))
                throw new IOException("Unexpected Heliolift store path");
            checkpoint();
        } catch (RuntimeException | IOException e) {
            quarantine(e);
        }
    }

    void checkpoint() throws IOException {
        if (!healthy() || journal == null || !ReplaySaveGuard.allowsMutation())
            throw new IOException("Cannot checkpoint frozen Heliolift data");
        var root = new CompoundTag();
        root.put("data", save(new CompoundTag()));
        var bytes = new ByteArrayOutputStream();
        NbtIo.writeCompressed(NbtUtils.addCurrentDataVersion(root), bytes);
        if (bytes.size() > MAX_BYTES) throw new IOException("Oversized Heliolift checkpoint");
        byte[] next = bytes.toByteArray();
        atomic(snapshot, next);
        digest = sha(next);
        // The OPEN word survives compaction. Even a complete local save does not prove a remote receipt.
        journal.truncate(HASH + 8);
        journal.force(true);
        setDirty(false);
    }

    /** Called after both the stopping barrier and the final world save. Never called on an exceptional exit. */
    void seal() throws IOException {
        if (journal == null) return;
        if (!healthy() || isDirty() || !ReplaySaveGuard.allowsMutation() || digest == null
                || !Arrays.equals(digest, hash(snapshot))
                || ledger.bound().stream().anyMatch(star -> star.station.exchange.busy() || star.station.industry.settling))
            throw new IOException("Unconfirmed Heliolift transactions");
        close();
        atomic(seal, digest);
    }

    @Override
    public void close() throws IOException {
        if (journal != null) journal.close();
        journal = null;
    }

    private static byte[] hash(Path file) throws IOException {
        if (Files.size(file) > MAX_BYTES) throw new IOException("Oversized snapshot");
        return sha(Files.readAllBytes(file));
    }

    private static byte[] sha(byte[] record) {
        try { return MessageDigest.getInstance("SHA-256").digest(record); }
        catch (NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }

    private static void atomic(Path path, byte[] bytes) throws IOException {
        var temp = path.resolveSibling(path.getFileName() + ".new");
        try (var file = FileChannel.open(temp, CREATE_NEW, WRITE)) {
            write(file, ByteBuffer.wrap(bytes));
            file.force(true);
        }
        Files.move(temp, path, ATOMIC_MOVE, REPLACE_EXISTING);
    }

    private static void write(FileChannel channel, ByteBuffer bytes) throws IOException {
        while (bytes.hasRemaining()) channel.write(bytes);
    }
}
