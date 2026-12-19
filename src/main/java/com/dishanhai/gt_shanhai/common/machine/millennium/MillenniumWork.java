package com.dishanhai.gt_shanhai.common.machine.millennium;

import net.minecraft.network.FriendlyByteBuf;

import java.util.Map;
import java.util.Set;

/** Shared projection of the committed structure and the one outstanding order, never a client quote. */
public record MillenniumWork(int grade, int target, String node, int ticks, int duration, String state, long id,
                             String missing, int remaining, String profile, int originGrade) {
    public MillenniumWork(int grade, int target, String node, int ticks, int duration, String state, long id,
                          String missing, int remaining, String profile) {
        this(grade, target, node, ticks, duration, state, id, missing, remaining, profile, 0);
    }
    private static final Set<String> STATES = Set.of("running", "paused", "material", "blocked", "offline");

    public MillenniumWork {
        boolean idle = state.equals("idle");
        if (grade < 1 || grade > 6 || target < grade || target > Math.min(6, grade + 1)
                || !MillenniumTech.validProfile(profile) || !profile.equals("off") && grade < 6
                || originGrade < 0 || originGrade >= grade || originGrade > 0 && (target != grade || idle)
                || remaining < 0 || remaining > 100_000 || missing.length() > 128 || id < 0
                || state.equals("material") != (remaining > 0) || missing.isEmpty() != (remaining == 0)
                || (idle ? target != grade || !node.isEmpty() || ticks != 0 || duration != 0 || id != 0
                         : !STATES.contains(state) || id == 0 || !validNode(originGrade == 0 ? grade : originGrade, node)
                        || grade == 6 && remaining != 0
                        || ticks < 0 || ticks >= duration || (originGrade == 0 ? duration != period(grade, target)
                        : duration != 30 && duration != period(originGrade, originGrade + 1)))) {
            throw new IllegalArgumentException("Invalid Millennium order");
        }
    }

    private static boolean validNode(int grade, String id) {
        var node = MillenniumTech.node(id);
        return node != null && (grade == 6) == (node.bit() > MillenniumTech.node("x").bit());
    }

    public static MillenniumWork idle(int grade, String profile) {
        return new MillenniumWork(grade, grade, "", 0, 0, "idle", 0, "", 0, profile);
    }

    public boolean busy() { return !node.isEmpty(); }
    public boolean building() { return grade < target; }
    public boolean running() { return state.equals("running"); }
    public int shellCount() { return Math.min(4, grade); }
    public boolean shielded() { return shellCount() == 4; }
    public boolean hasRingAssembly() { return grade >= 5; }
    public boolean hasInclinedBelts() { return grade == 6; }
    public float fraction() { return busy() ? (float) ticks / duration : 0; }

    /** Only a structural order can move the stellar front. Holds retain its exact server tick. */
    public float forming() { return building() ? fraction() : 0f; }

    /** 托底退场与建造着色器共用同一段进度。暂停时保留最后一次同步的工作刻。 */
    public float constructionFront() {
        if (!building()) return 1f;
        float t = Math.clamp((fraction() - .1f) / .8f, 0f, 1f);
        return t * t * (3 - 2 * t);
    }

    public static int gradeFor(int completed) {
        if (completed < 0 || completed > MillenniumTech.nodes().size()) {
            throw new IllegalArgumentException("Invalid research count");
        }
        return Math.min(6, (completed + 2) / 3 + 1);
    }

    public static int next(int grade, int completed) {
        if (gradeFor(completed) == 6) return 6;
        return Math.max(grade, gradeFor(completed + 1));
    }

    private static int period(int grade, int target) {
        return target == grade ? 30 : target == 6 ? 100 : target == 5 ? 80 : 60;
    }

    public static int duration(int grade, int completed) {
        return period(grade, next(grade, completed));
    }

    public static Map<String, Integer> materials(int target) {
        return target >= 2 && target <= 4 ? MillenniumStructure.bill(target) : Map.of();
    }

    static MillenniumWork begin(int grade, MillenniumTech current, String node) {
        return begin(grade, current, node, false);
    }

    static MillenniumWork begin(int grade, MillenniumTech current, String node, boolean creativeCertified) {
        int count = Integer.bitCount(current.mask());
        int origin = creativeCertified && grade == 6 && !validNode(grade, node) ? Math.min(5, gradeFor(count)) : 0;
        return new MillenniumWork(grade, next(grade, count), node, 0, duration(grade, count),
                "running", current.revision(), "", 0, current.profile(), origin);
    }

    MillenniumWork at(int progress, String status, String item, int left) {
        return new MillenniumWork(grade, target, node, progress, duration, status, id, item, left, profile, originGrade);
    }

    MillenniumWork retainedAfterCreative(int installed) {
        if (!busy() || installed <= grade) throw new IllegalArgumentException("Unchanged creative stage");
        return new MillenniumWork(installed, installed, node, ticks, duration, "paused", id, "", 0, profile,
                originGrade == 0 ? grade : originGrade);
    }

    public void write(FriendlyByteBuf out) {
        out.writeByte(grade).writeByte(target);
        out.writeUtf(node, 3).writeByte(ticks).writeByte(duration);
        out.writeUtf(state, 8).writeLong(id);
        out.writeUtf(missing, 128).writeInt(remaining);
        out.writeUtf(profile, 3).writeByte(originGrade);
    }

    public static MillenniumWork read(FriendlyByteBuf in) {
        return new MillenniumWork(in.readUnsignedByte(), in.readUnsignedByte(), in.readUtf(3),
                in.readUnsignedByte(), in.readUnsignedByte(), in.readUtf(8), in.readLong(),
                in.readUtf(128), in.readInt(), in.readUtf(3), in.readUnsignedByte());
    }
}
