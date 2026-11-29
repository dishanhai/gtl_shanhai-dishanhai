// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.integration.gtlcore;

import com.gregtechceu.gtceu.api.GTCEuAPI;
import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.machine.MachineDefinition;
import com.gregtechceu.gtceu.api.machine.multiblock.PartAbility;
import com.gtladd.gtladditions.common.machine.GTLAddMachines;
import com.hepdd.gtmthings.data.WirelessMachines;
import com.lowdragmc.lowdraglib.LDLib;
import com.shanhai.integration.ahatch.common.AHRegistration;
import com.shanhai.integration.ahatch.common.data.AHMachines;
import com.shanhai.integration.ahatch.common.data.AHTabs;

public class ExGTLMachines {
   public static final int[] HIGHEST_TIERS = GTCEuAPI.isHighTier() ? GTValues.tiersBetween(13, 14) : GTValues.tiersBetween(7, 8);
   public static final MachineDefinition[] NET_ENERGY_INPUT_HATCH_262144A = AHMachines.registerNetEnergyHatch(
      IO.IN, 262144, PartAbility.INPUT_ENERGY, AHMachines.NET_HIGH_TIERS2
   );
   public static final MachineDefinition[] NET_ENERGY_INPUT_HATCH_1048576A = AHMachines.registerNetEnergyHatch(
      IO.IN, 1048576, PartAbility.INPUT_ENERGY, AHMachines.NET_HIGH_TIERS2
   );
   public static final MachineDefinition[] NET_ENERGY_OUTPUT_HATCH_262144A = AHMachines.registerNetEnergyHatch(
      IO.OUT, 262144, PartAbility.OUTPUT_ENERGY, AHMachines.NET_HIGH_TIERS2
   );
   public static final MachineDefinition[] NET_ENERGY_OUTPUT_HATCH_1048576A = AHMachines.registerNetEnergyHatch(
      IO.OUT, 1048576, PartAbility.OUTPUT_ENERGY, AHMachines.NET_HIGH_TIERS2
   );
   public static final MachineDefinition[] NET_LASER_INPUT_HATCH_262144A = AHMachines.registerNetLaserHatch(
      IO.IN, 262144, PartAbility.INPUT_LASER, AHMachines.NET_HIGH_TIERS
   );
   public static final MachineDefinition[] NET_LASER_INPUT_HATCH_1048576A = AHMachines.registerNetLaserHatch(
      IO.IN, 1048576, PartAbility.INPUT_LASER, AHMachines.NET_HIGH_TIERS
   );
   public static final MachineDefinition[] NET_ENERGY_INPUT_HATCH_4194304A = AHMachines.registerNetLaserHatch(
      IO.IN, 4194304, PartAbility.INPUT_LASER, AHMachines.NET_HIGH_TIERS
   );
   public static final MachineDefinition[] NET_ENERGY_INPUT_HATCH_16777216A = AHMachines.registerNetLaserHatch(
      IO.IN, 16777216, PartAbility.INPUT_LASER, HIGHEST_TIERS
   );
   public static final MachineDefinition[] NET_ENERGY_INPUT_HATCH_67108864A = AHMachines.registerNetLaserHatch(
      IO.IN, 67108864, PartAbility.INPUT_LASER, HIGHEST_TIERS
   );
   public static final MachineDefinition[] NET_ENERGY_INPUT_HATCH_2147483647A = AHMachines.registerNetLaserHatch(
      IO.IN, Integer.MAX_VALUE, PartAbility.INPUT_LASER, HIGHEST_TIERS
   );
   public static final MachineDefinition[] NET_LASER_OUTPUT_HATCH_262144A = AHMachines.registerNetLaserHatch(
      IO.OUT, 262144, PartAbility.OUTPUT_LASER, AHMachines.NET_HIGH_TIERS
   );
   public static final MachineDefinition[] NET_LASER_OUTPUT_HATCH_1048576A = AHMachines.registerNetLaserHatch(
      IO.OUT, 1048576, PartAbility.OUTPUT_LASER, AHMachines.NET_HIGH_TIERS
   );
   public static final MachineDefinition[] NET_ENERGY_OUTPUT_HATCH_4194304A = AHMachines.registerNetLaserHatch(
      IO.OUT, 4194304, PartAbility.OUTPUT_LASER, AHMachines.NET_HIGH_TIERS
   );
   public static final MachineDefinition[] NET_ENERGY_OUTPUT_HATCH_16777216A = AHMachines.registerNetLaserHatch(
      IO.OUT, 16777216, PartAbility.OUTPUT_LASER, HIGHEST_TIERS
   );
   public static final MachineDefinition[] NET_ENERGY_OUTPUT_HATCH_67108864A = AHMachines.registerNetLaserHatch(
      IO.OUT, 67108864, PartAbility.OUTPUT_LASER, HIGHEST_TIERS
   );
   public static final MachineDefinition[] NET_ENERGY_OUTPUT_HATCH_2147483647A = AHMachines.registerNetLaserHatch(
      IO.OUT, Integer.MAX_VALUE, PartAbility.OUTPUT_LASER, HIGHEST_TIERS
   );
   public static MachineDefinition[] WIRELESS_ENERGY_INPUT_HATCH_16777216A;
   public static MachineDefinition[] WIRELESS_ENERGY_INPUT_HATCH_67108864A;
   public static MachineDefinition[] WIRELESS_ENERGY_OUTPUT_HATCH_16777216A;
   public static MachineDefinition[] WIRELESS_ENERGY_OUTPUT_HATCH_67108863A;

   public static void init() {
      if (!LDLib.isModLoaded("gtladditions")) {
         WIRELESS_ENERGY_INPUT_HATCH_16777216A = WirelessMachines.registerWirelessLaserHatch(IO.IN, 16777216, PartAbility.INPUT_LASER, HIGHEST_TIERS);
         WIRELESS_ENERGY_INPUT_HATCH_67108864A = WirelessMachines.registerWirelessLaserHatch(IO.IN, 67108864, PartAbility.INPUT_LASER, HIGHEST_TIERS);
         WIRELESS_ENERGY_OUTPUT_HATCH_16777216A = WirelessMachines.registerWirelessLaserHatch(IO.OUT, 16777216, PartAbility.OUTPUT_LASER, HIGHEST_TIERS);
         WIRELESS_ENERGY_OUTPUT_HATCH_67108863A = WirelessMachines.registerWirelessLaserHatch(IO.OUT, 67108863, PartAbility.OUTPUT_LASER, HIGHEST_TIERS);
      } else {
         WIRELESS_ENERGY_INPUT_HATCH_16777216A = GTLAddMachines.INSTANCE.getWIRELESS_LASER_INPUT_HATCH_16777216A();
         WIRELESS_ENERGY_INPUT_HATCH_67108864A = GTLAddMachines.INSTANCE.getWIRELESS_LASER_INPUT_HATCH_67108864A();
         WIRELESS_ENERGY_OUTPUT_HATCH_16777216A = GTLAddMachines.INSTANCE.getWIRELESS_LASER_OUTPUT_HATCH_16777216A();
         WIRELESS_ENERGY_OUTPUT_HATCH_67108863A = GTLAddMachines.INSTANCE.getWIRELESS_LASER_OUTPUT_HATCH_67108863A();
      }
   }

   static {
      AHRegistration.registrate.creativeModeTab(() -> AHTabs.BASE_TAB);
   }
}
