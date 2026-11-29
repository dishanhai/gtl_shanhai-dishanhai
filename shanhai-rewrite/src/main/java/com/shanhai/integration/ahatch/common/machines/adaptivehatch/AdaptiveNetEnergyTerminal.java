// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.common.machines.adaptivehatch;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.gui.GuiTextures;
import com.gregtechceu.gtceu.api.gui.fancy.ConfiguratorPanel;
import com.gregtechceu.gtceu.api.gui.fancy.IFancyConfigurator;
import com.gregtechceu.gtceu.api.gui.fancy.IFancyConfiguratorButton.Toggle;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.TickableSubscription;
import com.gregtechceu.gtceu.api.machine.feature.IFancyUIMachine;
import com.gregtechceu.gtceu.api.machine.feature.IInteractedMachine;
import com.gregtechceu.gtceu.api.machine.feature.IMachineLife;
import com.gregtechceu.gtceu.api.machine.trait.NotifiableItemStackHandler;
import com.hepdd.gtmthings.api.capability.IBindable;
import com.hepdd.gtmthings.utils.TeamUtil;
import com.lowdragmc.lowdraglib.LDLib;
import com.lowdragmc.lowdraglib.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib.gui.widget.ComponentPanelWidget;
import com.lowdragmc.lowdraglib.gui.widget.DraggableScrollableWidgetGroup;
import com.lowdragmc.lowdraglib.gui.widget.Widget;
import com.lowdragmc.lowdraglib.gui.widget.WidgetGroup;
import com.lowdragmc.lowdraglib.syncdata.ISubscription;
import com.lowdragmc.lowdraglib.syncdata.annotation.DescSynced;
import com.lowdragmc.lowdraglib.syncdata.annotation.Persisted;
import com.lowdragmc.lowdraglib.syncdata.field.ManagedFieldHolder;
import com.shanhai.integration.ahatch.api.adaptivenet.ActiveAdaptiveNetStatistics;
import com.shanhai.integration.ahatch.api.adaptivenet.AdaptiveMaster;
import com.shanhai.integration.ahatch.api.adaptivenet.AdaptiveSlave;
import com.shanhai.integration.ahatch.api.adaptivenet.AdaptiveTerminalBehaviour;
import com.shanhai.integration.ahatch.api.adaptivenet.BindUUIDFancyConfigurator;
import com.shanhai.integration.ahatch.api.adaptivenet.IFrequency;
import com.shanhai.integration.ahatch.api.adaptivenet.INetEndpoint;
import com.shanhai.integration.ahatch.api.adaptivenet.NetHatchInvFancyConfigurator;
import com.shanhai.integration.ahatch.api.adaptivenet.NetKey;
import com.shanhai.integration.ahatch.api.adaptivenet.NetMasterRegistry;
import com.shanhai.integration.ahatch.api.adaptivenet.SetFrequencyFancyConfigurator;
import com.shanhai.integration.ahatch.common.data.AHItems;
import com.shanhai.integration.ahatch.common.data.MachinesConstants;
import com.shanhai.integration.ahatch.util.AHFormattingUtil;
import com.shanhai.integration.ahatch.util.AHUtil;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.annotation.ParametersAreNonnullByDefault;
import net.minecraft.ChatFormatting;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class AdaptiveNetEnergyTerminal extends MetaMachine implements IFancyUIMachine, IMachineLife, IInteractedMachine, IBindable, IFrequency, INetEndpoint {
   protected static final ManagedFieldHolder MANAGED_FIELD_HOLDER = new ManagedFieldHolder(AdaptiveNetEnergyTerminal.class, MetaMachine.MANAGED_FIELD_HOLDER);
   @Persisted
   @DescSynced
   protected boolean isSlave = false;
   @Persisted
   protected boolean isAutoRebind = true;
   @Persisted
   @DescSynced
   protected UUID uuid = MachinesConstants.UUID_ZERO;
   @Persisted
   @DescSynced
   protected long frequency = 0L;
   AdaptiveMaster adaptiveMaster;
   AdaptiveSlave adaptiveSlave;
   protected final AdaptiveNetEnergyTerminal.AdaptiveData[] adaptiveData = new AdaptiveNetEnergyTerminal.AdaptiveData[4];
   @Persisted
   protected final NotifiableItemStackHandler[] netEnergyInventory = new NotifiableItemStackHandler[4];
   @DescSynced
   public int[] stasticNum = new int[4];
   @Nullable
   protected ISubscription[] inventorySubs = new ISubscription[4];
   private TickableSubscription updNet;
   public final ComponentPanelWidget custom = new ComponentPanelWidget(4, 5, components -> {}) {
      public void readUpdateInfo(int id, FriendlyByteBuf buffer) {
         super.readUpdateInfo(id, buffer);
         if (id == 2) {
            this.lastText.clear();
            CompoundTag tag = buffer.readNbt();
            AdaptiveNetEnergyTerminal.this.adaptiveData[0] = AdaptiveNetEnergyTerminal.AdaptiveData.fromTag((CompoundTag)tag.get("data0"));
            AdaptiveNetEnergyTerminal.this.adaptiveData[1] = AdaptiveNetEnergyTerminal.AdaptiveData.fromTag((CompoundTag)tag.get("data1"));
            AdaptiveNetEnergyTerminal.this.adaptiveData[2] = AdaptiveNetEnergyTerminal.AdaptiveData.fromTag((CompoundTag)tag.get("data2"));
            AdaptiveNetEnergyTerminal.this.adaptiveData[3] = AdaptiveNetEnergyTerminal.AdaptiveData.fromTag((CompoundTag)tag.get("data3"));
            AdaptiveNetEnergyTerminal.this.stasticNum = buffer.readVarIntArray();
            if (AdaptiveNetEnergyTerminal.this.frequency == 0L) {
               this.lastText
                  .add(
                     Component.translatable("gtmadvancedhatch.machine.adaptive.frequency")
                        .withStyle(ChatFormatting.DARK_GREEN)
                        .append(Component.translatable("gtmadvancedhatch.machine.adaptive.frequency.off").withStyle(ChatFormatting.YELLOW))
                  );
            } else {
               MutableComponent freq_component = Component.translatable("gtmadvancedhatch.machine.adaptive.frequency")
                  .append(String.valueOf(AdaptiveNetEnergyTerminal.this.frequency));
               if (AdaptiveNetEnergyTerminal.this.isSlave) {
                  ((dev.latvian.mods.kubejs.core.ComponentKJS)freq_component).kjs$hover(Component.translatable("gtmadvancedhatch.machine.adaptive.fail").withStyle(ChatFormatting.BLUE))
                     .withStyle(ChatFormatting.BLUE);
               } else {
                  freq_component.withStyle(ChatFormatting.DARK_GREEN);
               }

               this.lastText.add(freq_component);
            }

            if (AdaptiveNetEnergyTerminal.this.uuid.equals(MachinesConstants.UUID_ZERO)) {
               this.lastText
                  .add(
                     Component.translatable(
                           "gtmthings.machine.wireless_energy_monitor.tooltip.0", new Object[]{Component.translatable("gtmadvancedhatch.gui.bind_uuid.everyone")}
                        )
                        .withStyle(ChatFormatting.AQUA)
                  );
            } else {
               this.lastText
                  .add(
                     Component.translatable(
                           "gtmthings.machine.wireless_energy_monitor.tooltip.0",
                           new Object[]{AHUtil.getTeamName(AdaptiveNetEnergyTerminal.this.holder.level(), AdaptiveNetEnergyTerminal.this.uuid)}
                        )
                        .withStyle(ChatFormatting.AQUA)
                  );
            }

            this.lastText
               .add(
                  AHFormattingUtil.getFormatWidthComponent(
                     Component.literal("\u52a8\u529b\u4ed3\uff1a").withStyle(ChatFormatting.GREEN),
                     Component.literal(
                        AdaptiveNetEnergyTerminal.this.adaptiveData[0].amps
                           + "A  "
                           + GTValues.VNF[AdaptiveNetEnergyTerminal.this.adaptiveData[0].setTier]
                           + " ("
                           + AdaptiveNetEnergyTerminal.this.adaptiveData[0].voltage
                           + ")"
                     ),
                     220,
                     "\u00b7"
                  )
               );
            this.lastText
               .add(
                  Component.empty()
                     .append(Component.literal("  -").withStyle(ChatFormatting.GREEN))
                     .append(Component.literal("\u5df2\u52a0\u8f7d\uff1a"))
                     .append(Component.literal(String.valueOf(AdaptiveNetEnergyTerminal.this.stasticNum[0])).withStyle(ChatFormatting.AQUA))
                     .append(" \u4e2a")
               );
            this.lastText
               .add(
                  AHFormattingUtil.getFormatWidthComponent(
                     Component.literal("\u80fd\u6e90\u4ed3\uff1a").withStyle(ChatFormatting.RED),
                     Component.literal(
                        AdaptiveNetEnergyTerminal.this.adaptiveData[1].amps
                           + "A  "
                           + GTValues.VNF[AdaptiveNetEnergyTerminal.this.adaptiveData[1].setTier]
                           + " ("
                           + AdaptiveNetEnergyTerminal.this.adaptiveData[1].voltage
                           + ")"
                     ),
                     220,
                     "\u00b7"
                  )
               );
            this.lastText
               .add(
                  Component.empty()
                     .append(Component.literal("  -").withStyle(ChatFormatting.RED))
                     .append(Component.literal("\u5df2\u52a0\u8f7d\uff1a"))
                     .append(Component.literal(String.valueOf(AdaptiveNetEnergyTerminal.this.stasticNum[1])).withStyle(ChatFormatting.AQUA))
                     .append(" \u4e2a")
               );
            this.lastText
               .add(
                  AHFormattingUtil.getFormatWidthComponent(
                     Component.literal("\u6fc0\u5149\u6e90\u4ed3\uff1a").withStyle(ChatFormatting.DARK_GREEN),
                     Component.literal(
                        AdaptiveNetEnergyTerminal.this.adaptiveData[2].amps
                           + "A  "
                           + GTValues.VNF[AdaptiveNetEnergyTerminal.this.adaptiveData[2].setTier]
                           + " ("
                           + AdaptiveNetEnergyTerminal.this.adaptiveData[2].voltage
                           + ")"
                     ),
                     220,
                     "\u00b7"
                  )
               );
            this.lastText
               .add(
                  Component.empty()
                     .append(Component.literal("  -").withStyle(ChatFormatting.DARK_GREEN))
                     .append(Component.literal("\u5df2\u52a0\u8f7d\uff1a"))
                     .append(Component.literal(String.valueOf(AdaptiveNetEnergyTerminal.this.stasticNum[2])).withStyle(ChatFormatting.AQUA))
                     .append(" \u4e2a")
               );
            this.lastText
               .add(
                  AHFormattingUtil.getFormatWidthComponent(
                     Component.literal("\u6fc0\u5149\u9776\u4ed3\uff1a").withStyle(ChatFormatting.DARK_RED),
                     Component.literal(
                        AdaptiveNetEnergyTerminal.this.adaptiveData[3].amps
                           + "A  "
                           + GTValues.VNF[AdaptiveNetEnergyTerminal.this.adaptiveData[3].setTier]
                           + " ("
                           + AdaptiveNetEnergyTerminal.this.adaptiveData[3].voltage
                           + ")"
                     ),
                     220,
                     "\u00b7"
                  )
               );
            this.lastText
               .add(
                  Component.empty()
                     .append(Component.literal("  -").withStyle(ChatFormatting.DARK_RED))
                     .append(Component.literal("\u5df2\u52a0\u8f7d\uff1a"))
                     .append(Component.literal(String.valueOf(AdaptiveNetEnergyTerminal.this.stasticNum[3])).withStyle(ChatFormatting.AQUA))
                     .append(" \u4e2a")
               );
            this.formatDisplayText();
            this.updateComponentTextSize();
         }
      }

      public void detectAndSendChanges() {
         AdaptiveNetEnergyTerminal.this.stasticNum[0] = ActiveAdaptiveNetStatistics.getNum(
            "energy", AdaptiveNetEnergyTerminal.this.frequency, AdaptiveNetEnergyTerminal.this.uuid, "output_hatch"
         );
         AdaptiveNetEnergyTerminal.this.stasticNum[1] = ActiveAdaptiveNetStatistics.getNum(
            "energy", AdaptiveNetEnergyTerminal.this.frequency, AdaptiveNetEnergyTerminal.this.uuid, "input_hatch"
         );
         AdaptiveNetEnergyTerminal.this.stasticNum[2] = ActiveAdaptiveNetStatistics.getNum(
            "energy", AdaptiveNetEnergyTerminal.this.frequency, AdaptiveNetEnergyTerminal.this.uuid, "output_laser"
         );
         AdaptiveNetEnergyTerminal.this.stasticNum[3] = ActiveAdaptiveNetStatistics.getNum(
            "energy", AdaptiveNetEnergyTerminal.this.frequency, AdaptiveNetEnergyTerminal.this.uuid, "input_laser"
         );
         this.writeUpdateInfo(2, buf -> {
            CompoundTag tag = new CompoundTag();
            tag.put("data0", AdaptiveNetEnergyTerminal.this.adaptiveData[0].toTag());
            tag.put("data1", AdaptiveNetEnergyTerminal.this.adaptiveData[1].toTag());
            tag.put("data2", AdaptiveNetEnergyTerminal.this.adaptiveData[2].toTag());
            tag.put("data3", AdaptiveNetEnergyTerminal.this.adaptiveData[3].toTag());
            buf.writeNbt(tag);
            buf.writeVarIntArray(AdaptiveNetEnergyTerminal.this.stasticNum);
         });
      }
   };

   public AdaptiveNetEnergyTerminal(IMachineBlockEntity holder) {
      super(holder);
      this.initNetEnergyInventory();
      this.initAdaptiveData();
      this.adaptiveMaster = new AdaptiveMaster(this, "energy");
      this.adaptiveSlave = new AdaptiveSlave(this, "energy");
   }

   public ManagedFieldHolder getFieldHolder() {
      return MANAGED_FIELD_HOLDER;
   }

   private void initNetEnergyInventory() {
      this.netEnergyInventory[0] = new NotifiableItemStackHandler(this, 1, IO.BOTH, IO.NONE).setFilter(AdaptiveTerminalBehaviour::isNetEnergyOutputHatch);
      this.netEnergyInventory[1] = new NotifiableItemStackHandler(this, 1, IO.BOTH, IO.NONE).setFilter(AdaptiveTerminalBehaviour::isNetEnergyInputHatch);
      this.netEnergyInventory[2] = new NotifiableItemStackHandler(this, 1, IO.BOTH, IO.NONE).setFilter(AdaptiveTerminalBehaviour::isNetLaserOutputHatch);
      this.netEnergyInventory[3] = new NotifiableItemStackHandler(this, 1, IO.BOTH, IO.NONE).setFilter(AdaptiveTerminalBehaviour::isNetLaserInputHatch);
   }

   private void initAdaptiveData() {
      this.adaptiveData[0] = new AdaptiveNetEnergyTerminal.AdaptiveData(IO.OUT, 8L, 1, 0);
      this.adaptiveData[1] = new AdaptiveNetEnergyTerminal.AdaptiveData(IO.IN, 8L, 1, 0);
      this.adaptiveData[2] = new AdaptiveNetEnergyTerminal.AdaptiveData(IO.OUT, 8L, 256, 0);
      this.adaptiveData[3] = new AdaptiveNetEnergyTerminal.AdaptiveData(IO.IN, 8L, 256, 0);
   }

   private void resetAdaptiveData(int i) {
      switch (i) {
         case 0:
            this.adaptiveData[0] = new AdaptiveNetEnergyTerminal.AdaptiveData(IO.OUT, 8L, 1, 0);
            break;
         case 1:
            this.adaptiveData[1] = new AdaptiveNetEnergyTerminal.AdaptiveData(IO.IN, 8L, 1, 0);
            break;
         case 2:
            this.adaptiveData[2] = new AdaptiveNetEnergyTerminal.AdaptiveData(IO.OUT, 8L, 256, 0);
            break;
         case 3:
            this.adaptiveData[3] = new AdaptiveNetEnergyTerminal.AdaptiveData(IO.IN, 8L, 256, 0);
      }
   }

   public void onMachineRemoved() {
      for (int i = 0; i < 4; i++) {
         this.clearInventory(this.netEnergyInventory[i]);
      }

      if (!this.isSlave) {
         this.adaptiveMaster.onUnloadOrRemove();
      }
   }

   public void onLoad() {
      super.onLoad();
      if (this.getLevel() instanceof ServerLevel serverLevel) {
         serverLevel.getServer().tell(new TickTask(0, () -> this.updateInventorySubscription(0)));
         serverLevel.getServer().tell(new TickTask(0, () -> this.updateInventorySubscription(1)));
         serverLevel.getServer().tell(new TickTask(0, () -> this.updateInventorySubscription(2)));
         serverLevel.getServer().tell(new TickTask(0, () -> this.updateInventorySubscription(3)));
         serverLevel.getServer().tell(new TickTask(0, () -> {
            if (this.isSlave) {
               this.adaptiveSlave.setUUIDAndFrequency(this.uuid, this.frequency);
            } else {
               this.adaptiveMaster.setUUIDAndFrequency(this.uuid, this.frequency);
            }
         }));
      }

      for (int i = 0; i < 4; i++) {
         int finalI = i;
         this.inventorySubs[i] = this.netEnergyInventory[i].addChangedListener(() -> this.updateInventorySubscription(finalI));
      }

      this.updateNetSubscription();
   }

   public void onUnload() {
      super.onUnload();
      if (!this.isSlave) {
         this.adaptiveMaster.onUnloadOrRemove();
      }
   }

   private void updateNetSubscription() {
      if (this.frequency != 0L && this.isSlave) {
         this.updNet = this.subscribeServerTick(this.updNet, this::updateNet);
      } else if (this.updNet != null) {
         this.updNet.unsubscribe();
         this.updNet = null;
      }
   }

   private void updateNet() {
      if (!LDLib.isRemote() && Objects.requireNonNull(this.getServerLevel()).getServer().getTickCount() % 20 == 0) {
         if (!this.isSlave) {
            this.updNet.unsubscribe();
            this.updNet = null;
            return;
         }

         if (this.frequency != 0L && this.uuid != null) {
            this.adaptiveSlave.updateStatus();
            if (NetMasterRegistry.get("energy", this.frequency, this.uuid) == null) {
               this.setSlave(!this.adaptiveMaster.setUUIDAndFrequency(this.uuid, this.frequency));
               if (!this.isSlave) {
                  this.updNet.unsubscribe();
                  this.updNet = null;
               }
            }
         }
      }
   }

   private void updateInventorySubscription(int index) {
      if (!this.isSlave) {
         try {
            ItemStack itemstack = this.netEnergyInventory[index].storage.getStackInSlot(0);
            if (itemstack.getCount() < 64 && !AdaptiveTerminalBehaviour.isAnyTag(itemstack)) {
               this.resetAdaptiveData(index);
               return;
            }

            String itemName = itemstack.getItem().toString();
            String[] data = itemName.split("a_", 2)[0].split("_");
            int tier = Objects.equals(data[0], "opv")
               ? 13
               : (Objects.equals(data[0], "luv") ? 6 : Arrays.stream(GTValues.VN).toList().indexOf(data[0].toUpperCase()));
            int amps = Integer.parseInt(data[1]);
            if (tier == -1) {
               return;
            }

            this.adaptiveData[index].setData(GTValues.V[tier], amps, tier);
         } catch (Exception var7) {
         }
      }
   }

   public InteractionResult onUse(BlockState state, Level world, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
      ItemStack is = player.getItemInHand(hand);
      if (is.isEmpty()) {
         return InteractionResult.PASS;
      } else if (is.is(AHItems.TOOL_NET_DATA_STICK.get())) {
         this.setUUID(TeamUtil.getTeamUUID(this.uuid));
         if (LDLib.isClient()) {
            player.displayClientMessage(Component.translatable("gtmthings.machine.wireless_energy_hatch.tooltip.bind", new Object[]{TeamUtil.GetName(player)}), true);
         }

         return InteractionResult.SUCCESS;
      } else {
         return is.is(Items.STICK) && player.isCreative() ? InteractionResult.SUCCESS : InteractionResult.PASS;
      }
   }

   public boolean onLeftClick(Player player, Level world, InteractionHand hand, BlockPos pos, Direction direction) {
      ItemStack itemStack = player.getItemInHand(hand);
      if (itemStack.isEmpty()) {
         return false;
      } else if (itemStack.is(AHItems.TOOL_NET_DATA_STICK.get())) {
         itemStack.setTag(this.writeConfigToTag());
         itemStack.setHoverName(Component.translatable("gtmadvancedhatch.machine.adaptive.data_stick.name"));
         player.displayClientMessage(Component.translatable("gtmadvancedhatch.machine.adaptive.import_data"), true);
         return true;
      } else {
         return itemStack.is(Items.STICK);
      }
   }

   protected CompoundTag writeConfigToTag() {
      CompoundTag tag = new CompoundTag();
      tag.putUUID("adaptive_net_uuid", this.uuid);
      if (this.uuid.equals(MachinesConstants.UUID_ZERO)) {
         tag.putString("adaptive_net_name", "everyone");
      } else {
         tag.putString("adaptive_net_name", AHUtil.getTeamName(this.holder.level(), this.uuid).getString());
      }

      tag.putLong("adaptive_net_frequency", this.frequency);
      return tag;
   }

   public UUID getUUID() {
      return this.uuid;
   }

   public void setUUID(UUID uuid) {
      if (!this.uuid.equals(uuid)) {
         this.uuid = uuid;
         this.setSlave(!this.adaptiveMaster.setUUIDAndFrequency(this.uuid, this.frequency));
      }
   }

   @Override
   public void setFrequency(long frequency) {
      if (this.frequency != frequency) {
         this.frequency = frequency;
         this.setSlave(!this.adaptiveMaster.setUUIDAndFrequency(this.uuid, this.frequency));
      }
   }

   public void setSlave(boolean slave) {
      if (this.frequency != 0L && this.isSlave != slave) {
         this.isSlave = slave;
         this.initAdaptiveData();
         if (slave) {
            this.adaptiveMaster.onUnloadOrRemove();
            this.adaptiveSlave.setUUIDAndFrequency(this.uuid, this.frequency);
            this.updateNetSubscription();
         } else {
            for (int i = 0; i < 4; i++) {
               this.updateInventorySubscription(i);
            }
         }
      }
   }

   @Nullable
   @Override
   public ServerLevel getServerLevel() {
      return this.holder.getSelf().getLevel() instanceof ServerLevel sl ? sl : null;
   }

   @Override
   public BlockPos getBlockPos() {
      return this.holder.getSelf().getBlockPos();
   }

   @Override
   public Supplier<? extends CompoundTag> getData() {
      CompoundTag tag = new CompoundTag();
      if (this.isAutoRebind && this.frequency != 0L) {
         tag.put("net_key", new NetKey("energy", this.frequency, this.uuid).toTag());
      }

      tag.put("data0", this.adaptiveData[0].toTag());
      tag.put("data1", this.adaptiveData[1].toTag());
      tag.put("data2", this.adaptiveData[2].toTag());
      tag.put("data3", this.adaptiveData[3].toTag());
      return () -> tag;
   }

   @Override
   public boolean encodeData(CompoundTag tag) {
      boolean flag = false;
      CompoundTag key = (CompoundTag)tag.get("net_key");
      if (this.isSlave && key != null && !key.isEmpty()) {
         this.frequency = key.getLong("adaptive_net_frequency");
         this.uuid = key.getUUID("adaptive_net_uuid");
         flag = true;
      }

      this.adaptiveData[0] = AdaptiveNetEnergyTerminal.AdaptiveData.fromTag((CompoundTag)tag.get("data0"));
      this.adaptiveData[1] = AdaptiveNetEnergyTerminal.AdaptiveData.fromTag((CompoundTag)tag.get("data1"));
      this.adaptiveData[2] = AdaptiveNetEnergyTerminal.AdaptiveData.fromTag((CompoundTag)tag.get("data2"));
      this.adaptiveData[3] = AdaptiveNetEnergyTerminal.AdaptiveData.fromTag((CompoundTag)tag.get("data3"));
      return flag;
   }

   @Override
   public boolean isEndpointRemoved() {
      return this.holder.getSelf().isRemoved();
   }

   public Widget createUIWidget() {
      WidgetGroup group = new WidgetGroup(0, 0, 236, 125);
      group.addWidget(new DraggableScrollableWidgetGroup(4, 4, 228, 117).setBackground(GuiTextures.DISPLAY).addWidget(this.custom.setMaxWidthLimit(220)))
         .setBackground(new IGuiTexture[]{GuiTextures.BACKGROUND_INVERSE});
      return group;
   }

   public void attachConfigurators(ConfiguratorPanel configuratorPanel) {
      IFancyUIMachine.super.attachConfigurators(configuratorPanel);
      configuratorPanel.attachConfigurators(
         new IFancyConfigurator[]{
            new Toggle(
                  GuiTextures.BUTTON_WORKING_ENABLE.getSubTexture(0.0, 0.5, 1.0, 0.5),
                  GuiTextures.BUTTON_WORKING_ENABLE.getSubTexture(0.0, 0.0, 1.0, 0.5),
                  this::isAutoRebind,
                  (clickData, pressed) -> this.setAutoRebind(pressed)
               )
               .setTooltipsSupplier(
                  pressed -> List.of(
                     Component.translatable("gtmadvancedhatch.gui.auto_rebind")
                        .setStyle(Style.EMPTY.withColor(ChatFormatting.YELLOW))
                        .append(Component.translatable(pressed ? "gtmadvancedhatch.gui.auto_rebind.yes" : "gtmadvancedhatch.gui.auto_rebind.no")),
                     Component.translatable("gtmadvancedhatch.gui.auto_rebind.info"),
                     Component.translatable("gtmadvancedhatch.gui.auto_rebind.info2")
                  )
               )
         }
      );
      configuratorPanel.attachConfigurators(
         new IFancyConfigurator[]{
            new NetHatchInvFancyConfigurator(
               this.netEnergyInventory[0].storage, this.netEnergyInventory[1].storage, this.netEnergyInventory[2].storage, this.netEnergyInventory[3].storage
            )
         }
      );
      configuratorPanel.attachConfigurators(new IFancyConfigurator[]{new BindUUIDFancyConfigurator(this)});
      configuratorPanel.attachConfigurators(new IFancyConfigurator[]{new SetFrequencyFancyConfigurator(this)});
   }

   public boolean isSlave() {
      return this.isSlave;
   }

   public boolean isAutoRebind() {
      return this.isAutoRebind;
   }

   public void setAutoRebind(final boolean isAutoRebind) {
      this.isAutoRebind = isAutoRebind;
   }

   @Override
   public long getFrequency() {
      return this.frequency;
   }

   public NotifiableItemStackHandler[] getNetEnergyInventory() {
      return this.netEnergyInventory;
   }

   public static class AdaptiveData {
      public long maxEnergy;
      public long voltage = 8L;
      public int amps = 1;
      public int setTier = 0;
      public IO io;

      public AdaptiveData(IO io, long voltage, int amps, int setTier) {
         this.maxEnergy = MachinesConstants.getMaxCapacity(io, voltage, amps);
         this.voltage = voltage;
         this.amps = amps;
         this.setTier = setTier;
         this.io = io;
      }

      public void setData(long voltage, int amps, int setTier) {
         this.maxEnergy = MachinesConstants.getMaxCapacity(this.io, voltage, amps);
         this.voltage = voltage;
         this.amps = amps;
         this.setTier = setTier;
      }

      public CompoundTag toTag() {
         CompoundTag tag = new CompoundTag();
         tag.putLong("maxEnergy", this.maxEnergy);
         tag.putLong("voltage", this.voltage);
         tag.putInt("amps", this.amps);
         tag.putInt("setTier", this.setTier);
         tag.putString("io", this.io.toString());
         return tag;
      }

      public static AdaptiveNetEnergyTerminal.AdaptiveData fromTag(CompoundTag tag) {
         long voltage = tag.getLong("voltage");
         int amps = tag.getInt("amps");
         int setTier = tag.getInt("setTier");
         IO io = Enum.valueOf(IO.class, tag.getString("io"));
         return new AdaptiveNetEnergyTerminal.AdaptiveData(io, voltage, amps, setTier);
      }
   }
}
