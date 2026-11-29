// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.api;

import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.trait.NotifiableItemStackHandler;
import com.lowdragmc.lowdraglib.misc.ItemStackTransfer;
import com.lowdragmc.lowdraglib.syncdata.annotation.DescSynced;
import com.lowdragmc.lowdraglib.syncdata.annotation.Persisted;
import com.lowdragmc.lowdraglib.syncdata.field.ManagedFieldHolder;
import java.util.Arrays;
import java.util.function.Function;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

public class ConfigNotifiableItemStack extends NotifiableItemStackHandler implements IConfigTransfer<ItemStackTransfer, ItemStack, ItemStack> {
   public static final ManagedFieldHolder MANAGED_FIELD_HOLDER = new ManagedFieldHolder(
      ConfigNotifiableItemStack.class, NotifiableItemStackHandler.MANAGED_FIELD_HOLDER
   );
   private NonNullList<Function<ItemStack, Boolean>> filterRef;
   @Persisted
   public MutableLimitAndFilterStackTransfer lockedItem;
   @Persisted
   public final int maxCapacity;
   @Persisted
   @DescSynced
   public int[] itemCapacity;
   @Persisted
   boolean isLockedEmptySlot;

   public ConfigNotifiableItemStack(MetaMachine machine, int size, int maxCapacity, @NotNull IO handlerIO, @NotNull IO capabilityIO) {
      super(machine, size, handlerIO, capabilityIO, s -> new MutableLimitAndFilterStackTransfer(s, maxCapacity));
      this.itemCapacity = new int[size];
      this.maxCapacity = maxCapacity;
      Arrays.fill(this.itemCapacity, maxCapacity);
      if (this.storage instanceof MutableLimitAndFilterStackTransfer mt) {
         this.filterRef = mt.getFilter();
      }

      this.lockedItem = new MutableLimitAndFilterStackTransfer(size, this.itemCapacity, this.filterRef);
   }

   public ConfigNotifiableItemStack(MetaMachine machine, int size, int maxCapacity, @NotNull IO handlerIO) {
      this(machine, size, maxCapacity, handlerIO, handlerIO);
   }

   public ManagedFieldHolder getFieldHolder() {
      return MANAGED_FIELD_HOLDER;
   }

   @Override
   public void init() {
      for (int i = 0; i < this.itemCapacity.length; i++) {
         this.resetOneBasicInfo(i, (int)this.getCapacity(i));
         int finalI = i;
         if (this.isLocked(i)) {
            this.setFilter(i, stack -> stack.is(this.lockedItem.getStackInSlot(finalI).getItem()));
         } else {
            this.setFilter(i, stack -> !this.isLockedEmptySlot);
         }
      }
   }

   @Override
   public void setCapacity(int index, long capacity) {
      this.itemCapacity[index] = (int)capacity;
   }

   @Override
   public long getCapacity(int index) {
      return this.itemCapacity[index];
   }

   @Override
   public void newCapacity(long capacity) {
      int cap = (int)capacity;
      if (capacity > 2147483647L) {
         cap = Integer.MAX_VALUE;
      }

      cap = Math.max(0, Math.min(cap, this.maxCapacity));
      Arrays.fill(this.itemCapacity, cap);
      this.resetBasicInfo(cap);
   }

   @Override
   public void newCapacity(int index, long capacity) {
      int cap = (int)capacity;
      if (capacity > 2147483647L) {
         cap = Integer.MAX_VALUE;
      }

      cap = Math.max(0, Math.min(cap, this.maxCapacity));
      this.resetOneBasicInfo(index, cap);
   }

   public void resetBasicInfo(int capacity) {
      for (int i = 0; i < this.getSize(); i++) {
         this.resetOneBasicInfo(i, capacity);
      }
   }

   public void resetOneBasicInfo(int index, int capacity) {
      if (this.machine instanceof IMultiCapacity && this.storage instanceof MutableLimitAndFilterStackTransfer mt) {
         capacity = Math.max(capacity, 0);
         if (this.isTruncate(index, capacity)) {
            this.getStackInSlot(index).setCount(capacity);
         }

         this.itemCapacity[index] = capacity;
         mt.setSlotLimit(index, capacity);
      }
   }

   @Override
   public boolean isTruncate(int index, long capacity) {
      if (capacity > 2147483647L) {
         capacity = 2147483647L;
      }

      if (capacity < 0L) {
         capacity = 0L;
      }

      return !this.getStackInSlot(index).isEmpty() && capacity < this.getStackInSlot(index).getCount();
   }

   public ItemStackTransfer getLockedRef() {
      return this.lockedItem;
   }

   @NotNull
   public ItemStack getIndexLocked(int slot) {
      return this.lockedItem.getStackInSlot(slot);
   }

   @Override
   public void setLocked(boolean locked, int slot) {
      if (slot < this.getSlots() && this.isLocked(slot) != locked) {
         ItemStack stack = this.getStackInSlot(slot);
         this.setLocked(locked, slot, stack);
      }
   }

   public void setLocked(boolean locked, int slot, ItemStack itemStack) {
      if (slot < this.getSlots() && this.isLocked(slot) != locked) {
         if (locked && !itemStack.isEmpty()) {
            this.lockedItem.setStackInSlot(slot, itemStack.copyWithCount(1));
            this.setFilter(slot, stack -> stack.is(this.lockedItem.getStackInSlot(slot).getItem()));
            this.onContentsChanged();
         } else {
            this.lockedItem.setStackInSlot(slot, ItemStack.EMPTY);
            this.setFilter(slot, stack -> !this.isLockedEmptySlot);
            this.onContentsChanged();
         }
      }
   }

   @Override
   public boolean isLocked(int index) {
      return !this.lockedItem.getStackInSlot(index).isEmpty();
   }

   public void setFilter(int slot, Function<ItemStack, Boolean> filter) {
      this.filterRef.set(slot, filter);
   }

   public void setFilterRef(final NonNullList<Function<ItemStack, Boolean>> filterRef) {
      this.filterRef = filterRef;
   }

   public NonNullList<Function<ItemStack, Boolean>> getFilterRef() {
      return this.filterRef;
   }
}
