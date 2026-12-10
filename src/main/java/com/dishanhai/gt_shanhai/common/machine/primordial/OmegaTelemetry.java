package com.dishanhai.gt_shanhai.common.machine.primordial;

import com.gregtechceu.gtceu.api.capability.recipe.FluidRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.gtlcore.gtlcore.api.recipe.RecipeResult;

/** Server-side display data shared by the container and Jade. */
public final class OmegaTelemetry {
    private static final int MAX_EXACT_BALANCE_BITS = 1024;

    private OmegaTelemetry() {}

    static void putBalance(CompoundTag snapshot, java.math.BigInteger balance) {
        if (balance == null) return;
        int bits = balance.bitLength();
        if (bits <= MAX_EXACT_BALANCE_BITS) {
            snapshot.putByteArray("balance", balance.toByteArray());
        } else {
            snapshot.putInt("balanceBits", bits);
        }
    }

    public static Component formatBalance(CompoundTag snapshot, OmegaPrecision.Mode mode, int digits) {
        int bits = snapshot.getInt("balanceBits");
        if (bits > MAX_EXACT_BALANCE_BITS) return PrimordialIdentity.text("balance_size", bits);
        var value = OmegaPrecision.fromCopy(snapshot.getByteArray("balance"));
        return Component.literal(mode == null ? value.compact(digits) : value.format(mode, digits));
    }

    public static CompoundTag capture(PrimordialOmegaEngineMachine engine) {
        return capture(engine, false);
    }

    public static CompoundTag capture(PrimordialOmegaEngineMachine engine, boolean terminal) {
        var logic = (PrimordialOmegaEngineRecipeLogic) engine.getRecipeLogic();
        var threads = logic.getRecipeThreadSnapshot();
        var formed = engine.isFormed();
        var balance = engine.getGridBalanceForDisplay();
        var work = logic.getRecipeThreadDisplay(0, terminal ? 5 : 0, true);
        var reason = logic.getWaitingReasonForDisplay();
        var value = new CompoundTag();
        String state = PrimordialIdentity.state(formed, threads.enabled(), threads.running(), threads.active(),
                threads.admissionBlocked() || logic.isWaiting());
        if (state.equals("running") && threads.running() >= threads.capacity() && threads.capacity() > 1) {
            state = "loaded";
        }
        if (formed && threads.enabled() && threads.running() == 0) {
            if (reason != null && reason.getContents() instanceof TranslatableContents content
                    && content.getKey().equals("gt_shanhai.machine.primordial_myriad_proliferation_core.link_locked")) {
                state = "fault";
            } else if (matches(logic, reason, RecipeResult.FAIL_NO_ENOUGH_EU_IN)) {
                state = "low_power";
            } else if (PrimordialThreadedRecipeLogic.isOutputWait(reason) || matches(logic, reason, RecipeResult.FAIL_OUTPUT)) {
                state = "blocked";
            } else if (matches(logic, reason, RecipeResult.FAIL_INPUT)
                    || matches(logic, reason, RecipeResult.FAIL_LACK_FLUID)) {
                state = "low_resources";
            }
        }
        value.putString("state", state);
        value.putBoolean("formed", formed);
        if (reason != null && formed && threads.enabled() && !state.equals("idle")) {
            value.putString("reason", Component.Serializer.toJson(reason));
        }
        value.putInt("running", threads.running());
        value.putLong("capacity", threads.capacity());
        value.putLong("configured", engine.getParallelRecipeThreadCount());
        value.putLong("parallel", formed ? logic.getRunningInputParallel() : 0);
        value.putLong("done", threads.completedBatches());
        value.putByteArray("draw", work.getByteArray("consumption"));
        value.putByteArray("supply", work.getByteArray("production"));
        value.putDouble("energyFactor", logic.energyFactorForDisplay());
        value.putDouble("timeFactor", logic.timeFactorForDisplay());
        putBalance(value, balance);

        var caps = engine.getCapabilitiesProxy();
        if (formed) {
            value.putInt("itemsIn", count(caps.get(IO.IN, ItemRecipeCapability.CAP)));
            value.putInt("itemsOut", count(caps.get(IO.OUT, ItemRecipeCapability.CAP)));
            value.putInt("fluidsIn", count(caps.get(IO.IN, FluidRecipeCapability.CAP)));
            value.putInt("fluidsOut", count(caps.get(IO.OUT, FluidRecipeCapability.CAP)));
        }
        value.putInt("modules", engine.getModuleSet().size());
        var enabled = new ListTag();
        for (var type : engine.getSelectedRecipeTypes()) enabled.add(StringTag.valueOf(type.registryName.getPath()));
        value.put("protocols", enabled);
        if (terminal) {
            value.put("runningProtocols", work.getList("runningProtocols", 8));
            value.put("blockedProtocols", work.getList("blockedProtocols", 8));
            value.put("tasks", work.getList("threads", 10));
            value.putInt("executionBatches", work.getInt("executionBatches"));
            value.putInt("waiting", work.getInt("waiting"));
        }
        return value;
    }

    private static boolean matches(PrimordialOmegaEngineRecipeLogic logic, Component reason, RecipeResult status) {
        return status.equals(logic.getRecipeStatus()) || status.equals(logic.getWorkingStatus())
                || reason != null && reason.equals(status.reason());
    }


    private static int count(java.util.Collection<?> ports) {
        return ports == null ? 0 : ports.size();
    }
}
