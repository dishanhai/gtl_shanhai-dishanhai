// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.common.machines;

import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.gui.GuiTextures;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.TickableSubscription;
import com.gregtechceu.gtceu.api.machine.feature.IMachineLife;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IDistinctPart;
import com.gregtechceu.gtceu.api.machine.multiblock.part.TieredIOPartMachine;
import com.gregtechceu.gtceu.api.machine.trait.ItemHandlerProxyRecipeTrait;
import com.gregtechceu.gtceu.api.machine.trait.NotifiableItemStackHandler;
import com.lowdragmc.lowdraglib.gui.texture.GuiTextureGroup;
import com.lowdragmc.lowdraglib.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib.gui.widget.Widget;
import com.lowdragmc.lowdraglib.gui.widget.WidgetGroup;
import com.lowdragmc.lowdraglib.jei.IngredientIO;
import com.lowdragmc.lowdraglib.misc.ItemStackTransfer;
import com.lowdragmc.lowdraglib.side.item.forge.ItemTransferHelperImpl;
import com.lowdragmc.lowdraglib.syncdata.ISubscription;
import com.lowdragmc.lowdraglib.syncdata.annotation.Persisted;
import com.lowdragmc.lowdraglib.syncdata.field.ManagedFieldHolder;
import com.shanhai.integration.ahatch.api.MutableLimitAndFilterStackTransfer;
import com.shanhai.integration.ahatch.api.gui.LockStackSlotWidget;
import com.shanhai.integration.ahatch.common.data.MachinesConstants;
import com.shanhai.integration.ahatch.util.AHUtil;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import javax.annotation.ParametersAreNonnullByDefault;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class LockItemOutputBus extends TieredIOPartMachine implements IDistinctPart, IMachineLife {
   protected static final ManagedFieldHolder MANAGED_FIELD_HOLDER = new ManagedFieldHolder(LockItemOutputBus.class, TieredIOPartMachine.MANAGED_FIELD_HOLDER);
   @Persisted
   protected final NotifiableItemStackHandler inventory;
   @Persisted
   private final NotifiableItemStackHandler outerInventory;
   @Nullable
   protected ISubscription inventorySubs;
   @Nullable
   protected ISubscription trueInventorySubs;
   @Nullable
   protected TickableSubscription autoIOSubs;
   private int oldUpdateStorage = -1;

   public LockItemOutputBus(IMachineBlockEntity holder, int tier, Object... args) {
      super(holder, tier, IO.OUT);
      this.inventory = this.createInventory(IO.NONE, IO.OUT, args);
      this.outerInventory = this.createInventory(IO.OUT, IO.NONE, args);
   }

   public ManagedFieldHolder getFieldHolder() {
      return MANAGED_FIELD_HOLDER;
   }

   protected int getInventorySize() {
      return MachinesConstants.getLockItemOutputBusSlot(this.getTier());
   }

   public static int getLockItemOutputBusSlotLimit(int tier) {
      return tier >= 3 ? AHUtil.multiplyWithIntegerBounds(64, 1 << Math.min(13, tier - 2)) : 64;
   }

   protected NotifiableItemStackHandler createInventory(IO handlerIO, IO capIO, Object... args) {
      return new NotifiableItemStackHandler(
         this, this.getInventorySize(), handlerIO, capIO, integer -> new MutableLimitAndFilterStackTransfer(integer, getLockItemOutputBusSlotLimit(this.tier))
      ) {
         public boolean isEmpty() {
            boolean isEmpty = true;

            for (int i = 0; i < this.storage.getSlots(); i++) {
               if (!this.storage.getStackInSlot(i).isEmpty()) {
                  isEmpty = false;
                  break;
               }
            }

            return isEmpty;
         }
      };
   }

   protected ItemHandlerProxyRecipeTrait createCombinedItemHandler(Object... args) {
      return new ItemHandlerProxyRecipeTrait(this, Set.of(this.getOuterInventory()), IO.NONE, IO.NONE);
   }

   public void onLoad() {
      super.onLoad();
      if (this.getLevel() instanceof ServerLevel serverLevel) {
         serverLevel.getServer().tell(new TickTask(0, this::updateInventorySubscription));
         serverLevel.getServer().tell(new TickTask(0, this::updateOuterInventorySubscription));
      }

      this.inventorySubs = this.getInventory().addChangedListener(this::updateInventorySubscription);
      this.trueInventorySubs = this.getOuterInventory().addChangedListener(this::updateOuterInventorySubscription);
   }

   public void onUnload() {
      super.onUnload();
      if (this.inventorySubs != null) {
         this.inventorySubs.unsubscribe();
         this.inventorySubs = null;
      }

      if (this.trueInventorySubs != null) {
         this.trueInventorySubs.unsubscribe();
         this.trueInventorySubs = null;
      }
   }

   public void onMachineRemoved() {
      this.clearInventory(this.getOuterInventory());
   }

   public void saveCustomPersistedData(CompoundTag tag, boolean forDrop) {
      super.saveCustomPersistedData(tag, forDrop);
   }

   public void loadCustomPersistedData(CompoundTag tag) {
      super.loadCustomPersistedData(tag);
   }

   public boolean isDistinct() {
      return this.getInventory().isDistinct();
   }

   public void setDistinct(boolean isDistinct) {
      this.getInventory().setDistinct(isDistinct);
   }

   public void onNeighborChanged(Block block, BlockPos fromPos, boolean isMoving) {
      super.onNeighborChanged(block, fromPos, isMoving);
      this.updateAutoIO();
   }

   public void onRotated(Direction oldFacing, Direction newFacing) {
      super.onRotated(oldFacing, newFacing);
      this.updateAutoIO();
   }

   protected void autoIO() {
      if (this.getOffsetTimer() % 5L == 0L) {
         if (this.isWorkingEnabled()) {
            this.exportToNearby(this.getInventory(), this.getFrontFacing());
         }

         this.updateAutoIO();
      }
   }

   public void exportToNearby(NotifiableItemStackHandler handler, Direction... facings) {
      if (!handler.isEmpty()) {
         Level level = handler.getMachine().getLevel();
         BlockPos pos = handler.getMachine().getPos();

         for (Direction facing : facings) {
            ItemTransferHelperImpl.exportToTarget(
               handler, Integer.MAX_VALUE, handler.getMachine().getItemCapFilter(facing), level, pos.relative(facing), facing.getOpposite()
            );
         }
      }
   }

   public void setWorkingEnabled(boolean workingEnabled) {
      super.setWorkingEnabled(workingEnabled);
      this.updateAutoIO();
   }

   protected void updateInventorySubscription() {
      List<String> changedSlots = new ArrayList<>();
      List<String> changedSlotsCount = new ArrayList<>();
      boolean changed = false;

      for (int index = 0; index < this.getInventory().getSlots(); index++) {
         ItemStack stack = this.getInventory().getStackInSlot(index);
         if (stack.isEmpty()) {
            if (!this.getOuterInventory().getStackInSlot(index).isEmpty() && this.getOuterInventory().getStackInSlot(index).getCount() > 1) {
               this.getOuterInventory().getStackInSlot(index).setCount(1);
               changed = true;
               changedSlots.add(String.valueOf(index));
               changedSlotsCount.add(String.valueOf(stack.getCount() - 1));
            }
         } else if (this.getOuterInventory().getStackInSlot(index).getCount() != stack.getCount() + 1) {
            this.getOuterInventory().getStackInSlot(index).setCount(stack.getCount() + 1);
            changed = true;
            changedSlots.add(String.valueOf(index));
            changedSlotsCount.add(String.valueOf(stack.getCount() - 1));
         }
      }

      this.updateAutoIO();
      if (changed) {
         this.oldUpdateStorage = 0;
         this.getOuterInventory().notifyListeners();
      }
   }

   protected void updateAutoIO() {
      if (this.isWorkingEnabled()
         && this.io == IO.OUT
         && !this.getInventory().isEmpty()
         && ItemTransferHelperImpl.getItemTransfer(this.getLevel(), this.getPos().relative(this.getFrontFacing()), this.getFrontFacing().getOpposite()) != null) {
         this.autoIOSubs = this.subscribeServerTick(this.autoIOSubs, this::autoIO);
      } else if (this.autoIOSubs != null) {
         this.autoIOSubs.unsubscribe();
         this.autoIOSubs = null;
      }
   }

   private void updateOuterInventorySubscription() {
      boolean changed = false;

      for (int index = 0; index < this.getInventory().getSlots(); index++) {
         ItemStack outer_stack = this.getOuterInventory().getStackInSlot(index);
         ItemStack stack = this.getInventory().getStackInSlot(index);
         if (!outer_stack.isEmpty() && outer_stack.getCount() != 1) {
            if (stack.getItem() != outer_stack.getItem() || stack.getCount() != outer_stack.getCount() - 1) {
               this.getInventory().setStackInSlot(index, outer_stack.copyWithCount(outer_stack.getCount() - 1));
               changed = true;
            }
         } else if (!stack.isEmpty()) {
            this.getInventory().getStackInSlot(index).setCount(0);
            changed = true;
         }
      }

      if (changed) {
         this.getInventory().notifyListeners();
      }
   }

   public Widget createUIWidget() {
      int rowSize = MachinesConstants.getLockItemOutputBusSlotRow(this.getTier());
      int colSize = MachinesConstants.getLockItemOutputBusSlotCol(this.getTier());
      WidgetGroup group = new WidgetGroup(0, 0, 18 * rowSize + 16, 18 * colSize + 16);
      WidgetGroup container = new WidgetGroup(4, 4, 18 * rowSize + 8, 18 * colSize + 8);
      int index = 0;

      for (int y = 0; y < colSize; y++) {
         for (int x = 0; x < rowSize; x++) {
            container.addWidget(
               new LockStackSlotWidget(this.getOuterInventory().storage, index++, 4 + x * 18, 4 + y * 18, true, true)
                  .setOccupiedTexture(GuiTextures.SLOT)
                  .setBackgroundTexture(new GuiTextureGroup(new IGuiTexture[]{GuiTextures.SLOT, GuiTextures.CONFIG_ARROW_DARK}))
                  .setIngredientIO(IngredientIO.OUTPUT)
            );
            new LockStackSlotWidget(this.getInventory().storage, index, 4 + x * 18, 4 + y * 18, true, true)
               .setIngredientIO(IngredientIO.OUTPUT)
               .setVisible(false)
               .setActive(false);
         }
      }

      container.setBackground(new IGuiTexture[]{GuiTextures.BACKGROUND_INVERSE});
      group.addWidget(container);
      return group;
   }

   public NotifiableItemStackHandler getInventory() {
      return this.inventory;
   }

   public NotifiableItemStackHandler getOuterInventory() {
      return this.outerInventory;
   }
}
