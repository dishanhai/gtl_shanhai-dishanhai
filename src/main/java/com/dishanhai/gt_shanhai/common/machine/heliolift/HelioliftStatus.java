package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftAccount.Mode;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** D1 v1. A rejection echoes only the request. No world ID, owner, external claim or command capability. */
public record HelioliftStatus(Query query, View view, @Nullable Detail detail) {
    public enum View { FRESH, RESTRICTED, UNAVAILABLE, QUARANTINED }
    public enum Kind { NONE, BUILD, WORK }
    public enum AutoPause { TARGET_REACHED, DRAIN_COMPLETE, QUOTA_EXHAUSTED }
    public enum PortState { UNKNOWN, ABSENT, UNLINKED, LINKED }
    public enum Fault { UNLOADED, LENS, BLOCKED }
    public enum ReceiptState { PENDING, CONFIRMED, CONFLICT }
    public enum ControlReason { DENIED, DISABLED, FROZEN, RECEIPT, ACCESS, RANGE, ANCHOR, REVISION_LIMIT }
    /** Presentation order for simultaneous constraints, never used as wire IDs. */
    public enum Limit {
        RECEIPT, DISABLED, FROZEN, OWNER, UNLOADED, BOUNDS, SHELL, BUDGET, PAUSED, UNCHECKED,
        PATH_UNKNOWN, NO_OPEN_PATH, REGISTRY, NEED_ALL_PATHS, CAP, JOB_PATH, BUILD_MATERIAL, EU,
        WATER, CWU_ROUTE, CWU_DECLINED, CWU, QUOTA, OUTPUT, SERVICE, DRAIN_ONLY, UNRESOLVED
    }

    public HelioliftStatus {
        Objects.requireNonNull(query);
        Objects.requireNonNull(view);
        if ((view == View.FRESH) != (detail != null)) throw new IllegalArgumentException("Invalid disclosure");
        if (detail != null) HelioliftStatusChecks.validate(query, detail);
    }

    public record Query(long viewId, long requestId, BlockPos origin) {
        public Query {
            origin = origin.immutable();
            if (viewId <= 0 || requestId <= 0 || !BlockPos.of(origin.asLong()).equals(origin)
                    || Math.abs((long) origin.getX()) > 30_000_000 || Math.abs((long) origin.getZ()) > 30_000_000)
                throw new IllegalArgumentException("Invalid query");
        }
    }

    public record Binding(ResourceLocation dimension, Tier tier, BlockPos center, BlockPos anchor,
                          String system, String star, String spectrum, UUID project,
                          long generation, long connection, long revision) {
        public Binding {
            center = center.immutable();
            anchor = anchor.immutable();
        }
    }

    public record Totals(int issued, int free, int active, int completed, int lost,
                         int startedHere, int doneHere, int lostHere, int packs, int credit) {}
    public record Job(int jobNumber, int progress) {}
    public record Material(long required, long balance, long shortage) {}

    /** Both bills are outstanding amounts before applying stock. Segment 0 is the shell. */
    public record Quote(int segment, long segmentDueEU, long targetDueEU,
                        Map<String, Material> segmentMaterials, Map<String, Material> targetMaterials) {
        public Quote {
            segmentMaterials = Map.copyOf(segmentMaterials);
            targetMaterials = Map.copyOf(targetMaterials);
        }
    }

    public record Calibration(int slots, int beams, int ranks, boolean built, int unlocked, int target,
                              int nextLimit, int cap, long paidConstruction, @Nullable Quote quote) {}
    public record Supply(long received, long spent, long returned, long balance, long room) {}
    public record Product(long capacity, long reserved, long waiting, long inTransit, long delivered) {}
    public record Port(PortState state, BlockPos offset, Direction outside) {
        public Port { offset = offset.immutable(); }
    }
    /** Slot, rank and beam numbers are zero based. Both kinds of offsets are relative to the star centre. */
    public record Issue(int beam, Fault fault, BlockPos offset) {
        public Issue { offset = offset.immutable(); }
    }
    public record Receipt(long number, String flow, String key, long quantity, @Nullable Long accepted,
                          ReceiptState state) {}
    public record Step(long tick, Kind kind, int parallel, int newStarts, int finished,
                       long eu, long water, long cwu) {}
    public record Sample(String condition, int openMask, int unknownMask, List<Issue> issues,
                         @Nullable Step step, @Nullable Step lastPaid, @Nullable Mode modeBefore,
                         @Nullable AutoPause autoPause, List<Limit> limits) {
        public Sample {
            issues = List.copyOf(issues);
            limits = List.copyOf(limits);
        }
    }

    public record Detail(UUID serverSession, long frame, long sampledAt, Binding binding, boolean enabled,
                         Mode mode, boolean export, boolean refund, @Nullable ControlReason controlReason,
                         Totals totals, Calibration calibration, List<Job> jobs, Sample sample,
                         Map<String, Supply> supply, Map<String, Product> products, Map<String, Port> ports,
                         @Nullable Receipt receipt) {
        public Detail {
            jobs = List.copyOf(jobs);
            supply = Map.copyOf(supply);
            products = Map.copyOf(products);
            ports = Map.copyOf(ports);
        }
        public boolean canControl() { return controlReason == null; }
    }
}
