// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.api;

import com.hepdd.gtmthings.api.misc.UnlimitedItemStackTransfer;
import java.util.Arrays;
import java.util.function.Function;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

public class MutableLimitAndFilterStackTransfer extends UnlimitedItemStackTransfer {
   private NonNullList<Function<ItemStack, Boolean>> filter;
   public int[] limit;

   public MutableLimitAndFilterStackTransfer(int size, int limit) {
      super(size);
      this.limit = new int[size];
      Arrays.fill(this.limit, limit);
      this.filter = NonNullList.withSize(size, (Function<ItemStack, Boolean>)stack -> true);
   }

   public MutableLimitAndFilterStackTransfer(int size, int[] limit, NonNullList<Function<ItemStack, Boolean>> filter) {
      super(size);
      this.limit = limit;
      this.filter = filter;
   }

   public MutableLimitAndFilterStackTransfer(NonNullList<ItemStack> stacks, int[] limit, NonNullList<Function<ItemStack, Boolean>> filter) {
      super(stacks);
      this.limit = limit;
      this.filter = filter;
   }

   public void setSlotLimit(int slot, int limit) {
      this.limit[slot] = limit;
   }

   public int getSlotLimit(int slot) {
      return this.limit[slot];
   }

   protected int getStackLimit(int slot, @NotNull ItemStack stack) {
      return Math.min(this.limit[slot], stack.getMaxStackSize() * (this.limit[slot] / 64));
   }

   public MutableLimitAndFilterStackTransfer copy() {
      NonNullList<ItemStack> copiedStack = NonNullList.withSize(this.stacks.size(), ItemStack.EMPTY);
      NonNullList<Function<ItemStack, Boolean>> copiedFilter = NonNullList.withSize(this.filter.size(), (Function<ItemStack, Boolean>)stack -> true);

      for (int i = 0; i < this.stacks.size(); i++) {
         copiedStack.set(i, ((ItemStack)this.stacks.get(i)).copy());
         copiedFilter.set(i, (Function)this.filter.get(i));
      }

      return new MutableLimitAndFilterStackTransfer(copiedStack, (int[])this.limit.clone(), this.filter);
   }

   public boolean isItemValid(int slot, @NotNull ItemStack stack) {
      return (Boolean)((Function)this.filter.get(slot)).apply(stack);
   }

   public void setFilter(final NonNullList<Function<ItemStack, Boolean>> filter) {
      this.filter = filter;
   }

   public NonNullList<Function<ItemStack, Boolean>> getFilter() {
      return this.filter;
   }
}
