// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.common.data;

import com.gregtechceu.gtceu.api.item.ComponentItem;
import com.gregtechceu.gtceu.api.machine.MachineDefinition;
import com.gregtechceu.gtceu.common.data.GTItems;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.tterrag.registrate.util.entry.ItemEntry;
import java.util.List;
import net.minecraft.world.item.Item;

public class RecipeConstants {
   public static final List<MachineDefinition> HUGE_TANK = List.of(
      GTMachines.SUPER_TANK[1],
      GTMachines.SUPER_TANK[1],
      GTMachines.SUPER_TANK[2],
      GTMachines.SUPER_TANK[3],
      GTMachines.SUPER_TANK[4],
      GTMachines.QUANTUM_TANK[5],
      GTMachines.QUANTUM_TANK[6],
      GTMachines.QUANTUM_TANK[7],
      GTMachines.QUANTUM_TANK[8],
      GTMachines.QUANTUM_TANK[9],
      GTMachines.QUANTUM_TANK[10],
      GTMachines.QUANTUM_TANK[11],
      GTMachines.QUANTUM_TANK[12],
      GTMachines.QUANTUM_TANK[13],
      GTMachines.QUANTUM_TANK[13]
   );
   public static final List<MachineDefinition> HUGE_CHEST = List.of(
      GTMachines.SUPER_CHEST[1],
      GTMachines.SUPER_CHEST[1],
      GTMachines.SUPER_CHEST[2],
      GTMachines.SUPER_CHEST[3],
      GTMachines.SUPER_CHEST[4],
      GTMachines.QUANTUM_CHEST[5],
      GTMachines.QUANTUM_CHEST[6],
      GTMachines.QUANTUM_CHEST[7],
      GTMachines.QUANTUM_CHEST[8],
      GTMachines.QUANTUM_CHEST[9],
      GTMachines.QUANTUM_CHEST[10],
      GTMachines.QUANTUM_CHEST[11],
      GTMachines.QUANTUM_CHEST[12],
      GTMachines.QUANTUM_CHEST[13],
      GTMachines.QUANTUM_CHEST[13]
   );
   public static final List<ItemEntry<Item>> ELECTRIC_MOTOR = List.of(
      GTItems.ELECTRIC_MOTOR_LV,
      GTItems.ELECTRIC_MOTOR_LV,
      GTItems.ELECTRIC_MOTOR_MV,
      GTItems.ELECTRIC_MOTOR_HV,
      GTItems.ELECTRIC_MOTOR_EV,
      GTItems.ELECTRIC_MOTOR_IV,
      GTItems.ELECTRIC_MOTOR_LuV,
      GTItems.ELECTRIC_MOTOR_ZPM,
      GTItems.ELECTRIC_MOTOR_UV,
      GTItems.ELECTRIC_MOTOR_UHV,
      GTItems.ELECTRIC_MOTOR_UEV,
      GTItems.ELECTRIC_MOTOR_UIV,
      GTItems.ELECTRIC_MOTOR_UXV,
      GTItems.ELECTRIC_MOTOR_OpV,
      GTItems.ELECTRIC_MOTOR_OpV
   );
   public static final List<ItemEntry<ComponentItem>> ELECTRIC_PUMP = List.of(
      GTItems.ELECTRIC_PUMP_LV,
      GTItems.ELECTRIC_PUMP_LV,
      GTItems.ELECTRIC_PUMP_MV,
      GTItems.ELECTRIC_PUMP_HV,
      GTItems.ELECTRIC_PUMP_EV,
      GTItems.ELECTRIC_PUMP_IV,
      GTItems.ELECTRIC_PUMP_LuV,
      GTItems.ELECTRIC_PUMP_ZPM,
      GTItems.ELECTRIC_PUMP_UV,
      GTItems.ELECTRIC_PUMP_UHV,
      GTItems.ELECTRIC_PUMP_UEV,
      GTItems.ELECTRIC_PUMP_UIV,
      GTItems.ELECTRIC_PUMP_UXV,
      GTItems.ELECTRIC_PUMP_OpV,
      GTItems.ELECTRIC_PUMP_OpV
   );
   public static final List<ItemEntry<ComponentItem>> FLUID_REGULATOR = List.of(
      GTItems.FLUID_REGULATOR_LV,
      GTItems.FLUID_REGULATOR_LV,
      GTItems.FLUID_REGULATOR_MV,
      GTItems.FLUID_REGULATOR_HV,
      GTItems.FLUID_REGULATOR_EV,
      GTItems.FLUID_REGULATOR_IV,
      GTItems.FLUID_REGULATOR_LUV,
      GTItems.FLUID_REGULATOR_ZPM,
      GTItems.FLUID_REGULATOR_UV,
      GTItems.FLUID_REGULATOR_UHV,
      GTItems.FLUID_REGULATOR_UEV,
      GTItems.FLUID_REGULATOR_UIV,
      GTItems.FLUID_REGULATOR_UXV,
      GTItems.FLUID_REGULATOR_OpV,
      GTItems.FLUID_REGULATOR_OpV
   );
   public static final List<ItemEntry<ComponentItem>> CONVEYOR_MODULE = List.of(
      GTItems.CONVEYOR_MODULE_LV,
      GTItems.CONVEYOR_MODULE_LV,
      GTItems.CONVEYOR_MODULE_MV,
      GTItems.CONVEYOR_MODULE_HV,
      GTItems.CONVEYOR_MODULE_EV,
      GTItems.CONVEYOR_MODULE_IV,
      GTItems.CONVEYOR_MODULE_LuV,
      GTItems.CONVEYOR_MODULE_ZPM,
      GTItems.CONVEYOR_MODULE_UV,
      GTItems.CONVEYOR_MODULE_UHV,
      GTItems.CONVEYOR_MODULE_UEV,
      GTItems.CONVEYOR_MODULE_UIV,
      GTItems.CONVEYOR_MODULE_UXV,
      GTItems.CONVEYOR_MODULE_OpV,
      GTItems.CONVEYOR_MODULE_OpV
   );
   public static final List<ItemEntry<Item>> ELECTRIC_PISTON = List.of(
      GTItems.ELECTRIC_PISTON_LV,
      GTItems.ELECTRIC_PISTON_LV,
      GTItems.ELECTRIC_PISTON_MV,
      GTItems.ELECTRIC_PISTON_HV,
      GTItems.ELECTRIC_PISTON_EV,
      GTItems.ELECTRIC_PISTON_IV,
      GTItems.ELECTRIC_PISTON_LUV,
      GTItems.ELECTRIC_PISTON_ZPM,
      GTItems.ELECTRIC_PISTON_UV,
      GTItems.ELECTRIC_PISTON_UHV,
      GTItems.ELECTRIC_PISTON_UEV,
      GTItems.ELECTRIC_PISTON_UIV,
      GTItems.ELECTRIC_PISTON_UXV,
      GTItems.ELECTRIC_PISTON_OpV,
      GTItems.ELECTRIC_PISTON_OpV
   );
   public static final List<ItemEntry<ComponentItem>> ROBOT_ARM = List.of(
      GTItems.ROBOT_ARM_LV,
      GTItems.ROBOT_ARM_LV,
      GTItems.ROBOT_ARM_MV,
      GTItems.ROBOT_ARM_HV,
      GTItems.ROBOT_ARM_EV,
      GTItems.ROBOT_ARM_IV,
      GTItems.ROBOT_ARM_LuV,
      GTItems.ROBOT_ARM_ZPM,
      GTItems.ROBOT_ARM_UV,
      GTItems.ROBOT_ARM_UHV,
      GTItems.ROBOT_ARM_UEV,
      GTItems.ROBOT_ARM_UIV,
      GTItems.ROBOT_ARM_UXV,
      GTItems.ROBOT_ARM_OpV,
      GTItems.ROBOT_ARM_OpV
   );
   public static final List<ItemEntry<Item>> FIELD_GENERATOR = List.of(
      GTItems.FIELD_GENERATOR_LV,
      GTItems.FIELD_GENERATOR_LV,
      GTItems.FIELD_GENERATOR_MV,
      GTItems.FIELD_GENERATOR_HV,
      GTItems.FIELD_GENERATOR_EV,
      GTItems.FIELD_GENERATOR_IV,
      GTItems.FIELD_GENERATOR_LuV,
      GTItems.FIELD_GENERATOR_ZPM,
      GTItems.FIELD_GENERATOR_UV,
      GTItems.FIELD_GENERATOR_UHV,
      GTItems.FIELD_GENERATOR_UEV,
      GTItems.FIELD_GENERATOR_UIV,
      GTItems.FIELD_GENERATOR_UXV,
      GTItems.FIELD_GENERATOR_OpV,
      GTItems.FIELD_GENERATOR_OpV
   );
   public static final List<ItemEntry<Item>> EMITTER = List.of(
      GTItems.EMITTER_LV,
      GTItems.EMITTER_LV,
      GTItems.EMITTER_MV,
      GTItems.EMITTER_HV,
      GTItems.EMITTER_EV,
      GTItems.EMITTER_IV,
      GTItems.EMITTER_LuV,
      GTItems.EMITTER_ZPM,
      GTItems.EMITTER_UV,
      GTItems.EMITTER_UHV,
      GTItems.EMITTER_UEV,
      GTItems.EMITTER_UIV,
      GTItems.EMITTER_UXV,
      GTItems.EMITTER_OpV,
      GTItems.EMITTER_OpV
   );
   public static final List<ItemEntry<Item>> SENSOR = List.of(
      GTItems.SENSOR_LV,
      GTItems.SENSOR_LV,
      GTItems.SENSOR_MV,
      GTItems.SENSOR_HV,
      GTItems.SENSOR_EV,
      GTItems.SENSOR_IV,
      GTItems.SENSOR_LuV,
      GTItems.SENSOR_ZPM,
      GTItems.SENSOR_UV,
      GTItems.SENSOR_UHV,
      GTItems.SENSOR_UEV,
      GTItems.SENSOR_UIV,
      GTItems.SENSOR_UXV,
      GTItems.SENSOR_OpV,
      GTItems.SENSOR_OpV
   );

   private RecipeConstants() {
   }
}
