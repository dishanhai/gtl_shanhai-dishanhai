// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.common.machines;

import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.gui.GuiTextures;
import com.gregtechceu.gtceu.api.gui.fancy.ConfiguratorPanel;
import com.gregtechceu.gtceu.api.gui.fancy.IFancyConfigurator;
import com.gregtechceu.gtceu.api.gui.fancy.IFancyConfiguratorButton.Toggle;
import com.gregtechceu.gtceu.api.item.tool.GTToolType;
import com.gregtechceu.gtceu.api.item.tool.ToolHelper;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.feature.IInteractedMachine;
import com.gregtechceu.gtceu.api.machine.feature.IMachineLife;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IDistinctPart;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiPart;
import com.gregtechceu.gtceu.api.machine.trait.MachineTrait;
import com.gregtechceu.gtceu.api.machine.trait.NotifiableFluidTank;
import com.gregtechceu.gtceu.common.data.GTItems;
import com.gregtechceu.gtceu.common.machine.multiblock.part.FluidHatchPartMachine;
import com.lowdragmc.lowdraglib.LDLib;
import com.lowdragmc.lowdraglib.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib.gui.widget.Widget;
import com.lowdragmc.lowdraglib.gui.widget.WidgetGroup;
import com.lowdragmc.lowdraglib.side.fluid.FluidStack;
import com.lowdragmc.lowdraglib.syncdata.ISubscription;
import com.lowdragmc.lowdraglib.syncdata.annotation.Persisted;
import com.lowdragmc.lowdraglib.syncdata.field.ManagedFieldHolder;
import com.shanhai.integration.ahatch.api.ConfigNotifiableFluidTank;
import com.shanhai.integration.ahatch.api.IMultiCapacity;
import com.shanhai.integration.ahatch.api.gui.HugeTankWidget;
import com.shanhai.integration.ahatch.api.gui.PhantomFluidCapacityWidget;
import com.shanhai.integration.ahatch.util.AHUtil;
import java.util.List;
import javax.annotation.ParametersAreNonnullByDefault;
import net.minecraft.ChatFormatting;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class ConfigurableFluidHatchPartMachine
   extends FluidHatchPartMachine
   implements IDistinctPart,
   IMachineLife,
   IInteractedMachine,
   IMultiCapacity,
   IMultiPart {
   protected static final ManagedFieldHolder MANAGED_FIELD_HOLDER = new ManagedFieldHolder(
      ConfigurableFluidHatchPartMachine.class, FluidHatchPartMachine.MANAGED_FIELD_HOLDER
   );
   @Persisted
   public long maxCapacity;
   private final int slots;
   @Nullable
   protected ISubscription tankSubs;

   public ConfigurableFluidHatchPartMachine(IMachineBlockEntity holder, int tier, IO io, long initialCapacity, int slots, Object... args) {
      super(holder, tier, io, initialCapacity, slots, args);
      this.slots = slots;
   }

   public static long getTankCapacity(long initialCapacity, int tier) {
      return tier >= 3 ? AHUtil.multiplyWithLongBounds(initialCapacity, 1L << 4 * Math.min(13, tier - 1)) : initialCapacity * (1L << tier);
   }

   public void initTank() {
      if (this.tank instanceof ConfigNotifiableFluidTank cfTank) {
         cfTank.init();
      }
   }

   public ManagedFieldHolder getFieldHolder() {
      return MANAGED_FIELD_HOLDER;
   }

   protected NotifiableFluidTank createTank(long initialCapacity, int slots, Object... args) {
      if (this.maxCapacity == 0L) {
         this.maxCapacity = getTankCapacity(initialCapacity, this.tier);
      }

      ConfigNotifiableFluidTank fluidTank = new ConfigNotifiableFluidTank(this, slots, this.maxCapacity, this.io);
      fluidTank.setAllowSameFluids(true);
      return fluidTank;
   }

   public void onMachinePlaced(@Nullable LivingEntity player, ItemStack stack) {
      if (this.tank instanceof ConfigNotifiableFluidTank cTank) {
         if (this.io == IO.IN) {
            cTank.newCapacity(this.maxCapacity);
         } else {
            cTank.newCapacity(0L);
         }
      }
   }

   public void onLoad() {
      this.traits.forEach(MachineTrait::onMachineLoad);
      this.coverContainer.onLoad();
      if (this.getLevel() instanceof ServerLevel serverLevel) {
         this.initTank();
         serverLevel.getServer().tell(new TickTask(0, () -> this.updateTankSubscription()));
      }

      this.tankSubs = this.tank.addChangedListener(() -> this.updateTankSubscription());
   }

   public boolean onLeftClick(Player player, Level world, InteractionHand hand, BlockPos pos, Direction direction) {
      ItemStack is = player.getItemInHand(hand);
      if (is.isEmpty()) {
         return false;
      } else if (is.is(GTItems.TOOL_DATA_STICK.get())) {
         if (!this.isRemote()) {
            CompoundTag tag = new CompoundTag();
            tag.put("ConfigurableHatch", this.writeConfigToTag());
            is.setTag(tag);
            is.setHoverName(Component.translatable("gtmadvancedhatch.machine.configurable_fluid_hatch.data_stick.name"));
            player.sendSystemMessage(Component.translatable("gtceu.machine.me.import_copy_settings"));
         }

         return true;
      } else {
         return false;
      }
   }

   public InteractionResult onUse(BlockState state, Level world, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
      ItemStack is = player.getItemInHand(hand);
      if (is.isEmpty()) {
         return InteractionResult.PASS;
      } else {
         if (is.is(GTItems.TOOL_DATA_STICK.get())) {
            CompoundTag tag = is.getTag();
            if (tag != null && tag.contains("ConfigurableHatch")) {
               if (!this.isRemote()) {
                  this.readConfigFromTag(tag.getCompound("ConfigurableHatch"));
                  this.updateTankSubscription();
                  player.sendSystemMessage(Component.translatable("gtceu.machine.me.import_paste_settings"));
               }

               return InteractionResult.sidedSuccess(this.isRemote());
            }
         } else {
            if (is.is(Items.OAK_SIGN.asItem()) && player.isCreative()) {
               if (!LDLib.isRemote() && this.tank instanceof ConfigNotifiableFluidTank cfTank) {
                  MutableComponent c = Component.empty();
                  MutableComponent d = Component.empty();
                  c.append("\u6d41\u4f53\u8fc7\u6ee4\uff1a[");
                  d.append("\u5bb9\u91cf\uff1a[");

                  for (int i = 0; i < this.tank.getTanks(); i++) {
                     c.append(cfTank.getLockedRef()[i].getFluid().getDisplayName());
                     d.append(String.valueOf(cfTank.tankCapacity[i]));
                     if (i < cfTank.getTanks() - 1) {
                        c.append(",");
                        d.append(",");
                     }
                  }

                  c.append("]");
                  d.append("]");
                  player.sendSystemMessage(c);
                  player.sendSystemMessage(d);
                  player.sendSystemMessage(Component.literal(world.getBlockEntity(pos).saveWithFullMetadata().toString()));
               }

               return InteractionResult.SUCCESS;
            }

            if (this.tank instanceof ConfigNotifiableFluidTank cfTank && !LDLib.isRemote() && ToolHelper.isTool(is, new GTToolType[]{GTToolType.SCREWDRIVER})) {
               this.tank.setAllowSameFluids(!cfTank.getAllowSameFluids());
               Component enable = cfTank.getAllowSameFluids()
                  ? Component.translatable("gtmadvancedhatch.gui.universe.no")
                  : Component.translatable("gtmadvancedhatch.gui.universe.yes");
               player.sendSystemMessage(Component.translatable("gtmadvancedhatch.machine.configurable_fluid_hatch.screwdriver.tooltip").append(enable));
               return InteractionResult.SUCCESS;
            }
         }

         return InteractionResult.PASS;
      }
   }

   protected CompoundTag writeConfigToTag() {
      CompoundTag tag = new CompoundTag();
      CompoundTag config = new CompoundTag();
      tag.put("ConfigurableHatch", config);
      if (this.tank instanceof ConfigNotifiableFluidTank cfTank) {
         CompoundTag fluids = new CompoundTag();
         CompoundTag fluid_capacity = new CompoundTag();
         config.put("fluids", fluids);
         config.put("fluidCapacity", fluid_capacity);
         config.putBoolean("allowSameFluid", cfTank.getAllowSameFluids());

         for (int i = 0; i < this.tank.getTanks(); i++) {
            if (!cfTank.getIndexLocked(i).getFluid().isEmpty()) {
               fluids.put(String.valueOf(i), cfTank.getIndexLocked(i).getFluid().saveToTag(new CompoundTag()));
            }

            fluid_capacity.putLong(String.valueOf(i), cfTank.getCapacity(i));
         }
      }

      tag.putBoolean("isDistinct", this.isDistinct());
      return tag;
   }

   protected void readConfigFromTag(CompoundTag tag) {
      if (tag.contains("ConfigurableHatch") && this.tank instanceof ConfigNotifiableFluidTank cfTank) {
         CompoundTag config = tag.getCompound("ConfigurableHatch");
         CompoundTag fluids = config.getCompound("fluids");
         CompoundTag fluid_capacity = config.getCompound("fluidCapacity");

         for (int i = 0; i < this.tank.getTanks(); i++) {
            if (fluids.contains(String.valueOf(i))) {
               cfTank.setLocked(true, i, FluidStack.loadFromTag(fluids.getCompound(String.valueOf(i))));
            } else {
               cfTank.setLocked(false, i, FluidStack.empty());
            }

            cfTank.newCapacity(i, fluid_capacity.getLong(String.valueOf(i)));
         }

         cfTank.setAllowSameFluids(config.getBoolean("allowSameFluid"));
      }

      if (tag.contains("isDistinct")) {
         this.setDistinct(tag.getBoolean("isDistinct"));
      }
   }

   public void onNeighborChanged(Block block, BlockPos fromPos, boolean isMoving) {
      super.onNeighborChanged(block, fromPos, isMoving);
      this.updateTankSubscription();
   }

   @Override
   public void setCapacity(int index, long capacity) {
      if (this.tank instanceof ConfigNotifiableFluidTank cfTank) {
         cfTank.setCapacity(index, capacity);
      }
   }

   @Override
   public long getCapacity(int index) {
      return this.tank instanceof ConfigNotifiableFluidTank cfTank ? cfTank.getCapacity(index) : -1L;
   }

   public boolean isDistinct() {
      return this.tank.isDistinct();
   }

   public void setDistinct(boolean b) {
      this.tank.setDistinct(b);
   }

   public Widget createUIWidget() {
      return this.createMultiSlotGUI();
   }

   protected Widget createMultiSlotGUI() {
      int rowSize = 1;
      int colSize = 1;
      switch (this.slots) {
         case 8:
            rowSize = 8;
            break;
         case 16:
            rowSize = 8;
            colSize = 2;
      }

      WidgetGroup group = new WidgetGroup(0, 0, 18 * rowSize + 16, 18 * colSize * 2 + 16);
      WidgetGroup container = new WidgetGroup(4, 4, 18 * rowSize + 8, 18 * colSize * 2 + 8);
      int index = 0;
      if (this.tank instanceof ConfigNotifiableFluidTank cTank) {
         for (int y = 0; y < colSize; y++) {
            for (int x = 0; x < rowSize; x++) {
               container.addWidget(
                  new HugeTankWidget(cTank.getStorages()[index], 4 + x * 18, 4 + y * 36 + 18, true, this.io.support(IO.IN))
                     .setBackground(GuiTextures.FLUID_SLOT)
               );
               container.addWidget(
                  new PhantomFluidCapacityWidget(cTank, cTank, this.getCapacity(index), this.maxCapacity, index++, 4 + x * 18, 4 + y * 36, 18, 18)
                     .setShowAmount(true)
                     .setDrawHoverTips(true)
                     .setBackground(GuiTextures.FLUID_SLOT)
               );
            }
         }
      }

      container.setBackground(new IGuiTexture[]{GuiTextures.BACKGROUND_INVERSE});
      group.addWidget(container);
      return group;
   }

   public void onAddFancyInformationTooltip(List<Component> tooltips) {
      super.onAddFancyInformationTooltip(tooltips);
      tooltips.addAll(
         List.of(
            Component.translatable("gtmadvancedhatch.gui.configurable_hatch.tooltip.0"),
            Component.translatable("gtmadvancedhatch.gui.configurable_hatch.tooltip.1"),
            Component.translatable("gtmadvancedhatch.gui.configurable_hatch.tooltip.2.fluid"),
            Component.translatable("gtmadvancedhatch.gui.configurable_hatch.tooltip.3.fluid"),
            Component.translatable("gtmadvancedhatch.gui.configurable_hatch.tooltip.4"),
            Component.translatable("gtmadvancedhatch.gui.configurable_hatch.tooltip.5")
         )
      );
   }

   public void attachConfigurators(ConfiguratorPanel configuratorPanel) {
      super.attachConfigurators(configuratorPanel);
      configuratorPanel.attachConfigurators(
         new IFancyConfigurator[]{
            new Toggle(
                  GuiTextures.BUTTON_DISTINCT_BUSES.getSubTexture(0.0, 0.5, 1.0, 0.5),
                  GuiTextures.BUTTON_DISTINCT_BUSES.getSubTexture(0.0, 0.0, 1.0, 0.5),
                  this::isDistinct,
                  (clickData, pressed) -> this.setDistinct(pressed)
               )
               .setTooltipsSupplier(
                  pressed -> List.of(
                     Component.translatable("gtceu.multiblock.universal.distinct")
                        .setStyle(Style.EMPTY.withColor(ChatFormatting.YELLOW))
                        .append(Component.translatable(pressed ? "gtceu.multiblock.universal.distinct.yes" : "gtceu.multiblock.universal.distinct.no"))
                  )
               )
         }
      );
   }
}
