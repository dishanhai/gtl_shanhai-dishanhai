package com.dishanhai.gt_shanhai.common.machine.primordial.module.generator;

import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.hepdd.gtmthings.api.misc.GlobalVariableStorage;
import com.hepdd.gtmthings.api.misc.WirelessEnergyManager;
import com.hepdd.gtmthings.data.WirelessEnergySavaedData;
import com.hepdd.gtmthings.utils.TeamUtil;
import com.mojang.logging.LogUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;

import java.math.BigInteger;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/** GTMThings stores each team's balance as one decimal StringTag (unsigned-short UTF byte count). */
public final class PrimordialWirelessCredit {
    private static final BigInteger LIMIT = BigInteger.TEN.pow(65_535); // exclusive, ASCII digits

    public enum Block {
        CIRCUIT("circuit"), FULL("full"), UNAVAILABLE("unavailable");

        final String key;
        Block(String suffix) { this.key = "gt_shanhai.primordial.grid." + suffix; }
        Component message() { return Component.translatable(key); }
    }

    private PrimordialWirelessCredit() {}

    static boolean fitsPowerOfTwo(int exponent) {
        // LIMIT is not itself a power of two. Avoid allocating the rejected circuit's huge BigInteger.
        return exponent >= 0 && exponent < LIMIT.bitLength();
    }

    public static Block check(BigInteger balance, BigInteger amount) {
        // getUserEU normalises negative values to zero. Never repair the ledger during a capacity check.
        if (balance == null || balance.signum() < 0 || amount == null || amount.signum() <= 0) {
            return Block.UNAVAILABLE;
        }
        int bits = Math.max(balance.bitLength(), amount.bitLength());
        if (bits < LIMIT.bitLength() - 1) return null;
        return bits > LIMIT.bitLength() || balance.add(amount).compareTo(LIMIT) >= 0 ? Block.FULL : null;
    }

    private static UUID team(MetaMachine machine, UUID owner) {
        if (owner == null || !(machine.getLevel() instanceof ServerLevel level)
                || !level.getServer().isSameThread() || WirelessEnergySavaedData.INSTANCE == null) {
            return null;
        }
        return TeamUtil.getTeamUUID(owner);
    }

    public static BigInteger balance(MetaMachine machine, UUID owner) {
        try {
            UUID team = team(machine, owner);
            return team == null ? null : GlobalVariableStorage.GlobalEnergy.getOrDefault(team, BigInteger.ZERO);
        } catch (RuntimeException error) {
            report(error);
            return null;
        }
    }

    /** Re-check on the server thread at the actual write, not just when admitting the recipe. */
    public static Block deposit(MetaMachine machine, UUID owner, BigInteger amount) {
        try {
            UUID team = team(machine, owner);
            if (team == null) return Block.UNAVAILABLE;
            return deposit(GlobalVariableStorage.GlobalEnergy, team, amount,
                    () -> WirelessEnergyManager.addEUToGlobalEnergyMap(owner, amount, machine));
        } catch (RuntimeException error) {
            report(error);
            return Block.UNAVAILABLE;
        }
    }

    static Block deposit(Map<UUID, BigInteger> ledger, UUID team, BigInteger amount, BooleanSupplier write) {
        BigInteger before = ledger.getOrDefault(team, BigInteger.ZERO);
        Block blocked = check(before, amount);
        if (blocked != null) return blocked;
        try {
            if (write.getAsBoolean()) return null;
        } catch (RuntimeException error) {
            report(error);
        }
        // A downstream hook can fail after the native ledger was updated. Do not retry a paid tick.
        return before.add(amount).equals(ledger.get(team)) ? null : Block.UNAVAILABLE;
    }

    private static long lastError;
    private static void report(RuntimeException error) {
        long now = System.nanoTime();
        if (lastError == 0 || now - lastError > 60_000_000_000L) {
            lastError = now;
            LogUtils.getLogger().warn("Generator could not confirm wireless energy credit", error);
        }
    }
}
