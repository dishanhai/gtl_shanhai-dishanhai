package com.dishanhai.gt_shanhai.common.machine.primordial;

import com.gregtechceu.gtceu.api.capability.recipe.FluidRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gtladd.gtladditions.utils.CommonUtils;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.gtlcore.gtlcore.api.recipe.RecipeResult;

/** Server-side display data shared by the container and Jade. */
public final class OmegaTelemetry {
    private OmegaTelemetry() {}

    public static CompoundTag capture(PrimordialOmegaEngineMachine engine) {
        var logic = (PrimordialOmegaEngineRecipeLogic) engine.getRecipeLogic();
        var threads = logic.getRecipeThreadSnapshot();
        var formed = engine.isFormed();
        var balance = engine.getGridBalanceForDisplay();
        var power = logic.getRecipeThreadDisplay(0, 0);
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
            } else if (logic.getRecipeStatus() == RecipeResult.FAIL_NO_ENOUGH_EU_IN
                    || logic.getWorkingStatus() == RecipeResult.FAIL_NO_ENOUGH_EU_IN) {
                state = "low_power";
            }
        }
        value.putString("state", state);
        value.putBoolean("formed", formed);
        if (reason != null && (state.equals("waiting") || state.equals("fault"))) {
            value.putString("reason", Component.Serializer.toJson(reason));
        }
        value.putInt("running", threads.running());
        value.putLong("capacity", threads.capacity());
        value.putLong("configured", engine.getParallelRecipeThreadCount());
        value.putLong("parallel", formed ? logic.getRunningInputParallel() : 0);
        value.putLong("done", threads.completedBatches());
        value.putString("draw", power.getString("consumption"));
        value.putString("supply", power.getString("production"));
        value.putDouble("energyFactor", logic.energyFactorForDisplay());
        value.putDouble("timeFactor", logic.timeFactorForDisplay());
        if (balance != null) value.putString("balance", CommonUtils.formatBigIntegerFixed(balance));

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
        return value;
    }

    private static int count(java.util.Collection<?> ports) {
        return ports == null ? 0 : ports.size();
    }
}
