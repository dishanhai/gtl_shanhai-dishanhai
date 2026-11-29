// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.common.machines;

import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.gui.GuiTextures;
import com.gregtechceu.gtceu.api.gui.fancy.ConfiguratorPanel;
import com.gregtechceu.gtceu.api.gui.fancy.IFancyConfigurator;
import com.gregtechceu.gtceu.api.gui.fancy.IFancyConfiguratorButton.Toggle;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.TickableSubscription;
import com.gregtechceu.gtceu.api.machine.fancyconfigurator.CircuitFancyConfigurator;
import com.gregtechceu.gtceu.api.machine.feature.IInteractedMachine;
import com.gregtechceu.gtceu.api.machine.feature.IMachineLife;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IDistinctPart;
import com.gregtechceu.gtceu.api.machine.multiblock.part.TieredIOPartMachine;
import com.gregtechceu.gtceu.api.machine.trait.ItemHandlerProxyRecipeTrait;
import com.gregtechceu.gtceu.api.machine.trait.NotifiableItemStackHandler;
import com.gregtechceu.gtceu.common.data.GTItems;
import com.gregtechceu.gtceu.common.item.IntCircuitBehaviour;
import com.gregtechceu.gtceu.config.ConfigHolder;
import com.lowdragmc.lowdraglib.LDLib;
import com.lowdragmc.lowdraglib.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib.gui.widget.Widget;
import com.lowdragmc.lowdraglib.gui.widget.WidgetGroup;
import com.lowdragmc.lowdraglib.side.item.ItemTransferHelper;
import com.lowdragmc.lowdraglib.syncdata.ISubscription;
import com.lowdragmc.lowdraglib.syncdata.annotation.Persisted;
import com.lowdragmc.lowdraglib.syncdata.field.ManagedFieldHolder;
import com.shanhai.integration.ahatch.api.ConfigNotifiableItemStack;
import com.shanhai.integration.ahatch.api.IMultiCapacity;
import com.shanhai.integration.ahatch.api.gui.ConfigSlotWidget;
import com.shanhai.integration.ahatch.api.gui.PhantomItemCapacityWidget;
import com.shanhai.integration.ahatch.config.AHConfig;
import com.shanhai.integration.ahatch.util.AHUtil;
import java.util.List;
import java.util.Set;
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
public class ConfigurableItemBusPartMachine extends TieredIOPartMachine implements IDistinctPart, IMachineLife, IInteractedMachine, IMultiCapacity {
   protected static final ManagedFieldHolder MANAGED_FIELD_HOLDER = new ManagedFieldHolder(
      ConfigurableItemBusPartMachine.class, TieredIOPartMachine.MANAGED_FIELD_HOLDER
   );
   @Persisted
   public int maxCapacity;
   public final int size;
   @Persisted
   private final NotifiableItemStackHandler inventory;
   @Nullable
   protected TickableSubscription autoIOSubs;
   @Nullable
   protected ISubscription inventorySubs;
   @Persisted
   protected final NotifiableItemStackHandler circuitInventory;
   protected final ItemHandlerProxyRecipeTrait combinedInventory;

   public ConfigurableItemBusPartMachine(IMachineBlockEntity holder, int tier, IO io, int size, Object... args) {
      super(holder, tier, io);
      this.size = size;
      this.inventory = this.createInventory(args);
      this.circuitInventory = this.createCircuitItemHandler(io);
      this.combinedInventory = this.createCombinedItemHandler(io);
   }

   public ManagedFieldHolder getFieldHolder() {
      return MANAGED_FIELD_HOLDER;
   }

   public static int getSlotCapacity(int tier) {
      return tier >= 3 ? AHUtil.multiplyWithIntegerBounds(64, 1 << 2 * Math.min(13, tier - 1)) : 64 * (1 << tier);
   }

   public void initSlot() {
      if (this.inventory instanceof ConfigNotifiableItemStack cfStack) {
         cfStack.init();
      }
   }

   protected int getInventorySize() {
      return this.size;
   }

   protected NotifiableItemStackHandler createInventory(Object... args) {
      if (this.maxCapacity == 0) {
         this.maxCapacity = getSlotCapacity(this.tier);
      }

      return new ConfigNotifiableItemStack(this, this.getInventorySize(), this.maxCapacity, this.io);
   }

   public NotifiableItemStackHandler getInventory() {
      return (NotifiableItemStackHandler)(this.inventory instanceof ConfigNotifiableItemStack cTransfer ? cTransfer : this.inventory);
   }

   @Override
   public void setCapacity(int index, long capacity) {
      if (this.inventory instanceof ConfigNotifiableItemStack cfStack) {
         cfStack.setCapacity(index, capacity);
      }
   }

   @Override
   public long getCapacity(int index) {
      return this.inventory instanceof ConfigNotifiableItemStack cfStack ? cfStack.getCapacity(index) : -1L;
   }

   public Widget createUIWidget() {
      int rowSize = 1;
      int colSize = 1;
      switch (this.size) {
         case 4:
            rowSize = 4;
            break;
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
      if (this.inventory instanceof ConfigNotifiableItemStack cTransfer) {
         for (int y = 0; y < colSize; y++) {
            for (int x = 0; x < rowSize; x++) {
               container.addWidget(
                  new ConfigSlotWidget(cTransfer, cTransfer.storage, index, 4 + x * 18, 4 + y * 36 + 18, true, this.io.support(IO.IN))
                     .setBackground(new IGuiTexture[]{GuiTextures.SLOT})
               );
               container.addWidget(
                  new PhantomItemCapacityWidget(cTransfer, cTransfer, (int)this.getCapacity(index), this.maxCapacity, index++, 4 + x * 18, 4 + y * 36)
                     .setDrawHoverTips(true)
                     .setBackground(new IGuiTexture[]{GuiTextures.SLOT_DARK})
               );
            }
         }
      }

      container.setBackground(new IGuiTexture[]{GuiTextures.BACKGROUND_INVERSE});
      group.addWidget(container);
      return group;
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
            is.setHoverName(Component.translatable("gtmadvancedhatch.machine.configurable_item_bus.data_stick.name"));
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
                  this.updateInventorySubscription();
                  player.sendSystemMessage(Component.translatable("gtceu.machine.me.import_paste_settings"));
               }

               return InteractionResult.sidedSuccess(this.isRemote());
            }
         } else if (is.is(Items.OAK_SIGN.asItem()) && player.isCreative()) {
            MutableComponent c = Component.empty();
            MutableComponent d = Component.empty();
            if (!LDLib.isRemote() && this.inventory instanceof ConfigNotifiableItemStack cTransfer) {
               c.append("\u8fc7\u6ee4\uff1a[");
               d.append("\u5bb9\u91cf\uff1a[");

               for (int i = 0; i < cTransfer.getSlots(); i++) {
                  c.append(cTransfer.getIndexLocked(i).getDisplayName());
                  d.append(String.valueOf(cTransfer.itemCapacity[i]));
                  if (i < cTransfer.getSlots() - 1) {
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

         return InteractionResult.PASS;
      }
   }

   protected CompoundTag writeConfigToTag() {
      CompoundTag tag = new CompoundTag();
      CompoundTag config = new CompoundTag();
      tag.put("ConfigurableHatch", config);
      if (this.getInventory() instanceof ConfigNotifiableItemStack cfStack) {
         CompoundTag stacks = new CompoundTag();
         CompoundTag stack_capacity = new CompoundTag();
         config.put("stacks", stacks);
         config.put("stackCapacity", stack_capacity);

         for (int i = 0; i < this.getInventory().getSize(); i++) {
            if (!cfStack.getIndexLocked(i).isEmpty()) {
               stacks.put(String.valueOf(i), cfStack.getIndexLocked(i).save(new CompoundTag()));
            }

            stack_capacity.putLong(String.valueOf(i), cfStack.getCapacity(i));
         }
      }

      tag.putByte("GhostCircuit", (byte)IntCircuitBehaviour.getCircuitConfiguration(this.circuitInventory.getStackInSlot(0)));
      tag.putBoolean("isDistinct", this.isDistinct());
      return tag;
   }

   protected void readConfigFromTag(CompoundTag tag) {
      if (tag.contains("ConfigurableHatch") && this.getInventory() instanceof ConfigNotifiableItemStack cfStack) {
         CompoundTag config = tag.getCompound("ConfigurableHatch");
         CompoundTag stacks = config.getCompound("stacks");
         CompoundTag stack_capacity = config.getCompound("stackCapacity");

         for (int i = 0; i < this.getInventory().getSize(); i++) {
            if (stacks.contains(String.valueOf(i))) {
               cfStack.setLocked(true, i, ItemStack.of(stacks.getCompound(String.valueOf(i))));
            } else {
               cfStack.setLocked(false, i, ItemStack.EMPTY);
            }

            cfStack.newCapacity(i, stack_capacity.getLong(String.valueOf(i)));
         }
      }

      if (tag.contains("GhostCircuit")) {
         this.circuitInventory.setStackInSlot(0, IntCircuitBehaviour.stack(tag.getByte("GhostCircuit")));
      }

      if (tag.contains("isDistinct")) {
         this.setDistinct(tag.getBoolean("isDistinct"));
      }
   }

   public void onAddFancyInformationTooltip(List<Component> tooltips) {
      super.onAddFancyInformationTooltip(tooltips);
      tooltips.addAll(
         List.of(
            Component.translatable("gtmadvancedhatch.gui.configurable_hatch.tooltip.0"),
            Component.translatable("gtmadvancedhatch.gui.configurable_hatch.tooltip.1"),
            Component.translatable("gtmadvancedhatch.gui.configurable_hatch.tooltip.2.item"),
            Component.translatable("gtmadvancedhatch.gui.configurable_hatch.tooltip.3.item"),
            Component.translatable("gtmadvancedhatch.gui.configurable_hatch.tooltip.4"),
            Component.translatable("gtmadvancedhatch.gui.configurable_hatch.tooltip.5")
         )
      );
   }

   protected NotifiableItemStackHandler createCircuitItemHandler(Object... args) {
      return args.length > 0 && args[0] instanceof IO io && io == IO.IN
         ? new NotifiableItemStackHandler(this, 1, IO.IN, IO.NONE).setFilter(IntCircuitBehaviour::isIntegratedCircuit)
         : new NotifiableItemStackHandler(this, 0, IO.NONE);
   }

   protected ItemHandlerProxyRecipeTrait createCombinedItemHandler(Object... args) {
      return args.length > 0 && args[0] instanceof IO io && io == IO.IN
         ? new ItemHandlerProxyRecipeTrait(this, Set.of(this.getInventory(), this.circuitInventory), IO.IN, IO.NONE)
         : new ItemHandlerProxyRecipeTrait(this, Set.of(this.getInventory(), this.circuitInventory), IO.NONE, IO.NONE);
   }

   public void onMachinePlaced(@Nullable LivingEntity player, ItemStack stack) {
      if (this.inventory instanceof ConfigNotifiableItemStack cfStack) {
         if (this.io == IO.IN) {
            cfStack.newCapacity(this.maxCapacity);
         } else {
            cfStack.newCapacity(0L);
         }
      }
   }

   public void onMachineRemoved() {
      this.clearInventory(this.getInventory().storage);
      if (!ConfigHolder.INSTANCE.machines.ghostCircuit) {
         this.clearInventory(this.circuitInventory.storage);
      }
   }

   public void onLoad() {
      super.onLoad();
      if (this.getLevel() instanceof ServerLevel serverLevel) {
         this.initSlot();
         serverLevel.getServer().tell(new TickTask(0, this::updateInventorySubscription));
      }

      this.inventorySubs = this.getInventory().addChangedListener(this::updateInventorySubscription);
      this.combinedInventory.recomputeEnabledState();
   }

   public void onUnload() {
      super.onUnload();
      if (this.inventorySubs != null) {
         this.inventorySubs.unsubscribe();
         this.inventorySubs = null;
      }
   }

   public boolean isDistinct() {
      return this.getInventory().isDistinct() && this.circuitInventory.isDistinct();
   }

   public void setDistinct(boolean isDistinct) {
      this.getInventory().setDistinct(isDistinct);
      this.circuitInventory.setDistinct(isDistinct);
      this.combinedInventory.setDistinct(isDistinct);
   }

   public void onNeighborChanged(Block block, BlockPos fromPos, boolean isMoving) {
      super.onNeighborChanged(block, fromPos, isMoving);
      this.updateInventorySubscription();
   }

   public void onRotated(Direction oldFacing, Direction newFacing) {
      super.onRotated(oldFacing, newFacing);
      this.updateInventorySubscription();
   }

   protected void updateInventorySubscription() {
      if (this.isWorkingEnabled()
         && (this.io == IO.OUT && !this.getInventory().isEmpty() || this.io == IO.IN)
         && ItemTransferHelper.getItemTransfer(this.getLevel(), this.getPos().relative(this.getFrontFacing()), this.getFrontFacing().getOpposite()) != null) {
         this.autoIOSubs = this.subscribeServerTick(this.autoIOSubs, this::autoIO);
      } else if (this.autoIOSubs != null) {
         this.autoIOSubs.unsubscribe();
         this.autoIOSubs = null;
      }
   }

   protected void autoIO() {
      if (this.getOffsetTimer() % AHConfig.INSTANCE.configurableFluidIOTick == 0L) {
         if (this.isWorkingEnabled()) {
            if (this.io == IO.OUT) {
               this.getInventory().exportToNearby(new Direction[]{this.getFrontFacing()});
            } else if (this.io == IO.IN) {
               this.getInventory().importFromNearby(new Direction[]{this.getFrontFacing()});
            }
         }

         this.updateInventorySubscription();
      }
   }

   public void setWorkingEnabled(boolean workingEnabled) {
      super.setWorkingEnabled(workingEnabled);
      this.updateInventorySubscription();
   }

   public void attachConfigurators(ConfiguratorPanel configuratorPanel) {
      super.attachConfigurators(configuratorPanel);
      if (this.io == IO.IN) {
         configuratorPanel.attachConfigurators(new IFancyConfigurator[]{new CircuitFancyConfigurator(this.circuitInventory.storage)});
      }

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

   public NotifiableItemStackHandler getCircuitInventory() {
      return this.circuitInventory;
   }

   public ItemHandlerProxyRecipeTrait getCombinedInventory() {
      return this.combinedInventory;
   }
}
