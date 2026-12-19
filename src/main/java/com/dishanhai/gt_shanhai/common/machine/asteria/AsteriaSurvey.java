package com.dishanhai.gt_shanhai.common.machine.asteria;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.EnumMap;
import java.util.Map;

/** One outstanding deposit per target. GT owns the paid probe, power and work ticks. */
public final class AsteriaSurvey {
    private static final int SCHEMA = 1;
    private static final long MINIMUM_CWU = 64;

    private enum Target {
        RARE("Rare", 64), HEAVY("Heavy", 32);

        final String key;
        final long size;

        Target(String key, long size) {
            this.key = key;
            this.size = size;
        }
    }

    private record Operation(Target target, boolean survey) {}

    private static final Map<String, Operation> OPERATIONS = Map.of(
            "deep_survey_rare", new Operation(Target.RARE, true),
            "deep_survey_heavy", new Operation(Target.HEAVY, true),
            "deep_mine_rare", new Operation(Target.RARE, false),
            "deep_mine_heavy", new Operation(Target.HEAVY, false));
    private static final String PREFIX = "asteria_mining/";
    private final EnumMap<Target, Long> deposits = new EnumMap<>(Target.class);
    private CompoundTag preserved;

    private static Operation operation(ResourceLocation id) {
        if (id == null || !"gt_shanhai".equals(id.getNamespace()) || !id.getPath().startsWith(PREFIX)) return null;
        return OPERATIONS.get(id.getPath().substring(PREFIX.length()));
    }

    /** JEI has only the data tag. The server always classifies by the actual recipe ID. */
    public static String recipeInfo(CompoundTag data) {
        String key = data.getString("asteriaSurvey");
        if (!OPERATIONS.containsKey(key)) return "";
        return Component.translatable("gt_shanhai.asteria.ui." + key).append(" · ≥")
                .append(Component.translatable("gt_shanhai.millennium.ui.readings.rate", MINIMUM_CWU)).getString();
    }

    public static long minimumCwu(ResourceLocation id) {
        return operation(id) == null ? 0 : MINIMUM_CWU;
    }

    public static long total(ResourceLocation id) {
        var op = operation(id);
        return op == null ? 0 : op.target.size;
    }

    public long remaining(ResourceLocation id) {
        var op = operation(id);
        return op == null ? 0 : deposits.getOrDefault(op.target, 0L);
    }

    /** An unfinished target cannot be overwritten by buying another probe. */
    public long capacity(ResourceLocation id) {
        var op = operation(id);
        if (op == null) return Long.MAX_VALUE;
        if (preserved != null) return 0;
        long left = deposits.getOrDefault(op.target, 0L);
        return op.survey ? (left == 0 ? 1 : 0) : left;
    }

    /** Called once at the host's successful completion boundary, never from a quote or partial export. */
    public boolean delivered(ResourceLocation id, long lanes) {
        var op = operation(id);
        if (op == null) return true;
        long limit = capacity(id);
        if (lanes < 1 || lanes > limit) return false;
        deposits.put(op.target, op.survey ? op.target.size : limit - lanes);
        return true;
    }

    public CompoundTag save() {
        if (preserved != null) return preserved.copy();
        var tag = new CompoundTag();
        tag.putInt("Schema", SCHEMA);
        for (var target : Target.values()) tag.putLong(target.key, deposits.getOrDefault(target, 0L));
        return tag;
    }

    public void load(CompoundTag tag) {
        deposits.clear();
        preserved = null;
        if (tag == null || tag.isEmpty()) return;
        if (!tag.contains("Schema", Tag.TAG_INT) || tag.getInt("Schema") != SCHEMA) {
            preserved = tag.copy();
            return;
        }
        for (var target : Target.values()) {
            long left = tag.getLong(target.key);
            if (!tag.contains(target.key, Tag.TAG_LONG) || left < 0 || left > target.size) {
                deposits.clear();
                preserved = tag.copy();
                return;
            }
            deposits.put(target, left);
        }
    }
}
