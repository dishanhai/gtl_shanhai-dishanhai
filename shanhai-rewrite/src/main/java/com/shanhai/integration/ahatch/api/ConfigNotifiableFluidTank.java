// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.api;

import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.trait.NotifiableFluidTank;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.ingredient.FluidIngredient;
import com.lowdragmc.lowdraglib.misc.FluidStorage;
import com.lowdragmc.lowdraglib.side.fluid.FluidHelper;
import com.lowdragmc.lowdraglib.side.fluid.FluidStack;
import com.lowdragmc.lowdraglib.syncdata.annotation.DescSynced;
import com.lowdragmc.lowdraglib.syncdata.annotation.Persisted;
import com.lowdragmc.lowdraglib.syncdata.field.ManagedFieldHolder;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.function.Predicate;
import javax.annotation.ParametersAreNonnullByDefault;
import net.minecraft.MethodsReturnNonnullByDefault;
import org.jetbrains.annotations.Nullable;

@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class ConfigNotifiableFluidTank extends NotifiableFluidTank implements IConfigTransfer<FluidStorage[], FluidStorage, FluidStack> {
   public static final ManagedFieldHolder MANAGED_FIELD_HOLDER = new ManagedFieldHolder(
      ConfigNotifiableFluidTank.class, NotifiableFluidTank.MANAGED_FIELD_HOLDER
   );
   @Persisted
   @DescSynced
   protected FluidStorage[] lockedFluids;
   @Persisted
   public final long maxCapacity;
   @Persisted
   @DescSynced
   public long[] tankCapacity;
   @Persisted
   protected boolean isLockedEmptySlot;

   public ConfigNotifiableFluidTank(MetaMachine machine, int slots, long maxCapacity, IO io, IO capabilityIO) {
      super(machine, slots, maxCapacity, io, capabilityIO);
      this.lockedFluids = new FluidStorage[slots];
      this.tankCapacity = new long[slots];
      this.maxCapacity = maxCapacity;
      Arrays.fill(this.tankCapacity, maxCapacity);

      for (int i = 0; i < slots; i++) {
         this.lockedFluids[i] = new FluidStorage(this.tankCapacity[i]);
      }
   }

   public ConfigNotifiableFluidTank(MetaMachine machine, int slots, long maxCapacity, IO io) {
      this(machine, slots, maxCapacity, io, io);
   }

   public ManagedFieldHolder getFieldHolder() {
      return MANAGED_FIELD_HOLDER;
   }

   @Override
   public void setCapacity(int index, long capacity) {
      this.tankCapacity[index] = capacity;
   }

   @Override
   public long getCapacity(int index) {
      return this.tankCapacity[index];
   }

   @Override
   public void newCapacity(long capacity) {
      this.resetBasicInfo(capacity);
   }

   @Override
   public void newCapacity(int tank, long capacity) {
      this.resetOneBasicInfo(tank, capacity);
   }

   @Override
   public void init() {
      for (int i = 0; i < this.tankCapacity.length; i++) {
         this.resetOneBasicInfo(i, this.getCapacity(i));
         int finalI = i;
         if (this.isLocked(i)) {
            this.setFilter(i, stack -> stack.isFluidEqual(this.lockedFluids[finalI].getFluid()));
         } else {
            this.setFilter(i, stack -> !this.isLockedEmptySlot);
         }
      }
   }

   public FluidStorage[] getLockedRef() {
      return this.lockedFluids;
   }

   public FluidStorage getIndexLocked(int index) {
      return this.lockedFluids[index];
   }

   public void resetBasicInfo(long capacity) {
      Arrays.fill(this.tankCapacity, capacity);

      for (int i = 0; i < this.getSize(); i++) {
         this.resetOneBasicInfo(i, capacity);
      }
   }

   public void resetOneBasicInfo(int index, long capacity) {
      if (this.machine instanceof IMultiCapacity) {
         capacity = Math.max(capacity, 0L);
         if (this.isTruncate(index, capacity)) {
            this.getFluidInTank(index).setAmount(capacity);
         }

         this.tankCapacity[index] = capacity;
         this.getStorages()[index].setCapacity(capacity);
         this.lockedFluids[index].setCapacity(capacity);
      }
   }

   @Override
   public boolean isTruncate(int index, long capacity) {
      return !this.getFluidInTank(index).isEmpty() && capacity < this.getFluidInTank(index).getAmount();
   }

   @Nullable
   public List<FluidIngredient> handleRecipeInner(IO io, GTRecipe recipe, List<FluidIngredient> left, @Nullable String slotName, boolean simulate) {
      return this.handleIngredient(io, recipe, left, simulate, this.getStorages());
   }

   @Nullable
   public List<FluidIngredient> handleIngredient(IO io, GTRecipe recipe, List<FluidIngredient> left, boolean simulate, FluidStorage[] storages) {
      if (io != this.handlerIO) {
         return left;
      } else if (io != IO.IN && io != IO.OUT) {
         return left.isEmpty() ? null : left;
      } else {
         FluidStack[] visited = new FluidStack[storages.length];
         Iterator<FluidIngredient> it = left.iterator();

         while (it.hasNext()) {
            FluidIngredient ingredient = it.next();
            if (ingredient.isEmpty()) {
               it.remove();
            } else {
               FluidStack[] fluids = ingredient.getStacks();
               if (fluids.length != 0 && !fluids[0].isEmpty()) {
                  if (io == IO.OUT && !this.allowSameFluids) {
                     FluidStorage existing = null;

                     for (FluidStorage storage : storages) {
                        if (!storage.getFluid().isEmpty() && storage.getFluid().isFluidEqual(fluids[0])) {
                           existing = storage;
                           break;
                        }
                     }

                     if (existing != null) {
                        FluidStack output = fluids[0];
                        long filled = existing.fill(output, simulate);
                        ingredient.setAmount(ingredient.getAmount() - filled);
                        if (ingredient.getAmount() <= 0L) {
                           it.remove();
                        }
                        continue;
                     }
                  }

                  for (int tank = 0; tank < storages.length; tank++) {
                     FluidStack fluidStack = fluids[0].copy();
                     if (storages[tank].getCapacity() != 0L && storages[tank].isFluidValid(fluidStack)) {
                        FluidStack stored = this.getFluidInTank(tank);
                        long amount = visited[tank] == null ? stored.getAmount() : visited[tank].getAmount();
                        if (io == IO.IN) {
                           if (amount == 0L) {
                              continue;
                           }

                           if (visited[tank] == null && ingredient.test(stored) || ingredient.test(visited[tank])) {
                              FluidStack drained = storages[tank].drain(ingredient.getAmount(), simulate);
                              if (drained.getAmount() > 0L) {
                                 visited[tank] = drained.copy();
                                 visited[tank].setAmount(amount - drained.getAmount());
                                 ingredient.setAmount(ingredient.getAmount() - drained.getAmount());
                              }
                           }
                        } else {
                           fluidStack.setAmount(ingredient.getAmount());
                           if (visited[tank] == null || visited[tank].isFluidEqual(fluidStack)) {
                              long filled = storages[tank].fill(fluidStack, simulate);
                              if (filled > 0L) {
                                 visited[tank] = fluidStack.copy();
                                 visited[tank].setAmount(filled);
                                 ingredient.setAmount(ingredient.getAmount() - filled);
                                 if (!this.allowSameFluids) {
                                    if (ingredient.getAmount() <= 0L) {
                                       it.remove();
                                    }
                                    break;
                                 }
                              }
                           }
                        }

                        if (ingredient.getAmount() <= 0L) {
                           it.remove();
                           break;
                        }
                     }
                  }
               } else {
                  it.remove();
               }
            }
         }

         return left.isEmpty() ? null : left;
      }
   }

   public boolean test(FluidIngredient ingredient) {
      if (ingredient.isEmpty()) {
         return false;
      } else {
         for (int i = 0; i < this.getSize(); i++) {
            if (!this.isLocked(i) || ingredient.test(this.getFluidInTank(i))) {
               return true;
            }
         }

         return false;
      }
   }

   public int getPriority() {
      return this.isLockedFluidsEmpty() ? 1073741823 - this.getTanks() : super.getPriority();
   }

   public boolean isLockedFluidsEmpty() {
      for (FluidStorage fluid : this.lockedFluids) {
         if (fluid != null && !fluid.getFluid().isEmpty()) {
            return false;
         }
      }

      return true;
   }

   public FluidStorage getLockedFluid() {
      return this.lockedFluids[0];
   }

   public boolean isLocked() {
      return this.isLocked(0);
   }

   public void setLocked(boolean locked) {
      this.setLocked(locked, 0);
   }

   public void setLocked(boolean locked, FluidStack fluidStack) {
      this.setLocked(locked, 0, fluidStack);
   }

   @Override
   public boolean isLocked(int index) {
      return !this.lockedFluids[index].getFluid().isEmpty();
   }

   @Override
   public void setLocked(boolean locked, int tank) {
      if (tank < this.getSize() && this.isLocked(tank) != locked) {
         FluidStack fluidStack = this.getStorages()[tank].getFluid();
         this.setLocked(locked, tank, fluidStack);
      }
   }

   public void setLocked(boolean locked, int tank, FluidStack fluidStack) {
      if (tank < this.getSize() && this.isLocked(tank) != locked) {
         if (locked && !fluidStack.isEmpty()) {
            this.lockedFluids[tank].setFluid(fluidStack.copy());
            this.lockedFluids[tank].getFluid().setAmount(FluidHelper.getBucket());
            this.setFilter(tank, stack -> stack.isFluidEqual(this.lockedFluids[tank].getFluid()));
            this.onContentsChanged();
         } else {
            this.lockedFluids[tank].setFluid(FluidStack.empty());
            this.setFilter(tank, stack -> !this.isLockedEmptySlot);
            this.onContentsChanged();
         }
      }
   }

   public ConfigNotifiableFluidTank setFilter(int tank, Predicate<FluidStack> filter) {
      this.getStorages()[tank].setValidator(filter);
      return this;
   }

   public boolean getAllowSameFluids() {
      return this.allowSameFluids;
   }
}
