package com.dishanhai.gt_shanhai.network;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftAccount.Mode;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftStatus;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftStatus.*;
import io.netty.buffer.Unpooled;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Fixed D1 v1 grammar. Identifiers are bounded ASCII, enums use names, no NBT, arbitrary tags or ordinals. */
final class HelioliftStatusCodec {
    static final int MAX_BYTES = 16 * 1024;
    static final int QUERY_BYTES = 26;
    static final int QUERY = 1, STATUS = 2;
    private final FriendlyByteBuf buf;

    private HelioliftStatusCodec(FriendlyByteBuf buf) { this.buf = buf; }

    static FriendlyByteBuf encode(Query request) {
        var codec = writer(QUERY, QUERY_BYTES);
        codec.query(request);
        return codec.buf;
    }

    static FriendlyByteBuf encode(HelioliftStatus response) {
        var codec = writer(STATUS, MAX_BYTES);
        codec.query(response.query());
        codec.name(response.view());
        if (response.detail() != null) codec.detail(response.detail());
        return codec.buf;
    }

    static Query decodeQuery(FriendlyByteBuf data) {
        var codec = reader(data, QUERY);
        var value = codec.query();
        check(!data.isReadable());
        return value;
    }

    static HelioliftStatus decodeStatus(FriendlyByteBuf data) {
        var codec = reader(data, STATUS);
        var query = codec.query();
        var view = codec.name(View.class);
        var detail = view == View.FRESH ? codec.detail() : null;
        check(!data.isReadable());
        return new HelioliftStatus(query, view, detail);
    }

    private static HelioliftStatusCodec writer(int tag, int max) {
        var data = new FriendlyByteBuf(Unpooled.buffer(Math.min(512, max), max));
        data.writeByte(1).writeByte(tag);
        return new HelioliftStatusCodec(data);
    }

    /** Called before allocating/decoding any business field. */
    static boolean header(FriendlyByteBuf data, int tag) {
        if (data == null) return false;
        int length = data.readableBytes();
        return (tag == QUERY ? length == QUERY_BYTES : length >= QUERY_BYTES + 3 && length <= MAX_BYTES)
                && data.getUnsignedByte(data.readerIndex()) == 1 && data.getUnsignedByte(data.readerIndex() + 1) == tag;
    }

    private static HelioliftStatusCodec reader(FriendlyByteBuf data, int tag) {
        check(header(data, tag));
        data.skipBytes(2);
        return new HelioliftStatusCodec(data);
    }

    private static void check(boolean value) {
        if (!value) throw new IllegalArgumentException("Invalid D1 payload");
    }

    private void query(Query q) {
        buf.writeLong(q.viewId()).writeLong(q.requestId());
        buf.writeBlockPos(q.origin());
    }
    private Query query() { return new Query(buf.readLong(), buf.readLong(), buf.readBlockPos()); }

    private void text(String value) {
        check(!value.isEmpty() && value.length() <= 256);
        buf.writeShort(value.length());
        buf.writeCharSequence(value, StandardCharsets.US_ASCII);
    }
    private String text(int max) {
        int count = buf.readUnsignedShort();
        check(count > 0 && count <= max && count <= buf.readableBytes());
        for (int i = 0; i < count; i++) {
            int ch = buf.getUnsignedByte(buf.readerIndex() + i);
            check(ch > 32 && ch < 127);
        }
        return buf.readCharSequence(count, StandardCharsets.US_ASCII).toString();
    }
    private void name(Enum<?> value) { text(value.name()); }
    private <E extends Enum<E>> E name(Class<E> type) { return Enum.valueOf(type, text(32)); }
    private boolean flag() {
        int n = buf.readUnsignedByte();
        check(n <= 1);
        return n == 1;
    }
    private <T> void optional(@Nullable T value, Consumer<T> encode) {
        buf.writeBoolean(value != null);
        if (value != null) encode.accept(value);
    }
    @Nullable private <T> T optional(Supplier<T> read) { return flag() ? read.get() : null; }
    private <T> void list(List<T> values, Consumer<T> write) {
        buf.writeByte(values.size());
        values.forEach(write);
    }
    private <T> List<T> list(int max, Supplier<T> read) {
        int size = buf.readUnsignedByte();
        check(size <= max);
        var result = new ArrayList<T>(size);
        for (int i = 0; i < size; i++) result.add(read.get());
        return result;
    }
    private <T> void entries(Map<String, T> map, Consumer<T> write) {
        buf.writeByte(map.size());
        map.forEach((key, value) -> { text(key); write.accept(value); });
    }
    private <T> Map<String, T> entries(int max, Supplier<T> read) {
        int size = buf.readUnsignedByte();
        check(size <= max);
        var result = new HashMap<String, T>();
        for (int i = 0; i < size; i++) check(result.put(text(64), read.get()) == null);
        return result;
    }

    private void detail(Detail d) {
        buf.writeUUID(d.serverSession());
        buf.writeLong(d.frame()).writeLong(d.sampledAt());
        var b = d.binding();
        text(b.dimension().toString());
        name(b.tier());
        buf.writeBlockPos(b.center());
        buf.writeBlockPos(b.anchor());
        text(b.system()); text(b.star()); text(b.spectrum());
        buf.writeUUID(b.project());
        buf.writeLong(b.generation()).writeLong(b.connection()).writeLong(b.revision());
        buf.writeBoolean(d.enabled());
        name(d.mode());
        buf.writeBoolean(d.export()).writeBoolean(d.refund());
        optional(d.controlReason(), this::name);
        var t = d.totals();
        buf.writeInt(t.issued()).writeInt(t.free()).writeInt(t.active()).writeInt(t.completed()).writeInt(t.lost())
                .writeInt(t.startedHere()).writeInt(t.doneHere()).writeInt(t.lostHere()).writeInt(t.packs()).writeInt(t.credit());
        var c = d.calibration();
        buf.writeByte(c.slots()).writeByte(c.beams()).writeByte(c.ranks()).writeBoolean(c.built())
                .writeByte(c.unlocked()).writeByte(c.target()).writeByte(c.nextLimit()).writeByte(c.cap()).writeLong(c.paidConstruction());
        optional(c.quote(), this::quote);
        list(d.jobs(), j -> buf.writeInt(j.jobNumber()).writeByte(j.progress()));
        sample(d.sample());
        entries(d.supply(), s -> buf.writeLong(s.received()).writeLong(s.spent()).writeLong(s.returned())
                .writeLong(s.balance()).writeLong(s.room()));
        entries(d.products(), p -> buf.writeLong(p.capacity()).writeLong(p.reserved()).writeLong(p.waiting())
                .writeLong(p.inTransit()).writeLong(p.delivered()));
        entries(d.ports(), p -> { name(p.state()); buf.writeBlockPos(p.offset()); name(p.outside()); });
        optional(d.receipt(), r -> {
            buf.writeLong(r.number()); text(r.flow()); text(r.key()); buf.writeLong(r.quantity());
            optional(r.accepted(), buf::writeLong);
            name(r.state());
        });
    }

    private Detail detail() {
        var session = buf.readUUID();
        long frame = buf.readLong(), at = buf.readLong();
        String dimension = text(256);
        var id = ResourceLocation.tryParse(dimension);
        check(id != null && id.toString().equals(dimension));
        var binding = new Binding(id, name(Tier.class), buf.readBlockPos(), buf.readBlockPos(),
                text(64), text(64), text(1), buf.readUUID(), buf.readLong(), buf.readLong(), buf.readLong());
        boolean enabled = flag();
        var mode = name(Mode.class);
        boolean export = flag(), refund = flag();
        var control = optional(() -> name(ControlReason.class));
        var totals = new Totals(buf.readInt(), buf.readInt(), buf.readInt(), buf.readInt(), buf.readInt(),
                buf.readInt(), buf.readInt(), buf.readInt(), buf.readInt(), buf.readInt());
        var calibration = new Calibration(buf.readUnsignedByte(), buf.readUnsignedByte(), buf.readUnsignedByte(),
                flag(), buf.readUnsignedByte(), buf.readUnsignedByte(), buf.readUnsignedByte(), buf.readUnsignedByte(),
                buf.readLong(), optional(this::quote));
        return new Detail(session, frame, at, binding, enabled, mode, export, refund, control, totals, calibration,
                list(96, () -> new Job(buf.readInt(), buf.readUnsignedByte())), sample(),
                entries(14, () -> new Supply(buf.readLong(), buf.readLong(), buf.readLong(), buf.readLong(), buf.readLong())),
                entries(3, () -> new Product(buf.readLong(), buf.readLong(), buf.readLong(), buf.readLong(), buf.readLong())),
                entries(5, () -> new Port(name(PortState.class), buf.readBlockPos(), name(Direction.class))),
                optional(() -> new Receipt(buf.readLong(), text(16), text(64), buf.readLong(),
                        optional(buf::readLong), name(ReceiptState.class))));
    }

    private void quote(Quote quote) {
        buf.writeByte(quote.segment()).writeLong(quote.segmentDueEU()).writeLong(quote.targetDueEU());
        entries(quote.segmentMaterials(), this::material);
        entries(quote.targetMaterials(), this::material);
    }
    private Quote quote() {
        return new Quote(buf.readUnsignedByte(), buf.readLong(), buf.readLong(), entries(12, this::material),
                entries(12, this::material));
    }
    private void material(Material m) { buf.writeLong(m.required()).writeLong(m.balance()).writeLong(m.shortage()); }
    private Material material() { return new Material(buf.readLong(), buf.readLong(), buf.readLong()); }

    private void sample(Sample s) {
        text(s.condition());
        buf.writeByte(s.openMask()).writeByte(s.unknownMask());
        list(s.issues(), i -> { buf.writeByte(i.beam()); name(i.fault()); buf.writeBlockPos(i.offset()); });
        optional(s.step(), this::step);
        optional(s.lastPaid(), this::step);
        optional(s.modeBefore(), this::name);
        optional(s.autoPause(), this::name);
        list(s.limits(), this::name);
    }
    private Sample sample() {
        return new Sample(text(32), buf.readUnsignedByte(), buf.readUnsignedByte(),
                list(8, () -> new Issue(buf.readUnsignedByte(), name(Fault.class), buf.readBlockPos())),
                optional(this::step), optional(this::step), optional(() -> name(Mode.class)),
                optional(() -> name(AutoPause.class)), list(Limit.values().length, () -> name(Limit.class)));
    }

    private void step(Step s) {
        buf.writeLong(s.tick()); name(s.kind());
        buf.writeByte(s.parallel()).writeByte(s.newStarts()).writeByte(s.finished())
                .writeLong(s.eu()).writeLong(s.water()).writeLong(s.cwu());
    }
    private Step step() {
        return new Step(buf.readLong(), name(Kind.class), buf.readUnsignedByte(), buf.readUnsignedByte(),
                buf.readUnsignedByte(), buf.readLong(), buf.readLong(), buf.readLong());
    }
}
