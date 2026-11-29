// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.api.gui;

import com.google.common.collect.Lists;
import com.gregtechceu.gtceu.utils.GTUtil;
import com.lowdragmc.lowdraglib.LDLib;
import com.lowdragmc.lowdraglib.gui.editor.configurator.IConfigurableWidget;
import com.lowdragmc.lowdraglib.gui.ingredient.IGhostIngredientTarget;
import com.lowdragmc.lowdraglib.gui.ingredient.Target;
import com.lowdragmc.lowdraglib.gui.texture.GuiTextureGroup;
import com.lowdragmc.lowdraglib.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib.gui.texture.ResourceTexture;
import com.lowdragmc.lowdraglib.gui.util.DrawerHelper;
import com.lowdragmc.lowdraglib.gui.widget.SlotWidget;
import com.lowdragmc.lowdraglib.misc.ItemStackTransfer;
import com.lowdragmc.lowdraglib.side.item.IItemTransfer;
import com.lowdragmc.lowdraglib.utils.ColorUtils;
import com.lowdragmc.lowdraglib.utils.Position;
import com.lowdragmc.lowdraglib.utils.Size;
import com.mojang.blaze3d.systems.RenderSystem;
import com.shanhai.integration.ahatch.api.ConfigNotifiableItemStack;
import com.shanhai.integration.ahatch.api.IConfigTransfer;
import com.shanhai.integration.ahatch.util.AHFormattingUtil;
import com.shanhai.integration.ahatch.util.AHUtil;
import dev.emi.emi.api.stack.EmiStack;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.annotation.Nonnull;
import javax.annotation.ParametersAreNonnullByDefault;
import mezz.jei.api.ingredients.ITypedIngredient;
import net.minecraft.ChatFormatting;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

@MethodsReturnNonnullByDefault
@ParametersAreNonnullByDefault
public class PhantomItemCapacityWidget extends SlotWidget implements IPhantomAmountWidget<ItemStack>, IGhostIngredientTarget, IConfigurableWidget {
   private static IGuiTexture lockTexture = new GuiTextureGroup(
      new IGuiTexture[]{new ResourceTexture("gtceu:textures/gui/widget/button_lock.png").scale(0.65F)}
   );
   public int slot;
   public int maxCapacity;
   public int lastSlotCapacity;
   public ItemStack lastPhantomStack;
   public IConfigTransfer<ItemStackTransfer, ItemStack, ItemStack> icItemTransfer;
   protected boolean lockScroll = true;
   protected boolean isWarned = false;
   ItemStack currentJEIRenderedIngredient;
   private final Supplier<ItemStack> phantomItemGetter;
   private final Consumer<ItemStack> phantomItemSetter;

   public PhantomItemCapacityWidget(
      IConfigTransfer<ItemStackTransfer, ItemStack, ItemStack> icItemTransfer,
      IItemTransfer itemHandler,
      int currentCapacity,
      int maxCapacity,
      int slotIndex,
      int xPosition,
      int yPosition
   ) {
      this(icItemTransfer, currentCapacity, maxCapacity, slotIndex, xPosition, yPosition, () -> icItemTransfer.getLockedRef().getStackInSlot(slotIndex), s -> {
         if (s != null && !s.isEmpty()) {
            if (itemHandler.getStackInSlot(slotIndex).isEmpty() || itemHandler.getStackInSlot(slotIndex).is(s.getItem())) {
               icItemTransfer.setLocked(true, slotIndex, s.copyWithCount(1));
            }
         } else {
            icItemTransfer.setLocked(false, slotIndex);
         }
      });
      this.slot = slotIndex;
   }

   public PhantomItemCapacityWidget(
      IConfigTransfer<ItemStackTransfer, ItemStack, ItemStack> icItemTransfer,
      int currentCapacity,
      int maxCapacity,
      int slotIndex,
      int xPosition,
      int yPosition,
      Supplier<ItemStack> phantomItemGetter,
      Consumer<ItemStack> phantomItemSetter
   ) {
      super((IItemTransfer)icItemTransfer.getLockedRef(), slotIndex, xPosition, yPosition);
      this.canPutItems = false;
      this.canTakeItems = false;
      this.icItemTransfer = icItemTransfer;
      this.lastSlotCapacity = currentCapacity;
      this.maxCapacity = maxCapacity;
      this.phantomItemGetter = phantomItemGetter;
      this.phantomItemSetter = phantomItemSetter;
   }

   @Override
   public long getAmount(int slot) {
      return this.lastSlotCapacity;
   }

   @Override
   public void setAmount(int slot, long capacity) {
      this.lastSlotCapacity = (int)capacity;
   }

   public ItemStack getPhantomStack(int slot) {
      return this.lastPhantomStack;
   }

   @Nullable
   public ItemStack slotClick(int dragType, ClickType clickTypeIn, Player player) {
      return null;
   }

   protected void setLastPhantomStack(@Nullable ItemStack stack) {
      if (stack != null) {
         this.lastPhantomStack = stack.copyWithCount(1);
      } else {
         this.lastPhantomStack = null;
      }
   }

   public void writeInitialData(FriendlyByteBuf buffer) {
      buffer.writeBoolean(this.icItemTransfer != null);
      if (this.icItemTransfer != null && this.icItemTransfer instanceof ConfigNotifiableItemStack cStack) {
         this.lastSlotCapacity = (int)this.icItemTransfer.getCapacity(this.slot);
         buffer.writeVarInt(this.lastSlotCapacity);
         ItemStack itemStack = cStack.storage.getStackInSlot(this.slot);
         this.lastPhantomStack = itemStack.copy();
         buffer.writeNbt(itemStack.save(new CompoundTag()));
      }
   }

   public void readInitialData(FriendlyByteBuf buffer) {
      if (buffer.readBoolean()) {
         this.lastSlotCapacity = buffer.readVarInt();
         this.readUpdateInfo(2, buffer);
      }
   }

   public void detectAndSendChanges() {
      if (this.icItemTransfer != null && this.icItemTransfer instanceof ConfigNotifiableItemStack cStack) {
         ItemStack itemStack = cStack.storage.getStackInSlot(this.slot);
         int capacity = (int)this.icItemTransfer.getCapacity(this.slot);
         if (capacity != this.lastSlotCapacity) {
            this.lastSlotCapacity = capacity;
            this.writeUpdateInfo(0, buffer -> buffer.writeVarLong(this.lastSlotCapacity));
         }

         if (this.lastPhantomStack != null && itemStack.is(this.lastPhantomStack.getItem())) {
            if (itemStack.getCount() == this.lastPhantomStack.getCount()) {
               super.detectAndSendChanges();
               return;
            }

            this.lastPhantomStack.setCount(itemStack.getCount());
            this.writeUpdateInfo(3, buffer -> buffer.writeVarLong(this.lastPhantomStack.getCount()));
         } else {
            this.lastPhantomStack = itemStack.copy();
            CompoundTag fluidStackTag = itemStack.save(new CompoundTag());
            this.writeUpdateInfo(2, buffer -> buffer.writeNbt(fluidStackTag));
         }

         if (this.changeListener != null) {
            this.changeListener.run();
         }
      }

      ItemStack stack = this.phantomItemGetter.get();
      if (stack != null && !stack.isEmpty()) {
         if (this.lastPhantomStack == null || !stack.is(this.lastPhantomStack.getItem())) {
            this.setLastPhantomStack(stack);
            Objects.requireNonNull(stack);
            this.writeUpdateInfo(5, buf -> this.writeToBuf(stack, buf));
         }
      } else if (this.lastPhantomStack != null) {
         this.setLastPhantomStack(null);
         this.writeUpdateInfo(4, buf -> {});
      }
   }

   public void writeToBuf(ItemStack stack, FriendlyByteBuf buf) {
      buf.writeUtf(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
      buf.writeInt(stack.getCount());
      buf.writeNbt(stack.getTag());
   }

   @OnlyIn(Dist.CLIENT)
   public void readUpdateInfo(int id, FriendlyByteBuf buffer) {
      switch (id) {
         case 0:
            this.lastSlotCapacity = buffer.readVarInt();
            break;
         case 1:
            this.lastPhantomStack = null;
            break;
         case 2:
            this.lastPhantomStack = ItemStack.of(Objects.requireNonNull(buffer.readNbt()));
            break;
         case 3:
            if (this.lastPhantomStack != null) {
               this.lastPhantomStack.setCount(buffer.readVarInt());
            }
            break;
         case 4:
            ItemStack currentStack = this.gui.getModularUIContainer().getCarried();
            int newStackSize = buffer.readVarInt();
            currentStack.setCount(newStackSize);
            this.gui.getModularUIContainer().setCarried(currentStack);
            break;
         case 5:
         default:
            super.readUpdateInfo(id, buffer);
            break;
         case 6:
            this.lockScroll = buffer.readBoolean();
            break;
         case 7:
            this.isWarned = buffer.readBoolean();
      }

      if (this.changeListener != null) {
         this.changeListener.run();
      }
   }

   @OnlyIn(Dist.CLIENT)
   public boolean mouseWheelMove(double mouseX, double mouseY, double wheelDelta) {
      if (this.slotReference != null && this.isMouseOverElement(mouseX, mouseY) && !this.lockScroll) {
         long newCapacity = this.getNewCapacity(wheelDelta > 0.0 ? 1 : -1);
         this.writeClientAction(65537, buf -> buf.writeLong(newCapacity));
         return true;
      } else {
         return false;
      }
   }

   private long getNewCapacity(int wheel) {
      assert this.slotReference != null;

      if (GTUtil.isCtrlDown()) {
         long multi = 2L;
         if (GTUtil.isShiftDown()) {
            multi *= 2L;
         }

         if (GTUtil.isAltDown()) {
            multi *= 4L;
         }

         return wheel > 0
            ? Math.min((long)this.maxCapacity, AHUtil.multiplyWithLongBounds(this.getAmount(-1), multi))
            : AHUtil.divWithLongBounds(this.getAmount(-1), multi);
      } else {
         long add = wheel;
         if (GTUtil.isShiftDown()) {
            add *= 10L;
            if (GTUtil.isAltDown()) {
               add *= 10L;
            }
         }

         if (!GTUtil.isAltDown()) {
            add *= 64L;
         }

         return Math.min((long)this.maxCapacity, AHUtil.addWithLongBounds(this.getAmount(-1), add));
      }
   }

   @OnlyIn(Dist.CLIENT)
   public boolean mouseClicked(double mouseX, double mouseY, int button) {
      if (this.slotReference != null && this.isMouseOverElement(mouseX, mouseY) && this.gui != null) {
         if (this.isClientSideWidget) {
            this.handlePhantomClick();
         } else if (button == 0) {
            this.writeClientAction(1, buffer -> {});
         } else if (button == 1) {
            this.writeClientAction(2, buffer -> {});
         } else if (button == 2) {
            this.writeClientAction(3, buffer -> buffer.writeBoolean(isCtrlDown()));
         }

         return true;
      } else {
         return false;
      }
   }

   @OnlyIn(Dist.DEDICATED_SERVER)
   public void handleClientAction(int id, FriendlyByteBuf buffer) {
      switch (id) {
         case 0:
            if (this.phantomItemSetter != null) {
               this.phantomItemSetter.accept(buffer.readItem());
            }
            break;
         case 1:
            this.handlePhantomClick();
         case 2:
            break;
         case 3:
            this.handleMiddleClick(buffer.readBoolean());
            break;
         case 65537:
            this.handleScrollAction(buffer.readLong());
            break;
         default:
            super.handleClientAction(id, buffer);
      }

      this.detectAndSendChanges();
   }

   @OnlyIn(Dist.DEDICATED_SERVER)
   private void handleScrollAction(long newAmount) {
      if (this.getHandler() != null) {
         if (this.icItemTransfer.isTruncate(this.slot, newAmount) && !this.isWarned) {
            this.setWarnedAndWrite(true);
            this.reverseLockScroll();
         } else {
            this.setWarnedAndWrite(false);
            this.icItemTransfer.newCapacity(this.slot, Math.max(newAmount, 0L));
         }
      }
   }

   @OnlyIn(Dist.DEDICATED_SERVER)
   private void handleMiddleClick(boolean isCtrlDown) {
      if (!isCtrlDown || this.lockScroll) {
         this.reverseLockScroll();
      } else if (this.getHandler() != null) {
         if (this.icItemTransfer.isTruncate(this.slot, 0L) && !this.isWarned) {
            this.setWarnedAndWrite(true);
            this.reverseLockScroll();
         } else {
            this.setWarnedAndWrite(false);
            this.icItemTransfer.newCapacity(this.slot, 0L);
         }
      }
   }

   private void setWarnedAndWrite(boolean setTo) {
      this.isWarned = setTo;
      this.writeUpdateInfo(7, buf -> buf.writeBoolean(setTo));
   }

   private void reverseLockScroll() {
      this.lockScroll = !this.lockScroll;
      this.writeUpdateInfo(6, buf -> buf.writeBoolean(this.lockScroll));
   }

   @OnlyIn(Dist.DEDICATED_SERVER)
   private void handlePhantomClick() {
      ItemStack itemStack = this.gui.getModularUIContainer().getCarried().copy();
      if (!itemStack.isEmpty()) {
         itemStack.setCount(1);
         if (this.phantomItemSetter != null) {
            this.phantomItemSetter.accept(itemStack);
         }
      } else if (this.phantomItemSetter != null) {
         this.phantomItemSetter.accept(ItemStack.EMPTY);
      }
   }

   @OnlyIn(Dist.CLIENT)
   public void drawInForeground(@Nonnull GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
      if (this.slotReference != null && this.drawHoverTips && this.isMouseOverElement(mouseX, mouseY) && this.getHoverElement(mouseX, mouseY) == this) {
         ItemStack stack = this.slotReference.getItem();
         if (this.gui != null) {
            this.gui.getModularUIGui().setHoveredSlot(this.slotReference);
            this.gui.getModularUIGui().setHoverTooltip(this.getFullTooltipTexts(), stack, (Font)null, (TooltipComponent)stack.getTooltipImage().orElse(null));
         } else {
            super.drawInForeground(graphics, mouseX, mouseY, partialTicks);
         }
      } else {
         super.drawInForeground(graphics, mouseX, mouseY, partialTicks);
      }
   }

   public List<Component> getFullTooltipTexts() {
      if (this.slotReference == null) {
         return Collections.emptyList();
      } else {
         long min = 102400L;
         ArrayList<Component> tooltips = new ArrayList<>();
         ItemStack itemStack = this.currentJEIRenderedIngredient == null ? this.getRealStack(this.slotReference.getItem()) : this.currentJEIRenderedIngredient;
         if (itemStack != null && !itemStack.isEmpty()) {
            tooltips.add(itemStack.getDisplayName());
            if (isShiftDown() || itemStack.getCount() <= min && this.getAmount(-1) <= min) {
               tooltips.add(Component.translatable("ldlib.fluid.amount", new Object[]{itemStack.getCount(), this.getAmount(-1)}));
               if (!isShiftDown() && this.getAmount(-1) != 0L) {
                  tooltips.add(Component.translatable("gtmadvancedhatch.gui.clear_phantom_capacity.tooltips").withStyle(ChatFormatting.GOLD));
               }
            } else {
               tooltips.add(
                  Component.translatable(
                     "ldlib.fluid.amount",
                     new Object[]{AHFormattingUtil.formatLongToShort(itemStack.getCount(), min), AHFormattingUtil.formatLongToShort(this.getAmount(-1), min)}
                  )
               );
               tooltips.add(Component.translatable("gtmadvancedhatch.gui.clear_phantom_capacity.tooltips").withStyle(ChatFormatting.GOLD));
               tooltips.add(Component.translatable("gtmadvancedhatch.gui.shift_expand_tooltips").withStyle(ChatFormatting.DARK_GRAY));
            }
         } else {
            tooltips.add(Component.translatable("ldlib.fluid.empty"));
            if (!isShiftDown() && this.getAmount(-1) > min) {
               tooltips.add(Component.translatable("ldlib.fluid.amount", new Object[]{0, AHFormattingUtil.formatLongToShort(this.getAmount(-1), min)}));
               tooltips.add(Component.translatable("gtmadvancedhatch.gui.shift_expand_tooltips").withStyle(ChatFormatting.DARK_GRAY));
            } else {
               tooltips.add(Component.translatable("ldlib.fluid.amount", new Object[]{0, this.getAmount(-1)}));
            }
         }

         tooltips.addAll(this.getTooltipTexts());
         return tooltips;
      }
   }

   public void drawInBackground(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
      long min = 102400L;
      this.drawBackgroundTexture(graphics, mouseX, mouseY);
      Position pos = this.getPosition();
      Size size = this.getSize();
      ItemStack itemStack = this.phantomItemGetter.get();
      if (this.gui == null) {
         Object var10000 = null;
      } else {
         this.gui.getModularUIGui();
      }

      if (itemStack != null && !itemStack.isEmpty()) {
         DrawerHelper.drawItemStack(graphics, itemStack, pos.x + 1, pos.y + 1, -1, (String)null);
      }

      this.drawOverlay(graphics, mouseX, mouseY, partialTicks);
      graphics.pose().pushPose();
      graphics.pose().scale(0.5F, 0.5F, 1.0F);
      String s = "/" + AHFormattingUtil.formatLongToShort(this.getAmount(-1), min);
      Font fontRenderer = Minecraft.getInstance().font;
      graphics.drawString(
         fontRenderer,
         s,
         (int)((pos.x + size.width / 3.0F) * 2.0F - fontRenderer.width(s) + 21.0F),
         (int)((pos.y + size.height / 3.0F + 6.0F) * 2.0F),
         16777215,
         true
      );
      graphics.pose().popPose();
      if (this.lockScroll && lockTexture != null) {
         lockTexture.draw(graphics, mouseX, mouseY, pos.x + 6, pos.y - 6, size.width, size.height);
      }

      if (this.isWarned) {
         graphics.pose().pushPose();
         float tickBy20 = AHUtil.tickAndWaitByNumberCycle(partialTicks, 10, 10);
         graphics.renderOutline(pos.x, pos.y, size.width, size.height, ColorUtils.color((int)(255.0F * tickBy20), 255, 0, 0));
         graphics.pose().popPose();
      }

      if (this.drawHoverOverlay && this.isMouseOverElement(mouseX, mouseY) && this.getHoverElement(mouseX, mouseY) == this) {
         RenderSystem.colorMask(true, true, true, false);
         DrawerHelper.drawSolidRect(graphics, this.getPosition().x + 1, this.getPosition().y + 1, 16, 16, -2130706433);
         RenderSystem.colorMask(true, true, true, true);
      }
   }

   @OnlyIn(Dist.CLIENT)
   public List<Target> getPhantomTargets(Object ingredient) {
      if (LDLib.isEmiLoaded() && ingredient instanceof EmiStack itemEmiStack) {
         Item item = (Item)itemEmiStack.getKeyOfType(Item.class);
         ingredient = item == null ? null : new ItemStack(item, (int)itemEmiStack.getAmount());
         if (ingredient instanceof ItemStack itemStack) {
            itemStack.setTag(itemEmiStack.getNbt());
         }
      }

      if (LDLib.isJeiLoaded() && ingredient instanceof ITypedIngredient<?> itemJeiStack) {
         ingredient = itemJeiStack.getItemStack().orElse(ItemStack.EMPTY);
      }

      if (!(ingredient instanceof ItemStack)) {
         return Collections.emptyList();
      } else {
         final Rect2i rectangle = this.toRectangleBox();
         return Lists.newArrayList(new Target[]{new Target() {
            @Nonnull
            public Rect2i getArea() {
               return rectangle;
            }

            public void accept(@Nonnull Object ingredient) {
               if (LDLib.isEmiLoaded() && ingredient instanceof EmiStack itemEmiStackx) {
                  Item item = (Item)itemEmiStackx.getKeyOfType(Item.class);
                  ingredient = item == null ? null : new ItemStack(item, (int)itemEmiStackx.getAmount());
                  if (ingredient instanceof ItemStack itemStack) {
                     itemStack.setTag(itemEmiStackx.getNbt());
                  }
               }

               if (LDLib.isJeiLoaded() && ingredient instanceof ITypedIngredient<?> itemJeiStack) {
                  ItemStack itemStack = itemJeiStack.getItemStack().orElse(ItemStack.EMPTY);
                  if (!itemStack.isEmpty()) {
                     ingredient = itemStack;
                  }
               }

               if (PhantomItemCapacityWidget.this.slotReference != null && ingredient instanceof ItemStack stack) {
                  PhantomItemCapacityWidget.this.writeClientAction(0, buffer -> buffer.writeItem(stack));
                  if (PhantomItemCapacityWidget.this.isClientSideWidget && PhantomItemCapacityWidget.this.phantomItemSetter != null) {
                     PhantomItemCapacityWidget.this.phantomItemSetter.accept(stack);
                  }
               }
            }
         }});
      }
   }

   public static void setLockTexture(final IGuiTexture lockTexture) {
      PhantomItemCapacityWidget.lockTexture = lockTexture;
   }

   public void setLockScroll(final boolean lockScroll) {
      this.lockScroll = lockScroll;
   }

   public void setWarned(final boolean isWarned) {
      this.isWarned = isWarned;
   }
}
