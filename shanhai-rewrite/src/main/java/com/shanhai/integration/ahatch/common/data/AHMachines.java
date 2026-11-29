// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.common.data;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.GTCEuAPI;
import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.data.RotationState;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.MachineDefinition;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.PartAbility;
import com.gregtechceu.gtceu.api.registry.registrate.MachineBuilder;
import com.gregtechceu.gtceu.client.renderer.machine.OverlayTieredMachineRenderer;
import com.gregtechceu.gtceu.client.renderer.machine.WorkableTieredHullMachineRenderer;
import com.gregtechceu.gtceu.common.machine.multiblock.part.FluidHatchPartMachine;
import com.gregtechceu.gtceu.utils.FormattingUtil;
import com.hepdd.gtmthings.GTMThings;
import com.lowdragmc.lowdraglib.LDLib;
import com.shanhai.integration.ahatch.common.AHRegistration;
import com.shanhai.integration.ahatch.common.machines.ConfigurableDualHatchPartMachine;
import com.shanhai.integration.ahatch.common.machines.ConfigurableFluidHatchPartMachine;
import com.shanhai.integration.ahatch.common.machines.ConfigurableItemBusPartMachine;
import com.shanhai.integration.ahatch.common.machines.LockItemOutputBus;
import com.shanhai.integration.ahatch.common.machines.NetEnergyHatchPartMachine;
import com.shanhai.integration.ahatch.common.machines.NetLaserHatchPartMachine;
import com.shanhai.integration.ahatch.common.machines.adaptivehatch.AdaptiveNetEnergyHatchPartMachine;
import com.shanhai.integration.ahatch.common.machines.adaptivehatch.AdaptiveNetEnergyTerminal;
import com.shanhai.integration.ahatch.common.machines.adaptivehatch.AdaptiveNetLaserHatchPartMachine;
import com.shanhai.integration.ahatch.config.AHConfig;
import com.shanhai.integration.ahatch.util.AHFormattingUtil;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.BiFunction;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;

public class AHMachines {
   public static final int[] ALL_TIERS = GTValues.tiersBetween(0, GTCEuAPI.isHighTier() ? 14 : 8);
   public static final int[] NET_TIERS = GTValues.tiersBetween(1, 14);
   public static final int[] NET_HIGH_TIERS = GTValues.tiersBetween(4, 14);
   public static final int[] NET_HIGH_TIERS2 = GTValues.tiersBetween(6, 14);
   public static final MachineDefinition[] LOCK_ITEM_OUTPUT_BUS = registerTieredMachines(
      "lock_item_output_bus",
      (x$0, x$1) -> new LockItemOutputBus(x$0, x$1),
      (tier, builder) -> builder.langValue(GTValues.VNF[tier] + " Output Bus")
         .rotationState(RotationState.ALL)
         .abilities(new PartAbility[]{PartAbility.EXPORT_ITEMS})
         .renderer(() -> new OverlayTieredMachineRenderer(tier, GTCEu.id("block/machine/part/item_bus.export")))
         .tooltips(
            new Component[]{
               Component.translatable("gtmadvancedhatch.machine.lock_item_output.tooltip"),
               Component.translatable("gtmadvancedhatch.machine.lock_item_output.tooltip2"),
               Component.translatable("gtceu.machine.item_bus.export.tooltip"),
               Component.empty()
                  .append(Component.translatable("gtmadvancedhatch.machine.item_storage_slot_capacity").withStyle(ChatFormatting.GOLD))
                  .append(
                     Component.literal(
                        "%d (x%d)".formatted(LockItemOutputBus.getLockItemOutputBusSlotLimit(tier), LockItemOutputBus.getLockItemOutputBusSlotLimit(tier) / 64)
                     )
                  ),
               Component.translatable("gtceu.universal.tooltip.item_storage_capacity", new Object[]{MachinesConstants.getLockItemOutputBusSlot(tier)})
            }
         )
         .compassNode("item_bus")
         .register(),
      GTValues.tiersBetween(0, GTCEuAPI.isHighTier() ? 14 : 8)
   );
   public static final MachineDefinition[] CONFIGURABLE_ITEM_INPUT_BUS_4X = registerConfigurableItemBuses(
      "configurable_item_bus", IO.IN, 4, ALL_TIERS, PartAbility.IMPORT_ITEMS
   );
   public static final MachineDefinition[] CONFIGURABLE_ITEM_INPUT_BUS_8X = registerConfigurableItemBuses(
      "configurable_item_bus", IO.IN, 8, NET_HIGH_TIERS, PartAbility.IMPORT_ITEMS
   );
   public static final MachineDefinition[] CONFIGURABLE_ITEM_INPUT_BUS_16X = registerConfigurableItemBuses(
      "configurable_item_bus", IO.IN, 16, NET_HIGH_TIERS, PartAbility.IMPORT_ITEMS
   );
   public static final MachineDefinition[] CONFIGURABLE_ITEM_OUTPUT_BUS_4X = registerConfigurableItemBuses(
      "configurable_item_bus", IO.OUT, 4, ALL_TIERS, PartAbility.EXPORT_ITEMS
   );
   public static final MachineDefinition[] CONFIGURABLE_ITEM_OUTPUT_BUS_8X = registerConfigurableItemBuses(
      "configurable_item_bus", IO.OUT, 8, NET_HIGH_TIERS, PartAbility.EXPORT_ITEMS
   );
   public static final MachineDefinition[] CONFIGURABLE_ITEM_OUTPUT_BUS_16X = registerConfigurableItemBuses(
      "configurable_item_bus", IO.OUT, 16, NET_HIGH_TIERS, PartAbility.EXPORT_ITEMS
   );
   public static final MachineDefinition[] CONFIGURABLE_FLUID_HATCH_IMPORT_1X = registerConfigurableFluidHatches(
      "configurable_fluid_hatch", IO.IN, FluidHatchPartMachine.INITIAL_TANK_CAPACITY_1X, 1, ALL_TIERS, PartAbility.IMPORT_FLUIDS, PartAbility.IMPORT_FLUIDS_1X
   );
   public static final MachineDefinition[] CONFIGURABLE_FLUID_HATCH_IMPORT_8X = registerConfigurableFluidHatches(
      "configurable_fluid_hatch",
      IO.IN,
      FluidHatchPartMachine.INITIAL_TANK_CAPACITY_1X,
      8,
      NET_HIGH_TIERS,
      PartAbility.IMPORT_FLUIDS,
      PartAbility.IMPORT_FLUIDS_1X
   );
   public static final MachineDefinition[] CONFIGURABLE_FLUID_HATCH_IMPORT_16X = registerConfigurableFluidHatches(
      "configurable_fluid_hatch",
      IO.IN,
      FluidHatchPartMachine.INITIAL_TANK_CAPACITY_1X,
      16,
      NET_HIGH_TIERS,
      PartAbility.IMPORT_FLUIDS,
      PartAbility.IMPORT_FLUIDS_1X
   );
   public static final MachineDefinition[] CONFIGURABLE_FLUID_HATCH_EXPORT_1X = registerConfigurableFluidHatches(
      "configurable_fluid_hatch", IO.OUT, FluidHatchPartMachine.INITIAL_TANK_CAPACITY_1X, 1, ALL_TIERS, PartAbility.EXPORT_FLUIDS, PartAbility.EXPORT_FLUIDS_1X
   );
   public static final MachineDefinition[] CONFIGURABLE_FLUID_HATCH_EXPORT_8X = registerConfigurableFluidHatches(
      "configurable_fluid_hatch",
      IO.OUT,
      FluidHatchPartMachine.INITIAL_TANK_CAPACITY_1X,
      8,
      NET_HIGH_TIERS,
      PartAbility.EXPORT_FLUIDS,
      PartAbility.EXPORT_FLUIDS_1X
   );
   public static final MachineDefinition[] CONFIGURABLE_FLUID_HATCH_EXPORT_16X = registerConfigurableFluidHatches(
      "configurable_fluid_hatch",
      IO.OUT,
      FluidHatchPartMachine.INITIAL_TANK_CAPACITY_1X,
      16,
      NET_HIGH_TIERS,
      PartAbility.EXPORT_FLUIDS,
      PartAbility.EXPORT_FLUIDS_1X
   );
   public static final MachineDefinition[] CONFIGURABLE_DUAL_HATCH_IMPORT_1P = registerConfigurableDualHatches(
      "configurable_dual_hatch", IO.IN, 1, FluidHatchPartMachine.INITIAL_TANK_CAPACITY_1X, NET_HIGH_TIERS, PartAbility.IMPORT_FLUIDS, PartAbility.IMPORT_ITEMS
   );
   public static final MachineDefinition[] CONFIGURABLE_DUAL_HATCH_EXPORT_1P = registerConfigurableDualHatches(
      "configurable_dual_hatch", IO.OUT, 1, FluidHatchPartMachine.INITIAL_TANK_CAPACITY_1X, NET_HIGH_TIERS, PartAbility.EXPORT_FLUIDS, PartAbility.EXPORT_ITEMS
   );
   public static final MachineDefinition[] CONFIGURABLE_DUAL_HATCH_IMPORT_16P = registerConfigurableDualHatches(
      "configurable_dual_hatch", IO.IN, 16, FluidHatchPartMachine.INITIAL_TANK_CAPACITY_1X, NET_HIGH_TIERS, PartAbility.IMPORT_FLUIDS, PartAbility.IMPORT_ITEMS
   );
   public static final MachineDefinition[] CONFIGURABLE_DUAL_HATCH_EXPORT_16P = registerConfigurableDualHatches(
      "configurable_dual_hatch",
      IO.OUT,
      16,
      FluidHatchPartMachine.INITIAL_TANK_CAPACITY_1X,
      NET_HIGH_TIERS,
      PartAbility.EXPORT_FLUIDS,
      PartAbility.EXPORT_ITEMS
   );
   public static final Set<MachineDefinition> ALL_NET_ENERGY_OUTPUT_HATCH = new HashSet<>();
   public static final Set<MachineDefinition> ALL_NET_ENERGY_INPUT_HATCH = new HashSet<>();
   public static final Set<MachineDefinition> ALL_NET_LASER_OUTPUT_HATCH = new HashSet<>();
   public static final Set<MachineDefinition> ALL_NET_LASER_INPUT_HATCH = new HashSet<>();
   public static MachineDefinition[] NET_ENERGY_INPUT_HATCH = registerNetEnergyHatch(IO.IN, 2, PartAbility.INPUT_ENERGY, NET_TIERS);
   public static MachineDefinition[] NET_ENERGY_INPUT_HATCH_4A = registerNetEnergyHatch(IO.IN, 4, PartAbility.INPUT_ENERGY, NET_TIERS);
   public static MachineDefinition[] NET_ENERGY_INPUT_HATCH_16A = registerNetEnergyHatch(IO.IN, 16, PartAbility.INPUT_ENERGY, NET_TIERS);
   public static MachineDefinition[] NET_ENERGY_INPUT_HATCH_64A = registerNetEnergyHatch(IO.IN, 64, PartAbility.INPUT_ENERGY, NET_HIGH_TIERS);
   public static MachineDefinition[] NET_ENERGY_OUTPUT_HATCH = registerNetEnergyHatch(IO.OUT, 2, PartAbility.OUTPUT_ENERGY, NET_TIERS);
   public static MachineDefinition[] NET_ENERGY_OUTPUT_HATCH_4A = registerNetEnergyHatch(IO.OUT, 4, PartAbility.OUTPUT_ENERGY, NET_TIERS);
   public static MachineDefinition[] NET_ENERGY_OUTPUT_HATCH_16A = registerNetEnergyHatch(IO.OUT, 16, PartAbility.OUTPUT_ENERGY, NET_TIERS);
   public static MachineDefinition[] NET_ENERGY_OUTPUT_HATCH_64A = registerNetEnergyHatch(IO.OUT, 64, PartAbility.OUTPUT_ENERGY, NET_HIGH_TIERS);
   public static MachineDefinition[] NET_ENERGY_INPUT_HATCH_16384A = registerNetEnergyHatch(IO.IN, 16384, PartAbility.INPUT_ENERGY, NET_HIGH_TIERS2);
   public static MachineDefinition[] NET_ENERGY_INPUT_HATCH_65536A = registerNetEnergyHatch(IO.IN, 65536, PartAbility.INPUT_ENERGY, NET_HIGH_TIERS2);
   public static MachineDefinition[] NET_ENERGY_OUTPUT_HATCH_16384A = registerNetEnergyHatch(IO.OUT, 16384, PartAbility.OUTPUT_ENERGY, NET_HIGH_TIERS2);
   public static MachineDefinition[] NET_ENERGY_OUTPUT_HATCH_65536A = registerNetEnergyHatch(IO.OUT, 65536, PartAbility.OUTPUT_ENERGY, NET_HIGH_TIERS2);
   public static MachineDefinition[] NET_ENERGY_INPUT_HATCH_256A = registerNetLaserHatch(IO.IN, 256, PartAbility.INPUT_LASER, NET_HIGH_TIERS);
   public static MachineDefinition[] NET_ENERGY_INPUT_HATCH_1024A = registerNetLaserHatch(IO.IN, 1024, PartAbility.INPUT_LASER, NET_HIGH_TIERS);
   public static MachineDefinition[] NET_ENERGY_INPUT_HATCH_4096A = registerNetLaserHatch(IO.IN, 4096, PartAbility.INPUT_LASER, NET_HIGH_TIERS);
   public static MachineDefinition[] NET_LASER_INPUT_HATCH_16384A = registerNetLaserHatch(IO.IN, 16384, PartAbility.INPUT_LASER, NET_HIGH_TIERS);
   public static MachineDefinition[] NET_LASER_INPUT_HATCH_65536A = registerNetLaserHatch(IO.IN, 65536, PartAbility.INPUT_LASER, NET_HIGH_TIERS);
   public static MachineDefinition[] NET_ENERGY_OUTPUT_HATCH_256A = registerNetLaserHatch(IO.OUT, 256, PartAbility.OUTPUT_LASER, NET_HIGH_TIERS);
   public static MachineDefinition[] NET_ENERGY_OUTPUT_HATCH_1024A = registerNetLaserHatch(IO.OUT, 1024, PartAbility.OUTPUT_LASER, NET_HIGH_TIERS);
   public static MachineDefinition[] NET_ENERGY_OUTPUT_HATCH_4096A = registerNetLaserHatch(IO.OUT, 4096, PartAbility.OUTPUT_LASER, NET_HIGH_TIERS);
   public static MachineDefinition[] NET_LASER_OUTPUT_HATCH_16384A = registerNetLaserHatch(IO.OUT, 16384, PartAbility.OUTPUT_LASER, NET_HIGH_TIERS);
   public static MachineDefinition[] NET_LASER_OUTPUT_HATCH_65536A = registerNetLaserHatch(IO.OUT, 65536, PartAbility.OUTPUT_LASER, NET_HIGH_TIERS);
   public static MachineDefinition ADAPTIVE_NET_ENERGY_INPUT_HATCH = AHRegistration.registrate
      .machine("adaptive_net_energy_input_hatch", holder -> new AdaptiveNetEnergyHatchPartMachine(holder, IO.IN))
      .rotationState(RotationState.ALL)
      .renderer(() -> new OverlayTieredMachineRenderer(14, GTMThings.id("block/machine/part/energy_hatch.input")))
      .abilities(new PartAbility[]{PartAbility.INPUT_ENERGY})
      .compassNode("energy_hatch")
      .tier(14)
      .register();
   public static MachineDefinition ADAPTIVE_NET_ENERGY_OUTPUT_HATCH = AHRegistration.registrate
      .machine("adaptive_net_energy_output_hatch", holder -> new AdaptiveNetEnergyHatchPartMachine(holder, IO.OUT))
      .rotationState(RotationState.ALL)
      .renderer(() -> new OverlayTieredMachineRenderer(14, GTMThings.id("block/machine/part/energy_hatch.output")))
      .abilities(new PartAbility[]{PartAbility.OUTPUT_ENERGY})
      .compassNode("energy_hatch")
      .tier(14)
      .register();
   public static MachineDefinition ADAPTIVE_NET_LASER_INPUT_HATCH = AHRegistration.registrate
      .machine("adaptive_net_laser_target_hatch", holder -> new AdaptiveNetLaserHatchPartMachine(holder, IO.IN))
      .rotationState(RotationState.ALL)
      .renderer(() -> new OverlayTieredMachineRenderer(14, GTMThings.id("block/machine/part/laser_hatch.target")))
      .abilities(new PartAbility[]{PartAbility.INPUT_LASER})
      .compassNode("energy_hatch")
      .tier(14)
      .register();
   public static MachineDefinition ADAPTIVE_NET_LASER_OUTPUT_HATCH = AHRegistration.registrate
      .machine("adaptive_net_laser_source_hatch", holder -> new AdaptiveNetLaserHatchPartMachine(holder, IO.OUT))
      .rotationState(RotationState.ALL)
      .renderer(() -> new OverlayTieredMachineRenderer(14, GTMThings.id("block/machine/part/laser_hatch.target")))
      .abilities(new PartAbility[]{PartAbility.OUTPUT_LASER})
      .compassNode("energy_hatch")
      .tier(14)
      .register();
   public static MachineDefinition ADAPTIVE_NET_ENERGY_TERMINAL = AHRegistration.registrate
      .machine("adaptive_net_energy_terminal", AdaptiveNetEnergyTerminal::new)
      .rotationState(RotationState.NON_Y_AXIS)
      .renderer(() -> new WorkableTieredHullMachineRenderer(14, GTMThings.id("block/machines/wireless_energy_monitor")))
      .compassNodeSelf()
      .tier(14)
      .register();

   public static MachineDefinition[] registerTieredMachines(
      String name,
      BiFunction<IMachineBlockEntity, Integer, MetaMachine> factory,
      BiFunction<Integer, MachineBuilder<MachineDefinition>, MachineDefinition> builder,
      int... tiers
   ) {
      MachineDefinition[] definitions = new MachineDefinition[GTValues.TIER_COUNT];

      for (int tier : tiers) {
         MachineBuilder<MachineDefinition> register = AHRegistration.registrate
            .machine(GTValues.VN[tier].toLowerCase(Locale.ROOT) + "_" + name, holder -> factory.apply(holder, tier))
            .tier(tier);
         definitions[tier] = builder.apply(tier, register);
      }

      return definitions;
   }

   public static MachineDefinition[] registerConfigurableItemBuses(String name, IO io, int slots, int[] tiers, PartAbility... abilities) {
      String multi = slots == 1 ? "" : "_%dx".formatted(slots);
      String renderPath = "block/machine/part/item_bus." + (io == IO.IN ? "import" : "export");
      return registerTieredMachines(
         name + (io == IO.IN ? "_input" : "_output") + multi,
         (holder, tier) -> new ConfigurableItemBusPartMachine(holder, tier, io, slots),
         (tier, builder) -> {
            builder.rotationState(RotationState.ALL)
               .renderer(() -> new OverlayTieredMachineRenderer(tier, GTCEu.id(renderPath)))
               .abilities(abilities)
               .compassNode("item_bus")
               .tooltipBuilder(
                  (itemStack, components) -> {
                     if (tier == 14 && slots == 16) {
                        components.add(
                           AHFormattingUtil.getRainbowScrollComponent(
                                 Component.translatable("gtmadvancedhatch.machine.great_job.tooltip2").getString(), AHFormattingUtil.RainbowSpeed.FAST2, false
                              )
                              .withStyle(ChatFormatting.BOLD)
                        );
                     }

                     components.addAll(
                        List.of(
                           Component.translatable("gtceu.machine.fluid_hatch." + (io == IO.IN ? "import" : "export") + ".tooltip"),
                           Component.translatable("gtmadvancedhatch.machine.configurable_hatch.tooltip"),
                           Component.translatable("gtceu.machine.item_bus.export.tooltip"),
                           Component.empty()
                              .append(Component.translatable("gtmadvancedhatch.machine.item_storage_slot_capacity").withStyle(ChatFormatting.GOLD))
                              .append(
                                 Component.literal(
                                    "%s (x%d)"
                                       .formatted(
                                          AHFormattingUtil.formatLongToShort(ConfigurableItemBusPartMachine.getSlotCapacity(tier), 10240L),
                                          ConfigurableItemBusPartMachine.getSlotCapacity(tier) / 64
                                       )
                                 )
                              ),
                           Component.translatable("gtceu.universal.tooltip.item_storage_capacity", new Object[]{slots})
                        )
                     );
                  }
               );
            return builder.register();
         },
         tiers
      );
   }

   public static MachineDefinition[] registerConfigurableFluidHatches(
      String name, IO io, long initialCapacity, int slots, int[] tiers, PartAbility... abilities
   ) {
      String multi = slots == 1 ? "" : "_%dx".formatted(slots);
      String render_multi = slots == 1 ? "" : (slots == 8 ? "_4x" : (slots == 16 ? "_9x" : "_%dx".formatted(slots)));
      String renderPath = "block/machine/part/fluid_hatch." + (io == IO.IN ? "import" : "export") + render_multi;
      return registerTieredMachines(
         name + (io == IO.IN ? "_input" : "_output") + multi,
         (holder, tier) -> new ConfigurableFluidHatchPartMachine(holder, tier, io, initialCapacity, slots),
         (tier, builder) -> {
            builder.rotationState(RotationState.ALL)
               .renderer(() -> new OverlayTieredMachineRenderer(tier, GTCEu.id(renderPath)))
               .abilities(abilities)
               .compassNode("fluid_hatch")
               .tooltipBuilder(
                  (itemStack, components) -> {
                     if (tier == 14 && slots == 16) {
                        components.add(
                           AHFormattingUtil.getRainbowScrollComponent(
                                 Component.translatable("gtmadvancedhatch.machine.great_job.tooltip2").getString(), AHFormattingUtil.RainbowSpeed.FAST2, false
                              )
                              .withStyle(ChatFormatting.BOLD)
                        );
                     }

                     components.addAll(
                        List.of(
                           Component.translatable("gtceu.machine.fluid_hatch." + (io == IO.IN ? "import" : "export") + ".tooltip"),
                           Component.translatable("gtmadvancedhatch.machine.configurable_hatch.tooltip"),
                           Component.translatable("gtmadvancedhatch.machine.configurable_fluid_hatch.tooltip.0")
                        )
                     );
                     if (slots == 1) {
                        components.add(
                           Component.translatable(
                              "gtmadvancedhatch.machine.fluid_storage_capacity.tooltip",
                              new Object[]{
                                 AHFormattingUtil.formatLongBucketsToShort(ConfigurableFluidHatchPartMachine.getTankCapacity(initialCapacity, tier), 1024000L)
                              }
                           )
                        );
                     } else {
                        components.add(
                           Component.translatable(
                              "gtmadvancedhatch.machine.fluid_storage_capacity_multi.tooltip",
                              new Object[]{
                                 slots,
                                 AHFormattingUtil.formatLongBucketsToShort(ConfigurableFluidHatchPartMachine.getTankCapacity(initialCapacity, tier), 1024000L)
                              }
                           )
                        );
                     }
                  }
               );
            return builder.register();
         },
         tiers
      );
   }

   public static MachineDefinition[] registerConfigurableDualHatches(String name, IO io, int page, long initialCapacity, int[] tiers, PartAbility... abilities) {
      String multi = page == 1 ? "" : "_%dp".formatted(page);
      String renderPath = "block/machine/part/dual_hatch." + (io == IO.IN ? "import" : "export");
      return registerTieredMachines(
         name + (io == IO.IN ? "_input" : "_output") + multi,
         (holder, tier) -> new ConfigurableDualHatchPartMachine(holder, tier, io, page, initialCapacity),
         (tier, builder) -> {
            builder.rotationState(RotationState.ALL)
               .renderer(() -> new OverlayTieredMachineRenderer(tier, GTCEu.id(renderPath)))
               .abilities(abilities)
               .compassNodeSelf()
               .tooltipBuilder(
                  (itemStack, components) -> {
                     if (tier == 14 && page == 16) {
                        components.add(
                           AHFormattingUtil.getRainbowScrollComponent(
                                 Component.translatable("gtmadvancedhatch.machine.great_job.tooltip3").getString(), AHFormattingUtil.RainbowSpeed.FAST2, false
                              )
                              .withStyle(ChatFormatting.BOLD)
                        );
                     }

                     components.addAll(
                        List.of(
                           Component.translatable("gtceu.machine.dual_hatch." + (io == IO.IN ? "import" : "export") + ".tooltip"),
                           Component.translatable("gtmadvancedhatch.machine.configurable_hatch.tooltip"),
                           Component.translatable("gtmadvancedhatch.machine.configurable_fluid_hatch.tooltip.0"),
                           Component.translatable(
                              "gtmadvancedhatch.machine.fluid_storage_capacity_multi.tooltip",
                              new Object[]{
                                 page * 8,
                                 AHFormattingUtil.formatLongBucketsToShort(ConfigurableFluidHatchPartMachine.getTankCapacity(initialCapacity, tier), 1024000L)
                              }
                           ),
                           Component.empty()
                              .append(Component.translatable("gtmadvancedhatch.machine.item_storage_slot_capacity").withStyle(ChatFormatting.GOLD))
                              .append(
                                 Component.literal(
                                    "%s (x%d)"
                                       .formatted(
                                          AHFormattingUtil.formatLongToShort(ConfigurableItemBusPartMachine.getSlotCapacity(tier), 10240L),
                                          ConfigurableItemBusPartMachine.getSlotCapacity(tier) / 64
                                       )
                                 )
                              ),
                           Component.translatable("gtceu.universal.tooltip.item_storage_capacity", new Object[]{page * 8})
                        )
                     );
                  }
               );
            return builder.register();
         },
         tiers
      );
   }

   public static MachineDefinition[] registerNetEnergyHatch(IO io, int amperage, PartAbility ability, int[] tiers) {
      String name = io == IO.IN ? "input" : "output";
      String finalRender = getRender(amperage);
      MachineDefinition[] energyHatches = registerTieredMachines(
         amperage + "a_net_energy_" + name + "_hatch",
         (holder, tier) -> new NetEnergyHatchPartMachine(holder, tier, io, amperage),
         (tier, builder) -> builder.langValue(GTValues.VNF[tier] + (io == IO.IN ? " Energy Hatch" : " Dynamo Hatch"))
            .rotationState(RotationState.ALL)
            .abilities(new PartAbility[]{ability})
            .tooltips(
               new Component[]{
                  Component.translatable("gtmadvancedhatch.machine.net_energy_hatch." + name + ".tooltip"),
                  Component.translatable("gtmthings.machine.energy_hatch." + name + ".tooltip"),
                  Component.translatable("gtmthings.machine.wireless_energy_hatch." + name + ".tooltip")
               }
            )
            .renderer(() -> new OverlayTieredMachineRenderer(tier, GTMThings.id("block/machine/part/" + finalRender)))
            .compassNode("energy_hatch")
            .register(),
         tiers
      );
      if (io == IO.IN) {
         Collections.addAll(ALL_NET_ENERGY_INPUT_HATCH, energyHatches);
      } else {
         Collections.addAll(ALL_NET_ENERGY_OUTPUT_HATCH, energyHatches);
      }

      return energyHatches;
   }

   public static MachineDefinition[] registerNetLaserHatch(IO io, int amperage, PartAbility ability, int[] tiers) {
      String name = io == IO.IN ? "target" : "source";
      String finalRender = getRender(amperage);
      MachineDefinition[] laserHatches = registerTieredMachines(
         amperage + "a_net_laser_" + name + "_hatch",
         (holder, tier) -> new NetLaserHatchPartMachine(holder, tier, io, amperage),
         (tier, builder) -> {
            MachineBuilder<MachineDefinition> machineBuilder = builder.langValue(
                  GTValues.VNF[tier] + " " + FormattingUtil.formatNumbers(amperage) + "A Laser " + FormattingUtil.toEnglishName(name) + " Hatch"
               )
               .rotationState(RotationState.ALL)
               .abilities(new PartAbility[]{ability})
               .renderer(() -> new OverlayTieredMachineRenderer(tier, GTMThings.id("block/machine/part/" + finalRender)))
               .compassNode("laser_hatch." + name)
               .tooltipBuilder(
                  (itemStack, components) -> {
                     if (amperage == Integer.MAX_VALUE) {
                        components.add(
                           AHFormattingUtil.getRainbowScrollComponent(
                                 Component.translatable("gtmadvancedhatch.machine.great_job.tooltip").getString(), AHFormattingUtil.RainbowSpeed.FAST2, false
                              )
                              .withStyle(ChatFormatting.BOLD)
                        );
                     }

                     components.addAll(
                        List.of(
                           Component.translatable("gtmadvancedhatch.machine.net_energy_hatch." + name + ".tooltip"),
                           Component.translatable("gtmthings.machine.energy_hatch." + name + ".tooltip"),
                           Component.translatable("gtmthings.machine.wireless_energy_hatch." + name + ".tooltip")
                        )
                     );
                     if (amperage >= 16777216 && !LDLib.isModLoaded("gtlcore") && AHConfig.INSTANCE.isDisplayNoFixCrashWarning) {
                        components.add(Component.translatable("gtmadvancedhatch.machine.no_fix_crash_warning.tooltip"));
                     }
                  }
               );
            return machineBuilder.register();
         },
         tiers
      );
      if (io == IO.IN) {
         Collections.addAll(ALL_NET_LASER_INPUT_HATCH, laserHatches);
      } else {
         Collections.addAll(ALL_NET_LASER_OUTPUT_HATCH, laserHatches);
      }

      return laserHatches;
   }

   @NotNull
   public static String getRender(int amperage) {
      String render = "wireless_energy_hatch";

      return switch (amperage) {
         case 2 -> render;
         case 4 -> render + "_4a";
         case 16 -> render + "_16a";
         case 64 -> render + "_64a";
         default -> "wireless_laser_hatch.target";
      };
   }

   public static void init() {
   }

   static {
      AHRegistration.registrate.creativeModeTab(() -> AHTabs.BASE_TAB);
   }
}
