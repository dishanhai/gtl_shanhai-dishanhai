package com.dishanhai.gt_shanhai.common.machine.starlifter;

import com.dishanhai.gt_shanhai.common.engineering.EngineeringCatalog.Certification;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

import java.util.EnumSet;

import static com.dishanhai.gt_shanhai.common.engineering.EngineeringCatalog.Certification.*;

/** Maps server telemetry and research progression to the engineering presentation. */
public final class StellarEngineering {
    private StellarEngineering() {}

    public static EnumSet<Certification> certifications(boolean formed, long batches, int stage, int operating,
                                                        String link, boolean omegaLegacy) {
        var grants = EnumSet.noneOf(Certification.class);
        if (batches > 0) grants.add(ENGINEERING_VERIFIED);
        if (formed) grants.add(STRUCTURE_CERTIFIED);
        if (stage >= 0) grants.add(STELLAR_AUTHORIZED);
        if ("working".equals(link)) grants.add(SPATIAL_CONTROL);
        if (operating >= 12 && grants.contains(SPATIAL_CONTROL)) grants.add(SINGULARITY_CLASS);
        if (omegaLegacy || operating >= 14) grants.add(OMEGA_CLASS);
        return grants;
    }

    static EnumSet<Certification> certifications(StarLifterTerminalSync sync) {
        var progress = sync.group("progress");
        var evolution = sync.group("evolution");
        return certifications(sync.group("status").getBoolean("formed"),
                Math.max(progress.getLong("completed"), evolution.getLong("batch")),
                readStage(evolution, "stage"), readStage(evolution, "operating"),
                sync.group("link").getString("state"), evolution.getBoolean("legacyOmega"));
    }

    public static int readStage(CompoundTag summary, String key) {
        return summary.contains(key) ? summary.getInt(key) : -1;
    }

    public static Component certification(Certification value) {
        return Component.translatable(value.getTextKey());
    }
}
