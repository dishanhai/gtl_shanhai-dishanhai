package com.dishanhai.gt_shanhai.integration.jade.provider;

import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterControllerMachine;
import com.dishanhai.gt_shanhai.common.engineering.EngineeringCatalog;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarEngineering;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarTierBlock;
import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;
import net.minecraftforge.registries.ForgeRegistries;

import java.math.BigInteger;
import java.text.NumberFormat;
import java.util.Locale;

public enum StellarEvolutionJadeProvider implements IBlockComponentProvider, IServerDataProvider<BlockAccessor> {
    INSTANCE;

    private static final ResourceLocation UID = new ResourceLocation("gt_shanhai", "stellar_evolution");
    static final String DATA = "gtShanhaiStellarEvolution";
    static final String HARVEST = "lastHarvest";
    private static final String TEXT = "gt_shanhai.star_lifter.evolution.";

    @Override public ResourceLocation getUid() { return UID; }

    @Override
    public void appendServerData(CompoundTag data, BlockAccessor accessor) {
        if (!(accessor.getLevel() instanceof ServerLevel level)
                || !(accessor.getBlockEntity() instanceof MetaMachineBlockEntity be)
                || !(be.getMetaMachine() instanceof StarLifterControllerMachine machine)) return;
        var summary = machine.stellarEvolutionSummary(level);
        if (!summary.isEmpty()) {
            var receipt = machine.stellarLastHarvest(level);
            if (!receipt.isEmpty()) summary.put(HARVEST, receipt);
            data.put(DATA, summary);
        }
    }

    @Override
    public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
        var state = accessor.getBlockState();
        var product = EngineeringCatalog.product(ForgeRegistries.BLOCKS.getKey(state.getBlock()));
        if (product != null) {
            tooltip.add(Component.translatable(EngineeringCatalog.TEXT + "model", product.getModel(), product.getRevisionCode()));
            tooltip.add(Component.translatable("gt_shanhai.uuhi.signature"));
        }
        if (state.hasProperty(StellarTierBlock.TIER)) {
            tooltip.add(Component.translatable(TEXT + "tier", state.getValue(StellarTierBlock.TIER)));
            return;
        }
        var summary = accessor.getServerData().getCompound(DATA);
        if (summary.isEmpty()) return;
        tooltip.add(Component.translatable(TEXT + "tier", summary.getInt("tier")));
        tooltip.add(Component.translatable(TEXT + "stage", stage(summary.getInt("stage")), stage(summary.getInt("operating"))));
        var format = NumberFormat.getIntegerInstance(Locale.ROOT);
        tooltip.add(Component.translatable(TEXT + "parallel_compared", format.format(summary.getLong("parallel")),
                format.format(summary.getLong("theoretical"))));
        if (summary.getBoolean("catalystMismatch")) {
            tooltip.add(Component.translatable("gt_shanhai.star_lifter.terminal.recipe.catalyst_mismatch")
                    .withStyle(ChatFormatting.YELLOW));
        }
        if (accessor.showDetails()) {
            for (var certification : StellarEngineering.certifications(summary.getBoolean("online"), summary.getLong("batch"),
                    StellarEngineering.readStage(summary, "stage"), StellarEngineering.readStage(summary, "operating"), "", false)) {
                tooltip.add(StellarEngineering.certification(certification));
            }
            tooltip.add(Component.translatable(TEXT + "reserve", format.format(new BigInteger(summary.getString("remaining")))));
            tooltip.add(Component.translatable(TEXT + "research", format.format(new BigInteger(summary.getString("research")))));
            tooltip.add(Component.translatable(TEXT + "limit", Component.translatable(TEXT + "limit." + summary.getString("limit"))));
        }
    }

    private static String stage(int value) { return value < 0 ? "—" : value == 14 ? "Ω" : "T" + value; }
}
